package com.sai.app.core.config

import android.content.Context
import android.content.SharedPreferences
import com.sai.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class WorkerRoutingMode(val key: String) {
    USER_QUOTA_SLOT("user_quota_slot"),
    ROUND_ROBIN("round_robin"),
    FAILOVER_ONLY("failover_only");

    companion object {
        fun fromKey(raw: String?): WorkerRoutingMode =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: USER_QUOTA_SLOT
    }
}

data class WorkerEndpointStatus(
    val url: String,
    val slotNumber: Int = 1,
    val isPrimary: Boolean,
    val isEditable: Boolean,
    val isAssignedToUser: Boolean = false,
    val cooldownRemainingMs: Long = 0L,
    val lastError: String? = null,
    val lastSuccessAtMs: Long? = null
) {
    val isInCooldown: Boolean get() = cooldownRemainingMs > 0L
}

data class WorkerPoolSnapshot(
    val workers: List<WorkerEndpointStatus> = emptyList(),
    val routingMode: WorkerRoutingMode = WorkerRoutingMode.USER_QUOTA_SLOT,
    val maxUsersPerWorker: Int = GatewayConfig.DEFAULT_MAX_USERS_PER_WORKER,
    val assignedWorkerSlot: Int? = null
)

/**
 * Centralized multi-worker pool configuration for the S Ai Cloudflare Worker fleet.
 * Supports System #2 (fixed max users per Worker account with sticky assignment via Supabase RPC),
 * round-robin quota balancing, and instant automatic failover across Cloudflare accounts.
 */
object GatewayConfig {
    private const val PREFS_NAME = "sai_gateway_config"
    private const val KEY_RUNTIME_BASE_URL = "runtime_api_base_url"
    private const val KEY_CUSTOM_WORKER_URLS = "custom_worker_urls_v1"
    private const val KEY_ROUTING_MODE = "worker_routing_mode_v1"
    private const val KEY_MAX_USERS_PER_WORKER = "max_users_per_worker_v1"
    private const val KEY_CURRENT_USER_ID = "current_user_id_v1"
    private const val KEY_ASSIGNED_SLOT_PREFIX = "assigned_worker_slot_"

    const val DEFAULT_MAX_USERS_PER_WORKER = 30
    private const val QUOTA_COOLDOWN_MS = 30L * 60L * 1000L
    private const val TRANSIENT_COOLDOWN_MS = 3L * 60L * 1000L

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var inMemoryOverride: String? = null

    @Volatile
    private var inMemoryCustomUrls: List<String> = emptyList()

    @Volatile
    private var inMemoryRoutingMode: WorkerRoutingMode = WorkerRoutingMode.USER_QUOTA_SLOT

    @Volatile
    private var inMemoryMaxUsersPerWorker: Int = DEFAULT_MAX_USERS_PER_WORKER

    @Volatile
    private var inMemoryUserId: String? = null

    private val assignedSlotByUser = ConcurrentHashMap<String, Int>()
    private val roundRobinCursor = AtomicInteger(0)
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val lastErrors = ConcurrentHashMap<String, String>()
    private val lastSuccesses = ConcurrentHashMap<String, Long>()

    private val _workerPoolFlow = MutableStateFlow(buildSnapshot())
    val workerPoolFlow: StateFlow<WorkerPoolSnapshot> = _workerPoolFlow.asStateFlow()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        inMemoryOverride = sp.getString(KEY_RUNTIME_BASE_URL, null)?.let(::normalizeWorkerBaseUrl)
        inMemoryCustomUrls = parseUrlList(sp.getString(KEY_CUSTOM_WORKER_URLS, null).orEmpty())
        inMemoryRoutingMode = WorkerRoutingMode.fromKey(sp.getString(KEY_ROUTING_MODE, null))
        inMemoryMaxUsersPerWorker = sp.getInt(KEY_MAX_USERS_PER_WORKER, DEFAULT_MAX_USERS_PER_WORKER).coerceIn(1, 5000)
        val storedUid = sp.getString(KEY_CURRENT_USER_ID, null)?.trim()?.takeIf { it.isNotEmpty() }
        inMemoryUserId = storedUid
        if (storedUid != null) {
            val savedSlot = sp.getInt("$KEY_ASSIGNED_SLOT_PREFIX$storedUid", 0)
            if (savedSlot >= 1) {
                assignedSlotByUser[storedUid] = savedSlot
            }
        }
        publishSnapshot()
    }

    fun setRuntimeApiBaseUrl(url: String?) {
        val cleaned = url?.let(::normalizeWorkerBaseUrl)
        inMemoryOverride = cleaned
        prefs?.edit()?.apply {
            if (cleaned == null) remove(KEY_RUNTIME_BASE_URL) else putString(KEY_RUNTIME_BASE_URL, cleaned)
        }?.apply()
        publishSnapshot()
    }

    val routingMode: WorkerRoutingMode
        get() = inMemoryRoutingMode

    fun setRoutingMode(mode: WorkerRoutingMode) {
        inMemoryRoutingMode = mode
        prefs?.edit()?.putString(KEY_ROUTING_MODE, mode.key)?.apply()
        publishSnapshot()
    }

    val maxUsersPerWorker: Int
        get() = inMemoryMaxUsersPerWorker

    fun setMaxUsersPerWorker(cap: Int) {
        val cleanCap = cap.coerceIn(1, 5000)
        inMemoryMaxUsersPerWorker = cleanCap
        prefs?.edit()?.putInt(KEY_MAX_USERS_PER_WORKER, cleanCap)?.apply()
        publishSnapshot()
    }

    val currentUserId: String?
        get() = inMemoryUserId

    fun setCurrentUserId(userId: String?) {
        val clean = userId?.trim()?.takeIf { it.isNotEmpty() }
        inMemoryUserId = clean
        prefs?.edit()?.apply {
            if (clean == null) remove(KEY_CURRENT_USER_ID) else putString(KEY_CURRENT_USER_ID, clean)
        }?.apply()
        if (clean != null && !assignedSlotByUser.containsKey(clean)) {
            val saved = prefs?.getInt("$KEY_ASSIGNED_SLOT_PREFIX$clean", 0) ?: 0
            if (saved >= 1) assignedSlotByUser[clean] = saved
        }
        publishSnapshot()
    }

    val assignedWorkerSlot: Int?
        get() = getEffectiveAssignedSlot(allWorkerUrls.size)

    fun setAssignedWorkerSlot(userId: String, slot: Int) {
        val cleanUid = userId.trim()
        if (cleanUid.isEmpty()) return
        val cleanSlot = slot.coerceAtLeast(1)
        assignedSlotByUser[cleanUid] = cleanSlot
        if (inMemoryUserId == null) {
            inMemoryUserId = cleanUid
        }
        prefs?.edit()
            ?.putInt("$KEY_ASSIGNED_SLOT_PREFIX$cleanUid", cleanSlot)
            ?.putString(KEY_CURRENT_USER_ID, inMemoryUserId ?: cleanUid)
            ?.apply()
        publishSnapshot()
    }

    fun getEffectiveAssignedSlot(poolSize: Int = allWorkerUrls.size): Int? {
        if (poolSize <= 0) return null
        val uid = inMemoryUserId
        val explicit = uid?.let { assignedSlotByUser[it] }
        if (explicit != null && explicit >= 1) {
            return ((explicit - 1) % poolSize) + 1
        }
        if (!uid.isNullOrBlank()) {
            return Math.floorMod(uid.hashCode(), poolSize) + 1
        }
        return 1
    }

    val apiBaseUrl: String
        get() {
            val runtime = inMemoryOverride?.takeIf { it.isNotBlank() }
                ?: prefs?.getString(KEY_RUNTIME_BASE_URL, null)?.let(::normalizeWorkerBaseUrl)
            if (!runtime.isNullOrBlank()) return runtime
            val configured = normalizeWorkerBaseUrl(BuildConfig.S_AI_API_BASE_URL)
            if (!configured.isNullOrBlank()) return configured
            return normalizeWorkerBaseUrl(BuildConfig.SAI_ORCHESTRATOR_URL).orEmpty()
        }

    val builtInBackupUrls: List<String>
        get() = parseUrlList(BuildConfig.S_AI_BACKUP_WORKER_URLS)

    val customWorkerUrls: List<String>
        get() = inMemoryCustomUrls

    val allWorkerUrls: List<String>
        get() = buildList {
            val seen = linkedSetOf<String>()
            val primary = apiBaseUrl.trim().trimEnd('/')
            if (primary.startsWith("https://") || primary.startsWith("http://")) {
                if (seen.add(primary)) add(primary)
            }
            for (u in builtInBackupUrls) {
                if (seen.add(u)) add(u)
            }
            for (u in inMemoryCustomUrls) {
                if (seen.add(u)) add(u)
            }
        }

    fun addCustomWorkerUrl(rawUrl: String): Result<String> {
        val normalized = normalizeWorkerBaseUrl(rawUrl)
            ?: return Result.failure(IllegalArgumentException("أدخل رابط ووركر صالح يبدأ بـ https://"))
        if (allWorkerUrls.any { it.equals(normalized, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("هذا الرابط مضاف مسبقاً في القائمة."))
        }
        val updated = (inMemoryCustomUrls + normalized).distinct()
        inMemoryCustomUrls = updated
        prefs?.edit()?.putString(KEY_CUSTOM_WORKER_URLS, updated.joinToString("\n"))?.apply()
        cooldownUntilMs.remove(normalized)
        lastErrors.remove(normalized)
        publishSnapshot()
        return Result.success(normalized)
    }

    fun removeCustomWorkerUrl(url: String) {
        val clean = normalizeWorkerBaseUrl(url) ?: url.trim().trimEnd('/')
        val updated = inMemoryCustomUrls.filterNot { it.equals(clean, ignoreCase = true) }
        inMemoryCustomUrls = updated
        prefs?.edit()?.putString(KEY_CUSTOM_WORKER_URLS, updated.joinToString("\n"))?.apply()
        cooldownUntilMs.remove(clean)
        lastErrors.remove(clean)
        lastSuccesses.remove(clean)
        publishSnapshot()
    }

    fun clearCustomWorkersForTest() {
        inMemoryCustomUrls = emptyList()
        inMemoryRoutingMode = WorkerRoutingMode.USER_QUOTA_SLOT
        inMemoryMaxUsersPerWorker = DEFAULT_MAX_USERS_PER_WORKER
        inMemoryUserId = null
        assignedSlotByUser.clear()
        resetCooldowns()
        prefs?.edit()
            ?.remove(KEY_CUSTOM_WORKER_URLS)
            ?.remove(KEY_ROUTING_MODE)
            ?.remove(KEY_MAX_USERS_PER_WORKER)
            ?.remove(KEY_CURRENT_USER_ID)
            ?.apply()
        publishSnapshot()
    }

    fun selectCandidateBaseUrls(
        nowMs: Long = System.currentTimeMillis(),
        poolOverride: List<String>? = null
    ): List<String> {
        val rawPool = (poolOverride ?: allWorkerUrls)
            .mapNotNull(::normalizeWorkerBaseUrl)
            .distinct()
        if (rawPool.size <= 1) return rawPool

        val healthy = mutableListOf<String>()
        val cooling = mutableListOf<Pair<String, Long>>()
        for (url in rawPool) {
            val until = cooldownUntilMs[url] ?: 0L
            if (until <= nowMs) {
                healthy.add(url)
            } else {
                cooling.add(url to until)
            }
        }

        val orderedHealthy = when {
            healthy.size <= 1 -> healthy
            inMemoryRoutingMode == WorkerRoutingMode.ROUND_ROBIN -> {
                val start = Math.floorMod(roundRobinCursor.getAndIncrement(), healthy.size)
                healthy.drop(start) + healthy.take(start)
            }
            inMemoryRoutingMode == WorkerRoutingMode.USER_QUOTA_SLOT -> {
                val slot = getEffectiveAssignedSlot(rawPool.size) ?: 1
                val preferredUrl = rawPool[(slot - 1) % rawPool.size]
                if (healthy.contains(preferredUrl)) {
                    listOf(preferredUrl) + healthy.filter { it != preferredUrl }
                } else {
                    healthy
                }
            }
            else -> healthy
        }

        val orderedCooling = cooling.sortedBy { it.second }.map { it.first }
        return orderedHealthy + orderedCooling
    }

    fun markWorkerSuccess(url: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = normalizeWorkerBaseUrl(url) ?: return
        cooldownUntilMs.remove(clean)
        lastErrors.remove(clean)
        lastSuccesses[clean] = nowMs
        publishSnapshot(nowMs)
    }

    fun markWorkerFailure(
        url: String,
        reason: String?,
        isQuotaOrRateLimit: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val clean = normalizeWorkerBaseUrl(url) ?: return
        val duration = if (isQuotaOrRateLimit) QUOTA_COOLDOWN_MS else TRANSIENT_COOLDOWN_MS
        cooldownUntilMs[clean] = nowMs + duration
        if (!reason.isNullOrBlank()) {
            lastErrors[clean] = reason.take(240)
        }
        publishSnapshot(nowMs)
    }

    fun resetCooldowns() {
        cooldownUntilMs.clear()
        lastErrors.clear()
        publishSnapshot()
    }

    fun getSnapshot(nowMs: Long = System.currentTimeMillis()): WorkerPoolSnapshot = buildSnapshot(nowMs)

    private fun buildSnapshot(nowMs: Long = System.currentTimeMillis()): WorkerPoolSnapshot {
        val primary = apiBaseUrl.trim().trimEnd('/')
        val customSet = inMemoryCustomUrls.toSet()
        val urls = allWorkerUrls
        val activeSlot = getEffectiveAssignedSlot(urls.size)
        val list = urls.mapIndexed { index, url ->
            val until = cooldownUntilMs[url] ?: 0L
            val remaining = (until - nowMs).coerceAtLeast(0L)
            val slotNo = index + 1
            WorkerEndpointStatus(
                url = url,
                slotNumber = slotNo,
                isPrimary = url == primary,
                isEditable = customSet.contains(url),
                isAssignedToUser = activeSlot != null && slotNo == activeSlot,
                cooldownRemainingMs = remaining,
                lastError = lastErrors[url],
                lastSuccessAtMs = lastSuccesses[url]
            )
        }
        return WorkerPoolSnapshot(
            workers = list,
            routingMode = inMemoryRoutingMode,
            maxUsersPerWorker = inMemoryMaxUsersPerWorker,
            assignedWorkerSlot = activeSlot
        )
    }

    private fun publishSnapshot(nowMs: Long = System.currentTimeMillis()) {
        _workerPoolFlow.value = buildSnapshot(nowMs)
    }

    fun normalizeWorkerBaseUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching { URI.create(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase().orEmpty()
        if (scheme != "https" && scheme != "http") return null
        val host = parsed.host?.trim().orEmpty()
        if (host.isEmpty()) return null
        val portPart = if (parsed.port > 0) ":${parsed.port}" else ""
        val path = parsed.path?.trimEnd('/').orEmpty()
        val cleanPath = when {
            path.endsWith("/v1/orchestrate") -> path.removeSuffix("/v1/orchestrate")
            path.endsWith("/v1/transcribe") -> path.removeSuffix("/v1/transcribe")
            path.endsWith("/v1/files/inspect") -> path.removeSuffix("/v1/files/inspect")
            path.endsWith("/v1/files") -> path.removeSuffix("/v1/files")
            path.endsWith("/v1/personalization") -> path.removeSuffix("/v1/personalization")
            path.endsWith("/health") -> path.removeSuffix("/health")
            else -> path
        }.trimEnd('/')
        return "$scheme://$host$portPart$cleanPath"
    }

    fun parseUrlList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(',', '\n', ';', ' ')
            .mapNotNull(::normalizeWorkerBaseUrl)
            .distinct()
    }

    fun isFailoverHttpStatus(statusCode: Int): Boolean =
        statusCode == 402 || statusCode == 429 || statusCode in 500..504

    fun isQuotaOrRateLimitMessage(message: String?): Boolean {
        val text = message?.lowercase().orEmpty()
        if (text.isBlank()) return false
        return listOf(
            "429", "rate limit", "quota", "neuron", "exceeded",
            "limit reached", "too many requests", "capacity",
            "all chat models failed", "overloaded", "daily limit"
        ).any { text.contains(it) }
    }

    val orchestratorUrl: String
        get() = apiBaseUrl

    val healthUrl: String
        get() = apiBaseUrl.takeIf { it.isNotBlank() }?.let { "$it/health" }.orEmpty()

    val personalizationUrl: String
        get() = apiBaseUrl.takeIf { it.isNotBlank() }?.let { "$it/v1/personalization" }.orEmpty()

    val whisperUrl: String
        get() = resolveServiceEndpoint(BuildConfig.SAI_WHISPER_URL, "/v1/transcribe")

    val fileEngineUrl: String
        get() = resolveServiceEndpoint(BuildConfig.SAI_FILE_ENGINE_URL, "/v1/files")

    val ecosystemSyncUrl: String
        get() = resolveServiceEndpoint(BuildConfig.SAI_ECOSYSTEM_SYNC_URL, "/v1/account/ensure-ecosystem")

    internal fun resolveServiceEndpoint(overrideUrl: String, defaultPath: String, baseOverride: String = apiBaseUrl): String {
        val clean = overrideUrl.trim().trimEnd('/')
        if (clean.isEmpty()) {
            return baseOverride.trim().trimEnd('/').takeIf { it.isNotBlank() }?.let { "$it$defaultPath" }.orEmpty()
        }
        val path = runCatching { URI.create(clean).path }.getOrNull().orEmpty()
        return if (path.isBlank() || path == "/") "$clean$defaultPath" else clean
    }

    val isOrchestratorConfigured: Boolean
        get() = allWorkerUrls.isNotEmpty()

    val isWhisperConfigured: Boolean
        get() = whisperUrl.startsWith("https://") || whisperUrl.startsWith("http://") || allWorkerUrls.isNotEmpty()

    val isFileEngineConfigured: Boolean
        get() = fileEngineUrl.startsWith("https://") || fileEngineUrl.startsWith("http://") || allWorkerUrls.isNotEmpty()

    val isEcosystemSyncConfigured: Boolean
        get() = ecosystemSyncUrl.startsWith("https://") || ecosystemSyncUrl.startsWith("http://")
}

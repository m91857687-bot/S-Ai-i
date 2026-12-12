package com.sai.app.feature.settings

import com.sai.app.core.config.GatewayConfig
import com.sai.app.core.network.AccessTokenProvider
import com.sai.app.core.network.SafeAuthDiagnostics
import com.sai.app.core.network.SaiHttpClientFactory
import com.sai.app.core.network.SupabaseAccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
data class SaiMemory(
    val id: String,
    val memoryKey: String,
    val content: String,
    val category: String = "general",
    val importance: Int = 3,
    val source: String = "model",
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class PersonalizationSnapshot(
    val success: Boolean = false,
    val memories: List<SaiMemory> = emptyList(),
    val customInstructions: String = "",
    val aboutMeEnabled: Boolean = true,
    val aboutMe: String = "",
    val error: String? = null
)

@Serializable
private data class PersonalizationAction(
    val action: String,
    val memoryId: String? = null,
    val memoryKey: String? = null,
    val content: String? = null,
    val category: String? = null,
    val importance: Int? = null,
    val instructions: String? = null,
    val enabled: Boolean? = null
)

class PersonalizationException(message: String) : Exception(message)

class CloudflarePersonalizationClient(
    private val endpointProvider: (() -> String)? = null,
    private val tokenProvider: AccessTokenProvider = SupabaseAccessTokenProvider,
    engine: HttpClientEngine? = null,
    private val client: HttpClient = SaiHttpClientFactory.create(engine = engine, requestTimeoutMs = 30_000L),
    private val poolBaseUrlsProvider: (() -> List<String>)? = null
) {
    private val json: Json = SaiHttpClientFactory.defaultJson

    private fun resolveTargetBaseUrls(): List<String> {
        poolBaseUrlsProvider?.let { provider ->
            return provider().map { it.trim().trimEnd('/') }.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        }
        endpointProvider?.let { provider ->
            val single = provider().trim().trimEnd('/')
            return if (single.startsWith("https://") || single.startsWith("http://")) listOf(single) else emptyList()
        }
        return GatewayConfig.selectCandidateBaseUrls()
    }

    suspend fun get(): PersonalizationSnapshot = request("GET", null)

    suspend fun saveMemory(content: String, category: String = "general", importance: Int = 3): PersonalizationSnapshot =
        post(PersonalizationAction("save_memory", content = content.trim(), category = category, importance = importance.coerceIn(1, 5)))

    suspend fun deleteMemory(id: String): PersonalizationSnapshot =
        post(PersonalizationAction("delete_memory", memoryId = id))

    suspend fun saveInstructions(instructions: String): PersonalizationSnapshot =
        post(PersonalizationAction("save_instructions", instructions = instructions.trim()))

    suspend fun setAboutMeEnabled(enabled: Boolean): PersonalizationSnapshot =
        post(PersonalizationAction("set_about_me", enabled = enabled))

    suspend fun deleteAllUserData() {
        val snapshot = runCatching { get() }.getOrNull()
        snapshot?.memories?.forEach { memory ->
            runCatching { deleteMemory(memory.id) }
        }
        runCatching { saveInstructions("") }
        runCatching { setAboutMeEnabled(false) }
    }

    private suspend fun post(action: PersonalizationAction): PersonalizationSnapshot {
        val encoded = json.encodeToString(PersonalizationAction.serializer(), action)
        return request("POST", encoded)
    }

    private suspend fun request(method: String, body: String?): PersonalizationSnapshot {
        val targets = resolveTargetBaseUrls()
        if (targets.isEmpty()) {
            throw PersonalizationException("خدمة التخصيص غير مربوطة بعد.")
        }

        var token = tokenProvider.getAccessToken(false)
            ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
            ?: tokenProvider.getAccessToken(true)
                ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }

        var lastError: PersonalizationException? = null
        val trackPoolHealth = endpointProvider == null

        for ((index, rawTarget) in targets.withIndex()) {
            val endpoint = if (endpointProvider != null || rawTarget.endsWith("/v1/personalization")) {
                rawTarget
            } else {
                "$rawTarget/v1/personalization"
            }
            val hasNext = index < targets.lastIndex
            try {
                var response = execute(method, endpoint, body, token)
                if (response.status.value == 401) {
                    token = tokenProvider.getAccessToken(true)
                        ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
                    if (!token.isNullOrBlank()) {
                        response = execute(method, endpoint, body, token)
                    }
                }
                val text = response.bodyAsText()
                val parsed = runCatching { json.decodeFromString(PersonalizationSnapshot.serializer(), text) }.getOrNull()
                if (response.status.value == 401) {
                    val msg = parsed?.error ?: "تعذر التحقق من جلسة الدخول (401)."
                    tokenProvider.clearLocalSession(msg)
                    throw PersonalizationException(msg)
                }
                if (!response.status.isSuccess()) {
                    val msg = parsed?.error ?: "تعذر تحميل إعدادات التخصيص."
                    val quotaFail = response.status.value == 429 || GatewayConfig.isQuotaOrRateLimitMessage(msg)
                    val failoverEligible = GatewayConfig.isFailoverHttpStatus(response.status.value) || quotaFail
                    if (trackPoolHealth && failoverEligible) GatewayConfig.markWorkerFailure(rawTarget, msg, quotaFail)
                    if (failoverEligible && hasNext) { lastError = PersonalizationException(msg); continue }
                    throw PersonalizationException(msg)
                }
                val snapshot = parsed ?: throw PersonalizationException("استجابة التخصيص غير صالحة.")
                if (trackPoolHealth) GatewayConfig.markWorkerSuccess(rawTarget)
                return snapshot
            } catch (e: CancellationException) {
                throw e
            } catch (e: PersonalizationException) {
                throw e
            } catch (e: IOException) {
                val err = PersonalizationException("تعذر الاتصال بخادم التخصيص.")
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.message, false)
                if (hasNext) { lastError = err; continue }
                throw err
            }
        }
        throw lastError ?: PersonalizationException("تعذر تحميل إعدادات التخصيص.")
    }

    private suspend fun execute(method: String, endpoint: String, body: String?, token: String?) = when (method) {
        "GET" -> client.get(endpoint) {
            if (SafeAuthDiagnostics.isUsableBearerToken(token)) {
                header(HttpHeaders.Authorization, "Bearer ${token!!.trim()}")
            }
        }
        else -> client.post(endpoint) {
            contentType(ContentType.Application.Json)
            if (SafeAuthDiagnostics.isUsableBearerToken(token)) {
                bearerAuth(token!!.trim())
            }
            setBody(body.orEmpty())
        }
    }
}

package com.sai.admin

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminUiState(
    val authState: AdminAuthState = AdminAuthState.Initializing,
    val gatewayUrl: String = "",
    val selectedTab: Int = 0,
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val stats: AdminStatsDto = AdminStatsDto(),
    val workers: List<AdminWorkerDto> = emptyList(),
    val users: List<AdminUserDto> = emptyList(),
    val userSearchQuery: String = "",
    val distribution: AdminDistributionDto = AdminDistributionDto(),
    val modelArchitecture: AdminModelArchitectureDto = AdminModelArchitectureDto(),
    val workerProbes: Map<String, WorkerProbeState> = emptyMap(),
    val testingWorkerUrls: Set<String> = emptySet()
)

class AdminViewModel(
    application: Application,
    private val authGateway: AdminAuthGateway,
    apiGateway: AdminApiGateway? = null,
    private val prefsStore: AdminPreferencesStore = AdminPreferencesStore(application)
) : AndroidViewModel(application) {

    @Suppress("unused")
    constructor(application: Application) : this(
        application = application,
        authGateway = SupabaseAdminAuthGateway().also { AdminSupabaseProvider.init(application) },
        apiGateway = null,
        prefsStore = AdminPreferencesStore(application)
    )

    private val effectiveApi: AdminApiGateway = apiGateway
        ?: AdminApiClient(tokenProvider = { forceRefresh -> authGateway.currentAccessToken(forceRefresh) })

    private val _uiState = MutableStateFlow(
        AdminUiState(gatewayUrl = prefsStore.loadGatewayUrl())
    )
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authGateway.authState.collect { auth ->
                if (auth is AdminAuthState.AccessDenied) {
                    runCatching { authGateway.signOut() }
                }
                val wasOwner = _uiState.value.authState is AdminAuthState.AuthenticatedOwner
                _uiState.update { it.copy(authState = auth) }
                if (auth is AdminAuthState.AuthenticatedOwner && !wasOwner) {
                    refreshOverview()
                }
            }
        }
    }

    fun handleDeepLink(intent: Intent) {
        authGateway.handleDeepLink(intent)
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index.coerceIn(0, 2)) }
    }

    fun updateUserSearch(query: String) {
        _uiState.update { it.copy(userSearchQuery = query) }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, statusBanner = null) }
    }

    fun saveGatewayUrl(rawUrl: String): Boolean {
        val normalized = AdminConfig.normalizeGatewayUrl(rawUrl) ?: return false
        prefsStore.saveGatewayUrl(normalized)
        _uiState.update {
            it.copy(
                gatewayUrl = normalized,
                errorMessage = null,
                statusBanner = "تم حفظ رابط البوابة: $normalized"
            )
        }
        if (_uiState.value.authState is AdminAuthState.AuthenticatedOwner) {
            refreshOverview()
        }
        return true
    }

    fun signInWithGoogle() {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, isLoading = true) }
            try {
                authGateway.signInWithGoogle()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(errorMessage = t.message ?: "تعذر بدء تسجيل الدخول بحساب Google.")
                }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { authGateway.signOut() }
            _uiState.update {
                it.copy(
                    stats = AdminStatsDto(),
                    workers = emptyList(),
                    users = emptyList(),
                    workerProbes = emptyMap(),
                    errorMessage = null,
                    statusBanner = null
                )
            }
        }
    }

    fun refreshOverview() {
        val base = _uiState.value.gatewayUrl
        if (AdminConfig.normalizeGatewayUrl(base) == null) {
            _uiState.update { it.copy(errorMessage = "يرجى إدخال رابط بوابة Worker صحيح.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val overview = effectiveApi.fetchOverview(base)
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        stats = overview.stats,
                        workers = overview.workers,
                        users = overview.users,
                        distribution = overview.distribution ?: state.distribution,
                        modelArchitecture = overview.modelArchitecture
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = t.message ?: "تعذر تحميل بيانات لوحة التحكم."
                    )
                }
            }
        }
    }

    fun addWorker(
        name: String,
        workerUrl: String,
        ecosystemId: Int,
        maxUsers: Int,
        notes: String
    ) {
        val cleanUrl = AdminConfig.normalizeGatewayUrl(workerUrl)
        if (cleanUrl == null) {
            _uiState.update { it.copy(errorMessage = "رابط الووركر يجب أن يبدأ بـ https://") }
            return
        }
        val base = _uiState.value.gatewayUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusBanner = null) }
            try {
                val created = effectiveApi.addOrUpdateWorker(
                    baseUrl = base,
                    payload = AddWorkerPayload(
                        name = name.trim().ifEmpty { "Worker Node" },
                        workerUrl = cleanUrl,
                        ecosystemId = ecosystemId.coerceIn(1, 3),
                        maxUsers = maxUsers.coerceIn(1, 10000),
                        notes = notes.trim()
                    )
                )
                _uiState.update { state ->
                    val filtered = state.workers.filterNot {
                        it.workerUrl.equals(created.workerUrl, ignoreCase = true) ||
                            (it.id.isNotBlank() && it.id == created.id)
                    }
                    state.copy(
                        isMutating = false,
                        workers = (filtered + created).sortedWith(compareBy({ it.ecosystemId }, { it.name })),
                        statusBanner = "تمت إضافة الووركر بنجاح إلى المنظومة ${created.ecosystemId}."
                    )
                }
                refreshOverview()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isMutating = false,
                        errorMessage = t.message ?: "فشلت إضافة الووركر."
                    )
                }
            }
        }
    }

    fun testWorkerHealth(workerUrl: String) {
        val base = _uiState.value.gatewayUrl
        viewModelScope.launch {
            _uiState.update { it.copy(testingWorkerUrls = it.testingWorkerUrls + workerUrl) }
            try {
                val result = effectiveApi.testWorker(base, workerUrl)
                _uiState.update {
                    it.copy(
                        workerProbes = it.workerProbes + (workerUrl to result),
                        testingWorkerUrls = it.testingWorkerUrls - workerUrl
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        workerProbes = it.workerProbes + (
                            workerUrl to WorkerProbeState(
                                online = false,
                                statusCode = 0,
                                latencyMs = 0L,
                                message = t.message
                            )
                        ),
                        testingWorkerUrls = it.testingWorkerUrls - workerUrl
                    )
                }
            }
        }
    }

    fun deleteWorker(workerId: String) {
        if (workerId.isBlank()) return
        val base = _uiState.value.gatewayUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null) }
            try {
                effectiveApi.deleteWorker(base, workerId)
                _uiState.update { state ->
                    state.copy(
                        isMutating = false,
                        workers = state.workers.filterNot { it.id == workerId },
                        statusBanner = "تم حذف الووركر."
                    )
                }
                refreshOverview()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = t.message ?: "تعذر حذف الووركر.")
                }
            }
        }
    }

    fun updateDistribution(
        routingMode: DistributionRoutingMode,
        maxUsersPerWorker: Int,
        ecosystemCount: Int
    ) {
        val base = _uiState.value.gatewayUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusBanner = null) }
            try {
                val updated = effectiveApi.updateDistribution(
                    baseUrl = base,
                    payload = UpdateDistributionPayload(
                        routingMode = routingMode.apiValue,
                        defaultMaxUsersPerWorker = maxUsersPerWorker.coerceIn(1, 10000),
                        ecosystemCount = ecosystemCount.coerceIn(1, 3)
                    )
                )
                _uiState.update {
                    it.copy(
                        isMutating = false,
                        distribution = updated,
                        statusBanner = "تم حفظ إعدادات توزيع المستخدمين."
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = t.message ?: "تعذر تحديث التوزيع.")
                }
            }
        }
    }

    fun assignUserEcosystem(userId: String, ecosystemId: Int) {
        val base = _uiState.value.gatewayUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusBanner = null) }
            try {
                effectiveApi.assignUserEcosystem(base, userId, ecosystemId.coerceIn(1, 3))
                _uiState.update { state ->
                    state.copy(
                        isMutating = false,
                        users = state.users.map { u ->
                            if (u.id == userId) u.copy(ecosystemId = ecosystemId.coerceIn(1, 3)) else u
                        },
                        statusBanner = "تم نقل المستخدم إلى المنظومة $ecosystemId."
                    )
                }
                refreshOverview()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = t.message ?: "تعذر تغيير منظومة المستخدم.")
                }
            }
        }
    }

    fun deleteUserAccount(userId: String) {
        val base = _uiState.value.gatewayUrl
        viewModelScope.launch {
            _uiState.update { it.copy(isMutating = true, errorMessage = null, statusBanner = null) }
            try {
                effectiveApi.deleteUser(base, userId)
                _uiState.update { state ->
                    state.copy(
                        isMutating = false,
                        users = state.users.filterNot { it.id == userId },
                        stats = state.stats.copy(totalUsers = (state.stats.totalUsers - 1).coerceAtLeast(0)),
                        statusBanner = "تم حذف الحساب نهائيًا."
                    )
                }
                refreshOverview()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(isMutating = false, errorMessage = t.message ?: "تعذر حذف الحساب.")
                }
            }
        }
    }
}


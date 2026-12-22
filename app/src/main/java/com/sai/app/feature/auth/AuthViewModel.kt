package com.sai.app.feature.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sai.app.R
import com.sai.app.ai.ecosystem.BackendEcosystemRegistrar
import com.sai.app.ai.ecosystem.EcosystemAccountRegistrar
import com.sai.app.core.config.GatewayConfig
import com.sai.app.core.network.AuthSessionNoticeBus
import com.sai.app.data.auth.SupabaseAuthRepository
import com.sai.app.domain.auth.AuthRepository
import com.sai.app.domain.auth.AuthSessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val sessionState: AuthSessionState = AuthSessionState.Initializing,
    val isSigningIn: Boolean = false,
    val awaitingOAuthCallback: Boolean = false,
    val errorMessage: String? = null,
    @StringRes val errorMessageResId: Int? = null,
    val isConfigured: Boolean = true
)

class AuthViewModel(
    private val repository: AuthRepository = SupabaseAuthRepository(),
    private val ecosystemRegistrar: EcosystemAccountRegistrar = BackendEcosystemRegistrar()
) : ViewModel() {

    private var lastSyncedUserId: String? = null

    private val _uiState = MutableStateFlow(
        AuthUiState(
            sessionState = if (repository.isConfigured()) {
                AuthSessionState.Initializing
            } else {
                AuthSessionState.Unauthenticated
            },
            isConfigured = repository.isConfigured()
        )
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            AuthSessionNoticeBus.notices.collect { notice ->
                _uiState.update { it.copy(errorMessage = notice) }
            }
        }

        viewModelScope.launch {
            repository.sessionState
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            sessionState = AuthSessionState.Unauthenticated,
                            isSigningIn = false,
                            awaitingOAuthCallback = false,
                            errorMessage = error.message ?: "تعذر التحقق من جلسة المصادقة."
                        )
                    }
                }
                .collect { session ->
                    when (session) {
                        is AuthSessionState.Authenticated -> {
                            GatewayConfig.setCurrentUserId(session.userId)
                            if (lastSyncedUserId != session.userId) {
                                lastSyncedUserId = session.userId
                                launch {
                                    runCatching { ecosystemRegistrar.syncUserWorkerSlot(session.userId) }
                                }
                            }
                        }
                        is AuthSessionState.Unauthenticated -> {
                            lastSyncedUserId = null
                            GatewayConfig.setCurrentUserId(null)
                        }
                        else -> Unit
                    }

                    _uiState.update { current ->
                        when (session) {
                            is AuthSessionState.Authenticated -> current.copy(
                                sessionState = session,
                                isSigningIn = false,
                                awaitingOAuthCallback = false,
                                errorMessage = null,
                                errorMessageResId = null
                            )
                            is AuthSessionState.RefreshError -> current.copy(
                                sessionState = session,
                                isSigningIn = false,
                                errorMessage = session.message,
                                errorMessageResId = null
                            )
                            is AuthSessionState.Initializing -> current.copy(
                                sessionState = session
                            )
                            is AuthSessionState.Unauthenticated -> current.copy(
                                sessionState = session
                            )
                        }
                    }
                }
        }
    }

    fun startGoogleSignIn() {
        if (!repository.isConfigured()) {
            _uiState.update {
                it.copy(
                    isSigningIn = false,
                    awaitingOAuthCallback = false,
                    errorMessage = null,
                    errorMessageResId = R.string.login_not_configured
                )
            }
            return
        }
        if (_uiState.value.isSigningIn) return

        _uiState.update {
            it.copy(
                isSigningIn = true,
                awaitingOAuthCallback = true,
                errorMessage = null,
                errorMessageResId = null
            )
        }

        viewModelScope.launch {
            try {
                repository.signInWithGoogle()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isSigningIn = false,
                        awaitingOAuthCallback = false,
                        errorMessage = t.message ?: "تعذر بدء تسجيل الدخول عبر Google.",
                        errorMessageResId = null
                    )
                }
            }
        }
    }

    fun onOAuthDeepLinkError(isCancelled: Boolean, description: String?) {
        val message = when {
            isCancelled -> "تم إلغاء تسجيل الدخول عبر Google. يمكنك المحاولة مرة أخرى."
            !description.isNullOrBlank() -> description
            else -> "فشل إتمام تسجيل الدخول عبر Google."
        }
        _uiState.update {
            it.copy(
                isSigningIn = false,
                awaitingOAuthCallback = false,
                errorMessage = message,
                errorMessageResId = if (isCancelled) R.string.login_cancelled else null
            )
        }
    }

    fun onAppResumedWithoutCallback() {
        val current = _uiState.value
        if (current.awaitingOAuthCallback && current.sessionState !is AuthSessionState.Authenticated) {
            _uiState.update {
                it.copy(
                    isSigningIn = false,
                    awaitingOAuthCallback = false,
                    errorMessage = "تم إلغاء تسجيل الدخول عبر Google أو لم يكتمل الرجوع للتطبيق.",
                    errorMessageResId = R.string.login_cancelled
                )
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSigningIn = false,
                    awaitingOAuthCallback = false,
                    errorMessage = null,
                    errorMessageResId = null
                )
            }
            try {
                repository.signOut()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update { it.copy(errorMessage = t.message, errorMessageResId = null) }
            }
        }
    }

    fun deleteAccount(
        clearLocalStorage: suspend () -> Unit = {},
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSigningIn = false,
                    awaitingOAuthCallback = false,
                    errorMessage = null,
                    errorMessageResId = null
                )
            }
            val result = runCatching {
                repository.deleteAccountData().getOrThrow()
                clearLocalStorage()
                GatewayConfig.setCurrentUserId(null)
                GatewayConfig.resetCooldowns()
            }
            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        errorMessage = result.exceptionOrNull()?.message,
                        errorMessageResId = if (result.exceptionOrNull()?.message.isNullOrBlank()) {
                            R.string.settings_delete_account_error
                        } else null
                    )
                }
            }
            onResult(result)
        }
    }

    fun retrySessionRefresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, errorMessageResId = null) }
            try {
                repository.refreshSession()
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update { it.copy(errorMessage = t.message, errorMessageResId = null) }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, errorMessageResId = null) }
    }

    companion object {
        fun factory(repository: AuthRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AuthViewModel(repository) as T
                }
            }
    }
}

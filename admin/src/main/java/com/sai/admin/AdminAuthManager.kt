package com.sai.admin

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.auth.ExternalAuthAction
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.RefreshFailureCause
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

sealed interface AdminAuthState {
    data object Initializing : AdminAuthState
    data object Unauthenticated : AdminAuthState
    data class AuthenticatedOwner(val userId: String, val email: String) : AdminAuthState
    data class AccessDenied(val attemptedEmail: String) : AdminAuthState
    data class Error(val message: String) : AdminAuthState
}

interface AdminAuthGateway {
    val authState: Flow<AdminAuthState>
    suspend fun signInWithGoogle()
    suspend fun signOut()
    suspend fun currentAccessToken(forceRefresh: Boolean = false): String?
    fun handleDeepLink(intent: Intent)
}

object AdminSupabaseProvider {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val client: SupabaseClient by lazy {
        check(AdminConfig.isSupabaseConfigured) { "Supabase URL/anon key are not configured." }
        val prefs = appContext?.getSharedPreferences("sai_admin_auth", Context.MODE_PRIVATE)
        createSupabaseClient(
            supabaseUrl = AdminConfig.supabaseUrl,
            supabaseKey = AdminConfig.supabaseAnonKey
        ) {
            install(Auth) {
                scheme = "saiadmin"
                host = "auth"
                defaultRedirectUrl = "saiadmin://auth"
                flowType = FlowType.PKCE
                defaultExternalAuthAction = ExternalAuthAction.CustomTabs()
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
                sessionManager = AdminPrefsSessionManager(prefs)
                codeVerifierCache = AdminPrefsCodeVerifierCache(prefs)
            }
        }
    }
}

class SupabaseAdminAuthGateway : AdminAuthGateway {
    override val authState: Flow<AdminAuthState>
        get() {
            if (!AdminConfig.isSupabaseConfigured) {
                return flowOf(AdminAuthState.Unauthenticated)
            }
            return AdminSupabaseProvider.client.auth.sessionStatus.map { status ->
                when (status) {
                    is SessionStatus.Initializing -> AdminAuthState.Initializing
                    is SessionStatus.Authenticated -> {
                        val user = status.session.user
                        val email = user?.email?.trim().orEmpty()
                        if (AdminConfig.isAuthorizedOwnerEmail(email)) {
                            AdminAuthState.AuthenticatedOwner(
                                userId = user?.id.orEmpty(),
                                email = email
                            )
                        } else {
                            AdminAuthState.AccessDenied(attemptedEmail = email.ifEmpty { "unknown" })
                        }
                    }
                    is SessionStatus.NotAuthenticated -> AdminAuthState.Unauthenticated
                    is SessionStatus.RefreshFailure -> {
                        val msg = when (val cause = status.cause) {
                            is RefreshFailureCause.NetworkError ->
                                "تعذر الاتصال بخادم المصادقة."
                            is RefreshFailureCause.InternalServerError ->
                                "خطأ مصادقة: ${cause.exception.error}"
                        }
                        AdminAuthState.Error(msg)
                    }
                }
            }
        }

    override suspend fun signInWithGoogle() {
        check(AdminConfig.isSupabaseConfigured) { "إعدادات Supabase غير مكتملة." }
        AdminSupabaseProvider.client.auth.signInWith(
            provider = Google,
            redirectUrl = "saiadmin://auth"
        )
    }

    override suspend fun signOut() {
        if (!AdminConfig.isSupabaseConfigured) return
        try {
            AdminSupabaseProvider.client.auth.signOut()
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
        } finally {
            if (AdminSupabaseProvider.client.auth.currentSessionOrNull() != null) {
                runCatching { AdminSupabaseProvider.client.auth.clearSession() }
            }
        }
    }

    override suspend fun currentAccessToken(forceRefresh: Boolean): String? {
        if (!AdminConfig.isSupabaseConfigured) return null
        if (forceRefresh) {
            runCatching { AdminSupabaseProvider.client.auth.refreshCurrentSession() }
        }
        val session = AdminSupabaseProvider.client.auth.currentSessionOrNull() ?: return null
        if (!AdminConfig.isAuthorizedOwnerEmail(session.user?.email)) {
            signOut()
            return null
        }
        return AdminSupabaseProvider.client.auth.currentAccessTokenOrNull()
    }

    override fun handleDeepLink(intent: Intent) {
        if (!AdminConfig.isSupabaseConfigured) return
        val uri = intent.data ?: return
        if (uri.scheme == "saiadmin" && uri.host == "auth") {
            runCatching { AdminSupabaseProvider.client.handleDeeplinks(intent) }
        }
    }
}

private class AdminPrefsSessionManager(
    private val prefs: SharedPreferences?
) : SessionManager {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var memoryFallback: String? = null

    override suspend fun saveSession(session: UserSession) {
        val raw = json.encodeToString(session)
        if (prefs != null) prefs.edit().putString("session", raw).apply() else memoryFallback = raw
    }

    override suspend fun loadSession(): UserSession? {
        val raw = if (prefs != null) prefs.getString("session", null) else memoryFallback
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<UserSession>(raw) }.getOrNull()
    }

    override suspend fun deleteSession() {
        if (prefs != null) prefs.edit().remove("session").apply() else memoryFallback = null
    }
}

private class AdminPrefsCodeVerifierCache(
    private val prefs: SharedPreferences?
) : CodeVerifierCache {
    @Volatile
    private var memoryFallback: String? = null

    override suspend fun saveCodeVerifier(codeVerifier: String) {
        if (prefs != null) prefs.edit().putString("verifier", codeVerifier).apply() else memoryFallback = codeVerifier
    }

    override suspend fun loadCodeVerifier(): String? {
        return if (prefs != null) prefs.getString("verifier", null) else memoryFallback
    }

    override suspend fun deleteCodeVerifier() {
        if (prefs != null) prefs.edit().remove("verifier").apply() else memoryFallback = null
    }
}

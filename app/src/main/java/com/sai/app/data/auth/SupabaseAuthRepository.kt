package com.sai.app.data.auth

import com.sai.app.core.config.SupabaseConfig
import com.sai.app.domain.auth.AuthRepository
import com.sai.app.domain.auth.AuthSessionState
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.RefreshFailureCause
import io.github.jan.supabase.auth.status.SessionStatus
import io.ktor.client.request.delete
import io.ktor.client.request.header
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class SupabaseAuthRepository : AuthRepository {
    override fun isConfigured(): Boolean = SupabaseConfig.isConfigured

    override val sessionState: Flow<AuthSessionState>
        get() {
            if (!isConfigured()) return flowOf(AuthSessionState.Unauthenticated)
            return SupabaseProvider.client.auth.sessionStatus.map { status ->
                when (status) {
                    is SessionStatus.Initializing -> AuthSessionState.Initializing
                    is SessionStatus.Authenticated -> {
                        val user = status.session.user
                        val metadata = user?.userMetadata
                        val displayName = metadata?.get("full_name")?.jsonPrimitive?.contentOrNull
                            ?: metadata?.get("name")?.jsonPrimitive?.contentOrNull
                        AuthSessionState.Authenticated(
                            userId = user?.id.orEmpty(),
                            email = user?.email,
                            displayName = displayName
                        )
                    }
                    is SessionStatus.NotAuthenticated -> AuthSessionState.Unauthenticated
                    is SessionStatus.RefreshFailure -> {
                        val msg = when (val cause = status.cause) {
                            is RefreshFailureCause.NetworkError ->
                                "تعذر الاتصال بالخادم لتحديث الجلسة. تحقق من الاتصال بالإنترنت."
                            is RefreshFailureCause.InternalServerError ->
                                "حدث خطأ في خادم المصادقة أثناء تحديث الجلسة: ${cause.exception.error}"
                        }
                        AuthSessionState.RefreshError(msg)
                    }
                }
            }
        }

    override suspend fun signInWithGoogle() {
        check(isConfigured()) { "أكمل إعداد Supabase أولاً." }
        try {
            SupabaseProvider.client.auth.signInWith(
                provider = Google,
                redirectUrl = "sai://auth"
            )
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            throw IllegalStateException(mapAuthError(t), t)
        }
    }

    override suspend fun signOut() {
        if (!isConfigured()) return
        try {
            SupabaseProvider.client.auth.signOut()
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            // Fall through to local cleanup.
        } finally {
            if (SupabaseProvider.client.auth.currentSessionOrNull() != null) {
                runCatching { SupabaseProvider.client.auth.clearSession() }
            }
        }
    }

    override suspend fun refreshSession() {
        if (!isConfigured()) return
        SupabaseProvider.client.auth.refreshCurrentSession()
    }

    override suspend fun currentAccessToken(): String? {
        if (!isConfigured()) return null
        return SupabaseProvider.client.auth.currentAccessTokenOrNull()
    }

    override suspend fun deleteAccountData(): Result<Unit> = runCatching {
        val personalizationClient = com.sai.app.feature.settings.CloudflarePersonalizationClient()
        runCatching { personalizationClient.deleteAllUserData() }

        if (isConfigured()) {
            val token = currentAccessToken()
            val userId = SupabaseProvider.client.auth.currentUserOrNull()?.id
            if (!token.isNullOrBlank() && !userId.isNullOrBlank()) {
                val baseUrl = SupabaseConfig.url.trimEnd('/')
                val anonKey = SupabaseConfig.anonKey
                val http = com.sai.app.core.network.SaiHttpClientFactory.create(requestTimeoutMs = 15_000L)
                val ownerTables = listOf(
                    "sai_memories",
                    "sai_custom_instructions",
                    "sai_user_profiles",
                    "sai_server_memory_runs",
                    "conversations",
                    "user_settings"
                )
                try {
                    ownerTables.forEach { table ->
                        runCatching {
                            http.delete("$baseUrl/rest/v1/$table?owner_id=eq.$userId") {
                                header("apikey", anonKey)
                                header("Authorization", "Bearer $token")
                            }
                        }
                    }
                } finally {
                    http.close()
                }
            }
        }
        signOut()
    }

    private fun mapAuthError(t: Throwable): String {
        val raw = t.message.orEmpty()
        return when {
            raw.contains("provider is not enabled", ignoreCase = true) ->
                "مزود Google غير مفعّل في لوحة تحكم Supabase (Authentication > Providers > Google)."
            raw.contains("Unable to resolve host", ignoreCase = true) ||
                raw.contains("Failed to connect", ignoreCase = true) ||
                raw.contains("timeout", ignoreCase = true) ->
                "تعذر الاتصال بخادم المصادقة. تحقق من اتصال الإنترنت وحاول مرة أخرى."
            raw.isNotBlank() -> raw
            else -> "تعذر بدء تسجيل الدخول عبر Google."
        }
    }
}

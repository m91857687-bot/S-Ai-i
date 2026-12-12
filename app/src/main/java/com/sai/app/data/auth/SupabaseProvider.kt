package com.sai.app.data.auth

import android.content.Context
import android.content.SharedPreferences
import com.sai.app.core.config.SupabaseConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.CodeVerifierCache
import io.github.jan.supabase.auth.ExternalAuthAction
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object SupabaseProvider {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val client: SupabaseClient by lazy {
        check(SupabaseConfig.isConfigured) { "Supabase URL/anon key are not configured." }
        val prefs = appContext?.getSharedPreferences("sai_supabase_auth", Context.MODE_PRIVATE)
        createSupabaseClient(
            supabaseUrl = SupabaseConfig.url,
            supabaseKey = SupabaseConfig.anonKey
        ) {
            install(Auth) {
                scheme = "sai"
                host = "auth"
                defaultRedirectUrl = "sai://auth"
                flowType = FlowType.PKCE
                defaultExternalAuthAction = ExternalAuthAction.CustomTabs()
                autoLoadFromStorage = true
                autoSaveToStorage = true
                alwaysAutoRefresh = true
                sessionManager = SharedPrefsSessionManager(prefs)
                codeVerifierCache = SharedPrefsCodeVerifierCache(prefs)
            }
            install(Postgrest)
        }
    }
}

private class SharedPrefsSessionManager(
    private val prefs: SharedPreferences?
) : SessionManager {
    private val json = Json { ignoreUnknownKeys = true }
    @Volatile
    private var inMemoryFallback: String? = null

    override suspend fun saveSession(session: UserSession) {
        val raw = json.encodeToString(session)
        if (prefs != null) {
            prefs.edit().putString(KEY_SESSION, raw).apply()
        } else {
            inMemoryFallback = raw
        }
    }

    override suspend fun loadSession(): UserSession? {
        val raw = if (prefs != null) prefs.getString(KEY_SESSION, null) else inMemoryFallback
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<UserSession>(raw) }.getOrNull()
    }

    override suspend fun deleteSession() {
        if (prefs != null) {
            prefs.edit().remove(KEY_SESSION).apply()
        } else {
            inMemoryFallback = null
        }
    }

    private companion object {
        const val KEY_SESSION = "user_session_v1"
    }
}

private class SharedPrefsCodeVerifierCache(
    private val prefs: SharedPreferences?
) : CodeVerifierCache {
    @Volatile
    private var inMemoryFallback: String? = null

    override suspend fun saveCodeVerifier(codeVerifier: String) {
        if (prefs != null) {
            prefs.edit().putString(KEY_VERIFIER, codeVerifier).apply()
        } else {
            inMemoryFallback = codeVerifier
        }
    }

    override suspend fun loadCodeVerifier(): String? {
        return if (prefs != null) prefs.getString(KEY_VERIFIER, null) else inMemoryFallback
    }

    override suspend fun deleteCodeVerifier() {
        if (prefs != null) {
            prefs.edit().remove(KEY_VERIFIER).apply()
        } else {
            inMemoryFallback = null
        }
    }

    private companion object {
        const val KEY_VERIFIER = "pkce_code_verifier_v1"
    }
}

package com.sai.app.core.network

import android.util.Base64
import android.util.Log
import com.sai.app.core.config.SupabaseConfig
import com.sai.app.data.auth.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

interface AccessTokenProvider {
    suspend fun getAccessToken(forceRefresh: Boolean = false): String?
    suspend fun clearLocalSession(reason: String? = null) {}
}

object AuthSessionNoticeBus {
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    fun emit(message: String) {
        if (message.isNotBlank()) {
            _notices.tryEmit(message)
        }
    }
}

object SafeAuthDiagnostics {
    private const val TAG = "SAI_AUTH_DIAG"

    fun log(message: String) {
        runCatching { Log.i(TAG, message) }
    }

    fun isUsableBearerToken(token: String?): Boolean {
        val clean = token?.trim() ?: return false
        if (clean.isEmpty()) return false
        if (clean.equals("null", ignoreCase = true) || clean.equals("undefined", ignoreCase = true)) {
            return false
        }
        return !clean.any { it.isWhitespace() }
    }

    fun isValidJwtFormat(token: String?): Boolean {
        if (!isUsableBearerToken(token)) return false
        val parts = token!!.trim().split('.')
        return parts.size == 3 && parts.all { it.isNotEmpty() }
    }

    fun extractJwtExpiryEpochSeconds(jwt: String): Long? {
        if (!isValidJwtFormat(jwt)) return null
        return runCatching {
            val payloadPart = jwt.split('.')[1]
            val decodedBytes = Base64.decode(
                payloadPart,
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val payloadJson = Json.parseToJsonElement(String(decodedBytes, Charsets.UTF_8)).jsonObject
            payloadJson["exp"]?.jsonPrimitive?.longOrNull
        }.getOrNull()
    }

    fun isExpiredOrExpiringSoon(
        jwt: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        leewaySec: Long = 60L
    ): Boolean {
        val exp = extractJwtExpiryEpochSeconds(jwt) ?: return false
        return nowEpochSec >= (exp - leewaySec)
    }
}

object SupabaseAccessTokenProvider : AccessTokenProvider {
    override suspend fun getAccessToken(forceRefresh: Boolean): String? {
        if (!SupabaseConfig.isConfigured) {
            SafeAuthDiagnostics.log("Auth session exists: false | SupabaseConfig.isConfigured=false")
            return null
        }

        val auth = runCatching {
            SupabaseProvider.client.auth.also { it.awaitInitialization() }
        }.getOrNull() ?: run {
            SafeAuthDiagnostics.log("Auth session exists: false | Supabase auth initialization failed")
            return null
        }

        val sessionBefore = auth.currentSessionOrNull()
        val sessionExists = sessionBefore != null
        val initialToken = auth.currentAccessTokenOrNull()?.trim()
        val initialValid = SafeAuthDiagnostics.isValidJwtFormat(initialToken)
        val initialExpired = if (initialValid && initialToken != null) {
            SafeAuthDiagnostics.isExpiredOrExpiringSoon(initialToken)
        } else {
            false
        }

        var refreshAttempted = false
        var refreshSucceeded = false

        val needsRefresh = sessionExists && (forceRefresh || !initialValid || initialExpired)
        if (needsRefresh) {
            refreshAttempted = true
            refreshSucceeded = runCatching {
                auth.refreshCurrentSession()
                true
            }.getOrDefault(false)
        }

        val resolvedToken = auth.currentAccessTokenOrNull()?.trim()
        val tokenValid = SafeAuthDiagnostics.isValidJwtFormat(resolvedToken)
        val expSec = if (tokenValid && resolvedToken != null) {
            SafeAuthDiagnostics.extractJwtExpiryEpochSeconds(resolvedToken)
        } else {
            null
        }
        val expiredNow = if (tokenValid && resolvedToken != null) {
            SafeAuthDiagnostics.isExpiredOrExpiringSoon(resolvedToken, leewaySec = 0L)
        } else {
            false
        }

        SafeAuthDiagnostics.log(
            buildString {
                append("Auth session exists: ").append(sessionExists)
                append(" | Access token exists: ").append(tokenValid)
                append(" | Access token length: ").append(if (tokenValid) resolvedToken?.length ?: 0 else 0)
                append(" | Token expEpochSec: ").append(expSec ?: -1L)
                append(" | Token expired: ").append(expiredNow)
                append(" | Refresh attempted: ").append(refreshAttempted)
                append(" | Refresh succeeded: ").append(refreshSucceeded)
            }
        )

        return resolvedToken?.takeIf { tokenValid }
    }

    override suspend fun clearLocalSession(reason: String?) {
        reason?.takeIf { it.isNotBlank() }?.let { AuthSessionNoticeBus.emit(it) }
        if (!SupabaseConfig.isConfigured) return
        runCatching { SupabaseProvider.client.auth.clearSession() }
        SafeAuthDiagnostics.log("Local Supabase session cleared after 401/invalid session")
    }
}

object SaiHttpClientFactory {
    val defaultJson: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    fun create(
        engine: HttpClientEngine? = null,
        requestTimeoutMs: Long = 90_000L,
        connectTimeoutMs: Long = 20_000L
    ): HttpClient {
        return HttpClient(engine ?: Android.create()) {
            install(ContentNegotiation) {
                json(defaultJson)
            }
            install(HttpTimeout) {
                connectTimeoutMillis = connectTimeoutMs
                requestTimeoutMillis = requestTimeoutMs
                socketTimeoutMillis = requestTimeoutMs
            }
            expectSuccess = false
        }
    }
}

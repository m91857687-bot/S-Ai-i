package com.sai.app.ai.ecosystem

import com.sai.app.core.config.GatewayConfig
import com.sai.app.core.config.SupabaseConfig
import com.sai.app.core.network.AccessTokenProvider
import com.sai.app.core.network.SafeAuthDiagnostics
import com.sai.app.core.network.SaiHttpClientFactory
import com.sai.app.core.network.SupabaseAccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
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

@Serializable
private data class EnsureEcosystemRequest(
    val source: String = "android_google_login"
)

@Serializable
private data class AssignWorkerSlotRpcRequest(
    val p_worker_count: Int,
    val p_max_users_per_worker: Int
)

interface EcosystemAccountRegistrar {
    suspend fun ensureAssignedOnBackend()
    suspend fun syncUserWorkerSlot(userId: String): Int? = null
}

/**
 * Syncs authenticated users with Supabase RPC `assign_my_worker_slot` (System #2: fixed user cap
 * per Worker account, default 30) and backend ecosystem registration.
 * Falls back cleanly if the SQL RPC has not been applied yet.
 */
class BackendEcosystemRegistrar(
    private val endpointUrlProvider: () -> String = { GatewayConfig.ecosystemSyncUrl },
    private val supabaseUrlProvider: () -> String = { SupabaseConfig.url },
    private val supabaseAnonKeyProvider: () -> String = { SupabaseConfig.anonKey },
    engine: HttpClientEngine? = null,
    private val tokenProvider: AccessTokenProvider = SupabaseAccessTokenProvider
) : EcosystemAccountRegistrar {

    private val json = SaiHttpClientFactory.defaultJson
    private val client: HttpClient = SaiHttpClientFactory.create(engine = engine, requestTimeoutMs = 20_000L)

    override suspend fun ensureAssignedOnBackend() {
        val url = endpointUrlProvider().trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) return

        val token = resolveUsableToken() ?: return
        try {
            val payload = json.encodeToString(EnsureEcosystemRequest.serializer(), EnsureEcosystemRequest())
            val response = client.post(url) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody(payload)
            }
            SafeAuthDiagnostics.log("Endpoint: $url | Authorization header attached: true | Token length: ${token.length} | HTTP: ${response.status.value}")
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            // Non-blocking.
        }
    }

    override suspend fun syncUserWorkerSlot(userId: String): Int? {
        val cleanUid = userId.trim()
        if (cleanUid.isEmpty()) return null
        GatewayConfig.setCurrentUserId(cleanUid)

        val sbUrl = supabaseUrlProvider().trim().trimEnd('/')
        val sbKey = supabaseAnonKeyProvider().trim()
        if (!sbUrl.startsWith("https://") || sbKey.isEmpty()) {
            return GatewayConfig.assignedWorkerSlot
        }

        val token = resolveUsableToken() ?: return GatewayConfig.assignedWorkerSlot
        val workerCount = GatewayConfig.allWorkerUrls.size.coerceAtLeast(1)
        val cap = GatewayConfig.maxUsersPerWorker.coerceAtLeast(1)
        val rpcUrl = "$sbUrl/rest/v1/rpc/assign_my_worker_slot"

        return try {
            val bodyJson = json.encodeToString(
                AssignWorkerSlotRpcRequest.serializer(),
                AssignWorkerSlotRpcRequest(
                    p_worker_count = workerCount,
                    p_max_users_per_worker = cap
                )
            )
            val response = client.post(rpcUrl) {
                contentType(ContentType.Application.Json)
                header("apikey", sbKey)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody(bodyJson)
            }
            if (response.status.isSuccess()) {
                val raw = response.bodyAsText().trim().removeSurrounding("\"")
                val assigned = raw.toIntOrNull()
                if (assigned != null && assigned >= 1) {
                    GatewayConfig.setAssignedWorkerSlot(cleanUid, assigned)
                    assigned
                } else {
                    GatewayConfig.assignedWorkerSlot
                }
            } else {
                GatewayConfig.assignedWorkerSlot
            }
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            GatewayConfig.assignedWorkerSlot
        }
    }

    private suspend fun resolveUsableToken(): String? {
        val rawToken = tokenProvider.getAccessToken(forceRefresh = false)
        if (SafeAuthDiagnostics.isUsableBearerToken(rawToken)) return rawToken!!.trim()
        val refreshed = tokenProvider.getAccessToken(forceRefresh = true)
        return if (SafeAuthDiagnostics.isUsableBearerToken(refreshed)) refreshed!!.trim() else null
    }
}

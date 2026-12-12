package com.sai.app.ai.files

import com.sai.app.BuildConfig
import com.sai.app.ai.orchestrator.OrchestratorException
import com.sai.app.ai.orchestrator.OrchestratorNotConfiguredException
import com.sai.app.core.config.GatewayConfig
import com.sai.app.core.network.AccessTokenProvider
import com.sai.app.core.network.SafeAuthDiagnostics
import com.sai.app.core.network.SaiHttpClientFactory
import com.sai.app.core.network.SupabaseAccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.io.IOException

@Serializable
data class FileEngineInspectRequest(
    val fileName: String,
    val mimeType: String,
    val base64Data: String,
    val operation: String = "INSPECT"
)

@Serializable
data class FileEngineInspectResponse(
    val success: Boolean = false,
    val attachmentId: String? = null,
    val extractedTextPreview: String? = null,
    val archiveEntries: List<String> = emptyList(),
    val error: String? = null
)

interface FileEngineGateway {
    fun isConfigured(): Boolean
    suspend fun inspectDocument(fileName: String, mimeType: String, base64Data: String): FileEngineInspectResponse
    suspend fun downloadFile(downloadUrl: String): ByteArray
}

/**
 * Client for document inspection and file engine endpoints with multi-worker automatic failover.
 */
class CloudflareFileEngineClient(
    private val endpointUrlProvider: (() -> String)? = null,
    engine: HttpClientEngine? = null,
    private val tokenProvider: AccessTokenProvider = SupabaseAccessTokenProvider,
    private val poolBaseUrlsProvider: (() -> List<String>)? = null
) : FileEngineGateway {

    private val json = SaiHttpClientFactory.defaultJson
    private val client: HttpClient = SaiHttpClientFactory.create(engine = engine, requestTimeoutMs = 90_000L)

    private fun resolveTargetBaseUrls(): List<String> {
        poolBaseUrlsProvider?.let { provider ->
            return provider().map { it.trim().trimEnd('/') }.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        }
        endpointUrlProvider?.let { provider ->
            val single = provider().trim().trimEnd('/')
            return if (single.startsWith("https://") || single.startsWith("http://")) listOf(single) else emptyList()
        }
        val explicitOverride = BuildConfig.SAI_FILE_ENGINE_URL.trim().trimEnd('/')
        if (explicitOverride.isNotEmpty()) return listOf(explicitOverride)
        return GatewayConfig.selectCandidateBaseUrls()
    }

    override fun isConfigured(): Boolean = resolveTargetBaseUrls().isNotEmpty()

    private suspend fun resolveValidToken(forceRefresh: Boolean): String? {
        val candidate = tokenProvider.getAccessToken(forceRefresh)
        if (SafeAuthDiagnostics.isUsableBearerToken(candidate)) return candidate!!.trim()
        if (!forceRefresh) {
            val refreshed = tokenProvider.getAccessToken(true)
            if (SafeAuthDiagnostics.isUsableBearerToken(refreshed)) return refreshed!!.trim()
        }
        return null
    }

    override suspend fun inspectDocument(
        fileName: String,
        mimeType: String,
        base64Data: String
    ): FileEngineInspectResponse {
        val targets = resolveTargetBaseUrls()
        if (targets.isEmpty()) {
            throw OrchestratorNotConfiguredException("خدمة معالجة الملفات (File Engine) غير مربوطة بعد.")
        }

        val payload = json.encodeToString(
            FileEngineInspectRequest.serializer(),
            FileEngineInspectRequest(fileName = fileName, mimeType = mimeType, base64Data = base64Data)
        )
        var token = resolveValidToken(forceRefresh = false)
        if (token == null) {
            SafeAuthDiagnostics.log("API Base URL: ${GatewayConfig.apiBaseUrl} | Authorization header attached: false | Token missing before FileEngine POST")
            tokenProvider.clearLocalSession("انتهت جلسة الدخول. يرجى تسجيل الدخول مرة أخرى.")
            throw OrchestratorException("تعذر التحقق من جلسة الدخول (401).")
        }

        var lastFailure: OrchestratorException? = null
        val trackPoolHealth = endpointUrlProvider == null

        for ((index, rawTarget) in targets.withIndex()) {
            val base = if (endpointUrlProvider != null || rawTarget.endsWith("/v1/files") || rawTarget.endsWith("/inspect")) {
                rawTarget
            } else {
                GatewayConfig.resolveServiceEndpoint("", "/v1/files", rawTarget)
            }
            val inspectUrl = if (base.endsWith("/inspect")) base else "$base/inspect"
            val hasNext = index < targets.lastIndex

            try {
                var response = client.post(inspectUrl) {
                    contentType(ContentType.Application.Json)
                    header(HttpHeaders.Authorization, "Bearer $token")
                    setBody(payload)
                }
                SafeAuthDiagnostics.log("Endpoint: $inspectUrl | Authorization header attached: true | Token length: ${token!!.length} | HTTP: ${response.status.value}")
                if (response.status.value == 401) {
                    val refreshed = resolveValidToken(forceRefresh = true)
                    if (refreshed != null) {
                        token = refreshed
                        response = client.post(inspectUrl) {
                            contentType(ContentType.Application.Json)
                            header(HttpHeaders.Authorization, "Bearer $refreshed")
                            setBody(payload)
                        }
                        SafeAuthDiagnostics.log("Endpoint: $inspectUrl (retry) | HTTP: ${response.status.value}")
                    }
                }
                val parsed = runCatching {
                    json.decodeFromString(FileEngineInspectResponse.serializer(), response.bodyAsText())
                }.getOrNull()
                if (response.status.value == 401) {
                    val msg = "تعذر التحقق من جلسة الدخول (401)."
                    tokenProvider.clearLocalSession(msg)
                    throw OrchestratorException(parsed?.error ?: msg)
                }
                if (!response.status.isSuccess() || parsed == null || !parsed.success) {
                    val errMsg = parsed?.error ?: "تعذرت معالجة الملف عبر File Engine."
                    val quotaFail = response.status.value == 429 || response.status.value == 402 ||
                        GatewayConfig.isQuotaOrRateLimitMessage(errMsg)
                    val failoverEligible = GatewayConfig.isFailoverHttpStatus(response.status.value) || quotaFail
                    if (trackPoolHealth && failoverEligible) GatewayConfig.markWorkerFailure(rawTarget, errMsg, quotaFail)
                    if (failoverEligible && hasNext) { lastFailure = OrchestratorException(errMsg); continue }
                    throw OrchestratorException(errMsg)
                }
                if (trackPoolHealth) GatewayConfig.markWorkerSuccess(rawTarget)
                return parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: OrchestratorException) {
                throw e
            } catch (e: IOException) {
                val err = OrchestratorException(e.message ?: "تعذرت معالجة الملف.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: Exception) {
                throw OrchestratorException(e.message ?: "تعذرت معالجة الملف.", e)
            }
        }

        throw lastFailure ?: OrchestratorException("تعذرت معالجة الملف عبر File Engine.")
    }

    override suspend fun downloadFile(downloadUrl: String): ByteArray {
        val clean = downloadUrl.trim()
        require(clean.startsWith("https://") || clean.startsWith("http://")) {
            "رابط الملف غير صالح"
        }
        return try {
            var token = resolveValidToken(forceRefresh = false)
            if (token == null) {
                tokenProvider.clearLocalSession("انتهت جلسة الدخول. يرجى تسجيل الدخول مرة أخرى.")
                throw OrchestratorException("تعذر التحقق من جلسة الدخول (401).")
            }
            var response = client.get(clean) {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            if (response.status.value == 401) {
                val refreshed = resolveValidToken(forceRefresh = true)
                if (refreshed != null) {
                    token = refreshed
                    response = client.get(clean) {
                        header(HttpHeaders.Authorization, "Bearer $refreshed")
                    }
                }
            }
            if (response.status.value == 401) {
                tokenProvider.clearLocalSession("تعذر التحقق من جلسة الدخول (401).")
                throw OrchestratorException("تعذر التحقق من جلسة الدخول (401).")
            }
            if (!response.status.isSuccess()) {
                throw OrchestratorException("تعذر تنزيل الملف (HTTP ${response.status.value}).")
            }
            val bytes = response.bodyAsBytes()
            if (bytes.isEmpty()) throw OrchestratorException("الملف الذي تم تنزيله فارغ.")
            bytes
        } catch (e: CancellationException) {
            throw e
        } catch (e: OrchestratorException) {
            throw e
        } catch (e: Exception) {
            throw OrchestratorException(e.message ?: "تعذر تنزيل الملف.", e)
        }
    }
}

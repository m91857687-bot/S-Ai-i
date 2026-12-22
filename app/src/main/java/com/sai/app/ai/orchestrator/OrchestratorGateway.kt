package com.sai.app.ai.orchestrator

import com.sai.app.core.config.GatewayConfig
import com.sai.app.core.network.AccessTokenProvider
import com.sai.app.core.network.SafeAuthDiagnostics
import com.sai.app.core.network.SaiHttpClientFactory
import com.sai.app.core.network.SupabaseAccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

open class OrchestratorException(
    val userMessage: String,
    cause: Throwable? = null
) : Exception(userMessage, cause)

class OrchestratorNotConfiguredException(
    userMessage: String
) : OrchestratorException(userMessage)

@kotlinx.serialization.Serializable
data class HealthCheckResponse(
    val success: Boolean = false,
    val service: String? = null,
    val status: String? = null,
    val mode: String? = null,
    val developer: String? = null
)

@kotlinx.serialization.Serializable
data class ReportSubmissionRequest(
    val conversationId: String? = null,
    val messageId: Long,
    val reason: String,
    val details: String = "",
    val messageExcerpt: String? = null
)

interface OrchestratorGateway {
    fun isConfigured(): Boolean
    suspend fun checkHealth(): HealthCheckResponse = HealthCheckResponse(success = false)
    suspend fun checkWorkerHealth(baseUrl: String): HealthCheckResponse = checkHealth()
    suspend fun orchestrate(request: OrchestrateRequest): OrchestrateResponse
    suspend fun downloadArtifact(url: String): ByteArray
    suspend fun submitReport(
        conversationId: String?,
        messageId: Long,
        reason: String,
        details: String,
        messageExcerpt: String? = null
    ): Boolean = false
}

class CloudflareOrchestratorClient(
    private val endpointUrlProvider: (() -> String)? = null,
    engine: HttpClientEngine? = null,
    private val tokenProvider: AccessTokenProvider = SupabaseAccessTokenProvider,
    private val poolBaseUrlsProvider: (() -> List<String>)? = null
) : OrchestratorGateway {

    private val json = SaiHttpClientFactory.defaultJson
    private val client: HttpClient = SaiHttpClientFactory.create(engine = engine, requestTimeoutMs = 120_000L)

    private fun resolveTargetBaseUrls(): List<String> {
        poolBaseUrlsProvider?.let { provider ->
            return provider().map { it.trim().trimEnd('/') }.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        }
        endpointUrlProvider?.let { provider ->
            val single = provider().trim().trimEnd('/')
            return if (single.startsWith("https://") || single.startsWith("http://")) listOf(single) else emptyList()
        }
        return GatewayConfig.selectCandidateBaseUrls()
    }

    override fun isConfigured(): Boolean = resolveTargetBaseUrls().isNotEmpty()

    override suspend fun checkHealth(): HealthCheckResponse {
        val first = resolveTargetBaseUrls().firstOrNull()
            ?: throw OrchestratorNotConfiguredException("رابط الخادم غير مضبوط.")
        return checkWorkerHealth(first)
    }

    override suspend fun checkWorkerHealth(baseUrl: String): HealthCheckResponse {
        val endpoint = resolveHealthUrl(baseUrl)
        if (endpoint.isEmpty()) {
            throw OrchestratorNotConfiguredException("رابط الخادم غير مضبوط.")
        }
        return try {
            val response = client.get(endpoint)
            val rawBody = response.bodyAsText()
            val parsed = runCatching {
                json.decodeFromString(HealthCheckResponse.serializer(), rawBody)
            }.getOrNull()
            if (!response.status.isSuccess() || parsed == null) {
                throw OrchestratorException("تعذر التحقق من حالة الخادم (HTTP ${response.status.value}).")
            }
            if (parsed.success) {
                GatewayConfig.markWorkerSuccess(baseUrl)
            }
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (e: OrchestratorException) {
            GatewayConfig.markWorkerFailure(baseUrl, e.userMessage, isQuotaOrRateLimit = false)
            throw e
        } catch (e: Exception) {
            val err = OrchestratorException("تعذر الوصول إلى نقطة فحص الخادم.", e)
            GatewayConfig.markWorkerFailure(baseUrl, e.message ?: err.userMessage, isQuotaOrRateLimit = false)
            throw err
        }
    }

    override suspend fun orchestrate(request: OrchestrateRequest): OrchestrateResponse {
        val targets = resolveTargetBaseUrls()
        if (targets.isEmpty()) {
            throw OrchestratorNotConfiguredException(
                "خدمة الذكاء الاصطناعي الموحّدة غير مربوطة بعد. أضف رابط البوابة السحابية (SAI_ORCHESTRATOR_URL) لتشغيل المحادثة والصور والملفات."
            )
        }

        val encoded = json.encodeToString(OrchestrateRequest.serializer(), request)
        var token = tokenProvider.getAccessToken(forceRefresh = false)
            ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
            ?: tokenProvider.getAccessToken(forceRefresh = true)
                ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }

        if (token.isNullOrBlank()) {
            SafeAuthDiagnostics.log(
                "API Base URL: ${GatewayConfig.apiBaseUrl} | Targets: ${targets.size} | Authorization header attached: false | Reason: missing local access token"
            )
            val msg = "لا توجد جلسة دخول نشطة حاليًا. أعد تسجيل الدخول بحساب Google وحاول مرة أخرى."
            tokenProvider.clearLocalSession(msg)
            throw OrchestratorException(msg)
        }

        var lastFailure: OrchestratorException? = null
        val trackPoolHealth = endpointUrlProvider == null

        for ((index, rawTarget) in targets.withIndex()) {
            val endpoint = resolveOrchestrateUrl(rawTarget)
            val hasNext = index < targets.lastIndex
            try {
                SafeAuthDiagnostics.log(
                    "Worker[${index + 1}/${targets.size}]: $endpoint | Authorization header attached: true | Access token length: ${token!!.length}"
                )
                var response = postJson(endpoint, encoded, token)
                SafeAuthDiagnostics.log("Endpoint: $endpoint | Response: ${response.status.value}")

                if (response.status.value == 401) {
                    val refreshed = tokenProvider.getAccessToken(forceRefresh = true)
                        ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
                    if (!refreshed.isNullOrBlank()) {
                        token = refreshed
                        SafeAuthDiagnostics.log("Retrying Endpoint: $endpoint after refresh | Access token length: ${refreshed.length}")
                        response = postJson(endpoint, encoded, refreshed)
                        SafeAuthDiagnostics.log("Retry Endpoint: $endpoint | Response: ${response.status.value}")
                    }
                }

                val rawBody = response.bodyAsText()
                val parsed = runCatching {
                    json.decodeFromString(OrchestrateResponse.serializer(), rawBody)
                }.getOrNull()

                if (response.status.value == 401) {
                    val serverErr = parsed?.error?.trim().orEmpty()
                    val detail = if (serverErr.isNotEmpty()) " - $serverErr" else ""
                    val msg = "تعذر التحقق من جلسة الدخول (401$detail). أعد تسجيل الدخول بحساب Google وحاول مرة أخرى."
                    tokenProvider.clearLocalSession(msg)
                    throw OrchestratorException(msg)
                }

                if (response.status.value == 403) {
                    val serverErr = parsed?.error?.trim().orEmpty()
                    val message = when {
                        serverErr.isEmpty() || serverErr.equals("Forbidden", ignoreCase = true) ->
                            "رفض خادم S AI الطلب (403 Forbidden). تحقق من إعدادات الخادم."
                        serverErr.any { it in '\u0600'..'\u06FF' } -> serverErr
                        else -> "رفض الخادم الطلب (403: $serverErr)."
                    }
                    throw OrchestratorException(message)
                }

                if (!response.status.isSuccess()) {
                    val errText = parsed?.error?.takeIf { it.isNotBlank() }
                    val quotaFail = response.status.value == 429 ||
                        response.status.value == 402 ||
                        GatewayConfig.isQuotaOrRateLimitMessage(errText)
                    val failoverEligible = GatewayConfig.isFailoverHttpStatus(response.status.value) || quotaFail
                    val msg = errText ?: "تعذر إتمام الطلب من خادم S AI (HTTP ${response.status.value})."
                    if (trackPoolHealth && failoverEligible) {
                        GatewayConfig.markWorkerFailure(rawTarget, msg, quotaFail)
                    }
                    if (failoverEligible && hasNext) {
                        SafeAuthDiagnostics.log("Failing over from $endpoint (HTTP ${response.status.value}) to next worker...")
                        lastFailure = OrchestratorException(msg)
                        continue
                    }
                    throw OrchestratorException(msg)
                }

                if (parsed == null) {
                    val msg = "استجابة غير صالحة من خادم S AI."
                    if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, msg, false)
                    if (hasNext) {
                        lastFailure = OrchestratorException(msg)
                        continue
                    }
                    throw OrchestratorException(msg)
                }

                if (!parsed.success) {
                    val errText = parsed.error?.takeIf { it.isNotBlank() } ?: "تعذر تنفيذ الطلب في خادم S AI."
                    val quotaFail = GatewayConfig.isQuotaOrRateLimitMessage(errText)
                    if (trackPoolHealth && quotaFail) {
                        GatewayConfig.markWorkerFailure(rawTarget, errText, true)
                    }
                    if (quotaFail && hasNext) {
                        lastFailure = OrchestratorException(errText)
                        continue
                    }
                    throw OrchestratorException(errText)
                }

                val hasContent = !parsed.replyText.isNullOrBlank() ||
                    parsed.generatedImages.isNotEmpty() ||
                    parsed.generatedFiles.isNotEmpty()
                if (!hasContent) {
                    throw OrchestratorException("عاد S AI باستجابة فارغة. حاول مرة أخرى.")
                }

                if (trackPoolHealth) {
                    GatewayConfig.markWorkerSuccess(rawTarget)
                }
                return parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: OrchestratorException) {
                throw e
            } catch (e: HttpRequestTimeoutException) {
                val err = OrchestratorException("انتهت مهلة الاتصال بـ S AI. تحقق من الشبكة وأعد المحاولة.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: SocketTimeoutException) {
                val err = OrchestratorException("استغرقت المعالجة وقتًا أطول من المعتاد. أعد المحاولة.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: UnknownHostException) {
                val err = OrchestratorException("تعذر الوصول إلى خادم S AI. تأكد من اتصال الإنترنت.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: IOException) {
                val err = OrchestratorException("حدث خطأ في الشبكة أثناء الاتصال بـ S AI.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: Exception) {
                throw OrchestratorException(
                    e.message?.takeIf { it.isNotBlank() } ?: "حدث خطأ غير متوقع أثناء معالجة الطلب.",
                    e
                )
            }
        }

        throw lastFailure ?: OrchestratorException("تعذر إتمام الطلب من خوادم S AI المتاحة.")
    }

    override suspend fun downloadArtifact(url: String): ByteArray {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
            "رابط تنزيل غير صالح"
        }
        return try {
            var token = tokenProvider.getAccessToken(forceRefresh = false)
            var response = client.get(cleanUrl) {
                if (!token.isNullOrBlank()) {
                    header(HttpHeaders.Authorization, "Bearer $token")
                }
            }
            if (response.status.value in setOf(401, 403)) {
                val refreshed = tokenProvider.getAccessToken(forceRefresh = true)
                if (!refreshed.isNullOrBlank()) {
                    token = refreshed
                    response = client.get(cleanUrl) {
                        header(HttpHeaders.Authorization, "Bearer $refreshed")
                    }
                }
            }
            if (!response.status.isSuccess()) {
                throw OrchestratorException("تعذر تنزيل الملف الناتج (HTTP ${response.status.value}).")
            }
            val bytes = response.bodyAsBytes()
            if (bytes.isEmpty()) {
                throw OrchestratorException("عاد الخادم بملف فارغ.")
            }
            bytes
        } catch (e: CancellationException) {
            throw e
        } catch (e: OrchestratorException) {
            throw e
        } catch (e: Exception) {
            throw OrchestratorException(
                e.message?.takeIf { it.isNotBlank() } ?: "تعذر تنزيل الملف الناتج.",
                e
            )
        }
    }

    override suspend fun submitReport(
        conversationId: String?,
        messageId: Long,
        reason: String,
        details: String,
        messageExcerpt: String?
    ): Boolean {
        val target = resolveTargetBaseUrls().firstOrNull() ?: return false
        val endpoint = resolveReportsUrl(target)
        if (endpoint.isEmpty()) return false
        val token = tokenProvider.getAccessToken(forceRefresh = false)
            ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
            ?: return false
        return try {
            val payload = json.encodeToString(
                ReportSubmissionRequest.serializer(),
                ReportSubmissionRequest(
                    conversationId = conversationId,
                    messageId = messageId,
                    reason = reason.trim(),
                    details = details.trim(),
                    messageExcerpt = messageExcerpt?.take(600)
                )
            )
            postJson(endpoint, payload, token).status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun postJson(url: String, body: String, token: String?): HttpResponse {
        return client.post(url) {
            contentType(ContentType.Application.Json)
            if (SafeAuthDiagnostics.isUsableBearerToken(token)) {
                header(HttpHeaders.Authorization, "Bearer ${token!!.trim()}")
            }
            setBody(body)
        }
    }

    companion object {
        fun resolveOrchestrateUrl(baseUrl: String): String {
            val clean = baseUrl.trim().trimEnd('/')
            if (clean.isEmpty()) return ""
            return if (clean.endsWith("/v1/orchestrate")) clean else "$clean/v1/orchestrate"
        }

        fun resolveHealthUrl(endpointOrBaseUrl: String): String {
            val clean = endpointOrBaseUrl.trim().trimEnd('/')
            if (clean.isEmpty()) return ""
            val base = clean.removeSuffix("/v1/orchestrate").trimEnd('/')
            return if (base.endsWith("/health")) base else "$base/health"
        }

        fun resolveReportsUrl(endpointOrBaseUrl: String): String {
            val clean = endpointOrBaseUrl.trim().trimEnd('/')
            if (clean.isEmpty()) return ""
            val base = clean.removeSuffix("/v1/orchestrate").trimEnd('/')
            return if (base.endsWith("/v1/reports")) base else "$base/v1/reports"
        }
    }
}

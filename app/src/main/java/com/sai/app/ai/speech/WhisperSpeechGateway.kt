package com.sai.app.ai.speech

import android.util.Base64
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
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

@Serializable
data class TranscriptionRequest(
    val audioBase64: String,
    val mimeType: String,
    val fileName: String,
    val languageHint: String? = null
)

@Serializable
data class TranscriptionResponse(
    val success: Boolean = false,
    val text: String? = null,
    val detectedLanguage: String? = null,
    val error: String? = null
)

data class TranscriptionResult(
    val text: String,
    val detectedLanguage: String? = null
)

interface SpeechTranscriptionGateway {
    fun isConfigured(): Boolean
    suspend fun transcribe(audioFile: File, mimeType: String, languageHint: String? = null): TranscriptionResult
}

/**
 * Client for Whisper Large V3 Turbo speech-to-text endpoint with automatic multi-worker failover.
 */
class CloudflareWhisperClient(
    private val endpointUrlProvider: (() -> String)? = null,
    engine: HttpClientEngine? = null,
    private val tokenProvider: AccessTokenProvider = SupabaseAccessTokenProvider,
    private val poolBaseUrlsProvider: (() -> List<String>)? = null
) : SpeechTranscriptionGateway {

    private val json = SaiHttpClientFactory.defaultJson
    private val client: HttpClient = SaiHttpClientFactory.create(engine = engine, requestTimeoutMs = 75_000L)

    private fun resolveTargetBaseUrls(): List<String> {
        poolBaseUrlsProvider?.let { provider ->
            return provider().map { it.trim().trimEnd('/') }.filter { it.startsWith("https://") || it.startsWith("http://") }.distinct()
        }
        endpointUrlProvider?.let { provider ->
            val single = provider().trim().trimEnd('/')
            return if (single.startsWith("https://") || single.startsWith("http://")) listOf(single) else emptyList()
        }
        val explicitOverride = BuildConfig.SAI_WHISPER_URL.trim().trimEnd('/')
        if (explicitOverride.isNotEmpty()) return listOf(explicitOverride)
        return GatewayConfig.selectCandidateBaseUrls()
    }

    override fun isConfigured(): Boolean = resolveTargetBaseUrls().isNotEmpty()

    override suspend fun transcribe(
        audioFile: File,
        mimeType: String,
        languageHint: String?
    ): TranscriptionResult {
        if (!audioFile.isFile || audioFile.length() == 0L) {
            throw OrchestratorException("لم يتم تسجيل صوت صالح للتحويل.")
        }

        val targets = resolveTargetBaseUrls()
        if (targets.isEmpty()) {
            throw OrchestratorNotConfiguredException(
                "خدمة تحويل الصوت إلى نص غير مربوطة بعد. أضف رابط SAI_WHISPER_URL أو SAI_ORCHESTRATOR_URL لتفعيل الإملاء الصوتي."
            )
        }

        val normalizedLanguageHint = languageHint
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("system", ignoreCase = true) }
            ?.substringBefore('-')
            ?.lowercase()
            ?: Locale.getDefault().language.takeIf { it.equals("ar", ignoreCase = true) }?.lowercase()

        val base64Audio = Base64.encodeToString(audioFile.readBytes(), Base64.NO_WRAP)
        val payload = json.encodeToString(
            TranscriptionRequest.serializer(),
            TranscriptionRequest(
                audioBase64 = base64Audio,
                mimeType = mimeType,
                fileName = audioFile.name,
                languageHint = normalizedLanguageHint
            )
        )

        var token = tokenProvider.getAccessToken(false)
            ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
            ?: tokenProvider.getAccessToken(true)
                ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
        if (token.isNullOrBlank()) {
            val msg = "لا توجد جلسة دخول نشطة حاليًا. أعد تسجيل الدخول بحساب Google."
            tokenProvider.clearLocalSession(msg)
            throw OrchestratorException(msg)
        }

        var lastFailure: OrchestratorException? = null
        val trackPoolHealth = endpointUrlProvider == null

        for ((index, rawTarget) in targets.withIndex()) {
            val endpoint = if (endpointUrlProvider != null || rawTarget.endsWith("/v1/transcribe")) {
                rawTarget
            } else {
                GatewayConfig.resolveServiceEndpoint("", "/v1/transcribe", rawTarget)
            }
            val hasNext = index < targets.lastIndex
            try {
                var response = postAudio(endpoint, payload, token)
                if (response.status.value == 401) {
                    val refreshed = tokenProvider.getAccessToken(true)
                        ?.takeIf { SafeAuthDiagnostics.isUsableBearerToken(it) }
                    if (!refreshed.isNullOrBlank()) {
                        token = refreshed
                        response = postAudio(endpoint, payload, refreshed)
                    }
                }

                val raw = response.bodyAsText()
                val parsed = runCatching {
                    json.decodeFromString(TranscriptionResponse.serializer(), raw)
                }.getOrNull()

                if (response.status.value == 401) {
                    val detail = parsed?.error?.takeIf { it.isNotBlank() }?.let { " - $it" }.orEmpty()
                    val msg = "تعذر التحقق من الجلسة أثناء تحويل الصوت (401$detail)."
                    tokenProvider.clearLocalSession(msg)
                    throw OrchestratorException(msg)
                }
                if (response.status.value == 403) {
                    val detail = parsed?.error?.takeIf { it.isNotBlank() } ?: "Forbidden"
                    throw OrchestratorException("رفض الخادم الداخلي طلب الصوت (403: $detail).")
                }

                if (!response.status.isSuccess()) {
                    val errText = parsed?.error?.takeIf { it.isNotBlank() }
                    val quotaFail = response.status.value == 429 || response.status.value == 402 ||
                        GatewayConfig.isQuotaOrRateLimitMessage(errText)
                    val failoverEligible = GatewayConfig.isFailoverHttpStatus(response.status.value) || quotaFail
                    val msg = errText ?: "تعذر تحويل الصوت إلى نص (HTTP ${response.status.value})."
                    if (trackPoolHealth && failoverEligible) GatewayConfig.markWorkerFailure(rawTarget, msg, quotaFail)
                    if (failoverEligible && hasNext) { lastFailure = OrchestratorException(msg); continue }
                    throw OrchestratorException(msg)
                }

                if (parsed == null || !parsed.success) {
                    val errText = parsed?.error?.takeIf { it.isNotBlank() } ?: "فشل تحويل الصوت إلى نص."
                    val quotaFail = GatewayConfig.isQuotaOrRateLimitMessage(errText)
                    if (trackPoolHealth && quotaFail) GatewayConfig.markWorkerFailure(rawTarget, errText, true)
                    if (quotaFail && hasNext) { lastFailure = OrchestratorException(errText); continue }
                    throw OrchestratorException(errText)
                }

                val transcript = parsed.text?.trim().orEmpty()
                if (transcript.isEmpty()) {
                    throw OrchestratorException("لم يتم التعرف على كلام واضح في التسجيل.")
                }

                if (trackPoolHealth) GatewayConfig.markWorkerSuccess(rawTarget)
                return TranscriptionResult(text = transcript, detectedLanguage = parsed.detectedLanguage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: OrchestratorException) {
                throw e
            } catch (e: HttpRequestTimeoutException) {
                val err = OrchestratorException("انتهت مهلة تحويل الصوت. حاول مرة أخرى.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: SocketTimeoutException) {
                val err = OrchestratorException("استغرق تحويل الصوت وقتًا أطول من المعتاد.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: UnknownHostException) {
                val err = OrchestratorException("تعذر الوصول إلى خدمة الصوت. تحقق من الإنترنت.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: IOException) {
                val err = OrchestratorException("حدث خطأ في الشبكة أثناء تحويل الصوت.", e)
                if (trackPoolHealth) GatewayConfig.markWorkerFailure(rawTarget, err.userMessage, false)
                if (hasNext) { lastFailure = err; continue }
                throw err
            } catch (e: Exception) {
                throw OrchestratorException(e.message?.takeIf { it.isNotBlank() } ?: "تعذر تحويل الصوت إلى نص.", e)
            }
        }

        throw lastFailure ?: OrchestratorException("تعذر تحويل الصوت إلى نص.")
    }

    private suspend fun postAudio(url: String, payload: String, token: String?): HttpResponse {
        return client.post(url) {
            contentType(ContentType.Application.Json)
            if (!token.isNullOrBlank()) {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            setBody(payload)
        }
    }
}

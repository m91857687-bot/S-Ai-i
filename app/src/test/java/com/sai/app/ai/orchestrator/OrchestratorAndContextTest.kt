package com.sai.app.ai.orchestrator

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.sai.app.BuildConfig
import com.sai.app.ai.files.CloudflareFileEngineClient
import com.sai.app.ai.speech.CloudflareWhisperClient
import com.sai.app.core.network.AccessTokenProvider
import com.sai.app.feature.chat.ChatMessage
import com.sai.app.feature.chat.ConversationContextSnapshot
import com.sai.app.feature.files.DocumentInputPreparer
import com.sai.app.feature.files.SupportedDocumentType
import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(InternalAPI::class)
private class RecordingTestEngine(
    private val responder: (HttpRequestData) -> Triple<HttpStatusCode, String, ByteArray>
) : HttpClientEngineBase("test-recording") {
    override val config: HttpClientEngineConfig = HttpClientEngineConfig()
    override val supportedCapabilities = setOf(HttpTimeoutCapability)
    val recordedAuthHeaders = mutableListOf<String?>()
    val recordedUrls = mutableListOf<String>()
    val recordedBodies = mutableListOf<String>()

    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        recordedAuthHeaders += data.headers[HttpHeaders.Authorization]
        recordedUrls += data.url.toString()
        (data.body as? TextContent)?.text?.let { recordedBodies += it }
        val (status, contentType, bytes) = responder(data)
        return HttpResponseData(
            statusCode = status,
            requestTime = GMTDate(),
            headers = Headers.build {
                append(HttpHeaders.ContentType, contentType)
                append(HttpHeaders.ContentLength, bytes.size.toString())
            },
            version = HttpProtocolVersion.HTTP_1_1,
            body = ByteReadChannel(bytes),
            callContext = callContext()
        )
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OrchestratorAndContextTest {

    @Test
    fun `CloudflareOrchestratorClient handles unconfigured state cleanly and retries on 401 with refreshed JWT`() = runBlocking {
        val unconfigured = CloudflareOrchestratorClient(endpointUrlProvider = { "" })
        assertFalse(unconfigured.isConfigured())
        var notConfiguredErr: OrchestratorNotConfiguredException? = null
        try {
            unconfigured.orchestrate(
                OrchestrateRequest(
                    requestId = "r1",
                    conversationId = "c1",
                    userMessage = "مرحبا",
                    context = ContextStatePayload(conversationId = "c1")
                )
            )
        } catch (e: OrchestratorNotConfiguredException) {
            notConfiguredErr = e
        }
        assertNotNull(notConfiguredErr)

        val engine = RecordingTestEngine { req ->
            if (req.headers[HttpHeaders.Authorization] == "Bearer stale-jwt") {
                Triple(HttpStatusCode.Unauthorized, "application/json", """{"error":"expired"}""".toByteArray())
            } else {
                Triple(
                    HttpStatusCode.OK,
                    "application/json",
                    """
                    {
                      "success": true,
                      "requestId": "req-1",
                      "replyText": "تم التنفيذ عبر المنسق.",
                      "tasksExecuted": [
                        {"taskId":"t1","role":"ORCHESTRATOR","executionMode":"SEQUENTIAL","status":"COMPLETED","summary":"توجيه الطلب"},
                        {"taskId":"t2","role":"CHAT_WRITING_CODE","executionMode":"SEQUENTIAL","status":"COMPLETED","dependsOnTaskIds":["t1"],"summary":"صياغة الرد"}
                      ]
                    }
                    """.trimIndent().toByteArray()
                )
            }
        }

        val tokenProvider = object : AccessTokenProvider {
            override suspend fun getAccessToken(forceRefresh: Boolean): String {
                return if (forceRefresh) "fresh-jwt" else "stale-jwt"
            }
        }

        val client = CloudflareOrchestratorClient(
            endpointUrlProvider = { "https://orchestrator.example.workers.dev/v1/orchestrate" },
            engine = engine,
            tokenProvider = tokenProvider
        )
        assertTrue(client.isConfigured())
        val resp = client.orchestrate(
            OrchestrateRequest(
                requestId = "r2",
                conversationId = "c1",
                userMessage = "اكتب ملخصًا",
                context = ContextStatePayload(conversationId = "c1")
            )
        )
        assertTrue(resp.success)
        assertEquals("تم التنفيذ عبر المنسق.", resp.replyText)
        assertEquals(2, resp.tasksExecuted.size)
        assertEquals(listOf("Bearer stale-jwt", "Bearer fresh-jwt"), engine.recordedAuthHeaders)
    }

    @Test
    fun `ConversationContextManager preserves pending photo question and reference image edit lineage`() {
        val manager = ConversationContextManager()
        val tempGenFile = File.createTempFile("gen_car_", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        try {
            val historyAskingPhoto = listOf(
                ChatMessage(id = 1L, text = "ما نوع سيارتي؟", fromUser = true),
                ChatMessage(id = 2L, text = "أرسل صورة السيارة.", fromUser = false)
            )
            val ctx1 = manager.buildContextPayload("conv-1", historyAskingPhoto, null)
            assertEquals("ما نوع سيارتي؟", ctx1.pendingQuestionPrompt)
            assertEquals(2L, ctx1.pendingQuestionMessageId)

            val historyWithGeneratedCar = listOf(
                ChatMessage(id = 10L, text = "أنشئ صورة سيارة زرقاء", fromUser = true),
                ChatMessage(
                    id = 11L,
                    text = "تم إنشاء الصورة بناءً على وصفك.",
                    fromUser = false,
                    imagePath = tempGenFile.absolutePath,
                    imagePaths = listOf(tempGenFile.absolutePath),
                    attachmentId = "gen_car_1"
                )
            )
            val ctx2 = manager.buildContextPayload("conv-2", historyWithGeneratedCar, ConversationContextSnapshot())
            assertEquals("gen_car_1", ctx2.lastGeneratedImageId)
            val (_, candidate) = manager.resolveCandidateReferenceImage(
                userPrompt = "اجعل لون السيارة أحمر",
                messages = historyWithGeneratedCar,
                explicitEditTarget = null,
                contextState = ctx2
            )
            assertNotNull(candidate)
            assertEquals("gen_car_1", candidate?.attachmentId)
            assertFalse(candidate?.base64Data.isNullOrBlank())

            val tempUserCat = File.createTempFile("user_cat_", ".jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }
            try {
                val multiImgHistory = listOf(
                    ChatMessage(id = 1L, text = "هذه صورة قطة", fromUser = true, imagePath = tempUserCat.absolutePath, imagePaths = listOf(tempUserCat.absolutePath), attachmentId = "user_cat_1"),
                    ChatMessage(id = 2L, text = "رائع", fromUser = false),
                    ChatMessage(id = 3L, text = "وهذه سيارة", fromUser = false, imagePath = tempGenFile.absolutePath, imagePaths = listOf(tempGenFile.absolutePath), attachmentId = "gen_car_1")
                )
                val recentForEdit = manager.resolveRecentContextImages("عدّل الصورة الأولى", multiImgHistory, null, ctx2)
                assertEquals(2, recentForEdit.size)
                assertEquals("user_cat_1", recentForEdit[0].attachmentId)
                assertEquals("user", recentForEdit[0].sourceRole)
                assertEquals("gen_car_1", recentForEdit[1].attachmentId)
                assertEquals("assistant", recentForEdit[1].sourceRole)

                val recentForUnrelatedChat = manager.resolveRecentContextImages("مرحبا ما أخبارك؟", multiImgHistory, null, ctx2)
                assertTrue(recentForUnrelatedChat.isEmpty())

                val (unrelatedExplicit, unrelatedCandidate) = manager.resolveCandidateReferenceImage(
                    userPrompt = "ما حكم صلاة المسافر؟",
                    messages = multiImgHistory,
                    explicitEditTarget = null,
                    contextState = ctx2
                )
                assertEquals(null, unrelatedExplicit)
                assertEquals(null, unrelatedCandidate)

                val longMsgs = (1..18).map { idx ->
                    ChatMessage(id = idx.toLong(), text = "R$idx " + "م".repeat(1800), fromUser = idx % 2 == 1)
                }
                val trimmedHistory = manager.buildHistoryPayload(longMsgs)
                assertEquals(14, trimmedHistory.size)
                assertTrue(trimmedHistory.first().content.length <= 325)
                assertTrue(trimmedHistory.last().content.length <= 1405)
            } finally {
                tempUserCat.delete()
            }
        } finally {
            tempGenFile.delete()
        }
    }

    @Test
    fun `SupportedDocumentType and DocumentInputPreparer support DOCX PDF TXT XLSX CSV PPTX and ZIP`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertEquals(SupportedDocumentType.DOCX, SupportedDocumentType.resolve("report.docx", null))
        assertEquals(SupportedDocumentType.PDF, SupportedDocumentType.resolve("manual.pdf", null))
        assertEquals(SupportedDocumentType.TXT, SupportedDocumentType.resolve("notes.txt", null))
        assertEquals(SupportedDocumentType.XLSX, SupportedDocumentType.resolve("budget.xlsx", null))
        assertEquals(SupportedDocumentType.CSV, SupportedDocumentType.resolve("rows.csv", null))
        assertEquals(SupportedDocumentType.PPTX, SupportedDocumentType.resolve("deck.pptx", null))
        assertEquals(SupportedDocumentType.ZIP, SupportedDocumentType.resolve("bundle.zip", null))

        val zipFile = File(app.cacheDir, "test_bundle.zip")
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            zos.putNextEntry(ZipEntry("readme.txt"))
            zos.write("hello zip".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("data.csv"))
            zos.write("a,b\n1,2".toByteArray())
            zos.closeEntry()
        }

        try {
            val prepared = DocumentInputPreparer(app).prepare(Uri.fromFile(zipFile))
            assertEquals(SupportedDocumentType.ZIP, prepared.type)
            assertEquals(2, prepared.archiveEntries.size)
            assertTrue(prepared.archiveEntries.contains("readme.txt"))
            assertTrue(prepared.previewSummary?.contains("2 عنصر") == true)
            prepared.file.delete()
        } finally {
            zipFile.delete()
        }
    }

    @Test
    fun `CloudflareWhisperClient and CloudflareFileEngineClient send authenticated requests cleanly`() = runBlocking {
        val whisperEngine = RecordingTestEngine {
            Triple(
                HttpStatusCode.OK,
                "application/json",
                """{"success":true,"text":"اجعل لون السيارة أحمر","detectedLanguage":"ar"}""".toByteArray()
            )
        }
        val audioFile = File.createTempFile("voice_", ".m4a").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
        try {
            val whisper = CloudflareWhisperClient(
                endpointUrlProvider = { "https://whisper.example.workers.dev/v1/transcribe" },
                engine = whisperEngine,
                tokenProvider = object : AccessTokenProvider {
                    override suspend fun getAccessToken(forceRefresh: Boolean) = "jwt-123"
                }
            )
            val res = whisper.transcribe(audioFile, "audio/mp4", "ar")
            assertEquals("اجعل لون السيارة أحمر", res.text)
            assertEquals("ar", res.detectedLanguage)
            assertEquals(listOf("Bearer jwt-123"), whisperEngine.recordedAuthHeaders)
        } finally {
            audioFile.delete()
        }

        val fileEngineHttp = RecordingTestEngine {
            Triple(
                HttpStatusCode.OK,
                "application/json",
                """{"success":true,"attachmentId":"doc_99","extractedTextPreview":"محتوى المستند"}""".toByteArray()
            )
        }
        val fileEngine = CloudflareFileEngineClient(
            endpointUrlProvider = { "https://files.example.workers.dev/v1/files" },
            engine = fileEngineHttp,
            tokenProvider = object : AccessTokenProvider {
                override suspend fun getAccessToken(forceRefresh: Boolean) = "jwt-123"
            }
        )
        val inspectRes = fileEngine.inspectDocument("report.pdf", "application/pdf", "AAAA")
        assertTrue(inspectRes.success)
        assertEquals("doc_99", inspectRes.attachmentId)
    }

    @Test
    fun `GatewayConfig centralizes S_AI_API_BASE_URL and checkHealth hits health endpoint without internal token`() = runBlocking {
        val healthEngine = RecordingTestEngine { req ->
            Triple(
                HttpStatusCode.OK,
                "application/json",
                """{"success":true,"service":"S AI Orchestrator","status":"online"}""".toByteArray()
            )
        }
        val client = CloudflareOrchestratorClient(
            endpointUrlProvider = {
                CloudflareOrchestratorClient.resolveOrchestrateUrl("https://router.example.workers.dev/")
            },
            engine = healthEngine
        )
        val health = client.checkHealth()
        assertTrue(health.success)
        assertEquals("online", health.status)
        assertEquals(
            listOf("https://router.example.workers.dev/health"),
            healthEngine.recordedUrls
        )
        assertEquals(listOf<String?>(null), healthEngine.recordedAuthHeaders)

        assertEquals(
            BuildConfig.S_AI_API_BASE_URL.trimEnd('/'),
            com.sai.app.core.config.GatewayConfig.apiBaseUrl
        )
        assertEquals(
            "https://lucky-glade-a30e.m92748dot.workers.dev/v1/transcribe",
            com.sai.app.core.config.GatewayConfig.resolveServiceEndpoint(
                "https://lucky-glade-a30e.m92748dot.workers.dev",
                "/v1/transcribe",
                "https://lucky-glade-a30e.m92748dot.workers.dev"
            )
        )
    }

    @Test
    fun `CloudflareOrchestratorClient blocks unauthenticated calls locally and distinguishes 403 Forbidden`() = runBlocking {
        val noTokenEngine = RecordingTestEngine {
            Triple(HttpStatusCode.Unauthorized, "application/json", """{"error":"Authentication required."}""".toByteArray())
        }
        val noTokenClient = CloudflareOrchestratorClient(
            endpointUrlProvider = { "https://router.example.workers.dev/v1/orchestrate" },
            engine = noTokenEngine,
            tokenProvider = object : AccessTokenProvider {
                override suspend fun getAccessToken(forceRefresh: Boolean): String? = null
            }
        )
        var missingErr: OrchestratorException? = null
        try {
            noTokenClient.orchestrate(
                OrchestrateRequest(
                    requestId = "r-missing",
                    conversationId = "c-missing",
                    userMessage = "مرحبا",
                    context = ContextStatePayload(conversationId = "c-missing")
                )
            )
        } catch (e: OrchestratorException) {
            missingErr = e
        }
        assertNotNull(missingErr)
        assertTrue(missingErr!!.userMessage.contains("لا توجد جلسة دخول نشطة"))
        assertTrue(noTokenEngine.recordedUrls.isEmpty())

        val forbiddenEngine = RecordingTestEngine {
            Triple(HttpStatusCode.Forbidden, "application/json", """{"success":false,"error":"Forbidden"}""".toByteArray())
        }
        val forbiddenClient = CloudflareOrchestratorClient(
            endpointUrlProvider = { "https://router.example.workers.dev/v1/orchestrate" },
            engine = forbiddenEngine,
            tokenProvider = object : AccessTokenProvider {
                override suspend fun getAccessToken(forceRefresh: Boolean): String = "valid-jwt"
            }
        )
        var forbiddenErr: OrchestratorException? = null
        try {
            forbiddenClient.orchestrate(
                OrchestrateRequest(
                    requestId = "r-403",
                    conversationId = "c-403",
                    userMessage = "مرحبا",
                    context = ContextStatePayload(conversationId = "c-403")
                )
            )
        } catch (e: OrchestratorException) {
            forbiddenErr = e
        }
        assertNotNull(forbiddenErr)
        assertTrue(forbiddenErr!!.userMessage.contains("403"))
        assertTrue(forbiddenErr.userMessage.contains("Forbidden"))
    }

    @Test
    fun `SafeAuthDiagnostics validates JWT expiry and CloudflareOrchestratorClient invalidates session on persistent 401`() = runBlocking {
        assertFalse(com.sai.app.core.network.SafeAuthDiagnostics.isUsableBearerToken(null))
        assertFalse(com.sai.app.core.network.SafeAuthDiagnostics.isUsableBearerToken("null"))
        assertFalse(com.sai.app.core.network.SafeAuthDiagnostics.isUsableBearerToken("undefined"))
        assertFalse(com.sai.app.core.network.SafeAuthDiagnostics.isValidJwtFormat("not.a_jwt"))

        val header = android.util.Base64.encodeToString("""{"alg":"ES256"}""".toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        val expiredPayload = android.util.Base64.encodeToString("""{"exp":1000}""".toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        val futureExp = (System.currentTimeMillis() / 1000L) + 3600L
        val validPayload = android.util.Base64.encodeToString("""{"exp":$futureExp}""".toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        val expiredJwt = "$header.$expiredPayload.sig"
        val validJwt = "$header.$validPayload.sig"

        assertTrue(com.sai.app.core.network.SafeAuthDiagnostics.isValidJwtFormat(expiredJwt))
        assertTrue(com.sai.app.core.network.SafeAuthDiagnostics.isExpiredOrExpiringSoon(expiredJwt, nowEpochSec = 2000L))
        assertFalse(com.sai.app.core.network.SafeAuthDiagnostics.isExpiredOrExpiringSoon(validJwt))

        var clearedReason: String? = null
        val engine401 = RecordingTestEngine {
            Triple(HttpStatusCode.Unauthorized, "application/json", """{"success":false,"error":"Invalid or expired authentication session."}""".toByteArray())
        }
        val client401 = CloudflareOrchestratorClient(
            endpointUrlProvider = { "https://lucky-glade-a30e.m92748dot.workers.dev/v1/orchestrate" },
            engine = engine401,
            tokenProvider = object : AccessTokenProvider {
                override suspend fun getAccessToken(forceRefresh: Boolean): String = validJwt
                override suspend fun clearLocalSession(reason: String?) {
                    clearedReason = reason
                }
            }
        )
        var err401: OrchestratorException? = null
        try {
            client401.orchestrate(
                OrchestrateRequest(
                    requestId = "r-401",
                    conversationId = "c-401",
                    userMessage = "اختبار",
                    context = ContextStatePayload(conversationId = "c-401")
                )
            )
        } catch (e: OrchestratorException) {
            err401 = e
        }
        assertNotNull(err401)
        assertTrue(err401!!.userMessage.contains("401"))
        assertTrue(err401.userMessage.contains("Invalid or expired authentication session"))
        assertEquals(err401.userMessage, clearedReason)
        assertEquals(listOf("Bearer $validJwt", "Bearer $validJwt"), engine401.recordedAuthHeaders)
    }

    @Test
    fun `GatewayConfig and CloudflareOrchestratorClient rotate workers and fail over automatically on 429 quota`() = runBlocking {
        com.sai.app.core.config.GatewayConfig.clearCustomWorkersForTest()
        try {
            val addRes = com.sai.app.core.config.GatewayConfig.addCustomWorkerUrl("https://backup-2.account.workers.dev/v1/orchestrate/")
            assertTrue(addRes.isSuccess)
            assertEquals("https://backup-2.account.workers.dev", addRes.getOrNull())
            assertEquals(
                listOf(com.sai.app.core.config.GatewayConfig.apiBaseUrl, "https://backup-2.account.workers.dev"),
                com.sai.app.core.config.GatewayConfig.allWorkerUrls
            )
            assertTrue(com.sai.app.core.config.GatewayConfig.addCustomWorkerUrl("https://backup-2.account.workers.dev").isFailure)

            com.sai.app.core.config.GatewayConfig.setRoutingMode(com.sai.app.core.config.WorkerRoutingMode.ROUND_ROBIN)
            val firstBatch = com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls()
            val secondBatch = com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls()
            assertEquals(2, firstBatch.size)
            assertTrue(firstBatch.first() != secondBatch.first())

            val primaryBaseUrl = com.sai.app.core.config.GatewayConfig.apiBaseUrl
            val poolEngine = RecordingTestEngine { req ->
                val url = req.url.toString()
                if (url.startsWith(primaryBaseUrl)) {
                    Triple(
                        HttpStatusCode.TooManyRequests,
                        "application/json",
                        """{"success":false,"error":"429 Daily Neuron quota exceeded"}""".toByteArray()
                    )
                } else {
                    Triple(
                        HttpStatusCode.OK,
                        "application/json",
                        """{"success":true,"requestId":"r-pool","replyText":"تم التنفيذ عبر الووركر الاحتياطي ✨"}""".toByteArray()
                    )
                }
            }

            val client = CloudflareOrchestratorClient(
                engine = poolEngine,
                tokenProvider = object : AccessTokenProvider {
                    override suspend fun getAccessToken(forceRefresh: Boolean): String = "jwt-pool-123"
                },
                poolBaseUrlsProvider = {
                    com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls(
                        poolOverride = listOf(
                            primaryBaseUrl,
                            "https://backup-2.account.workers.dev"
                        )
                    )
                }
            )
            com.sai.app.core.config.GatewayConfig.setRoutingMode(com.sai.app.core.config.WorkerRoutingMode.FAILOVER_ONLY)

            val res = client.orchestrate(
                OrchestrateRequest(
                    requestId = "r-pool",
                    conversationId = "c-pool",
                    userMessage = "مرحبا",
                    context = ContextStatePayload(conversationId = "c-pool")
                )
            )
            assertEquals("تم التنفيذ عبر الووركر الاحتياطي ✨", res.replyText)
            assertEquals(
                listOf(
                    "$primaryBaseUrl/v1/orchestrate",
                    "https://backup-2.account.workers.dev/v1/orchestrate"
                ),
                poolEngine.recordedUrls
            )

            // Cooldown puts primary behind healthy backup on next call
            val afterCooldown = com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls()
            assertEquals("https://backup-2.account.workers.dev", afterCooldown.first())

            com.sai.app.core.config.GatewayConfig.removeCustomWorkerUrl("https://backup-2.account.workers.dev")
            assertEquals(
                listOf(com.sai.app.core.config.GatewayConfig.apiBaseUrl),
                com.sai.app.core.config.GatewayConfig.allWorkerUrls
            )
        } finally {
            com.sai.app.core.config.GatewayConfig.clearCustomWorkersForTest()
        }
    }

    @Test
    fun `System 2 USER_QUOTA_SLOT pins user to RPC assigned worker slot and fails over on 429`() = runBlocking {
        com.sai.app.core.config.GatewayConfig.clearCustomWorkersForTest()
        try {
            assertEquals(
                com.sai.app.core.config.WorkerRoutingMode.USER_QUOTA_SLOT,
                com.sai.app.core.config.GatewayConfig.routingMode
            )
            assertEquals(30, com.sai.app.core.config.GatewayConfig.maxUsersPerWorker)

            com.sai.app.core.config.GatewayConfig.addCustomWorkerUrl("https://worker-slot-2.account.workers.dev")
            com.sai.app.core.config.GatewayConfig.addCustomWorkerUrl("https://worker-slot-3.account.workers.dev")
            com.sai.app.core.config.GatewayConfig.setMaxUsersPerWorker(25)
            assertEquals(25, com.sai.app.core.config.GatewayConfig.maxUsersPerWorker)

            val rpcEngine = RecordingTestEngine { req ->
                assertEquals("https://supabase.test/rest/v1/rpc/assign_my_worker_slot", req.url.toString())
                Triple(HttpStatusCode.OK, "application/json", "2".toByteArray())
            }
            val registrar = com.sai.app.ai.ecosystem.BackendEcosystemRegistrar(
                supabaseUrlProvider = { "https://supabase.test" },
                supabaseAnonKeyProvider = { "sb_publishable_test" },
                engine = rpcEngine,
                tokenProvider = object : AccessTokenProvider {
                    override suspend fun getAccessToken(forceRefresh: Boolean): String = "jwt-user-31"
                }
            )
            val assigned = registrar.syncUserWorkerSlot("user-31-uuid")
            assertEquals(2, assigned)
            assertEquals(2, com.sai.app.core.config.GatewayConfig.assignedWorkerSlot)
            assertTrue(rpcEngine.recordedBodies.first().contains(""""p_worker_count":3"""))
            assertTrue(rpcEngine.recordedBodies.first().contains(""""p_max_users_per_worker":25"""))

            // Sticky ordering keeps slot #2 first across repeated requests
            val call1 = com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls()
            val call2 = com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls()
            assertEquals("https://worker-slot-2.account.workers.dev", call1.first())
            assertEquals("https://worker-slot-2.account.workers.dev", call2.first())

            // Failover kicks in automatically if slot #2 hits 429 cooldown
            com.sai.app.core.config.GatewayConfig.markWorkerFailure(
                url = "https://worker-slot-2.account.workers.dev",
                reason = "429 Daily limit",
                isQuotaOrRateLimit = true
            )
            val afterQuota = com.sai.app.core.config.GatewayConfig.selectCandidateBaseUrls()
            assertEquals(com.sai.app.core.config.GatewayConfig.apiBaseUrl, afterQuota.first())
            assertEquals("https://worker-slot-2.account.workers.dev", afterQuota.last())
        } finally {
            com.sai.app.core.config.GatewayConfig.clearCustomWorkersForTest()
        }
    }
}

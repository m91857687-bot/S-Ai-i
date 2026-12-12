package com.sai.app.feature.chat

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.sai.app.SAITheme
import com.sai.app.ai.files.FileEngineGateway
import com.sai.app.ai.files.FileEngineInspectResponse
import com.sai.app.ai.orchestrator.GeneratedFileArtifact
import com.sai.app.ai.orchestrator.GeneratedImageArtifact
import com.sai.app.ai.orchestrator.OrchestrateRequest
import com.sai.app.ai.orchestrator.OrchestrateResponse
import com.sai.app.ai.orchestrator.OrchestratorGateway
import com.sai.app.ai.orchestrator.OrchestratorTaskRecord
import com.sai.app.ai.orchestrator.SpecialistRole
import com.sai.app.ai.orchestrator.TaskExecutionMode
import com.sai.app.ai.speech.SpeechTranscriptionGateway
import com.sai.app.ai.speech.TranscriptionResult
import android.content.Intent
import com.sai.app.data.local.ChatHistoryStore
import com.sai.app.feature.files.FileSaveAndShareHelper
import com.sai.app.feature.image.ImageInputPreparer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

private class FakeMultimodalOrchestratorGateway : OrchestratorGateway {
    val requests = mutableListOf<OrchestrateRequest>()

    override fun isConfigured(): Boolean = true

    override suspend fun orchestrate(request: OrchestrateRequest): OrchestrateResponse {
        requests += request
        val pngBytes = run {
            val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            bmp.recycle()
            out.toByteArray()
        }
        val b64Png = Base64.encodeToString(pngBytes, Base64.NO_WRAP)

        return when {
            request.userMessage.contains("أنشئ صورة") -> OrchestrateResponse(
                success = true,
                requestId = request.requestId,
                replyText = "تم إنشاء الصورة بناءً على وصفك.",
                generatedImages = listOf(
                    GeneratedImageArtifact(
                        attachmentId = "gen_img_1",
                        mimeType = "image/png",
                        base64Data = b64Png,
                        revisedPrompt = request.userMessage
                    )
                ),
                tasksExecuted = listOf(
                    OrchestratorTaskRecord("t1", SpecialistRole.IMAGE_GEN_EDIT, TaskExecutionMode.SEQUENTIAL, summary = "إنشاء صورة")
                )
            )
            request.explicitReferenceImage != null || request.userMessage.contains("أحمر") -> OrchestrateResponse(
                success = true,
                requestId = request.requestId,
                replyText = "تم تعديل لون السيارة إلى الأحمر.",
                generatedImages = listOf(
                    GeneratedImageArtifact(
                        attachmentId = "gen_img_2",
                        mimeType = "image/png",
                        base64Data = b64Png,
                        revisedPrompt = request.userMessage,
                        parentAttachmentId = request.explicitReferenceImage?.attachmentId
                            ?: request.candidateContextImage?.attachmentId
                    )
                ),
                tasksExecuted = listOf(
                    OrchestratorTaskRecord("t2", SpecialistRole.IMAGE_GEN_EDIT, TaskExecutionMode.SEQUENTIAL, summary = "تعديل بالصورة المرجعية")
                )
            )
            request.attachments.any { it.kind.name == "DOCUMENT" || it.kind.name == "ARCHIVE" } -> OrchestrateResponse(
                success = true,
                requestId = request.requestId,
                replyText = "تم تحليل المستند وتجهيز الملف المعدّل.",
                generatedFiles = listOf(
                    GeneratedFileArtifact(
                        attachmentId = "file_out_1",
                        fileName = "summary_report.txt",
                        mimeType = "text/plain",
                        extension = "txt",
                        base64Data = Base64.encodeToString("ملخص المستند الجاهز".toByteArray(), Base64.NO_WRAP)
                    )
                )
            )
            request.attachments.isNotEmpty() -> OrchestrateResponse(
                success = true,
                requestId = request.requestId,
                replyText = "هذه سيارة سيدان زرقاء.",
                tasksExecuted = listOf(
                    OrchestratorTaskRecord("t3", SpecialistRole.VISION, TaskExecutionMode.SEQUENTIAL, summary = "تحليل الصورة")
                )
            )
            request.userMessage.contains("ما نوع سيارتي") -> OrchestrateResponse(
                success = true,
                requestId = request.requestId,
                replyText = "أرسل صورة السيارة.",
                pendingQuestionPrompt = "ما نوع سيارتي؟"
            )
            else -> OrchestrateResponse(
                success = true,
                requestId = request.requestId,
                replyText = "رد عام من S AI."
            )
        }
    }

    override suspend fun downloadArtifact(url: String): ByteArray = ByteArray(0)
}

private class FakeVoiceGateway : SpeechTranscriptionGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun transcribe(audioFile: File, mimeType: String, languageHint: String?) =
        TranscriptionResult("اجعل لون السيارة أحمر", "ar")
}

private class FakeFileGateway : FileEngineGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun inspectDocument(fileName: String, mimeType: String, base64Data: String) =
        FileEngineInspectResponse(success = true)
    override suspend fun downloadFile(downloadUrl: String): ByteArray = ByteArray(0)
}

private class FakeStore : ChatHistoryStore {
    private val state = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: Flow<List<ChatMessage>> = state
    override suspend fun save(messages: List<ChatMessage>) { state.value = messages }
    override suspend fun clear() { state.value = emptyList() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatMultimodalRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    private fun waitForCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(15)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", condition())
    }

    @Test
    fun `photo attachment shows failure retry and remove controls and blocks incomplete send`() {
        val chatVm = ChatViewModel(
            application = app,
            orchestratorGateway = FakeMultimodalOrchestratorGateway(),
            store = FakeStore(),
            speechGateway = FakeVoiceGateway(),
            fileEngineGateway = FakeFileGateway()
        )

        composeRule.setContent {
            SAITheme(languageMode = "ar") {
                val state by chatVm.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = chatVm::send,
                    onRetry = chatVm::retryLastMessage,
                    onDismissError = chatVm::dismissError,
                    onAddAttachments = chatVm::addAttachments,
                    onRetryAttachment = chatVm::retryAttachment,
                    onRemoveAttachment = chatVm::removeAttachment,
                    onSendSmart = chatVm::sendSmart
                )
            }
        }
        composeRule.waitForIdle()

        val invalidUri = Uri.parse("file:///non_existent_photo_12345.jpg")
        chatVm.addAttachments(listOf(invalidUri))
        waitForCondition {
            chatVm.uiState.value.attachments.firstOrNull()?.stage == AttachmentStage.FAILED
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_attached_image_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("attachment_error_retry").assertIsDisplayed()
        composeRule.onNodeWithTag("attachment_remove_button").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_send_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("attachment_remove_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("chat_attached_image_chip").fetchSemanticsNodes().size)
    }

    @Test
    fun `pending photo question binds subsequent photo-only message to original question context`() {
        val gateway = FakeMultimodalOrchestratorGateway()
        val chatVm = ChatViewModel(app, gateway, FakeStore(), FakeVoiceGateway(), FakeFileGateway())

        chatVm.sendSmart("ما نوع سيارتي؟")
        waitForCondition { !chatVm.uiState.value.isGenerating && chatVm.uiState.value.messages.size == 2 }

        val tempImg = File(app.cacheDir, "car_photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        try {
            val prepared = ImageInputPreparer.PreparedImage(tempImg, 100, 100, "image/jpeg", 4L)
            // Send ONLY the photo without repeating text
            chatVm.sendWithImage("", prepared)
            waitForCondition { !chatVm.uiState.value.isGenerating && chatVm.uiState.value.messages.size == 4 }

            val secondRequest = gateway.requests[1]
            assertEquals("ما نوع سيارتي؟", secondRequest.context.pendingQuestionPrompt)
            assertEquals(1, secondRequest.attachments.size)
            assertEquals("هذه سيارة سيدان زرقاء.", chatVm.uiState.value.messages.last().text)
        } finally {
            tempImg.delete()
        }
    }

    @Test
    fun `image generation supports reference editing chain, download, and share controls`() {
        val gateway = FakeMultimodalOrchestratorGateway()
        val chatVm = ChatViewModel(app, gateway, FakeStore(), FakeVoiceGateway(), FakeFileGateway())

        composeRule.setContent {
            SAITheme(languageMode = "ar") {
                val state by chatVm.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = chatVm::send,
                    onRetry = chatVm::retryLastMessage,
                    onDismissError = chatVm::dismissError,
                    onSendSmart = chatVm::sendSmart,
                    onSelectImageForEdit = chatVm::selectImageForEdit,
                    onClearReferenceImage = chatVm::clearActiveReferenceImage
                )
            }
        }
        composeRule.waitForIdle()

        chatVm.sendSmart("أنشئ صورة لسيارة زرقاء")
        waitForCondition { !chatVm.uiState.value.isGenerating && chatVm.uiState.value.messages.size == 2 }
        waitForCondition {
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("chat_save_image_button").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("تم إنشاء الصورة بناءً على وصفك.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chat_save_image_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chat_share_image_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("chat_edit_generated_image_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_reference_edit_chip").assertIsDisplayed()

        chatVm.sendSmart("اجعل لون السيارة أحمر")
        waitForCondition { !chatVm.uiState.value.isGenerating && chatVm.uiState.value.messages.size == 4 }

        val editRequest = gateway.requests[1]
        assertNotNull(editRequest.explicitReferenceImage)
        assertEquals("gen_img_1", editRequest.explicitReferenceImage?.attachmentId)
        assertEquals("gen_img_1", chatVm.uiState.value.messages.last().parentImageAttachmentId)
    }

    @Test
    fun `document attachments and generated output files render download and share cards`() {
        val gateway = FakeMultimodalOrchestratorGateway()
        val chatVm = ChatViewModel(app, gateway, FakeStore(), FakeVoiceGateway(), FakeFileGateway())

        composeRule.setContent {
            SAITheme(languageMode = "ar") {
                val state by chatVm.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = chatVm::send,
                    onRetry = chatVm::retryLastMessage,
                    onDismissError = chatVm::dismissError,
                    onAddDocuments = chatVm::addDocumentAttachments,
                    onSendSmart = chatVm::sendSmart
                )
            }
        }
        composeRule.waitForIdle()

        val txtFile = File(app.cacheDir, "notes.txt").apply { writeText("محتوى ملف نصي") }
        try {
            chatVm.addDocumentAttachments(listOf(Uri.fromFile(txtFile)))
            waitForCondition { chatVm.uiState.value.readyDocumentAttachments.size == 1 }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("chat_attached_file_chip").assertIsDisplayed()

            chatVm.sendSmart("لخّص الملف وأنشئ ملف ملخص")
            waitForCondition { !chatVm.uiState.value.isGenerating && chatVm.uiState.value.messages.size == 2 }
            waitForCondition {
                composeRule.waitForIdle()
                composeRule.onAllNodesWithTag("chat_generated_file_card").fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithText("summary_report.txt").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("chat_open_file_button").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("chat_download_file_button").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("chat_share_file_button").performScrollTo().assertIsDisplayed()
        } finally {
            txtFile.delete()
        }
    }

    @Test
    fun `file helper normalizes charset mime type and launches ACTION_VIEW intent for openFile`() {
        assertEquals("text/plain", FileSaveAndShareHelper.normalizeMimeType("text/plain; charset=utf-8"))
        assertEquals("text/csv", FileSaveAndShareHelper.normalizeMimeType("text/csv ; charset=UTF-8"))
        assertEquals("application/octet-stream", FileSaveAndShareHelper.normalizeMimeType("   "))

        val sample = File(app.cacheDir, "quran_sample.txt").apply { writeText("بسم الله الرحمن الرحيم") }
        try {
            val result = FileSaveAndShareHelper.openFile(
                context = app,
                sourceFile = sample,
                fileName = "quran_sample.txt",
                mimeType = "text/plain; charset=utf-8"
            )
            assertTrue(result.isSuccess)
            val started = Shadows.shadowOf(app).nextStartedActivity
            assertNotNull(started)
            assertEquals(Intent.ACTION_VIEW, started.action)
            assertEquals("text/plain", started.type)
            assertTrue((started.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        } finally {
            sample.delete()
        }
    }

    @Test
    fun `pending voice transcript inserts into composer input without auto-sending`() {
        var sentCount = 0
        var consumedCount = 0
        val stateWithTranscript = ChatUiState(
            pendingTranscript = PendingTranscriptEvent(
                id = "tr_1",
                text = "اجعل لون السيارة أحمر"
            )
        )

        composeRule.setContent {
            SAITheme(languageMode = "ar") {
                ChatScreen(
                    uiState = stateWithTranscript,
                    onSend = { sentCount++ },
                    onRetry = {},
                    onDismissError = {},
                    onSendSmart = { _, _ -> sentCount++ },
                    onConsumeTranscript = { consumedCount++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_input").assertTextContains("اجعل لون السيارة أحمر")
        assertEquals(1, consumedCount)
        assertEquals(0, sentCount)
    }
}

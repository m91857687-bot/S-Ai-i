package com.sai.app.feature.chat

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.sai.app.SAIRoot
import com.sai.app.SAITheme
import com.sai.app.ai.files.FileEngineGateway
import com.sai.app.ai.files.FileEngineInspectResponse
import com.sai.app.ai.orchestrator.OrchestrateRequest
import com.sai.app.ai.orchestrator.OrchestrateResponse
import com.sai.app.ai.orchestrator.OrchestratorException
import com.sai.app.ai.orchestrator.OrchestratorGateway
import com.sai.app.ai.orchestrator.OrchestratorTaskRecord
import com.sai.app.ai.orchestrator.SpecialistRole
import com.sai.app.ai.orchestrator.WebSourceMeta
import com.sai.app.ai.speech.SpeechTranscriptionGateway
import com.sai.app.ai.speech.TranscriptionResult
import com.sai.app.data.local.ChatHistoryStore
import com.sai.app.data.local.ChatLocalStore
import com.sai.app.domain.auth.AuthSessionState
import com.sai.app.feature.auth.AuthUiState
import com.sai.app.feature.settings.SettingsStore
import com.sai.app.feature.settings.UserSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

private class FakeOrchestratorGateway : OrchestratorGateway {
    val recordedRequests = mutableListOf<OrchestrateRequest>()
    var nextDeferred: CompletableDeferred<OrchestrateResponse>? = null
    var handler: (OrchestrateRequest) -> OrchestrateResponse = { req ->
        OrchestrateResponse(
            success = true,
            requestId = req.requestId,
            replyText = "Echo: ${req.userMessage}",
            tasksExecuted = listOf(
                OrchestratorTaskRecord(
                    taskId = "t1",
                    role = SpecialistRole.ORCHESTRATOR,
                    summary = "تنسيق المهمة"
                )
            )
        )
    }

    override fun isConfigured(): Boolean = true

    override suspend fun orchestrate(request: OrchestrateRequest): OrchestrateResponse {
        recordedRequests += request
        nextDeferred?.let { deferred ->
            nextDeferred = null
            return deferred.await()
        }
        return handler(request)
    }

    override suspend fun downloadArtifact(url: String): ByteArray = ByteArray(0)
}

private class StubSpeechGateway : SpeechTranscriptionGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun transcribe(audioFile: File, mimeType: String, languageHint: String?) =
        TranscriptionResult("نص تجريبي")
}

private class StubFileEngineGateway : FileEngineGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun inspectDocument(fileName: String, mimeType: String, base64Data: String) =
        FileEngineInspectResponse(success = true)
    override suspend fun downloadFile(downloadUrl: String): ByteArray = ByteArray(0)
}

private class InMemoryChatHistoryStore : ChatHistoryStore {
    private val state = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: Flow<List<ChatMessage>> = state

    override suspend fun save(messages: List<ChatMessage>) {
        state.value = messages
    }

    override suspend fun clear() {
        state.value = emptyList()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChatOrchestratorRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `ChatLocalStore saves, reads, and preserves context snapshots and multi-conversation state`() = runBlocking {
        val localStore = ChatLocalStore(app)
        localStore.clearAll()
        val sample = listOf(
            ChatMessage(10L, "Hello", fromUser = true),
            ChatMessage(11L, "Hi!", fromUser = false)
        )
        localStore.save(sample)
        assertEquals(sample, localStore.messages.first())

        localStore.startNewConversation("conv-2")
        assertTrue(localStore.messages.first().isEmpty())
        val sample2 = listOf(ChatMessage(20L, "Second chat", fromUser = true))
        localStore.saveConversation(
            "conv-2",
            "Second chat",
            sample2,
            ConversationContextSnapshot(lastGeneratedImageId = "img_2")
        )
        assertEquals(2, localStore.conversations.first().size)
        assertEquals("img_2", localStore.conversations.first().first { it.id == "conv-2" }.contextSnapshot?.lastGeneratedImageId)

        localStore.clearAll()
        assertTrue(localStore.messages.first().isEmpty())
        assertTrue(localStore.conversations.first().isEmpty())
    }

    @Test
    fun `chat UI displays loading indicator, orchestrates response, preserves context, and persists`() {
        val gateway = FakeOrchestratorGateway()
        val historyStore = InMemoryChatHistoryStore()
        val deferred = CompletableDeferred<OrchestrateResponse>()
        gateway.nextDeferred = deferred
        val viewModel = ChatViewModel(app, gateway, historyStore, StubSpeechGateway(), StubFileEngineGateway())

        composeRule.setContent {
            SAITheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = viewModel::send,
                    onRetry = viewModel::retryLastMessage,
                    onDismissError = viewModel::dismissError,
                    onSendSmart = viewModel::sendSmart
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_input").performTextInput("مرحبا S AI")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_loading_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_send_button").assertIsNotEnabled()
        composeRule.onNodeWithText("مرحبا S AI").assertIsDisplayed()

        deferred.complete(
            OrchestrateResponse(
                success = true,
                requestId = "r1",
                replyText = "أهلًا بك! كيف أساعدك؟"
            )
        )
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !viewModel.uiState.value.isGenerating
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("chat_loading_indicator").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("أهلًا بك! كيف أساعدك؟").assertIsDisplayed()

        composeRule.onNodeWithTag("chat_input").performTextInput("Follow up question")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            gateway.recordedRequests.size == 2 && !viewModel.uiState.value.isGenerating
        }
        composeRule.waitForIdle()

        assertEquals(2, gateway.recordedRequests.size)
        val secondReq = gateway.recordedRequests[1]
        assertEquals(2, secondReq.history.size)
        assertEquals("مرحبا S AI", secondReq.history[0].content)
        assertEquals("user", secondReq.history[0].role)
        assertEquals("أهلًا بك! كيف أساعدك؟", secondReq.history[1].content)
        assertEquals("assistant", secondReq.history[1].role)
        assertEquals("Follow up question", secondReq.userMessage)

        val restoredVm = ChatViewModel(app, gateway, historyStore, StubSpeechGateway(), StubFileEngineGateway())
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            restoredVm.uiState.value.messages.size == 4
        }
        assertEquals(4, restoredVm.uiState.value.messages.size)
    }

    @Test
    fun `chat network error shows retry button and retries without duplicating user message`() {
        val gateway = FakeOrchestratorGateway()
        val historyStore = InMemoryChatHistoryStore()
        var shouldFail = true
        gateway.handler = { req ->
            if (shouldFail) throw OrchestratorException("خطأ شبكة مؤقت")
            OrchestrateResponse(success = true, requestId = req.requestId, replyText = "تم الاسترداد: ${req.userMessage}")
        }
        val viewModel = ChatViewModel(app, gateway, historyStore, StubSpeechGateway(), StubFileEngineGateway())

        composeRule.setContent {
            SAITheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = viewModel::send,
                    onRetry = viewModel::retryLastMessage,
                    onDismissError = viewModel::dismissError,
                    onSendSmart = viewModel::sendSmart
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_input").performTextInput("Test retry")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_error_banner").assertIsDisplayed()
        composeRule.onNodeWithText("خطأ شبكة مؤقت").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_retry_button").assertIsDisplayed()

        shouldFail = false
        composeRule.onNodeWithTag("chat_retry_button").performClick()
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("chat_error_banner").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("تم الاسترداد: Test retry").assertIsDisplayed()
        assertEquals(2, viewModel.uiState.value.messages.size)
    }

    @Test
    fun `UI hides model and ecosystem names, exposes tools sheet including files, and switches RTL LTR`() {
        val settingsStore = SettingsStore(app)
        runBlocking { settingsStore.setLanguage("en") }

        val chatVm = ChatViewModel(app, FakeOrchestratorGateway(), InMemoryChatHistoryStore(), StubSpeechGateway(), StubFileEngineGateway())
        var capturedDirection: LayoutDirection? = null

        composeRule.setContent {
            val settings by settingsStore.settings.collectAsState(initial = UserSettings(language = "en"))
            SAITheme(themeMode = settings.theme, languageMode = settings.language) {
                capturedDirection = LocalLayoutDirection.current
                SAIRoot(
                    authState = AuthUiState(
                        sessionState = AuthSessionState.Authenticated(
                            userId = "u1",
                            email = "user@example.com",
                            displayName = "User"
                        )
                    ),
                    onGoogleSignIn = {},
                    onRetryRefresh = {},
                    onSignOut = {},
                    chatViewModel = chatVm
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Ltr, capturedDirection)

        composeRule.onNodeWithTag("chat_model_badge").assertIsDisplayed()
        composeRule.onNode(hasText("S AI") and hasAnyAncestor(hasTestTag("chat_model_badge"))).assertIsDisplayed()
        composeRule.onNodeWithTag("chat_tools_button").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_voice_button").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_send_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("chat_attach_file_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("chat_create_image_button").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("chat_attach_image_button").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("chat_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_create_image").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_web_search").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_understand_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_attach_file").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_create_image").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_create_image_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("account_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("open_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_language_ar").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) { capturedDirection == LayoutDirection.Rtl }
        composeRule.waitForIdle()
        assertEquals(LayoutDirection.Rtl, capturedDirection)
        composeRule.onNodeWithText("لغة التطبيق").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_title").performScrollTo().assertIsDisplayed().assert(hasText("الإعدادات"))
    }

    @Test
    fun `web search tool enables forceWebSearch and renders clickable source citation chips`() {
        val gateway = FakeOrchestratorGateway()
        gateway.handler = { req ->
            OrchestrateResponse(
                success = true,
                requestId = req.requestId,
                replyText = "تم البحث مباشرًة: أحدث أخبار الذكاء الاصطناعي لعام 2026.",
                tasksExecuted = listOf(
                    OrchestratorTaskRecord(
                        taskId = "t_web",
                        role = SpecialistRole.WEB_SEARCH,
                        summary = "البحث في الويب"
                    )
                ),
                webSources = listOf(
                    WebSourceMeta(
                        title = "AI 2026 Milestones",
                        url = "https://news.example.com/ai-2026",
                        snippet = "Major advances in reasoning and multimodal agents."
                    )
                )
            )
        }
        val viewModel = ChatViewModel(
            app,
            gateway,
            InMemoryChatHistoryStore(),
            StubSpeechGateway(),
            StubFileEngineGateway()
        )

        composeRule.setContent {
            SAITheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = viewModel::send,
                    onRetry = viewModel::retryLastMessage,
                    onDismissError = viewModel::dismissError,
                    onSendSmart = viewModel::sendSmart,
                    onSendWithModes = viewModel::sendSmartWithOptions
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_web_search").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_web_search_chip").assertIsDisplayed()

        composeRule.onNodeWithTag("chat_input").performTextInput("ما جديد الذكاء الاصطناعي اليوم؟")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            gateway.recordedRequests.size == 1 && !viewModel.uiState.value.isGenerating
        }
        composeRule.waitForIdle()

        assertTrue(gateway.recordedRequests.single().forceWebSearch)
        assertEquals(0, composeRule.onAllNodesWithTag("chat_web_search_chip").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("chat_web_sources_section").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_web_source_chip").assertIsDisplayed()
        composeRule.onNodeWithText("news.example.com").assertIsDisplayed()

        composeRule.onNodeWithTag("chat_web_source_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("https://news.example.com/ai-2026").assertIsDisplayed()
    }
}

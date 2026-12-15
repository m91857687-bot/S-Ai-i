package com.sai.app.feature.compliance

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.sai.app.R
import com.sai.app.SAIRoot
import com.sai.app.SAITheme
import com.sai.app.ai.files.FileEngineGateway
import com.sai.app.ai.files.FileEngineInspectResponse
import com.sai.app.ai.orchestrator.OrchestrateRequest
import com.sai.app.ai.orchestrator.OrchestrateResponse
import com.sai.app.ai.orchestrator.OrchestratorGateway
import com.sai.app.ai.speech.SpeechTranscriptionGateway
import com.sai.app.ai.speech.TranscriptionResult
import com.sai.app.data.local.ChatHistoryStore
import com.sai.app.data.local.ChatLocalStore
import com.sai.app.domain.auth.AuthRepository
import com.sai.app.domain.auth.AuthSessionState
import com.sai.app.feature.auth.AuthUiState
import com.sai.app.feature.auth.AuthViewModel
import com.sai.app.feature.auth.LoginScreen
import com.sai.app.feature.chat.ChatMessage
import com.sai.app.feature.chat.ChatScreen
import com.sai.app.feature.chat.ChatViewModel
import com.sai.app.feature.settings.SettingsScreen
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

private class ComplianceFakeOrchestrator : OrchestratorGateway {
    val requests = mutableListOf<OrchestrateRequest>()
    var replyProvider: (OrchestrateRequest) -> String = { req ->
        "Here is sample code:\n```kotlin\nprintln(\"${req.userMessage}\")\n```"
    }

    override fun isConfigured(): Boolean = true

    override suspend fun orchestrate(request: OrchestrateRequest): OrchestrateResponse {
        requests += request
        return OrchestrateResponse(
            success = true,
            requestId = request.requestId,
            replyText = replyProvider(request)
        )
    }

    override suspend fun downloadArtifact(url: String): ByteArray = ByteArray(0)
}

private class ComplianceStubSpeech : SpeechTranscriptionGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun transcribe(audioFile: File, mimeType: String, languageHint: String?) =
        TranscriptionResult("ok")
}

private class ComplianceStubFileEngine : FileEngineGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun inspectDocument(fileName: String, mimeType: String, base64Data: String) =
        FileEngineInspectResponse(success = true)
    override suspend fun downloadFile(downloadUrl: String): ByteArray = ByteArray(0)
}

private class ComplianceMemoryChatStore : ChatHistoryStore {
    private val state = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: Flow<List<ChatMessage>> = state
    override suspend fun save(messages: List<ChatMessage>) {
        state.value = messages
    }
    override suspend fun clear() {
        state.value = emptyList()
    }
}

private class ComplianceFakeAuthRepo : AuthRepository {
    val flow = MutableStateFlow<AuthSessionState>(
        AuthSessionState.Authenticated("u-1", "u1@example.com", "Test User")
    )
    var deleteAccountCalls = 0
    override val sessionState: Flow<AuthSessionState> = flow
    override suspend fun signInWithGoogle() = Unit
    override suspend fun signOut() {
        flow.value = AuthSessionState.Unauthenticated
    }
    override suspend fun refreshSession() = Unit
    override suspend fun currentAccessToken(): String? = null
    override suspend fun deleteAccountData(): Result<Unit> {
        deleteAccountCalls++
        flow.value = AuthSessionState.Unauthenticated
        return Result.success(Unit)
    }
    override fun isConfigured(): Boolean = true
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayComplianceAndUxRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `chat renders markdown code blocks, AI disclaimer, report dialog, regenerate, and edit prompt`() {
        val gateway = ComplianceFakeOrchestrator()
        var callCount = 0
        gateway.replyProvider = { req ->
            callCount++
            if (callCount == 1) {
                "First answer:\n```kotlin\nval x = 1\n```"
            } else {
                "Regenerated answer for ${req.userMessage}"
            }
        }
        val vm = ChatViewModel(app, gateway, ComplianceMemoryChatStore(), ComplianceStubSpeech(), ComplianceStubFileEngine())

        composeRule.setContent {
            SAITheme(languageMode = "en") {
                val state by vm.uiState.collectAsStateWithLifecycle()
                ChatScreen(
                    uiState = state,
                    onSend = vm::send,
                    onRetry = vm::retryLastMessage,
                    onDismissError = vm::dismissError,
                    onSendSmart = vm::sendSmart,
                    onRegenerateResponse = vm::regenerateResponse,
                    onReportMessage = vm::reportAiMessage
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chat_ai_disclaimer").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_disclaimer_info_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("chat_disclaimer_info_dialog").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("chat_input").performTextInput("Original prompt")
        composeRule.onNodeWithTag("chat_send_button").performClick()
        composeRule.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isGenerating && vm.uiState.value.messages.size == 2
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("markdown_code_block").assertIsDisplayed()
        composeRule.onNodeWithTag("markdown_copy_code_button").assertIsDisplayed()

        // Report AI content dialog flow
        composeRule.onNodeWithTag("chat_report_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_ai_content_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("report_submit_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_report_submitted").assertIsDisplayed()

        // Regenerate replaces last assistant reply without duplicating user message
        composeRule.onNodeWithTag("chat_regenerate_button").performClick()
        composeRule.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isGenerating && callCount == 2
        }
        composeRule.waitForIdle()
        assertEquals(2, vm.uiState.value.messages.size)
        composeRule.onNodeWithText("Regenerated answer for Original prompt").assertIsDisplayed()

        // Edit user message copies prompt back into composer
        composeRule.onNodeWithTag("chat_edit_message_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chat_input").assertTextContains("Original prompt")
    }

    @Test
    fun `login screen exposes privacy policy and terms of service dialogs`() {
        composeRule.setContent {
            SAITheme(languageMode = "en") {
                LoginScreen(
                    uiState = AuthUiState(isConfigured = true),
                    onGoogleSignIn = {},
                    onRetryRefresh = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login_privacy_policy_link").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legal_document_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("legal_dialog_close_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login_terms_link").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("legal_document_dialog").assertIsDisplayed()
    }

    @Test
    fun `settings hides dev worker pool by default and requires confirmation for clear chat and delete account`() {
        var cleared = false
        var deleteCalled = false

        composeRule.setContent {
            SAITheme(languageMode = "en") {
                SettingsScreen(
                    onBack = {},
                    userDisplayName = "User",
                    userEmail = "user@example.com",
                    onClearChat = { cleared = true },
                    onDeleteAccount = { cb ->
                        deleteCalled = true
                        cb(Result.success(Unit))
                    }
                )
            }
        }
        composeRule.waitForIdle()

        assertEquals(0, composeRule.onAllNodesWithTag("settings_worker_pool_card").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("settings_privacy_policy_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_terms_row").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_clear_chat_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_clear_chat_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_clear_chat_button").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)

        composeRule.onNodeWithTag("settings_delete_account_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_account_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_account_button").performClick()
        composeRule.waitForIdle()
        assertTrue(deleteCalled)
    }

    @Test
    fun `drawer search filters saved chats and delete requires confirmation`() = runBlocking {
        val localStore = ChatLocalStore(app)
        localStore.clearAll()
        localStore.saveConversation(
            conversationId = "c-alpha",
            title = "Kotlin Architecture",
            messages = listOf(ChatMessage(1L, "Kotlin Architecture", fromUser = true))
        )
        localStore.saveConversation(
            conversationId = "c-beta",
            title = "Travel Itinerary",
            messages = listOf(ChatMessage(2L, "Travel Itinerary", fromUser = true))
        )

        val vm = ChatViewModel(app, ComplianceFakeOrchestrator(), localStore, ComplianceStubSpeech(), ComplianceStubFileEngine())

        composeRule.setContent {
            SAITheme(languageMode = "en") {
                SAIRoot(
                    authState = AuthUiState(
                        sessionState = AuthSessionState.Authenticated("u1", "u1@example.com", "User")
                    ),
                    onGoogleSignIn = {},
                    onRetryRefresh = {},
                    onSignOut = {},
                    chatViewModel = vm
                )
            }
        }
        composeRule.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.uiState.value.savedConversations.size == 2
        }

        composeRule.onNodeWithTag("account_menu_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("drawer_saved_chats_list").performScrollToNode(hasTestTag("drawer_search_input"))
        composeRule.onNodeWithTag("drawer_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_search_input").performTextInput("zzzz-nomatch")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_saved_chats_list").performScrollToNode(hasTestTag("drawer_no_search_results"))
        composeRule.onNodeWithTag("drawer_no_search_results").assertIsDisplayed()

        // Confirm delete dialog on matching saved chat
        composeRule.onNodeWithContentDescription(app.getString(R.string.action_dismiss)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_search_input").performTextInput("Travel")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_saved_chats_list").performScrollToNode(hasText("Travel Itinerary"))
        composeRule.onNode(hasText("Travel Itinerary") and hasAnyAncestor(hasTestTag("drawer_saved_chats_list"))).assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_saved_chats_list").performScrollToNode(hasContentDescription(app.getString(R.string.drawer_delete_chat)))
        composeRule.onNodeWithContentDescription(app.getString(R.string.drawer_delete_chat)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_chat_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_chat_button").performClick()
        composeRule.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.uiState.value.savedConversations.size == 1
        }

        assertEquals(1, localStore.conversations.first().size)
        localStore.clearAll()
    }

    @Test
    fun `ChatLocalStore SQLite shares data across instances and AuthViewModel deletes account data`() = runBlocking {
        val storeA = ChatLocalStore(app)
        storeA.clearAll()
        storeA.saveConversation(
            conversationId = "sqlite-conv",
            title = "SQLite Test",
            messages = listOf(ChatMessage(100L, "Persisted in SQLite", fromUser = true))
        )

        val storeB = ChatLocalStore(app)
        val loaded = storeB.conversations.first()
        assertEquals(1, loaded.size)
        assertEquals("SQLite Test", loaded.first().title)

        val fakeAuth = ComplianceFakeAuthRepo()
        val authVm = AuthViewModel(fakeAuth)
        var localWiped = false
        var completed = false
        authVm.deleteAccount(
            clearLocalStorage = {
                storeB.clearAll()
                localWiped = true
            },
            onResult = { completed = it.isSuccess }
        )
        composeRule.waitUntil(10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            completed
        }
        assertTrue(localWiped)
        assertEquals(1, fakeAuth.deleteAccountCalls)
        assertTrue(storeA.conversations.first().isEmpty())
    }
}

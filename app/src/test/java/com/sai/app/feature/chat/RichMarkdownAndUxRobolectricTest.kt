package com.sai.app.feature.chat

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.sai.app.SAITheme
import com.sai.app.ai.files.FileEngineGateway
import com.sai.app.ai.files.FileEngineInspectResponse
import com.sai.app.ai.orchestrator.OrchestrateRequest
import com.sai.app.ai.orchestrator.OrchestrateResponse
import com.sai.app.ai.orchestrator.OrchestratorGateway
import com.sai.app.ai.speech.SpeechTranscriptionGateway
import com.sai.app.ai.speech.TranscriptionResult
import com.sai.app.core.ui.MarkdownMessageText
import com.sai.app.core.ui.enrichCountryFlags
import com.sai.app.core.ui.formatTableAsCsv
import com.sai.app.core.ui.highlightCodeSyntax
import com.sai.app.data.local.ChatHistoryStore
import com.sai.app.feature.settings.SettingsScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

private class RecordingSpeechGateway : SpeechTranscriptionGateway {
    var lastHint: String? = null
    override fun isConfigured(): Boolean = true
    override suspend fun transcribe(audioFile: File, mimeType: String, languageHint: String?): TranscriptionResult {
        lastHint = languageHint
        return TranscriptionResult("مرحبا بالعالم", "ar")
    }
}

private class DummyOrchestratorGateway : OrchestratorGateway {
    var lastMessage: String? = null
    override fun isConfigured(): Boolean = true
    override suspend fun orchestrate(request: OrchestrateRequest): OrchestrateResponse {
        lastMessage = request.userMessage
        return OrchestrateResponse(success = true, requestId = request.requestId, replyText = "تم التعديل")
    }
    override suspend fun downloadArtifact(url: String): ByteArray = ByteArray(0)
}

private class DummyFileGateway : FileEngineGateway {
    override fun isConfigured(): Boolean = true
    override suspend fun inspectDocument(fileName: String, mimeType: String, base64Data: String) =
        FileEngineInspectResponse(success = true)
    override suspend fun downloadFile(downloadUrl: String): ByteArray = ByteArray(0)
}

private class DummyHistoryStore : ChatHistoryStore {
    private val flow = MutableStateFlow<List<ChatMessage>>(emptyList())
    override val messages: Flow<List<ChatMessage>> = flow
    override suspend fun save(messages: List<ChatMessage>) { flow.value = messages }
    override suspend fun clear() { flow.value = emptyList() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RichMarkdownAndUxRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `enrichCountryFlags appends Arabic and English flags without mutating URLs`() {
        val sample = "زيارة السعودية ومصر و Japan عبر https://egypt.example.com"
        val enriched = enrichCountryFlags(sample)
        assertTrue(enriched.contains("السعودية 🇸🇦"))
        assertTrue(enriched.contains("مصر 🇪🇬"))
        assertTrue(enriched.contains("Japan 🇯🇵"))
        assertTrue(enriched.contains("https://egypt.example.com"))
        assertFalse(enriched.contains("https://egypt 🇪🇬"))
    }

    @Test
    fun `highlightCodeSyntax applies colorful spans and formatTableAsCsv escapes cells`() {
        val code = "fun hello() {\n  // comment\n  val x = \"hi\"\n}"
        val highlighted = highlightCodeSyntax(code, "kotlin")
        assertTrue(highlighted.spanStyles.isNotEmpty())

        val csv = formatTableAsCsv(listOf("Country", "Capital"), listOf(listOf("Egypt", "Cairo")))
        assertEquals("Country,Capital\nEgypt,Cairo", csv)
    }

    @Test
    fun `markdown renders links dialog, code copy & edit dialog, and interactive movable table`() {
        var capturedLang = ""
        var capturedCode = ""
        var capturedInstruction = ""

        val richMarkdown = """
            **مرحبا** زر [OpenAI](https://openai.com) في مصر

            | الدولة | العاصمة |
            | --- | --- |
            | مصر | القاهرة |

            ```kotlin
            val count = 1
            ```
        """.trimIndent()

        composeRule.setContent {
            SAITheme(languageMode = "ar") {
                MarkdownMessageText(
                    markdown = richMarkdown,
                    onRequestCodeEdit = { lang, code, instruction ->
                        capturedLang = lang
                        capturedCode = code
                        capturedInstruction = instruction
                    }
                )
            }
        }
        composeRule.waitForIdle()

        // No literal ** anywhere in rendered output
        assertEquals(0, composeRule.onAllNodesWithTextContains("**").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("OpenAI", substring = true).assertIsDisplayed()

        // Interactive table dialog
        composeRule.onNodeWithTag("markdown_table_card").assertIsDisplayed()
        composeRule.onNodeWithTag("markdown_expand_table_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("interactive_table_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("interactive_table_copy_csv_button").performClick()
        composeRule.onNodeWithTag("interactive_table_close_button").performClick()
        composeRule.waitForIdle()

        // Code block copy & edit request dialog
        composeRule.onNodeWithTag("markdown_code_block").assertIsDisplayed()
        composeRule.onNodeWithTag("markdown_copy_code_button").performClick()
        composeRule.onNodeWithTag("markdown_edit_code_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("code_edit_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("code_edit_instruction_input").performTextInput("اجعله يطبع 2")
        composeRule.onNodeWithTag("code_edit_send_button").performClick()
        composeRule.waitForIdle()

        assertEquals("kotlin", capturedLang)
        assertEquals("val count = 1", capturedCode.trim())
        assertEquals("اجعله يطبع 2", capturedInstruction)
    }

    @Test
    fun `link tap opens action dialog with open and copy buttons`() {
        composeRule.setContent {
            SAITheme {
                MarkdownMessageText(markdown = "Visit [Example Website](https://example.com)")
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Visit Example Website").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("link_action_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("link_dialog_open_button").assertIsDisplayed()
        composeRule.onNodeWithTag("link_dialog_copy_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("link_action_dialog").fetchSemanticsNodes().size)
    }

    @Test
    fun `public settings completely omits Cloudflare worker pool UI even after repeated footer taps`() {
        composeRule.setContent {
            SAITheme {
                SettingsScreen(
                    onBack = {},
                    userDisplayName = "Public User",
                    userEmail = "public@example.com"
                )
            }
        }
        composeRule.waitForIdle()

        repeat(8) {
            composeRule.onNodeWithTag("settings_version_footer").performScrollTo().performClick()
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithTag("settings_worker_pool_card").fetchSemanticsNodes().size)
    }

    @Test
    fun `requestCodeModification sends formatted code edit prompt to orchestrator`() {
        val orch = DummyOrchestratorGateway()
        val vm = ChatViewModel(app, orch, DummyHistoryStore(), RecordingSpeechGateway(), DummyFileGateway())
        vm.requestCodeModification("python", "print(1)", "أضف حلقة تكرار")
        composeRule.waitUntil(timeoutMillis = 3_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            orch.lastMessage != null
        }
        assertTrue(orch.lastMessage!!.contains("أضف حلقة تكرار"))
        assertTrue(orch.lastMessage!!.contains("```python"))
        assertTrue(orch.lastMessage!!.contains("print(1)"))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextContains(needle: String) =
        onAllNodes(androidx.compose.ui.test.hasText(needle, substring = true))
}

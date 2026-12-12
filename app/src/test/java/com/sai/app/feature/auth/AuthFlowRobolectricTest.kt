package com.sai.app.feature.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sai.app.MainActivity
import com.sai.app.SAITheme
import com.sai.app.SAIRoot
import com.sai.app.core.config.SupabaseConfig
import com.sai.app.domain.auth.AuthRepository
import com.sai.app.domain.auth.AuthSessionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeAuthRepository(
    initialSession: AuthSessionState = AuthSessionState.Unauthenticated,
    private val configured: Boolean = true
) : AuthRepository {
    val sessionFlow = MutableStateFlow(initialSession)
    var signInCalls = 0
    var signOutCalls = 0
    var signInError: Throwable? = null

    override val sessionState: Flow<AuthSessionState> = sessionFlow

    override suspend fun signInWithGoogle() {
        signInCalls++
        signInError?.let { throw it }
    }

    override suspend fun signOut() {
        signOutCalls++
        sessionFlow.value = AuthSessionState.Unauthenticated
    }

    override suspend fun refreshSession() = Unit

    override suspend fun currentAccessToken(): String? = null

    override fun isConfigured(): Boolean = configured
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthFlowRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `supabase public config is wired into BuildConfig`() {
        assertTrue(SupabaseConfig.isConfigured)
        assertTrue(SupabaseConfig.url.startsWith("https://"))
        assertTrue(SupabaseConfig.anonKey.startsWith("sb_publishable_"))
    }

    @Test
    fun `unauthenticated user sees Google-only login screen and cannot access chat`() {
        val repo = FakeAuthRepository(AuthSessionState.Unauthenticated)
        val viewModel = AuthViewModel(repo)

        composeRule.setContent {
            SAITheme {
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                SAIRoot(
                    authState = state,
                    onGoogleSignIn = viewModel::startGoogleSignIn,
                    onRetryRefresh = viewModel::retrySessionRefresh,
                    onSignOut = viewModel::signOut
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("login_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("authenticated_app").assertDoesNotExist()
        composeRule.onNodeWithTag("chat_input").assertDoesNotExist()
    }

    @Test
    fun `saved session automatically restores authenticated app without login screen`() {
        val repo = FakeAuthRepository(AuthSessionState.Initializing)
        val viewModel = AuthViewModel(repo)

        composeRule.setContent {
            SAITheme {
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                SAIRoot(
                    authState = state,
                    onGoogleSignIn = viewModel::startGoogleSignIn,
                    onRetryRefresh = viewModel::retrySessionRefresh,
                    onSignOut = viewModel::signOut
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_loading_screen").assertIsDisplayed()

        repo.sessionFlow.value = AuthSessionState.Authenticated(
            userId = "user-123",
            email = "test@example.com",
            displayName = "Test User"
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("authenticated_app").assertIsDisplayed()
        composeRule.onNodeWithTag("login_screen").assertDoesNotExist()
    }

    @Test
    fun `sign out from account panel clears session and returns to login gate`() {
        val repo = FakeAuthRepository(
            AuthSessionState.Authenticated(
                userId = "user-123",
                email = "test@example.com",
                displayName = "Test User"
            )
        )
        val viewModel = AuthViewModel(repo)

        composeRule.setContent {
            SAITheme {
                val state = viewModel.uiState.collectAsStateWithLifecycle().value
                SAIRoot(
                    authState = state,
                    onGoogleSignIn = viewModel::startGoogleSignIn,
                    onRetryRefresh = viewModel::retrySessionRefresh,
                    onSignOut = viewModel::signOut
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("authenticated_app").assertIsDisplayed()

        composeRule.onNodeWithTag("account_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_email").assertIsDisplayed()

        composeRule.onNodeWithTag("sign_out_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, repo.signOutCalls)
        composeRule.onNodeWithTag("login_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("authenticated_app").assertDoesNotExist()
    }

    @Test
    fun `oauth cancellation and provider errors reset loading and show message`() = runTest {
        val repo = FakeAuthRepository(AuthSessionState.Unauthenticated)
        val viewModel = AuthViewModel(repo)

        viewModel.startGoogleSignIn()
        assertTrue(viewModel.uiState.value.isSigningIn)
        assertTrue(viewModel.uiState.value.awaitingOAuthCallback)

        viewModel.onAppResumedWithoutCallback()
        assertFalse(viewModel.uiState.value.isSigningIn)
        assertFalse(viewModel.uiState.value.awaitingOAuthCallback)
        assertTrue(viewModel.uiState.value.errorMessage?.contains("إلغاء") == true)

        viewModel.onOAuthDeepLinkError(isCancelled = true, description = null)
        assertTrue(viewModel.uiState.value.errorMessage?.contains("إلغاء") == true)

        repo.signInError = IllegalStateException("Unsupported provider: provider is not enabled")
        viewModel.startGoogleSignIn()
        composeRule.waitForIdle()
        assertFalse(viewModel.uiState.value.isSigningIn)
        assertNull(
            (viewModel.uiState.value.sessionState as? AuthSessionState.Authenticated)
        )
    }

    @Test
    fun `main activity processes sai auth error deep link intent`() {
        val errorIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("sai://auth?error=access_denied&error_description=User+cancelled")
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java, errorIntent).setup()
        val activity = controller.get()
        assertFalse(activity.isFinishing)
    }
}

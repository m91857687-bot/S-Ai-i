package com.sai.admin

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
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

private class FakeAdminAuthGateway : AdminAuthGateway {
    val state = MutableStateFlow<AdminAuthState>(AdminAuthState.Unauthenticated)
    var signOutCalls = 0
    override val authState: Flow<AdminAuthState> = state
    override suspend fun signInWithGoogle() {
        state.value = AdminAuthState.AuthenticatedOwner("owner-id", "m70856991@gmail.com")
    }
    override suspend fun signOut() {
        signOutCalls += 1
        state.value = AdminAuthState.Unauthenticated
    }
    override suspend fun currentAccessToken(forceRefresh: Boolean): String = "owner-jwt"
    override fun handleDeepLink(intent: Intent) = Unit
}

private class FakeAdminApiGateway : AdminApiGateway {
    var workers = mutableListOf(
        AdminWorkerDto(
            id = "w1",
            name = "Eco 1 Primary",
            workerUrl = "https://eco1.example.workers.dev",
            ecosystemId = 1,
            maxUsers = 30
        )
    )
    var users = mutableListOf(
        AdminUserDto(
            id = "owner-id",
            email = "m70856991@gmail.com",
            displayName = "Owner",
            ecosystemId = 1,
            conversationCount = 5,
            messageCount = 24
        ),
        AdminUserDto(
            id = "user-2",
            email = "member@example.com",
            displayName = "Member",
            ecosystemId = 1,
            conversationCount = 2,
            messageCount = 9
        )
    )
    var dist = AdminDistributionDto(
        routingMode = "user_quota_slot",
        defaultMaxUsersPerWorker = 30,
        ecosystemCount = 3
    )

    override suspend fun fetchOverview(baseUrl: String): AdminOverviewResponse {
        return AdminOverviewResponse(
            success = true,
            ownerEmail = "m70856991@gmail.com",
            stats = AdminStatsDto(
                totalUsers = users.size,
                totalConversations = 7,
                totalMessages = 33,
                totalRequests = 40,
                activeWorkersCount = workers.size,
                ecosystemUserCounts = mapOf(
                    "1" to users.count { it.ecosystemId == 1 },
                    "2" to users.count { it.ecosystemId == 2 },
                    "3" to users.count { it.ecosystemId == 3 }
                )
            ),
            workers = workers.toList(),
            distribution = dist,
            users = users.toList()
        )
    }

    override suspend fun addOrUpdateWorker(baseUrl: String, payload: AddWorkerPayload): AdminWorkerDto {
        val created = AdminWorkerDto(
            id = "w_${workers.size + 1}",
            name = payload.name,
            workerUrl = payload.workerUrl,
            ecosystemId = payload.ecosystemId,
            maxUsers = payload.maxUsers,
            notes = payload.notes
        )
        workers.add(created)
        return created
    }

    override suspend fun testWorker(baseUrl: String, workerUrl: String): WorkerProbeState =
        WorkerProbeState(online = true, statusCode = 200, latencyMs = 42L)

    override suspend fun deleteWorker(baseUrl: String, workerId: String) {
        workers.removeAll { it.id == workerId }
    }

    override suspend fun updateDistribution(
        baseUrl: String,
        payload: UpdateDistributionPayload
    ): AdminDistributionDto {
        dist = AdminDistributionDto(
            routingMode = payload.routingMode,
            defaultMaxUsersPerWorker = payload.defaultMaxUsersPerWorker,
            ecosystemCount = payload.ecosystemCount
        )
        return dist
    }

    override suspend fun assignUserEcosystem(baseUrl: String, userId: String, ecosystemId: Int) {
        users = users.map { if (it.id == userId) it.copy(ecosystemId = ecosystemId) else it }.toMutableList()
    }

    override suspend fun deleteUser(baseUrl: String, userId: String) {
        users.removeAll { it.id == userId }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminAccessAndStateRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun `owner check accepts only m70856991 gmail account`() {
        assertTrue(AdminConfig.isAuthorizedOwnerEmail("m70856991@gmail.com"))
        assertTrue(AdminConfig.isAuthorizedOwnerEmail("  M70856991@gmail.com "))
        assertFalse(AdminConfig.isAuthorizedOwnerEmail("someone@gmail.com"))
        assertFalse(AdminConfig.isAuthorizedOwnerEmail(""))
        assertFalse(AdminConfig.isAuthorizedOwnerEmail(null))
    }

    @Test
    fun `non-owner sign-in triggers signOut and blocks dashboard`() {
        val auth = FakeAdminAuthGateway()
        val api = FakeAdminApiGateway()
        val vm = AdminViewModel(app, auth, api, AdminPreferencesStore(app))

        auth.state.value = AdminAuthState.AccessDenied("intruder@example.com")
        composeRule.setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            AdminAppRoot(
                uiState = state,
                onSignInGoogle = vm::signInWithGoogle,
                onSaveGatewayUrl = vm::saveGatewayUrl,
                onSignOut = vm::signOut,
                onSelectTab = vm::selectTab,
                onRefresh = vm::refreshOverview,
                onAddWorker = vm::addWorker,
                onTestWorker = vm::testWorkerHealth,
                onDeleteWorker = vm::deleteWorker,
                onUpdateDistribution = vm::updateDistribution,
                onSearchUsers = vm::updateUserSearch,
                onAssignUserEcosystem = vm::assignUserEcosystem,
                onDeleteUser = vm::deleteUserAccount
            )
        }

        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            auth.signOutCalls >= 1
        }
        assertEquals(0, composeRule.onAllNodesWithTag("admin_dashboard").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("admin_google_signin_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `owner dashboard manages overview distribution, workers, and accounts`() {
        val auth = FakeAdminAuthGateway()
        val api = FakeAdminApiGateway()
        val vm = AdminViewModel(app, auth, api, AdminPreferencesStore(app))

        composeRule.setContent {
            val state by vm.uiState.collectAsStateWithLifecycle()
            AdminAppRoot(
                uiState = state,
                onSignInGoogle = vm::signInWithGoogle,
                onSaveGatewayUrl = vm::saveGatewayUrl,
                onSignOut = vm::signOut,
                onSelectTab = vm::selectTab,
                onRefresh = vm::refreshOverview,
                onAddWorker = vm::addWorker,
                onTestWorker = vm::testWorkerHealth,
                onDeleteWorker = vm::deleteWorker,
                onUpdateDistribution = vm::updateDistribution,
                onSearchUsers = vm::updateUserSearch,
                onAssignUserEcosystem = vm::assignUserEcosystem,
                onDeleteUser = vm::deleteUserAccount
            )
        }
        composeRule.waitForIdle()

        // Sign in as owner
        composeRule.onNodeWithTag("admin_google_signin_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.uiState.value.workers.isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_dashboard").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_stat_users").assertIsDisplayed()

        // Update distribution mode
        composeRule.onNodeWithTag("admin_mode_round_robin").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_save_distribution_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            api.dist.routingMode == "round_robin"
        }

        // Workers tab: inspect models card + test worker + add worker
        composeRule.onNodeWithTag("admin_tab_workers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_models_card").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_workers_list").performScrollToNode(hasTestTag("admin_worker_card_w1"))
        composeRule.onNodeWithTag("admin_test_worker_w1").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.uiState.value.workerProbes["https://eco1.example.workers.dev"]?.online == true
        }
        composeRule.onNodeWithTag("admin_add_worker_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_add_worker_name_input").performTextInput("Eco 2 Node")
        composeRule.onNodeWithTag("admin_add_worker_url_input").performTextInput("https://eco2.example.workers.dev")
        composeRule.onNodeWithTag("admin_add_worker_eco_2").performClick()
        composeRule.onNodeWithTag("admin_add_worker_save").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            api.workers.size == 2
        }

        // Users tab: search, reassign ecosystem, and delete non-owner account
        composeRule.onNodeWithTag("admin_tab_users").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_user_search_input").performTextInput("member@example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_users_list").performScrollToNode(hasTestTag("admin_user_card_user-2"))
        composeRule.onNodeWithTag("admin_user_card_user-2").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_assign_eco_user-2_2").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            api.users.first { it.id == "user-2" }.ecosystemId == 2
        }
        composeRule.onNodeWithTag("admin_delete_user_user-2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_confirm_delete_user").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            api.users.none { it.id == "user-2" }
        }
    }
}

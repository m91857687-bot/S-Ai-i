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
            maxUsers = 30,
            isActive = true
        )
    )
    var users = mutableListOf(
        AdminUserDto(
            id = "owner-id",
            email = "m70856991@gmail.com",
            displayName = "Owner",
            ecosystemId = 1,
            conversationCount = 5,
            messageCount = 24,
            requestCount = 12
        ),
        AdminUserDto(
            id = "user-2",
            email = "member@example.com",
            displayName = "Member",
            ecosystemId = 1,
            conversationCount = 2,
            messageCount = 9,
            requestCount = 4
        )
    )
    var dist = AdminDistributionDto(
        routingMode = "user_quota_slot",
        defaultMaxUsersPerWorker = 30,
        ecosystemCount = 3
    )
    var appConfig = AdminAppConfigDto()
    var activities = mutableListOf(
        AdminActivityDto(
            requestId = "req-ok",
            ownerId = "user-2",
            userEmail = "member@example.com",
            endpoint = "/v1/orchestrate",
            status = "COMPLETED",
            taskSummary = "ملخص مقال",
            modelsUsed = listOf("@cf/google/gemma-4-26b-a4b-it"),
            elapsedMs = 310L
        ),
        AdminActivityDto(
            requestId = "req-err",
            ownerId = "user-2",
            userEmail = "member@example.com",
            endpoint = "/v1/orchestrate",
            status = "FAILED",
            errorMessage = "Upstream timeout",
            taskSummary = "إنشاء صورة",
            elapsedMs = 5200L
        )
    )
    var reports = mutableListOf(
        AdminReportDto(
            id = "rep-1",
            ownerId = "user-2",
            userEmail = "member@example.com",
            reason = "رد غير دقيق",
            details = "الرد يحتاج مراجعة",
            messageExcerpt = "نص الرد المبلغ عنه",
            status = "open"
        )
    )
    var userConversations = listOf(
        AdminUserConversationDto(
            id = "conv-1",
            title = "اختبار تطبيق أندرويد",
            messageCount = 2,
            recentMessages = listOf(
                AdminMessagePreviewDto(role = "user", text = "مرحباً"),
                AdminMessagePreviewDto(role = "model", text = "أهلاً بك!")
            )
        )
    )

    override suspend fun fetchOverview(baseUrl: String): AdminOverviewResponse {
        return AdminOverviewResponse(
            success = true,
            ownerEmail = "m70856991@gmail.com",
            stats = AdminStatsDto(
                totalUsers = users.size,
                activeUsers24h = 2,
                activeUsers7d = 2,
                bannedUsersCount = users.count { it.isBanned },
                totalConversations = 7,
                totalMessages = 33,
                totalRequests = 40,
                failedRequests24h = activities.count { it.status == "FAILED" },
                openReportsCount = reports.count { it.status == "open" },
                activeWorkersCount = workers.count { it.isActive },
                ecosystemUserCounts = mapOf(
                    "1" to users.count { it.ecosystemId == 1 },
                    "2" to users.count { it.ecosystemId == 2 },
                    "3" to users.count { it.ecosystemId == 3 }
                )
            ),
            workers = workers.toList(),
            distribution = dist,
            appConfig = appConfig,
            users = users.toList(),
            recentActivity = activities.toList(),
            reports = reports.toList()
        )
    }

    override suspend fun addOrUpdateWorker(baseUrl: String, payload: AddWorkerPayload): AdminWorkerDto {
        val created = AdminWorkerDto(
            id = "w_${workers.size + 1}",
            name = payload.name,
            workerUrl = payload.workerUrl,
            ecosystemId = payload.ecosystemId,
            maxUsers = payload.maxUsers,
            notes = payload.notes,
            isActive = true
        )
        workers.add(created)
        return created
    }

    override suspend fun toggleWorkerActive(baseUrl: String, workerId: String, isActive: Boolean): AdminWorkerDto? {
        workers = workers.map { if (it.id == workerId) it.copy(isActive = isActive) else it }.toMutableList()
        return workers.firstOrNull { it.id == workerId }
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

    override suspend fun banUser(baseUrl: String, userId: String, email: String, reason: String) {
        users = users.map { if (it.id == userId) it.copy(isBanned = true, banReason = reason) else it }.toMutableList()
    }

    override suspend fun unbanUser(baseUrl: String, userId: String) {
        users = users.map { if (it.id == userId) it.copy(isBanned = false, banReason = "") else it }.toMutableList()
    }

    override suspend fun fetchUserConversations(baseUrl: String, userId: String): List<AdminUserConversationDto> =
        userConversations

    override suspend fun deleteUser(baseUrl: String, userId: String) {
        users.removeAll { it.id == userId }
    }

    override suspend fun updateAppConfig(baseUrl: String, config: AdminAppConfigDto): AdminAppConfigDto {
        appConfig = config
        return appConfig
    }

    override suspend fun resolveReport(baseUrl: String, reportId: String, status: String): AdminReportDto? {
        reports = reports.map { if (it.id == reportId) it.copy(status = status) else it }.toMutableList()
        return reports.firstOrNull { it.id == reportId }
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

    private fun renderApp(vm: AdminViewModel) {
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
                onToggleWorkerActive = vm::toggleWorkerActive,
                onTestWorker = vm::testWorkerHealth,
                onTestAllWorkers = vm::testAllWorkers,
                onDeleteWorker = vm::deleteWorker,
                onUpdateDistribution = vm::updateDistribution,
                onUpdateAppConfig = vm::updateAppConfig,
                onSetActivityFilter = vm::setActivityFilter,
                onResolveReport = vm::resolveReport,
                onSearchUsers = vm::updateUserSearch,
                onSetUserFilter = vm::setUserFilter,
                onAssignUserEcosystem = vm::assignUserEcosystem,
                onBanUser = vm::banUser,
                onUnbanUser = vm::unbanUser,
                onInspectUserConversations = vm::inspectUserConversations,
                onDismissUserInspection = vm::dismissUserInspection,
                onDeleteUser = vm::deleteUserAccount,
                onClearFeedback = vm::clearFeedback
            )
        }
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
        renderApp(vm)

        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            auth.signOutCalls >= 1
        }
        assertEquals(0, composeRule.onAllNodesWithTag("admin_dashboard").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("admin_google_signin_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `owner dashboard manages overview live controls, monitor, workers, and user bans`() {
        val auth = FakeAdminAuthGateway()
        val api = FakeAdminApiGateway()
        val vm = AdminViewModel(app, auth, api, AdminPreferencesStore(app))

        renderApp(vm)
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

        // Live control toggles: turn on maintenance & turn off image gen
        composeRule.onNodeWithTag("admin_switch_maintenance").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_switch_image_gen").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_save_app_config_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && api.appConfig.maintenanceMode && !api.appConfig.allowImageGen
        }

        // Update distribution mode
        composeRule.onNodeWithTag("admin_mode_round_robin").performScrollTo().performClick()
        composeRule.onNodeWithTag("admin_save_distribution_button").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && api.dist.routingMode == "round_robin"
        }

        // Monitor tab: verify reports, resolve report, and filter errors
        composeRule.onNodeWithTag("admin_tab_monitor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_report_card_rep-1").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_resolve_report_rep-1").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && api.reports.first { it.id == "rep-1" }.status == "resolved"
        }
        composeRule.onNodeWithTag("admin_monitor_list").performScrollToNode(hasTestTag("admin_monitor_filter_errors"))
        composeRule.onNodeWithTag("admin_monitor_filter_errors").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_monitor_list").performScrollToNode(hasTestTag("admin_activity_card_req-err"))
        composeRule.onNodeWithTag("admin_activity_card_req-err").assertIsDisplayed()

        // Workers tab: inspect models card, toggle active, test worker, and add worker
        composeRule.onNodeWithTag("admin_tab_workers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_models_card").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_workers_list").performScrollToNode(hasTestTag("admin_worker_card_w1"))
        composeRule.onNodeWithTag("admin_toggle_worker_w1").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && !api.workers.first { it.id == "w1" }.isActive
        }
        composeRule.onNodeWithTag("admin_test_worker_w1").performScrollTo().performClick()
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
            !vm.uiState.value.isMutating && api.workers.size == 2
        }

        // Users tab: search, inspect chats, ban/unban, reassign ecosystem, and delete non-owner account
        composeRule.onNodeWithTag("admin_tab_users").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_user_search_input").performTextInput("member@example.com")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_users_list").performScrollToNode(hasTestTag("admin_user_card_user-2"))
        composeRule.onNodeWithTag("admin_user_card_user-2").assertIsDisplayed()

        // Inspect user conversations
        composeRule.onNodeWithTag("admin_inspect_user_user-2").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.uiState.value.inspectedConversations.isNotEmpty()
        }
        composeRule.onNodeWithTag("admin_inspect_chats_dialog").assertIsDisplayed()
        vm.dismissUserInspection()
        composeRule.waitForIdle()

        // Ban and unban user
        composeRule.onNodeWithTag("admin_ban_user_user-2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_ban_reason_input").performTextInput("إساءة استخدام")
        composeRule.onNodeWithTag("admin_confirm_ban_user").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && api.users.first { it.id == "user-2" }.isBanned
        }
        composeRule.onNodeWithTag("admin_unban_user_user-2").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && !api.users.first { it.id == "user-2" }.isBanned
        }

        composeRule.onNodeWithTag("admin_assign_eco_user-2_2").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && api.users.first { it.id == "user-2" }.ecosystemId == 2
        }
        composeRule.onNodeWithTag("admin_delete_user_user-2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_confirm_delete_user").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.uiState.value.isMutating && api.users.none { it.id == "user-2" }
        }
    }
}

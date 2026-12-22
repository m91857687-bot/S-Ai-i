package com.sai.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val JetBrainsMonoFamily = FontFamily(Font(R.font.jetbrains_mono))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    uiState: AdminUiState,
    ownerEmail: String,
    onSelectTab: (Int) -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
    onSaveGatewayUrl: (String) -> Boolean,
    onAddWorker: (name: String, url: String, ecosystemId: Int, maxUsers: Int, notes: String) -> Unit,
    onToggleWorkerActive: (workerId: String, isActive: Boolean) -> Unit = { _, _ -> },
    onTestWorker: (String) -> Unit,
    onTestAllWorkers: () -> Unit = {},
    onDeleteWorker: (String) -> Unit,
    onUpdateDistribution: (mode: DistributionRoutingMode, maxUsers: Int, ecoCount: Int) -> Unit,
    onUpdateAppConfig: (AdminAppConfigDto) -> Unit = {},
    onSetActivityFilter: (String) -> Unit = {},
    onResolveReport: (reportId: String, status: String) -> Unit = { _, _ -> },
    onSearchUsers: (String) -> Unit,
    onSetUserFilter: (String) -> Unit = {},
    onAssignUserEcosystem: (userId: String, ecosystemId: Int) -> Unit,
    onBanUser: (AdminUserDto, String) -> Unit = { _, _ -> },
    onUnbanUser: (String) -> Unit = {},
    onInspectUserConversations: (AdminUserDto) -> Unit = {},
    onDismissUserInspection: () -> Unit = {},
    onDeleteUser: (String) -> Unit,
    onClearFeedback: () -> Unit = {}
) {
    var showAddWorkerDialog by remember { mutableStateOf(false) }
    var pendingDeleteUser by remember { mutableStateOf<AdminUserDto?>(null) }
    var pendingBanUser by remember { mutableStateOf<AdminUserDto?>(null) }
    var pendingDeleteWorker by remember { mutableStateOf<AdminWorkerDto?>(null) }
    val openReportsCount = remember(uiState.reports) { uiState.reports.count { it.status == "open" } }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_dashboard"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.systemBars.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.admin_app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = ownerEmail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !uiState.isLoading,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_refresh_button")
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.admin_refresh))
                        }
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.admin_sign_out))
                    }
                }
            )
        },
        floatingActionButton = {
            if (uiState.selectedTab == 2) {
                FloatingActionButton(
                    onClick = { showAddWorkerDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("admin_add_worker_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.admin_add_worker))
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = uiState.selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    icon = { Icon(Icons.Default.Analytics, contentDescription = null) },
                    label = { Text(stringResource(R.string.admin_tab_overview), maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_overview")
                )
                NavigationBarItem(
                    selected = uiState.selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    icon = {
                        BadgedBox(badge = {
                            if (openReportsCount > 0) {
                                Badge { Text(openReportsCount.toString()) }
                            }
                        }) {
                            Icon(Icons.Default.MonitorHeart, contentDescription = null)
                        }
                    },
                    label = { Text(stringResource(R.string.admin_tab_monitor), maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_monitor")
                )
                NavigationBarItem(
                    selected = uiState.selectedTab == 2,
                    onClick = { onSelectTab(2) },
                    icon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                    label = { Text(stringResource(R.string.admin_tab_workers), maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_workers")
                )
                NavigationBarItem(
                    selected = uiState.selectedTab == 3,
                    onClick = { onSelectTab(3) },
                    icon = { Icon(Icons.Default.Group, contentDescription = null) },
                    label = { Text(stringResource(R.string.admin_tab_users), maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_users")
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AnimatedVisibility(visible = uiState.errorMessage != null) {
                uiState.errorMessage?.let { err ->
                    FeedbackBanner(
                        message = err,
                        isError = true,
                        onDismiss = onClearFeedback
                    )
                }
            }
            AnimatedVisibility(visible = uiState.statusBanner != null) {
                uiState.statusBanner?.let { banner ->
                    FeedbackBanner(
                        message = banner,
                        isError = false,
                        onDismiss = onClearFeedback
                    )
                }
            }

            AnimatedContent(
                targetState = uiState.selectedTab,
                transitionSpec = { fadeIn(tween(180)).togetherWith(fadeOut(tween(140))) },
                modifier = Modifier.weight(1f),
                label = "admin_tab_content"
            ) { tab ->
                when (tab) {
                    0 -> AdminOverviewTab(
                        uiState = uiState,
                        onSaveGatewayUrl = onSaveGatewayUrl,
                        onUpdateDistribution = onUpdateDistribution,
                        onUpdateAppConfig = onUpdateAppConfig
                    )
                    1 -> AdminMonitorTab(
                        uiState = uiState,
                        onSetFilter = onSetActivityFilter,
                        onResolveReport = onResolveReport,
                        onBanUserFromReport = { uid, email ->
                            val found = uiState.users.firstOrNull { it.id == uid }
                                ?: AdminUserDto(id = uid, email = email)
                            pendingBanUser = found
                        }
                    )
                    2 -> AdminWorkersTab(
                        uiState = uiState,
                        monoFont = JetBrainsMonoFamily,
                        onAddWorker = { showAddWorkerDialog = true },
                        onToggleWorkerActive = onToggleWorkerActive,
                        onTestWorker = onTestWorker,
                        onTestAllWorkers = onTestAllWorkers,
                        onRequestDeleteWorker = { pendingDeleteWorker = it }
                    )
                    else -> AdminUsersTab(
                        uiState = uiState,
                        ownerEmail = ownerEmail,
                        onSearchUsers = onSearchUsers,
                        onSetUserFilter = onSetUserFilter,
                        onAssignUserEcosystem = onAssignUserEcosystem,
                        onRequestBanUser = { pendingBanUser = it },
                        onUnbanUser = onUnbanUser,
                        onInspectUserConversations = onInspectUserConversations,
                        onRequestDeleteUser = { pendingDeleteUser = it }
                    )
                }
            }
        }
    }

    if (showAddWorkerDialog) {
        AddWorkerNodeDialog(
            defaultMaxUsers = uiState.distribution.defaultMaxUsersPerWorker,
            onDismiss = { showAddWorkerDialog = false },
            onConfirm = { name, url, ecoId, maxUsers, notes ->
                onAddWorker(name, url, ecoId, maxUsers, notes)
                showAddWorkerDialog = false
            }
        )
    }

    pendingBanUser?.let { target ->
        BanUserReasonDialog(
            user = target,
            onDismiss = { pendingBanUser = null },
            onConfirm = { reason ->
                pendingBanUser = null
                onBanUser(target, reason)
            }
        )
    }

    uiState.inspectedUser?.let { inspected ->
        InspectUserConversationsDialog(
            user = inspected,
            conversations = uiState.inspectedConversations,
            isLoading = uiState.isLoadingConversations,
            error = uiState.conversationsError,
            onDismiss = onDismissUserInspection
        )
    }

    pendingDeleteWorker?.let { worker ->
        AlertDialog(
            onDismissRequest = { pendingDeleteWorker = null },
            title = { Text(stringResource(R.string.admin_delete_worker_title), fontWeight = FontWeight.Bold) },
            text = { Text("${worker.name}\n${worker.workerUrl}") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteWorker = null
                        onDeleteWorker(worker.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_confirm_delete_worker")
                ) {
                    Text(stringResource(R.string.admin_action_confirm_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteWorker = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            }
        )
    }

    pendingDeleteUser?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteUser = null },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.admin_delete_user_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.admin_delete_user_body, target.email ?: target.id)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteUser = null
                        onDeleteUser(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_confirm_delete_user")
                ) {
                    Text(stringResource(R.string.admin_action_confirm_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteUser = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            },
            modifier = Modifier.testTag("admin_delete_user_dialog")
        )
    }
}

@Composable
private fun FeedbackBanner(message: String, isError: Boolean, onDismiss: () -> Unit) {
    val container = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val borderColor = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        color = container,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp)
            )
            Text(text = message, color = content, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.admin_action_dismiss),
                    tint = content,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun BanUserReasonDialog(
    user: AdminUserDto,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(stringResource(R.string.admin_ban_dialog_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.admin_ban_dialog_body, user.email ?: user.id))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.admin_ban_reason_label)) },
                    modifier = Modifier.fillMaxWidth().testTag("admin_ban_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_confirm_ban_user")
            ) {
                Text(stringResource(R.string.admin_ban_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}

@Composable
private fun InspectUserConversationsDialog(
    user: AdminUserDto,
    conversations: List<AdminUserConversationDto>,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.admin_inspect_chats_title, user.email ?: user.id),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                    error != null -> Text(text = error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    conversations.isEmpty() -> Text(
                        text = stringResource(R.string.admin_inspect_chats_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> conversations.forEach { conv ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = conv.title.ifBlank { conv.id },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.admin_messages) + ": ${conv.messageCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                conv.recentMessages.forEach { msg ->
                                    Text(
                                        text = "${if (msg.role == "user") "👤" else "🤖"} ${msg.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(stringResource(R.string.admin_action_dismiss))
            }
        },
        modifier = Modifier.testTag("admin_inspect_chats_dialog")
    )
}

@Composable
private fun AddWorkerNodeDialog(
    defaultMaxUsers: Int,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String, ecosystemId: Int, maxUsers: Int, notes: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var ecosystemId by remember { mutableIntStateOf(1) }
    var maxUsersDraft by remember { mutableStateOf(defaultMaxUsers.toString()) }
    var notes by remember { mutableStateOf("") }
    val validUrl = AdminConfig.normalizeGatewayUrl(url) != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.admin_add_worker), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.admin_worker_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_add_worker_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.admin_worker_url)) },
                    placeholder = { Text("https://s-ai-eco2.workers.dev") },
                    singleLine = true,
                    isError = url.isNotBlank() && !validUrl,
                    modifier = Modifier.fillMaxWidth().testTag("admin_add_worker_url_input")
                )
                Text(stringResource(R.string.admin_worker_eco), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..3).forEach { eco ->
                        val selected = ecosystemId == eco
                        OutlinedButton(
                            onClick = { ecosystemId = eco },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_add_worker_eco_$eco")
                        ) {
                            Text("$eco")
                        }
                    }
                }
                OutlinedTextField(
                    value = maxUsersDraft,
                    onValueChange = { raw -> maxUsersDraft = raw.filter { it.isDigit() }.take(4) },
                    label = { Text(stringResource(R.string.admin_worker_max_users)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.admin_worker_notes)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val maxU = maxUsersDraft.toIntOrNull()?.coerceIn(1, 10000) ?: 30
                    onConfirm(name, url, ecosystemId, maxU, notes)
                },
                enabled = validUrl,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_add_worker_save")
            ) {
                Text(stringResource(R.string.admin_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}

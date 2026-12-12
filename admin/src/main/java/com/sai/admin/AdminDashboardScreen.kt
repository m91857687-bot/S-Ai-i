package com.sai.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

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
    onTestWorker: (String) -> Unit,
    onDeleteWorker: (String) -> Unit,
    onUpdateDistribution: (mode: DistributionRoutingMode, maxUsers: Int, ecoCount: Int) -> Unit,
    onSearchUsers: (String) -> Unit,
    onAssignUserEcosystem: (userId: String, ecosystemId: Int) -> Unit,
    onDeleteUser: (String) -> Unit
) {
    var showAddWorkerDialog by remember { mutableStateOf(false) }
    var pendingDeleteUser by remember { mutableStateOf<AdminUserDto?>(null) }
    var pendingDeleteWorker by remember { mutableStateOf<AdminWorkerDto?>(null) }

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
                            color = Color(0xFF00C4FF),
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
            if (uiState.selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showAddWorkerDialog = true },
                    containerColor = Color(0xFF0095FF),
                    contentColor = Color.White,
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
                    icon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                    label = { Text(stringResource(R.string.admin_tab_workers), maxLines = 1) },
                    modifier = Modifier.testTag("admin_tab_workers")
                )
                NavigationBarItem(
                    selected = uiState.selectedTab == 2,
                    onClick = { onSelectTab(2) },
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
            uiState.errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            uiState.statusBanner?.let { banner ->
                Surface(
                    color = Color(0xFF0095FF).copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color(0xFF00C4FF).copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = banner,
                        color = Color(0xFF7AD7FF),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            when (uiState.selectedTab) {
                0 -> OverviewAndDistributionTab(
                    uiState = uiState,
                    onSaveGatewayUrl = onSaveGatewayUrl,
                    onUpdateDistribution = onUpdateDistribution
                )
                1 -> WorkersAndModelsTab(
                    uiState = uiState,
                    onAddWorker = { showAddWorkerDialog = true },
                    onTestWorker = onTestWorker,
                    onRequestDeleteWorker = { pendingDeleteWorker = it }
                )
                else -> UsersManagementTab(
                    uiState = uiState,
                    ownerEmail = ownerEmail,
                    onSearchUsers = onSearchUsers,
                    onAssignUserEcosystem = onAssignUserEcosystem,
                    onRequestDeleteUser = { pendingDeleteUser = it }
                )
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

    pendingDeleteWorker?.let { worker ->
        AlertDialog(
            onDismissRequest = { pendingDeleteWorker = null },
            title = { Text("حذف الووركر؟", fontWeight = FontWeight.Bold) },
            text = { Text("${worker.name}\n${worker.workerUrl}") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteWorker = null
                        onDeleteWorker(worker.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("admin_confirm_delete_worker")
                ) {
                    Text(stringResource(R.string.admin_action_confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteWorker = null }) {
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
            text = {
                Text(
                    stringResource(
                        R.string.admin_delete_user_body,
                        target.email ?: target.id
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteUser = null
                        onDeleteUser(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("admin_confirm_delete_user")
                ) {
                    Text(stringResource(R.string.admin_action_confirm_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteUser = null }) {
                    Text(stringResource(R.string.admin_action_cancel))
                }
            },
            modifier = Modifier.testTag("admin_delete_user_dialog")
        )
    }
}

@Composable
private fun OverviewAndDistributionTab(
    uiState: AdminUiState,
    onSaveGatewayUrl: (String) -> Boolean,
    onUpdateDistribution: (DistributionRoutingMode, Int, Int) -> Unit
) {
    var selectedMode by remember(uiState.distribution.routingMode) {
        mutableStateOf(DistributionRoutingMode.fromApi(uiState.distribution.routingMode))
    }
    var maxUsersDraft by remember(uiState.distribution.defaultMaxUsersPerWorker) {
        mutableStateOf(uiState.distribution.defaultMaxUsersPerWorker.toString())
    }
    var ecoCount by remember(uiState.distribution.ecosystemCount) {
        mutableIntStateOf(uiState.distribution.ecosystemCount.coerceIn(1, 3))
    }
    var gatewayDraft by remember(uiState.gatewayUrl) { mutableStateOf(uiState.gatewayUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("admin_overview_list"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                title = stringResource(R.string.admin_total_users),
                value = uiState.stats.totalUsers.toString(),
                icon = Icons.Default.Group,
                modifier = Modifier.weight(1f).testTag("admin_stat_users")
            )
            StatCard(
                title = stringResource(R.string.admin_active_workers),
                value = uiState.stats.activeWorkersCount.toString(),
                icon = Icons.Default.Cloud,
                modifier = Modifier.weight(1f).testTag("admin_stat_workers")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                title = stringResource(R.string.admin_conversations),
                value = uiState.stats.totalConversations.toString(),
                icon = Icons.Default.Hub,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                title = stringResource(R.string.admin_requests),
                value = uiState.stats.totalRequests.toString(),
                icon = Icons.Default.AutoAwesome,
                modifier = Modifier.weight(1f)
            )
        }
        Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_ecosystems_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val total = uiState.stats.totalUsers.coerceAtLeast(1)
                    (1..3).forEach { eco ->
                        val count = uiState.stats.ecosystemUserCounts[eco.toString()] ?: 0
                        val ratio = (count.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.admin_ecosystem_item, eco),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "$count مستخدم",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFF00C4FF)
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = Color(0xFF0095FF),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_distribution_card")
        ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_distribution_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    listOf(
                        DistributionRoutingMode.USER_QUOTA_SLOT to stringResource(R.string.admin_routing_quota),
                        DistributionRoutingMode.ROUND_ROBIN to stringResource(R.string.admin_routing_round_robin),
                        DistributionRoutingMode.FAILOVER_ONLY to stringResource(R.string.admin_routing_failover)
                    ).forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedMode = mode }
                                .padding(vertical = 4.dp)
                                .testTag("admin_mode_${mode.apiValue}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode }
                            )
                            Text(text = label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    OutlinedTextField(
                        value = maxUsersDraft,
                        onValueChange = { raw -> maxUsersDraft = raw.filter { it.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.admin_max_users_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_max_users_input")
                    )

                    Text(
                        text = stringResource(R.string.admin_eco_count_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..3).forEach { count ->
                            val selected = ecoCount == count
                            OutlinedButton(
                                onClick = { ecoCount = count },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) Color(0xFF00C4FF) else MaterialTheme.colorScheme.outlineVariant
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selected) Color(0xFF0095FF).copy(alpha = 0.16f) else Color.Transparent
                                ),
                                modifier = Modifier.testTag("admin_eco_count_$count")
                            ) {
                                Text("$count")
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val parsedMax = maxUsersDraft.toIntOrNull()?.coerceIn(1, 10000) ?: 30
                            onUpdateDistribution(selectedMode, parsedMax, ecoCount)
                        },
                        enabled = !uiState.isMutating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_save_distribution_button")
                    ) {
                        Text(stringResource(R.string.admin_save_distribution))
                    }
                }
            }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = gatewayDraft,
                    onValueChange = { gatewayDraft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.admin_gateway_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onSaveGatewayUrl(gatewayDraft) },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.admin_gateway_save))
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = Color(0xFF00C4FF), modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun WorkersAndModelsTab(
    uiState: AdminUiState,
    onAddWorker: () -> Unit,
    onTestWorker: (String) -> Unit,
    onRequestDeleteWorker: (AdminWorkerDto) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_workers_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModelArchitectureCard(uiState.modelArchitecture)
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "العقد والووركرات (${uiState.workers.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onAddWorker,
                    modifier = Modifier.testTag("admin_add_worker_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.admin_add_worker))
                }
            }
        }
        if (uiState.workers.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "لا توجد ووركرات مضافة بعد. اضغط إضافة ووركر لإضافة رابط Cloudflare Worker وتوزيعه على المنظومات 1 إلى 3.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(uiState.workers, key = { it.id.ifBlank { it.workerUrl } }) { worker ->
                val probe = uiState.workerProbes[worker.workerUrl]
                val isTesting = worker.workerUrl in uiState.testingWorkerUrls
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_worker_card_${worker.id.ifBlank { worker.name }}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(worker.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = worker.workerUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF7AD7FF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF0095FF).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "منظومة ${worker.ecosystemId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF00C4FF),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "السعة: ${worker.maxUsers} مستخدم",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (probe != null) {
                                val probeColor = if (probe.online) Color(0xFF4ADE80) else MaterialTheme.colorScheme.error
                                Text(
                                    text = if (probe.online) "متصل • ${probe.latencyMs}ms" else "غير متصل (${probe.message ?: probe.statusCode})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = probeColor
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(
                                onClick = { onTestWorker(worker.workerUrl) },
                                enabled = !isTesting,
                                modifier = Modifier.testTag("admin_test_worker_${worker.id.ifBlank { worker.name }}")
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(stringResource(R.string.admin_worker_test))
                                }
                            }
                            IconButton(
                                onClick = { onRequestDeleteWorker(worker) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_delete_worker_${worker.id.ifBlank { worker.name }}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.admin_worker_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelArchitectureCard(arch: AdminModelArchitectureDto) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, Color(0xFF00C4FF).copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_models_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = Color(0xFF00C4FF))
                Text(
                    text = "${stringResource(R.string.admin_models_title)} (${arch.ecosystemsCount} منظومات)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            ModelLine("نموذج التوجيه السريع", arch.routerModel)
            ModelLine("النصوص والذاكرة واستخراج النص", arch.textAndDocumentModel)
            ModelLine("فهم وتحليل الصور", arch.visionModel)
            ModelLine("إنشاء الصور (أساسي / فائق)", "${arch.imageStandardModel} • ${arch.imageHighQualityModel}")
            ModelLine("تحويل الصوت العربي", arch.speechModel)
        }
    }
}

@Composable
private fun ModelLine(role: String, modelId: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = role,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = modelId.substringAfterLast('/'),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF7AD7FF)
        )
    }
}

@Composable
private fun UsersManagementTab(
    uiState: AdminUiState,
    ownerEmail: String,
    onSearchUsers: (String) -> Unit,
    onAssignUserEcosystem: (userId: String, ecosystemId: Int) -> Unit,
    onRequestDeleteUser: (AdminUserDto) -> Unit
) {
    val filteredUsers = remember(uiState.users, uiState.userSearchQuery) {
        val q = uiState.userSearchQuery.trim()
        if (q.isEmpty()) uiState.users
        else uiState.users.filter {
            (it.email?.contains(q, ignoreCase = true) == true) ||
                (it.displayName?.contains(q, ignoreCase = true) == true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_users_list"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        item(key = "user_search") {
            OutlinedTextField(
                value = uiState.userSearchQuery,
                onValueChange = onSearchUsers,
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(stringResource(R.string.admin_search_users)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_user_search_input")
            )
        }
        item(key = "user_count") {
            Text(
                text = "إجمالي الحسابات الظاهرة: ${filteredUsers.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(filteredUsers, key = { it.id }) { user ->
                val isOwner = user.email.equals(ownerEmail, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_user_card_${user.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName?.takeIf { it.isNotBlank() } ?: (user.email ?: user.id),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                user.email?.takeIf { it.isNotBlank() }?.let { email ->
                                    Text(
                                        text = email,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!isOwner) {
                                IconButton(
                                    onClick = { onRequestDeleteUser(user) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_delete_user_${user.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = stringResource(R.string.admin_action_confirm_delete),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xFF0095FF).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "المالك",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF00C4FF),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "المحادثات: ${user.conversationCount} • الرسائل: ${user.messageCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "المنظومة:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            (1..3).forEach { eco ->
                                val active = user.ecosystemId == eco
                                Surface(
                                    onClick = { onAssignUserEcosystem(user.id, eco) },
                                    shape = RoundedCornerShape(50),
                                    color = if (active) Color(0xFF0095FF) else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_assign_eco_${user.id}_$eco")
                                ) {
                                    Text(
                                        text = "$eco",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.admin_worker_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_add_worker_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.admin_worker_url)) },
                    placeholder = { Text("https://s-ai-eco2.workers.dev") },
                    singleLine = true,
                    isError = url.isNotBlank() && !validUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_add_worker_url_input")
                )
                Text(stringResource(R.string.admin_worker_eco), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..3).forEach { eco ->
                        val selected = ecosystemId == eco
                        OutlinedButton(
                            onClick = { ecosystemId = eco },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) Color(0xFF0095FF).copy(alpha = 0.2f) else Color.Transparent
                            ),
                            modifier = Modifier.testTag("admin_add_worker_eco_$eco")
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
                modifier = Modifier.testTag("admin_add_worker_save")
            ) {
                Text(stringResource(R.string.admin_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.admin_action_cancel))
            }
        }
    )
}

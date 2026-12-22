package com.sai.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun AdminOverviewTab(
    uiState: AdminUiState,
    onSaveGatewayUrl: (String) -> Boolean,
    onUpdateDistribution: (DistributionRoutingMode, Int, Int) -> Unit,
    onUpdateAppConfig: (AdminAppConfigDto) -> Unit
) {
    var gatewayDraft by remember(uiState.gatewayUrl) { mutableStateOf(uiState.gatewayUrl) }
    var gatewayInvalid by remember { mutableStateOf(false) }

    var selectedMode by remember(uiState.distribution.routingMode) {
        mutableStateOf(DistributionRoutingMode.fromApi(uiState.distribution.routingMode))
    }
    var maxUsersDraft by remember(uiState.distribution.defaultMaxUsersPerWorker) {
        mutableStateOf(uiState.distribution.defaultMaxUsersPerWorker.toString())
    }
    var ecoCount by remember(uiState.distribution.ecosystemCount) {
        mutableIntStateOf(uiState.distribution.ecosystemCount.coerceIn(1, 3))
    }

    var configDraft by remember(uiState.appConfig) { mutableStateOf(uiState.appConfig) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Primary KPI Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard(
                    title = stringResource(R.string.admin_total_users),
                    value = uiState.stats.totalUsers.toString(),
                    icon = Icons.Default.Group,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).testTag("admin_stat_users")
                )
                AdminStatCard(
                    title = stringResource(R.string.admin_active_24h),
                    value = uiState.stats.activeUsers24h.toString(),
                    icon = Icons.Default.Hub,
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f).testTag("admin_stat_active_24h")
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard(
                    title = stringResource(R.string.admin_active_workers),
                    value = uiState.stats.activeWorkersCount.toString(),
                    icon = Icons.Default.Cloud,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).testTag("admin_stat_workers")
                )
                AdminStatCard(
                    title = stringResource(R.string.admin_banned_users),
                    value = uiState.stats.bannedUsersCount.toString(),
                    icon = Icons.Default.Block,
                    accent = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f).testTag("admin_stat_banned")
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard(
                    title = stringResource(R.string.admin_requests),
                    value = uiState.stats.totalRequests.toString(),
                    icon = Icons.Default.Memory,
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                AdminStatCard(
                    title = stringResource(R.string.admin_failed_24h),
                    value = uiState.stats.failedRequests24h.toString(),
                    icon = Icons.Default.ErrorOutline,
                    accent = if (uiState.stats.failedRequests24h > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard(
                    title = stringResource(R.string.admin_conversations),
                    value = "${uiState.stats.totalConversations} / ${uiState.stats.totalMessages}",
                    icon = Icons.Default.Forum,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                AdminStatCard(
                    title = stringResource(R.string.admin_open_reports),
                    value = uiState.stats.openReportsCount.toString(),
                    icon = Icons.Default.Flag,
                    accent = if (uiState.stats.openReportsCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live App Controls Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (configDraft.maintenanceMode) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (configDraft.maintenanceMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.admin_live_control_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    AdminFeatureSwitchRow(
                        label = stringResource(R.string.admin_maintenance_mode),
                        checked = configDraft.maintenanceMode,
                        onCheckedChange = { configDraft = configDraft.copy(maintenanceMode = it) },
                        testTag = "admin_switch_maintenance"
                    )
                    if (configDraft.maintenanceMode) {
                        OutlinedTextField(
                            value = configDraft.maintenanceMessage,
                            onValueChange = { configDraft = configDraft.copy(maintenanceMessage = it) },
                            label = { Text(stringResource(R.string.admin_maintenance_message_label)) },
                            modifier = Modifier.fillMaxWidth().testTag("admin_maintenance_message_input")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    AdminFeatureSwitchRow(
                        label = stringResource(R.string.admin_allow_image_gen),
                        checked = configDraft.allowImageGen,
                        onCheckedChange = { configDraft = configDraft.copy(allowImageGen = it) },
                        testTag = "admin_switch_image_gen"
                    )
                    AdminFeatureSwitchRow(
                        label = stringResource(R.string.admin_allow_web_search),
                        checked = configDraft.allowWebSearch,
                        onCheckedChange = { configDraft = configDraft.copy(allowWebSearch = it) },
                        testTag = "admin_switch_web_search"
                    )
                    AdminFeatureSwitchRow(
                        label = stringResource(R.string.admin_allow_file_gen),
                        checked = configDraft.allowFileGen,
                        onCheckedChange = { configDraft = configDraft.copy(allowFileGen = it) },
                        testTag = "admin_switch_file_gen"
                    )
                    AdminFeatureSwitchRow(
                        label = stringResource(R.string.admin_allow_voice),
                        checked = configDraft.allowVoice,
                        onCheckedChange = { configDraft = configDraft.copy(allowVoice = it) },
                        testTag = "admin_switch_voice"
                    )
                    OutlinedTextField(
                        value = configDraft.globalNotice,
                        onValueChange = { configDraft = configDraft.copy(globalNotice = it) },
                        label = { Text(stringResource(R.string.admin_global_notice_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onUpdateAppConfig(configDraft) },
                        enabled = !uiState.isMutating,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (configDraft.maintenanceMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("admin_save_app_config_button")
                    ) {
                        Text(stringResource(R.string.admin_save_app_config))
                    }
                }
            }

            // 3 Ecosystems Distribution Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_ecosystems_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val totalEcoUsers = (1..3).sumOf { uiState.stats.ecosystemUserCounts["$it"] ?: 0 }.coerceAtLeast(1)
                    (1..3).forEach { eco ->
                        val count = uiState.stats.ecosystemUserCounts["$eco"] ?: 0
                        val ratio = (count.toFloat() / totalEcoUsers.toFloat()).coerceIn(0f, 1f)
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
                                    text = stringResource(R.string.admin_eco_user_count, count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }

            // Auto-Routing Configuration Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.admin_distribution_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    DistributionRoutingMode.entries.forEach { mode ->
                        val label = when (mode) {
                            DistributionRoutingMode.USER_QUOTA_SLOT -> stringResource(R.string.admin_routing_quota)
                            DistributionRoutingMode.ROUND_ROBIN -> stringResource(R.string.admin_routing_round_robin)
                            DistributionRoutingMode.FAILOVER_ONLY -> stringResource(R.string.admin_routing_failover)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .minimumInteractiveComponentSize()
                                .clickable { selectedMode = mode }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = { selectedMode = mode },
                                modifier = Modifier.testTag("admin_mode_${mode.apiValue}")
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
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = stringResource(R.string.admin_eco_count_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..3).forEach { countOption ->
                            val selected = ecoCount == countOption
                            Surface(
                                onClick = { ecoCount = countOption },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$countOption",
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                            .minimumInteractiveComponentSize()
                            .testTag("admin_save_distribution_button")
                    ) {
                        Text(stringResource(R.string.admin_save_distribution))
                    }
                }
            }

            // Gateway Router URL Editor Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = gatewayDraft,
                        onValueChange = {
                            gatewayDraft = it
                            gatewayInvalid = false
                        },
                        label = { Text(stringResource(R.string.admin_gateway_label)) },
                        singleLine = true,
                        isError = gatewayInvalid,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { gatewayInvalid = !onSaveGatewayUrl(gatewayDraft) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                    ) {
                        Text(stringResource(R.string.admin_gateway_save))
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AdminFeatureSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun AdminStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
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
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

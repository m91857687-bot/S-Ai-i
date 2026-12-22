package com.sai.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun AdminWorkersTab(
    uiState: AdminUiState,
    monoFont: FontFamily,
    onAddWorker: () -> Unit,
    onToggleWorkerActive: (workerId: String, isActive: Boolean) -> Unit,
    onTestWorker: (String) -> Unit,
    onTestAllWorkers: () -> Unit,
    onRequestDeleteWorker: (AdminWorkerDto) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .testTag("admin_workers_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "models_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_models_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.admin_models_title_with_count,
                                    stringResource(R.string.admin_models_title),
                                    uiState.modelArchitecture.ecosystemsCount
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        ModelRoleRow(stringResource(R.string.admin_model_role_router), uiState.modelArchitecture.routerModel, monoFont)
                        ModelRoleRow(stringResource(R.string.admin_model_role_text), uiState.modelArchitecture.textAndDocumentModel, monoFont)
                        ModelRoleRow(stringResource(R.string.admin_model_role_vision), uiState.modelArchitecture.visionModel, monoFont)
                        ModelRoleRow(
                            stringResource(R.string.admin_model_role_image),
                            "${uiState.modelArchitecture.imageStandardModel} / ${uiState.modelArchitecture.imageHighQualityModel}",
                            monoFont
                        )
                        ModelRoleRow(stringResource(R.string.admin_model_role_speech), uiState.modelArchitecture.speechModel, monoFont)
                    }
                }
            }

            item(key = "workers_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.admin_workers_header, uiState.workers.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (uiState.workers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onTestAllWorkers,
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_test_all_workers_button")
                            ) {
                                Text(stringResource(R.string.admin_worker_test_all))
                            }
                        }
                        OutlinedButton(
                            onClick = onAddWorker,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" " + stringResource(R.string.admin_add_worker))
                        }
                    }
                }
            }

            if (uiState.workers.isEmpty()) {
                item(key = "workers_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.admin_workers_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(uiState.workers, key = { it.id.ifBlank { it.workerUrl } }) { worker ->
                    val probe = uiState.workerProbes[worker.workerUrl]
                    val testing = uiState.testingWorkerUrls.contains(worker.workerUrl)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (worker.isActive) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("admin_worker_card_${worker.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = worker.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_eco_badge, worker.ecosystemId),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Switch(
                                        checked = worker.isActive,
                                        onCheckedChange = { onToggleWorkerActive(worker.id, it) },
                                        modifier = Modifier.testTag("admin_toggle_worker_${worker.id}")
                                    )
                                }
                            }
                            Text(
                                text = worker.workerUrl,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = monoFont,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.admin_worker_capacity, worker.maxUsers) +
                                    " • " +
                                    if (worker.isActive) stringResource(R.string.admin_worker_active_label)
                                    else stringResource(R.string.admin_worker_paused_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (worker.isActive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                            )
                            probe?.let { p ->
                                Text(
                                    text = if (p.online) {
                                        stringResource(R.string.admin_probe_online, p.latencyMs)
                                    } else {
                                        stringResource(R.string.admin_probe_offline, p.message ?: "HTTP ${p.statusCode}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p.online) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onTestWorker(worker.workerUrl) },
                                    enabled = !testing,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_test_worker_${worker.id}")
                                ) {
                                    if (testing) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Text(stringResource(R.string.admin_worker_test))
                                    }
                                }
                                IconButton(
                                    onClick = { onRequestDeleteWorker(worker) },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_delete_worker_${worker.id}")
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
}

@Composable
private fun ModelRoleRow(role: String, modelId: String, monoFont: FontFamily) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = role, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = modelId,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = monoFont,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

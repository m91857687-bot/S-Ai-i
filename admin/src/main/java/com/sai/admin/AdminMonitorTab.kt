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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun AdminMonitorTab(
    uiState: AdminUiState,
    onSetFilter: (String) -> Unit,
    onResolveReport: (reportId: String, status: String) -> Unit,
    onBanUserFromReport: (userId: String, email: String) -> Unit
) {
    val failedRuns = remember(uiState.recentActivity) {
        uiState.recentActivity.filter { it.status.equals("FAILED", ignoreCase = true) }
    }
    val openReports = remember(uiState.reports) {
        uiState.reports.filter { it.status == "open" }
    }

    val visibleActivity = remember(uiState.recentActivity, uiState.activityFilter) {
        when (uiState.activityFilter) {
            "errors" -> failedRuns
            "reports" -> emptyList()
            else -> uiState.recentActivity
        }
    }
    val visibleReports = remember(uiState.reports, uiState.activityFilter) {
        when (uiState.activityFilter) {
            "errors" -> emptyList()
            "reports" -> uiState.reports
            else -> uiState.reports.take(10)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .testTag("admin_monitor_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "monitor_filters") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.activityFilter == "all",
                        onClick = { onSetFilter("all") },
                        label = { Text(stringResource(R.string.admin_monitor_all)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_monitor_filter_all")
                    )
                    FilterChip(
                        selected = uiState.activityFilter == "errors",
                        onClick = { onSetFilter("errors") },
                        label = { Text(stringResource(R.string.admin_monitor_errors, failedRuns.size)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_monitor_filter_errors")
                    )
                    FilterChip(
                        selected = uiState.activityFilter == "reports",
                        onClick = { onSetFilter("reports") },
                        label = { Text(stringResource(R.string.admin_monitor_reports, openReports.size)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_monitor_filter_reports")
                    )
                }
            }

            if (uiState.activityFilter != "errors") {
                item(key = "reports_header") {
                    Text(
                        text = stringResource(R.string.admin_reports_header, uiState.reports.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (visibleReports.isEmpty()) {
                    item(key = "reports_empty") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.admin_reports_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(visibleReports, key = { "rep_${it.id}" }) { report ->
                        ReportItemCard(
                            report = report,
                            isMutating = uiState.isMutating,
                            onResolve = { onResolveReport(report.id, "resolved") },
                            onDismiss = { onResolveReport(report.id, "dismissed") },
                            onBan = { onBanUserFromReport(report.ownerId, report.userEmail) }
                        )
                    }
                }
            }

            if (uiState.activityFilter != "reports") {
                item(key = "activity_header") {
                    Text(
                        text = stringResource(R.string.admin_activity_header, visibleActivity.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (visibleActivity.isEmpty()) {
                    item(key = "activity_empty") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.admin_activity_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(visibleActivity, key = { "run_${it.requestId}" }) { run ->
                        ActivityRunCard(run = run)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportItemCard(
    report: AdminReportDto,
    isMutating: Boolean,
    onResolve: () -> Unit,
    onDismiss: () -> Unit,
    onBan: () -> Unit
) {
    val isOpen = report.status == "open"
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isOpen) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("admin_report_card_${report.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = null,
                        tint = if (isOpen) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = report.reason,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val statusLabel = when (report.status) {
                    "resolved" -> stringResource(R.string.admin_report_status_resolved)
                    "dismissed" -> stringResource(R.string.admin_report_status_dismissed)
                    else -> stringResource(R.string.admin_report_status_open)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isOpen) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOpen) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (report.userEmail.isNotBlank()) {
                Text(
                    text = report.userEmail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            if (report.details.isNotBlank()) {
                Text(text = report.details, style = MaterialTheme.typography.bodySmall)
            }
            if (report.messageExcerpt.isNotBlank()) {
                Text(
                    text = report.messageExcerpt,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isOpen) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onResolve,
                        enabled = !isMutating,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_resolve_report_${report.id}")
                    ) {
                        Text(stringResource(R.string.admin_report_resolve))
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isMutating,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_dismiss_report_${report.id}")
                    ) {
                        Text(stringResource(R.string.admin_report_dismiss))
                    }
                    if (report.ownerId.isNotBlank()) {
                        OutlinedButton(
                            onClick = onBan,
                            enabled = !isMutating,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_ban_from_report_${report.id}")
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRunCard(run: AdminActivityDto) {
    val isFailed = run.status.equals("FAILED", ignoreCase = true)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isFailed) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth().testTag("admin_activity_card_${run.requestId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isFailed) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = run.userEmail.ifBlank { run.ownerId.take(8) },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${run.endpoint} • ${run.elapsedMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            if (run.taskSummary.isNotBlank()) {
                Text(
                    text = run.taskSummary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (run.modelsUsed.isNotEmpty()) {
                Text(
                    text = run.modelsUsed.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!run.errorMessage.isNullOrBlank()) {
                Text(
                    text = run.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

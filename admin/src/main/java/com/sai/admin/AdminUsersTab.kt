package com.sai.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminUsersTab(
    uiState: AdminUiState,
    ownerEmail: String,
    onSearchUsers: (String) -> Unit,
    onSetUserFilter: (String) -> Unit,
    onAssignUserEcosystem: (userId: String, ecosystemId: Int) -> Unit,
    onRequestBanUser: (AdminUserDto) -> Unit,
    onUnbanUser: (String) -> Unit,
    onInspectUserConversations: (AdminUserDto) -> Unit,
    onRequestDeleteUser: (AdminUserDto) -> Unit
) {
    val activeCount = remember(uiState.users) { uiState.users.count { !it.isBanned } }
    val bannedCount = remember(uiState.users) { uiState.users.count { it.isBanned } }

    val filteredUsers = remember(uiState.users, uiState.userSearchQuery, uiState.userFilter) {
        val q = uiState.userSearchQuery.trim()
        uiState.users.filter { u ->
            val matchesFilter = when (uiState.userFilter) {
                "active" -> !u.isBanned
                "banned" -> u.isBanned
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                (u.email?.contains(q, ignoreCase = true) == true) ||
                (u.displayName?.contains(q, ignoreCase = true) == true) ||
                u.id.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .testTag("admin_users_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "user_search") {
                OutlinedTextField(
                    value = uiState.userSearchQuery,
                    onValueChange = onSearchUsers,
                    placeholder = { Text(stringResource(R.string.admin_search_users)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.userSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchUsers("") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.admin_clear_search))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_user_search_input")
                )
            }

            item(key = "user_filters") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.userFilter == "all",
                        onClick = { onSetUserFilter("all") },
                        label = { Text(stringResource(R.string.admin_filter_all_users, uiState.users.size)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_user_filter_all")
                    )
                    FilterChip(
                        selected = uiState.userFilter == "active",
                        onClick = { onSetUserFilter("active") },
                        label = { Text(stringResource(R.string.admin_filter_active_users, activeCount)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_user_filter_active")
                    )
                    FilterChip(
                        selected = uiState.userFilter == "banned",
                        onClick = { onSetUserFilter("banned") },
                        label = { Text(stringResource(R.string.admin_filter_banned_users, bannedCount)) },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_user_filter_banned")
                    )
                }
            }

            item(key = "user_count_header") {
                Text(
                    text = stringResource(R.string.admin_users_visible_count, filteredUsers.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (filteredUsers.isEmpty()) {
                item(key = "users_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.admin_users_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(filteredUsers, key = { it.id }) { user ->
                val isOwner = user.email.equals(ownerEmail, ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (user.isBanned) MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("admin_user_card_${user.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (user.isBanned) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.errorContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_banned_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (isOwner) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = stringResource(R.string.admin_owner_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                } else {
                                    IconButton(
                                        onClick = { onRequestDeleteUser(user) },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_delete_user_${user.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteForever,
                                            contentDescription = stringResource(R.string.admin_action_confirm_delete),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.admin_user_stats, user.conversationCount, user.messageCount, user.requestCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (user.isBanned && user.banReason.isNotBlank()) {
                            Text(
                                text = user.banReason,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.admin_user_eco_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            (1..3).forEach { eco ->
                                val active = user.ecosystemId == eco
                                Surface(
                                    onClick = { onAssignUserEcosystem(user.id, eco) },
                                    shape = RoundedCornerShape(50),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_assign_eco_${user.id}_$eco")
                                ) {
                                    Text(
                                        text = "$eco",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onInspectUserConversations(user) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_inspect_user_${user.id}")
                            ) {
                                Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" " + stringResource(R.string.admin_inspect_chats))
                            }
                            if (!isOwner) {
                                if (user.isBanned) {
                                    OutlinedButton(
                                        onClick = { onUnbanUser(user.id) },
                                        enabled = !uiState.isMutating,
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_unban_user_${user.id}")
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(" " + stringResource(R.string.admin_unban_user_action))
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onRequestBanUser(user) },
                                        enabled = !uiState.isMutating,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_ban_user_${user.id}")
                                    ) {
                                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(" " + stringResource(R.string.admin_ban_user_action))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

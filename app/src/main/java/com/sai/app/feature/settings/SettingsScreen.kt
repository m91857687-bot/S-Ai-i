package com.sai.app.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sai.app.BuildConfig
import com.sai.app.R
import com.sai.app.core.ui.ElectricBluePalette
import com.sai.app.core.ui.LegalDocumentDialog
import com.sai.app.core.ui.LegalDocumentType
import com.sai.app.core.ui.interactivePressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    userDisplayName: String? = null,
    userEmail: String? = null,
    onClearChat: (() -> Unit)? = null,
    onDeleteAccount: ((onResult: (Result<Unit>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val store = remember(context) { SettingsStore(context) }
    val settings by store.settings.collectAsState(initial = UserSettings())
    val personalizationClient = remember { CloudflarePersonalizationClient() }
    val scope = rememberCoroutineScope()
    var clearedFeedback by remember { mutableStateOf(false) }
    var personalization by remember { mutableStateOf<PersonalizationSnapshot?>(null) }
    var personalizationError by remember { mutableStateOf<String?>(null) }
    var isPersonalizationLoading by remember { mutableStateOf(false) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var showInstructionsDialog by remember { mutableStateOf(false) }
    var showAboutMeDialog by remember { mutableStateOf(false) }
    var showClearChatConfirm by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }

    LaunchedEffect(clearedFeedback) {
        if (clearedFeedback) {
            delay(2500)
            clearedFeedback = false
        }
    }

    LaunchedEffect(Unit) {
        isPersonalizationLoading = true
        runCatching { personalizationClient.get() }
            .onSuccess {
                personalization = it
                personalizationError = null
            }
            .onFailure { personalizationError = it.message }
        isPersonalizationLoading = false
    }

    val themeOptions = listOf(
        Triple("system", stringResource(R.string.settings_theme_system), Icons.Default.BrightnessAuto),
        Triple("dark", stringResource(R.string.settings_theme_dark), Icons.Default.DarkMode),
        Triple("light", stringResource(R.string.settings_theme_light), Icons.Default.LightMode)
    )
    val languageOptions = listOf(
        Triple("system", stringResource(R.string.settings_language_system), Icons.Default.Language),
        Triple("en", stringResource(R.string.settings_language_en), Icons.Default.Translate),
        Triple("ar", stringResource(R.string.settings_language_ar), Icons.Default.Translate),
        Triple("es", stringResource(R.string.settings_language_es), Icons.Default.Translate),
        Triple("zh", stringResource(R.string.settings_language_zh), Icons.Default.Translate),
        Triple("pt", stringResource(R.string.settings_language_pt), Icons.Default.Translate)
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("settings_screen"),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("settings_title")
            )
        }

        val activePrimary = ElectricBluePalette.adaptivePrimary()
        val activeAccent = ElectricBluePalette.adaptiveAccent()

        if (!userEmail.isNullOrBlank() || !userDisplayName.isNullOrBlank()) {
            SettingsGroupSection(title = stringResource(R.string.settings_section_account)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = CircleShape, color = activePrimary.copy(alpha = 0.16f), modifier = Modifier.size(42.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = activePrimary)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        userDisplayName?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        userEmail?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        SettingsGroupSection(title = stringResource(R.string.settings_model)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(38.dp).clip(CircleShape).background(Brush.linearGradient(listOf(ElectricBluePalette.CyanGlow, ElectricBluePalette.DeepBlue))),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.settings_model_primary), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.settings_model_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(shape = RoundedCornerShape(50), color = activePrimary.copy(alpha = 0.14f), border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.55f))) {
                    Text(stringResource(R.string.settings_model_status), style = MaterialTheme.typography.labelSmall, color = activeAccent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }

        SettingsGroupSection(title = stringResource(R.string.settings_personalization)) {
            val memoryBadge = personalization?.memories?.size?.takeIf { it > 0 }?.toString()
            val instructionsBadge = if (personalization?.customInstructions?.isNotBlank() == true) stringResource(R.string.settings_model_status) else null
            PersonalizationRow(Icons.Default.Bookmark, stringResource(R.string.settings_memory), stringResource(R.string.settings_memory_desc), onClick = { showMemoryDialog = true }, tag = "settings_memory", badgeText = memoryBadge)
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            PersonalizationRow(Icons.Default.EditNote, stringResource(R.string.settings_custom_instructions), stringResource(R.string.settings_custom_instructions_desc), onClick = { showInstructionsDialog = true }, tag = "settings_custom_instructions", badgeText = instructionsBadge)
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            PersonalizationRow(Icons.Default.PersonOutline, stringResource(R.string.settings_about_me), stringResource(R.string.settings_about_me_desc), onClick = { showAboutMeDialog = true }, tag = "settings_about_me")
            AnimatedVisibility(visible = personalizationError != null) {
                personalizationError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    isPersonalizationLoading = true
                                    runCatching { personalizationClient.get() }
                                        .onSuccess {
                                            personalization = it
                                            personalizationError = null
                                        }
                                        .onFailure { personalizationError = it.message }
                                    isPersonalizationLoading = false
                                }
                            },
                            enabled = !isPersonalizationLoading,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
            }
        }

        SettingsGroupSection(title = stringResource(R.string.settings_theme)) {
            themeOptions.forEachIndexed { index, (key, label, icon) ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SettingsOptionRow(icon, label, settings.theme == key, { scope.launch { store.setTheme(key) } }, "settings_theme_$key")
            }
        }

        SettingsGroupSection(title = stringResource(R.string.settings_language)) {
            languageOptions.forEachIndexed { index, (key, label, icon) ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                SettingsOptionRow(icon, label, settings.language == key, { scope.launch { store.setLanguage(key) } }, "settings_language_$key")
            }
        }

        if (onClearChat != null) {
            SettingsGroupSection(title = stringResource(R.string.settings_section_data)) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Column {
                            Text(stringResource(R.string.settings_clear_chat), style = MaterialTheme.typography.bodyLarge)
                            if (clearedFeedback) Text(stringResource(R.string.settings_clear_chat_done), style = MaterialTheme.typography.labelSmall, color = activePrimary)
                        }
                    }
                    TextButton(
                        onClick = { showClearChatConfirm = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_clear_chat_button")
                    ) {
                        Text(stringResource(R.string.settings_clear_chat), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        SettingsGroupSection(title = stringResource(R.string.settings_section_privacy_legal)) {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    activeLegalDoc = LegalDocumentType.PRIVACY_POLICY
                },
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("settings_privacy_policy_row")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = activePrimary, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.settings_privacy_policy), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    activeLegalDoc = LegalDocumentType.TERMS_OF_SERVICE
                },
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("settings_terms_row")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, tint = activePrimary, modifier = Modifier.size(22.dp))
                    Text(stringResource(R.string.settings_terms_of_service), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (onDeleteAccount != null) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = !isDeletingAccount) {
                            deleteAccountError = null
                            showDeleteAccountConfirm = true
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("settings_delete_account_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isDeletingAccount) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.error)
                    } else {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isDeletingAccount) stringResource(R.string.settings_delete_account_in_progress) else stringResource(R.string.settings_delete_account),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.settings_delete_account_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                deleteAccountError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .testTag("settings_version_footer")
        )
        Spacer(Modifier.height(12.dp))
        }
    }

    activeLegalDoc?.let { docType ->
        LegalDocumentDialog(
            type = docType,
            onDismiss = { activeLegalDoc = null }
        )
    }

    if (showClearChatConfirm && onClearChat != null) {
        AlertDialog(
            onDismissRequest = { showClearChatConfirm = false },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.settings_clear_chat_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.settings_clear_chat_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearChatConfirm = false
                        onClearChat()
                        clearedFeedback = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_clear_chat_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearChatConfirm = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("confirm_clear_chat_dialog")
        )
    }

    if (showDeleteAccountConfirm && onDeleteAccount != null) {
        val fallbackError = stringResource(R.string.settings_delete_account_error)
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.settings_delete_account_confirm_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.settings_delete_account_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountConfirm = false
                        isDeletingAccount = true
                        deleteAccountError = null
                        onDeleteAccount { result ->
                            isDeletingAccount = false
                            if (result.isFailure) {
                                deleteAccountError = result.exceptionOrNull()?.message ?: fallbackError
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_delete_account_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteAccountConfirm = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            modifier = Modifier.testTag("confirm_delete_account_dialog")
        )
    }

    if (showMemoryDialog) {
        MemoryDialog(
            snapshot = personalization,
            onDismiss = { showMemoryDialog = false },
            onRefresh = {
                runCatching { personalizationClient.get() }
                    .onSuccess {
                        personalization = it
                        personalizationError = null
                    }
            },
            onSave = { text ->
                runCatching { personalizationClient.saveMemory(text) }
                    .onSuccess { personalization = it }
            },
            onDelete = { id ->
                runCatching { personalizationClient.deleteMemory(id) }
                    .onSuccess { personalization = it }
            }
        )
    }

    if (showInstructionsDialog) {
        InstructionsDialog(
            initial = personalization?.customInstructions.orEmpty(),
            onDismiss = { showInstructionsDialog = false },
            onSave = { value ->
                runCatching { personalizationClient.saveInstructions(value) }
                    .onSuccess {
                        personalization = it
                        showInstructionsDialog = false
                    }
            }
        )
    }

    if (showAboutMeDialog) {
        AboutMeDialog(
            snapshot = personalization,
            onDismiss = { showAboutMeDialog = false },
            onToggle = { enabled ->
                runCatching { personalizationClient.setAboutMeEnabled(enabled) }
                    .onSuccess { personalization = it }
            }
        )
    }
}

@Composable
private fun PersonalizationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    badgeText: String? = null
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val activePrimary = ElectricBluePalette.adaptivePrimary()
    val activeAccent = ElectricBluePalette.adaptiveAccent()
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .interactivePressScale(interactionSource, pressedScale = 0.99f)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = activePrimary, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = activePrimary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = activeAccent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.action_open),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MemoryDialog(
    snapshot: PersonalizationSnapshot?,
    onDismiss: () -> Unit,
    onRefresh: suspend () -> Result<PersonalizationSnapshot>,
    onSave: suspend (String) -> Result<PersonalizationSnapshot>,
    onDelete: suspend (String) -> Result<PersonalizationSnapshot>
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var draft by remember { mutableStateOf("") }
    var isBusy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_memory), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.settings_memory_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        actionError = null
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.settings_memory_add_label)) },
                    minLines = 2
                )
                actionError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                if (snapshot?.memories.isNullOrEmpty()) {
                    Text(stringResource(R.string.settings_memory_empty), style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(snapshot?.memories.orEmpty(), key = { it.id }) { memory ->
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(memory.content, style = MaterialTheme.typography.bodyMedium)
                                        Text("${memory.category} • ${memory.importance}/5", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            scope.launch {
                                                isBusy = true
                                                actionError = null
                                                onDelete(memory.id).onFailure { actionError = it.message }
                                                isBusy = false
                                            }
                                        },
                                        enabled = !isBusy,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.settings_memory_delete), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = draft.trim()
                    if (trimmed.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            isBusy = true
                            actionError = null
                            onSave(trimmed)
                                .onSuccess { draft = "" }
                                .onFailure { actionError = it.message }
                            isBusy = false
                        }
                    }
                },
                enabled = draft.isNotBlank() && !isBusy,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_saving))
                } else {
                    Text(stringResource(R.string.settings_memory_save))
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            actionError = null
                            onRefresh().onFailure { actionError = it.message }
                            isBusy = false
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(stringResource(R.string.action_reload)) }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(stringResource(R.string.action_close)) }
            }
        }
    )
}

@Composable
private fun InstructionsDialog(
    initial: String,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> Result<PersonalizationSnapshot>
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var draft by remember(initial) { mutableStateOf(initial) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_custom_instructions), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_custom_instructions_help), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        saveError = null
                    },
                    enabled = !isSaving,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 6,
                    maxLines = 12,
                    label = { Text(stringResource(R.string.settings_custom_instructions_label)) }
                )
                saveError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        isSaving = true
                        saveError = null
                        onSave(draft).onFailure { saveError = it.message }
                        isSaving = false
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_saving))
                } else {
                    Text(stringResource(R.string.action_save))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@Composable
private fun AboutMeDialog(
    snapshot: PersonalizationSnapshot?,
    onDismiss: () -> Unit,
    onToggle: suspend (Boolean) -> Result<PersonalizationSnapshot>
) {
    val scope = rememberCoroutineScope()
    var isUpdating by remember { mutableStateOf(false) }
    var toggleError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_about_me), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.settings_about_me_enabled), style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = snapshot?.aboutMeEnabled ?: true,
                        enabled = !isUpdating,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                isUpdating = true
                                toggleError = null
                                onToggle(enabled).onFailure { toggleError = it.message }
                                isUpdating = false
                            }
                        }
                    )
                }
                toggleError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    text = snapshot?.aboutMe?.takeIf { it.isNotBlank() } ?: stringResource(R.string.settings_about_me_empty),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(stringResource(R.string.settings_about_me_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text(stringResource(R.string.action_close)) }
        }
    )
}

@Composable
private fun SettingsGroupSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun SettingsOptionRow(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit, tag: String) {
    val haptic = LocalHapticFeedback.current
    val activePrimary = ElectricBluePalette.adaptivePrimary()
    val rowBg by animateColorAsState(
        targetValue = if (selected) activePrimary.copy(alpha = 0.08f) else Color.Transparent,
        animationSpec = tween(180),
        label = "option_row_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) activePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "option_icon_tint"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .background(rowBg)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 16.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        }
        RadioButton(selected = selected, onClick = null, colors = RadioButtonDefaults.colors(selectedColor = activePrimary))
    }
}

package com.sai.app.feature.chat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sai.app.R
import com.sai.app.ai.orchestrator.ReferenceImageTarget
import com.sai.app.core.ui.ElectricBluePalette
import com.sai.app.core.ui.electricBlueGlowBorder
import com.sai.app.core.ui.interactivePressScale
import com.sai.app.feature.files.SupportedDocumentType
import com.sai.app.feature.image.ImageInputPreparer
import com.sai.app.feature.voice.VoiceRecordingStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    uiState: ChatUiState,
    onSend: (String) -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onSendWithImage: (String, ImageInputPreparer.PreparedImage) -> Unit = { _, _ -> },
    onAddAttachments: (List<Uri>) -> Unit = {},
    onAddDocuments: (List<Uri>) -> Unit = {},
    onRetryAttachment: (String) -> Unit = {},
    onRemoveAttachment: (String) -> Unit = {},
    onSendSmart: (String, Boolean) -> Unit = { text, _ -> onSend(text) },
    onSendWithModes: (text: String, forceCreateImageMode: Boolean, forceWebSearch: Boolean) -> Unit = { text, img, _ ->
        onSendSmart(text, img)
    },
    onCancelGeneration: () -> Unit = {},
    onRegenerateResponse: (Long) -> Unit = {},
    onReportMessage: (messageId: Long, reason: String, details: String) -> Unit = { _, _, _ -> },
    onSelectImageForEdit: (path: String, attachmentId: String?, parentAttachmentId: String?, label: String?) -> Unit = { _, _, _, _ -> },
    onClearReferenceImage: () -> Unit = {},
    onStartVoiceRecording: () -> Unit = {},
    onStopAndTranscribeVoice: () -> Unit = {},
    onCancelVoiceRecording: () -> Unit = {},
    onVoicePermissionDenied: () -> Unit = {},
    onConsumeTranscript: () -> Unit = {},
    onRequestCodeEdit: (language: String, code: String, instruction: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val imeVisible = WindowInsets.isImeVisible

    var inputText by rememberSaveable { mutableStateOf("") }
    var isCreateImageMode by rememberSaveable { mutableStateOf(false) }
    var isWebSearchMode by rememberSaveable { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var showDisclaimerDialog by remember { mutableStateOf(false) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            isCreateImageMode = false
            isWebSearchMode = false
            localError = null
            onAddAttachments(uris)
        }
    }

    val multiDocumentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            isCreateImageMode = false
            isWebSearchMode = false
            localError = null
            onAddDocuments(uris)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceRecording()
        } else {
            onVoicePermissionDenied()
        }
    }

    // Clear transient composer modes and local errors when switching or starting a conversation
    LaunchedEffect(uiState.activeConversationId) {
        isCreateImageMode = false
        isWebSearchMode = false
        localError = null
    }

    // Insert Whisper transcript into the input box so user can review/edit before sending
    LaunchedEffect(uiState.pendingTranscript?.id) {
        val transcript = uiState.pendingTranscript?.text?.trim()
        if (!transcript.isNullOrEmpty()) {
            inputText = if (inputText.isBlank()) transcript else "${inputText.trimEnd()} $transcript"
            onConsumeTranscript()
        }
    }

    LaunchedEffect(uiState.messages.size, uiState.isGenerating, imeVisible) {
        val totalItems = uiState.messages.size + if (uiState.isGenerating) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    if (showDisclaimerDialog) {
        AlertDialog(
            onDismissRequest = { showDisclaimerDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = ElectricBluePalette.adaptivePrimary()
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.chat_disclaimer_info_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = stringResource(R.string.chat_disclaimer_info_body))
            },
            confirmButton = {
                TextButton(
                    onClick = { showDisclaimerDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
            modifier = Modifier.testTag("chat_disclaimer_info_dialog")
        )
    }

    if (showToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("chat_tools_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_tools_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(R.string.chat_tool_create_image),
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(stringResource(R.string.chat_tool_create_image_desc))
                    },
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = ElectricBluePalette.ElectricBlue.copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = ElectricBluePalette.adaptivePrimary()
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .clickable {
                            isCreateImageMode = true
                            isWebSearchMode = false
                            localError = null
                            showToolsSheet = false
                        }
                        .testTag("tool_create_image")
                )
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(R.string.chat_tool_web_search),
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(stringResource(R.string.chat_tool_web_search_desc))
                    },
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = ElectricBluePalette.CyanGlow.copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    tint = ElectricBluePalette.adaptivePrimary()
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .clickable {
                            isWebSearchMode = true
                            isCreateImageMode = false
                            localError = null
                            showToolsSheet = false
                        }
                        .testTag("tool_web_search")
                )
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(R.string.chat_tool_understand_photo),
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(stringResource(R.string.chat_tool_understand_photo_desc))
                    },
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = ElectricBluePalette.CyanGlow.copy(alpha = 0.14f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = null,
                                    tint = ElectricBluePalette.adaptivePrimary()
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .clickable {
                            showToolsSheet = false
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("tool_understand_photo")
                )
                ListItem(
                    headlineContent = {
                        Text(
                            stringResource(R.string.chat_tool_attach_file),
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(stringResource(R.string.chat_tool_attach_file_desc))
                    },
                    leadingContent = {
                        Surface(
                            shape = CircleShape,
                            color = ElectricBluePalette.DeepBlue.copy(alpha = 0.16f),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = ElectricBluePalette.adaptivePrimary()
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .clickable {
                            showToolsSheet = false
                            multiDocumentPicker.launch(SupportedDocumentType.pickerMimeTypes)
                        }
                        .testTag("tool_attach_file")
                )
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            val isEmptyState = uiState.messages.isEmpty() && !uiState.isGenerating
            AnimatedContent(
                targetState = isEmptyState,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 28 })
                        .togetherWith(fadeOut(tween(170)))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "chat_hero_or_list"
            ) { showEmptyHero ->
                if (showEmptyHero) {
                    ChatEmptyHero(
                        modifier = Modifier.fillMaxSize(),
                        onCreateImage = {
                            isCreateImageMode = true
                            isWebSearchMode = false
                            localError = null
                        },
                        onWebSearch = {
                            isWebSearchMode = true
                            isCreateImageMode = false
                            localError = null
                        },
                        onUnderstandPhoto = {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onAttachFiles = {
                            multiDocumentPicker.launch(SupportedDocumentType.pickerMimeTypes)
                        },
                        onPrefillPrompt = { prompt ->
                            inputText = prompt
                            isCreateImageMode = false
                            isWebSearchMode = false
                        }
                    )
                } else {
                    val latestAssistantId = remember(uiState.messages) {
                        uiState.messages.lastOrNull { !it.fromUser }?.id
                    }
                    val showScrollToBottom by remember {
                        derivedStateOf { listState.canScrollForward }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("chat_message_list"),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 14.dp,
                                bottom = 22.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(uiState.messages, key = { it.id }) { message ->
                                Box(modifier = Modifier.animateItem()) {
                                    ChatMessageBubble(
                                        message = message,
                                        isLatestAssistant = !message.fromUser && message.id == latestAssistantId,
                                        isGenerating = uiState.isGenerating,
                                        onEditImageReference = { path, attachmentId, parentId, label ->
                                            isCreateImageMode = false
                                            isWebSearchMode = false
                                            onSelectImageForEdit(path, attachmentId, parentId, label)
                                        },
                                        onRegenerate = { onRegenerateResponse(message.id) },
                                        onEditUserMessage = { prompt ->
                                            inputText = prompt
                                            isCreateImageMode = false
                                            isWebSearchMode = false
                                        },
                                        onReportMessage = onReportMessage,
                                        onRequestCodeEdit = { language, code, instruction ->
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            onRequestCodeEdit(language, code, instruction)
                                        }
                                    )
                                }
                            }

                            if (uiState.isGenerating) {
                                item(key = "generating_indicator") {
                                    val activeStatus = uiState.generationStatusResId?.let { stringResource(it) }
                                        ?: uiState.generationStatusLabel
                                    Box(modifier = Modifier.animateItem()) {
                                        GeneratingIndicatorBubble(
                                            statusLabel = activeStatus,
                                            onCancel = onCancelGeneration
                                        )
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollToBottom,
                            enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
                            exit = fadeOut() + scaleOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                        ) {
                            val scrollInteraction = remember { MutableInteractionSource() }
                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val totalItems = uiState.messages.size + if (uiState.isGenerating) 1 else 0
                                    if (totalItems > 0) {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(totalItems - 1)
                                        }
                                    }
                                },
                                interactionSource = scrollInteraction,
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                shadowElevation = 6.dp,
                                border = BorderStroke(1.dp, ElectricBluePalette.adaptivePrimary().copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .interactivePressScale(scrollInteraction)
                                    .testTag("chat_scroll_to_bottom_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.chat_scroll_to_bottom),
                                        tint = ElectricBluePalette.adaptivePrimary(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chat_scroll_to_bottom),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val resolvedUiError = uiState.errorMessageResId?.let { stringResource(it) } ?: uiState.errorMessage
            val activeError = localError ?: resolvedUiError
            AnimatedVisibility(visible = activeError != null || (uiState.canRetry && !uiState.isGenerating)) {
                val message = activeError ?: stringResource(R.string.chat_retry_hint)
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("chat_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (uiState.canRetry && localError == null) {
                            TextButton(
                                onClick = onRetry,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chat_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                        if (activeError != null) {
                            IconButton(
                                onClick = {
                                    localError = null
                                    onDismissError()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chat_dismiss_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_dismiss),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            ) {
                MessageComposer(
                    text = inputText,
                    onTextChange = { inputText = it },
                    isGenerating = uiState.isGenerating,
                    isCreateImageMode = isCreateImageMode,
                    isWebSearchMode = isWebSearchMode,
                    activeReferenceImage = uiState.activeReferenceImage,
                    attachments = uiState.attachments,
                    hasPendingOrFailedAttachments = uiState.hasPendingOrFailedAttachments,
                    voiceStage = uiState.voiceStage,
                    voiceElapsedSeconds = uiState.voiceElapsedSeconds,
                    onOpenToolsSheet = { showToolsSheet = true },
                    onToggleCreateImage = {
                        val next = !isCreateImageMode
                        isCreateImageMode = next
                        if (next) isWebSearchMode = false
                        localError = null
                    },
                    onToggleWebSearch = {
                        val next = !isWebSearchMode
                        isWebSearchMode = next
                        if (next) isCreateImageMode = false
                        localError = null
                    },
                    onClearReferenceImage = onClearReferenceImage,
                    onToggleVoice = {
                        when (uiState.voiceStage) {
                            VoiceRecordingStage.IDLE -> {
                                val hasPermission = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPermission) {
                                    onStartVoiceRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            VoiceRecordingStage.RECORDING -> onStopAndTranscribeVoice()
                            VoiceRecordingStage.TRANSCRIBING -> Unit
                        }
                    },
                    onCancelVoice = onCancelVoiceRecording,
                    onRetryAttachment = onRetryAttachment,
                    onRemoveAttachment = onRemoveAttachment,
                    onSend = {
                        val outgoing = inputText.trim()
                        if (uiState.hasPendingOrFailedAttachments) return@MessageComposer
                        if (outgoing.isNotEmpty() || uiState.hasReadyAttachments) {
                            localError = null
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            onSendWithModes(outgoing, isCreateImageMode, isWebSearchMode)
                            inputText = ""
                            if (isCreateImageMode) isCreateImageMode = false
                            if (isWebSearchMode) isWebSearchMode = false
                        }
                    }
                )
                val disclaimerInteraction = remember { MutableInteractionSource() }
                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showDisclaimerDialog = true
                    },
                    interactionSource = disclaimerInteraction,
                    color = Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 4.dp)
                        .interactivePressScale(disclaimerInteraction, pressedScale = 0.985f)
                        .testTag("chat_ai_disclaimer")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.chat_ai_disclaimer),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatEmptyHero(
    modifier: Modifier = Modifier,
    onCreateImage: () -> Unit,
    onWebSearch: () -> Unit,
    onUnderstandPhoto: () -> Unit,
    onAttachFiles: () -> Unit,
    onPrefillPrompt: (String) -> Unit
) {
    val summarizePrompt = stringResource(R.string.chat_chip_summarize_prompt)
    val codePrompt = stringResource(R.string.chat_chip_code_prompt)
    val auraTransition = rememberInfiniteTransition(label = "hero_aura")
    val auraScale by auraTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hero_orb_scale"
    )

    Box(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Box(
                modifier = Modifier
                    .scale(auraScale)
                    .size(62.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                ElectricBluePalette.CyanGlow.copy(alpha = 0.24f),
                                ElectricBluePalette.DeepBlue.copy(alpha = 0.24f)
                            )
                        )
                    )
                    .electricBlueGlowBorder(cornerRadius = 31.dp, borderWidth = 1.6.dp, glowIntensity = 0.9f),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = ElectricBluePalette.adaptiveAccent(),
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = stringResource(R.string.chat_empty_question),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.chat_empty_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickPromptChip(
                    icon = Icons.Default.Palette,
                    label = stringResource(R.string.chat_tool_create_image),
                    onClick = onCreateImage,
                    tag = "chat_empty_create_image_chip"
                )
                QuickPromptChip(
                    icon = Icons.Default.Language,
                    label = stringResource(R.string.chat_tool_web_search),
                    onClick = onWebSearch,
                    tag = "chat_empty_web_search_chip"
                )
                QuickPromptChip(
                    icon = Icons.Default.Image,
                    label = stringResource(R.string.chat_tool_understand_photo),
                    onClick = onUnderstandPhoto,
                    tag = "chat_empty_understand_photo_chip"
                )
                QuickPromptChip(
                    icon = Icons.Default.Folder,
                    label = stringResource(R.string.chat_tool_attach_file),
                    onClick = onAttachFiles,
                    tag = "chat_empty_attach_file_chip"
                )
                QuickPromptChip(
                    icon = Icons.Default.Code,
                    label = stringResource(R.string.chat_chip_code),
                    onClick = { onPrefillPrompt(codePrompt) },
                    tag = "chat_empty_code_chip"
                )
                QuickPromptChip(
                    icon = Icons.Default.Description,
                    label = stringResource(R.string.chat_chip_summarize),
                    onClick = { onPrefillPrompt(summarizePrompt) },
                    tag = "chat_empty_summarize_chip"
                )
            }
        }
    }
}

@Composable
private fun QuickPromptChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .interactivePressScale(interactionSource)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(ElectricBluePalette.ElectricBlue.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ElectricBluePalette.adaptivePrimary(),
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MessageComposer(
    text: String,
    onTextChange: (String) -> Unit,
    isGenerating: Boolean,
    isCreateImageMode: Boolean,
    isWebSearchMode: Boolean,
    activeReferenceImage: ReferenceImageTarget?,
    attachments: List<ComposerAttachment>,
    hasPendingOrFailedAttachments: Boolean,
    voiceStage: VoiceRecordingStage,
    voiceElapsedSeconds: Int,
    onOpenToolsSheet: () -> Unit,
    onToggleCreateImage: () -> Unit,
    onToggleWebSearch: () -> Unit,
    onClearReferenceImage: () -> Unit,
    onToggleVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onRetryAttachment: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onSend: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val hasDocuments = attachments.any { it.preparedDocument != null }
    val hasImages = attachments.any { it.prepared != null }

    val placeholderText = when {
        activeReferenceImage != null -> stringResource(R.string.chat_input_placeholder_image_edit)
        isCreateImageMode -> stringResource(R.string.chat_input_placeholder_image_gen)
        isWebSearchMode -> stringResource(R.string.chat_input_placeholder_web_search)
        hasDocuments -> stringResource(R.string.chat_input_placeholder_files)
        hasImages || attachments.isNotEmpty() -> stringResource(R.string.chat_input_placeholder_vision)
        else -> stringResource(R.string.chat_input_placeholder)
    }

    val canSend = !isGenerating &&
        !hasPendingOrFailedAttachments &&
        voiceStage == VoiceRecordingStage.IDLE &&
        when {
            isCreateImageMode || activeReferenceImage != null -> text.isNotBlank()
            attachments.isNotEmpty() -> true
            else -> text.isNotBlank()
        }

    val activeAccent = ElectricBluePalette.adaptiveAccent()
    val activePrimary = ElectricBluePalette.adaptivePrimary()
    val sendContainerColor by animateColorAsState(
        targetValue = if (canSend) activePrimary else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(180),
        label = "send_btn_color"
    )
    val sendScale by animateFloatAsState(
        targetValue = if (canSend) 1f else 0.92f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "send_btn_scale"
    )
    val recordingPulse = rememberInfiniteTransition(label = "mic_pulse")
    val micPulseScale by recordingPulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mic_pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 6.dp, bottom = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .electricBlueGlowBorder(
                    cornerRadius = 26.dp,
                    borderWidth = 1.8.dp,
                    glowIntensity = 1.0f,
                    animated = true
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(
                visible = isCreateImageMode ||
                    isWebSearchMode ||
                    activeReferenceImage != null ||
                    attachments.isNotEmpty() ||
                    voiceStage != VoiceRecordingStage.IDLE
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (voiceStage != VoiceRecordingStage.IDLE) {
                        VoiceStatusStrip(
                            stage = voiceStage,
                            elapsedSeconds = voiceElapsedSeconds,
                            onStopAndTranscribe = onToggleVoice,
                            onCancel = onCancelVoice
                        )
                    }

                    if (activeReferenceImage != null) {
                        ReferenceImageEditChip(
                            target = activeReferenceImage,
                            onClear = onClearReferenceImage
                        )
                    }

                    if (isCreateImageMode) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = activePrimary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("chat_create_image_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = activeAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.chat_create_image_active),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activeAccent
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleCreateImage()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chat_remove_mode),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isWebSearchMode) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = activePrimary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("chat_web_search_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    tint = activeAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.chat_web_search_active),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activeAccent
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onToggleWebSearch()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.chat_remove_mode),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (attachments.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(attachments, key = { it.id }) { attachment ->
                                AttachmentThumbnailCard(
                                    attachment = attachment,
                                    onRetry = onRetryAttachment,
                                    onRemove = onRemoveAttachment
                                )
                            }
                        }
                    }
                }
            }

            TextField(
                value = text,
                onValueChange = onTextChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chat_input"),
                placeholder = {
                    Text(
                        text = placeholderText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                maxLines = 5
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val toolsActive = isCreateImageMode || isWebSearchMode || hasImages || hasDocuments
                val toolsInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenToolsSheet()
                    },
                    interactionSource = toolsInteraction,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (toolsActive) {
                            ElectricBluePalette.ElectricBlue.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .interactivePressScale(toolsInteraction)
                        .testTag("chat_tools_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.chat_tools_open),
                        tint = if (toolsActive) {
                            activeAccent
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }

                val voiceInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleVoice()
                    },
                    enabled = !isGenerating && voiceStage != VoiceRecordingStage.TRANSCRIBING,
                    interactionSource = voiceInteraction,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = if (voiceStage == VoiceRecordingStage.RECORDING) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                        } else {
                            Color.Transparent
                        }
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .scale(if (voiceStage == VoiceRecordingStage.RECORDING) micPulseScale else 1f)
                        .interactivePressScale(voiceInteraction)
                        .testTag("chat_voice_button")
                ) {
                    Icon(
                        imageVector = if (voiceStage == VoiceRecordingStage.RECORDING) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = stringResource(
                            if (voiceStage == VoiceRecordingStage.RECORDING) R.string.chat_voice_stop else R.string.chat_voice_record
                        ),
                        tint = when (voiceStage) {
                            VoiceRecordingStage.RECORDING -> MaterialTheme.colorScheme.error
                            VoiceRecordingStage.TRANSCRIBING -> activeAccent
                            VoiceRecordingStage.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Spacer(Modifier.weight(1f))

                val sendInteraction = remember { MutableInteractionSource() }
                FilledIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSend()
                    },
                    enabled = canSend,
                    interactionSource = sendInteraction,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = sendContainerColor,
                        contentColor = Color.White,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .scale(sendScale)
                        .interactivePressScale(sendInteraction)
                        .testTag("chat_send_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = activeAccent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = stringResource(R.string.action_send)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceImageEditChip(
    target: ReferenceImageTarget,
    onClear: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val activeAccent = ElectricBluePalette.adaptiveAccent()
    val thumb by produceState<android.graphics.Bitmap?>(initialValue = null, key1 = target.localPath) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(target.localPath) }.getOrNull()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ElectricBluePalette.adaptivePrimary().copy(alpha = 0.14f),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.7f)),
        modifier = Modifier.testTag("chat_reference_edit_chip")
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = activeAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = stringResource(R.string.chat_edit_image_active),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = activeAccent
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClear()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.chat_remove_mode),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceStatusStrip(
    stage: VoiceRecordingStage,
    elapsedSeconds: Int,
    onStopAndTranscribe: () -> Unit,
    onCancel: () -> Unit
) {
    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val formatted = "%02d:%02d".format(mins, secs)
    val activeAccent = ElectricBluePalette.adaptiveAccent()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (stage == VoiceRecordingStage.RECORDING) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        } else {
            ElectricBluePalette.adaptivePrimary().copy(alpha = 0.14f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_voice_status_strip")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (stage == VoiceRecordingStage.RECORDING) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                )
                Text(
                    text = stringResource(R.string.chat_voice_recording, formatted),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onStopAndTranscribe,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_voice_done_button")
                ) {
                    Text(stringResource(R.string.chat_voice_stop))
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_voice_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.chat_voice_cancel),
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = activeAccent
                )
                Text(
                    text = stringResource(R.string.chat_voice_transcribing),
                    style = MaterialTheme.typography.labelMedium,
                    color = activeAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

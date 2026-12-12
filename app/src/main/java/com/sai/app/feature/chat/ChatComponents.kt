package com.sai.app.feature.chat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sai.app.R
import com.sai.app.ai.orchestrator.AttachmentKind
import com.sai.app.core.ui.ElectricBluePalette
import com.sai.app.core.ui.FullscreenImageDialog
import com.sai.app.core.ui.MarkdownMessageText
import com.sai.app.core.ui.ReportAiContentDialog
import com.sai.app.core.ui.electricBlueGlowBorder
import com.sai.app.feature.files.FileSaveAndShareHelper
import com.sai.app.feature.image.MediaSaveAndShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun AttachmentThumbnailCard(
    attachment: ComposerAttachment,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val isDocument = attachment.kind == AttachmentKind.DOCUMENT || attachment.kind == AttachmentKind.ARCHIVE
    val testTag = if (isDocument) "chat_attached_file_chip" else "chat_attached_image_chip"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(
            width = 1.dp,
            color = when (attachment.stage) {
                AttachmentStage.FAILED -> MaterialTheme.colorScheme.error
                AttachmentStage.READY -> ElectricBluePalette.CyanGlow.copy(alpha = 0.8f)
                AttachmentStage.PREPARING -> ElectricBluePalette.ElectricBlue.copy(alpha = 0.6f)
            }
        ),
        modifier = Modifier
            .width(if (isDocument) 138.dp else 104.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(width = if (isDocument) 124.dp else 72.dp, height = 72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (isDocument) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (attachment.kind == AttachmentKind.ARCHIVE) Icons.Default.FolderZip else Icons.Default.Description,
                            contentDescription = null,
                            tint = ElectricBluePalette.ElectricBlue,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = attachment.displayName.ifBlank {
                                attachment.preparedDocument?.type?.displayBadge ?: "FILE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (attachment.previewBitmap != null) {
                    Image(
                        bitmap = attachment.previewBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.chat_tool_understand_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                }

                when (attachment.stage) {
                    AttachmentStage.PREPARING -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.48f))
                                .testTag("attachment_loading_ring"),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { attachment.progress.coerceIn(0.08f, 1f) },
                                modifier = Modifier.size(34.dp),
                                strokeWidth = 3.dp,
                                color = ElectricBluePalette.CyanGlow,
                                trackColor = Color.White.copy(alpha = 0.25f)
                            )
                        }
                    }
                    AttachmentStage.READY -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981))
                                .testTag("attachment_ready_badge"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = stringResource(R.string.chat_attachment_ready),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    AttachmentStage.FAILED -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f))
                                .clickable { onRetry(attachment.id) }
                                .testTag("attachment_error_retry"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.action_retry),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_retry),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .clickable { onRemove(attachment.id) }
                        .testTag("attachment_remove_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.chat_remove_photo),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Text(
                text = when (attachment.stage) {
                    AttachmentStage.PREPARING -> if (isDocument) {
                        stringResource(R.string.chat_file_preparing)
                    } else {
                        stringResource(R.string.chat_image_preparing)
                    }
                    AttachmentStage.READY -> attachment.summaryLabel.ifBlank { stringResource(R.string.chat_attachment_ready) }
                    AttachmentStage.FAILED -> stringResource(R.string.chat_attachment_failed)
                },
                style = MaterialTheme.typography.labelSmall,
                color = when (attachment.stage) {
                    AttachmentStage.FAILED -> MaterialTheme.colorScheme.error
                    AttachmentStage.READY -> ElectricBluePalette.CyanGlow
                    AttachmentStage.PREPARING -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ChatMessageBubble(
    message: ChatMessage,
    isLatestAssistant: Boolean = false,
    isGenerating: Boolean = false,
    onEditImageReference: (path: String, attachmentId: String?, parentAttachmentId: String?, label: String?) -> Unit = { _, _, _, _ -> },
    onRegenerate: () -> Unit = {},
    onEditUserMessage: (String) -> Unit = {},
    onRequestCodeEdit: (language: String, code: String, instruction: String) -> Unit = { _, _, _ -> },
    onReportMessage: (messageId: Long, reason: String, details: String) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var savedStatus by remember { mutableStateOf<String?>(null) }
    var fullscreenBitmap by remember { mutableStateOf<Pair<Bitmap, String>?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportSubmitted by remember { mutableStateOf(false) }

    val imagePaths = remember(message.imagePath, message.imagePaths) { message.allImagePaths() }
    val loadedBitmaps by produceState<List<Pair<String, Bitmap>>>(initialValue = emptyList(), key1 = imagePaths) {
        value = if (imagePaths.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                imagePaths.mapNotNull { path ->
                    runCatching { BitmapFactory.decodeFile(path) }.getOrNull()?.let { path to it }
                }
            }
        } else emptyList()
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    LaunchedEffect(savedStatus) {
        if (savedStatus != null) {
            delay(2500)
            savedStatus = null
        }
    }

    fullscreenBitmap?.let { (bmp, desc) ->
        FullscreenImageDialog(
            bitmap = bmp,
            contentDescription = desc,
            onDismiss = { fullscreenBitmap = null }
        )
    }

    if (showReportDialog) {
        ReportAiContentDialog(
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                showReportDialog = false
                reportSubmitted = true
                onReportMessage(message.id, reason, details)
            }
        )
    }

    if (message.fromUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 315.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                    .electricBlueGlowBorder(
                        cornerRadius = 20.dp,
                        borderWidth = 1.25.dp,
                        glowIntensity = 0.65f,
                        animated = false
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("chat_user_message"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (loadedBitmaps.size == 1) {
                    val primaryPath = loadedBitmaps.first().first
                    val primaryBmp = loadedBitmaps.first().second
                    val imageDesc = stringResource(R.string.chat_tool_understand_photo)
                    Image(
                        bitmap = primaryBmp.asImageBitmap(),
                        contentDescription = imageDesc,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 210.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { fullscreenBitmap = primaryBmp to imageDesc }
                    )
                    TextButton(
                        onClick = {
                            onEditImageReference(
                                primaryPath,
                                message.attachmentId ?: message.attachmentIds.firstOrNull(),
                                message.parentImageAttachmentId,
                                message.text.take(36).ifBlank { null }
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_edit_user_image_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.chat_edit_image_action))
                    }
                } else if (loadedBitmaps.size > 1) {
                    val imageDesc = stringResource(R.string.chat_tool_understand_photo)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(loadedBitmaps, key = { it.first }) { (_, bmp) ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = imageDesc,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { fullscreenBitmap = bmp to imageDesc }
                            )
                        }
                    }
                }

                if (message.documentAttachments.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        message.documentAttachments.forEach { doc ->
                            UserDocumentChip(doc = doc)
                        }
                    }
                }

                if (message.text.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (!isGenerating) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(
                                onClick = { onEditUserMessage(message.text) },
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("chat_edit_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.chat_edit_message_action),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 4.dp)
                .testTag("chat_assistant_message"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(ElectricBluePalette.CyanGlow, ElectricBluePalette.DeepBlue)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.chat_assistant_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                if (isLatestAssistant && !isGenerating) {
                    IconButton(
                        onClick = onRegenerate,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("chat_regenerate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.action_regenerate),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (message.text.isNotBlank()) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(message.text))
                            copied = true
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("chat_copy_button")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = stringResource(
                                if (copied) R.string.action_copied else R.string.action_copy
                            ),
                            tint = if (copied) ElectricBluePalette.CyanGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showReportDialog = true },
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("chat_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = stringResource(R.string.chat_report_content),
                        tint = if (reportSubmitted) ElectricBluePalette.CyanGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (loadedBitmaps.isNotEmpty()) {
                val primaryPath = loadedBitmaps.first().first
                val primaryBmp = loadedBitmaps.first().second
                Image(
                    bitmap = primaryBmp.asImageBitmap(),
                    contentDescription = message.text,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { fullscreenBitmap = primaryBmp to message.text }
                        .testTag("chat_generated_image")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            MediaSaveAndShareHelper.saveImageToGallery(context, File(primaryPath))
                                .onSuccess { savedStatus = resources.getString(R.string.chat_image_saved_gallery) }
                                .onFailure { savedStatus = it.message ?: resources.getString(R.string.chat_image_save_failed) }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_save_image_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_save))
                    }
                    OutlinedButton(
                        onClick = {
                            MediaSaveAndShareHelper.shareImage(context, File(primaryPath), message.generatedImagePrompt)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_share_image_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share))
                    }
                    TextButton(
                        onClick = {
                            onEditImageReference(
                                primaryPath,
                                message.attachmentId ?: message.attachmentIds.firstOrNull(),
                                message.parentImageAttachmentId,
                                message.generatedImagePrompt?.take(36)
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_edit_generated_image_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_edit))
                    }
                }
            }

            if (message.generatedFiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    message.generatedFiles.forEach { fileAttachment ->
                        GeneratedFileArtifactCard(
                            file = fileAttachment,
                            onOpen = {
                                val local = fileAttachment.localPath?.let { File(it) }
                                if (local != null) {
                                    FileSaveAndShareHelper.openFile(
                                        context = context,
                                        sourceFile = local,
                                        fileName = fileAttachment.fileName,
                                        mimeType = fileAttachment.mimeType
                                    ).onFailure {
                                        savedStatus = it.message ?: resources.getString(R.string.chat_file_open_failed)
                                    }
                                }
                            },
                            onDownload = {
                                val local = fileAttachment.localPath?.let { File(it) }
                                if (local != null) {
                                    FileSaveAndShareHelper.saveToDownloads(
                                        context = context,
                                        sourceFile = local,
                                        fileName = fileAttachment.fileName,
                                        mimeType = fileAttachment.mimeType
                                    ).onSuccess {
                                        savedStatus = resources.getString(
                                            R.string.chat_file_saved_named,
                                            fileAttachment.fileName
                                        )
                                    }.onFailure {
                                        savedStatus = it.message ?: resources.getString(R.string.chat_file_save_failed)
                                    }
                                }
                            },
                            onShare = {
                                val local = fileAttachment.localPath?.let { File(it) }
                                if (local != null) {
                                    FileSaveAndShareHelper.shareFile(
                                        context = context,
                                        sourceFile = local,
                                        fileName = fileAttachment.fileName,
                                        mimeType = fileAttachment.mimeType
                                    ).onFailure {
                                        savedStatus = it.message ?: resources.getString(R.string.chat_file_share_failed)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            savedStatus?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBluePalette.CyanGlow
                )
            }

            if (reportSubmitted) {
                Text(
                    text = stringResource(R.string.chat_report_submitted),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricBluePalette.CyanGlow,
                    modifier = Modifier.testTag("chat_report_submitted")
                )
            }

            if (message.text.isNotBlank()) {
                MarkdownMessageText(
                    markdown = message.text,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    onRequestCodeEdit = onRequestCodeEdit
                )
            }
        }
    }
}

@Composable
private fun UserDocumentChip(doc: ChatFileAttachment) {
    val isZip = doc.extension.equals("zip", ignoreCase = true)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isZip) Icons.Default.FolderZip else Icons.Default.Description,
                contentDescription = null,
                tint = ElectricBluePalette.ElectricBlue,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = doc.fileName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val kb = (doc.sizeBytes / 1024).coerceAtLeast(1)
                val meta = if (isZip && doc.archiveEntriesCount != null) {
                    "${doc.extension.uppercase()} • ${doc.archiveEntriesCount}× • $kb KB"
                } else {
                    "${doc.extension.uppercase()} • $kb KB"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneratedFileArtifactCard(
    file: ChatFileAttachment,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    val isZip = file.extension.equals("zip", ignoreCase = true)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, ElectricBluePalette.ElectricBlue.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_generated_file_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ElectricBluePalette.ElectricBlue.copy(alpha = 0.16f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isZip) Icons.Default.FolderZip else Icons.Default.Description,
                            contentDescription = null,
                            tint = ElectricBluePalette.CyanGlow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val kb = (file.sizeBytes / 1024).coerceAtLeast(1)
                    val subtitle = if (isZip && file.archiveEntriesCount != null) {
                        "${file.extension.uppercase()} • ${file.archiveEntriesCount}× • $kb KB"
                    } else {
                        "${file.extension.uppercase()} • $kb KB"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_open_file_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_open))
                }
                OutlinedButton(
                    onClick = onDownload,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_download_file_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.chat_file_download))
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_share_file_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share))
                }
            }
        }
    }
}

@Composable
internal fun GeneratingIndicatorBubble(
    statusLabel: String?,
    onCancel: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "thinking_orb")
    val alpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "thinking_alpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_loading_indicator"),
        horizontalArrangement = Arrangement.Start
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .electricBlueGlowBorder(
                    cornerRadius = 18.dp,
                    borderWidth = 1.2.dp,
                    glowIntensity = 0.7f,
                    animated = true
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(ElectricBluePalette.CyanGlow.copy(alpha = alpha))
            )
            Text(
                text = statusLabel ?: stringResource(R.string.status_thinking),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false)
            )
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(28.dp)
                    .testTag("chat_cancel_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = stringResource(R.string.action_cancel),
                    tint = ElectricBluePalette.ElectricBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

package com.sai.app.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sai.app.R
import kotlinx.coroutines.delay

private val LINK_BLUE = Color(0xFF1E88E5)
private val JetBrainsMonoFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

private sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class BulletList(val items: List<String>) : MarkdownBlock
    data class OrderedList(val items: List<Pair<Int, String>>) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

@Composable
fun MarkdownMessageText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    onRequestCodeEdit: (language: String, code: String, instruction: String) -> Unit = { _, _, _ -> }
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        }
                        InlineMarkdownText(
                            raw = block.text,
                            style = style,
                            color = textColor
                        )
                    }
                    is MarkdownBlock.Paragraph -> {
                        InlineMarkdownText(
                            raw = block.text,
                            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp),
                            color = textColor
                        )
                    }
                    is MarkdownBlock.CodeBlock -> {
                        CodeBlockCard(
                            language = block.language,
                            code = block.code,
                            onRequestCodeEdit = onRequestCodeEdit
                        )
                    }
                    is MarkdownBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "•",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ElectricBluePalette.ElectricBlue
                                    )
                                    InlineMarkdownText(
                                        raw = item,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                        color = textColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    is MarkdownBlock.OrderedList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { (num, item) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "$num.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ElectricBluePalette.ElectricBlue
                                    )
                                    InlineMarkdownText(
                                        raw = item,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                        color = textColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                    is MarkdownBlock.BlockQuote -> {
                        val accentColor = ElectricBluePalette.ElectricBlue
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .drawBehind {
                                    drawLine(
                                        color = accentColor,
                                        start = Offset(0f, 0f),
                                        end = Offset(0f, size.height),
                                        strokeWidth = 3.dp.toPx()
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            InlineMarkdownText(
                                raw = block.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 22.sp,
                                    fontStyle = FontStyle.Italic
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    is MarkdownBlock.Table -> {
                        MarkdownTableCard(headers = block.headers, rows = block.rows, textColor = textColor)
                    }
                    MarkdownBlock.Divider -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onRequestCodeEdit: (language: String, code: String, instruction: String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var editInstruction by remember { mutableStateOf("") }

    val highlighted = remember(code, language) {
        highlightCodeSyntax(code, language)
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            modifier = Modifier.testTag("code_edit_dialog"),
            title = { Text(stringResource(R.string.chat_edit_code_title)) },
            text = {
                OutlinedTextField(
                    value = editInstruction,
                    onValueChange = { editInstruction = it },
                    placeholder = { Text(stringResource(R.string.chat_edit_code_hint)) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("code_edit_instruction_input")
                )
            },
            confirmButton = {
                Button(
                    enabled = editInstruction.isNotBlank(),
                    onClick = {
                        val instruction = editInstruction.trim()
                        showEditDialog = false
                        editInstruction = ""
                        onRequestCodeEdit(language, code, instruction)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("code_edit_send_button")
                ) {
                    Text(stringResource(R.string.chat_edit_code_send))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEditDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0D1117),
        border = BorderStroke(1.dp, ElectricBluePalette.ElectricBlue.copy(alpha = 0.38f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_code_block")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161B22))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF79C0FF),
                    fontFamily = JetBrainsMonoFamily
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val editInteraction = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showEditDialog = true
                        },
                        interactionSource = editInteraction,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .interactivePressScale(editInteraction)
                            .testTag("markdown_edit_code_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = Color(0xFFA5D6FF),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.chat_edit_code),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA5D6FF)
                        )
                    }
                    val copyInteraction = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        },
                        interactionSource = copyInteraction,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .interactivePressScale(copyInteraction)
                            .testTag("markdown_copy_code_button")
                    ) {
                        AnimatedContent(
                            targetState = copied,
                            label = "code_copy_state"
                        ) { isCopied ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = if (isCopied) ElectricBluePalette.CyanGlow else Color(0xFFC9D1D9),
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (isCopied) R.string.chat_code_copied else R.string.chat_copy_code
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCopied) ElectricBluePalette.CyanGlow else Color(0xFFC9D1D9)
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = highlighted,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color
) {
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var showInteractiveViewer by remember { mutableStateOf(false) }
    var cellCopied by remember { mutableStateOf(false) }

    LaunchedEffect(cellCopied) {
        if (cellCopied) {
            delay(1500)
            cellCopied = false
        }
    }

    if (showInteractiveViewer) {
        InteractiveTableDialog(
            headers = headers,
            rows = rows,
            textColor = textColor,
            onDismiss = { showInteractiveViewer = false }
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, ElectricBluePalette.ElectricBlue.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_table_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElectricBluePalette.ElectricBlue.copy(alpha = 0.1f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chat_table_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricBluePalette.adaptivePrimary(),
                        fontWeight = FontWeight.SemiBold
                    )
                    AnimatedVisibility(visible = cellCopied) {
                        Text(
                            text = stringResource(R.string.chat_table_cell_copied),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBluePalette.adaptiveAccent(),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                val expandInteraction = remember { MutableInteractionSource() }
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showInteractiveViewer = true
                    },
                    interactionSource = expandInteraction,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .interactivePressScale(expandInteraction)
                        .testTag("markdown_expand_table_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenWith,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.chat_table_expand),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            TableGridContent(
                headers = headers,
                rows = rows,
                textColor = textColor,
                onCellClick = { cellText ->
                    if (cellText.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        clipboard.setText(AnnotatedString(cellText))
                        cellCopied = true
                    }
                },
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(8.dp)
            )
        }
    }
}

@Composable
private fun TableGridContent(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    onCellClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    Column(modifier = modifier) {
        if (headers.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .background(ElectricBluePalette.ElectricBlue.copy(alpha = 0.14f))
                    .border(1.dp, borderColor)
            ) {
                headers.forEach { cell ->
                    Box(
                        modifier = Modifier
                            .widthIn(min = 96.dp, max = 220.dp)
                            .border(0.5.dp, borderColor)
                            .then(
                                if (onCellClick != null) Modifier.clickable { onCellClick(cell) } else Modifier
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        InlineMarkdownText(
                            raw = cell,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = textColor
                        )
                    }
                }
            }
        }
        rows.forEachIndexed { idx, row ->
            val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surface.copy(alpha = 0.45f) else Color.Transparent
            Row(
                modifier = Modifier
                    .background(rowBg)
                    .border(0.5.dp, borderColor)
            ) {
                val colCount = maxOf(headers.size, row.size)
                for (c in 0 until colCount) {
                    val cell = row.getOrElse(c) { "" }
                    Box(
                        modifier = Modifier
                            .widthIn(min = 96.dp, max = 220.dp)
                            .border(0.5.dp, borderColor)
                            .then(
                                if (onCellClick != null) Modifier.clickable { onCellClick(cell) } else Modifier
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        InlineMarkdownText(
                            raw = cell,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveTableDialog(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var csvCopied by remember { mutableStateOf(false) }
    var cellCopied by remember { mutableStateOf(false) }

    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "table_scale"
    )
    val animatedOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "table_offset_x"
    )
    val animatedOffsetY by animateFloatAsState(
        targetValue = offsetY,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "table_offset_y"
    )

    LaunchedEffect(csvCopied) {
        if (csvCopied) {
            delay(1800)
            csvCopied = false
        }
    }

    LaunchedEffect(cellCopied) {
        if (cellCopied) {
            delay(1600)
            cellCopied = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("interactive_table_dialog"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.chat_table_viewer_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.chat_table_drag_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ElectricBluePalette.ElectricBlue.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${(animatedScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricBluePalette.ElectricBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scale = (scale + 0.2f).coerceAtMost(2.5f)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.ZoomIn, contentDescription = null)
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scale = (scale - 0.2f).coerceAtLeast(0.6f)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = null)
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            offsetX = 0f
                            offsetY = 0f
                            scale = 1f
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("interactive_table_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.chat_table_reset_position)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("interactive_table_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close)
                        )
                    }
                }
                HorizontalDivider()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(0.dp))
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(0.6f, 2.5f)
                                scale = nextScale
                                offsetX += pan.x
                                offsetY += pan.y
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (scale > 1.15f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 1.6f
                                    }
                                }
                            )
                        }
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, ElectricBluePalette.ElectricBlue.copy(alpha = 0.5f)),
                        modifier = Modifier.graphicsLayer {
                            translationX = animatedOffsetX
                            translationY = animatedOffsetY
                            scaleX = animatedScale
                            scaleY = animatedScale
                        }
                    ) {
                        TableGridContent(
                            headers = headers,
                            rows = rows,
                            textColor = textColor,
                            onCellClick = { cellText ->
                                if (cellText.isNotBlank()) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    clipboard.setText(AnnotatedString(cellText))
                                    cellCopied = true
                                }
                            },
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(8.dp)
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = cellCopied,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ElectricBluePalette.ElectricBlue,
                            shadowElevation = 4.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.chat_table_cell_copied),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)
                ) {
                    val csvInteraction = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            clipboard.setText(AnnotatedString(formatTableAsCsv(headers, rows)))
                            csvCopied = true
                        },
                        interactionSource = csvInteraction,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .interactivePressScale(csvInteraction)
                            .testTag("interactive_table_copy_csv_button")
                    ) {
                        Icon(
                            imageVector = if (csvCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(
                                if (csvCopied) R.string.chat_table_copied_csv else R.string.chat_table_copy_csv
                            )
                        )
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineMarkdownText(
    raw: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    val enriched = remember(raw) { enrichCountryFlags(raw) }
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    val annotated = remember(enriched, inlineCodeBg) {
        parseInlineMarkdown(
            text = enriched,
            inlineCodeBackground = inlineCodeBg,
            linkColor = LINK_BLUE,
            onLinkClick = { url -> pendingUrl = url }
        )
    }

    pendingUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { pendingUrl = null },
            modifier = Modifier.testTag("link_action_dialog"),
            title = { Text(stringResource(R.string.link_dialog_title)) },
            text = {
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = LINK_BLUE,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingUrl = null
                        runCatching { uriHandler.openUri(url) }
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("link_dialog_open_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.link_action_open))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(url))
                            pendingUrl = null
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("link_dialog_copy_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.link_action_copy))
                    }
                    TextButton(
                        onClick = { pendingUrl = null },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }

    Text(
        text = annotated,
        style = style,
        color = color,
        modifier = modifier
    )
}

private fun parseMarkdownBlocks(input: String): List<MarkdownBlock> {
    val lines = input.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code block
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size && lines[i].trim().startsWith("```")) i++
            blocks += MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n"))
            continue
        }

        // Horizontal rule
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks += MarkdownBlock.Divider
            i++
            continue
        }

        // Heading (#, ##, ###)
        val headingMatch = Regex("^(#{1,4})\\s+(.+)$").find(trimmed)
        if (headingMatch != null) {
            blocks += MarkdownBlock.Heading(
                level = headingMatch.groupValues[1].length.coerceIn(1, 3),
                text = headingMatch.groupValues[2].trim()
            )
            i++
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines += lines[i].trim().removePrefix(">").trimStart()
                i++
            }
            blocks += MarkdownBlock.BlockQuote(quoteLines.joinToString("\n"))
            continue
        }

        // Markdown table
        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim())) {
            val headers = parseTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                rows += parseTableRow(lines[i].trim())
                i++
            }
            blocks += MarkdownBlock.Table(headers = headers, rows = rows)
            continue
        }

        // Bullet list
        if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val t = lines[i].trim()
                if (t.startsWith("- ") || t.startsWith("* ") || t.startsWith("• ")) {
                    items += t.drop(2).trim()
                    i++
                } else break
            }
            blocks += MarkdownBlock.BulletList(items)
            continue
        }

        // Ordered list
        val orderedRegex = Regex("^(\\d+)[.)]\\s+(.+)$")
        val firstOrdered = orderedRegex.find(trimmed)
        if (firstOrdered != null) {
            val items = mutableListOf<Pair<Int, String>>()
            while (i < lines.size) {
                val match = orderedRegex.find(lines[i].trim()) ?: break
                val num = match.groupValues[1].toIntOrNull() ?: (items.size + 1)
                items += num to match.groupValues[2].trim()
                i++
            }
            blocks += MarkdownBlock.OrderedList(items)
            continue
        }

        // Paragraph
        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith("```") ||
                cur.startsWith("#") ||
                cur.startsWith(">") ||
                cur.startsWith("- ") ||
                cur.startsWith("* ") ||
                cur.startsWith("• ") ||
                cur == "---" || cur == "***" || cur == "___" ||
                orderedRegex.matches(cur) ||
                (cur.startsWith("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1].trim()))
            ) {
                break
            }
            paraLines += lines[i].trimEnd()
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks += MarkdownBlock.Paragraph(paraLines.joinToString("\n"))
        }
    }
    return blocks
}

private fun isTableSeparator(line: String): Boolean {
    if (!line.startsWith("|")) return false
    val stripped = line.replace("|", "").replace("-", "").replace(":", "").trim()
    return stripped.isEmpty() && line.contains("-")
}

private fun parseTableRow(line: String): List<String> =
    line.trim().trim('|').split('|').map { it.trim() }

private fun parseInlineMarkdown(
    text: String,
    inlineCodeBackground: Color,
    linkColor: Color,
    onLinkClick: (String) -> Unit
): AnnotatedString {
    val linkStyles = TextLinkStyles(
        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
    )
    return buildAnnotatedString {
        var idx = 0
        while (idx < text.length) {
            // Markdown link: [label](https://...)
            if (text[idx] == '[') {
                val closeBracket = text.indexOf(']', idx + 1)
                if (closeBracket > idx + 1 && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(idx + 1, closeBracket).replace("**", "")
                        val url = text.substring(closeBracket + 2, closeParen).trim()
                        if (url.startsWith("https://") || url.startsWith("http://")) {
                            pushLink(
                                LinkAnnotation.Clickable(
                                    tag = url,
                                    styles = linkStyles
                                ) { onLinkClick(url) }
                            )
                            append(label)
                            pop()
                            idx = closeParen + 1
                            continue
                        }
                    }
                }
            }

            // Inline code: `code`
            if (text[idx] == '`') {
                val end = text.indexOf('`', idx + 1)
                if (end > idx + 1) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            background = inlineCodeBackground,
                            fontSize = 14.sp
                        )
                    )
                    append(text.substring(idx + 1, end))
                    pop()
                    idx = end + 1
                    continue
                }
            }

            // Bold: **text** (skip stray unbalanced **)
            if (idx + 1 < text.length && text[idx] == '*' && text[idx + 1] == '*') {
                val end = text.indexOf("**", idx + 2)
                if (end > idx + 2) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(text.substring(idx + 2, end).replace("*", ""))
                    pop()
                    idx = end + 2
                } else {
                    idx += 2
                }
                continue
            }

            // Bold: __text__
            if (idx + 1 < text.length && text[idx] == '_' && text[idx + 1] == '_') {
                val end = text.indexOf("__", idx + 2)
                if (end > idx + 2) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(text.substring(idx + 2, end))
                    pop()
                    idx = end + 2
                    continue
                }
            }

            // Italic: *text*
            if (text[idx] == '*' && (idx + 1 >= text.length || text[idx + 1] != ' ')) {
                val end = text.indexOf('*', idx + 1)
                if (end > idx + 1) {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(text.substring(idx + 1, end))
                    pop()
                    idx = end + 1
                    continue
                }
            }

            // Bare URL detection
            if ((text.startsWith("https://", idx) || text.startsWith("http://", idx))) {
                var end = idx
                while (end < text.length && !text[end].isWhitespace() && text[end] !in charArrayOf(')', ']', ',')) {
                    end++
                }
                val url = text.substring(idx, end)
                pushLink(
                    LinkAnnotation.Clickable(
                        tag = url,
                        styles = linkStyles
                    ) { onLinkClick(url) }
                )
                append(url)
                pop()
                idx = end
                continue
            }

            append(text[idx])
            idx++
        }
    }
}

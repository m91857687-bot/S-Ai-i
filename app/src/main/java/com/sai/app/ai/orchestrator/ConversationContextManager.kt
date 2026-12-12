package com.sai.app.ai.orchestrator

import android.util.Base64
import com.sai.app.feature.chat.ChatMessage
import com.sai.app.feature.chat.ConversationContextSnapshot
import java.io.File

/**
 * Maintains conversational context, attachment IDs, image edit lineage, and pending question threads
 * so follow-up messages (e.g., sending only a photo after "أرسل صورة السيارة" or asking
 * "اجعل لون السيارة أحمر" after image generation) resolve seamlessly through GLM-4.7-Flash.
 */
class ConversationContextManager {

    private val imageEditCuePatterns = listOf(
        "اجعل", "غيّر", "غير", "بدّل", "بدل", "عدّل", "عدل", "أضف", "اضف", "احذف", "أزل", "ازل",
        "لوّن", "لون", "حوّل", "حول", "الخلفية", "ارسم فوق",
        "edit", "change", "make it", "make the", "replace", "remove", "add to", "recolor", "turn it"
    )

    private val pendingPhotoPromptCues = listOf(
        "أرسل صورة", "ارسل صورة", "أرسل لي صورة", "ارسل لي صورة", "شاركني صورة",
        "أرفق صورة", "ارفق صورة", "صورة للتحقق", "أرسل ملف", "ارسل ملف",
        "send a photo", "send the photo", "send an image", "upload a photo", "attach the image", "attach the file"
    )

    fun buildContextPayload(
        conversationId: String,
        messages: List<ChatMessage>,
        snapshot: ConversationContextSnapshot?
    ): ContextStatePayload {
        val knownAttachmentIds = (
            snapshot?.knownAttachmentIds.orEmpty() +
                messages.flatMap { it.allAttachmentIds() }
            ).filter { it.isNotBlank() }.distinct()

        val lastGeneratedImageId = snapshot?.lastGeneratedImageId
            ?: messages.asReversed().firstOrNull { !it.fromUser && it.allImagePaths().isNotEmpty() }
                ?.let { it.attachmentId ?: it.attachmentIds.firstOrNull() ?: "local_img_${it.id}" }

        val lastUserImageId = snapshot?.lastUserImageId
            ?: messages.asReversed().firstOrNull { it.fromUser && it.allImagePaths().isNotEmpty() }
                ?.let { it.attachmentId ?: it.attachmentIds.firstOrNull() ?: "local_img_${it.id}" }

        val activeReferenceImageId = snapshot?.activeReferenceImageId
            ?: lastGeneratedImageId
            ?: lastUserImageId

        val pendingQuestion = resolvePendingQuestion(messages, snapshot)

        val lineage = snapshot?.imageEditLineage?.takeIf { it.isNotEmpty() }
            ?: messages.mapNotNull { msg ->
                if (msg.allImagePaths().isNotEmpty()) {
                    msg.attachmentId ?: msg.attachmentIds.firstOrNull() ?: "local_img_${msg.id}"
                } else null
            }.distinct()

        return ContextStatePayload(
            conversationId = conversationId,
            pendingQuestionPrompt = pendingQuestion?.first,
            pendingQuestionMessageId = pendingQuestion?.second,
            activeReferenceImageId = activeReferenceImageId,
            lastGeneratedImageId = lastGeneratedImageId,
            lastUserImageId = lastUserImageId,
            imageEditLineage = lineage,
            knownAttachmentIds = knownAttachmentIds,
            recentTaskResults = snapshot?.recentTaskResults.orEmpty().takeLast(12)
        )
    }

    private val contextImageCuePatterns = listOf(
        "صورة", "صوره", "الصورة", "الصوره", "صورتين", "الأولى", "الاولى", "الثانية", "الثانيه", "السابقة", "السابقه",
        "مشابه", "مشابهه", "شبيه", "مثلها", "نفسها", "نفسه", "هذه", "هذي", "عدّل", "عدل", "غيّر", "غير", "بدّل", "بدل",
        "لوّن", "لون", "الخلفية", "أضف", "اضف", "احذف", "أزل", "ازل", "حوّل", "حول", "ادمج", "امزج", "اشرحها", "صفها",
        "استخرج", "انسخ", "اقرأ", "مكتوب", "image", "photo", "picture", "first", "second", "previous", "similar",
        "same", "like it", "edit", "change", "modify", "recolor", "background", "combine", "merge", "extract", "ocr", "text"
    )

    fun buildHistoryPayload(messages: List<ChatMessage>): List<OrchestratorHistoryMessage> {
        val recent = messages.takeLast(MAX_HISTORY_MESSAGES)
        val recentThreshold = (recent.size - 4).coerceAtLeast(0)
        return recent.mapIndexedNotNull { idx, msg ->
            val isRecent = idx >= recentThreshold
            val textCap = if (isRecent) 2200 else 450
            val visionCap = if (isRecent) 600 else 180
            val cleanRaw = msg.text.trim()
            val clean = if (cleanRaw.length > textCap) cleanRaw.take(textCap).trimEnd() + "…" else cleanRaw
            val docHint = if (msg.documentAttachments.isNotEmpty()) {
                msg.documentAttachments.joinToString(", ") { "${it.fileName} (${it.extension.uppercase()})" }
            } else ""
            val imgIds = if (msg.allImagePaths().isNotEmpty()) {
                msg.attachmentIds.ifEmpty { listOfNotNull(msg.attachmentId) }.ifEmpty { listOf("local_img_${msg.id}") }
            } else emptyList()
            val visionRaw = msg.visionSummary?.trim().orEmpty()
            val vision = if (visionRaw.length > visionCap) visionRaw.take(visionCap).trimEnd() + "…" else visionRaw
            val combined = buildString {
                if (clean.isNotEmpty()) append(clean)
                if (imgIds.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("[Images in turn: ${imgIds.joinToString(", ")}]")
                }
                if (docHint.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("[Attached Files: $docHint]")
                }
                if (vision.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append("[Visual Context: $vision]")
                }
            }
            if (combined.isEmpty() && msg.allAttachmentIds().isEmpty()) null
            else OrchestratorHistoryMessage(
                messageId = msg.id,
                role = if (msg.fromUser) "user" else "assistant",
                content = combined.ifEmpty { "[Attachment message]" },
                attachmentIds = msg.allAttachmentIds(),
                referenceImageId = msg.referenceImageId,
                visionSummary = vision.ifEmpty { null }
            )
        }
    }

    /**
     * Resolves an explicit reference image selected for editing, or finds the latest generated/uploaded
     * image when the user's follow-up prompt appears to request an image edit.
     */
    fun resolveCandidateReferenceImage(
        userPrompt: String,
        messages: List<ChatMessage>,
        explicitEditTarget: ReferenceImageTarget?,
        contextState: ContextStatePayload
    ): Pair<ReferenceImagePayload?, ReferenceImagePayload?> {
        if (explicitEditTarget != null) {
            val file = File(explicitEditTarget.localPath)
            val b64 = if (file.isFile) Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) else null
            val payload = ReferenceImagePayload(
                attachmentId = explicitEditTarget.attachmentId,
                mimeType = explicitEditTarget.mimeType,
                base64Data = b64,
                parentAttachmentId = explicitEditTarget.parentAttachmentId,
                editLineage = contextState.imageEditLineage,
                sourceRole = "explicit_edit"
            )
            return payload to null
        }

        val latestImageMessage = messages.asReversed().firstOrNull { it.allImagePaths().isNotEmpty() }
            ?: return null to null
        val path = latestImageMessage.allImagePaths().lastOrNull() ?: return null to null
        val file = File(path)
        if (!file.isFile) return null to null

        val refId = latestImageMessage.attachmentId
            ?: latestImageMessage.attachmentIds.lastOrNull()
            ?: "local_img_${latestImageMessage.id}"
        val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        val payload = ReferenceImagePayload(
            attachmentId = refId,
            mimeType = "image/jpeg",
            base64Data = b64,
            parentAttachmentId = latestImageMessage.parentImageAttachmentId,
            editLineage = contextState.imageEditLineage,
            sourceRole = if (latestImageMessage.fromUser) "user" else "assistant"
        )

        val lower = userPrompt.trim().lowercase()
        val likelyEdit = imageEditCuePatterns.any { lower.contains(it) }
        return if (likelyEdit) {
            null to payload
        } else {
            // Still pass candidateContextImage when prior photo exists so the orchestrator can inspect or edit if needed
            null to payload
        }
    }

    fun resolveRecentContextImages(
        userPrompt: String,
        messages: List<ChatMessage>,
        explicitEditTarget: ReferenceImageTarget?,
        contextState: ContextStatePayload,
        maxImages: Int = 4
    ): List<ReferenceImagePayload> {
        val lower = userPrompt.trim().lowercase()
        val wantsContextImages = explicitEditTarget != null ||
            contextImageCuePatterns.any { lower.contains(it) }
        if (!wantsContextImages) return emptyList()

        val collected = mutableListOf<ReferenceImagePayload>()
        val seenIds = mutableSetOf<String>()
        if (explicitEditTarget != null) seenIds += explicitEditTarget.attachmentId

        for (msg in messages.asReversed()) {
            val paths = msg.allImagePaths()
            if (paths.isEmpty()) continue
            val ids = msg.attachmentIds.ifEmpty { listOfNotNull(msg.attachmentId) }
            for (idx in paths.indices.reversed()) {
                if (collected.size >= maxImages) break
                val path = paths[idx]
                val file = File(path)
                if (!file.isFile) continue
                val id = ids.getOrNull(idx)?.takeIf { it.isNotBlank() } ?: "local_img_${msg.id}_$idx"
                if (!seenIds.add(id)) continue
                val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                collected += ReferenceImagePayload(
                    attachmentId = id,
                    mimeType = if (path.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg",
                    base64Data = b64,
                    parentAttachmentId = msg.parentImageAttachmentId,
                    editLineage = contextState.imageEditLineage,
                    sourceRole = if (msg.fromUser) "user" else "assistant"
                )
            }
            if (collected.size >= maxImages) break
        }
        return collected.asReversed()
    }

    fun updateSnapshotAfterResponse(
        previous: ConversationContextSnapshot?,
        messages: List<ChatMessage>,
        response: OrchestrateResponse
    ): ConversationContextSnapshot {
        val allAttachmentIds = (
            previous?.knownAttachmentIds.orEmpty() +
                messages.flatMap { it.allAttachmentIds() } +
                response.generatedImages.map { it.attachmentId } +
                response.generatedFiles.map { it.attachmentId }
            ).filter { it.isNotBlank() }.distinct()

        val newGeneratedIds = response.generatedImages.map { it.attachmentId }
        val lastGenId = newGeneratedIds.lastOrNull()
            ?: previous?.lastGeneratedImageId
            ?: messages.asReversed().firstOrNull { !it.fromUser && it.allImagePaths().isNotEmpty() }
                ?.let { it.attachmentId ?: "local_img_${it.id}" }

        val lastUserImgId = messages.asReversed().firstOrNull { it.fromUser && it.allImagePaths().isNotEmpty() }
            ?.let { it.attachmentId ?: it.attachmentIds.lastOrNull() ?: "local_img_${it.id}" }
            ?: previous?.lastUserImageId

        val updatedLineage = (previous?.imageEditLineage.orEmpty() + newGeneratedIds).distinct()

        val newTaskResults = response.tasksExecuted.mapNotNull { task ->
            val summary = task.summary?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TaskResultSummary(
                taskId = task.taskId,
                role = task.role,
                outputAttachmentIds = task.outputAttachmentIds,
                summary = summary
            )
        }

        val pending = resolvePendingQuestion(messages, previous, response.pendingQuestionPrompt)

        return ConversationContextSnapshot(
            pendingQuestionPrompt = pending?.first,
            pendingQuestionMessageId = pending?.second,
            activeReferenceImageId = response.activeReferenceImageId ?: lastGenId ?: lastUserImgId,
            lastGeneratedImageId = lastGenId,
            lastUserImageId = lastUserImgId,
            imageEditLineage = updatedLineage,
            knownAttachmentIds = allAttachmentIds,
            recentTaskResults = (previous?.recentTaskResults.orEmpty() + newTaskResults).takeLast(16)
        )
    }

    private fun resolvePendingQuestion(
        messages: List<ChatMessage>,
        snapshot: ConversationContextSnapshot?,
        serverPendingPrompt: String? = null
    ): Pair<String, Long>? {
        if (!serverPendingPrompt.isNullOrBlank()) {
            val latestAssistant = messages.lastOrNull { !it.fromUser }
            return serverPendingPrompt to (latestAssistant?.id ?: 0L)
        }
        val lastTwo = messages.takeLast(2)
        val lastAssistant = lastTwo.lastOrNull { !it.fromUser }
        if (lastAssistant != null) {
            val lower = lastAssistant.text.lowercase()
            if (pendingPhotoPromptCues.any { lower.contains(it) }) {
                val precedingUser = messages.dropLastWhile { it.id >= lastAssistant.id }.lastOrNull { it.fromUser }
                val combinedPrompt = precedingUser?.text?.takeIf { it.isNotBlank() } ?: lastAssistant.text
                return combinedPrompt to lastAssistant.id
            }
        }
        if (snapshot?.pendingQuestionPrompt != null && snapshot.pendingQuestionMessageId != null) {
            // Keep pending question if user hasn't yet sent a resolving photo/file after it
            val answeredAfter = messages.any {
                it.id > snapshot.pendingQuestionMessageId &&
                    it.fromUser &&
                    (it.allImagePaths().isNotEmpty() || it.documentAttachments.isNotEmpty())
            }
            if (!answeredAfter) {
                return snapshot.pendingQuestionPrompt to snapshot.pendingQuestionMessageId
            }
        }
        return null
    }

    companion object {
        private const val MAX_HISTORY_MESSAGES = 24
    }
}

data class ReferenceImageTarget(
    val attachmentId: String,
    val localPath: String,
    val mimeType: String = "image/jpeg",
    val parentAttachmentId: String? = null,
    val label: String? = null
)

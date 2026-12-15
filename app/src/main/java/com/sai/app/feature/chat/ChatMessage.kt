package com.sai.app.feature.chat

import com.sai.app.ai.orchestrator.TaskResultSummary
import com.sai.app.ai.orchestrator.WebSourceMeta
import kotlinx.serialization.Serializable

@Serializable
data class ChatFileAttachment(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val localPath: String? = null,
    val downloadUrl: String? = null,
    val archiveEntriesCount: Int? = null,
    val previewSummary: String? = null,
    val isGenerated: Boolean = false
)

@Serializable
data class ConversationContextSnapshot(
    val pendingQuestionPrompt: String? = null,
    val pendingQuestionMessageId: Long? = null,
    val activeReferenceImageId: String? = null,
    val lastGeneratedImageId: String? = null,
    val lastUserImageId: String? = null,
    val imageEditLineage: List<String> = emptyList(),
    val knownAttachmentIds: List<String> = emptyList(),
    val recentTaskResults: List<TaskResultSummary> = emptyList()
)

@Serializable
data class ChatMessage(
    val id: Long,
    val text: String,
    val fromUser: Boolean,
    val imagePath: String? = null,
    val imagePaths: List<String> = emptyList(),
    val visionSummary: String? = null,
    val intentTag: String? = null,
    val generatedImagePrompt: String? = null,
    val attachmentId: String? = null,
    val attachmentIds: List<String> = emptyList(),
    val documentAttachments: List<ChatFileAttachment> = emptyList(),
    val generatedFiles: List<ChatFileAttachment> = emptyList(),
    val referenceImageId: String? = null,
    val parentImageAttachmentId: String? = null,
    val taskSummaries: List<String> = emptyList(),
    val webSources: List<WebSourceMeta> = emptyList()
) {
    fun allImagePaths(): List<String> =
        (listOfNotNull(imagePath) + imagePaths).filter { it.isNotBlank() }.distinct()

    fun allAttachmentIds(): List<String> =
        (listOfNotNull(attachmentId) + attachmentIds + documentAttachments.map { it.id } + generatedFiles.map { it.id })
            .filter { it.isNotBlank() }
            .distinct()
}

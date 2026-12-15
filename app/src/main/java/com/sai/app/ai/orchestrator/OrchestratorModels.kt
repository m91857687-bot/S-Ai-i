package com.sai.app.ai.orchestrator

import kotlinx.serialization.Serializable

/**
 * Internal specialist roles orchestrated server-side by GLM-4.7-Flash.
 * These are protocol-level descriptors only and must never be surfaced in user-facing UI.
 */
@Serializable
enum class SpecialistRole {
    ORCHESTRATOR,       // GLM-4.7-Flash
    CHAT_WRITING_CODE,  // GPT-OSS-20B
    VISION,             // Llama 4 Scout 17B 16E
    DOCUMENT_OCR,       // Gemma 4 26B A4B
    IMAGE_GEN_EDIT,     // FLUX.2 Klein 4B / Pro Edit
    SPEECH_TO_TEXT,     // Whisper Large V3 Turbo
    WEB_SEARCH          // Live Web Search & Fetch
}

@Serializable
enum class TaskExecutionMode {
    SEQUENTIAL,
    PARALLEL
}

@Serializable
enum class OrchestratorTaskStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    FAILED
}

@Serializable
data class OrchestratorTaskRecord(
    val taskId: String,
    val role: SpecialistRole,
    val executionMode: TaskExecutionMode = TaskExecutionMode.SEQUENTIAL,
    val status: OrchestratorTaskStatus = OrchestratorTaskStatus.COMPLETED,
    val dependsOnTaskIds: List<String> = emptyList(),
    val inputAttachmentIds: List<String> = emptyList(),
    val outputAttachmentIds: List<String> = emptyList(),
    val summary: String? = null
)

@Serializable
enum class AttachmentKind {
    IMAGE,
    DOCUMENT,
    ARCHIVE,
    AUDIO
}

@Serializable
data class OutgoingAttachmentPayload(
    val attachmentId: String,
    val kind: AttachmentKind,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String? = null,
    val base64Data: String? = null,
    val parentAttachmentId: String? = null,
    val localPreviewSummary: String? = null
)

@Serializable
data class ReferenceImagePayload(
    val attachmentId: String,
    val mimeType: String,
    val base64Data: String? = null,
    val parentAttachmentId: String? = null,
    val editLineage: List<String> = emptyList(),
    val sourceRole: String? = null
)

@Serializable
data class OrchestratorHistoryMessage(
    val messageId: Long,
    val role: String,
    val content: String,
    val attachmentIds: List<String> = emptyList(),
    val referenceImageId: String? = null,
    val visionSummary: String? = null
)

@Serializable
data class TaskResultSummary(
    val taskId: String,
    val role: SpecialistRole,
    val outputAttachmentIds: List<String> = emptyList(),
    val summary: String
)

@Serializable
data class ContextStatePayload(
    val conversationId: String,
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
data class OrchestrateRequest(
    val requestId: String,
    val conversationId: String,
    val userMessage: String,
    val attachments: List<OutgoingAttachmentPayload> = emptyList(),
    val explicitReferenceImage: ReferenceImagePayload? = null,
    val candidateContextImage: ReferenceImagePayload? = null,
    val recentContextImages: List<ReferenceImagePayload> = emptyList(),
    val forceImageMode: Boolean = false,
    val forceWebSearch: Boolean = false,
    val context: ContextStatePayload,
    val history: List<OrchestratorHistoryMessage> = emptyList()
)

@Serializable
data class GeneratedImageArtifact(
    val attachmentId: String,
    val mimeType: String = "image/png",
    val base64Data: String? = null,
    val downloadUrl: String? = null,
    val revisedPrompt: String? = null,
    val parentAttachmentId: String? = null
)

@Serializable
data class GeneratedFileArtifact(
    val attachmentId: String,
    val fileName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long = 0L,
    val base64Data: String? = null,
    val downloadUrl: String? = null,
    val archiveEntriesCount: Int? = null
)

@Serializable
data class ResolvedAttachmentMeta(
    val attachmentId: String,
    val kind: AttachmentKind,
    val summary: String? = null
)

@Serializable
data class WebSourceMeta(
    val title: String,
    val url: String,
    val snippet: String? = null
)

@Serializable
data class OrchestrateResponse(
    val success: Boolean = false,
    val requestId: String? = null,
    val replyText: String? = null,
    val tasksExecuted: List<OrchestratorTaskRecord> = emptyList(),
    val generatedImages: List<GeneratedImageArtifact> = emptyList(),
    val generatedFiles: List<GeneratedFileArtifact> = emptyList(),
    val resolvedAttachments: List<ResolvedAttachmentMeta> = emptyList(),
    val webSources: List<WebSourceMeta> = emptyList(),
    val pendingQuestionPrompt: String? = null,
    val activeReferenceImageId: String? = null,
    val error: String? = null
)

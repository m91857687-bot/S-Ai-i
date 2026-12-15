package com.sai.app.ai.orchestrator

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

enum class TaskExecutionPhase {
    PREPARING_MEDIA_AND_FILES,
    PREPARING_FILES,
    PREPARING_IMAGES,
    EDITING_IMAGE,
    CREATING_IMAGE,
    ANALYZING_FILES,
    ANALYZING_IMAGES,
    SEARCHING_WEB,
    THINKING,
    PREPARING_RESULTS,
    COMPLETED
}

data class TaskPipelineProgress(
    val phaseLabel: String,
    val completedSteps: Int,
    val totalSteps: Int,
    val phase: TaskExecutionPhase = TaskExecutionPhase.THINKING
)

data class LocalAttachmentInput(
    val attachmentId: String,
    val kind: AttachmentKind,
    val file: File,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String? = null,
    val parentAttachmentId: String? = null,
    val localPreviewSummary: String? = null
)

data class MaterializedImageResult(
    val attachmentId: String,
    val localFile: File,
    val mimeType: String,
    val revisedPrompt: String?,
    val parentAttachmentId: String?
)

data class MaterializedFileResult(
    val attachmentId: String,
    val fileName: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val localFile: File,
    val downloadUrl: String?,
    val archiveEntriesCount: Int?
)

data class OrchestratedExecutionResult(
    val response: OrchestrateResponse,
    val images: List<MaterializedImageResult>,
    val files: List<MaterializedFileResult>
)

/**
 * Coordinates sequential and parallel client-side task execution around the unified Orchestrator:
 * 1) Parallel encoding/preparation of attached images & documents
 * 2) Sequential invocation of the Backend GLM-4.7-Flash Orchestrator
 * 3) Parallel materialization/download of generated images & File Engine output documents/ZIPs
 */
class TaskDagRunner(
    private val orchestratorGateway: OrchestratorGateway,
    private val mediaDirProvider: () -> File,
    private val filesDirProvider: () -> File
) {

    suspend fun execute(
        requestId: String,
        conversationId: String,
        userMessage: String,
        attachments: List<LocalAttachmentInput>,
        explicitReferenceImage: ReferenceImagePayload?,
        candidateContextImage: ReferenceImagePayload?,
        recentContextImages: List<ReferenceImagePayload> = emptyList(),
        forceImageMode: Boolean,
        forceWebSearch: Boolean = false,
        contextState: ContextStatePayload,
        history: List<OrchestratorHistoryMessage>,
        onProgress: (TaskPipelineProgress) -> Unit
    ): OrchestratedExecutionResult = coroutineScope {
        val hasMediaInputs = attachments.any { it.kind == AttachmentKind.IMAGE }
        val hasDocInputs = attachments.any { it.kind == AttachmentKind.DOCUMENT || it.kind == AttachmentKind.ARCHIVE }

        // Step 1: Prepare & encode outgoing attachments in parallel
        val encodedAttachments: List<OutgoingAttachmentPayload> = if (attachments.isNotEmpty()) {
            onProgress(
                TaskPipelineProgress(
                    phaseLabel = when {
                        hasMediaInputs && hasDocInputs -> "جارٍ تجهيز الصور والملفات…"
                        hasDocInputs -> "جارٍ تجهيز الملفات…"
                        else -> "جارٍ تجهيز الصور…"
                    },
                    completedSteps = 0,
                    totalSteps = 3,
                    phase = when {
                        hasMediaInputs && hasDocInputs -> TaskExecutionPhase.PREPARING_MEDIA_AND_FILES
                        hasDocInputs -> TaskExecutionPhase.PREPARING_FILES
                        else -> TaskExecutionPhase.PREPARING_IMAGES
                    }
                )
            )
            withContext(Dispatchers.IO) {
                attachments.map { input ->
                    async {
                        val b64 = Base64.encodeToString(input.file.readBytes(), Base64.NO_WRAP)
                        OutgoingAttachmentPayload(
                            attachmentId = input.attachmentId,
                            kind = input.kind,
                            fileName = input.fileName,
                            mimeType = input.mimeType,
                            sizeBytes = input.sizeBytes,
                            sha256 = input.sha256,
                            base64Data = b64,
                            parentAttachmentId = input.parentAttachmentId,
                            localPreviewSummary = input.localPreviewSummary
                        )
                    }
                }.awaitAll()
            }
        } else {
            emptyList()
        }

        // Step 2: Dispatch to unified Backend Orchestrator (sequential dependency on attachment encoding)
        onProgress(
            TaskPipelineProgress(
                phaseLabel = when {
                    explicitReferenceImage != null -> "جارٍ تعديل الصورة عبر S Ai…"
                    forceImageMode -> "جارٍ إنشاء الصورة عبر S Ai…"
                    forceWebSearch -> "جارٍ البحث في الويب عبر S Ai…"
                    hasDocInputs -> "جارٍ تحليل الملفات واستخراج النصوص…"
                    hasMediaInputs -> "جارٍ تحليل الصور وفهم السياق…"
                    else -> "S Ai يفكر…"
                },
                completedSteps = 1,
                totalSteps = 3,
                phase = when {
                    explicitReferenceImage != null -> TaskExecutionPhase.EDITING_IMAGE
                    forceImageMode -> TaskExecutionPhase.CREATING_IMAGE
                    forceWebSearch -> TaskExecutionPhase.SEARCHING_WEB
                    hasDocInputs -> TaskExecutionPhase.ANALYZING_FILES
                    hasMediaInputs -> TaskExecutionPhase.ANALYZING_IMAGES
                    else -> TaskExecutionPhase.THINKING
                }
            )
        )

        val request = OrchestrateRequest(
            requestId = requestId,
            conversationId = conversationId,
            userMessage = userMessage,
            attachments = encodedAttachments,
            explicitReferenceImage = explicitReferenceImage,
            candidateContextImage = candidateContextImage,
            recentContextImages = recentContextImages,
            forceImageMode = forceImageMode,
            forceWebSearch = forceWebSearch,
            context = contextState,
            history = history
        )

        val response = orchestratorGateway.orchestrate(request)

        // Step 3: Materialize all generated images & documents in parallel
        onProgress(
            TaskPipelineProgress(
                phaseLabel = "جارٍ تجهيز النتائج…",
                completedSteps = 2,
                totalSteps = 3,
                phase = TaskExecutionPhase.PREPARING_RESULTS
            )
        )

        val mediaDir = mediaDirProvider().apply { mkdirs() }
        val filesDir = filesDirProvider().apply { mkdirs() }

        val imageDeferreds = response.generatedImages.mapIndexed { idx, img ->
            async(Dispatchers.IO) {
                val bytes = decodeOrDownload(img.base64Data, img.downloadUrl)
                val ext = if (img.mimeType.contains("png", ignoreCase = true)) "png" else "jpg"
                val outFile = File(mediaDir, "sai_gen_${System.currentTimeMillis()}_$idx.$ext")
                outFile.writeBytes(bytes)
                MaterializedImageResult(
                    attachmentId = img.attachmentId,
                    localFile = outFile,
                    mimeType = img.mimeType,
                    revisedPrompt = img.revisedPrompt,
                    parentAttachmentId = img.parentAttachmentId
                )
            }
        }

        val fileDeferreds = response.generatedFiles.mapIndexed { idx, artifact ->
            async(Dispatchers.IO) {
                val bytes = decodeOrDownload(artifact.base64Data, artifact.downloadUrl)
                val safeName = artifact.fileName.replace(Regex("[/\\\\\\r\\n\\t\\u0000]"), "_")
                    .ifBlank { "sai_output_$idx.${artifact.extension.ifBlank { "txt" }}" }
                val outFile = File(filesDir, "${artifact.attachmentId}_$safeName")
                outFile.writeBytes(bytes)
                MaterializedFileResult(
                    attachmentId = artifact.attachmentId,
                    fileName = safeName,
                    mimeType = artifact.mimeType,
                    extension = artifact.extension,
                    sizeBytes = outFile.length(),
                    localFile = outFile,
                    downloadUrl = artifact.downloadUrl,
                    archiveEntriesCount = artifact.archiveEntriesCount
                )
            }
        }

        val materializedImages = imageDeferreds.awaitAll()
        val materializedFiles = fileDeferreds.awaitAll()

        onProgress(
            TaskPipelineProgress(
                phaseLabel = "اكتمل التنفيذ",
                completedSteps = 3,
                totalSteps = 3,
                phase = TaskExecutionPhase.COMPLETED
            )
        )

        OrchestratedExecutionResult(
            response = response,
            images = materializedImages,
            files = materializedFiles
        )
    }

    private suspend fun decodeOrDownload(base64Data: String?, downloadUrl: String?): ByteArray {
        val rawB64 = base64Data?.substringAfter("base64,", base64Data)?.trim()
        if (!rawB64.isNullOrBlank()) {
            val decoded = android.util.Base64.decode(rawB64, android.util.Base64.DEFAULT)
            if (decoded.isNotEmpty()) return decoded
        }
        val url = downloadUrl?.trim()
        if (!url.isNullOrBlank()) {
            return orchestratorGateway.downloadArtifact(url)
        }
        throw OrchestratorException("المرفق الناتج من الخادم لا يحتوي على بيانات صالحة.")
    }
}

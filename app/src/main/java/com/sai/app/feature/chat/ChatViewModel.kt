package com.sai.app.feature.chat

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sai.app.R
import com.sai.app.ai.files.CloudflareFileEngineClient
import com.sai.app.ai.files.FileEngineGateway
import com.sai.app.ai.orchestrator.AttachmentKind
import com.sai.app.ai.orchestrator.CloudflareOrchestratorClient
import com.sai.app.ai.orchestrator.ConversationContextManager
import com.sai.app.ai.orchestrator.LocalAttachmentInput
import com.sai.app.ai.orchestrator.OrchestratorException
import com.sai.app.ai.orchestrator.OrchestratorGateway
import com.sai.app.ai.orchestrator.OrchestratorNotConfiguredException
import com.sai.app.ai.orchestrator.ReferenceImageTarget
import com.sai.app.ai.orchestrator.TaskDagRunner
import com.sai.app.ai.orchestrator.TaskExecutionPhase
import com.sai.app.ai.speech.CloudflareWhisperClient
import com.sai.app.ai.speech.SpeechTranscriptionGateway
import com.sai.app.data.local.ChatHistoryStore
import com.sai.app.data.local.ChatLocalStore
import com.sai.app.data.local.SavedConversation
import com.sai.app.feature.files.DocumentInputPreparer
import com.sai.app.feature.image.ImageInputPreparer
import com.sai.app.feature.voice.VoiceRecorderController
import com.sai.app.feature.voice.VoiceRecordingStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

enum class AttachmentStage {
    PREPARING,
    READY,
    FAILED
}

data class ComposerAttachment(
    val id: String,
    val uri: Uri,
    val kind: AttachmentKind = AttachmentKind.IMAGE,
    val stage: AttachmentStage = AttachmentStage.PREPARING,
    val progress: Float = 0.08f,
    val prepared: ImageInputPreparer.PreparedImage? = null,
    val preparedDocument: DocumentInputPreparer.PreparedDocument? = null,
    val previewBitmap: Bitmap? = null,
    val errorMessage: String? = null
) {
    val summaryLabel: String
        get() = when {
            prepared != null ->
                "${prepared.width}×${prepared.height} • ${(prepared.sizeBytes / 1024).coerceAtLeast(1)} KB"
            preparedDocument != null -> {
                val kb = (preparedDocument.sizeBytes / 1024).coerceAtLeast(1)
                val badge = preparedDocument.type.displayBadge
                if (preparedDocument.type.isArchive && preparedDocument.archiveEntries.isNotEmpty()) {
                    "$badge • ${preparedDocument.archiveEntries.size}× • $kb KB"
                } else {
                    "$badge • $kb KB"
                }
            }
            else -> ""
        }

    val displayName: String
        get() = preparedDocument?.fileName ?: ""
}

data class PendingTranscriptEvent(
    val id: String = UUID.randomUUID().toString(),
    val text: String
)

data class ChatUiState(
    val activeConversationId: String = UUID.randomUUID().toString(),
    val messages: List<ChatMessage> = emptyList(),
    val savedConversations: List<SavedConversation> = emptyList(),
    val attachments: List<ComposerAttachment> = emptyList(),
    val activeReferenceImage: ReferenceImageTarget? = null,
    val isGenerating: Boolean = false,
    val generationStatusLabel: String? = null,
    @StringRes val generationStatusResId: Int? = null,
    val errorMessage: String? = null,
    @StringRes val errorMessageResId: Int? = null,
    val canRetry: Boolean = false,
    val activeModelName: String = "S AI",
    val isOrchestratorConfigured: Boolean = false,
    val isWhisperConfigured: Boolean = false,
    val voiceStage: VoiceRecordingStage = VoiceRecordingStage.IDLE,
    val voiceElapsedSeconds: Int = 0,
    val pendingTranscript: PendingTranscriptEvent? = null
) {
    val hasPendingOrFailedAttachments: Boolean
        get() = attachments.any { it.stage != AttachmentStage.READY }
    val readyImageAttachments: List<ComposerAttachment>
        get() = attachments.filter {
            it.kind == AttachmentKind.IMAGE && it.stage == AttachmentStage.READY && it.prepared != null
        }
    val readyDocumentAttachments: List<ComposerAttachment>
        get() = attachments.filter {
            (it.kind == AttachmentKind.DOCUMENT || it.kind == AttachmentKind.ARCHIVE) &&
                it.stage == AttachmentStage.READY &&
                it.preparedDocument != null
        }
    val hasReadyAttachments: Boolean
        get() = readyImageAttachments.isNotEmpty() || readyDocumentAttachments.isNotEmpty()
}

class ChatViewModel(
    application: Application,
    private val orchestratorGateway: OrchestratorGateway,
    private val store: ChatHistoryStore,
    private val speechGateway: SpeechTranscriptionGateway = CloudflareWhisperClient(),
    @Suppress("unused")
    private val fileEngineGateway: FileEngineGateway = CloudflareFileEngineClient(),
    private val contextManager: ConversationContextManager = ConversationContextManager()
) : AndroidViewModel(application) {

    @Suppress("unused")
    constructor(application: Application) : this(
        application = application,
        orchestratorGateway = CloudflareOrchestratorClient(),
        store = ChatLocalStore(application),
        speechGateway = CloudflareWhisperClient(),
        fileEngineGateway = CloudflareFileEngineClient(),
        contextManager = ConversationContextManager()
    )

    private val _uiState = MutableStateFlow(
        ChatUiState(
            isOrchestratorConfigured = orchestratorGateway.isConfigured(),
            isWhisperConfigured = speechGateway.isConfigured()
        )
    )
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private var activeContextSnapshot: ConversationContextSnapshot? = null
    private var activeRequestJob: Job? = null
    private var voiceTimerJob: Job? = null
    private var voiceTranscribeJob: Job? = null
    private val attachmentJobs = mutableMapOf<String, Job>()

    private val voiceRecorder by lazy { VoiceRecorderController(getApplication()) }

    private val taskRunner = TaskDagRunner(
        orchestratorGateway = orchestratorGateway,
        mediaDirProvider = { File(getApplication<Application>().filesDir, "sai_media") },
        filesDirProvider = { File(getApplication<Application>().filesDir, "sai_files") }
    )

    init {
        val initialConversationId = _uiState.value.activeConversationId
        viewModelScope.launch {
            val savedId = store.activeConversationId.catch { emit(null) }.first()
            val saved = store.messages.catch { emit(emptyList()) }.first()
            val allSaved = store.conversations.catch { emit(emptyList()) }.first()
            val activeSaved = allSaved.firstOrNull { it.id == savedId } ?: allSaved.firstOrNull()
            if (activeContextSnapshot == null) {
                activeContextSnapshot = activeSaved?.contextSnapshot
            }

            if (_uiState.value.messages.isEmpty() && _uiState.value.activeConversationId == initialConversationId) {
                if (saved.isNotEmpty()) {
                    _messages.value = saved
                }
                _uiState.update { state ->
                    state.copy(
                        activeConversationId = savedId ?: state.activeConversationId,
                        messages = if (saved.isNotEmpty()) saved else state.messages,
                        savedConversations = allSaved,
                        canRetry = saved.lastOrNull()?.fromUser == true
                    )
                }
            }
        }

        viewModelScope.launch {
            store.conversations
                .catch { emit(emptyList()) }
                .collect { list ->
                    _uiState.update { it.copy(savedConversations = list) }
                }
        }
    }

    fun addAttachments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingUris = _uiState.value.attachments
            .filter { it.stage != AttachmentStage.FAILED }
            .map { it.uri }
            .toSet()

        val remainingSlots = (MAX_ATTACHMENTS - _uiState.value.attachments.size).coerceAtLeast(0)
        val newItems = uris
            .distinct()
            .filterNot { it in existingUris }
            .take(remainingSlots)
            .map { uri ->
                ComposerAttachment(
                    id = "img_${UUID.randomUUID()}",
                    uri = uri,
                    kind = AttachmentKind.IMAGE,
                    stage = AttachmentStage.PREPARING,
                    progress = 0.08f
                )
            }

        if (newItems.isEmpty()) return
        _uiState.update { it.copy(attachments = it.attachments + newItems, errorMessage = null, errorMessageResId = null) }
        newItems.forEach { prepareImageAttachment(it.id, it.uri) }
    }

    fun addDocumentAttachments(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingUris = _uiState.value.attachments
            .filter { it.stage != AttachmentStage.FAILED }
            .map { it.uri }
            .toSet()

        val remainingSlots = (MAX_ATTACHMENTS - _uiState.value.attachments.size).coerceAtLeast(0)
        val newItems = uris
            .distinct()
            .filterNot { it in existingUris }
            .take(remainingSlots)
            .map { uri ->
                ComposerAttachment(
                    id = "doc_${UUID.randomUUID()}",
                    uri = uri,
                    kind = AttachmentKind.DOCUMENT,
                    stage = AttachmentStage.PREPARING,
                    progress = 0.10f
                )
            }

        if (newItems.isEmpty()) return
        _uiState.update { it.copy(attachments = it.attachments + newItems, errorMessage = null, errorMessageResId = null) }
        newItems.forEach { prepareDocumentAttachment(it.id, it.uri) }
    }

    fun retryAttachment(attachmentId: String) {
        val item = _uiState.value.attachments.firstOrNull { it.id == attachmentId } ?: return
        if (item.stage == AttachmentStage.PREPARING) return
        _uiState.update { state ->
            state.copy(
                attachments = state.attachments.map {
                    if (it.id == attachmentId) {
                        it.copy(stage = AttachmentStage.PREPARING, progress = 0.08f, errorMessage = null)
                    } else it
                }
            )
        }
        when (item.kind) {
            AttachmentKind.IMAGE -> prepareImageAttachment(item.id, item.uri)
            AttachmentKind.DOCUMENT,
            AttachmentKind.ARCHIVE -> prepareDocumentAttachment(item.id, item.uri)
            AttachmentKind.AUDIO -> Unit
        }
    }

    fun removeAttachment(attachmentId: String) {
        attachmentJobs.remove(attachmentId)?.cancel()
        _uiState.update { state ->
            state.copy(attachments = state.attachments.filterNot { it.id == attachmentId })
        }
    }

    fun clearAllAttachments() {
        attachmentJobs.values.forEach { it.cancel() }
        attachmentJobs.clear()
        _uiState.update { it.copy(attachments = emptyList()) }
    }

    private fun prepareImageAttachment(attachmentId: String, uri: Uri) {
        attachmentJobs.remove(attachmentId)?.cancel()
        attachmentJobs[attachmentId] = viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val (prepared, thumb) = withContext(Dispatchers.IO) {
                    val preparedImg = ImageInputPreparer(context).prepare(uri) { progress ->
                        _uiState.update { state ->
                            state.copy(
                                attachments = state.attachments.map {
                                    if (it.id == attachmentId) it.copy(progress = progress) else it
                                }
                            )
                        }
                    }
                    val bitmap = BitmapFactory.decodeFile(preparedImg.file.absolutePath)
                    preparedImg to bitmap
                }
                _uiState.update { state ->
                    state.copy(
                        attachments = state.attachments.map {
                            if (it.id == attachmentId) {
                                it.copy(
                                    stage = AttachmentStage.READY,
                                    progress = 1.0f,
                                    prepared = prepared,
                                    previewBitmap = thumb,
                                    errorMessage = null
                                )
                            } else it
                        }
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        attachments = state.attachments.map {
                            if (it.id == attachmentId) {
                                it.copy(
                                    stage = AttachmentStage.FAILED,
                                    progress = 0f,
                                    errorMessage = t.message ?: getApplication<Application>().getString(R.string.error_prepare_image)
                                )
                            } else it
                        }
                    )
                }
            } finally {
                attachmentJobs.remove(attachmentId)
            }
        }
    }

    private fun prepareDocumentAttachment(attachmentId: String, uri: Uri) {
        attachmentJobs.remove(attachmentId)?.cancel()
        attachmentJobs[attachmentId] = viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val prepared = withContext(Dispatchers.IO) {
                    DocumentInputPreparer(context).prepare(uri) { progress ->
                        _uiState.update { state ->
                            state.copy(
                                attachments = state.attachments.map {
                                    if (it.id == attachmentId) it.copy(progress = progress) else it
                                }
                            )
                        }
                    }
                }
                val kind = if (prepared.type.isArchive) AttachmentKind.ARCHIVE else AttachmentKind.DOCUMENT
                _uiState.update { state ->
                    state.copy(
                        attachments = state.attachments.map {
                            if (it.id == attachmentId) {
                                it.copy(
                                    kind = kind,
                                    stage = AttachmentStage.READY,
                                    progress = 1.0f,
                                    preparedDocument = prepared,
                                    errorMessage = null
                                )
                            } else it
                        }
                    )
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _uiState.update { state ->
                    state.copy(
                        attachments = state.attachments.map {
                            if (it.id == attachmentId) {
                                it.copy(
                                    stage = AttachmentStage.FAILED,
                                    progress = 0f,
                                    errorMessage = t.message ?: getApplication<Application>().getString(R.string.error_prepare_file)
                                )
                            } else it
                        }
                    )
                }
            } finally {
                attachmentJobs.remove(attachmentId)
            }
        }
    }

    fun selectImageForEdit(
        localPath: String,
        attachmentId: String? = null,
        parentAttachmentId: String? = null,
        label: String? = null
    ) {
        val resolvedId = attachmentId?.takeIf { it.isNotBlank() } ?: "ref_${UUID.randomUUID()}"
        _uiState.update {
            it.copy(
                activeReferenceImage = ReferenceImageTarget(
                    attachmentId = resolvedId,
                    localPath = localPath,
                    mimeType = "image/jpeg",
                    parentAttachmentId = parentAttachmentId,
                    label = label
                ),
                errorMessage = null,
                errorMessageResId = null
            )
        }
    }

    fun clearActiveReferenceImage() {
        _uiState.update { it.copy(activeReferenceImage = null) }
    }

    fun startVoiceRecording() {
        if (_uiState.value.isGenerating || _uiState.value.voiceStage != VoiceRecordingStage.IDLE) return
        try {
            voiceRecorder.startRecording()
            voiceTimerJob?.cancel()
            _uiState.update {
                it.copy(
                    voiceStage = VoiceRecordingStage.RECORDING,
                    voiceElapsedSeconds = 0,
                    errorMessage = null,
                    errorMessageResId = null
                )
            }
            voiceTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(1_000L)
                    _uiState.update { state ->
                        if (state.voiceStage == VoiceRecordingStage.RECORDING) {
                            state.copy(voiceElapsedSeconds = state.voiceElapsedSeconds + 1)
                        } else state
                    }
                }
            }
        } catch (t: Throwable) {
            _uiState.update {
                it.copy(
                    voiceStage = VoiceRecordingStage.IDLE,
                    voiceElapsedSeconds = 0,
                    errorMessage = t.message,
                    errorMessageResId = if (t.message.isNullOrBlank()) R.string.error_voice_start else null
                )
            }
        }
    }

    fun stopAndTranscribeVoice(languageHint: String? = null) {
        if (_uiState.value.voiceStage != VoiceRecordingStage.RECORDING) return
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        val audioFile = voiceRecorder.stopRecording()
        if (audioFile == null) {
            _uiState.update {
                it.copy(
                    voiceStage = VoiceRecordingStage.IDLE,
                    voiceElapsedSeconds = 0,
                    errorMessage = null,
                    errorMessageResId = R.string.error_voice_empty
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                voiceStage = VoiceRecordingStage.TRANSCRIBING,
                errorMessage = null,
                errorMessageResId = null
            )
        }
        val normalizedHint = languageHint
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("system", ignoreCase = true) }
            ?.substringBefore('-')
            ?.lowercase()
            ?: Locale.getDefault().language.takeIf { it.isNotBlank() }?.substringBefore('-')?.lowercase()

        voiceTranscribeJob?.cancel()
        voiceTranscribeJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    speechGateway.transcribe(audioFile, "audio/mp4", normalizedHint)
                }
                // Place transcript in the input composer ONLY; never auto-send without user review.
                _uiState.update {
                    it.copy(
                        voiceStage = VoiceRecordingStage.IDLE,
                        voiceElapsedSeconds = 0,
                        pendingTranscript = PendingTranscriptEvent(text = result.text)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OrchestratorException) {
                _uiState.update {
                    it.copy(
                        voiceStage = VoiceRecordingStage.IDLE,
                        voiceElapsedSeconds = 0,
                        errorMessage = e.userMessage,
                        errorMessageResId = null
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        voiceStage = VoiceRecordingStage.IDLE,
                        voiceElapsedSeconds = 0,
                        errorMessage = t.message,
                        errorMessageResId = if (t.message.isNullOrBlank()) R.string.error_voice_transcribe else null
                    )
                }
            } finally {
                runCatching { audioFile.delete() }
            }
        }
    }

    fun cancelVoiceRecording() {
        voiceTimerJob?.cancel()
        voiceTimerJob = null
        voiceTranscribeJob?.cancel()
        voiceTranscribeJob = null
        voiceRecorder.stopAndDiscard()
        _uiState.update {
            it.copy(
                voiceStage = VoiceRecordingStage.IDLE,
                voiceElapsedSeconds = 0
            )
        }
    }

    fun consumeTranscriptEvent() {
        _uiState.update { it.copy(pendingTranscript = null) }
    }

    fun onVoicePermissionDenied() {
        _uiState.update {
            it.copy(
                errorMessage = null,
                errorMessageResId = R.string.chat_voice_permission_denied
            )
        }
    }

    fun send(text: String) {
        sendSmart(text = text, forceCreateImageMode = false)
    }

    fun requestCodeModification(language: String, code: String, instruction: String) {
        val cleanInstruction = instruction.trim()
        if (cleanInstruction.isEmpty() || _uiState.value.isGenerating) return
        val langTag = language.trim()
        val prompt = buildString {
            append(cleanInstruction)
            append("\n\n```")
            if (langTag.isNotEmpty()) append(langTag)
            append('\n')
            append(code.trimEnd())
            append("\n```")
        }
        sendSmart(text = prompt, forceCreateImageMode = false)
    }

    fun sendWithImage(prompt: String, preparedImage: ImageInputPreparer.PreparedImage) {
        if (_uiState.value.isGenerating) return
        val item = ComposerAttachment(
            id = "img_${UUID.randomUUID()}",
            uri = Uri.fromFile(preparedImage.file),
            kind = AttachmentKind.IMAGE,
            stage = AttachmentStage.READY,
            progress = 1.0f,
            prepared = preparedImage
        )
        _uiState.update { it.copy(attachments = it.attachments + item) }
        sendSmart(text = prompt, forceCreateImageMode = false)
    }

    fun sendSmart(text: String, forceCreateImageMode: Boolean = false) {
        sendSmartWithOptions(
            text = text,
            forceCreateImageMode = forceCreateImageMode,
            forceWebSearch = false
        )
    }

    fun sendSmartWithOptions(
        text: String,
        forceCreateImageMode: Boolean = false,
        forceWebSearch: Boolean = false
    ) {
        if (_uiState.value.isGenerating) return
        if (_uiState.value.hasPendingOrFailedAttachments) {
            _uiState.update {
                it.copy(
                    errorMessage = null,
                    errorMessageResId = R.string.error_wait_attachments
                )
            }
            return
        }

        val readyImages = _uiState.value.readyImageAttachments
        val readyDocs = _uiState.value.readyDocumentAttachments
        val explicitRef = _uiState.value.activeReferenceImage
        val cleanText = text.trim()

        if (cleanText.isEmpty() && readyImages.isEmpty() && readyDocs.isEmpty()) {
            return
        }

        val priorMessages = _uiState.value.messages
        val convId = _uiState.value.activeConversationId

        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            val durableImageInputs = if (readyImages.isEmpty()) {
                emptyList()
            } else {
                val mediaDir = File(getApplication<Application>().filesDir, "sai_media").apply { mkdirs() }
                withContext(Dispatchers.IO) {
                    readyImages.mapIndexedNotNull { idx, item ->
                        val prepared = item.prepared ?: return@mapIndexedNotNull null
                        val dest = File(mediaDir, "sai_attach_${System.currentTimeMillis()}_$idx.jpg")
                        prepared.file.copyTo(dest, overwrite = true)
                        LocalAttachmentInput(
                            attachmentId = item.id,
                            kind = AttachmentKind.IMAGE,
                            file = dest,
                            fileName = dest.name,
                            mimeType = prepared.mimeType,
                            sizeBytes = dest.length()
                        )
                    }
                }
            }

            val documentInputs = readyDocs.mapNotNull { item ->
                val doc = item.preparedDocument ?: return@mapNotNull null
                LocalAttachmentInput(
                    attachmentId = doc.attachmentId,
                    kind = if (doc.type.isArchive) AttachmentKind.ARCHIVE else AttachmentKind.DOCUMENT,
                    file = doc.file,
                    fileName = doc.fileName,
                    mimeType = doc.mimeType,
                    sizeBytes = doc.sizeBytes,
                    sha256 = doc.sha256,
                    localPreviewSummary = doc.previewSummary
                )
            }

            val chatDocAttachments = readyDocs.mapNotNull { item ->
                val doc = item.preparedDocument ?: return@mapNotNull null
                ChatFileAttachment(
                    id = doc.attachmentId,
                    fileName = doc.fileName,
                    mimeType = doc.mimeType,
                    extension = doc.type.extension,
                    sizeBytes = doc.sizeBytes,
                    localPath = doc.file.absolutePath,
                    archiveEntriesCount = doc.archiveEntries.size.takeIf { doc.type.isArchive },
                    previewSummary = doc.previewSummary,
                    isGenerated = false
                )
            }

            val allLocalInputs = durableImageInputs + documentInputs
            val userMessage = ChatMessage(
                id = nextMessageId(priorMessages),
                text = cleanText,
                fromUser = true,
                imagePath = durableImageInputs.firstOrNull()?.file?.absolutePath,
                imagePaths = durableImageInputs.map { it.file.absolutePath },
                attachmentId = allLocalInputs.firstOrNull()?.attachmentId,
                attachmentIds = allLocalInputs.map { it.attachmentId },
                documentAttachments = chatDocAttachments,
                referenceImageId = explicitRef?.attachmentId
            )

            val updatedMessages = priorMessages + userMessage
            val title = ChatLocalStore.deriveConversationTitle(updatedMessages)

            _messages.value = updatedMessages
            _uiState.update {
                it.copy(
                    messages = updatedMessages,
                    attachments = emptyList(),
                    activeReferenceImage = null,
                    isGenerating = true,
                    generationStatusLabel = null,
                    generationStatusResId = if (forceWebSearch && !forceCreateImageMode && explicitRef == null) {
                        R.string.status_searching_web
                    } else {
                        R.string.status_thinking
                    },
                    errorMessage = null,
                    errorMessageResId = null,
                    canRetry = false
                )
            }
            attachmentJobs.values.forEach { it.cancel() }
            attachmentJobs.clear()

            executeOrchestration(
                conversationId = convId,
                title = title,
                userPrompt = cleanText,
                priorHistory = priorMessages,
                fullMessagesWithUser = updatedMessages,
                localInputs = allLocalInputs,
                explicitRef = explicitRef,
                forceImageMode = forceCreateImageMode,
                forceWebSearch = forceWebSearch,
                persistUserFirst = true
            )
        }
    }

    fun retryLastMessage() {
        val snapshot = _uiState.value
        if (snapshot.isGenerating) return
        val last = snapshot.messages.lastOrNull() ?: return
        if (!last.fromUser) return
        reRunForUserMessage(
            userMessage = last,
            priorHistory = snapshot.messages.dropLast(1),
            fullMessagesWithUser = snapshot.messages,
            conversationId = snapshot.activeConversationId,
            statusResId = R.string.status_retrying,
            persistFirst = false
        )
    }

    fun regenerateResponse(assistantMessageId: Long) {
        val snapshot = _uiState.value
        if (snapshot.isGenerating) return
        val targetIndex = snapshot.messages.indexOfFirst { it.id == assistantMessageId && !it.fromUser }
        if (targetIndex <= 0) return
        val precedingUser = snapshot.messages.subList(0, targetIndex).lastOrNull { it.fromUser } ?: return
        val precedingUserIndex = snapshot.messages.indexOfFirst { it.id == precedingUser.id }
        val trimmedMessages = snapshot.messages.take(precedingUserIndex + 1)
        val priorHistory = snapshot.messages.take(precedingUserIndex)

        _messages.value = trimmedMessages
        _uiState.update {
            it.copy(
                messages = trimmedMessages,
                errorMessage = null,
                errorMessageResId = null,
                canRetry = false
            )
        }

        reRunForUserMessage(
            userMessage = precedingUser,
            priorHistory = priorHistory,
            fullMessagesWithUser = trimmedMessages,
            conversationId = snapshot.activeConversationId,
            statusResId = R.string.status_thinking,
            persistFirst = true
        )
    }

    fun reportAiMessage(messageId: Long, reason: String, details: String) {
        val snapshot = _uiState.value
        val messageExcerpt = snapshot.messages.firstOrNull { it.id == messageId }?.text?.take(600)
        val conversationId = snapshot.activeConversationId
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val reportsFile = File(getApplication<Application>().filesDir, "ai_content_reports.log")
                val safeLine = "${System.currentTimeMillis()}|msg=$messageId|reason=${reason.replace('\n', ' ')}|details=${details.replace('\n', ' ').take(200)}\n"
                reportsFile.appendText(safeLine)
            }
            runCatching {
                orchestratorGateway.submitReport(
                    conversationId = conversationId,
                    messageId = messageId,
                    reason = reason,
                    details = details,
                    messageExcerpt = messageExcerpt
                )
            }
        }
    }

    private fun reRunForUserMessage(
        userMessage: ChatMessage,
        priorHistory: List<ChatMessage>,
        fullMessagesWithUser: List<ChatMessage>,
        conversationId: String,
        @StringRes statusResId: Int,
        persistFirst: Boolean
    ) {
        val title = ChatLocalStore.deriveConversationTitle(fullMessagesWithUser)
        val rebuiltInputs = buildList {
            userMessage.allImagePaths().forEachIndexed { idx, path ->
                val f = File(path)
                if (f.isFile) {
                    add(
                        LocalAttachmentInput(
                            attachmentId = userMessage.attachmentIds.getOrNull(idx) ?: userMessage.attachmentId ?: "img_retry_$idx",
                            kind = AttachmentKind.IMAGE,
                            file = f,
                            fileName = f.name,
                            mimeType = "image/jpeg",
                            sizeBytes = f.length()
                        )
                    )
                }
            }
            userMessage.documentAttachments.forEach { doc ->
                val f = doc.localPath?.let { File(it) }
                if (f != null && f.isFile) {
                    add(
                        LocalAttachmentInput(
                            attachmentId = doc.id,
                            kind = if (doc.extension.equals("zip", ignoreCase = true)) AttachmentKind.ARCHIVE else AttachmentKind.DOCUMENT,
                            file = f,
                            fileName = doc.fileName,
                            mimeType = doc.mimeType,
                            sizeBytes = f.length(),
                            localPreviewSummary = doc.previewSummary
                        )
                    )
                }
            }
        }

        val explicitRef = userMessage.referenceImageId?.let { refId ->
            priorHistory.asReversed().firstOrNull {
                it.attachmentId == refId || refId in it.attachmentIds
            }?.allImagePaths()?.lastOrNull()?.let { path ->
                ReferenceImageTarget(
                    attachmentId = refId,
                    localPath = path,
                    parentAttachmentId = userMessage.parentImageAttachmentId
                )
            }
        }

        _uiState.update {
            it.copy(
                isGenerating = true,
                generationStatusLabel = null,
                generationStatusResId = statusResId,
                errorMessage = null,
                errorMessageResId = null,
                canRetry = false
            )
        }

        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            executeOrchestration(
                conversationId = conversationId,
                title = title,
                userPrompt = userMessage.text,
                priorHistory = priorHistory,
                fullMessagesWithUser = fullMessagesWithUser,
                localInputs = rebuiltInputs,
                explicitRef = explicitRef,
                forceImageMode = false,
                forceWebSearch = false,
                persistUserFirst = persistFirst
            )
        }
    }

    private suspend fun executeOrchestration(
        conversationId: String,
        title: String,
        userPrompt: String,
        priorHistory: List<ChatMessage>,
        fullMessagesWithUser: List<ChatMessage>,
        localInputs: List<LocalAttachmentInput>,
        explicitRef: ReferenceImageTarget?,
        forceImageMode: Boolean,
        forceWebSearch: Boolean = false,
        persistUserFirst: Boolean
    ) {
        val saveUserJob = if (persistUserFirst) {
            viewModelScope.launch {
                runCatching {
                    store.saveConversation(
                        conversationId = conversationId,
                        title = title,
                        messages = fullMessagesWithUser,
                        contextSnapshot = activeContextSnapshot
                    )
                }
            }
        } else null

        try {
            val contextPayload = contextManager.buildContextPayload(
                conversationId = conversationId,
                messages = priorHistory,
                snapshot = activeContextSnapshot
            )
            val historyPayload = contextManager.buildHistoryPayload(priorHistory)
            val (explicitRefPayload, candidateContextPayload) = contextManager.resolveCandidateReferenceImage(
                userPrompt = userPrompt,
                messages = priorHistory,
                explicitEditTarget = explicitRef,
                contextState = contextPayload
            )
            val recentContextImages = withContext(Dispatchers.IO) {
                contextManager.resolveRecentContextImages(
                    userPrompt = userPrompt,
                    messages = priorHistory,
                    explicitEditTarget = explicitRef,
                    contextState = contextPayload
                )
            }

            val result = taskRunner.execute(
                requestId = UUID.randomUUID().toString(),
                conversationId = conversationId,
                userMessage = userPrompt,
                attachments = localInputs,
                explicitReferenceImage = explicitRefPayload,
                candidateContextImage = candidateContextPayload,
                recentContextImages = recentContextImages,
                forceImageMode = forceImageMode,
                forceWebSearch = forceWebSearch,
                contextState = contextPayload,
                history = historyPayload,
                onProgress = { progress ->
                    _uiState.update {
                        it.copy(
                            generationStatusLabel = progress.phaseLabel,
                            generationStatusResId = phaseToStringRes(progress.phase)
                        )
                    }
                }
            )

            val imagePaths = result.images.map { it.localFile.absolutePath }
            val generatedFileModels = result.files.map { f ->
                ChatFileAttachment(
                    id = f.attachmentId,
                    fileName = f.fileName,
                    mimeType = f.mimeType,
                    extension = f.extension,
                    sizeBytes = f.sizeBytes,
                    localPath = f.localFile.absolutePath,
                    downloadUrl = f.downloadUrl,
                    archiveEntriesCount = f.archiveEntriesCount,
                    isGenerated = true
                )
            }
            val generatedAttachmentIds = result.images.map { it.attachmentId } + result.files.map { it.attachmentId }

            val app = getApplication<Application>()
            val defaultText = when {
                !result.response.replyText.isNullOrBlank() -> result.response.replyText.trim()
                result.images.isNotEmpty() && (explicitRefPayload != null || result.images.any { it.parentAttachmentId != null }) ->
                    app.getString(R.string.reply_image_edited)
                result.images.isNotEmpty() -> app.getString(R.string.reply_image_created)
                result.files.isNotEmpty() -> app.getString(R.string.reply_files_ready)
                else -> ""
            }

            val latest = _uiState.value.messages
            val assistantMessage = ChatMessage(
                id = nextMessageId(latest),
                text = defaultText,
                fromUser = false,
                imagePath = imagePaths.firstOrNull(),
                imagePaths = imagePaths,
                generatedImagePrompt = result.images.firstOrNull()?.revisedPrompt ?: userPrompt.takeIf { imagePaths.isNotEmpty() },
                attachmentId = generatedAttachmentIds.firstOrNull(),
                attachmentIds = generatedAttachmentIds,
                generatedFiles = generatedFileModels,
                parentImageAttachmentId = result.images.firstOrNull()?.parentAttachmentId,
                taskSummaries = result.response.tasksExecuted.mapNotNull { it.summary },
                webSources = result.response.webSources
            )

            val finalMessages = latest + assistantMessage
            activeContextSnapshot = contextManager.updateSnapshotAfterResponse(
                previous = activeContextSnapshot,
                messages = finalMessages,
                response = result.response
            )

            _messages.value = finalMessages
            saveUserJob?.join()
            runCatching {
                store.saveConversation(
                    conversationId = conversationId,
                    title = title,
                    messages = finalMessages,
                    contextSnapshot = activeContextSnapshot
                )
            }

            _uiState.update {
                it.copy(
                    messages = finalMessages,
                    isGenerating = false,
                    generationStatusLabel = null,
                    generationStatusResId = null,
                    errorMessage = null,
                    errorMessageResId = null,
                    canRetry = false
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OrchestratorNotConfiguredException) {
            saveUserJob?.join()
            _uiState.update {
                it.copy(
                    isGenerating = false,
                    generationStatusLabel = null,
                    generationStatusResId = null,
                    errorMessage = e.userMessage,
                    errorMessageResId = null,
                    canRetry = false
                )
            }
        } catch (e: OrchestratorException) {
            saveUserJob?.join()
            _uiState.update {
                it.copy(
                    isGenerating = false,
                    generationStatusLabel = null,
                    generationStatusResId = null,
                    errorMessage = e.userMessage,
                    errorMessageResId = null,
                    canRetry = true
                )
            }
        } catch (e: Exception) {
            saveUserJob?.join()
            _uiState.update {
                it.copy(
                    isGenerating = false,
                    generationStatusLabel = null,
                    generationStatusResId = null,
                    errorMessage = e.message?.takeIf { msg -> msg.isNotBlank() },
                    errorMessageResId = if (e.message.isNullOrBlank()) R.string.error_connection_generic else null,
                    canRetry = true
                )
            }
        }
    }

    fun cancelGeneration() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        _uiState.update {
            it.copy(
                isGenerating = false,
                generationStatusLabel = null,
                generationStatusResId = null,
                canRetry = it.messages.lastOrNull()?.fromUser == true
            )
        }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null, errorMessageResId = null) }
    }

    @StringRes
    private fun phaseToStringRes(phase: TaskExecutionPhase): Int = when (phase) {
        TaskExecutionPhase.PREPARING_MEDIA_AND_FILES -> R.string.status_preparing_media_and_files
        TaskExecutionPhase.PREPARING_FILES -> R.string.status_preparing_files
        TaskExecutionPhase.PREPARING_IMAGES -> R.string.status_preparing_images
        TaskExecutionPhase.EDITING_IMAGE -> R.string.status_editing_image
        TaskExecutionPhase.CREATING_IMAGE -> R.string.status_creating_image
        TaskExecutionPhase.ANALYZING_FILES -> R.string.status_analyzing_files
        TaskExecutionPhase.ANALYZING_IMAGES -> R.string.status_analyzing_images
        TaskExecutionPhase.SEARCHING_WEB -> R.string.status_searching_web
        TaskExecutionPhase.THINKING -> R.string.status_thinking
        TaskExecutionPhase.PREPARING_RESULTS -> R.string.status_preparing_results
        TaskExecutionPhase.COMPLETED -> R.string.status_completed
    }

    fun startNewChat() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        clearAllAttachments()
        activeContextSnapshot = null
        val newId = UUID.randomUUID().toString()
        _messages.value = emptyList()
        _uiState.update {
            it.copy(
                activeConversationId = newId,
                messages = emptyList(),
                activeReferenceImage = null,
                isGenerating = false,
                generationStatusLabel = null,
                generationStatusResId = null,
                errorMessage = null,
                errorMessageResId = null,
                canRetry = false
            )
        }
        viewModelScope.launch {
            runCatching { store.startNewConversation(newId) }
        }
    }

    fun openConversation(conversationId: String) {
        val target = _uiState.value.savedConversations.firstOrNull { it.id == conversationId } ?: return
        activeRequestJob?.cancel()
        activeRequestJob = null
        clearAllAttachments()
        activeContextSnapshot = target.contextSnapshot
        _messages.value = target.messages
        _uiState.update {
            it.copy(
                activeConversationId = target.id,
                messages = target.messages,
                activeReferenceImage = null,
                isGenerating = false,
                generationStatusLabel = null,
                generationStatusResId = null,
                errorMessage = null,
                errorMessageResId = null,
                canRetry = target.messages.lastOrNull()?.fromUser == true
            )
        }
        viewModelScope.launch {
            runCatching { store.selectConversation(target.id) }
        }
    }

    fun deleteConversation(conversationId: String) {
        val wasActive = _uiState.value.activeConversationId == conversationId
        if (wasActive) {
            activeRequestJob?.cancel()
            activeRequestJob = null
        }
        viewModelScope.launch {
            runCatching { store.deleteConversation(conversationId) }
            if (wasActive) {
                val remaining = store.conversations.catch { emit(emptyList()) }.first()
                val next = remaining.firstOrNull()
                if (next != null) {
                    activeContextSnapshot = next.contextSnapshot
                    _messages.value = next.messages
                    _uiState.update {
                        it.copy(
                            activeConversationId = next.id,
                            messages = next.messages,
                            activeReferenceImage = null,
                            isGenerating = false,
                            generationStatusLabel = null,
                            generationStatusResId = null,
                            errorMessage = null,
                            errorMessageResId = null,
                            canRetry = next.messages.lastOrNull()?.fromUser == true
                        )
                    }
                } else {
                    activeContextSnapshot = null
                    val freshId = UUID.randomUUID().toString()
                    _messages.value = emptyList()
                    _uiState.update {
                        it.copy(
                            activeConversationId = freshId,
                            messages = emptyList(),
                            activeReferenceImage = null,
                            isGenerating = false,
                            generationStatusLabel = null,
                            generationStatusResId = null,
                            errorMessage = null,
                            errorMessageResId = null,
                            canRetry = false
                        )
                    }
                }
            }
        }
    }

    fun clear() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        clearAllAttachments()
        activeContextSnapshot = null
        val freshId = UUID.randomUUID().toString()
        _messages.value = emptyList()
        _uiState.update {
            it.copy(
                activeConversationId = freshId,
                messages = emptyList(),
                activeReferenceImage = null,
                isGenerating = false,
                generationStatusLabel = null,
                generationStatusResId = null,
                errorMessage = null,
                errorMessageResId = null,
                canRetry = false
            )
        }
        viewModelScope.launch {
            runCatching { store.clear() }
        }
    }

    fun clearAllHistory() {
        activeRequestJob?.cancel()
        activeRequestJob = null
        clearAllAttachments()
        activeContextSnapshot = null
        val freshId = UUID.randomUUID().toString()
        _messages.value = emptyList()
        _uiState.update {
            it.copy(
                activeConversationId = freshId,
                messages = emptyList(),
                savedConversations = emptyList(),
                activeReferenceImage = null,
                isGenerating = false,
                generationStatusLabel = null,
                generationStatusResId = null,
                errorMessage = null,
                errorMessageResId = null,
                canRetry = false
            )
        }
        viewModelScope.launch {
            runCatching { store.clearAll() }
        }
    }

    private fun nextMessageId(existing: List<ChatMessage>): Long {
        val lastId = existing.maxOfOrNull { it.id } ?: 0L
        return maxOf(System.currentTimeMillis() * 1000L, lastId + 1L)
    }

    override fun onCleared() {
        activeRequestJob?.cancel()
        voiceTimerJob?.cancel()
        voiceTranscribeJob?.cancel()
        voiceRecorder.stopAndDiscard()
        attachmentJobs.values.forEach { it.cancel() }
        super.onCleared()
    }

    companion object {
        private const val MAX_ATTACHMENTS = 4
    }
}

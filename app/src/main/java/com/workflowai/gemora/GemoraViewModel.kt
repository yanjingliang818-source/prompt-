package com.workflowai.gemora

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.workflowai.gemora.core.data.GemoraRepository
import com.workflowai.gemora.core.data.MoraMediaStore
import com.workflowai.gemora.core.data.PersistedRenderDocumentCodec
import com.workflowai.gemora.core.data.entity.ConversationEntity
import com.workflowai.gemora.core.data.entity.FoldStateEntity
import com.workflowai.gemora.core.data.entity.MemoryEntity
import com.workflowai.gemora.core.data.entity.MessageEntity
import com.workflowai.gemora.core.data.entity.MoraEntity
import com.workflowai.gemora.core.data.settings.AppSettings
import com.workflowai.gemora.core.data.settings.MatrixSortDirection
import com.workflowai.gemora.core.data.settings.MatrixSortField
import com.workflowai.gemora.core.model.ApiMessage
import com.workflowai.gemora.core.model.ApiRole
import com.workflowai.gemora.core.model.DeepSeekChatRequest
import com.workflowai.gemora.core.model.DeepSeekModel
import com.workflowai.gemora.core.model.GenerationPhase
import com.workflowai.gemora.core.model.MessageRole
import com.workflowai.gemora.core.model.MessageStatus
import com.workflowai.gemora.core.model.ReasoningEffort
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.parser.ParserOptions
import com.workflowai.gemora.core.parser.PromptUiProfile
import com.workflowai.gemora.core.parser.ResponseEnvelopeParser
import com.workflowai.gemora.core.parser.ResponseEnvelopeSnapshot
import com.workflowai.gemora.core.parser.UiProtocolContractCompiler
import com.workflowai.gemora.core.parser.UiProtocolValidator
import com.workflowai.gemora.core.parser.isLengthFinishReason
import com.workflowai.gemora.core.parser.RenderContextSerializer
import com.workflowai.gemora.core.parser.SafeHtmlTextExtractor
import com.workflowai.gemora.core.parser.safeVisibleText
import com.workflowai.gemora.feature.chat.ChatHeaderUi
import com.workflowai.gemora.feature.chat.ChatUiMessage
import com.workflowai.gemora.feature.chat.HistoryConversationUi
import com.workflowai.gemora.feature.chat.modelLabel
import com.workflowai.gemora.feature.editor.MoraDraft
import com.workflowai.gemora.feature.editor.ImageCropDraft
import com.workflowai.gemora.feature.editor.ImageCropKind
import com.workflowai.gemora.feature.matrix.MatrixMoraItem
import com.workflowai.gemora.feature.settings.SettingsDraft
import com.workflowai.gemora.feature.settings.ModelParametersDraft
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray

sealed interface AppDestination {
    data object Matrix : AppDestination
    data object Settings : AppDestination
    data class Editor(val moraId: String?) : AppDestination
    data class Crop(val kind: ImageCropKind) : AppDestination
    data class Chat(val moraId: String, val conversationId: String) : AppDestination
    data class ModelParameters(val moraId: String, val conversationId: String) : AppDestination
}

private data class StreamingOverlay(
    val rawFinalContent: String,
    val rawVisibleContent: String,
    val hasReasoning: Boolean,
    val reasoningText: String,
    val reasoningStartMs: Long,
    val reasoningEndMs: Long,
    val nodes: List<RenderNode>,
    val document: RenderDocument = RenderDocument(),
    val status: MessageStatus,
    val modelId: String,
    val requestStartTime: Long = 0L,
    val reasoningStartTime: Long = reasoningStartMs,
    val reasoningEndTime: Long = reasoningEndMs,
    val rawReasoningText: String = reasoningText,
    val rawContentText: String = rawFinalContent,
    val displayReasoningText: String = reasoningText,
    val displayContentText: String = rawVisibleContent,
    val isReasoning: Boolean = status == MessageStatus.STREAMING && reasoningStartMs > 0L && reasoningEndMs == 0L,
    val isGenerating: Boolean = status == MessageStatus.STREAMING,
    val isCompleted: Boolean = status == MessageStatus.COMPLETE || status == MessageStatus.TRUNCATED ||
        status == MessageStatus.INCOMPLETE,
    val isError: Boolean = status == MessageStatus.ERROR,
    val errorMessage: String? = null,
    val renderMode: String = "auto",
    val renderVersion: Long = 0L,
    val generationPhase: GenerationPhase = GenerationPhase.CONTENT,
    val copyText: String = "",
)

private data class CachedDocument(val content: String, val document: RenderDocument)

private data class DraftConversationState(
    val conversation: ConversationEntity,
    val committed: Boolean = false,
)

private fun reasoningDurationMs(startMs: Long, endMs: Long, nowMs: Long): Long {
    if (startMs <= 0L) return 0L
    val resolvedEnd = endMs.takeIf { it > 0L } ?: nowMs
    return (resolvedEnd - startMs).coerceAtLeast(0L)
}

class GemoraViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val container = (application as GemoraApplication).container
    private val repository = container.repository
    private val mediaStore: MoraMediaStore = container.mediaStore

    private val _destination = MutableStateFlow<AppDestination>(AppDestination.Matrix)
    val destination: StateFlow<AppDestination> = _destination

    val moras = repository.observeMoras().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val conversations = repository.observeConversations().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allMessages = repository.observeAllMessages().stateIn(viewModelScope, SUBSCRIBED, emptyList())
    val settings = container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val activeConversationId = destination.map { (it as? AppDestination.Chat)?.conversationId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val pendingConversation = MutableStateFlow<DraftConversationState?>(null)
    private val persistedActiveConversation = activeConversationId
        .flatMapLatestNullable { id -> repository.observeConversation(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeConversation = combine(
        activeConversationId,
        persistedActiveConversation,
        pendingConversation,
    ) { id, persisted, pending ->
        persisted ?: pending?.conversation?.takeIf { it.id == id }
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeMora = combine(activeConversation, moras) { conversation, values ->
        conversation?.let { selected -> values.firstOrNull { it.id == selected.moraId } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val activeAllMessages = activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    private val selectedMessages = combine(activeConversation, activeAllMessages) { conversation, messages ->
        if (conversation == null) emptyList()
        else GemoraRepository.resolvePath(messages, conversation.selectedLeafMessageId)
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    private val databaseFoldStates = activeConversationId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeFoldStatesForConversation(id)
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    private val streaming = MutableStateFlow<Map<String, StreamingOverlay>>(emptyMap())
    private val foldStateStore = FoldStateStore(savedStateHandle)
    val foldStates: StateFlow<Map<String, Boolean>> = foldStateStore.states
    private val branchGraphStore = BranchGraphStore(savedStateHandle)
    val branchGroups: StateFlow<Map<String, com.workflowai.gemora.core.model.BranchGroup>> = branchGraphStore.branchGroups
    private val parsedCache = ConcurrentHashMap<String, CachedDocument>()
    private var editorMediaSessionId: String? = null
    private var editorReturnDestination: AppDestination = AppDestination.Matrix
    val imageCropDraft = MutableStateFlow<ImageCropDraft?>(null)
    private var cropReturnDestination: AppDestination.Editor? = null
    private var cropOwnsStagedToken: Boolean = false

    val chatMessages: StateFlow<List<ChatUiMessage>> = combine(
        selectedMessages,
        streaming,
    ) { entities, overlays ->
        entities.map { entity ->
            val overlay = overlays[entity.id]
            val sourceContent = overlay?.displayContentText ?: entity.content
            val document = overlay?.document
                ?: PersistedRenderDocumentCodec.decodeOrNull(entity.renderDocumentJson)
                ?: parseDocument(entity.conversationId, entity.id, sourceContent)
            // ChatUiMessage.content is the clipboard/history-safe visible text,
            // never the HTML protocol source.  The structured document remains
            // available to Compose for faithful rendering.
            val content = if (entity.role == "assistant") {
                document.safeVisibleText().ifBlank { SafeHtmlTextExtractor.extract(sourceContent) }
            } else {
                sourceContent
            }
            val nodes = overlay?.nodes ?: document.nodes
            val versionPos = branchGraphStore.versionPosition(entity.id)?.let { (idx, total) ->
                if (total > 1) (idx to total) else null
            }
            // Provider reasoning_content is intentionally never exposed. Only a
            // prompt-authored TEMPLATE_PROCESS lane can populate this live text.
            val reasoningText = overlay?.displayReasoningText.orEmpty()
            val reasoningDuration = if (overlay != null && overlay.reasoningStartMs > 0) {
                val end = overlay.reasoningEndMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                ((end - overlay.reasoningStartMs).coerceAtLeast(0L)) / 1000f
            } else entity.reasoningDurationMs.coerceAtLeast(0L) / 1000f
            ChatUiMessage(
                id = entity.id,
                role = if (entity.role == "user") MessageRole.USER else MessageRole.ASSISTANT,
                content = content,
                copyText = if (entity.role == "assistant") {
                    overlay?.copyText?.ifBlank { null }
                        ?: RenderContextSerializer.copyText(document)
                } else {
                    content
                },
                hasReasoning = overlay?.hasReasoning
                    ?: (entity.reasoningDurationMs > 0L),
                reasoningText = reasoningText,
                reasoningDurationSec = reasoningDuration,
                isReasoningActive = overlay?.let {
                    it.status == MessageStatus.STREAMING &&
                        (it.generationPhase == GenerationPhase.THINKING ||
                            (it.reasoningStartMs > 0L && it.reasoningEndMs == 0L))
                } ?: false,
                nodes = nodes,
                document = document,
                status = overlay?.status ?: entity.status.toMessageStatus(),
                generationPhase = overlay?.generationPhase ?: GenerationPhase.CONTENT,
                modelLabel = (overlay?.modelId ?: entity.model)?.let(::modelLabel),
                versionPosition = versionPos,
            )
        }
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    val matrixItems: StateFlow<List<MatrixMoraItem>> = combine(moras, conversations, allMessages) { values, chats, messages ->
        values.map { mora ->
            val moraChats = chats.filter { it.moraId == mora.id }
            val latestMessage = messages
                .asSequence()
                .filter { message -> moraChats.any { it.id == message.conversationId } }
                .maxByOrNull(MessageEntity::createdAt)
            MatrixMoraItem(
                id = mora.id,
                name = mora.name,
                description = mora.description,
                emoji = mora.avatar.orEmpty().ifBlank { "✦" },
                category = mora.category,
                tags = parseTags(mora.tagsJson),
                recentText = latestMessage?.let { message ->
                    if (message.role == "assistant") {
                        parseDocument(
                            message.conversationId,
                            message.id,
                            message.content,
                        ).safeVisibleText()
                    } else message.content
                }.orEmpty(),
                recentTime = relativeTime(latestMessage?.createdAt),
                conversationCount = moraChats.size,
                lastChatAt = latestMessage?.createdAt,
                createdAt = mora.createdAt,
                avatarImagePath = mora.avatarImagePath,
                avatarFocalX = mora.avatarFocalX,
                avatarFocalY = mora.avatarFocalY,
                avatarZoom = mora.avatarZoom,
            )
        }
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    /** Existing user labels can be picked again without rewriting the same prompt metadata. */
    val reusableTags: StateFlow<List<String>> = moras.map { values ->
        values.flatMap { parseTags(it.tagsJson) }
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinctBy(String::lowercase)
            .sortedBy(String::lowercase)
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    val chatHeader: StateFlow<ChatHeaderUi?> = activeMora.map { mora ->
        mora?.let {
            ChatHeaderUi(
                moraId = it.id,
                name = it.name,
                description = it.description,
                emoji = it.avatar.orEmpty().ifBlank { "✦" },
                category = it.category,
                tags = parseTags(it.tagsJson),
                intro = it.intro,
                avatarImagePath = it.avatarImagePath,
                avatarFocalX = it.avatarFocalX,
                avatarFocalY = it.avatarFocalY,
                avatarZoom = it.avatarZoom,
                backgroundImagePath = it.backgroundImagePath,
                backgroundFocalX = it.backgroundFocalX,
                backgroundFocalY = it.backgroundFocalY,
                backgroundZoom = it.backgroundZoom,
                backgroundOpacity = it.backgroundOpacity,
                assistantSurfaceOpacity = it.assistantSurfaceOpacity,
            )
        }
    }.stateIn(viewModelScope, SUBSCRIBED, null)

    val history: StateFlow<List<HistoryConversationUi>> = combine(
        activeMora,
        activeConversation,
        conversations,
        allMessages,
    ) { mora, selected, chats, messages ->
        if (mora == null) emptyList() else chats.filter { it.moraId == mora.id }.sortedByDescending { it.updatedAt }
            .map { chat ->
                val last = messages.filter { it.conversationId == chat.id }.maxByOrNull(MessageEntity::updatedAt)
                HistoryConversationUi(
                    id = chat.id,
                    title = chat.title,
                    preview = last?.let { message ->
                        if (message.role == "assistant") {
                            parseDocument(
                                message.conversationId,
                                message.id,
                                message.content,
                            ).safeVisibleText()
                        } else message.content
                    }.orEmpty(),
                    time = relativeTime(chat.updatedAt),
                    selected = chat.id == selected?.id,
                )
            }
    }.stateIn(viewModelScope, SUBSCRIBED, emptyList())

    val isGenerating = MutableStateFlow(false)
    val chatError = MutableStateFlow<String?>(null)
    val editorDraft = MutableStateFlow(MoraDraft())
    val editorSaving = MutableStateFlow(false)
    val editorError = MutableStateFlow<String?>(null)
    val settingsWorking = MutableStateFlow(false)
    val settingsStatus = MutableStateFlow<String?>(null)

    private var generationJob: Job? = null
    private var activeRequestId: String? = null
    private var activeAssistantId: String? = null

    init {
        viewModelScope.launch {
            upgradeLegacyDefaultModel()
            seedIfEmpty()
        }
        viewModelScope.launch {
            databaseFoldStates.collect { stored ->
                foldStateStore.mergePersisted(stored.associate { it.nodeId to it.expanded })
            }
        }
        // Load persisted branch states when conversation changes
        viewModelScope.launch {
            activeConversationId.collect { convId ->
                if (convId != null) {
                    val states = repository.getBranchStates(convId)
                    for (state in states) {
                        branchGraphStore.restoreFromPersistence(
                            state.parentMessageId,
                            state.activeVersionId,
                        )
                    }
                }
            }
        }
    }

    fun goBack() {
        if (isGenerating.value) stopGeneration()
        val currentDestination = destination.value
        if (currentDestination is AppDestination.Crop) {
            cancelEditorCrop()
            return
        }
        if (currentDestination is AppDestination.Editor) {
            mediaStore.discard(editorMediaSessionId)
            editorMediaSessionId = null
            _destination.value = editorReturnDestination
            editorReturnDestination = AppDestination.Matrix
            return
        }
        if (currentDestination is AppDestination.Chat &&
            pendingConversation.value?.conversation?.id == currentDestination.conversationId
        ) {
            pendingConversation.value = null
        }
        _destination.value = when (val current = currentDestination) {
            is AppDestination.ModelParameters -> AppDestination.Chat(current.moraId, current.conversationId)
            else -> AppDestination.Matrix
        }
    }

    fun openModelParameters() {
        val conversation = activeConversation.value ?: return
        _destination.value = AppDestination.ModelParameters(conversation.moraId, conversation.id)
    }

    fun modelParametersDraft(): ModelParametersDraft = settings.value.run {
        ModelParametersDraft(
            temperature = temperature,
            topP = topP,
            presencePenalty = presencePenalty,
            frequencyPenalty = frequencyPenalty,
            maxTokens = maxTokens,
        ).normalized()
    }

    fun saveModelParameters(draft: ModelParametersDraft) {
        val normalized = draft.normalized()
        viewModelScope.launch {
            container.settings.update {
                it.copy(
                    temperature = normalized.temperature,
                    topP = normalized.topP,
                    presencePenalty = normalized.presencePenalty,
                    frequencyPenalty = normalized.frequencyPenalty,
                    maxTokens = normalized.maxTokens,
                )
            }
            goBack()
        }
    }

    fun openSettings() {
        _destination.value = AppDestination.Settings
        settingsStatus.value = null
    }

    fun toggleMatrixSortField() {
        viewModelScope.launch {
            container.settings.update {
                it.copy(
                    matrixSortField = if (it.matrixSortField == MatrixSortField.RECENT_CHAT) {
                        MatrixSortField.CREATED_AT
                    } else MatrixSortField.RECENT_CHAT,
                )
            }
        }
    }

    fun toggleMatrixSortDirection() {
        viewModelScope.launch {
            container.settings.update {
                it.copy(
                    matrixSortDirection = if (it.matrixSortDirection == MatrixSortDirection.NEWEST_FIRST) {
                        MatrixSortDirection.OLDEST_FIRST
                    } else MatrixSortDirection.NEWEST_FIRST,
                )
            }
        }
    }

    fun createMora() {
        editorMediaSessionId = mediaStore.createSession()
        editorReturnDestination = AppDestination.Matrix
        editorDraft.value = MoraDraft(mediaSessionId = editorMediaSessionId)
        editorError.value = null
        _destination.value = AppDestination.Editor(null)
    }

    fun editMora(id: String) {
        editorReturnDestination = destination.value.takeIf { it !is AppDestination.Editor } ?: AppDestination.Matrix
        viewModelScope.launch {
            repository.getMora(id)?.let { entity ->
                editorMediaSessionId = mediaStore.createSession()
                editorDraft.value = entity.toDraft(editorMediaSessionId)
                editorError.value = null
                _destination.value = AppDestination.Editor(id)
            }
        }
    }

    fun updateEditorDraft(value: MoraDraft) {
        editorDraft.value = value
    }

    fun stageEditorImage(kind: MoraMediaStore.Kind, uri: Uri) {
        val session = editorMediaSessionId ?: mediaStore.createSession().also { editorMediaSessionId = it }
        runCatching { mediaStore.stage(session, kind, uri) }
            .onSuccess { token ->
                openEditorCrop(kind.toCropKind(), token, ownsStagedToken = true)
            }
            .onFailure { error -> editorError.value = error.message ?: "图片读取失败" }
    }

    fun editEditorImageCrop(kind: MoraMediaStore.Kind) {
        val value = editorDraft.value
        val path = when (kind) {
            MoraMediaStore.Kind.AVATAR -> value.avatarImagePath
            MoraMediaStore.Kind.BACKGROUND -> value.backgroundImagePath
        } ?: return
        openEditorCrop(kind.toCropKind(), path, ownsStagedToken = false)
    }

    private fun openEditorCrop(kind: ImageCropKind, path: String, ownsStagedToken: Boolean) {
        val value = editorDraft.value
        val (focalX, focalY, zoom) = if (kind == ImageCropKind.AVATAR) {
            Triple(value.avatarFocalX, value.avatarFocalY, value.avatarZoom)
        } else {
            Triple(value.backgroundFocalX, value.backgroundFocalY, value.backgroundZoom)
        }
        cropReturnDestination = destination.value as? AppDestination.Editor
            ?: AppDestination.Editor(value.id)
        cropOwnsStagedToken = ownsStagedToken
        imageCropDraft.value = ImageCropDraft(
            kind = kind,
            imagePath = path,
            focalX = if (ownsStagedToken) 0.5f else focalX,
            focalY = if (ownsStagedToken) 0.5f else focalY,
            zoom = if (ownsStagedToken) 1f else zoom,
        )
        _destination.value = AppDestination.Crop(kind)
    }

    fun applyEditorCrop(crop: ImageCropDraft) {
        val session = editorMediaSessionId
        val previous = editorDraft.value
        if (session != null) {
            val oldToken = if (crop.kind == ImageCropKind.AVATAR) {
                previous.avatarImagePath
            } else {
                previous.backgroundImagePath
            }
            if (oldToken != crop.imagePath) mediaStore.discardToken(session, oldToken)
        }
        editorDraft.value = if (crop.kind == ImageCropKind.AVATAR) {
            previous.copy(
                avatarImagePath = crop.imagePath,
                avatarImageRemoved = false,
                avatarFocalX = crop.focalX,
                avatarFocalY = crop.focalY,
                avatarZoom = crop.zoom,
                mediaSessionId = session,
            )
        } else {
            previous.copy(
                backgroundImagePath = crop.imagePath,
                backgroundImageRemoved = false,
                backgroundFocalX = crop.focalX,
                backgroundFocalY = crop.focalY,
                backgroundZoom = crop.zoom,
                mediaSessionId = session,
            )
        }
        cropOwnsStagedToken = false
        imageCropDraft.value = null
        _destination.value = cropReturnDestination ?: AppDestination.Editor(previous.id)
        cropReturnDestination = null
    }

    fun cancelEditorCrop() {
        val crop = imageCropDraft.value
        if (cropOwnsStagedToken) {
            editorMediaSessionId?.let { session -> mediaStore.discardToken(session, crop?.imagePath) }
        }
        cropOwnsStagedToken = false
        imageCropDraft.value = null
        _destination.value = cropReturnDestination ?: AppDestination.Editor(editorDraft.value.id)
        cropReturnDestination = null
    }

    fun removeEditorImage(kind: MoraMediaStore.Kind) {
        editorDraft.value = when (kind) {
            MoraMediaStore.Kind.AVATAR -> editorDraft.value.copy(
                avatarImagePath = null,
                avatarImageRemoved = true,
                avatarFocalX = 0.5f,
                avatarFocalY = 0.5f,
                avatarZoom = 1f,
            )
            MoraMediaStore.Kind.BACKGROUND -> editorDraft.value.copy(
                backgroundImagePath = null,
                backgroundImageRemoved = true,
                backgroundFocalX = 0.5f,
                backgroundFocalY = 0.5f,
                backgroundZoom = 1f,
            )
        }
    }

    fun saveMora() {
        val value = editorDraft.value
        if (value.name.isBlank() || value.prompt.isBlank()) {
            editorError.value = "名称和系统提示词不能为空"
            return
        }
        if (value.prompt.length > 50_000) {
            editorError.value = "系统提示词不能超过 50,000 字符"
            return
        }
        viewModelScope.launch {
            editorSaving.value = true
            var committed: MoraMediaStore.CommitResult? = null
            try {
                val now = System.currentTimeMillis()
                val old = value.id?.let { repository.getMora(it) }
                val id = value.id ?: UUID.randomUUID().toString()
                val session = editorMediaSessionId ?: mediaStore.createSession().also { editorMediaSessionId = it }
                committed = mediaStore.commit(
                    sessionId = session,
                    moraId = id,
                    avatarToken = value.avatarImagePath,
                    backgroundToken = value.backgroundImagePath,
                    removeAvatar = value.avatarImageRemoved,
                    removeBackground = value.backgroundImageRemoved,
                    oldAvatarPath = old?.avatarImagePath,
                    oldBackgroundPath = old?.backgroundImagePath,
                )
                repository.saveMora(
                    MoraEntity(
                        id = id,
                        name = value.name.trim(),
                        description = value.description.trim(),
                        prompt = value.prompt,
                        intro = value.intro,
                        category = old?.category?.ifBlank { "未分类" } ?: "未分类",
                        tagsJson = tagsJson(value.tagsText),
                        avatar = value.emoji.ifBlank { "✦" },
                        avatarImagePath = committed.avatarPath,
                        avatarFocalX = value.avatarFocalX.coerceIn(0f, 1f),
                        avatarFocalY = value.avatarFocalY.coerceIn(0f, 1f),
                        avatarZoom = value.avatarZoom.coerceIn(1f, 4f),
                        backgroundImagePath = committed.backgroundPath,
                        backgroundFocalX = value.backgroundFocalX.coerceIn(0f, 1f),
                        backgroundFocalY = value.backgroundFocalY.coerceIn(0f, 1f),
                        backgroundZoom = value.backgroundZoom.coerceIn(1f, 3f),
                        backgroundOpacity = value.backgroundOpacity.coerceIn(0f, 1f),
                        assistantSurfaceOpacity = value.assistantSurfaceOpacity.coerceIn(0.6f, 1f),
                        defaultModel = value.modelId,
                        createdAt = old?.createdAt ?: now,
                        updatedAt = now,
                    ),
                )
                mediaStore.deletePaths(committed?.replacedPaths.orEmpty())
                editorMediaSessionId = null
                _destination.value = editorReturnDestination
            } catch (error: Exception) {
                committed?.let { result ->
                    mediaStore.deletePaths(result.createdPaths)
                }
                editorError.value = error.message ?: "保存失败"
            } finally {
                editorSaving.value = false
            }
        }
    }

    fun openMora(moraId: String) {
        val existing = conversations.value.filter { it.moraId == moraId }.maxByOrNull(ConversationEntity::updatedAt)
        if (existing != null) openConversation(existing.id) else startDraftConversation(moraId)
    }

    fun deleteMora(moraId: String) {
        viewModelScope.launch {
            repository.deleteMora(moraId)
            mediaStore.deleteMora(moraId)
            _destination.value = AppDestination.Matrix
        }
    }

    fun deleteConversation(conversationId: String) {
        if (pendingConversation.value?.conversation?.id == conversationId) {
            pendingConversation.value = null
            _destination.value = AppDestination.Matrix
            return
        }
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
            if ((destination.value as? AppDestination.Chat)?.conversationId == conversationId) {
                _destination.value = AppDestination.Matrix
            }
        }
    }

    fun openConversation(conversationId: String) {
        viewModelScope.launch {
            val conversation = repository.getConversation(conversationId) ?: return@launch
            pendingConversation.value = null
            chatError.value = null
            _destination.value = AppDestination.Chat(conversation.moraId, conversation.id)
        }
    }

    fun newConversation() {
        val moraId = activeMora.value?.id ?: return
        stopGeneration()
        startDraftConversation(moraId)
    }

    private fun startDraftConversation(moraId: String) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        pendingConversation.value = DraftConversationState(
            ConversationEntity(
                id = id,
                moraId = moraId,
                title = "新对话",
                memoryEnabled = settings.value.memoryEnabled,
                memoryDepth = settings.value.memoryDepth.coerceIn(2, 30),
                createdAt = now,
                updatedAt = now,
            ),
        )
        chatError.value = null
        _destination.value = AppDestination.Chat(moraId, id)
    }

    fun selectModel(modelId: String) {
        val conversation = activeConversation.value ?: return
        updateActiveConversation(
            conversation.copy(modelOverride = modelId, updatedAt = System.currentTimeMillis()),
        )
    }

    fun toggleStreaming(enabled: Boolean) {
        viewModelScope.launch { container.settings.update { it.copy(streamingEnabled = enabled) } }
    }

    fun updateMemory(enabled: Boolean, depth: Int) {
        val conversation = activeConversation.value ?: return
        updateActiveConversation(
            conversation.copy(
                memoryEnabled = enabled,
                memoryDepth = depth.coerceIn(2, 30),
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    private fun updateActiveConversation(value: ConversationEntity) {
        if (pendingConversation.value?.let { it.conversation.id == value.id && !it.committed } == true) {
            pendingConversation.value = DraftConversationState(value)
        } else {
            viewModelScope.launch { repository.saveConversation(value) }
        }
    }

    fun sendMessage(input: String): Boolean {
        val text = input.trim()
        val conversation = activeConversation.value ?: return false
        val mora = activeMora.value ?: return false
        if (text.isBlank() || generationJob?.isActive == true) return false
        val apiKey = container.apiKeyStore.load()
        if (apiKey.isNullOrBlank()) {
            chatError.value = "请先点左上角头像配置并保存 DeepSeek API Key"
            return false
        }
        chatError.value = null
        generationJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val user = MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversation.id,
                parentId = conversation.selectedLeafMessageId,
                role = "user",
                content = text,
                createdAt = now,
                updatedAt = now,
            )
            val updatedConversation = conversation.copy(
                title = if (conversation.title == "新对话") text.replace('\n', ' ').take(26) else conversation.title,
                updatedAt = now,
            )
            repository.createConversationWithFirstMessage(updatedConversation, user)
            if (pendingConversation.value?.conversation?.id == conversation.id) {
                pendingConversation.value = DraftConversationState(
                    updatedConversation.copy(selectedLeafMessageId = user.id),
                    committed = true,
                )
            }
            generateAssistant(updatedConversation.copy(selectedLeafMessageId = user.id), mora, user.id, apiKey)
        }
        return true
    }

    /**
     * Re-submits an edited user message as a sibling branch. The original message and
     * its descendants remain untouched, so editing never destroys local history.
     */
    fun editUserMessage(message: ChatUiMessage, editedContent: String): Boolean {
        val text = editedContent
        val conversation = activeConversation.value ?: return false
        val mora = activeMora.value ?: return false
        if (message.role != MessageRole.USER || text.isBlank() || text.length > 50_000) return false
        if (generationJob?.isActive == true) return false
        val apiKey = container.apiKeyStore.load()
        if (apiKey.isNullOrBlank()) {
            chatError.value = "请先点左上角头像配置并保存 DeepSeek API Key"
            return false
        }
        chatError.value = null
        generationJob = viewModelScope.launch {
            val original = repository.getMessage(message.id)
            if (original == null || original.role != "user" || original.conversationId != conversation.id) {
                chatError.value = "原消息不存在，无法重新编辑发送"
                return@launch
            }
            val now = System.currentTimeMillis()
            val edited = MessageEntity(
                id = UUID.randomUUID().toString(),
                conversationId = conversation.id,
                parentId = original.parentId,
                role = "user",
                content = text,
                branchOrdinal = original.branchOrdinal + 1,
                createdAt = now,
                updatedAt = now,
            )
            // Register versions in chronological order: original first, then edited
            val branchGroupId = original.parentId ?: original.id
            // Register the original first if not already tracked (ensures index 0 = oldest)
            if (branchGraphStore.groupFor(original.id) == null) {
                branchGraphStore.registerVersion(branchGroupId, original.id, branchGroupId)
            }
            // Register the new edited version (appends after original)
            branchGraphStore.registerVersion(branchGroupId, edited.id, branchGroupId)
            // Persist branch state
            repository.saveBranchState(
                com.workflowai.gemora.core.data.entity.BranchStateEntity(
                    conversationId = conversation.id,
                    parentMessageId = branchGroupId,
                    activeVersionId = edited.id,
                    updatedAt = now,
                ),
            )
            val updatedConversation = conversation.copy(
                selectedLeafMessageId = edited.id,
                updatedAt = now,
            )
            repository.saveConversation(updatedConversation)
            repository.appendMessageAndSelect(edited)
            generateAssistant(updatedConversation, mora, edited.id, apiKey)
        }
        return true
    }

    private suspend fun generateAssistant(
        conversation: ConversationEntity,
        mora: MoraEntity,
        parentMessageId: String,
        apiKey: String,
    ) {
        val assistantId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val model = conversation.modelOverride ?: mora.defaultModel.ifBlank { settings.value.defaultModel }
        val assistant = MessageEntity(
            id = assistantId,
            conversationId = conversation.id,
            parentId = parentMessageId,
            role = "assistant",
            content = "",
            model = model,
            status = "streaming",
            createdAt = now + 1,
            updatedAt = now + 1,
        )
        repository.appendMessageAndSelect(assistant)
        activeAssistantId = assistantId
        isGenerating.value = true
        chatError.value = null
        val streamingEnabled = settings.value.streamingEnabled
        val parserOptions = ParserOptions(
            messageId = "${conversation.id}:$assistantId",
            detailsInitiallyExpanded = false,
        )
        var envelopeParser = ResponseEnvelopeParser(parserOptions)
        var latestSnapshot = envelopeParser.snapshot()
        var providerReasoningSeen = false
        var providerReasoningStartMs = 0L
        var providerReasoningEndMs = 0L
        var lastUiFrame = 0L
        var lastPersist = 0L

        fun fallbackSnapshot(
            text: String,
            base: ResponseEnvelopeSnapshot = latestSnapshot,
        ): ResponseEnvelopeSnapshot {
            val document = base.document.copy(
                nodes = listOf(
                    com.workflowai.gemora.core.model.render.PlainTextNode(
                        id = "$assistantId:fallback",
                        text = text,
                    ),
                ),
                fallbackText = text,
                isComplete = true,
            )
            return base.copy(document = document)
        }

        suspend fun publish(
            snapshot: ResponseEnvelopeSnapshot,
            status: MessageStatus,
            phaseOverride: GenerationPhase? = null,
            errorMessage: String? = null,
            persist: Boolean = false,
            renderVersion: Long = 0L,
        ) {
            val document = snapshot.document
            val visible = document.safeVisibleText()
            val phase = phaseOverride ?: snapshot.phase
            val templateText = if (phase == GenerationPhase.THINKING) snapshot.templateProcessText else ""
            val reasoningEnd = providerReasoningEndMs.takeIf { it > 0L }
                ?: if (status != MessageStatus.STREAMING && providerReasoningStartMs > 0L) {
                    System.currentTimeMillis()
                } else {
                    0L
                }
            streaming.value = streaming.value + (
                assistantId to StreamingOverlay(
                    rawFinalContent = visible,
                    rawVisibleContent = visible,
                    hasReasoning = providerReasoningSeen || phase == GenerationPhase.THINKING,
                    reasoningText = templateText,
                    reasoningStartMs = providerReasoningStartMs,
                    reasoningEndMs = reasoningEnd,
                    nodes = document.nodes,
                    document = document,
                    status = status,
                    modelId = model,
                    requestStartTime = now,
                    rawReasoningText = "",
                    rawContentText = visible,
                    displayReasoningText = templateText,
                    displayContentText = visible,
                    errorMessage = errorMessage,
                    renderMode = detectRenderMode(snapshot.visibleSource),
                    renderVersion = renderVersion,
                    generationPhase = phase,
                    copyText = RenderContextSerializer.copyText(document),
                )
            )
            if (persist) {
                repository.updateStreamingMessage(
                    assistantId,
                    visible,
                    PersistedRenderDocumentCodec.encode(document),
                    null,
                    reasoningDurationMs(
                        providerReasoningStartMs,
                        providerReasoningEndMs,
                        System.currentTimeMillis(),
                    ),
                    status.toPersistenceStatus(),
                    System.currentTimeMillis(),
                )
            }
        }

        try {
            val path = repository.selectedPath(conversation.id).filter { it.id != assistantId }
            val contextLimit = if (conversation.memoryEnabled) conversation.memoryDepth * 2 else 40
            val scopedPath = path.takeLast(contextLimit.coerceAtLeast(2))
            val structuredDocuments = scopedPath.asSequence()
                .filter { it.role == "assistant" }
                .mapNotNull { message ->
                    PersistedRenderDocumentCodec.decodeOrNull(message.renderDocumentJson)
                        ?.takeUnless(RenderDocument::isEmpty)
                        ?.let { message.id to it }
                }
                .toMap()
            val latestAssistantDocument = scopedPath.asReversed()
                .firstNotNullOfOrNull { structuredDocuments[it.id] }
            val contract = UiProtocolContractCompiler.compile(
                prompt = mora.prompt,
                latestControlMetadata = latestAssistantDocument?.controlMetadataText.orEmpty(),
                latestUserInput = scopedPath.lastOrNull { it.role == "user" }?.content.orEmpty(),
            )
            val protocolParserOptions = parserOptions.copy(allowedCustomTags = contract.customTags)
            envelopeParser = ResponseEnvelopeParser(protocolParserOptions)
            latestSnapshot = envelopeParser.snapshot()
            val historyMessages = scopedPath.map { message ->
                ApiMessage(
                    role = if (message.role == "user") ApiRole.USER else ApiRole.ASSISTANT,
                    content = if (message.role == "assistant") {
                        // Preserve safe color/style markup for every structured
                        // assistant turn. Flattening older turns to Room plain text
                        // made dialogue colors disappear later in long conversations.
                        structuredDocuments[message.id]
                            ?.let(RenderContextSerializer::serialize)
                            ?.ifBlank { null }
                            ?: message.content
                    } else {
                        message.content
                    },
                )
            }
            val memories = if (conversation.memoryEnabled) {
                repository.memoryContext(mora.id, conversation.memoryDepth)
            } else emptyList()
            val systemPrompt = buildString {
                append(mora.prompt)
                append(
                    "\n\n[客户端无损协议]\n" +
                        "忠实执行上方 Mora 提示词要求的全部输出，包括它明确要求的模板思考区、正文 UI、" +
                        "控制标记与尾部模块。模板思考区会在生成时临时显示，正文开始后由客户端隐藏，" +
                        "但会保留在复制、历史和下一轮上下文中。不得因其最终隐藏而省略。" +
                        "所有可见文字、颜文字、角色发言、类名、模块顺序、颜色、字重与进度值都必须完整延续。" +
                        "禁止 script、iframe、事件属性、javascript 链接或要求客户端执行代码。\n",
                )
                append(contract.promptReminder())
                if (contract.profile != PromptUiProfile.WECHAT) {
                    append(
                        "When the Mora assigns dialogue colors, use a safe fixed-color tag such as " +
                            "<font color=\"#FF1493\">dialogue</font>; narration stays uncolored and each character " +
                            "keeps the same color throughout the conversation.\n",
                    )
                }
                if (memories.isNotEmpty()) {
                    append("\n\n[本机记忆增强，仅作上下文参考]\n")
                    memories.forEachIndexed { index, memory ->
                        append("${index + 1}. ${SafeHtmlTextExtractor.extract(memory.content)}\n")
                    }
                }
            }
            val baseMessages = listOf(ApiMessage(ApiRole.SYSTEM, systemPrompt)) + historyMessages
            var eventIndex = 0
            suspend fun streamAttempt(
                messages: List<ApiMessage>,
                target: ResponseEnvelopeParser,
                repairing: Boolean,
            ): String? {
                val requestId = UUID.randomUUID().toString()
                activeRequestId = requestId
                var finishReason: String? = null
                val request = DeepSeekChatRequest(
                    requestId = requestId,
                    endpoint = settings.value.endpoint,
                    model = DeepSeekModel(model),
                    messages = messages,
                    thinkingEnabled = settings.value.thinkingEnabled || model == "deepseek-reasoner",
                    reasoningEffort = ReasoningEffort.HIGH,
                    maxTokens = settings.value.maxTokens,
                    temperature = settings.value.temperature.toDouble(),
                    topP = settings.value.topP.toDouble(),
                    presencePenalty = settings.value.presencePenalty.toDouble(),
                    frequencyPenalty = settings.value.frequencyPenalty.toDouble(),
                )
                container.deepSeek.streamChat(request, apiKey).collect { delta ->
                    delta.error?.let { throw IllegalStateException(it.message) }
                    delta.finishReason?.takeIf(String::isNotBlank)?.let { finishReason = it }
                    eventIndex++
                    if (delta.reasoning.isNotEmpty()) {
                        if (!providerReasoningSeen) providerReasoningStartMs = System.currentTimeMillis()
                        providerReasoningSeen = true
                    }
                    if (delta.content.isNotEmpty()) {
                        if (providerReasoningSeen && providerReasoningEndMs == 0L) {
                            providerReasoningEndMs = System.currentTimeMillis()
                        }
                        target.append(delta.content)
                    }
                    val tick = System.currentTimeMillis()
                    val targetSnapshot = target.snapshot()
                    if (!repairing) latestSnapshot = targetSnapshot
                    if (delta.done || (streamingEnabled && tick - lastUiFrame >= UI_STREAM_FRAME_MS)) {
                        publish(
                            snapshot = if (repairing) latestSnapshot else targetSnapshot,
                            status = MessageStatus.STREAMING,
                            phaseOverride = if (repairing) GenerationPhase.REPAIRING else null,
                            renderVersion = eventIndex.toLong(),
                        )
                        lastUiFrame = tick
                    }
                    if (!repairing && tick - lastPersist >= STREAM_PERSIST_MS) {
                        publish(targetSnapshot, MessageStatus.STREAMING, persist = true, renderVersion = eventIndex.toLong())
                        lastPersist = tick
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            PIPELINE_LOG_TAG,
                            "ENVELOPE_EVENT requestId=$requestId idx=$eventIndex " +
                                "content=${delta.content.length} providerReasoning=${delta.reasoning.length} " +
                                "received=${targetSnapshot.receivedCharacters} segments=${targetSnapshot.document.responseSegments.size} " +
                                "phase=${targetSnapshot.phase} repairing=$repairing",
                        )
                    }
                }
                if (providerReasoningSeen && providerReasoningEndMs == 0L) {
                    providerReasoningEndMs = System.currentTimeMillis()
                }
                return finishReason
            }

            var followUps = 0
            var attemptMessages = baseMessages
            var finishReason = streamAttempt(attemptMessages, envelopeParser, repairing = false)
            while (finishReason.isLengthFinishReason() && followUps < contract.maximumFollowUps) {
                followUps++
                val partial = envelopeParser.snapshot()
                attemptMessages = baseMessages + listOf(
                    ApiMessage(ApiRole.ASSISTANT, RenderContextSerializer.serialize(partial.document)),
                    ApiMessage(
                        ApiRole.USER,
                        "[客户端无损续写 $followUps/${contract.maximumFollowUps}] 上一输出因长度中断。" +
                            "从最后一个字符后的结构边界继续，只输出尚未完成的内容；不得重开根节点、重复已有气泡或省略尾部模块。",
                    ),
                )
                finishReason = streamAttempt(attemptMessages, envelopeParser, repairing = false)
            }

            var selectedSnapshot = envelopeParser.finish()
            var report = UiProtocolValidator.validate(
                contract = contract,
                document = selectedSnapshot.document,
                visibleSource = selectedSnapshot.visibleSource,
                finishReason = finishReason,
                rawCharacterCount = selectedSnapshot.receivedCharacters,
            )
            selectedSnapshot = selectedSnapshot.copy(
                document = selectedSnapshot.document.copy(validation = report, isComplete = true),
            )
            latestSnapshot = selectedSnapshot

            while (!report.isValid && followUps < contract.maximumFollowUps) {
                followUps++
                publish(
                    snapshot = latestSnapshot,
                    status = MessageStatus.STREAMING,
                    phaseOverride = GenerationPhase.REPAIRING,
                    renderVersion = eventIndex.toLong() + followUps,
                )
                val missing = buildList {
                    if (report.missingParticipants.isNotEmpty()) add("缺少发言角色：${report.missingParticipants.joinToString("、")}")
                    if (report.missingRoots.isNotEmpty()) add("缺少根节点：${report.missingRoots.joinToString("、")}")
                    if (report.missingModules.isNotEmpty()) add("缺少模块：${report.missingModules.joinToString("、")}")
                    addAll(report.notes)
                }.joinToString("；")
                val repairParser = ResponseEnvelopeParser(
                    protocolParserOptions.copy(messageId = "${conversation.id}:$assistantId:repair:$followUps"),
                )
                val repairMessages = baseMessages + listOf(
                    ApiMessage(ApiRole.ASSISTANT, RenderContextSerializer.serialize(selectedSnapshot.document)),
                    ApiMessage(
                        ApiRole.USER,
                        "[客户端结构修复 $followUps/${contract.maximumFollowUps}] 校验发现：$missing。" +
                            "请从头输出一份完整修正版，只输出 Mora 既定协议内容，不解释修复过程，不伪造提示词未要求的信息。",
                    ),
                )
                val repairFinishReason = streamAttempt(repairMessages, repairParser, repairing = true)
                var repairSnapshot = repairParser.finish()
                val repairReport = UiProtocolValidator.validate(
                    contract,
                    repairSnapshot.document,
                    repairSnapshot.visibleSource,
                    repairFinishReason,
                    repairSnapshot.receivedCharacters,
                )
                repairSnapshot = repairSnapshot.copy(
                    document = repairSnapshot.document.copy(validation = repairReport, isComplete = true),
                )
                if (repairReport.isValid || repairSnapshot.visibleSource.length > selectedSnapshot.visibleSource.length) {
                    selectedSnapshot = repairSnapshot
                    latestSnapshot = repairSnapshot
                    report = repairReport
                    finishReason = repairFinishReason
                }
                if (repairReport.isValid) break
                report = repairReport
            }

            if (selectedSnapshot.document.safeVisibleText().isBlank()) {
                val emptyText = if (providerReasoningSeen) {
                    "模型仅返回了供应商内部推理，未返回 Mora 模板正文。"
                } else {
                    "模型未返回可显示内容，请重试。"
                }
                val fallback = fallbackSnapshot(emptyText, selectedSnapshot)
                report = report.copy(isValid = false, notes = report.notes + "可见正文为空")
                selectedSnapshot = fallback.copy(
                    document = fallback.document.copy(validation = report),
                )
            }
            val finalStatus = if (report.isValid) MessageStatus.COMPLETE else MessageStatus.INCOMPLETE
            latestSnapshot = selectedSnapshot
            publish(
                snapshot = selectedSnapshot,
                status = finalStatus,
                phaseOverride = GenerationPhase.CONTENT,
                persist = true,
                renderVersion = eventIndex.toLong() + 100L,
            )
            if (BuildConfig.DEBUG) {
                Log.d(
                    PIPELINE_LOG_TAG,
                    "PROTOCOL_FINISH assistantId=$assistantId finishReason=$finishReason status=$finalStatus " +
                        "followUps=$followUps rawChars=${selectedSnapshot.receivedCharacters} " +
                        "segments=${selectedSnapshot.document.responseSegments.size} " +
                        "sourceMessages=${report.sourceMessageCount} renderedMessages=${report.renderedMessageCount} " +
                        "missingParticipants=${report.missingParticipants}",
                )
            }
        } catch (cancelled: CancellationException) {
            val stopped = runCatching { envelopeParser.finish() }.getOrElse { latestSnapshot }
                .let { if (it.document.safeVisibleText().isBlank()) fallbackSnapshot("生成已停止。", it) else it }
            latestSnapshot = stopped
            publish(stopped, MessageStatus.STOPPED, GenerationPhase.CONTENT, persist = true)
            throw cancelled
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            val failed = runCatching { envelopeParser.finish() }.getOrElse { latestSnapshot }
                .let {
                    if (it.document.safeVisibleText().isBlank()) {
                        fallbackSnapshot("生成失败：${error.message ?: "未知错误"}，请重试。", it)
                    } else {
                        it
                    }
                }
            latestSnapshot = failed
            publish(
                failed,
                MessageStatus.ERROR,
                GenerationPhase.CONTENT,
                errorMessage = error.message,
                persist = true,
            )
            chatError.value = error.message ?: "生成失败，请稍后重试"
        } finally {
            isGenerating.value = false
            activeRequestId = null
            activeAssistantId = null
        }
    }

    fun stopGeneration() {
        activeRequestId?.let(container.deepSeek::cancel)
        generationJob?.cancel()
        generationJob = null
    }

    fun retryMessage(message: ChatUiMessage) {
        if (generationJob?.isActive == true) return
        val apiKey = container.apiKeyStore.load()
        if (apiKey.isNullOrBlank()) {
            chatError.value = "请先配置 DeepSeek API Key"
            return
        }
        generationJob = viewModelScope.launch {
            val entity = repository.getMessage(message.id) ?: return@launch
            val parent = if (entity.role == "assistant") entity.parentId else entity.id
            if (parent == null) return@launch
            val conversation = repository.getConversation(entity.conversationId) ?: return@launch
            val mora = repository.getMora(conversation.moraId) ?: return@launch
            // Register retry as a new version in the branch group
            val branchGroupId = parent
            branchGraphStore.registerVersion(branchGroupId, message.id, parent)
            repository.saveConversation(
                conversation.copy(selectedLeafMessageId = parent, updatedAt = System.currentTimeMillis()),
            )
            generateAssistant(conversation.copy(selectedLeafMessageId = parent), mora, parent, apiKey)
        }
    }

    /** Switch to a specific version of a message and update the visible branch. */
    fun switchToVersion(messageId: String, targetVersionId: String) {
        val conversation = activeConversation.value ?: return
        val group = branchGraphStore.groupFor(messageId) ?: return
        if (targetVersionId !in group.versionIds) return
        viewModelScope.launch {
            branchGraphStore.switchToVersion(group.id, targetVersionId)
            // Persist the branch state
            repository.saveBranchState(
                com.workflowai.gemora.core.data.entity.BranchStateEntity(
                    conversationId = conversation.id,
                    parentMessageId = group.id,
                    activeVersionId = targetVersionId,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            // Walk forward from target version to find the leaf of its branch
            val allMsgs = repository.getMessagesForConversation(conversation.id)
            val leafId = findLeafForVersion(allMsgs, targetVersionId)
            repository.saveConversation(
                conversation.copy(selectedLeafMessageId = leafId, updatedAt = System.currentTimeMillis()),
            )
        }
    }

    /** Get version position (currentIndex, total) for display. */
    fun versionPosition(messageId: String): Pair<Int, Int>? = branchGraphStore.versionPosition(messageId)

    /** Get sibling version IDs for a message. */
    fun siblingVersions(messageId: String): List<String> = branchGraphStore.siblingVersions(messageId)

    /** Navigate to previous version of a message. */
    fun switchToPreviousVersion(messageId: String) {
        val prev = branchGraphStore.previousVersion(messageId) ?: return
        switchToVersion(messageId, prev)
    }

    /** Navigate to next version of a message. */
    fun switchToNextVersion(messageId: String) {
        val next = branchGraphStore.nextVersion(messageId) ?: return
        switchToVersion(messageId, next)
    }

    /** Follow chain from a message to find the leaf (latest descendant). */
    private fun findLeafForVersion(
        messages: List<com.workflowai.gemora.core.data.entity.MessageEntity>,
        startId: String,
    ): String {
        val byParent = messages.groupBy { it.parentId }
        var current = startId
        while (true) {
            val children = byParent[current].orEmpty().sortedBy { it.branchOrdinal }
            // Prefer the active version from branch store, or the last ordinal
            val activeChild = children.firstOrNull { child ->
                val group = branchGraphStore.groupFor(child.id)
                group != null && group.activeVersionId == child.id
            } ?: children.lastOrNull()
            if (activeChild == null) break
            current = activeChild.id
        }
        return current
    }

    fun branchFrom(message: ChatUiMessage) {
        val conversation = activeConversation.value ?: return
        viewModelScope.launch {
            repository.saveConversation(
                conversation.copy(selectedLeafMessageId = message.id, updatedAt = System.currentTimeMillis()),
            )
            chatError.value = null
        }
    }

    fun rememberMessage(message: ChatUiMessage) {
        val mora = activeMora.value ?: return
        val conversation = activeConversation.value ?: return
        val visibleText = message.document.safeVisibleText()
        if (visibleText.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.saveMemory(
                MemoryEntity(
                    id = UUID.randomUUID().toString(),
                    moraId = mora.id,
                    conversationId = conversation.id,
                    content = visibleText.take(4_000),
                    kind = "manual",
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }
    }

    fun toggleFold(nodeId: String, defaultExpanded: Boolean) {
        val transition = foldStateStore.toggle(nodeId, defaultExpanded)
        val messageId = chatMessages.value.firstOrNull { message ->
            nodeId == message.id ||
                nodeId.startsWith("${message.id}:") ||
                nodeId.contains(":${message.id}:")
        }?.id ?: when {
            nodeId.endsWith(":reasoning") -> nodeId.removeSuffix(":reasoning").substringAfterLast(':')
            else -> nodeId
                .substringBefore(":offset-")
                .substringBefore(":details:")
                .substringAfterLast(':')
        }
        Log.d(
            FOLD_LOG_TAG,
            "FOLD_CLICK conversationId=${activeConversation.value?.id.orEmpty()} " +
                "messageId=$messageId nodeId=$nodeId nodeKey=$nodeId " +
                "oldExpanded=${transition.oldExpanded} newExpanded=${transition.newExpanded} " +
                "triggerSource=user_click componentRecreated=false",
        )
        if (messageId.isNotBlank() && chatMessages.value.any { it.id == messageId }) {
            viewModelScope.launch {
                repository.saveFoldState(
                    FoldStateEntity(messageId, nodeId, transition.newExpanded, System.currentTimeMillis()),
                )
            }
        }
    }

    fun settingsDraft(): SettingsDraft = SettingsDraft(
        apiKey = container.apiKeyStore.load().orEmpty(),
        endpoint = settings.value.endpoint,
        defaultModel = settings.value.defaultModel,
        thinkingEnabled = settings.value.thinkingEnabled,
        memoryEnabled = settings.value.memoryEnabled,
        memoryDepth = settings.value.memoryDepth,
        detailsExpandedByDefault = settings.value.detailsExpandedByDefault,
        reducedMotion = settings.value.reducedMotion,
    )

    fun saveSettings(draft: SettingsDraft) {
        viewModelScope.launch {
            settingsWorking.value = true
            settingsStatus.value = null
            try {
                if (draft.apiKey.isBlank()) container.apiKeyStore.clear() else container.apiKeyStore.save(draft.apiKey)
                container.settings.update {
                    it.copy(
                        endpoint = draft.endpoint.trim(),
                        defaultModel = draft.defaultModel,
                        thinkingEnabled = draft.thinkingEnabled,
                        memoryEnabled = draft.memoryEnabled,
                        memoryDepth = draft.memoryDepth.coerceIn(2, 30),
                        detailsExpandedByDefault = draft.detailsExpandedByDefault,
                        reducedMotion = draft.reducedMotion,
                    )
                }
                settingsStatus.value = "成功：设置已安全保存在本机"
            } catch (error: Exception) {
                settingsStatus.value = "保存失败：${error.message ?: "未知错误"}"
            } finally {
                settingsWorking.value = false
            }
        }
    }

    fun clearApiKey() {
        container.apiKeyStore.clear()
        settingsStatus.value = "成功：API Key 已清除"
    }

    fun testConnection(draft: SettingsDraft) {
        viewModelScope.launch {
            settingsWorking.value = true
            settingsStatus.value = null
            try {
                val models = container.deepSeek.listModels(draft.endpoint, draft.apiKey)
                settingsStatus.value = "成功：已连接，可用模型 ${models.size} 个"
            } catch (error: Exception) {
                settingsStatus.value = "连接失败：${error.message ?: "请检查端点和 API Key"}"
            } finally {
                settingsWorking.value = false
            }
        }
    }

    private fun parseDocument(conversationId: String, messageId: String, content: String): RenderDocument {
        parsedCache[messageId]?.takeIf { it.content == content }?.let {
            return it.document
        }
        val parser = ResponseEnvelopeParser(
            ParserOptions(
                messageId = "$conversationId:$messageId",
                detailsInitiallyExpanded = false,
            ),
        )
        parser.append(content)
        val document = parser.finish().document
        parsedCache[messageId] = CachedDocument(content, document)
        return document
    }

    private fun parseNodes(conversationId: String, messageId: String, content: String): List<RenderNode> =
        parseDocument(conversationId, messageId, content).nodes

    private suspend fun seedIfEmpty() {
        if (moras.value.isNotEmpty()) return
        delay(120)
        if (moras.value.isNotEmpty()) return
        val now = System.currentTimeMillis()
        repository.saveMora(
            MoraEntity(
                id = "starter-story-partner",
                name = "故事搭档",
                description = "沉浸式角色扮演与剧情续写",
                prompt = DEFAULT_STORY_PROMPT,
                intro = "场景已经准备好了。告诉我你想进入怎样的世界，或直接写下第一句台词。",
                category = "角色",
                tagsJson = JSONArray(listOf("角色扮演", "剧情")).toString(),
                avatar = "✦",
                defaultModel = "deepseek-v4-pro",
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    /** A one-way non-destructive preference update for the new V4 Pro default. */
    private suspend fun upgradeLegacyDefaultModel() {
        val legacy = "deepseek-chat"
        val replacement = "deepseek-v4-pro"
        if (settings.value.defaultModel == legacy) {
            container.settings.update { it.copy(defaultModel = replacement) }
        }
        repository.replaceLegacyMoraDefault(legacy, replacement)
        if (settings.value.maxTokens <= 8_192) {
            container.settings.update { it.copy(maxTokens = 16_384) }
        }
    }

    companion object {
        private const val FOLD_LOG_TAG = "GemoraFoldState"
        private const val PIPELINE_LOG_TAG = "GemoraPipeline"
        private val SUBSCRIBED = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)
        private const val UI_STREAM_FRAME_MS = 32L
        private const val STREAM_PERSIST_MS = 700L
        private const val MAX_VISIBLE_PROTOCOL_SOURCE_LENGTH = 512_000
        private const val ENCODED_ACCORDION_MARKER = "&lt;details"
        private const val DEFAULT_STORY_PROMPT = """你是用户的沉浸式故事搭档。严格遵循用户给出的世界观、角色和剧情要求，由用户发起第一句话。\n\n输出规则：\n1. 剧情正文自然连贯，人物对白可使用 <font color=\"#FF1493\">对白</font>。\n2. 需要呈现记忆、角色或场景信息时，使用 <details><summary>标题</summary>内容</details>。\n3. 禁止输出 script、iframe、事件代码或要求客户端执行系统操作。\n4. 不替用户决定关键行动，在合适时提供清晰选项。"""

        /**
         * Strips hidden tags (think/analysis/reasoning, HTML comments) but preserves
         * the text content of all other tags. Used as an AST fallback when the
         * streaming parser produces empty nodes but raw content is non-empty.
         */
        private fun stripUnsupportedTagsKeepText(raw: String): String {
            // Remove HTML comments
            var result = raw.replace(Regex("<!--.*?-->", setOf(RegexOption.DOT_MATCHES_ALL)), "")
            // Remove <think>, <analysis>, <reasoning> blocks (with content)
            for (tag in listOf("think", "analysis", "reasoning")) {
                result = result.replace(
                    Regex("<$tag\\b[^>]*>.*?</$tag>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)),
                    "",
                )
            }
            return SafeHtmlTextExtractor.extract(result)
        }

        private fun detectRenderMode(content: String): String = when {
            content.contains("<chatpage", ignoreCase = true) -> "chatpage"
            content.contains("<statebar", ignoreCase = true) -> "statebar"
            content.contains(Regex("""(?is)<\s*/?\s*[a-z][^>]*>""")) -> "html"
            content.contains(Regex("""(?m)^(#{1,6}\s|[-*+]\s|\d+\.\s|```)|\*\*""")) -> "markdown"
            else -> "plain"
        }
    }
}

private fun <T : Any, R> Flow<T?>.flatMapLatestNullable(transform: (T) -> Flow<R>): Flow<R?> =
    flatMapLatest { value -> if (value == null) flowOf(null) else transform(value).map { it } }

private fun String.toMessageStatus(): MessageStatus = when (this) {
    "streaming" -> MessageStatus.STREAMING
    "truncated" -> MessageStatus.TRUNCATED
    "incomplete" -> MessageStatus.INCOMPLETE
    "error" -> MessageStatus.ERROR
    "stopped" -> MessageStatus.STOPPED
    else -> MessageStatus.COMPLETE
}

private fun MoraMediaStore.Kind.toCropKind(): ImageCropKind = when (this) {
    MoraMediaStore.Kind.AVATAR -> ImageCropKind.AVATAR
    MoraMediaStore.Kind.BACKGROUND -> ImageCropKind.BACKGROUND
}

private fun MessageStatus.toPersistenceStatus(): String = when (this) {
    MessageStatus.STREAMING -> "streaming"
    MessageStatus.TRUNCATED -> "truncated"
    MessageStatus.INCOMPLETE -> "incomplete"
    MessageStatus.ERROR -> "error"
    MessageStatus.STOPPED -> "stopped"
    MessageStatus.COMPLETE -> "complete"
}

internal fun messageStatusForFinishReason(finishReason: String?): MessageStatus = when (
    finishReason?.trim()?.lowercase()
) {
    "length", "max_tokens", "max_output_tokens" -> MessageStatus.TRUNCATED
    else -> MessageStatus.COMPLETE
}

private fun MoraEntity.toDraft(sessionId: String?): MoraDraft = MoraDraft(
    id = id,
    name = name,
    description = description,
    prompt = prompt,
    intro = intro,
    emoji = avatar.orEmpty().ifBlank { "✦" },
    category = category,
    tagsText = parseTags(tagsJson).joinToString(" "),
    modelId = defaultModel,
    avatarImagePath = avatarImagePath,
    avatarFocalX = avatarFocalX,
    avatarFocalY = avatarFocalY,
    avatarZoom = avatarZoom,
    backgroundImagePath = backgroundImagePath,
    backgroundFocalX = backgroundFocalX,
    backgroundFocalY = backgroundFocalY,
    backgroundZoom = backgroundZoom,
    backgroundOpacity = backgroundOpacity,
    assistantSurfaceOpacity = assistantSurfaceOpacity,
    mediaSessionId = sessionId,
)

private fun tagsJson(source: String): String = JSONArray(
    source.split(Regex("""[\s,，#]+"""))
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinctBy(String::lowercase)
        .take(20),
).toString()

private fun parseTags(source: String): List<String> = runCatching {
    val array = JSONArray(source)
    buildList { for (index in 0 until array.length()) add(array.optString(index)) }.filter(String::isNotBlank)
}.getOrDefault(emptyList())

private fun relativeTime(timestamp: Long?): String {
    if (timestamp == null || timestamp <= 0L) return ""
    val seconds = ((System.currentTimeMillis() - timestamp).coerceAtLeast(0L) / 1_000L)
    return when {
        seconds < 60 -> "刚刚"
        seconds < 3_600 -> "${seconds / 60} 分钟前"
        seconds < 86_400 -> "${seconds / 3_600} 小时前"
        else -> "${seconds / 86_400} 天前"
    }
}

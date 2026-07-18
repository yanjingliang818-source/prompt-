package com.workflowai.gemora.feature.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.workflowai.gemora.core.design.GemoraAvatar
import com.workflowai.gemora.core.design.MoraBackground
import com.workflowai.gemora.core.design.GemoraStatusChip
import com.workflowai.gemora.core.design.GemoraTheme
import com.workflowai.gemora.core.design.GemoraTopBar
import com.workflowai.gemora.core.design.ImeAwareTextField
import com.workflowai.gemora.core.model.MessageRole
import com.workflowai.gemora.core.model.MessageStatus
import com.workflowai.gemora.core.model.GenerationPhase
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.SummaryNode
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Immutable
data class ChatHeaderUi(
    val moraId: String,
    val name: String,
    val description: String,
    val emoji: String,
    val category: String,
    val tags: List<String>,
    val intro: String,
    val avatarImagePath: String? = null,
    val avatarFocalX: Float = 0.5f,
    val avatarFocalY: Float = 0.5f,
    val avatarZoom: Float = 1f,
    val backgroundImagePath: String? = null,
    val backgroundFocalX: Float = 0.5f,
    val backgroundFocalY: Float = 0.5f,
    val backgroundZoom: Float = 1f,
    val backgroundOpacity: Float = 0.28f,
    val assistantSurfaceOpacity: Float = 0.92f,
)

@Immutable
data class ChatUiMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    /** Clipboard projection; may include prompt-authored hidden template/process lanes. */
    val copyText: String = content,
    val hasReasoning: Boolean = false,
    val reasoningText: String = "",
    val reasoningDurationSec: Float = 0f,
    val isReasoningActive: Boolean = false,
    val nodes: List<RenderNode> = emptyList(),
    /** Parsed native document; an empty document represents an in-flight parse. */
    val document: RenderDocument = RenderDocument(),
    val status: MessageStatus = MessageStatus.COMPLETE,
    val generationPhase: GenerationPhase = GenerationPhase.CONTENT,
    val modelLabel: String? = null,
    /** 1-based current / total for branch version display. null if only one version. */
    val versionPosition: Pair<Int, Int>? = null,
)

@Immutable
data class HistoryConversationUi(
    val id: String,
    val title: String,
    val preview: String,
    val time: String,
    val selected: Boolean,
)

@Composable
fun ChatScreen(
    conversationId: String,
    header: ChatHeaderUi,
    messages: List<ChatUiMessage>,
    history: List<HistoryConversationUi>,
    modelId: String,
    memoryEnabled: Boolean,
    memoryDepth: Int,
    streamingEnabled: Boolean,
    onStreamingToggled: (Boolean) -> Unit,
    isGenerating: Boolean,
    onSend: (String) -> Boolean,
    onStop: () -> Unit,
    onBack: () -> Unit,
    onEditMora: () -> Unit,
    onNewConversation: () -> Unit,
    onOpenModelParameters: () -> Unit,
    onOpenHistory: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onMemoryChanged: (Boolean, Int) -> Unit,
    onCopyMessage: (ChatUiMessage) -> Unit,
    onRememberMessage: (ChatUiMessage) -> Unit,
    onRetryMessage: (ChatUiMessage) -> Unit,
    onEditUserMessage: (ChatUiMessage, String) -> Boolean,
    onPreviousVersion: (ChatUiMessage) -> Unit,
    onNextVersion: (ChatUiMessage) -> Unit,
    foldStates: Map<String, Boolean>,
    onFoldToggle: (nodeId: String, defaultExpanded: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    reducedMotion: Boolean = false,
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var historyExpanded by remember { mutableStateOf(false) }
    var modelExpanded by remember { mutableStateOf(false) }
    var memoryDialog by remember { mutableStateOf(false) }
    var newConversationConfirmation by rememberSaveable { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatUiMessage?>(null) }
    var autoFollow by rememberSaveable(conversationId) { mutableStateOf(true) }
    val latestMessages by rememberUpdatedState(messages)
    val latestAutoFollow by rememberUpdatedState(autoFollow)
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val nearBottom by remember(listState, messages.size) {
        derivedStateOf { listState.isNearBottom(messages.size) }
    }

    LaunchedEffect(conversationId) {
        autoFollow = true
        newConversationConfirmation = false
    }
    LaunchedEffect(conversationId, imeBottom) {
        if (imeBottom > 0 && latestAutoFollow && latestMessages.isNotEmpty()) {
            withFrameNanos { }
            listState.snapToEndAnchor(latestMessages.size)
        }
    }
    LaunchedEffect(conversationId, listState) {
        snapshotFlow {
            listState.isScrollInProgress to listState.isNearBottom(latestMessages.size)
        }
            .distinctUntilChanged()
            .collect { (scrolling, atBottom) ->
                if (scrolling && !atBottom) autoFollow = false
                if (atBottom) autoFollow = true
            }
    }
    LaunchedEffect(conversationId, listState) {
        snapshotFlow {
            val current = latestMessages
            val last = current.lastOrNull()
            listOf(
                current.size,
                last?.id,
                last?.content?.length,
                last?.hasReasoning,
                last?.status,
            )
        }
            .distinctUntilChanged()
            .conflate()
            .collect {
                // Coalesce multiple stream chunks into one layout-frame request.
                withFrameNanos { }
                val current = latestMessages
                if (latestAutoFollow && current.isNotEmpty() && !listState.isScrollInProgress) {
                    listState.snapToEndAnchor(current.size)
                }
            }
    }

    Box(modifier = modifier.fillMaxSize()) {
        MoraBackground(
            imagePath = header.backgroundImagePath,
            opacity = header.backgroundOpacity,
            focalX = header.backgroundFocalX,
            focalY = header.backgroundFocalY,
            zoom = header.backgroundZoom,
        )
        Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
            Column {
            GemoraTopBar(
                title = header.name,
                subtitle = modelLabel(modelId),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onEditMora) {
                        Icon(Icons.Outlined.Edit, contentDescription = "编辑产品")
                    }
                    IconButton(onClick = { newConversationConfirmation = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = "新建会话")
                    }
                    Box {
                        IconButton(onClick = { historyExpanded = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = "会话与模型选项")
                        }
                        DropdownMenu(
                            expanded = historyExpanded,
                            onDismissRequest = { historyExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("模型参数") },
                                leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                                onClick = {
                                    historyExpanded = false
                                    onOpenModelParameters()
                                },
                            )
                            HorizontalDivider()
                            if (history.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("暂无历史会话") },
                                    leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null) },
                                    enabled = false,
                                    onClick = {},
                                )
                            }
                            history.forEachIndexed { index, item ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                item.title,
                                                fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                            )
                                            Text(
                                                item.preview.ifBlank { "空会话" },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    },
                                    leadingIcon = if (index == 0) {
                                        { Icon(Icons.Outlined.History, contentDescription = null) }
                                    } else null,
                                    onClick = {
                                        historyExpanded = false
                                        onOpenHistory(item.id)
                                    },
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(item.time, style = MaterialTheme.typography.bodyMedium)
                                            IconButton(onClick = {
                                                historyExpanded = false
                                                onDeleteConversation(item.id)
                                            }) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete conversation")
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                },
            )
            AnimatedVisibility(
                visible = newConversationConfirmation,
                enter = if (reducedMotion) EnterTransition.None else expandVertically(tween(180)) + fadeIn(tween(140)),
                exit = if (reducedMotion) ExitTransition.None else shrinkVertically(tween(160)) + fadeOut(tween(120)),
            ) {
                NewConversationConfirmation(
                    onCancel = { newConversationConfirmation = false },
                    onConfirm = {
                        newConversationConfirmation = false
                        onNewConversation()
                    },
                )
            }
            }
            }
        },
        bottomBar = {
            ChatBottomBar(
                conversationId = conversationId,
                onSend = onSend,
                onStop = onStop,
                modelId = modelId,
                modelExpanded = modelExpanded,
                onModelExpanded = { modelExpanded = it },
                onSelectModel = onSelectModel,
                memoryEnabled = memoryEnabled,
                onMemoryClick = { memoryDialog = true },
                streamingEnabled = streamingEnabled,
                onStreamingToggled = onStreamingToggled,
                isGenerating = isGenerating,
                error = error,
            )
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (messages.isEmpty()) {
                ChatWelcome(header, Modifier.fillMaxSize())
            } else {
                MessageList(
                    conversationId = conversationId,
                    messages = messages,
                    listState = listState,
                    header = header,
                    onCopyMessage = onCopyMessage,
                    onRememberMessage = onRememberMessage,
                    onRetryMessage = onRetryMessage,
                    onEditUserMessage = { editingMessage = it },
                    onPreviousVersion = onPreviousVersion,
                    onNextVersion = onNextVersion,
                    foldStates = foldStates,
                    onFoldToggle = onFoldToggle,
                    reducedMotion = reducedMotion,
                    bottomPadding = 18.dp,
                    onAssistantContentHeightChanged = {
                        if (autoFollow) {
                            coroutineScope.launch {
                                withFrameNanos { }
                                listState.snapToEndAnchor(messages.size)
                            }
                        }
                    },
                )
            }
            AnimatedVisibility(
                visible = !nearBottom,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                FilledIconButton(onClick = {
                    if (messages.isNotEmpty()) {
                        coroutineScope.launch {
                            autoFollow = true
                            listState.snapToEndAnchor(messages.size)
                        }
                    }
                }) {
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "回到底部")
                }
            }
        }
    }

    if (memoryDialog) {
        MemoryDialog(
            enabled = memoryEnabled,
            depth = memoryDepth,
            onDismiss = { memoryDialog = false },
            onSave = { enabled, depth ->
                onMemoryChanged(enabled, depth)
                memoryDialog = false
            },
        )
    }

    editingMessage?.let { message ->
        MessageEditDialog(
            message = message,
            onDismiss = { editingMessage = null },
            onConfirm = { edited ->
                if (onEditUserMessage(message, edited)) {
                    editingMessage = null
                    true
                } else {
                    false
                }
            },
        )
    }
}
}

@Composable
private fun NewConversationConfirmation(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("new_chat_confirmation")
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = GemoraTheme.extraColors.subtleBrand,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("开始一段新对话？", style = MaterialTheme.typography.labelLarge)
                Text(
                    "发送第一句话后才会加入历史记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onCancel, modifier = Modifier.defaultMinSize(minHeight = 44.dp)) {
                Text("取消")
            }
            Surface(
                onClick = onConfirm,
                modifier = Modifier.defaultMinSize(minWidth = 76.dp, minHeight = 44.dp),
                shape = RoundedCornerShape(12.dp),
                color = Color.Transparent,
            ) {
                Box(
                    modifier = Modifier.background(GemoraTheme.brandBrush),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("确定", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ChatWelcome(header: ChatHeaderUi, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GemoraAvatar(
            emoji = header.emoji,
            modifier = Modifier.size(84.dp),
            contentDescription = header.name,
            imagePath = header.avatarImagePath,
            focalX = header.avatarFocalX,
            focalY = header.avatarFocalY,
            zoom = header.avatarZoom,
        )
        Spacer(Modifier.size(18.dp))
        Text(header.name, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.size(8.dp))
        Text(
            header.intro.ifBlank {
                header.description.ifBlank { "这个 Mora 已经准备好了。由你发送第一句话开始对话。" }
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            header.tags.take(3).forEach { GemoraStatusChip(it) }
        }
        Spacer(Modifier.size(12.dp))
        Text(
            "支持原生彩色对白、折叠信息面板、思考状态、记忆增强与剧情分支。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageList(
    conversationId: String,
    messages: List<ChatUiMessage>,
    listState: LazyListState,
    header: ChatHeaderUi,
    onCopyMessage: (ChatUiMessage) -> Unit,
    onRememberMessage: (ChatUiMessage) -> Unit,
    onRetryMessage: (ChatUiMessage) -> Unit,
    onEditUserMessage: (ChatUiMessage) -> Unit,
    onPreviousVersion: (ChatUiMessage) -> Unit,
    onNextVersion: (ChatUiMessage) -> Unit,
    foldStates: Map<String, Boolean>,
    onFoldToggle: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onAssistantContentHeightChanged: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("message_list"),
        state = listState,
        contentPadding = PaddingValues(
            start = 14.dp,
            top = 18.dp,
            end = 14.dp,
            bottom = bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp),  // v2.1.1: per-message spacing handled individually
    ) {
        items(messages, key = ChatUiMessage::id) { message ->
            if (message.role == MessageRole.USER) {
                UserMessage(message, onCopyMessage, onEditUserMessage, onPreviousVersion, onNextVersion)
            } else {
                AssistantMessage(
                    message = message,
                    header = header,
                    onCopy = onCopyMessage,
                    onRemember = onRememberMessage,
                    onRetry = onRetryMessage,
                    foldStates = foldStates,
                    onFoldToggle = onFoldToggle,
                    reducedMotion = reducedMotion,
                    onContentHeightChanged = onAssistantContentHeightChanged,
                )
            }
        }
        item(key = CHAT_END_ANCHOR_KEY) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .testTag(CHAT_END_ANCHOR_KEY),
            )
        }
    }
}

@Composable
private fun AssistantResponseSurface(
    opacity: Float,
    onSizeChanged: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { onSizeChanged() }
            .testTag("assistant_response_surface"),
        shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 6.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = opacity.coerceIn(0.6f, 1f)),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun UserMessage(
    message: ChatUiMessage,
    onCopy: (ChatUiMessage) -> Unit,
    onEdit: (ChatUiMessage) -> Unit,
    onPreviousVersion: (ChatUiMessage) -> Unit,
    onNextVersion: (ChatUiMessage) -> Unit,
) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Surface(
                modifier = Modifier.widthIn(max = maxWidth * 0.82f),
                shape = RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp),
                color = GemoraTheme.extraColors.userBubble,
            ) {
                Text(
                    message.content,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    color = GemoraTheme.extraColors.onUserBubble,
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SmallAction(Icons.Outlined.ContentCopy, "复制", onClick = { onCopy(message) })
            SmallAction(Icons.Outlined.Edit, "可编辑", onClick = { onEdit(message) })
            VersionSwitcher(
                message = message,
                onPrevious = { onPreviousVersion(message) },
                onNext = { onNextVersion(message) },
            )
        }
    }
}

@Composable
private fun AssistantMessage(
    message: ChatUiMessage,
    header: ChatHeaderUi,
    onCopy: (ChatUiMessage) -> Unit,
    onRemember: (ChatUiMessage) -> Unit,
    onRetry: (ChatUiMessage) -> Unit,
    foldStates: Map<String, Boolean>,
    onFoldToggle: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    onContentHeightChanged: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        GemoraAvatar(
            emoji = header.emoji,
            modifier = Modifier.size(40.dp),
            contentDescription = header.name,
            imagePath = header.avatarImagePath,
            focalX = header.avatarFocalX,
            focalY = header.avatarFocalY,
            zoom = header.avatarZoom,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header: role name + model label
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    header.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                if (!message.modelLabel.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        message.modelLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }

            // Prompt-authored process is transient UI; provider reasoning never
            // enters this text body and is represented only by status/duration.
            AnimatedVisibility(
                visible = message.generationPhase == GenerationPhase.THINKING || message.hasReasoning,
                enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(120)),
                exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(100)),
            ) {
                ReasoningPanel(
                    message = message,
                    foldStates = foldStates,
                    onFoldToggle = onFoldToggle,
                )
            }
            if (message.generationPhase == GenerationPhase.REPAIRING) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("正在校验并修复既定 UI 结构…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // The parsed native document is the only source of truth. Raw HTML
            // and raw SSE content are deliberately never used as an assistant
            // fallback.
            val document = message.document
            if (document.nodes.isNotEmpty() || document.fallbackText.isNotBlank()) {
                AssistantResponseSurface(
                    opacity = header.assistantSurfaceOpacity,
                    onSizeChanged = onContentHeightChanged,
                ) {
                    if (document.nodes.isNotEmpty()) {
                        NativeRichContent(
                            nodes = document.nodes,
                            foldStates = foldStates,
                            onFoldToggle = onFoldToggle,
                            reducedMotion = reducedMotion,
                        )
                    } else {
                        Text(
                            text = document.fallbackText,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.bodyLarge,
                            lineHeight = 28.sp,
                        )
                    }
                }
                LaunchedEffect(message.id, message.nodes) { onContentHeightChanged() }
            }

            if (message.status == MessageStatus.STREAMING) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (message.generationPhase == GenerationPhase.REPAIRING) "正在后台修复…" else "正在生成…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (message.status == MessageStatus.ERROR) {
                Text("生成中断，可点击重试", color = MaterialTheme.colorScheme.error)
            }
            if (message.status == MessageStatus.TRUNCATED) {
                Text(
                    "输出达到长度上限，已保留当前内容，可点击重试生成完整回答。",
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (message.status == MessageStatus.INCOMPLETE) {
                val report = message.document.validation
                val missing = buildList {
                    report?.missingParticipants?.takeIf(List<String>::isNotEmpty)?.let {
                        add("角色：${it.joinToString("、")}")
                    }
                    report?.missingRoots?.takeIf(List<String>::isNotEmpty)?.let {
                        add("根结构：${it.joinToString("、")}")
                    }
                    report?.missingModules?.takeIf(List<String>::isNotEmpty)?.let {
                        add("模块：${it.joinToString("、")}")
                    }
                }.joinToString("；")
                Text(
                    text = "输出未通过完整性校验，已保留全部有效内容。" +
                        missing.takeIf(String::isNotBlank)?.let { " 缺失：$it。" }.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            MessageActionSheet(
                showRetry = true,
                onCopy = {
                    onCopy(
                        message,
                    )
                },
                onRemember = { onRemember(message) },
                onRetry = { onRetry(message) },
                onEdit = null,
            )
        }
    }
}

@Composable
private fun ReasoningPanel(
    message: ChatUiMessage,
    foldStates: Map<String, Boolean>,
    onFoldToggle: (String, Boolean) -> Unit,
) {
    val foldKey = "${message.id}:reasoning"
    // The map is the sole expansion source.  A missing key follows the
    // DeepSeek default (open while generating, closed once visible content
    // exists); a user click writes the key and therefore survives recreation.
    val templateActive = message.generationPhase == GenerationPhase.THINKING && message.reasoningText.isNotBlank()
    val autoExpanded = templateActive
    val expanded = foldStates[foldKey] ?: autoExpanded
    val processScroll = rememberScrollState()

    LaunchedEffect(message.reasoningText, expanded) {
        if (expanded && message.reasoningText.isNotBlank()) {
            processScroll.animateScrollTo(processScroll.maxValue)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClick = {
                    onFoldToggle(foldKey, autoExpanded)
                },
            ),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Psychology,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    when {
                        templateActive -> "模板思维链（生成中）"
                        message.isReasoningActive ->
                            "正在思考 ${"%.1f".format(message.reasoningDurationSec)} 秒"
                        message.reasoningDurationSec > 0f ->
                            "已思考 ${"%.1f".format(message.reasoningDurationSec)} 秒"
                        else -> "接口思考"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) {
                        Icons.Outlined.KeyboardArrowDown
                    } else {
                        Icons.Outlined.ChevronRight
                    },
                    contentDescription = if (expanded) "收起" else "展开",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Expandable reasoning text
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(200)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(100)),
            ) {
                if (templateActive) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                    Text(
                        text = message.reasoningText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp)
                            .verticalScroll(processScroll)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 20.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReasoningStatus(status: MessageStatus) {
    Surface(
        modifier = Modifier.widthIn(min = 112.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Psychology,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                if (status == MessageStatus.STREAMING) "思考中…" else "思考完成",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun MessageActionSheet(
    showRetry: Boolean,
    onCopy: () -> Unit,
    onRemember: (() -> Unit)?,
    onRetry: (() -> Unit)?,
    onEdit: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SmallAction(Icons.Outlined.ContentCopy, "复制", onCopy)
        if (onRemember != null) SmallAction(Icons.Outlined.Memory, "记住", onRemember)
        if (showRetry && onRetry != null) SmallAction(Icons.Outlined.Refresh, "重试", onRetry)
        if (onEdit != null) SmallAction(Icons.Outlined.Edit, "可编辑", onEdit)
    }
}

@Composable
private fun MessageEditDialog(
    message: ChatUiMessage,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean,
) {
    var edited by rememberSaveable(message.id) { mutableStateOf(message.content) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑并重新发送") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ImeAwareTextField(
                    value = edited,
                    onValueChange = { edited = it },
                    label = "消息内容",
                    supportingText = "${edited.length} / 50000",
                    maxLength = 50_000,
                    minLines = 8,
                    maxLines = 16,
                    persistAcrossRecreation = true,
                )
                Text(
                    "确认后会从这条消息的位置建立新分支，原消息和旧回复仍会保留。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(edited) },
                enabled = edited.isNotBlank(),
            ) { Text("确认并发送") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun VersionSwitcher(
    message: ChatUiMessage,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val (current, total) = message.versionPosition ?: return
    // Force LTR so ChevronLeft is always on the left and ChevronRight on the right,
    // regardless of system locale or RTL auto-mirroring settings.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Previous version — left arrow, always "go back in time"
            IconButton(
                onClick = onPrevious,
                enabled = current > 1,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Outlined.ChevronLeft,
                    contentDescription = "上一版本",
                    modifier = Modifier.size(18.dp),
                    tint = if (current > 1) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                )
            }
            // Version counter, centered
            Text(
                text = "$current / $total",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            // Next version — right arrow, always "go forward in time"
            IconButton(
                onClick = onNext,
                enabled = current < total,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = "下一版本",
                    modifier = Modifier.size(18.dp),
                    tint = if (current < total) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                )
            }
        }
    }
}

@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ChatBottomBar(
    conversationId: String,
    onSend: (String) -> Boolean,
    onStop: () -> Unit,
    modelId: String,
    modelExpanded: Boolean,
    onModelExpanded: (Boolean) -> Unit,
    onSelectModel: (String) -> Unit,
    memoryEnabled: Boolean,
    onMemoryClick: () -> Unit,
    streamingEnabled: Boolean,
    onStreamingToggled: (Boolean) -> Unit,
    isGenerating: Boolean,
    error: String?,
) {
    Surface(
        modifier = Modifier
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .imePadding(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Model selector — gets all remaining width
                Box(modifier = Modifier.weight(1f)) {
                    AssistChip(
                        onClick = { onModelExpanded(true) },
                        modifier = Modifier.fillMaxWidth(),
                        label = {
                            Text(
                                modelLabel(modelId),
                                maxLines = 1,
                                fontSize = 13.sp,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Text("●", color = Color(0xFF32C76F), fontSize = 13.sp) },
                        trailingIcon = { Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                    DropdownMenu(
                        expanded = modelExpanded,
                        onDismissRequest = { onModelExpanded(false) },
                    ) {
                        listOf(
                            "deepseek-v4-flash" to "DeepSeek V4 Flash",
                            "deepseek-v4-pro" to "DeepSeek V4 Pro",
                            "deepseek-chat" to "DeepSeek V3.2 Chat",
                            "deepseek-reasoner" to "DeepSeek V3.2 Reasoner",
                        ).forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    onSelectModel(id)
                                    onModelExpanded(false)
                                },
                            )
                        }
                    }
                }
                // A compact, explicit display-mode control. The 44dp touch target is
                // larger than its visual footprint and it owns exactly one click path.
                Surface(
                    onClick = { onStreamingToggled(!streamingEnabled) },
                    modifier = Modifier
                        .defaultMinSize(minWidth = 58.dp, minHeight = 40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = if (streamingEnabled) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    } else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    contentColor = if (streamingEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            modifier = Modifier.size(8.dp),
                            shape = CircleShape,
                            color = if (streamingEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ) {}
                        Text("流式", maxLines = 1, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                // Compact memory button
                IconButton(
                    onClick = onMemoryClick,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Outlined.Memory,
                        contentDescription = "记忆设定",
                        modifier = Modifier.size(20.dp),
                        tint = if (memoryEnabled) GemoraTheme.extraColors.memory
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            ChatInput(
                stateKey = conversationId,
                onSend = onSend,
                onStop = onStop,
                isGenerating = isGenerating,
            )
            if (!error.isNullOrBlank()) {
                Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Text(
                "Gemora 可能会出错，请核对重要信息",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun ChatInput(
    stateKey: String,
    onSend: (String) -> Boolean,
    onStop: () -> Unit,
    isGenerating: Boolean,
) {
    var local by rememberSaveable(stateKey, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue("", TextRange.Zero))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicTextField(
                value = local,
                onValueChange = {
                    if (it.text.length <= 50_000) local = it
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                minLines = 1,
                maxLines = 6,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                decorationBox = { inner ->
                    Box {
                        if (local.text.isEmpty()) {
                            Text("发消息…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        inner()
                    }
                },
            )
            FilledIconButton(
                onClick = if (isGenerating) onStop else {
                    {
                        if (local.text.isNotBlank() && onSend(local.text)) {
                            local = TextFieldValue("", TextRange.Zero)
                        }
                    }
                },
                enabled = isGenerating || local.text.isNotBlank(),
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    if (isGenerating) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.Send,
                    contentDescription = if (isGenerating) "停止生成" else "发送",
                )
            }
        }
    }
}

@Composable
private fun MemoryDialog(
    enabled: Boolean,
    depth: Int,
    onDismiss: () -> Unit,
    onSave: (Boolean, Int) -> Unit,
) {
    var currentEnabled by rememberSaveable { mutableStateOf(enabled) }
    var currentDepth by rememberSaveable { mutableStateOf(depth.coerceIn(2, 30)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记忆设定") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("开启记忆增强", modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(currentEnabled, { currentEnabled = it })
                }
                Text(
                    "一轮包含用户输入和 AI 回复两条记录。较高深度会增加上下文消耗，默认 6 轮适合多数场景。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TextButton(onClick = { currentDepth = (currentDepth - 1).coerceAtLeast(2) }) { Text("−") }
                    Text("$currentDepth 轮", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { currentDepth = (currentDepth + 1).coerceAtMost(30) }) { Text("+") }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(currentEnabled, currentDepth) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun LazyListState.isNearBottom(endAnchorIndex: Int): Boolean {
    val last = layoutInfo.visibleItemsInfo.lastOrNull() ?: return true
    return last.index >= endAnchorIndex && last.offset + last.size <= layoutInfo.viewportEndOffset + 96
}

private suspend fun LazyListState.snapToEndAnchor(endAnchorIndex: Int) {
    if (layoutInfo.totalItemsCount <= endAnchorIndex) return
    if (layoutInfo.visibleItemsInfo.none { it.index == endAnchorIndex }) {
        requestScrollToItem(endAnchorIndex)
        withFrameNanos { }
    }
}

private const val CHAT_END_ANCHOR_KEY = "chat_end_anchor"

fun modelLabel(modelId: String): String = when (modelId) {
    "deepseek-v4-flash" -> "DeepSeek V4 Flash"
    "deepseek-v4-pro" -> "DeepSeek V4 Pro"
    "deepseek-reasoner" -> "DeepSeek V3.2 Reasoner"
    "deepseek-chat" -> "DeepSeek V3.2 Chat"
    else -> modelId
}

package com.workflowai.gemora

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workflowai.gemora.core.design.GemoraTheme
import com.workflowai.gemora.core.data.settings.MatrixSortDirection
import com.workflowai.gemora.core.data.settings.MatrixSortField
import com.workflowai.gemora.core.data.MoraMediaStore
import com.workflowai.gemora.core.model.ThemeMode
import com.workflowai.gemora.feature.chat.ChatScreen
import com.workflowai.gemora.feature.editor.MoraEditorScreen
import com.workflowai.gemora.feature.editor.MoraCropScreen
import com.workflowai.gemora.feature.matrix.MatrixScreen
import com.workflowai.gemora.feature.settings.ModelParametersDraft
import com.workflowai.gemora.feature.settings.ModelParametersScreen
import com.workflowai.gemora.feature.settings.SettingsScreen

@Composable
fun GemoraApp(viewModel: GemoraViewModel = viewModel()) {
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    val appSettings by viewModel.settings.collectAsStateWithLifecycle()

    BackHandler(enabled = destination !is AppDestination.Matrix) { viewModel.goBack() }

    GemoraTheme(mode = ThemeMode.SYSTEM) {
        AnimatedContent(
            targetState = destination,
            transitionSpec = {
                if (appSettings.reducedMotion) {
                    fadeIn(tween(90)) togetherWith fadeOut(tween(90))
                } else {
                    val profileEntering = targetState is AppDestination.Settings && initialState is AppDestination.Matrix
                    val profileLeaving = initialState is AppDestination.Settings && targetState is AppDestination.Matrix
                    if (profileEntering) {
                        (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(230, easing = FastOutSlowInEasing)) { width -> -width }) togetherWith
                            (fadeOut(tween(190)) +
                                slideOutHorizontally(tween(210, easing = FastOutSlowInEasing)) { width -> width / 6 })
                    } else if (profileLeaving) {
                        (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(210, easing = FastOutSlowInEasing)) { width -> width / 6 }) togetherWith
                            (fadeOut(tween(180)) +
                                slideOutHorizontally(tween(230, easing = FastOutSlowInEasing)) { width -> -width })
                    } else {
                    val initialDepth = initialState.navigationDepth()
                    val targetDepth = targetState.navigationDepth()
                    if (initialDepth == targetDepth) {
                        fadeIn(tween(150, easing = FastOutSlowInEasing)) togetherWith
                            fadeOut(tween(110))
                    } else {
                        val direction = if (targetDepth > initialDepth) 1 else -1
                        (fadeIn(tween(170, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { width ->
                                direction * (width / 12)
                            }) togetherWith
                            (fadeOut(tween(140)) +
                                slideOutHorizontally(tween(190, easing = FastOutSlowInEasing)) { width ->
                                    -direction * (width / 16)
                                })
                    }
                    }
                }
            },
            label = "GemoraPageTransition",
        ) { screen ->
            when (screen) {
            AppDestination.Matrix -> {
                val matrixItems by viewModel.matrixItems.collectAsStateWithLifecycle()
                MatrixScreen(
                    items = matrixItems,
                    onOpenMora = viewModel::openMora,
                    onCreateMora = viewModel::createMora,
                    onEditMora = viewModel::editMora,
                    onDeleteMora = viewModel::deleteMora,
                    onOpenProfile = viewModel::openSettings,
                    sortByCreatedAt = appSettings.matrixSortField == MatrixSortField.CREATED_AT,
                    newestFirst = appSettings.matrixSortDirection == MatrixSortDirection.NEWEST_FIRST,
                    onToggleSortField = viewModel::toggleMatrixSortField,
                    onToggleSortDirection = viewModel::toggleMatrixSortDirection,
                )
            }
            AppDestination.Settings -> {
                val settingsWorking by viewModel.settingsWorking.collectAsStateWithLifecycle()
                val settingsStatus by viewModel.settingsStatus.collectAsStateWithLifecycle()
                var draft by remember(screen) { mutableStateOf(viewModel.settingsDraft()) }
                LaunchedEffect(appSettings) {
                    if (!settingsWorking) {
                        val key = draft.apiKey
                        draft = viewModel.settingsDraft().copy(apiKey = key.ifBlank { viewModel.settingsDraft().apiKey })
                    }
                }
                SettingsScreen(
                    draft = draft,
                    onDraftChange = { draft = it },
                    onSave = { viewModel.saveSettings(draft) },
                    onTestConnection = { viewModel.testConnection(draft) },
                    onClearApiKey = {
                        draft = draft.copy(apiKey = "")
                        viewModel.clearApiKey()
                    },
                    onBack = viewModel::goBack,
                    status = settingsStatus,
                    isWorking = settingsWorking,
                )
            }
            is AppDestination.Editor -> {
                val editorDraft by viewModel.editorDraft.collectAsStateWithLifecycle()
                val editorSaving by viewModel.editorSaving.collectAsStateWithLifecycle()
                val editorError by viewModel.editorError.collectAsStateWithLifecycle()
                val reusableTags by viewModel.reusableTags.collectAsStateWithLifecycle()
                MoraEditorScreen(
                    draft = editorDraft,
                    onDraftChange = viewModel::updateEditorDraft,
                    onSave = viewModel::saveMora,
                    onBack = viewModel::goBack,
                    isSaving = editorSaving,
                    error = editorError,
                    suggestedTags = reusableTags,
                    onPickAvatar = { viewModel.stageEditorImage(MoraMediaStore.Kind.AVATAR, it) },
                    onPickBackground = { viewModel.stageEditorImage(MoraMediaStore.Kind.BACKGROUND, it) },
                    onEditAvatarCrop = { viewModel.editEditorImageCrop(MoraMediaStore.Kind.AVATAR) },
                    onEditBackgroundCrop = { viewModel.editEditorImageCrop(MoraMediaStore.Kind.BACKGROUND) },
                    onRemoveAvatar = { viewModel.removeEditorImage(MoraMediaStore.Kind.AVATAR) },
                    onRemoveBackground = { viewModel.removeEditorImage(MoraMediaStore.Kind.BACKGROUND) },
                )
            }
            is AppDestination.Crop -> {
                val crop by viewModel.imageCropDraft.collectAsStateWithLifecycle()
                crop?.let { value ->
                    MoraCropScreen(
                        draft = value,
                        onCancel = viewModel::cancelEditorCrop,
                        onApply = viewModel::applyEditorCrop,
                    )
                } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is AppDestination.Chat -> {
                val header by viewModel.chatHeader.collectAsStateWithLifecycle()
                val conversation by viewModel.activeConversation.collectAsStateWithLifecycle()
                val messages by viewModel.chatMessages.collectAsStateWithLifecycle()
                val history by viewModel.history.collectAsStateWithLifecycle()
                val foldStates by viewModel.foldStates.collectAsStateWithLifecycle()
                val generating by viewModel.isGenerating.collectAsStateWithLifecycle()
                val chatError by viewModel.chatError.collectAsStateWithLifecycle()
                val clipboard = LocalClipboardManager.current
                val currentHeader = header
                val currentConversation = conversation
                if (currentHeader == null || currentConversation == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val model = currentConversation.modelOverride
                        ?: viewModel.activeMora.value?.defaultModel
                        ?: appSettings.defaultModel
                    ChatScreen(
                        conversationId = screen.conversationId,
                        header = currentHeader,
                        messages = messages,
                        history = history,
                        modelId = model,
                        memoryEnabled = currentConversation.memoryEnabled,
                        memoryDepth = currentConversation.memoryDepth,
                        streamingEnabled = appSettings.streamingEnabled,
                        onStreamingToggled = viewModel::toggleStreaming,
                        isGenerating = generating,
                        onSend = viewModel::sendMessage,
                        onStop = viewModel::stopGeneration,
                        onBack = viewModel::goBack,
                        onEditMora = { viewModel.editMora(currentHeader.moraId) },
                        onNewConversation = viewModel::newConversation,
                        onOpenModelParameters = viewModel::openModelParameters,
                        onOpenHistory = viewModel::openConversation,
                        onDeleteConversation = viewModel::deleteConversation,
                        onSelectModel = viewModel::selectModel,
                        onMemoryChanged = viewModel::updateMemory,
                        onCopyMessage = { clipboard.setText(AnnotatedString(it.copyText)) },
                        onRememberMessage = viewModel::rememberMessage,
                        onRetryMessage = viewModel::retryMessage,
                        onEditUserMessage = viewModel::editUserMessage,
                        onPreviousVersion = { viewModel.switchToPreviousVersion(it.id) },
                        onNextVersion = { viewModel.switchToNextVersion(it.id) },
                        foldStates = foldStates,
                        onFoldToggle = viewModel::toggleFold,
                        error = chatError,
                        reducedMotion = appSettings.reducedMotion,
                    )
                }
            }
            is AppDestination.ModelParameters -> {
                var draft by remember(screen) {
                    mutableStateOf(viewModel.modelParametersDraft())
                }
                ModelParametersScreen(
                    draft = draft,
                    onDraftChange = { draft = it },
                    onSave = { viewModel.saveModelParameters(draft) },
                    onBack = viewModel::goBack,
                    reducedMotion = appSettings.reducedMotion,
                )
            }
        }
        }
    }
}

private fun AppDestination.navigationDepth(): Int = when (this) {
    AppDestination.Matrix -> 0
    AppDestination.Settings, is AppDestination.Editor, is AppDestination.Chat -> 1
    is AppDestination.Crop, is AppDestination.ModelParameters -> 2
}

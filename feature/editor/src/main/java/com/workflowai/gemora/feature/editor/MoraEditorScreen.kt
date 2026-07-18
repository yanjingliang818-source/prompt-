package com.workflowai.gemora.feature.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.workflowai.gemora.core.design.GemoraGradientButton
import com.workflowai.gemora.core.design.GemoraAvatar
import com.workflowai.gemora.core.design.GemoraTopBar
import com.workflowai.gemora.core.design.ImeAwareTextField
import com.workflowai.gemora.core.design.MoraBackground
import com.workflowai.gemora.core.model.Mora

@Immutable
data class MoraDraft(
    val id: String? = null,
    val name: String = "",
    val description: String = "",
    val prompt: String = "",
    val intro: String = "",
    val emoji: String = "✦",
    val category: String = "未分类",
    val tagsText: String = "",
    val modelId: String = "deepseek-v4-pro",
    val avatarImagePath: String? = null,
    val avatarFocalX: Float = 0.5f,
    val avatarFocalY: Float = 0.5f,
    val avatarZoom: Float = 1f,
    val backgroundImagePath: String? = null,
    val avatarImageRemoved: Boolean = false,
    val backgroundImageRemoved: Boolean = false,
    val backgroundFocalX: Float = 0.5f,
    val backgroundFocalY: Float = 0.5f,
    val backgroundZoom: Float = 1f,
    val backgroundOpacity: Float = 0.28f,
    val assistantSurfaceOpacity: Float = 0.92f,
    /** Ephemeral app-private staging session; never persisted to Room. */
    val mediaSessionId: String? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoraEditorScreen(
    draft: MoraDraft,
    onDraftChange: (MoraDraft) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    suggestedTags: List<String> = emptyList(),
    modifier: Modifier = Modifier,
    isSaving: Boolean = false,
    error: String? = null,
    onPickAvatar: (Uri) -> Unit = {},
    onPickBackground: (Uri) -> Unit = {},
    onEditAvatarCrop: () -> Unit = {},
    onEditBackgroundCrop: () -> Unit = {},
    onRemoveAvatar: () -> Unit = {},
    onRemoveBackground: () -> Unit = {},
) {
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onPickAvatar)
    }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onPickBackground)
    }
    val canSave = draft.name.isNotBlank() && draft.prompt.isNotBlank() &&
        draft.prompt.length <= Mora.MAX_PROMPT_LENGTH && !isSaving

    Scaffold(
        modifier = modifier.imePadding(),
        topBar = {
            GemoraTopBar(
                title = if (draft.id == null) "创建 Mora" else "编辑 Mora",
                subtitle = "提示词驱动的原生 AI 应用",
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ImeAwareTextField(
                    value = draft.emoji,
                    onValueChange = { onDraftChange(draft.copy(emoji = it.take(4))) },
                    modifier = Modifier.weight(0.28f),
                    label = "图标",
                    maxLength = 4,
                )
                ImeAwareTextField(
                    value = draft.name,
                    onValueChange = { onDraftChange(draft.copy(name = it)) },
                    modifier = Modifier.weight(0.72f),
                    label = "名称",
                    placeholder = "例如：故事搭档",
                    maxLength = 40,
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("产品头像与聊天背景", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        GemoraAvatar(
                            emoji = draft.emoji,
                            modifier = Modifier.size(72.dp),
                            contentDescription = draft.name,
                            imagePath = draft.avatarImagePath,
                            focalX = draft.avatarFocalX,
                            focalY = draft.avatarFocalY,
                            zoom = draft.avatarZoom,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                                    Text("选择头像")
                                }
                                if (!draft.avatarImagePath.isNullOrBlank()) {
                                    OutlinedButton(onClick = onEditAvatarCrop) { Text("调整裁剪") }
                                }
                            }
                            if (!draft.avatarImagePath.isNullOrBlank()) {
                                androidx.compose.material3.TextButton(onClick = onRemoveAvatar) { Text("恢复默认头像") }
                            }
                            Text("图片会以 1:1 头像裁切显示，未设置时继续使用 Emoji。", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp),
                    ) {
                        MoraBackground(
                            imagePath = draft.backgroundImagePath,
                            opacity = draft.backgroundOpacity,
                            focalX = draft.backgroundFocalX,
                            focalY = draft.backgroundFocalY,
                            zoom = draft.backgroundZoom,
                        )
                        Text(
                            "微信 / 状态面板预览",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { backgroundPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text("选择背景")
                        }
                        if (!draft.backgroundImagePath.isNullOrBlank()) {
                            OutlinedButton(onClick = onEditBackgroundCrop) { Text("调整裁剪") }
                            androidx.compose.material3.TextButton(onClick = onRemoveBackground) { Text("移除") }
                        }
                    }
                    Text("背景可见度 ${(draft.backgroundOpacity * 100).toInt()}%（只影响图片，不改变微信和其他 UI）")
                    Slider(
                        value = draft.backgroundOpacity,
                        onValueChange = { onDraftChange(draft.copy(backgroundOpacity = it)) },
                        valueRange = 0f..1f,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Text(
                        "AI 正文气泡可见度 ${(draft.assistantSurfaceOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        "只改变 AI 回复最外层底色，微信、论坛、状态面板和文字保持清晰。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(
                            alpha = draft.assistantSurfaceOpacity.coerceIn(0.6f, 1f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("AI 正文外框预览", style = MaterialTheme.typography.bodyLarge)
                            Surface(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text("内部结构化 UI 不受影响", modifier = Modifier.padding(10.dp))
                            }
                        }
                    }
                    Slider(
                        value = draft.assistantSurfaceOpacity,
                        onValueChange = { onDraftChange(draft.copy(assistantSurfaceOpacity = it)) },
                        valueRange = 0.6f..1f,
                    )
                }
            }
            ImeAwareTextField(
                value = draft.description,
                onValueChange = { onDraftChange(draft.copy(description = it)) },
                label = "简介",
                placeholder = "这个 Mora 能为你做什么？",
                maxLength = 240,
                minLines = 2,
                maxLines = 4,
            )
            ImeAwareTextField(
                value = draft.tagsText,
                onValueChange = { onDraftChange(draft.copy(tagsText = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = "标签",
                placeholder = "角色扮演 校园 长篇",
                supportingText = "可填多个，用空格分隔；下次创建时可直接点选复用",
                maxLength = 200,
            )
            if (suggestedTags.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestedTags, key = { "tag:$it" }) { tag ->
                        val current = draft.tagsText.split(Regex("""[\s,，#]+"""))
                            .map(String::trim).filter(String::isNotBlank)
                        FilterChip(
                            selected = current.any { it.equals(tag, true) },
                            onClick = {
                                if (current.none { it.equals(tag, true) }) {
                                    onDraftChange(draft.copy(tagsText = (current + tag).joinToString(" ")))
                                }
                            },
                            label = { Text("#$tag") },
                        )
                    }
                }
            }
            ModelSelector(
                selected = draft.modelId,
                onSelected = { onDraftChange(draft.copy(modelId = it)) },
            )
            ImeAwareTextField(
                value = draft.prompt,
                onValueChange = { onDraftChange(draft.copy(prompt = it)) },
                label = "系统提示词",
                placeholder = "写下角色设定、输出格式与互动规则……",
                supportingText = "${draft.prompt.length} / ${Mora.MAX_PROMPT_LENGTH} 字符",
                maxLength = Mora.MAX_PROMPT_LENGTH,
                minLines = 12,
                maxLines = 24,
            )
            ImeAwareTextField(
                value = draft.intro,
                onValueChange = { onDraftChange(draft.copy(intro = it)) },
                label = "未开始聊天时的功能介绍",
                placeholder = "只在用户发送第一句话之前显示，不会作为 AI 消息发送。",
                maxLength = 1_000,
                minLines = 3,
                maxLines = 8,
            )
            if (!error.isNullOrBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error)
            }
            GemoraGradientButton(
                text = if (isSaving) "保存中…" else "保存 Mora",
                onClick = onSave,
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "第一句话始终由用户发起。Mora 不会在新会话中自动发送开场消息。",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSelector(selected: String, onSelected: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val options = listOf(
        "deepseek-v4-flash" to "DeepSeek V4 Flash",
        "deepseek-v4-pro" to "DeepSeek V4 Pro",
        "deepseek-chat" to "DeepSeek V3.2 Chat",
        "deepseek-reasoner" to "DeepSeek V3.2 Reasoner",
    )
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
    ) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == selected }?.second ?: selected,
            onValueChange = {},
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(),
            readOnly = true,
            label = { Text("默认模型") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onSelected(id)
                        expanded = false
                    },
                )
            }
        }
    }
}

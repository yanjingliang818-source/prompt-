package com.workflowai.gemora.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.workflowai.gemora.core.design.GemoraGradientButton
import com.workflowai.gemora.core.design.GemoraTopBar
import com.workflowai.gemora.core.design.ImeAwareTextField

@Immutable
data class SettingsDraft(
    val apiKey: String = "",
    val endpoint: String = "https://api.deepseek.com",
    val defaultModel: String = "deepseek-v4-pro",
    val thinkingEnabled: Boolean = false,
    val memoryEnabled: Boolean = false,
    val memoryDepth: Int = 6,
    val detailsExpandedByDefault: Boolean = false,
    val reducedMotion: Boolean = false,
)

@Composable
fun SettingsScreen(
    draft: SettingsDraft,
    onDraftChange: (SettingsDraft) -> Unit,
    onSave: () -> Unit,
    onTestConnection: () -> Unit,
    onClearApiKey: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    status: String? = null,
    isWorking: Boolean = false,
) {
    var apiKeyVisible by rememberSaveable { mutableStateOf(false) }
    var showMemoryHelp by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.imePadding(),
        // The top bar owns the top/cutout inset. Scaffold only protects the
        // scrolling body from landscape side cutouts, avoiding doubled top space.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            GemoraTopBar(
                title = "我的设置",
                subtitle = "API 与本机偏好",
                onBack = onBack,
            )
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsSection("DeepSeek API") {
                ImeAwareTextField(
                    value = draft.apiKey,
                    onValueChange = { onDraftChange(draft.copy(apiKey = it)) },
                    label = "API Key",
                    placeholder = "sk-…",
                    maxLength = 512,
                    password = !apiKeyVisible,
                    persistAcrossRecreation = false,
                    trailingIcon = {
                        Row {
                            IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                                Icon(
                                    if (apiKeyVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (apiKeyVisible) "隐藏 API Key" else "显示 API Key",
                                )
                            }
                            if (draft.apiKey.isNotEmpty()) {
                                IconButton(onClick = onClearApiKey) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "清除 API Key")
                                }
                            }
                        }
                    },
                )
                Text(
                    "密钥使用 Android Keystore 加密，仅保存在本机，不进入聊天数据库或导出文件。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ImeAwareTextField(
                    value = draft.endpoint,
                    onValueChange = { onDraftChange(draft.copy(endpoint = it)) },
                    label = "API 端点",
                    placeholder = "https://api.deepseek.com",
                    maxLength = 500,
                    keyboardType = KeyboardType.Uri,
                )
                ModelChoice(draft.defaultModel) {
                    onDraftChange(draft.copy(defaultModel = it))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = onTestConnection,
                        enabled = draft.apiKey.isNotBlank() && !isWorking,
                        modifier = Modifier.weight(1f),
                    ) { Text(if (isWorking) "检测中…" else "测试连接") }
                    GemoraGradientButton(
                        text = "保存设置",
                        onClick = onSave,
                        enabled = !isWorking,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (!status.isNullOrBlank()) {
                    Text(
                        status,
                        color = if (status.startsWith("成功")) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.error,
                    )
                }
            }

            SettingsSection("对话偏好") {
                ToggleRow("默认开启深度思考", "仅显示思考状态，不展示模型内部思考内容", draft.thinkingEnabled) {
                    onDraftChange(draft.copy(thinkingEnabled = it))
                }
                ToggleRow("默认开启记忆增强", "每个会话仍可单独开关", draft.memoryEnabled) {
                    onDraftChange(draft.copy(memoryEnabled = it))
                }
                ImeAwareTextField(
                    value = draft.memoryDepth.toString(),
                    onValueChange = { value ->
                        value.filter(Char::isDigit).toIntOrNull()?.let {
                            onDraftChange(draft.copy(memoryDepth = it.coerceIn(2, 30)))
                        }
                    },
                    label = "默认记忆深度（2–30 轮）",
                    maxLength = 2,
                    keyboardType = KeyboardType.Number,
                )
                TextButton(onClick = { showMemoryHelp = true }) { Text("记忆深度如何计算？") }
                ToggleRow("减少动态效果", "缩短折叠和页面过渡动画", draft.reducedMotion) {
                    onDraftChange(draft.copy(reducedMotion = it))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showMemoryHelp) {
        AlertDialog(
            onDismissRequest = { showMemoryHelp = false },
            title = { Text("记忆设定") },
            text = {
                Text(
                    "一轮包含一条用户输入和一条 AI 回复。默认 6 轮适合多数角色扮演；提高深度会增加上下文消耗。关闭记忆不会删除已经保存的记录。",
                )
            },
            confirmButton = {
                Button(onClick = { showMemoryHelp = false }) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ToggleRow(title: String, description: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
private fun ModelChoice(selected: String, onSelected: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("默认模型", style = MaterialTheme.typography.labelLarge)
        listOf(
            "deepseek-v4-flash" to "V4 Flash",
            "deepseek-v4-pro" to "V4 Pro",
            "deepseek-chat" to "V3.2 Chat",
            "deepseek-reasoner" to "V3.2 Reasoner",
        ).chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (id, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = selected == id,
                        onClick = { onSelected(id) },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

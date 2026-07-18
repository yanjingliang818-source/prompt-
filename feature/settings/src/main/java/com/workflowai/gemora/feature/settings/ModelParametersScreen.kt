package com.workflowai.gemora.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.workflowai.gemora.core.design.GemoraGradientButton
import com.workflowai.gemora.core.design.GemoraLavender
import com.workflowai.gemora.core.design.GemoraTopBar
import kotlin.math.roundToInt

@Immutable
data class ModelParametersDraft(
    val temperature: Float = 0.7f,
    val topP: Float = 0.8f,
    val presencePenalty: Float = 0f,
    val frequencyPenalty: Float = 0f,
    val maxTokens: Int = 16_384,
) {
    fun normalized(): ModelParametersDraft = copy(
        temperature = temperature.coerceIn(0f, 2f),
        topP = topP.coerceIn(0f, 1f),
        presencePenalty = presencePenalty.coerceIn(-2f, 2f),
        frequencyPenalty = frequencyPenalty.coerceIn(-2f, 2f),
        maxTokens = maxTokens.coerceIn(256, 32_768),
    )
}

/**
 * Native model-generation controls. This screen intentionally avoids custom page
 * motion; the navigation host can therefore switch instantly when reducedMotion is true.
 */
@Composable
fun ModelParametersScreen(
    draft: ModelParametersDraft,
    onDraftChange: (ModelParametersDraft) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") reducedMotion: Boolean = false,
) {
    val normalized = draft.normalized()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            GemoraTopBar(
                title = "模型参数",
                subtitle = "调整当前会话的生成方式",
                onBack = onBack,
            )
        },
        bottomBar = {
            ModelParameterActions(
                onBack = onBack,
                onSave = onSave,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    ParameterSlider(
                        title = "温度",
                        valueLabel = normalized.temperature.oneDecimal(),
                        description = "数值越高，回答越随机、更有创造性。",
                        value = normalized.temperature,
                        valueRange = 0f..2f,
                        onValueChange = { onDraftChange(normalized.copy(temperature = it)) },
                    )
                    ParameterDivider()
                    ParameterSlider(
                        title = "Top P",
                        valueLabel = normalized.topP.oneDecimal(),
                        description = "控制候选词的概率范围，数值越高回答越多样。",
                        value = normalized.topP,
                        valueRange = 0f..1f,
                        onValueChange = { onDraftChange(normalized.copy(topP = it)) },
                    )
                    ParameterDivider()
                    ParameterSlider(
                        title = "存在惩罚",
                        valueLabel = normalized.presencePenalty.signedDecimal(),
                        description = "提高数值可鼓励模型引入尚未出现的新话题。",
                        value = normalized.presencePenalty,
                        valueRange = -2f..2f,
                        onValueChange = { onDraftChange(normalized.copy(presencePenalty = it)) },
                    )
                    ParameterDivider()
                    ParameterSlider(
                        title = "频率惩罚",
                        valueLabel = normalized.frequencyPenalty.signedDecimal(),
                        description = "提高数值可减少高频词句和已有表达的重复。",
                        value = normalized.frequencyPenalty,
                        valueRange = -2f..2f,
                        onValueChange = { onDraftChange(normalized.copy(frequencyPenalty = it)) },
                    )
                    ParameterDivider()
                    ParameterSlider(
                        title = "最大回复长度",
                        valueLabel = normalized.maxTokens.toString(),
                        description = "限制一次回答最多生成的 token 数。",
                        value = normalized.maxTokens.toFloat(),
                        valueRange = 256f..32_768f,
                        onValueChange = { value ->
                            val quantized = ((value / 256f).roundToInt() * 256).coerceIn(256, 32_768)
                            onDraftChange(normalized.copy(maxTokens = quantized))
                        },
                    )
                }
            }

            ParameterHelpCard()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ParameterSlider(
    title: String,
    valueLabel: String,
    description: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = GemoraLavender,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun ParameterDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ParameterHelpCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("参数说明", style = MaterialTheme.typography.titleMedium)
            HelpParagraph("温度与 Top P 都会改变内容的多样性，通常只需优先调整其中一项。")
            HelpParagraph("存在惩罚促进新话题；频率惩罚减少重复措辞。负数会产生相反倾向。")
            HelpParagraph("最大回复长度越大，单次请求可能使用更多 token，生成时间与费用也可能增加。")
            Text(
                text = "注意：不同模型支持的参数可能不同。发送请求时，Gemora 会仅提交当前模型明确支持的字段。",
                style = MaterialTheme.typography.bodyMedium,
                color = GemoraLavender,
            )
        }
    }
}

@Composable
private fun HelpParagraph(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ModelParameterActions(
    onBack: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text("取消")
            }
            GemoraGradientButton(
                text = "保存",
                onClick = onSave,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun Float.oneDecimal(): String = "%.2f".format(this)

private fun Float.signedDecimal(): String = "%.2f".format(this)

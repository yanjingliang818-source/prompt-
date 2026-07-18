package com.workflowai.gemora.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.workflowai.gemora.core.design.GemoraAvatar
import com.workflowai.gemora.core.design.GemoraGradientButton
import com.workflowai.gemora.core.design.GemoraLavender
import com.workflowai.gemora.core.design.GemoraTopBar
import com.workflowai.gemora.core.design.MoraBackground

enum class ImageCropKind { AVATAR, BACKGROUND }

@Immutable
data class ImageCropDraft(
    val kind: ImageCropKind,
    val imagePath: String,
    val focalX: Float = 0.5f,
    val focalY: Float = 0.5f,
    val zoom: Float = 1f,
)

/** App-owned, non-destructive crop editor. The original selected file is never rewritten. */
@Composable
fun MoraCropScreen(
    draft: ImageCropDraft,
    onCancel: () -> Unit,
    onApply: (ImageCropDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focalX by rememberSaveable(draft.imagePath) { mutableFloatStateOf(draft.focalX) }
    var focalY by rememberSaveable(draft.imagePath) { mutableFloatStateOf(draft.focalY) }
    var zoom by rememberSaveable(draft.imagePath) { mutableFloatStateOf(draft.zoom) }
    val avatar = draft.kind == ImageCropKind.AVATAR
    val aspect = if (avatar) 1f else 9f / 16f
    val maxZoom = if (avatar) 4f else 3f

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                GemoraTopBar(
                    title = if (avatar) "裁剪产品头像" else "裁剪聊天背景",
                    subtitle = if (avatar) "固定比例 1:1" else "固定比例 9:16",
                    onBack = onCancel,
                )
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            focalX = 0.5f
                            focalY = 0.5f
                            zoom = 1f
                        },
                    ) { Text("重置") }
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(0.8f)) {
                        Text("取消")
                    }
                    GemoraGradientButton(
                        text = "应用裁剪",
                        onClick = {
                            onApply(
                                draft.copy(
                                    focalX = focalX.coerceIn(0f, 1f),
                                    focalY = focalY.coerceIn(0f, 1f),
                                    zoom = zoom.coerceIn(1f, maxZoom),
                                ),
                            )
                        },
                        modifier = Modifier.weight(1.25f),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "拖动调整取景 · 双指缩放",
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val availableWidth = (maxWidth - 8.dp).coerceAtLeast(1.dp)
                val availableHeight = (maxHeight - 8.dp).coerceAtLeast(1.dp)
                val cropWidth = minOf(availableWidth, availableHeight * aspect)
                val cropHeight = cropWidth / aspect
                val shape = RoundedCornerShape(if (avatar) 24.dp else 18.dp)
                Box(
                    modifier = Modifier
                        .width(cropWidth)
                        .height(cropHeight)
                        .clip(shape)
                        .testTag("mora_crop_viewport")
                        .background(Color(0xFF17161D), shape)
                        .border(2.dp, GemoraLavender, shape)
                        .pointerInput(draft.imagePath) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(1f, maxZoom)
                                if (size.width > 0 && size.height > 0) {
                                    focalX = (focalX - pan.x / (size.width * zoom)).coerceIn(0f, 1f)
                                    focalY = (focalY - pan.y / (size.height * zoom)).coerceIn(0f, 1f)
                                }
                            }
                        },
                ) {
                    if (avatar) {
                        GemoraAvatar(
                            emoji = "✦",
                            modifier = Modifier.fillMaxSize(),
                            contentDescription = "头像裁剪预览",
                            imagePath = draft.imagePath,
                            focalX = focalX,
                            focalY = focalY,
                            zoom = zoom,
                        )
                    } else {
                        MoraBackground(
                            imagePath = draft.imagePath,
                            opacity = 1f,
                            focalX = focalX,
                            focalY = focalY,
                            zoom = zoom,
                        )
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val guide = Color.White.copy(alpha = 0.38f)
                        drawLine(guide, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1.dp.toPx())
                        drawLine(guide, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1.dp.toPx())
                        drawLine(guide, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1.dp.toPx())
                        drawLine(guide, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1.dp.toPx())
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "缩放 ${(zoom * 100).toInt()}% · 原图会保留，可随时重新裁剪",
                modifier = Modifier.padding(bottom = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

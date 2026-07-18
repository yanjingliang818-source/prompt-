package com.workflowai.gemora.feature.chat

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workflowai.gemora.core.design.GemoraDynamicUiTokens
import com.workflowai.gemora.core.model.render.AgeNode
import com.workflowai.gemora.core.model.render.ApartmentInfoCardNode
import com.workflowai.gemora.core.model.render.CardNode
import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.CodeBlockNode
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.ContainerDirection
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.DividerNode
import com.workflowai.gemora.core.model.render.FontWeight as NodeFontWeight
import com.workflowai.gemora.core.model.render.GenderNode
import com.workflowai.gemora.core.model.render.GenericCustomContainerNode
import com.workflowai.gemora.core.model.render.HeadingNode
import com.workflowai.gemora.core.model.render.IdentitySummaryNode
import com.workflowai.gemora.core.model.render.InlineTextStyle
import com.workflowai.gemora.core.model.render.LabeledFieldNode
import com.workflowai.gemora.core.model.render.LineBreakNode
import com.workflowai.gemora.core.model.render.ListNode
import com.workflowai.gemora.core.model.render.OpeningStatusNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.ProfileFieldGroupNode
import com.workflowai.gemora.core.model.render.ProfileNameNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.RemoteImageNode
import com.workflowai.gemora.core.model.render.RoomInfoItemNode
import com.workflowai.gemora.core.model.render.SectionTitleNode
import com.workflowai.gemora.core.model.render.SummaryNode
import com.workflowai.gemora.core.model.render.UserProfileCardNode
import com.workflowai.gemora.core.model.render.UserProfileRootNode
import com.workflowai.gemora.core.model.render.ViewpointHeaderNode
import com.workflowai.gemora.core.model.render.VisualStyle
import com.workflowai.gemora.core.model.render.plainText
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import kotlin.math.pow

/** Compatibility entry point used by ChatScreen. */
@Composable
fun NativeRichContent(
    nodes: List<RenderNode>,
    foldStates: Map<String, Boolean>,
    onFoldToggle: (nodeId: String, defaultExpanded: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
) = AiMessageRenderer(nodes, foldStates, onFoldToggle, modifier, reducedMotion)

/** Renders one AI message in source order using only native Compose nodes. */
@Composable
fun AiMessageRenderer(
    nodes: List<RenderNode>,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (nodeId: String, defaultExpanded: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = false,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RenderNodeColumn(
            nodes = nodes,
            foldStates = foldStates,
            onFoldChanged = onFoldChanged,
            reducedMotion = reducedMotion,
            sceneDetailsId = null,
        )
    }
}

@Composable
private fun RenderNodeColumn(
    nodes: List<RenderNode>,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        var index = 0
        while (index < nodes.size) {
            val node = nodes[index]
            if (node.isInline()) {
                val inline = mutableListOf<RenderNode>()
                while (index < nodes.size && nodes[index].isInline()) {
                    inline += nodes[index]
                    index++
                }
                RichInlineText(inline)
            } else {
                key(node.id) {
                    RenderUiNode(node, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
                index++
            }
        }
    }
}

/** Paragraph renderer that preserves a container-level `color` declaration. */
@Composable
private fun ParagraphRenderer(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val background = node.style.background?.let { Color(it.value) } ?: MaterialTheme.colorScheme.surface
    val defaultColor = node.style.foreground?.let { Color(it.value) }
        ?.let { contrastSafeForeground(it, background) }
        ?: MaterialTheme.colorScheme.onSurface
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        var index = 0
        while (index < node.children.size) {
            val child = node.children[index]
            if (child.isInline()) {
                val inline = buildList {
                    while (index < node.children.size && node.children[index].isInline()) {
                        add(node.children[index])
                        index++
                    }
                }
                RichInlineText(
                    nodes = inline,
                    defaultColor = defaultColor,
                    backgroundColor = background,
                )
            } else {
                key(child.id) {
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
                index++
            }
        }
    }
}

@Composable
private fun PlainSceneCard(text: String) {
    val tokens = GemoraDynamicUiTokens
    val shape = RoundedCornerShape(tokens.sceneCorner)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        shape = shape,
        color = tokens.sceneSurface,
        contentColor = tokens.sceneInk,
    ) {
        Column(Modifier.padding(tokens.scenePadding)) {
            StatusTextLines(
                text = text,
                textColor = tokens.sceneInk,
                labelColor = tokens.sceneLabel,
            )
        }
    }
}

private data class LegacySceneHeader(val header: String, val body: String)

private fun String.extractLegacySceneHeader(): LegacySceneHeader? {
    val normalized = compactVerticalWhitespace().trimStart()
    val markers = listOf("天气", "时间", "地点")
    if (markers.count(normalized::contains) < 2) return null
    val divider = Regex("\n[\\t ]*\n").find(normalized) ?: return null
    val header = normalized.substring(0, divider.range.first).trim()
    if (markers.count(header::contains) < 2) return null
    val body = normalized.substring(divider.range.last + 1).trimStart()
    return LegacySceneHeader(header, body)
}

@Composable
private fun RichInlineText(
    nodes: List<RenderNode>,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    defaultColor: Color = MaterialTheme.colorScheme.onSurface,
    backgroundColor: Color = MaterialTheme.colorScheme.surface,
) {
    Text(
        text = buildAnnotatedString {
            var lineBreakRun = 0
            nodes.forEach { node ->
                when (node) {
                    is PlainTextNode -> {
                        appendStyled(node.text.compactVerticalWhitespace(), null, node.style)
                        lineBreakRun = 0
                    }
                    is ColoredTextNode -> {
                        appendStyled(
                            node.text.compactVerticalWhitespace(),
                            contrastSafeForeground(Color(node.color.value), backgroundColor),
                            node.style,
                        )
                        lineBreakRun = 0
                    }
                    is LineBreakNode -> if (lineBreakRun++ < 2) append('\n')
                    else -> Unit
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        style = style.copy(lineHeight = 26.sp),
        color = defaultColor,
        softWrap = true,
    )
}

private fun contrastSafeForeground(foreground: Color, background: Color): Color {
    if (foreground == Color.Unspecified || contrastRatio(foreground, background) >= 4.5f) {
        return foreground
    }
    val target = if (relativeLuminance(background) > 0.5f) Color.Black else Color.White
    var low = 0f
    var high = 1f
    var best = target
    repeat(10) {
        val amount = (low + high) / 2f
        val candidate = Color(
            red = foreground.red + (target.red - foreground.red) * amount,
            green = foreground.green + (target.green - foreground.green) * amount,
            blue = foreground.blue + (target.blue - foreground.blue) * amount,
            alpha = foreground.alpha,
        )
        if (contrastRatio(candidate, background) >= 4.5f) {
            best = candidate
            high = amount
        } else {
            low = amount
        }
    }
    return best
}

private fun contrastRatio(first: Color, second: Color): Float {
    val a = relativeLuminance(first)
    val b = relativeLuminance(second)
    return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
}

private fun relativeLuminance(color: Color): Float {
    fun linear(channel: Float): Float =
        if (channel <= 0.04045f) channel / 12.92f
        else ((channel + 0.055f) / 1.055f).pow(2.4f)

    return 0.2126f * linear(color.red) +
        0.7152f * linear(color.green) +
        0.0722f * linear(color.blue)
}

private fun AnnotatedString.Builder.appendStyled(text: String, color: Color?, style: InlineTextStyle) {
    pushStyle(
        SpanStyle(
            color = color ?: Color.Unspecified,
            fontSize = style.fontSizeSp?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
            fontWeight = when (style.weight) {
                NodeFontWeight.NORMAL -> FontWeight.Normal
                NodeFontWeight.MEDIUM -> FontWeight.Medium
                NodeFontWeight.SEMIBOLD -> FontWeight.SemiBold
                NodeFontWeight.BOLD -> FontWeight.Bold
            },
            fontStyle = if (style.italic) FontStyle.Italic else FontStyle.Normal,
            textDecoration = if (style.underline) TextDecoration.Underline else TextDecoration.None,
        ),
    )
    append(text)
    pop()
}

@Composable
fun RenderUiNode(
    node: RenderNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    when (node) {
        is HeadingNode -> RichInlineText(
            nodes = node.children,
            style = when (node.level) {
                1 -> MaterialTheme.typography.headlineLarge
                2 -> MaterialTheme.typography.headlineSmall
                else -> MaterialTheme.typography.titleMedium
            },
        )
        is ListNode -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            node.items.forEachIndexed { index, item ->
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = if (node.ordered) "${index + 1}." else "•",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.width(8.dp))
                    RenderNodeColumn(
                        nodes = item.children,
                        foldStates = foldStates,
                        onFoldChanged = onFoldChanged,
                        modifier = Modifier.weight(1f),
                        reducedMotion = reducedMotion,
                        sceneDetailsId = sceneDetailsId,
                    )
                }
            }
        }
        is DividerNode -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            color = node.style.borderColor?.let { Color(it.value) }
                ?: MaterialTheme.colorScheme.outlineVariant,
        )
        is DetailsNode -> if (node.id == sceneDetailsId) {
            // The top scene card intentionally stays white, visible and non-collapsible.
            SceneCard(node, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
        } else {
            val foldKey = node.stableFoldKey()
            val expanded = currentFoldExpanded(node, foldStates)
            val renderedChildren = node.children.ifEmpty {
                listOf(
                    PlainTextNode(
                        id = "${node.id}:fallback",
                        text = "内容解析失败，请查看原始内容",
                    ),
                )
            }
            if (BuildConfig.DEBUG) {
                Log.d(
                    "GemoraFoldState",
                    "FOLD_RENDER nodeId=${node.id} expanded=$expanded " +
                        "childrenCount=${renderedChildren.size} " +
                        "childTypes=${renderedChildren.joinToString { it::class.simpleName.orEmpty() }}",
                )
            }
            TailDetailsCard(
                node = node,
                expanded = expanded,
                onToggle = { onFoldChanged(foldKey, node.initiallyExpanded) },
            ) {
                RenderNodeColumn(
                    nodes = renderedChildren,
                    foldStates = foldStates,
                    onFoldChanged = onFoldChanged,
                    reducedMotion = reducedMotion,
                    sceneDetailsId = sceneDetailsId,
                )
            }
        }
        is CodeBlockNode -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
        ) {
            Text(
                text = node.text,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        is CardNode -> StyledContainer(node.style, defaultSurface = true) {
            RenderNodeColumn(
                nodes = node.children,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        }
        is ChatBubbleNode -> WechatChatRenderer(
            node = node,
            foldStates = foldStates,
            onFoldChanged = onFoldChanged,
            reducedMotion = reducedMotion,
            sceneDetailsId = sceneDetailsId,
        )
        is ContainerNode -> {
            val semanticRole = SemanticUiRoleResolver.resolve(node)
            if ("ui-frame" in node.classNames) {
            SceneFrameRenderer(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("scene-header" in node.classNames) {
            SceneHeaderRenderer(node)
        } else if ("story-content" in node.classNames) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                node.children.forEach { child ->
                    key(child.id) {
                        RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                    }
                }
            }
        } else if ("paragraph" in node.classNames) {
            ParagraphRenderer(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("scene-summary" in node.classNames) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFF3F0FA),
            ) {
                RichInlineText(
                    nodes = node.children,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 23.sp),
                )
            }
        } else if ("header-row" in node.classNames) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                node.children.forEach { child ->
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        } else if ("tag" in node.classNames) {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = Color(0xFFECE8F5),
            ) {
                RichInlineText(
                    nodes = node.children,
                    style = MaterialTheme.typography.labelLarge.copy(lineHeight = 20.sp),
                )
            }
        } else if ("info-grid" in node.classNames || "info-item" in node.classNames) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                node.children.forEach { child ->
                    if ("info-item" in node.classNames) {
                        RichInlineText(
                            listOf(child),
                            MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        )
                    } else {
                        RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                    }
                }
            }
        } else if ("wx-sec" in node.classNames) {
            StateSectionCard(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("wx-stit" in node.classNames) {
            SectionTitleText(node.plainText())
        } else if ("wx-nrow" in node.classNames) {
            StateFieldContainer(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("wx-npc" in node.classNames) {
            StateNpcCard(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("wx-mem-tit" in node.classNames) {
            SectionTitleText(node.plainText())
        } else if ("wx-mem-item" in node.classNames) {
            MemoryEntryText(node.plainText())
        } else if ("wx-nhd" in node.classNames) {
            RichInlineText(
                nodes = node.children,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            )
        } else if ("wx-fav" in node.classNames) {
            StructuredProgressRenderer(node)
        } else if ("wx-bar" in node.classNames || "wx-bar-in" in node.classNames) {
            // The parent wx-fav renders the progress track as one native component.
            Unit
        } else if ("char-card" in node.classNames || "char-section" in node.classNames) {
            CharacterSectionRenderer(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("grid-item" in node.classNames || "key" in node.classNames || "val" in node.classNames) {
            KeyValueRenderer(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if (semanticRole != SemanticUiRole.GENERIC) {
            SemanticContainerRenderer(
                node = node,
                role = semanticRole,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("wechat-chat" in node.classNames || "chatpage" in node.classNames) {
            WechatChatRenderer(
                node = node,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        } else if ("wx-header" in node.classNames) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFFAFAFA),
            ) {
                Text(
                    text = node.plainText().trim().ifBlank { "聊天" },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    color = Color(0xFF1F1F1F),
                    fontSize = 18.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        } else if ("wx-time" in node.classNames) {
            Text(
                text = node.plainText().trim(),
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF8C8C8C),
                fontSize = 12.sp,
                lineHeight = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        } else if ("wx-typing" in node.classNames) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.86f),
            ) {
                Text(
                    text = node.plainText().trim().ifBlank { "正在输入…" },
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    color = Color(0xFF8A8A8A),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        } else if ("wx-frame" in node.classNames || "wx-body" in node.classNames || "wx-col" in node.classNames) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if ("wx-body" in node.classNames) 12.dp else 4.dp),
            ) {
                node.children.forEach { child ->
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        } else if ("wx-nrow" in node.classNames || "wx-npc" in node.classNames || "wx-sec" in node.classNames) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFFFFFBF3),
            ) {
                RenderNodeColumn(
                    nodes = node.children,
                    foldStates = foldStates,
                    onFoldChanged = onFoldChanged,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    reducedMotion = reducedMotion,
                    sceneDetailsId = sceneDetailsId,
                )
            }
        } else if ("chat-time" in node.classNames) {
            Text(
                text = node.plainText().trim(),
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF8A8A8A),
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        } else if ("chat-header" in node.classNames) {
            Text(
                text = node.plainText().trim(),
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF202020),
                fontSize = 15.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        } else if (node.direction == ContainerDirection.HORIZONTAL) {
            // v2.1.1: Don't force equal-width columns with weight(1f).
            // Each child takes its natural width; wrap if needed.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                node.children.forEach { child ->
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        } else {
            StyledContainer(node.style) {
                RenderNodeColumn(
                    nodes = node.children,
                    foldStates = foldStates,
                    onFoldChanged = onFoldChanged,
                    reducedMotion = reducedMotion,
                    sceneDetailsId = sceneDetailsId,
                )
            }
        }
        }
        is SummaryNode -> RichInlineText(node.children, MaterialTheme.typography.titleMedium)
        is PlainTextNode, is ColoredTextNode, is LineBreakNode -> RichInlineText(listOf(node))
        // Images are only emitted for HTTPS avatar sources and are consumed by
        // WechatChatRenderer. A standalone image must never create an empty or
        // executable web-like surface.
        is RemoteImageNode -> Unit
        // ── Opening status ─────────────────────────────────────────────
        is OpeningStatusNode -> OpeningStatusCard(node)
        // ── Custom UI DSL nodes ────────────────────────────────────────
        is UserProfileRootNode -> StyledContainer(node.style) {
            RenderNodeColumn(
                nodes = node.children,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        }
        is UserProfileCardNode -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = GemoraDynamicUiTokens.sceneSurface,
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                node.children.forEach { child ->
                    key(child.id) {
                        RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                    }
                }
            }
        }
        is ViewpointHeaderNode -> Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            node.children.forEach { child ->
                key(child.id) {
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        }
        is IdentitySummaryNode -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            node.children.forEach { child ->
                key(child.id) {
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        }
        is ProfileNameNode -> Text(
            text = node.text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        is GenderNode -> Text(
            text = node.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        is AgeNode -> Text(
            text = node.text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        is ProfileFieldGroupNode -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            node.children.forEach { child ->
                key(child.id) {
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        }
        is LabeledFieldNode -> {
            val label = node.label
            if (label != null) {
                val presentation = EmojiPresentationResolver.field(label)
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Text(
                            text = presentation.emoji,
                            modifier = Modifier.width(25.dp),
                            fontSize = GemoraDynamicUiTokens.fieldTextSize,
                            lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
                        )
                        Text(
                            text = "${presentation.label}：",
                            modifier = Modifier.weight(1f),
                            color = GemoraDynamicUiTokens.sceneLabel,
                            fontSize = GemoraDynamicUiTokens.fieldTextSize,
                            lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Column(Modifier.fillMaxWidth().statusValueIndent()) {
                        node.children.forEach { child ->
                            RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                        }
                    }
                }
            } else {
                RenderNodeColumn(
                    nodes = node.children,
                    foldStates = foldStates,
                    onFoldChanged = onFoldChanged,
                    reducedMotion = reducedMotion,
                    sceneDetailsId = sceneDetailsId,
                )
            }
        }
        is ApartmentInfoCardNode -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = GemoraDynamicUiTokens.sceneSurface,
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                node.children.forEach { child ->
                    key(child.id) {
                        RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                    }
                }
            }
        }
        is SectionTitleNode -> SectionTitleText(node.text)
        is RoomInfoItemNode -> Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            node.children.forEach { child ->
                key(child.id) {
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        }
        is GenericCustomContainerNode -> StyledContainer(node.style) {
            RenderNodeColumn(
                nodes = node.children,
                foldStates = foldStates,
                onFoldChanged = onFoldChanged,
                reducedMotion = reducedMotion,
                sceneDetailsId = sceneDetailsId,
            )
        }
    }
}

@Composable
private fun SceneFrameRenderer(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF0EEF6),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            node.children.forEach { child ->
                key(child.id) {
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        }
    }
}

@Composable
private fun SceneHeaderRenderer(node: ContainerNode) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            node.children.forEach { child ->
                when {
                    child is ContainerNode && "header-row" in child.classNames -> {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            child.children.forEach { tag ->
                                SceneTag(tag.plainText())
                            }
                        }
                    }
                    child is ContainerNode && "info-grid" in child.classNames -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            child.children.forEach { item ->
                                Text(
                                    text = item.plainText().trim(),
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFF3E3745),
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                )
                            }
                        }
                    }
                    child is ContainerNode && "scene-summary" in child.classNames -> {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF4F1F9),
                        ) {
                            Text(
                                text = child.plainText().trim(),
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                color = Color(0xFF4D4555),
                                fontSize = 13.5.sp,
                                lineHeight = 21.sp,
                            )
                        }
                    }
                    else -> Text(
                        text = child.plainText().trim(),
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF3E3745),
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun SceneTag(text: String) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = Color(0xFFEDE8F8),
    ) {
        Text(
            text = text.trim(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            color = Color(0xFF4B3B69),
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StateSectionCard(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val titleNode = node.children.firstOrNull { it is ContainerNode && "wx-stit" in it.classNames }
    val title = titleNode?.plainText()?.trim().orEmpty().ifBlank { "状态分组" }
    val titlePresentation = EmojiPresentationResolver.section(title)
    val content = node.children.filterNot { it.id == titleNode?.id }
    val key = "${node.id}:section"
    val expanded = foldStates[key] ?: true
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, GemoraDynamicUiTokens.tailOuterBorder, RoundedCornerShape(14.dp))
            .padding(4.dp)
            .border(1.dp, GemoraDynamicUiTokens.tailInnerBorder, RoundedCornerShape(11.dp))
            .background(GemoraDynamicUiTokens.tailSurface, RoundedCornerShape(11.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onFoldChanged(key, true) }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${titlePresentation.emoji} ${titlePresentation.label}",
                modifier = Modifier.weight(1f),
                color = GemoraDynamicUiTokens.tailTitle,
                fontSize = GemoraDynamicUiTokens.sectionTitleSize,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = GemoraDynamicUiTokens.tailArrow,
            )
        }
        if (expanded) {
            DashedPinkDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                content.forEach { child ->
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
            }
        }
    }
}

@Composable
private fun StateFieldContainer(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val parts = node.children.map { it.plainText() }.filter(String::isNotBlank)
    val labelNode = node.children.firstOrNull {
        it is PlainTextNode && it.style.weight == NodeFontWeight.BOLD
    }
    val label = labelNode?.plainText()?.trim()
    val value = if (label != null) {
        node.plainText().removePrefix(label).trim()
    } else {
        node.plainText().trim()
    }
    if (!label.isNullOrBlank() && value.isNotBlank()) {
        StatusFieldRow(label, value, GemoraDynamicUiTokens.tailInk, GemoraDynamicUiTokens.tailTitle)
    } else {
        RenderNodeColumn(node.children, foldStates, onFoldChanged, Modifier.fillMaxWidth(), reducedMotion, sceneDetailsId)
    }
}

@Composable
private fun StateNpcCard(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        color = Color(0xFFFFFBF3),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val header = node.children.firstOrNull { it is ContainerNode && "wx-nhd" in it.classNames }
            if (header is ContainerNode) {
                val name = header.findContainerClass("wx-nname")?.plainText()?.trim().orEmpty()
                val mood = header.findContainerClass("wx-nmood")?.plainText()?.trim().orEmpty()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WechatAvatar(name.take(1).ifBlank { "•" }, header.findRemoteAvatar()?.url)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = name.ifBlank { header.plainText().trim() },
                            color = GemoraDynamicUiTokens.tailInk,
                            fontSize = GemoraDynamicUiTokens.fieldTextSize,
                            lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (mood.isNotBlank()) {
                            Text(
                                text = mood,
                                color = GemoraDynamicUiTokens.tailMutedInk,
                                fontSize = GemoraDynamicUiTokens.secondaryTextSize,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }
            } else {
                node.children.forEach { child ->
                    RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                }
                return@Column
            }
            node.children.filterNot { it.id == header.id }.forEach { child ->
                RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
            }
        }
    }
}

@Composable
private fun SectionTitleText(text: String) {
    val presentation = EmojiPresentationResolver.section(text)
    Text(
        text = "${presentation.emoji} ${presentation.label}",
        modifier = Modifier.fillMaxWidth(),
        color = GemoraDynamicUiTokens.tailTitle,
        fontSize = GemoraDynamicUiTokens.sectionTitleSize,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun MemoryEntryText(text: String) {
    Text(
        text = text.trim(),
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        color = GemoraDynamicUiTokens.tailInk,
        fontSize = GemoraDynamicUiTokens.fieldTextSize,
        lineHeight = 23.sp,
        softWrap = true,
    )
}

@Composable
private fun CharacterSectionRenderer(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        node.children.forEach { child ->
            RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
        }
    }
}

@Composable
private fun KeyValueRenderer(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    if ("key" in node.classNames || "val" in node.classNames) {
        Text(
            text = node.plainText().trim(),
            modifier = Modifier.fillMaxWidth(),
            color = if ("key" in node.classNames) GemoraDynamicUiTokens.tailTitle else GemoraDynamicUiTokens.tailInk,
            fontSize = GemoraDynamicUiTokens.fieldTextSize,
            lineHeight = 23.sp,
            softWrap = true,
        )
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            node.children.forEach { child ->
                RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
            }
        }
    }
}

@Composable
private fun SemanticContainerRenderer(
    node: ContainerNode,
    role: SemanticUiRole,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val renderChildren: @Composable (List<RenderNode>) -> Unit = { children ->
        RenderNodeColumn(
            nodes = children,
            foldStates = foldStates,
            onFoldChanged = onFoldChanged,
            modifier = Modifier.fillMaxWidth(),
            reducedMotion = reducedMotion,
            sceneDetailsId = sceneDetailsId,
        )
    }
    when (role) {
        SemanticUiRole.FORUM_ROOT -> MaterialTheme(
            colorScheme = MaterialTheme.colorScheme.copy(
                surface = Color(0xFF191721),
                surfaceVariant = Color(0xFF292533),
                onSurface = Color(0xFFF4F1FA),
                onSurfaceVariant = Color(0xFFC4BDCF),
                primary = Color(0xFFB8A7FF),
                primaryContainer = Color(0xFF39304F),
            ),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF191721),
                contentColor = Color(0xFFF4F1FA),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF393442)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { renderChildren(node.children) }
            }
        }
        SemanticUiRole.FORUM_POST,
        SemanticUiRole.FORUM_BIO,
        SemanticUiRole.FORUM_NOTICE -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF292533),
            contentColor = Color(0xFFF4F1FA),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3E384A)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) { renderChildren(node.children) }
        }
        SemanticUiRole.FORUM_COMMENT -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF211E2A),
            contentColor = Color(0xFFE8E2F0),
        ) {
            Column(Modifier.fillMaxWidth().padding(start = 11.dp, top = 8.dp, end = 10.dp, bottom = 8.dp)) {
                renderChildren(node.children)
            }
        }
        SemanticUiRole.FORUM_META -> RichInlineText(
            nodes = node.children,
            style = MaterialTheme.typography.labelMedium.copy(lineHeight = 19.sp),
            defaultColor = Color(0xFFBEB7CC),
            backgroundColor = Color(0xFF191721),
        )
        SemanticUiRole.FORUM_TAG -> Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF3A304D),
            contentColor = Color(0xFFDCCBFF),
        ) {
            Text(
                text = node.plainText().trim(),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                color = Color(0xFFDCCBFF),
                style = MaterialTheme.typography.labelMedium,
            )
        }
        SemanticUiRole.FORUM_NAV -> Surface(
            modifier = Modifier.fillMaxWidth().testTag("forum_nav_${node.id}"),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF332A46),
            contentColor = Color(0xFFF2EAFE),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF655582)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) { renderChildren(node.children) }
        }
        SemanticUiRole.SITUATION_PANEL -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            shadowElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) { renderChildren(node.children) }
        }
        SemanticUiRole.INFO_ROW -> {
            val field = node.plainText().toStatusField()
            if (field != null) {
                StatusFieldRow(field.first, field.second, GemoraDynamicUiTokens.sceneInk, GemoraDynamicUiTokens.sceneLabel)
            } else {
                RichInlineText(node.children, MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp))
            }
        }
        SemanticUiRole.SECTION_TITLE -> SectionTitleText(node.plainText())
        SemanticUiRole.PROGRESS_TRACK -> StructuredProgressRenderer(node)
        SemanticUiRole.PROGRESS_FILL -> Unit
        SemanticUiRole.STATIC_CHOICE -> Surface(
            modifier = Modifier.fillMaxWidth().testTag("static_choice_${node.id}"),
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF1EEF8),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD7D1E7)),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                RichInlineText(
                    nodes = node.children,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                )
            }
        }
        SemanticUiRole.TABLE_CELL -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(7.dp),
            color = Color(0xFFFFFBF5),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp)) {
                renderChildren(node.children)
            }
        }
        SemanticUiRole.TABLE_ROW -> Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            renderChildren(node.children)
            HorizontalDivider(color = Color(0xFFE9DCE2))
        }
        SemanticUiRole.CHOICE_GROUP,
        SemanticUiRole.TABLE,
        SemanticUiRole.TABLE_GROUP,
        SemanticUiRole.STACKED_GRID,
        SemanticUiRole.PANEL_CONTENT,
        SemanticUiRole.PANEL_SECTION -> StyledContainer(node.style) { renderChildren(node.children) }
        SemanticUiRole.GENERIC -> StyledContainer(node.style) { renderChildren(node.children) }
    }
}

@Composable
private fun StructuredProgressRenderer(node: ContainerNode) {
    val fraction = node.progressFraction()
    val label = node.children
        .filterNot { child -> child is ContainerNode && SemanticUiRoleResolver.resolve(child) == SemanticUiRole.PROGRESS_FILL }
        .joinToString("") { it.plainText() }
        .trim()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth(),
                color = GemoraDynamicUiTokens.tailInk,
                fontSize = GemoraDynamicUiTokens.fieldTextSize,
                lineHeight = 22.sp,
            )
        }
        Box(
            Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF0DDE5)),
        ) {
            Box(
                Modifier.fillMaxWidth(fraction).height(7.dp).background(GemoraDynamicUiTokens.tailTitle),
            )
        }
    }
}

private fun ContainerNode.progressFraction(): Float {
    style.widthFraction?.let { return it.coerceIn(0f, 1f) }
    children.filterIsInstance<ContainerNode>().forEach { child ->
        if (SemanticUiRoleResolver.resolve(child) == SemanticUiRole.PROGRESS_FILL) {
            child.style.widthFraction?.let { return it.coerceIn(0f, 1f) }
        }
        val nested = child.progressFraction()
        if (nested > 0f) return nested
    }
    return progressPercentFromText(plainText()) / 100f
}

private fun progressPercentFromText(text: String): Int {
    val match = Regex("(\\d{1,3})(?:\\s*%|\\s*/\\s*100|\\s*$)").findAll(text).lastOrNull()
    return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100) ?: 0
}

/** Message-scoped WeChat/group-chat surface; it never changes the app chrome. */
@Composable
private fun WechatChatRenderer(
    node: ContainerNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val parts = node.wechatParts()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFFEDEDED),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                WechatHeaderBar(parts.title)
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    parts.transcript.forEach { child ->
                        key(child.id) {
                            RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                        }
                    }
                }
            }
        }
        // State/details are message metadata, not transcript children. Rendering
        // them after the gray surface prevents a status card from becoming a
        // misleading chat bubble or inheriting the bubble's narrow width.
        parts.trailing.forEach { child ->
            key(child.id) {
                RenderUiNode(child, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
            }
        }
    }
}

private data class WechatParts(
    val title: String,
    val transcript: List<RenderNode>,
    val trailing: List<RenderNode>,
)

private fun ContainerNode.wechatParts(): WechatParts {
    var header: ContainerNode? = null
    val transcript = mutableListOf<RenderNode>()
    val trailing = mutableListOf<RenderNode>()

    fun visit(child: RenderNode) {
        when (child) {
            is DetailsNode -> trailing += child
            is OpeningStatusNode -> trailing += child
            is ContainerNode -> when {
                "wx-header" in child.classNames || "chat-header" in child.classNames -> header = child
                "wx-frame" in child.classNames || "wx-body" in child.classNames || "wx-col" in child.classNames ||
                    "chatpage" in child.classNames || "wechat-chat" in child.classNames -> child.children.forEach(::visit)
                else -> transcript += child
            }
            else -> transcript += child
        }
    }
    children.forEach(::visit)
    return WechatParts((header ?: this).wechatHeaderTitle(), transcript, trailing)
}

@Composable
private fun WechatHeaderBar(title: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Color(0xFFEDEDED)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = Color(0xFF181818),
                )
            }
            Text(
                text = title.ifBlank { "聊天" },
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                color = Color(0xFF181818),
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = null,
                    modifier = Modifier.size(25.dp),
                    tint = Color(0xFF181818),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFFD4D4D4))
    }
}

private fun ContainerNode.wechatHeaderTitle(): String {
    val explicitClasses = listOf("wx-title", "wx-chat-title", "wx-group-title", "chat-title", "group-title")
    explicitClasses.forEach { className ->
        findContainerClass(className)?.plainText()?.sanitizedWechatTitle()?.takeIf(String::isNotBlank)?.let { return it }
    }
    return plainText().sanitizedWechatTitle().ifBlank { "聊天" }
}

private fun String.sanitizedWechatTitle(): String {
    val navTokens = setOf("<", "‹", "〈", "←", "+", "...", "…", "⋯", "⋮")
    return replace("\r\n", "\n")
        .lines()
        .asSequence()
        .map { line ->
            line.trim()
                .replace(Regex("^[<‹〈←+]+\\s*"), "")
                .replace(Regex("\\s*(?:\\.{3}|…|⋯|⋮)$"), "")
                .trim()
        }
        .filter { it.isNotBlank() && it !in navTokens && it.any { character -> character.isLetterOrDigit() } }
        .firstOrNull()
        .orEmpty()
}

/** Canonical opening scene card. Metadata is rendered once, with values below labels. */
@Composable
fun OpeningStatusCard(
    node: OpeningStatusNode,
    modifier: Modifier = Modifier,
) {
    val tokens = GemoraDynamicUiTokens
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = tokens.sceneSurface,
        contentColor = tokens.sceneInk,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = node.title.ifBlank { "当前情况" },
                color = tokens.sceneInk,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            HorizontalDivider(color = tokens.sceneLabel.copy(alpha = 0.24f))
            node.world?.let { StatusFieldRow("世界", it, tokens.sceneInk, tokens.sceneLabel) }
            node.location?.let { StatusFieldRow("地点", it, tokens.sceneInk, tokens.sceneLabel) }
            node.time?.let { StatusFieldRow("时间", it, tokens.sceneInk, tokens.sceneLabel) }
            node.date?.let { StatusFieldRow("日期", it, tokens.sceneInk, tokens.sceneLabel) }
            node.event?.let { StatusFieldRow("事件", it, tokens.sceneInk, tokens.sceneLabel) }
            node.environment?.let { StatusFieldRow("环境", it, tokens.sceneInk, tokens.sceneLabel) }
            node.weather?.let { StatusFieldRow("天气", it, tokens.sceneInk, tokens.sceneLabel) }
            node.bodyText?.takeIf(String::isNotBlank)?.let { body ->
                Text(
                    text = body,
                    color = tokens.sceneInk,
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 26.sp,
                )
            }
        }
    }
}

/** Fixed, white, non-collapsible scene information card. */
@Composable
private fun SceneCard(
    node: DetailsNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val tokens = GemoraDynamicUiTokens
    val plainContent = node.children.joinToString(separator = "") { it.plainText() }
    val split = plainContent.extractLegacySceneHeader()
    if (split != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlainSceneCard(split.header)
            if (split.body.isNotBlank()) {
                Text(split.body, style = MaterialTheme.typography.bodyLarge, color = tokens.sceneInk)
            }
        }
        return
    }
    val shape = RoundedCornerShape(tokens.sceneCorner)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .shadow(4.dp, shape, clip = false),
        shape = shape,
        color = tokens.sceneSurface,
        contentColor = tokens.sceneInk,
    ) {
        StatusFieldRenderer(
            nodes = node.children,
            foldStates = foldStates,
            onFoldChanged = onFoldChanged,
            modifier = Modifier.padding(tokens.scenePadding),
            reducedMotion = reducedMotion,
            sceneDetailsId = sceneDetailsId,
            textColor = tokens.sceneInk,
            labelColor = tokens.sceneLabel,
        )
    }
}

/** Gold/pink controlled tail card. No internal remembered expansion state. */
@Composable
fun TailDetailsCard(
    node: DetailsNode,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val tokens = GemoraDynamicUiTokens
    val titlePresentation = EmojiPresentationResolver.panel(node.summary.plainText.ifBlank { "信息面板" })
    val outerShape = RoundedCornerShape(tokens.tailOuterCorner)
    val innerShape = RoundedCornerShape(tokens.tailInnerCorner)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(outerShape)
            .background(tokens.tailSurface)
            .border(tokens.tailOuterBorderWidth, tokens.tailOuterBorder, outerShape)
            .padding(tokens.tailFrameGap)
            .clip(innerShape)
            .background(tokens.tailSurface)
            .border(tokens.tailInnerBorderWidth, tokens.tailInnerBorder, innerShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(innerShape)
                .clickable(role = Role.Button, onClick = onToggle)
                .testTag("fold_header_${node.id}")
                .padding(horizontal = tokens.tailHorizontalPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = titlePresentation.emoji, modifier = Modifier.width(28.dp), fontSize = 19.sp)
            Text(
                text = titlePresentation.label,
                modifier = Modifier.weight(1f),
                color = tokens.tailTitle,
                fontSize = tokens.panelTitleSize,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Bold,
            )
            Icon(
                imageVector = if (expanded) {
                    Icons.Rounded.KeyboardArrowDown
                } else {
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight
                },
                contentDescription = if (expanded) "收起" else "展开",
                modifier = Modifier.size(24.dp),
                tint = tokens.tailArrow,
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fold_content_${node.id}"),
            ) {
                DashedPinkDivider()
                Column(
                    modifier = Modifier.padding(
                        horizontal = tokens.tailHorizontalPadding,
                        vertical = tokens.tailVerticalPadding,
                    ),
                ) { content() }
            }
        }
    }
}

@Composable
private fun DashedPinkDivider() {
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = GemoraDynamicUiTokens.tailHorizontalPadding)
            .height(1.dp),
    ) {
        drawLine(
            color = GemoraDynamicUiTokens.tailDivider,
            start = Offset.Zero,
            end = Offset(size.width, 0f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
        )
    }
}

/** Compact status layout with deterministic field-to-Emoji normalization. */
@Composable
private fun StatusFieldRenderer(
    nodes: List<RenderNode>,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
    textColor: Color,
    labelColor: Color,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        var index = 0
        while (index < nodes.size) {
            val node = nodes[index]
            when {
                node.isInline() -> {
                    val text = buildString {
                        while (index < nodes.size && nodes[index].isInline()) {
                            append(nodes[index].plainText())
                            index++
                        }
                    }
                    StatusTextLines(text, textColor, labelColor)
                }
                node is CodeBlockNode -> {
                    StatusTextLines(node.text, textColor, labelColor)
                    index++
                }
                node is ListNode -> {
                    node.items.forEach { item ->
                        StatusTextLines(
                            item.children.joinToString(separator = "") { it.plainText() },
                            textColor,
                            labelColor,
                        )
                    }
                    index++
                }
                node is HeadingNode -> {
                    Text(
                        text = node.children.joinToString(separator = "") { it.plainText() }.trimMarkdown(),
                        color = labelColor,
                        fontSize = GemoraDynamicUiTokens.sectionTitleSize,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    index++
                }
                node is DividerNode -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 3.dp),
                        color = GemoraDynamicUiTokens.tailDivider.copy(alpha = 0.65f),
                    )
                    index++
                }
                else -> {
                    RenderUiNode(node, foldStates, onFoldChanged, reducedMotion, sceneDetailsId)
                    index++
                }
            }
        }
    }
}

@Composable
private fun StatusTextLines(text: String, textColor: Color, labelColor: Color) {
    text.replace("\r\n", "\n")
        .lineSequence()
        .map { it.trim().trimMarkdown() }
        .filter(String::isNotBlank)
        .forEach { line ->
            val field = line.toStatusField()
            when {
                field != null && field.second.isNotBlank() -> {
                    StatusFieldRow(field.first, field.second, textColor, labelColor)
                }
                line.endsWith(':') || line.endsWith('：') -> Unit
                else -> {
                    val presentation = EmojiPresentationResolver.field(line.removeListMarker())
                    Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = presentation.emoji,
                        modifier = Modifier.width(25.dp),
                        color = textColor,
                        fontSize = GemoraDynamicUiTokens.fieldTextSize,
                        lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
                    )
                    Text(
                        text = presentation.label,
                        modifier = Modifier.weight(1f),
                        color = textColor,
                        fontSize = GemoraDynamicUiTokens.fieldTextSize,
                        lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
                        fontWeight = FontWeight.Normal,
                    )
                    }
                }
            }
        }
}

@Composable
private fun StatusFieldRow(label: String, content: String, textColor: Color, labelColor: Color) {
    val presentation = EmojiPresentationResolver.field(label)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = presentation.emoji,
                modifier = Modifier.width(25.dp),
                fontSize = GemoraDynamicUiTokens.fieldTextSize,
                lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
            )
            Text(
                text = "${presentation.label}：",
                modifier = Modifier.weight(1f),
                color = labelColor,
                fontSize = GemoraDynamicUiTokens.fieldTextSize,
                lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
                fontWeight = FontWeight.Medium,
            )
        }
        Text(
            text = content,
            modifier = Modifier.fillMaxWidth().statusValueIndent(),
            color = textColor,
            fontSize = GemoraDynamicUiTokens.fieldTextSize,
            lineHeight = GemoraDynamicUiTokens.fieldLineHeight,
            fontWeight = FontWeight.Normal,
            softWrap = true,
        )
    }
}

/** Two responsive CJK glyphs, kept as layout padding so copied text stays clean. */
@Composable
private fun Modifier.statusValueIndent(): Modifier {
    val density = LocalDensity.current
    val indent = (GemoraDynamicUiTokens.fieldTextSize.value * density.fontScale * 2f).dp
    return padding(start = indent)
}

/** Native WeChat-like bubble path for ChatBubbleNode output. */
@Composable
private fun WechatChatRenderer(
    node: ChatBubbleNode,
    foldStates: Map<String, Boolean>,
    onFoldChanged: (String, Boolean) -> Unit,
    reducedMotion: Boolean,
    sceneDetailsId: String?,
) {
    val remoteAvatar = node.findRemoteAvatar()
    val markupSpeaker = node.findContainerClass("wx-name")?.plainText()?.trim()?.takeIf(String::isNotBlank)
    val displaySpeaker = node.speaker?.takeIf(String::isNotBlank) ?: markupSpeaker
    val markupBubble = node.findContainerClass("wx-bubble")
    val renderedBubbleChildren = markupBubble?.children
        ?: node.children.filterNot { child ->
            child is RemoteImageNode || (child is ContainerNode &&
                ("wx-name" in child.classNames || "avatar" in child.classNames))
        }
    val displayAvatarText = displaySpeaker?.take(1).orEmpty().ifBlank { "聊" }
    val avatarNode = node.children
        .filterIsInstance<ContainerNode>()
        .firstOrNull { "avatar" in it.classNames }
    val bubbleChildren = if (avatarNode == null) node.children else node.children.filterNot { it.id == avatarNode.id }
    val avatarText = avatarNode?.plainText()?.trim().orEmpty()
        .ifBlank { node.speaker?.trim()?.take(1).orEmpty().ifBlank { "•" } }
    val isMine = node.side.name == "END"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val bubbleMaxWidth = maxWidth * 0.76f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top,
        ) {
            if (!isMine) {
                WechatAvatar(displayAvatarText, remoteAvatar?.url)
                Spacer(Modifier.width(8.dp))
            }
            Column(
                modifier = Modifier.widthIn(max = bubbleMaxWidth),
                horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            ) {
                displaySpeaker?.let { speaker ->
                    Text(
                        text = speaker,
                        color = Color(0xFF7A7A7A),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                }
                Surface(
                    shape = RoundedCornerShape(5.dp, 10.dp, 10.dp, 10.dp),
                    color = if (isMine) Color(0xFF95EC69) else Color.White,
                    contentColor = Color(0xFF191919),
                ) {
                    RenderNodeColumn(
                        nodes = renderedBubbleChildren,
                        foldStates = foldStates,
                        onFoldChanged = onFoldChanged,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        reducedMotion = reducedMotion,
                        sceneDetailsId = sceneDetailsId,
                    )
                }
            }
            if (isMine) {
                Spacer(Modifier.width(8.dp))
                WechatAvatar(displayAvatarText, remoteAvatar?.url)
            }
        }
    }
}

@Composable
private fun WechatAvatar(text: String, url: String?) {
    val fallback: @Composable () -> Unit = { WechatAvatar(text) }
    if (url.isNullOrBlank()) {
        fallback()
        return
    }
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
        contentDescription = "${text}的头像",
        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)),
        contentScale = ContentScale.Crop,
        loading = { fallback() },
        error = { fallback() },
        success = { SubcomposeAsyncImageContent() },
    )
}

@Composable
private fun WechatAvatar(text: String) {
    Surface(
        modifier = Modifier.size(36.dp),
        shape = RoundedCornerShape(6.dp),
        color = Color(0xFFD7D2E8),
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = text.take(2), color = Color(0xFF282330), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun RenderNode.findContainerClass(className: String): ContainerNode? = when (this) {
    is ContainerNode -> if (className in classNames) this else children.firstNotNullOfOrNull { it.findContainerClass(className) }
    is ChatBubbleNode -> children.firstNotNullOfOrNull { it.findContainerClass(className) }
    is DetailsNode -> children.firstNotNullOfOrNull { it.findContainerClass(className) }
    is CardNode -> children.firstNotNullOfOrNull { it.findContainerClass(className) }
    else -> null
}

private fun RenderNode.findRemoteAvatar(): RemoteImageNode? = when (this) {
    is RemoteImageNode -> if (classNames.any { it.contains("avatar") }) this else null
    is ContainerNode -> children.firstNotNullOfOrNull { it.findRemoteAvatar() }
    is ChatBubbleNode -> children.firstNotNullOfOrNull { it.findRemoteAvatar() }
    is DetailsNode -> children.firstNotNullOfOrNull { it.findRemoteAvatar() }
    is CardNode -> children.firstNotNullOfOrNull { it.findRemoteAvatar() }
    else -> null
}

@Composable
private fun StyledContainer(
    style: VisualStyle,
    modifier: Modifier = Modifier,
    defaultSurface: Boolean = false,
    content: @Composable () -> Unit,
) {
    val decorated = defaultSurface || style.background != null || style.gradient != null ||
        style.borderColor != null
    val shape = RoundedCornerShape((style.cornerRadiusDp ?: 10f).coerceIn(4f, 24f).dp)
    val backgroundModifier = style.gradient?.let { gradient ->
        Modifier.background(
            Brush.linearGradient(listOf(Color(gradient.start.value), Color(gradient.end.value))),
        )
    } ?: if (decorated) Modifier.background(
        style.background?.let { Color(it.value) } ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
    ) else Modifier
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (decorated) Modifier.clip(shape) else Modifier)
            .then(backgroundModifier)
            .then(
                style.borderColor?.let { color ->
                    Modifier.border(
                        width = (style.borderWidthDp ?: 1f).coerceIn(0.5f, 4f).dp,
                        color = Color(color.value),
                        shape = shape,
                    )
                } ?: Modifier,
            )
            .then(
                if (decorated || style.paddingDp != null) {
                    Modifier.padding((style.paddingDp ?: 12f).coerceIn(0f, 16f).dp)
                } else Modifier
            ),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        content()
    }
}

private fun List<RenderNode>.firstSceneDetailsId(): String? {
    for (node in this) {
        when (node) {
            is DetailsNode -> {
                if (node.isSceneDetails()) return node.id
                node.children.firstSceneDetailsId()?.let { return it }
            }
            is CardNode -> node.children.firstSceneDetailsId()?.let { return it }
            is ChatBubbleNode -> node.children.firstSceneDetailsId()?.let { return it }
            is ContainerNode -> node.children.firstSceneDetailsId()?.let { return it }
            is HeadingNode -> node.children.firstSceneDetailsId()?.let { return it }
            is UserProfileRootNode -> node.children.firstSceneDetailsId()?.let { return it }
            is UserProfileCardNode -> node.children.firstSceneDetailsId()?.let { return it }
            is ApartmentInfoCardNode -> node.children.firstSceneDetailsId()?.let { return it }
            is GenericCustomContainerNode -> node.children.firstSceneDetailsId()?.let { return it }
            is ListNode -> node.items.forEach { item ->
                item.children.firstSceneDetailsId()?.let { return it }
            }
            else -> Unit
        }
    }
    return null
}

private fun DetailsNode.isSceneDetails(): Boolean {
    if (theme == DetailsTheme.SCENE) return true
    val contentText = children.joinToString(separator = "") { it.plainText() }.take(600)
    if (listOf("天气", "时间", "地点").count(contentText::contains) >= 2) return true
    val semanticText = buildString {
        append(summary.plainText)
        append(' ')
        append(classNames.joinToString(" "))
    }.lowercase()
    return listOf("当前情况", "当前场景", "场景信息", "scene", "situation").any(semanticText::contains)
}

private fun String.toStatusField(): Pair<String, String>? {
    val clean = removeListMarker().trim()
    val separator = clean.indexOfFirst { it == '：' || it == ':' }
    if (separator <= 0) return null
    val label = clean.substring(0, separator).trim()
    // Memory records frequently contain timestamps such as "[2024-04-16 08:15]".
    // They are prose, not a compact key/value label. Treating them as labels leaves a
    // nearly zero-width value column and produces the vertical-character layout.
    if (
        label.isBlank() || label.length > 16 || label.any { it == '[' || it == ']' || it == '|' } ||
        (label.any(Char::isDigit) && (label.contains('年') || label.contains('月') || label.contains('日')))
    ) return null
    return label to clean.substring(separator + 1).trim()
}

private fun String.removeListMarker(): String =
    replace(Regex("^(?:[-*•·▪◦]+|\\d+[.)、])\\s*"), "").trim()

private fun String.trimMarkdown(): String =
    trim()
        .replace(Regex("^#{1,6}\\s*"), "")
        .replace(Regex("^\\*{1,2}|\\*{1,2}$"), "")
        .removeListMarker()
        .trim()

/** Keeps paragraph rhythm while preventing model-authored blank-line towers. */
private fun String.compactVerticalWhitespace(): String =
    replace("\r\n", "\n").replace(Regex("\n[\\t ]*\n(?:[\\t ]*\n)+"), "\n\n")

private fun RenderNode.isInline(): Boolean =
    this is PlainTextNode || this is ColoredTextNode || this is LineBreakNode

package com.workflowai.gemora.core.model.render

/** Platform-neutral ARGB color value used by the parser and Compose renderer. */
data class ArgbColor(val value: Int) {
    fun toHexString(): String = "#%08X".format(value.toLong() and 0xFFFF_FFFFL)

    companion object {
        fun parseOrNull(source: String?): ArgbColor? {
            val value = source?.trim() ?: return null
            if (!value.startsWith('#')) return null
            val digits = value.drop(1)
            val expanded = when {
                digits.length == 3 && digits.all(::isAsciiHexDigit) -> buildString(6) {
                    digits.forEach { append(it).append(it) }
                }
                digits.length == 6 && digits.all(::isAsciiHexDigit) -> digits
                digits.length == 8 && digits.all(::isAsciiHexDigit) -> digits
                else -> return null
            }
            val argb = if (expanded.length == 6) "FF$expanded" else expanded
            return ArgbColor(argb.toLong(16).toInt())
        }

        private fun isAsciiHexDigit(value: Char): Boolean =
            value in '0'..'9' || value in 'a'..'f' || value in 'A'..'F'
    }
}

enum class TextAlignment { START, CENTER, END }
enum class FontWeight { NORMAL, MEDIUM, SEMIBOLD, BOLD }

data class InlineTextStyle(
    val fontSizeSp: Float? = null,
    val weight: FontWeight = FontWeight.NORMAL,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val lineHeightSp: Float? = null,
    val alignment: TextAlignment? = null,
)

data class LinearGradientStyle(
    val start: ArgbColor,
    val end: ArgbColor,
    val angleDegrees: Float = 180f,
)

/**
 * A deliberately bounded visual style. It contains no URL, executable callback,
 * positioning, z-index, or arbitrary CSS equivalent.
 */
data class VisualStyle(
    val foreground: ArgbColor? = null,
    val background: ArgbColor? = null,
    val gradient: LinearGradientStyle? = null,
    val borderColor: ArgbColor? = null,
    val borderWidthDp: Float? = null,
    val cornerRadiusDp: Float? = null,
    val paddingDp: Float? = null,
    val marginVerticalDp: Float? = null,
    val horizontalAlignment: TextAlignment? = null,
    val alpha: Float? = null,
    /** Safe percentage width, used only for bounded native progress indicators. */
    val widthFraction: Float? = null,
)

sealed interface RenderNode {
    /** Stable within one message parse, including across streaming snapshots. */
    val id: String
}

data class PlainTextNode(
    override val id: String,
    val text: String,
    val style: InlineTextStyle = InlineTextStyle(),
) : RenderNode

data class ColoredTextNode(
    override val id: String,
    val text: String,
    val color: ArgbColor,
    val style: InlineTextStyle = InlineTextStyle(),
) : RenderNode

data class HeadingNode(
    override val id: String,
    val level: Int,
    val children: List<RenderNode>,
) : RenderNode {
    init {
        require(level in 1..6) { "Heading level must be between 1 and 6" }
    }
}

data class ListItem(
    val id: String,
    val children: List<RenderNode>,
)

data class ListNode(
    override val id: String,
    val ordered: Boolean,
    val items: List<ListItem>,
) : RenderNode

data class DividerNode(
    override val id: String,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

data class SummaryNode(
    override val id: String,
    val children: List<RenderNode>,
) : RenderNode {
    val plainText: String
        get() = children.joinToString(separator = "") { it.plainText() }.trim()
}

enum class DetailsTheme { MEMORY, ROLE, WORLD, SCENE, COMBAT, DIARY, DEFAULT }

data class DetailsNode(
    override val id: String,
    val classNames: Set<String>,
    val summary: SummaryNode,
    val children: List<RenderNode>,
    val theme: DetailsTheme = DetailsTheme.DEFAULT,
    val initiallyExpanded: Boolean = false,
    val style: VisualStyle = VisualStyle(),
    val parserPath: String = "",
    val startOffset: Int = -1,
) : RenderNode

/** Markdown fences inside AI panels are information text, not executable code. */
data class CodeBlockNode(
    override val id: String,
    val text: String,
) : RenderNode

data class CardNode(
    override val id: String,
    val classNames: Set<String>,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

enum class BubbleSide { START, END }

data class ChatBubbleNode(
    override val id: String,
    val speaker: String? = null,
    val side: BubbleSide = BubbleSide.START,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

enum class ContainerDirection { VERTICAL, HORIZONTAL }

data class ContainerNode(
    override val id: String,
    val classNames: Set<String>,
    val direction: ContainerDirection = ContainerDirection.VERTICAL,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/**
 * A non-executable remote image declared by the constrained UI protocol.
 * The parser only emits this node for HTTPS avatar sources; renderers must
 * still provide a local placeholder when loading fails.
 */
data class RemoteImageNode(
    override val id: String,
    val url: String,
    val description: String = "",
    val classNames: Set<String> = emptySet(),
) : RenderNode

data class LineBreakNode(override val id: String) : RenderNode

// ── Opening Status ──────────────────────────────────────────────────────────

/** Normalized opening status card rendered as a fixed, non-collapsible white card. */
data class OpeningStatusNode(
    override val id: String,
    val date: String? = null,
    val time: String? = null,
    val location: String? = null,
    val environment: String? = null,
    val weather: String? = null,
    val world: String? = null,
    val event: String? = null,
    val title: String = "当前情况",
    val bodyText: String? = null,
) : RenderNode

// ── Custom UI DSL Nodes ─────────────────────────────────────────────────────

/** Root container for a user-profile DSL block (<ua>). */
data class UserProfileRootNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Profile card container (<qb>). */
data class UserProfileCardNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Viewpoint / perspective header (<qf>). */
data class ViewpointHeaderNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Identity summary row (<qc>). */
data class IdentitySummaryNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Profile name (<qd>). */
data class ProfileNameNode(
    override val id: String,
    val text: String,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Gender indicator (<qe>). */
data class GenderNode(
    override val id: String,
    val text: String,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Age indicator (<qe2>). */
data class AgeNode(
    override val id: String,
    val text: String,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Profile field group (<qg>). */
data class ProfileFieldGroupNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Labeled field (<qh>). */
data class LabeledFieldNode(
    override val id: String,
    val label: String?,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Apartment / location info card (<ap-info>). */
data class ApartmentInfoCardNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Section title (<qn2>). */
data class SectionTitleNode(
    override val id: String,
    val text: String,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Room info item (<rm-item>). */
data class RoomInfoItemNode(
    override val id: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Fallback for unknown custom tags — preserves hierarchy, never flattens. */
data class GenericCustomContainerNode(
    override val id: String,
    val tagName: String,
    val children: List<RenderNode>,
    val style: VisualStyle = VisualStyle(),
) : RenderNode

/** Useful for diagnostics, tests, previews, and accessibility fallbacks. */
fun RenderNode.plainText(): String = when (this) {
    is PlainTextNode -> text
    is ColoredTextNode -> text
    is HeadingNode -> children.joinToString("") { it.plainText() }
    is ListNode -> items.joinToString("\n") { item -> item.children.joinToString("") { it.plainText() } }
    is DividerNode -> ""
    is SummaryNode -> children.joinToString("") { it.plainText() }
    is DetailsNode -> buildString {
        append(summary.plainText)
        if (children.isNotEmpty()) append('\n')
        append(children.joinToString("") { it.plainText() })
    }
    is CodeBlockNode -> text
    is CardNode -> children.joinToString("") { it.plainText() }
    is ChatBubbleNode -> children.joinToString("") { it.plainTextForBubble() }
    is ContainerNode -> children.joinToString("") { it.plainText() }
    // Images are visual nodes, not transcript text.  In particular an avatar's
    // alt/description must not be repeated inside the chat bubble or status
    // summary; renderers can still use the field for accessibility/placeholder
    // labels.
    is RemoteImageNode -> ""
    is LineBreakNode -> "\n"
    is OpeningStatusNode -> buildString {
        append(title)
        append('\n')
        listOfNotNull(
            date?.let { "日期：$it" },
            time?.let { "时间：$it" },
            location?.let { "地点：$it" },
            environment?.let { "周围：$it" },
            weather?.let { "天气：$it" },
            world?.let { "世界：$it" },
            event?.let { "事件：$it" },
        ).joinTo(this, separator = "\n")
        bodyText?.takeIf(String::isNotBlank)?.let {
            if (isNotEmpty() && last() != '\n') append('\n')
            append(it)
        }
    }
    is UserProfileRootNode -> children.joinToString("") { it.plainText() }
    is UserProfileCardNode -> children.joinToString("") { it.plainText() }
    is ViewpointHeaderNode -> children.joinToString("") { it.plainText() }
    is IdentitySummaryNode -> children.joinToString("") { it.plainText() }
    is ProfileNameNode -> text
    is GenderNode -> text
    is AgeNode -> text
    is ProfileFieldGroupNode -> children.joinToString("") { it.plainText() }
    is LabeledFieldNode -> "${label ?: ""}：${children.joinToString("") { it.plainText() }}"
    is ApartmentInfoCardNode -> children.joinToString("") { it.plainText() }
    is SectionTitleNode -> text
    is RoomInfoItemNode -> children.joinToString("") { it.plainText() }
    is GenericCustomContainerNode -> children.joinToString("") { it.plainText() }
}

/** Bubble transcript text excludes the nested wx-name label; the renderer uses
 * that node separately above the visual bubble. */
private fun RenderNode.plainTextForBubble(): String = when (this) {
    is ContainerNode -> if ("wx-name" in classNames) "" else children.joinToString("") { it.plainTextForBubble() }
    is ChatBubbleNode -> children.joinToString("") { it.plainTextForBubble() }
    else -> plainText()
}

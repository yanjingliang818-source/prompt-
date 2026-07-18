package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.*
import java.net.URI
import kotlin.math.roundToInt

/**
 * Rebuilds a canonical, non-executable protocol example from the persisted AST.
 * No original model HTML, event attribute, script, link, or unknown URL can enter
 * the next request through this serializer.
 */
object RenderContextSerializer {
    private const val MAX_CONTEXT_CHARACTERS = 128_000
    private val SAFE_CLASS = Regex("[a-z0-9_-]{1,48}")
    private val SAFE_TAG = Regex("[a-z][a-z0-9-]{0,47}")

    fun serialize(document: RenderDocument): String {
        val structured = buildString {
            appendSegments(document.responseSegments, ResponseSegmentPlacement.BEFORE_VISIBLE)
            document.nodes.forEach { appendNode(it) }
            appendSegments(document.responseSegments, ResponseSegmentPlacement.AFTER_VISIBLE)
        }
        if (structured.length <= MAX_CONTEXT_CHARACTERS) {
            return structured.ifBlank { escape(document.fallbackText) }
        }
        val processBudget = MAX_CONTEXT_CHARACTERS / 3
        val process = document.responseSegments.joinToString("\n") { it.text }
            .take(processBudget)
        val visible = document.plainText.take(MAX_CONTEXT_CHARACTERS - process.length - 160)
        return buildString {
            if (process.isNotBlank()) {
                append("<!--template-process\n")
                append(escapeComment(process))
                append("\n-->")
            }
            append("<div class=\"structured-history-fallback\">")
            append(escape(visible))
            append("</div>")
        }
    }

    /** Complete safe clipboard projection, including prompt-authored hidden lanes. */
    fun copyText(document: RenderDocument): String = serialize(document)

    private fun StringBuilder.appendSegments(
        segments: List<ResponseSegment>,
        placement: ResponseSegmentPlacement,
    ) {
        segments.asSequence()
            .filter { it.placement == placement }
            .sortedBy { it.sourceStart }
            .forEach { appendSegment(it) }
    }

    private fun StringBuilder.appendSegment(segment: ResponseSegment) {
        val safeText = segment.text.take(MAX_CONTEXT_CHARACTERS).trim()
        if (safeText.isBlank()) return
        when (segment.type) {
            ResponseSegmentType.CONTROL_METADATA -> {
                append("<!--")
                append(escapeComment(safeText))
                append("-->")
            }
            ResponseSegmentType.TEMPLATE_PROCESS -> when (segment.syntax) {
                ResponseSegmentSyntax.THINK_TAG -> {
                    append("<!--<think>\n")
                    append(escapeComment(safeText))
                    append("\n</think>-->")
                }
                ResponseSegmentSyntax.HTML_COMMENT -> {
                    append("<!--")
                    append(escapeComment(safeText))
                    append("-->")
                }
                ResponseSegmentSyntax.DETAILS -> {
                    append("<details class=\"template-process\"><summary>思维链</summary>")
                    append(escape(safeText))
                    append("</details>")
                }
                ResponseSegmentSyntax.MARKDOWN -> {
                    append("**Summary:** 思维链\n")
                    append(safeText)
                    append('\n')
                }
            }
        }
    }

    private fun StringBuilder.appendNodes(nodes: List<RenderNode>) = nodes.forEach { appendNode(it) }

    private fun StringBuilder.appendNode(node: RenderNode) {
        when (node) {
            is PlainTextNode -> appendInline(node.text, null, node.style)
            is ColoredTextNode -> appendInline(node.text, node.color, node.style)
            is HeadingNode -> tag("h${node.level}") { appendNodes(node.children) }
            is ListNode -> tag(if (node.ordered) "ol" else "ul") {
                node.items.forEach { item -> tag("li") { appendNodes(item.children) } }
            }
            is DividerNode -> append("<hr${styleAttribute(node.style)}>")
            is SummaryNode -> tag("span", classes = setOf("summary-text")) { appendNodes(node.children) }
            is DetailsNode -> appendDetails(node)
            is CodeBlockNode -> tag("div", classes = setOf("code-block")) { append(escape(node.text)) }
            is CardNode -> tag("div", classes = node.classNames + "card", style = node.style) {
                appendNodes(node.children)
            }
            is ChatBubbleNode -> tag(
                name = "div",
                classes = setOf("wx-msg", if (node.side == BubbleSide.END) "wx-right" else "wx-left"),
                style = node.style,
                extraAttributes = node.speaker?.take(80)?.let { " speaker=\"${escapeAttribute(it)}\"" }.orEmpty(),
            ) { appendNodes(node.children) }
            is ContainerNode -> appendContainer(node)
            is RemoteImageNode -> appendRemoteImage(node)
            is LineBreakNode -> append("<br>")
            is OpeningStatusNode -> appendOpeningStatus(node)
            is UserProfileRootNode -> tag("ua", style = node.style) { appendNodes(node.children) }
            is UserProfileCardNode -> tag("qb", style = node.style) { appendNodes(node.children) }
            is ViewpointHeaderNode -> tag("qf", style = node.style) { appendNodes(node.children) }
            is IdentitySummaryNode -> tag("qc", style = node.style) { appendNodes(node.children) }
            is ProfileNameNode -> tag("qd", style = node.style) { append(escape(node.text)) }
            is GenderNode -> tag("qe", style = node.style) { append(escape(node.text)) }
            is AgeNode -> tag("qe2", style = node.style) { append(escape(node.text)) }
            is ProfileFieldGroupNode -> tag("qg", style = node.style) { appendNodes(node.children) }
            is LabeledFieldNode -> tag(
                "qh",
                style = node.style,
                extraAttributes = node.label?.take(80)?.let { " data-label=\"${escapeAttribute(it)}\"" }.orEmpty(),
            ) { appendNodes(node.children) }
            is ApartmentInfoCardNode -> tag("ap-info", style = node.style) { appendNodes(node.children) }
            is SectionTitleNode -> tag("qn2", style = node.style) { append(escape(node.text)) }
            is RoomInfoItemNode -> tag("rm-item", style = node.style) { appendNodes(node.children) }
            is GenericCustomContainerNode -> {
                val safeName = node.tagName.takeIf(SAFE_TAG::matches) ?: "div"
                val fallbackClass = if (safeName == "div") setOf("generic-structured") else emptySet()
                tag(safeName, classes = fallbackClass, style = node.style) { appendNodes(node.children) }
            }
        }
    }

    private fun StringBuilder.appendDetails(node: DetailsNode) {
        val isStatebar = "statebar" in node.classNames
        val name = if (isStatebar) "statebar" else "details"
        val classes = if (isStatebar) node.classNames - "statebar" else node.classNames
        tag(
            name = name,
            classes = classes,
            style = node.style,
            extraAttributes = if (node.initiallyExpanded) " open" else "",
        ) {
            tag("summary") { appendNodes(node.summary.children) }
            appendNodes(node.children)
        }
    }

    private fun StringBuilder.appendContainer(node: ContainerNode) {
        val name = when {
            "chatpage" in node.classNames -> "chatpage"
            "wechat-chat" in node.classNames -> "wechat-chat"
            "chat-header" in node.classNames -> "chat-header"
            "chat-time" in node.classNames -> "chat-time"
            "avatar" in node.classNames -> "avatar"
            else -> "div"
        }
        val semanticClass = when (name) {
            "chatpage", "wechat-chat", "chat-header", "chat-time", "avatar" -> name
            else -> null
        }
        val classes = semanticClass?.let { node.classNames - it } ?: node.classNames
        val direction = if (node.direction == ContainerDirection.HORIZONTAL) " direction=\"horizontal\"" else ""
        tag(name, classes, node.style, direction) { appendNodes(node.children) }
    }

    private fun StringBuilder.appendRemoteImage(node: RemoteImageNode) {
        val isHttps = runCatching { URI(node.url).scheme.equals("https", true) }.getOrDefault(false)
        if (!isHttps) return
        append("<img src=\"")
        append(escapeAttribute(node.url))
        append("\" alt=\"")
        append(escapeAttribute(node.description.take(80)))
        append('"')
        append(classAttribute(node.classNames))
        append('>')
    }

    private fun StringBuilder.appendOpeningStatus(node: OpeningStatusNode) {
        tag("div", classes = setOf("situation-panel")) {
            tag("div", classes = setOf("current-situation-title")) { append(escape(node.title)) }
            fun row(icon: String, label: String, value: String?) {
                if (!value.isNullOrBlank()) tag("div", classes = setOf("info-row")) {
                    append(escape("$icon $label：$value"))
                }
            }
            row("📅", "日期", node.date)
            row("⏰", "时间", node.time)
            row("📍", "地点", node.location)
            row("🌿", "环境", node.environment)
            row("🌤️", "天气", node.weather)
            row("🌍", "世界", node.world)
            row("📌", "事件", node.event)
            node.bodyText?.takeIf(String::isNotBlank)?.let { body ->
                tag("div", classes = setOf("situation-body")) { append(escape(body)) }
            }
        }
    }

    private fun StringBuilder.appendInline(text: String, color: ArgbColor?, style: InlineTextStyle) {
        val declarations = buildList {
            color?.let { add("color:${it.toHexString()}") }
            style.fontSizeSp?.coerceIn(10f, 28f)?.let { add("font-size:${number(it)}sp") }
            if (style.weight != FontWeight.NORMAL) add("font-weight:${style.weight.cssWeight()}")
            if (style.italic) add("font-style:italic")
            if (style.underline) add("text-decoration:underline")
            style.lineHeightSp?.coerceIn(10f, 40f)?.let { add("line-height:${number(it)}sp") }
            style.alignment?.let { add("text-align:${it.cssValue()}") }
        }
        if (declarations.isEmpty()) append(escape(text))
        else tag("span", extraAttributes = " style=\"${declarations.joinToString(";")}\"") { append(escape(text)) }
    }

    private inline fun StringBuilder.tag(
        name: String,
        classes: Set<String> = emptySet(),
        style: VisualStyle = VisualStyle(),
        extraAttributes: String = "",
        content: StringBuilder.() -> Unit,
    ) {
        append('<').append(name)
        append(classAttribute(classes))
        append(styleAttribute(style))
        append(extraAttributes)
        append('>')
        content()
        append("</").append(name).append('>')
    }

    private fun classAttribute(classes: Set<String>): String {
        val safe = classes.asSequence().map(String::lowercase).filter(SAFE_CLASS::matches).take(12).toList()
        return if (safe.isEmpty()) "" else " class=\"${safe.joinToString(" ")}\""
    }

    private fun styleAttribute(style: VisualStyle): String {
        val declarations = buildList {
            style.foreground?.let { add("color:${it.toHexString()}") }
            style.background?.let { add("background-color:${it.toHexString()}") }
            style.gradient?.let { add("background:linear-gradient(${number(it.angleDegrees)}deg,${it.start.toHexString()},${it.end.toHexString()})") }
            style.borderColor?.let { add("border-color:${it.toHexString()}") }
            style.borderWidthDp?.let { add("border-width:${number(it.coerceIn(0f, 8f))}dp") }
            style.cornerRadiusDp?.let { add("border-radius:${number(it.coerceIn(0f, 40f))}dp") }
            style.paddingDp?.let { add("padding:${number(it.coerceIn(0f, 32f))}dp") }
            style.marginVerticalDp?.let { add("margin-vertical:${number(it.coerceIn(0f, 32f))}dp") }
            style.horizontalAlignment?.let { add("text-align:${it.cssValue()}") }
            style.alpha?.let { add("opacity:${number(it.coerceIn(0f, 1f))}") }
            style.widthFraction?.let { add("width:${(it.coerceIn(0f, 1f) * 100f).roundToInt()}%") }
        }
        return if (declarations.isEmpty()) "" else " style=\"${declarations.joinToString(";")}\""
    }

    private fun FontWeight.cssWeight(): Int = when (this) {
        FontWeight.NORMAL -> 400
        FontWeight.MEDIUM -> 500
        FontWeight.SEMIBOLD -> 600
        FontWeight.BOLD -> 700
    }

    private fun TextAlignment.cssValue(): String = when (this) {
        TextAlignment.START -> "start"
        TextAlignment.CENTER -> "center"
        TextAlignment.END -> "end"
    }

    private fun number(value: Float): String = if (value % 1f == 0f) value.toInt().toString() else value.toString()
    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun escapeAttribute(value: String): String = escape(value)
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun escapeComment(value: String): String = value
        .replace("--", "—")
        .replace("<!--", "＜!——")
        .replace("-->", "——＞")
}

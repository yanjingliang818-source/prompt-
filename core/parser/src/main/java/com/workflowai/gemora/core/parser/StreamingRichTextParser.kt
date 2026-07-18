package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.AgeNode
import com.workflowai.gemora.core.model.render.ApartmentInfoCardNode
import com.workflowai.gemora.core.model.render.ArgbColor
import com.workflowai.gemora.core.model.render.BubbleSide
import com.workflowai.gemora.core.model.render.CardNode
import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.CodeBlockNode
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.ContainerDirection
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.DividerNode
import com.workflowai.gemora.core.model.render.FontWeight
import com.workflowai.gemora.core.model.render.GenderNode
import com.workflowai.gemora.core.model.render.GenericCustomContainerNode
import com.workflowai.gemora.core.model.render.HeadingNode
import com.workflowai.gemora.core.model.render.IdentitySummaryNode
import com.workflowai.gemora.core.model.render.InlineTextStyle
import com.workflowai.gemora.core.model.render.LabeledFieldNode
import com.workflowai.gemora.core.model.render.LineBreakNode
import com.workflowai.gemora.core.model.render.LinearGradientStyle
import com.workflowai.gemora.core.model.render.ListItem
import com.workflowai.gemora.core.model.render.ListNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.ProfileFieldGroupNode
import com.workflowai.gemora.core.model.render.ProfileNameNode
import com.workflowai.gemora.core.model.render.RemoteImageNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.RoomInfoItemNode
import com.workflowai.gemora.core.model.render.SectionTitleNode
import com.workflowai.gemora.core.model.render.SummaryNode
import com.workflowai.gemora.core.model.render.TextAlignment
import com.workflowai.gemora.core.model.render.UserProfileCardNode
import com.workflowai.gemora.core.model.render.UserProfileRootNode
import com.workflowai.gemora.core.model.render.ViewpointHeaderNode
import com.workflowai.gemora.core.model.render.VisualStyle
import java.util.Locale

data class ParserOptions(
    val messageId: String = "message",
    val detailsInitiallyExpanded: Boolean = false,
    val defaultDetailsTitle: String = "信息面板",
    val maxPendingSyntaxCharacters: Int = 1_024,
    /** Exact safe custom tag names compiled from the active Mora prompt. */
    val allowedCustomTags: Set<String> = emptySet(),
)

enum class DiagnosticLevel { INFO, WARNING }

data class ParserDiagnostic(
    val level: DiagnosticLevel,
    val message: String,
)

data class ParseSnapshot(
    val nodes: List<RenderNode>,
    val hasPendingSyntax: Boolean,
    val isFinished: Boolean,
    val diagnostics: List<ParserDiagnostic>,
)

/**
 * Incremental parser for the deliberately small, non-executable AI UI protocol.
 *
 * It never evaluates HTML. Only explicitly handled structural tags are converted
 * into platform-neutral [RenderNode] values. Incomplete tags and Markdown fences
 * remain private parser state until enough data arrives to classify them.
 */
class StreamingRichTextParser(
    private val options: ParserOptions = ParserOptions(),
) {
    private enum class Mode { NORMAL, CODE_HEADER, CODE_BODY, DISCARD_BLOCK }

    private data class InlineState(
        val color: ArgbColor? = null,
        val style: InlineTextStyle = InlineTextStyle(),
    )

    private data class InlineFrame(
        val tag: String,
        val previous: InlineState,
    )

    private sealed class MutableNode(open val id: String) {
        private var cached: RenderNode? = null
        private var dirty = true

        fun freeze(): RenderNode {
            if (dirty || cached == null) {
                cached = buildFrozen()
                dirty = false
            }
            return checkNotNull(cached)
        }

        fun invalidate() {
            dirty = true
        }

        protected abstract fun buildFrozen(): RenderNode
    }

    private class MutableText(
        override val id: String,
        val color: ArgbColor?,
        val style: InlineTextStyle,
        initialText: String,
    ) : MutableNode(id) {
        val text = StringBuilder(initialText)

        override fun buildFrozen(): RenderNode = if (color == null) {
            PlainTextNode(id = id, text = text.toString(), style = style)
        } else {
            ColoredTextNode(id = id, text = text.toString(), color = color, style = style)
        }
    }

    private class MutableLineBreak(override val id: String) : MutableNode(id) {
        override fun buildFrozen(): RenderNode = LineBreakNode(id)
    }

    private class MutableDivider(
        override val id: String,
        val style: VisualStyle,
    ) : MutableNode(id) {
        override fun buildFrozen(): RenderNode = DividerNode(id, style)
    }

    private class MutableCodeBlock(
        override val id: String,
    ) : MutableNode(id) {
        val text = StringBuilder()
        override fun buildFrozen(): RenderNode = CodeBlockNode(id, text.toString().trimEnd('\r', '\n'))
    }

    private class MutableHeading(
        override val id: String,
        val level: Int,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = HeadingNode(id, level, children.map { it.freeze() })
    }

    private class MutableListItem(val id: String) {
        val children = mutableListOf<MutableNode>()
        fun freeze(): ListItem = ListItem(id, children.map { it.freeze() })
    }

    private class MutableListNode(
        override val id: String,
        val ordered: Boolean,
    ) : MutableNode(id) {
        val items = mutableListOf<MutableListItem>()
        val orphanChildren = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode {
            val frozenItems = buildList {
                addAll(items.map { it.freeze() })
                if (orphanChildren.isNotEmpty()) {
                    add(ListItem("$id:orphan", orphanChildren.map { it.freeze() }))
                }
            }
            return ListNode(id, ordered, frozenItems)
        }
    }

    private class MutableSummary(
        override val id: String,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = SummaryNode(id, children.map { it.freeze() })
    }

    private class MutableDetails(
        override val id: String,
        val parserPath: String,
        val startOffset: Int,
        val classNames: Set<String>,
        val initiallyExpanded: Boolean,
        val style: VisualStyle,
        val defaultTitle: String,
    ) : MutableNode(id) {
        val summary = MutableSummary("$id:summary")
        val children = mutableListOf<MutableNode>()

        override fun buildFrozen(): RenderNode {
            val frozenSummary = if (summary.children.isEmpty()) {
                SummaryNode(
                    summary.id,
                    listOf(PlainTextNode("${summary.id}:default", defaultTitle)),
                )
            } else {
                summary.freeze() as SummaryNode
            }
            val frozenChildren = children.map { it.freeze() }.ifEmpty {
                listOf(
                    PlainTextNode(
                        id = "$id:fallback",
                        text = "内容解析失败，请查看原始内容",
                    ),
                )
            }
            return DetailsNode(
                id = id,
                classNames = classNames,
                summary = frozenSummary,
                children = frozenChildren,
                theme = resolveDetailsTheme(classNames, frozenSummary.plainText),
                initiallyExpanded = initiallyExpanded,
                style = style,
                parserPath = parserPath,
                startOffset = startOffset,
            )
        }
    }

    private class MutableCard(
        override val id: String,
        val classNames: Set<String>,
        val style: VisualStyle,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = CardNode(id, classNames, children.map { it.freeze() }, style)
    }

    private class MutableBubble(
        override val id: String,
        val speaker: String?,
        val side: BubbleSide,
        val style: VisualStyle,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode =
            ChatBubbleNode(id, speaker, side, children.map { it.freeze() }, style)
    }

    private class MutableContainer(
        override val id: String,
        val classNames: Set<String>,
        val direction: ContainerDirection,
        val style: VisualStyle,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode =
            ContainerNode(id, classNames, direction, children.map { it.freeze() }, style)
    }

    private class MutableRemoteImage(
        override val id: String,
        val url: String,
        val description: String,
        val classNames: Set<String>,
    ) : MutableNode(id) {
        override fun buildFrozen(): RenderNode = RemoteImageNode(id, url, description, classNames)
    }

    // ── Custom UI DSL mutable nodes ──────────────────────────────────────

    private class MutableUserProfileRoot(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = UserProfileRootNode(id, children.map { it.freeze() }, style)
    }

    private class MutableUserProfileCard(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = UserProfileCardNode(id, children.map { it.freeze() }, style)
    }

    private class MutableViewpointHeader(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = ViewpointHeaderNode(id, children.map { it.freeze() }, style)
    }

    private class MutableIdentitySummary(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = IdentitySummaryNode(id, children.map { it.freeze() }, style)
    }

    private class MutableProfileName(override val id: String) : MutableNode(id) {
        val text = StringBuilder()
        override fun buildFrozen(): RenderNode = ProfileNameNode(id, text.toString().trim())
    }

    private class MutableGender(override val id: String) : MutableNode(id) {
        val text = StringBuilder()
        override fun buildFrozen(): RenderNode = GenderNode(id, text.toString().trim())
    }

    private class MutableAge(override val id: String) : MutableNode(id) {
        val text = StringBuilder()
        override fun buildFrozen(): RenderNode = AgeNode(id, text.toString().trim())
    }

    private class MutableProfileFieldGroup(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = ProfileFieldGroupNode(id, children.map { it.freeze() }, style)
    }

    private class MutableLabeledField(
        override val id: String,
        val label: String?,
        val style: VisualStyle,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = LabeledFieldNode(id, label, children.map { it.freeze() }, style)
    }

    private class MutableApartmentInfoCard(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = ApartmentInfoCardNode(id, children.map { it.freeze() }, style)
    }

    private class MutableSectionTitle(override val id: String) : MutableNode(id) {
        val text = StringBuilder()
        override fun buildFrozen(): RenderNode = SectionTitleNode(id, text.toString().trim())
    }

    private class MutableRoomInfoItem(override val id: String, val style: VisualStyle) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode = RoomInfoItemNode(id, children.map { it.freeze() }, style)
    }

    /** Fallback for unknown custom tags — preserves hierarchy. */
    private class MutableGenericCustomContainer(
        override val id: String,
        val tagName: String,
        val style: VisualStyle,
    ) : MutableNode(id) {
        val children = mutableListOf<MutableNode>()
        override fun buildFrozen(): RenderNode =
            GenericCustomContainerNode(id, tagName, children.map { it.freeze() }, style)
    }

    private sealed class Frame(
        open val tag: String?,
        open val children: MutableList<MutableNode>,
        open val inlineDepth: Int,
        open val owner: MutableNode?,
        /** Stable structural location, independent from visible text/token counts. */
        open val parserPath: String,
    )

    private class RootFrame(override val children: MutableList<MutableNode>) :
        Frame(null, children, 0, null, ROOT_PARSER_PATH)

    private class DetailsFrame(val node: MutableDetails, sourceTag: String, depth: Int, path: String) :
        Frame(sourceTag, node.children, depth, node, path)

    private class SummaryFrame(val node: MutableSummary, depth: Int, path: String) :
        Frame("summary", node.children, depth, node, path)

    private class HeadingFrame(val node: MutableHeading, depth: Int, path: String) :
        Frame("h${node.level}", node.children, depth, node, path)

    private class ListFrame(val node: MutableListNode, depth: Int, path: String) :
        Frame(if (node.ordered) "ol" else "ul", node.orphanChildren, depth, node, path)

    private class ListItemFrame(val item: MutableListItem, depth: Int, path: String) :
        Frame("li", item.children, depth, null, path)

    private class CardFrame(val node: MutableCard, sourceTag: String, depth: Int, path: String) :
        Frame(sourceTag, node.children, depth, node, path)

    private class BubbleFrame(val node: MutableBubble, sourceTag: String, depth: Int, path: String) :
        Frame(sourceTag, node.children, depth, node, path)

    private class ContainerFrame(val node: MutableContainer, sourceTag: String, depth: Int, path: String) :
        Frame(sourceTag, node.children, depth, node, path)

    // ── Custom UI DSL frames ─────────────────────────────────────────────

    private class UserProfileRootFrame(val node: MutableUserProfileRoot, depth: Int, path: String) :
        Frame("ua", node.children, depth, node, path)

    private class UserProfileCardFrame(val node: MutableUserProfileCard, depth: Int, path: String) :
        Frame("qb", node.children, depth, node, path)

    private class ViewpointHeaderFrame(val node: MutableViewpointHeader, depth: Int, path: String) :
        Frame("qf", node.children, depth, node, path)

    private class IdentitySummaryFrame(val node: MutableIdentitySummary, depth: Int, path: String) :
        Frame("qc", node.children, depth, node, path)

    private class ProfileFieldGroupFrame(val node: MutableProfileFieldGroup, depth: Int, path: String) :
        Frame("qg", node.children, depth, node, path)

    private class LabeledFieldFrame(val node: MutableLabeledField, depth: Int, path: String) :
        Frame("qh", node.children, depth, node, path)

    private class ApartmentInfoCardFrame(val node: MutableApartmentInfoCard, depth: Int, path: String) :
        Frame("ap-info", node.children, depth, node, path)

    private class RoomInfoItemFrame(val node: MutableRoomInfoItem, depth: Int, path: String) :
        Frame("rm-item", node.children, depth, node, path)

    private class GenericCustomContainerFrame(
        val node: MutableGenericCustomContainer,
        depth: Int,
        path: String,
    ) : Frame(node.tagName, node.children, depth, node, path)

    /** Captures inline text for leaf DSL nodes like qd, qe, qe2, qn2. */
    private class InlineTextCaptureFrame(
        tag: String,
        private val textReceiver: (String) -> Unit,
        depth: Int,
        path: String,
    ) : Frame(tag, mutableListOf(), depth, null, path) {
        fun captureText(text: String) = textReceiver(text)
    }

    private data class ParsedTag(
        val name: String,
        val closing: Boolean,
        val selfClosing: Boolean,
        val attributes: Map<String, String>,
    )

    private val root = mutableListOf<MutableNode>()
    private val frames = mutableListOf<Frame>(RootFrame(root))
    private val inlineFrames = mutableListOf<InlineFrame>()
    private val pending = StringBuilder()
    private val diagnostics = mutableListOf<ParserDiagnostic>()
    private var inlineState = InlineState()
    private var mode = Mode.NORMAL
    private var codeBlock: MutableCodeBlock? = null
    private var discardTag: String? = null
    private var nextNodeNumber = 0L
    private val nextStructuralIndex = mutableMapOf<String, Int>()
    private var finished = false
    private var suppressStructuralWhitespace = false
    private var treeVersion = 0L
    private var frozenTreeVersion = -1L
    private var frozenRootNodes: List<RenderNode> = emptyList()
    private var receivedCharacterCount = 0

    @Synchronized
    fun append(chunk: String): ParseSnapshot {
        check(!finished) { "Cannot append after finish()" }
        if (chunk.isNotEmpty()) {
            receivedCharacterCount += chunk.length
            pending.append(chunk)
            drain(final = false)
        }
        return snapshot()
    }

    @Synchronized
    fun finish(): ParseSnapshot {
        if (!finished) {
            drain(final = true)
            while (frames.size > 1) closeTopFrame()
            restoreInlineDepth(0)
            finished = true
        }
        return snapshot()
    }

    @Synchronized
    fun snapshot(): ParseSnapshot {
        if (frozenTreeVersion != treeVersion) {
            frozenRootNodes = root.map { it.freeze() }
            frozenTreeVersion = treeVersion
        }
        return ParseSnapshot(
            nodes = frozenRootNodes,
            hasPendingSyntax = !finished && (pending.isNotEmpty() || mode != Mode.NORMAL),
            isFinished = finished,
            diagnostics = diagnostics.toList(),
        )
    }

    private fun drain(final: Boolean) {
        var iterations = 0
        while (pending.isNotEmpty() || mode != Mode.NORMAL) {
            if (++iterations > 100_000) {
                diagnostics += ParserDiagnostic(DiagnosticLevel.WARNING, "Parser safety limit reached")
                pending.clear()
                break
            }

            when (mode) {
                Mode.CODE_HEADER -> if (!drainCodeHeader(final)) return
                Mode.CODE_BODY -> if (!drainCodeBody(final)) return
                Mode.DISCARD_BLOCK -> if (!drainDiscardBlock(final)) return
                Mode.NORMAL -> if (!drainNormal(final)) return
            }
        }
    }

    private fun drainNormal(final: Boolean): Boolean {
        if (pending.isEmpty()) return false

        if (pending.startsWith("```")) {
            pending.delete(0, 3)
            val node = MutableCodeBlock(newId("code"))
            addNode(node)
            codeBlock = node
            mode = Mode.CODE_HEADER
            return true
        }

        if (pending[0] == '`') {
            val leadingTicks = pending.takeWhile { it == '`' }.length
            if (!final && leadingTicks == pending.length && leadingTicks < 3) return false
            appendVisibleText("`")
            pending.deleteCharAt(0)
            return true
        }

        if (pending[0] == '&') {
            val semicolon = pending.indexOf(';')
            if (semicolon in 1..MAX_ENTITY_LENGTH) {
                val candidate = pending.substring(0, semicolon + 1)
                if (BASIC_ENTITIES.any { it.equals(candidate, ignoreCase = true) }) {
                    appendVisibleText(candidate)
                    pending.delete(0, semicolon + 1)
                } else {
                    appendVisibleText("&")
                    pending.deleteCharAt(0)
                }
                return true
            }
            if (!final && pending.length <= MAX_ENTITY_LENGTH && BASIC_ENTITIES.any {
                    it.startsWith(pending.toString(), ignoreCase = true)
                }
            ) return false
            appendVisibleText("&")
            pending.deleteCharAt(0)
            return true
        }

        if (pending[0] == '<') {
            if (pending.length == 1 && !final) return false

            // Classify the prefix before looking for a later '>'.  A literal '<'
            // in an emoticon (for example >w< or >///<) may be followed by the
            // closing bracket of a real </div>.  Looking for that bracket first
            // would turn the whole suffix into one invalid tag and silently drop
            // it.  Only a lexically valid tag/comment prefix may own a future '>'.
            if (pending.length > 1 && !isPotentialTagPrefix(pending)) {
                appendVisibleText("<")
                pending.deleteCharAt(0)
                return true
            }
            val closingBracket = findTagEnd(pending)
            if (closingBracket >= 0) {
                val rawTag = pending.substring(0, closingBracket + 1)
                val tagStartOffset = receivedCharacterCount - pending.length
                pending.delete(0, closingBracket + 1)
                val parsed = parseTag(rawTag)
                if (parsed != null) {
                    handleTag(parsed, tagStartOffset)
                } else {
                    // Invalid candidates are user-visible text.  Never consume a
                    // candidate merely because a later structural tag supplied a
                    // '>' character.
                    appendVisibleText(rawTag)
                }
                return true
            }

            // A '<' is not a promise that a tag is coming.  Keep only a lexical
            // candidate (ASCII name, comment, or processing instruction) pending.
            // Comparisons, emoticons and CJK prose are emitted immediately.
            if (recoverClearlyProseAfterTagHead()) return true
            if (final || pending.length > options.maxPendingSyntaxCharacters) {
                recoverIncompleteTag(final)
                return false
            }
            // The candidate is a valid fragmented tag.  Waiting here is bounded by
            // the lexical recovery above; ordinary '<' text never reaches this path.
            return false
        }

        val nextTag = pending.indexOf('<').let { if (it < 0) Int.MAX_VALUE else it }
        val nextTick = pending.indexOf('`').let { if (it < 0) Int.MAX_VALUE else it }
        val nextEntity = pending.indexOf('&').let { if (it < 0) Int.MAX_VALUE else it }
        val boundary = minOf(nextTag, nextTick, nextEntity, pending.length)
        if (boundary == 0) return true
        appendVisibleText(pending.substring(0, boundary))
        pending.delete(0, boundary)
        return true
    }

    private fun drainCodeHeader(final: Boolean): Boolean {
        val newline = pending.indexOf('\n')
        if (newline >= 0) {
            // Language identifiers are intentionally discarded. The content is an
            // information panel, never executable source code.
            pending.delete(0, newline + 1)
            mode = Mode.CODE_BODY
            return true
        }
        if (final) {
            pending.clear()
            mode = Mode.NORMAL
            codeBlock = null
            diagnostics += ParserDiagnostic(
                DiagnosticLevel.WARNING,
                "Closed incomplete code fence header at end of stream",
            )
            return true
        }
        return false
    }

    private fun drainCodeBody(final: Boolean): Boolean {
        val closingFence = pending.indexOf("```")
        if (closingFence >= 0) {
            appendCodeText(pending.substring(0, closingFence))
            pending.delete(0, closingFence + 3)
            codeBlock = null
            mode = Mode.NORMAL
            suppressStructuralWhitespace = true
            return true
        }
        if (final) {
            appendCodeText(pending.toString())
            pending.clear()
            codeBlock = null
            mode = Mode.NORMAL
            diagnostics += ParserDiagnostic(
                DiagnosticLevel.WARNING,
                "Auto-closed code block at end of stream",
            )
            return true
        }

        // Keep up to two trailing backticks because the closing fence may straddle chunks.
        var keep = 0
        for (count in 1..minOf(2, pending.length)) {
            if (pending.substring(pending.length - count).all { it == '`' }) keep = count
        }
        val safeLength = pending.length - keep
        if (safeLength > 0) {
            appendCodeText(pending.substring(0, safeLength))
            pending.delete(0, safeLength)
        }
        return false
    }

    private fun drainDiscardBlock(final: Boolean): Boolean {
        val tag = discardTag ?: run {
            mode = Mode.NORMAL
            return true
        }
        val close = Regex("(?is)</\\s*${Regex.escape(tag)}\\s*>").find(pending)
        if (close != null) {
            pending.delete(0, close.range.last + 1)
            discardTag = null
            mode = Mode.NORMAL
            return true
        }
        if (final) {
            pending.clear()
            discardTag = null
            mode = Mode.NORMAL
            diagnostics += ParserDiagnostic(
                DiagnosticLevel.WARNING,
                "Dropped unterminated unsafe <$tag> block",
            )
            return true
        }
        // Retain only a short suffix so a closing tag split across chunks can complete.
        val keep = minOf(pending.length, tag.length + 16)
        if (pending.length > keep) {
            pending.delete(0, pending.length - keep)
        }
        return false
    }

    private fun handleTag(tag: ParsedTag, startOffset: Int) {
        val name = tag.name
        if (name == "img" && !tag.closing) {
            val label = tag.attributes["alt"]?.trim().orEmpty().ifBlank { "头像" }
            val classes = parseClassNames(tag.attributes["class"])
            val source = tag.attributes["src"]?.trim().orEmpty()
            val isAvatar = classes.any { it == "wx-avatar" || it == "wx-navatar" || it.contains("avatar") }
            if (isAvatar && isHttpsUrl(source)) {
                addNode(MutableRemoteImage(newId("avatar"), source, label, classes))
            } else if (isAvatar) {
                // The native renderer supplies a deterministic initial/placeholder
                // for failed or non-HTTPS avatars.  Do not put the model's alt text
                // into the bubble: that would shift the chat layout and duplicate
                // the speaker name.
                return
            } else {
                // Images in ordinary narrative content are never executable HTML.
                // Keep a compact, visible placeholder while dropping src/attributes.
                appendVisibleText("🖼️ [${label.take(MAX_LABEL_LENGTH)}]")
            }
            return
        }
        if (name in BLOCKED_CONTENT_TAGS) {
            return
        }
        if (name in BLOCKED_STANDALONE_TAGS) return

        if (tag.closing) {
            when (name) {
                "font", "span", "strong", "b", "em", "i", "u" -> closeInline(name)
                "details", "summary", "h1", "h2", "h3", "h4", "h5", "h6",
                "ul", "ol", "li", "card", "info-card", "chat-bubble", "bubble" ->
                    closeFrame(name)
                "div" -> closeFrame(name)
                "container", "section", "article", "wechat-chat", "wechat", "chat-header", "chat-time", "chatpage",
                "chat-message", "avatar", "table", "thead", "tbody", "tfoot", "tr", "th", "td", "button",
                "progress" -> closeFrame(name)
                "statebar" -> closeFrame(name)
                // Paragraphs are structural nodes, not just a newline in one
                // giant text run.  This keeps story-content rhythm stable while
                // the response is still streaming.
                "p" -> {
                    closeFrame(name)
                    appendLineBreakIfNeeded()
                }
                // Custom UI DSL closing tags
                "ua", "qb", "qf", "qc", "qd", "qe", "qe2", "qg", "qh",
                "ap-info", "qn2", "rm-item" -> closeFrame(name)
                // The info wrapper must remain a structural boundary so opening
                // metadata can be normalized without consuming the following story.
                "info" -> closeFrame(name)
                // Leaf protocol tags are transparent; their text is kept verbatim.
                "time", "place", "env", "weather", "world", "event" -> appendLineBreakIfNeeded()
                "la" -> { /* label text is already preserved */ }
                else -> if (name in options.allowedCustomTags || CustomUiTagRegistry.looksLikeCustomUiTag(name)) {
                    closeFrame(name)
                }
            }
            suppressStructuralWhitespace = name in STRUCTURAL_TAGS
            return
        }

        when (name) {
            "font" -> openInline(
                "font",
                color = ArgbColor.parseOrNull(tag.attributes["color"])
                    ?: parseVisualStyle(tag.attributes).foreground
                    ?: inlineState.color,
                style = parseInlineTextStyle(tag.attributes, inlineState.style),
            )
            "span" -> openInline(
                "span",
                color = parseVisualStyle(tag.attributes).foreground ?: inlineState.color,
                style = parseInlineTextStyle(tag.attributes, inlineState.style),
            )
            "strong", "b" -> openInline(name, style = inlineState.style.copy(weight = FontWeight.BOLD))
            "em", "i" -> openInline(name, style = inlineState.style.copy(italic = true))
            "u" -> openInline(name, style = inlineState.style.copy(underline = true))
            "br" -> addNode(MutableLineBreak(newId("br")))
            "hr" -> addNode(MutableDivider(newId("divider"), parseVisualStyle(tag.attributes)))
            "details" -> openDetails(tag, startOffset)
            "summary" -> openSummary()
            "h1", "h2", "h3", "h4", "h5", "h6" -> openHeading(name.last().digitToInt())
            "ul", "ol" -> openList(name == "ol")
            "li" -> openListItem()
            "card", "info-card" -> openCard(tag)
            "chat-bubble", "bubble" -> openBubble(tag)
            "container" -> openContainer(tag)
            "div", "section", "article" -> openContainer(tag, pathKind = name)
            "table" -> openContainer(tag, semanticClass = "semantic-table", pathKind = name)
            "thead", "tbody", "tfoot" -> openContainer(tag, semanticClass = "semantic-table-group", pathKind = name)
            "tr" -> openContainer(
                tag,
                semanticClass = "semantic-table-row",
                defaultDirection = ContainerDirection.HORIZONTAL,
                pathKind = name,
            )
            "th" -> openContainer(tag, semanticClass = "semantic-table-header-cell", pathKind = name)
            "td" -> openContainer(tag, semanticClass = "semantic-table-cell", pathKind = name)
            "button" -> openContainer(tag, semanticClass = "choice-btn", pathKind = name)
            "progress" -> openContainer(tag, semanticClass = "progress-bar", pathKind = name)
            "wechat-chat", "wechat" -> openContainer(
                tag = tag,
                semanticClass = "wechat-chat",
                pathKind = "wechat-chat",
            )
            "chat-header" -> openContainer(
                tag = tag,
                semanticClass = "chat-header",
                defaultDirection = ContainerDirection.HORIZONTAL,
                pathKind = "chat-header",
            )
            "chat-time" -> openContainer(
                tag = tag,
                semanticClass = "chat-time",
                defaultDirection = ContainerDirection.HORIZONTAL,
                pathKind = "chat-time",
            )
            "chat-message" -> openBubble(tag, pathKind = "chat-message")
            "chatpage" -> openContainer(tag, semanticClass = "chatpage", pathKind = "chatpage")
            "statebar" -> openDetails(
                tag = tag,
                startOffset = startOffset,
                semanticClass = "statebar",
                defaultTitle = "📊 状态信息",
            )
            "avatar" -> openContainer(
                tag = tag,
                semanticClass = "avatar",
                defaultDirection = ContainerDirection.HORIZONTAL,
                pathKind = "avatar",
            )
            "p" -> openContainer(
                tag = tag,
                semanticClass = "paragraph",
                pathKind = "paragraph",
            )
            // ── Custom UI DSL opening tags ────────────────────────────
            "ua" -> openUserProfileRoot(tag)
            "qb" -> openUserProfileCard(tag)
            "qf" -> openViewpointHeader(tag)
            "qc" -> openIdentitySummary(tag)
            "qd" -> openProfileName()
            "qe" -> openGender()
            "qe2" -> openAge()
            "qg" -> openProfileFieldGroup(tag)
            "qh" -> openLabeledField(tag)
            "ap-info" -> openApartmentInfoCard(tag)
            "qn2" -> openSectionTitle()
            "rm-item" -> openRoomInfoItem(tag)
            // Keep <info> as a dedicated, transparent semantic container.  The
            // nested field tags stay transparent because their <la> labels are
            // already part of the protocol text.
            "info" -> openContainer(
                tag = tag,
                semanticClass = "protocol-info",
                pathKind = "info",
            )
            "time" -> appendVisibleText("时间：")
            "place" -> appendVisibleText("地点：")
            "env" -> appendVisibleText("环境：")
            "weather" -> appendVisibleText("天气：")
            "world" -> appendVisibleText("世界：")
            "event" -> appendVisibleText("事件：")
            "la" -> { /* label text passes through */ }
            // Unknown tags that look like custom DSL → generic container
            else -> if (name in options.allowedCustomTags || CustomUiTagRegistry.looksLikeCustomUiTag(name)) {
                openGenericCustomContainer(tag)
            }
            // Complete unknown tags are stripped but harmless text content remains.
        }
        suppressStructuralWhitespace = name in STRUCTURAL_TAGS
        if (tag.selfClosing && name in STRUCTURAL_TAGS) closeFrame(name)
    }

    private fun openInline(tag: String, color: ArgbColor? = inlineState.color, style: InlineTextStyle = inlineState.style) {
        inlineFrames += InlineFrame(tag, inlineState)
        inlineState = InlineState(color = color, style = style)
    }

    private fun closeInline(tag: String) {
        val index = inlineFrames.indexOfLast { it.tag == tag || (tag in setOf("b", "strong") && it.tag in setOf("b", "strong")) || (tag in setOf("i", "em") && it.tag in setOf("i", "em")) }
        if (index < 0) return
        inlineState = inlineFrames[index].previous
        inlineFrames.subList(index, inlineFrames.size).clear()
    }

    private fun openDetails(
        tag: ParsedTag,
        startOffset: Int,
        semanticClass: String? = null,
        defaultTitle: String = options.defaultDetailsTitle,
    ) {
        val classes = buildSet {
            addAll(parseClassNames(tag.attributes["class"]))
            semanticClass?.let(::add)
        }
        val (detailsPath, detailsIndex) = nextChildParserPath("details")
        val node = MutableDetails(
            // Fold state is persisted by this ID. It deliberately excludes token/text
            // counts so the same structural node keeps its identity while streaming.
            id = "${options.messageId}:offset-$startOffset:$detailsPath",
            parserPath = detailsPath,
            startOffset = startOffset,
            classNames = classes,
            initiallyExpanded = tag.attributes.containsKey("open") || options.detailsInitiallyExpanded,
            style = parseVisualStyle(tag.attributes),
            defaultTitle = defaultTitle,
        )
        addNode(node)
        frames += DetailsFrame(node, tag.name, inlineFrames.size, detailsPath)
    }

    private fun openSummary() {
        val details = frames.asReversed().filterIsInstance<DetailsFrame>().firstOrNull()
        val summary = details?.node?.summary ?: MutableSummary(newId("summary")).also(::addNode)
        // A repeated summary replaces the default/previous title rather than merging titles.
        if (summary.children.isNotEmpty()) {
            summary.children.clear()
            markTreeChanged(summary)
        }
        frames += SummaryFrame(summary, inlineFrames.size, nextChildParserPath("summary").first)
    }

    private fun openHeading(level: Int) {
        val node = MutableHeading(newId("heading"), level)
        addNode(node)
        frames += HeadingFrame(node, inlineFrames.size, nextChildParserPath("h$level").first)
    }

    private fun openList(ordered: Boolean) {
        val node = MutableListNode(newId("list"), ordered)
        addNode(node)
        frames += ListFrame(
            node,
            inlineFrames.size,
            nextChildParserPath(if (ordered) "ol" else "ul").first,
        )
    }

    private fun openListItem() {
        closeFrame("li")
        val list = frames.asReversed().filterIsInstance<ListFrame>().firstOrNull()
        if (list == null) {
            // Malformed standalone <li>: preserve content inside an implicit list.
            openList(ordered = false)
        }
        val resolvedList = frames.asReversed().filterIsInstance<ListFrame>().first()
        val item = MutableListItem(newId("list-item"))
        resolvedList.node.items += item
        markTreeChanged(resolvedList.node)
        frames += ListItemFrame(item, inlineFrames.size, nextChildParserPath("li").first)
    }

    private fun openCard(tag: ParsedTag) {
        val node = MutableCard(
            id = newId("card"),
            classNames = parseClassNames(tag.attributes["class"]),
            style = parseVisualStyle(tag.attributes),
        )
        addNode(node)
        frames += CardFrame(node, tag.name, inlineFrames.size, nextChildParserPath("card").first)
    }

    private fun openBubble(tag: ParsedTag, pathKind: String = "chat-bubble") {
        val classes = parseClassNames(tag.attributes["class"])
        val side = when (tag.attributes["side"]?.lowercase(Locale.ROOT)) {
            "right", "end", "user" -> BubbleSide.END
            else -> if ("wx-right" in classes || "wx-msg--right" in classes) BubbleSide.END else BubbleSide.START
        }
        val node = MutableBubble(
            id = newId("bubble"),
            speaker = tag.attributes["speaker"]?.take(MAX_LABEL_LENGTH),
            side = side,
            style = parseVisualStyle(tag.attributes),
        )
        addNode(node)
        frames += BubbleFrame(node, tag.name, inlineFrames.size, nextChildParserPath(pathKind).first)
    }

    private fun openContainer(
        tag: ParsedTag,
        semanticClass: String? = null,
        defaultDirection: ContainerDirection = ContainerDirection.VERTICAL,
        pathKind: String = "container",
    ) {
        val direction = when (tag.attributes["direction"]?.lowercase(Locale.ROOT)) {
            "horizontal", "row" -> ContainerDirection.HORIZONTAL
            "vertical", "column" -> ContainerDirection.VERTICAL
            else -> defaultDirection
        }
        val classes = parseClassNames(tag.attributes["class"])
        if ("wx-msg" in classes) {
            openBubble(tag, pathKind = "wx-msg")
            return
        }
        val node = MutableContainer(
            id = newId("container"),
            classNames = buildSet {
                addAll(classes)
                semanticClass?.let(::add)
            },
            direction = direction,
            style = parseVisualStyle(tag.attributes),
        )
        addNode(node)
        frames += ContainerFrame(node, tag.name, inlineFrames.size, nextChildParserPath(pathKind).first)
    }

    // ── Custom UI DSL open helpers ────────────────────────────────────

    private fun openUserProfileRoot(tag: ParsedTag) {
        val node = MutableUserProfileRoot(newId("ua"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += UserProfileRootFrame(node, inlineFrames.size, nextChildParserPath("ua").first)
    }

    private fun openUserProfileCard(tag: ParsedTag) {
        val node = MutableUserProfileCard(newId("qb"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += UserProfileCardFrame(node, inlineFrames.size, nextChildParserPath("qb").first)
    }

    private fun openViewpointHeader(tag: ParsedTag) {
        val node = MutableViewpointHeader(newId("qf"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += ViewpointHeaderFrame(node, inlineFrames.size, nextChildParserPath("qf").first)
    }

    private fun openIdentitySummary(tag: ParsedTag) {
        val node = MutableIdentitySummary(newId("qc"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += IdentitySummaryFrame(node, inlineFrames.size, nextChildParserPath("qc").first)
    }

    private fun openProfileName() {
        val node = MutableProfileName(newId("qd"))
        addNode(node)
        frames += InlineTextCaptureFrame(
            tag = "qd",
            textReceiver = { node.text.append(it); markTreeChanged(node) },
            depth = inlineFrames.size,
            path = nextChildParserPath("qd").first,
        )
    }

    private fun openGender() {
        val node = MutableGender(newId("qe"))
        addNode(node)
        frames += InlineTextCaptureFrame(
            tag = "qe",
            textReceiver = { node.text.append(it); markTreeChanged(node) },
            depth = inlineFrames.size,
            path = nextChildParserPath("qe").first,
        )
    }

    private fun openAge() {
        val node = MutableAge(newId("qe2"))
        addNode(node)
        frames += InlineTextCaptureFrame(
            tag = "qe2",
            textReceiver = { node.text.append(it); markTreeChanged(node) },
            depth = inlineFrames.size,
            path = nextChildParserPath("qe2").first,
        )
    }

    private fun openProfileFieldGroup(tag: ParsedTag) {
        val node = MutableProfileFieldGroup(newId("qg"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += ProfileFieldGroupFrame(node, inlineFrames.size, nextChildParserPath("qg").first)
    }

    private fun openLabeledField(tag: ParsedTag) {
        val label = tag.attributes["data-label"]
        val node = MutableLabeledField(newId("qh"), label, parseVisualStyle(tag.attributes))
        addNode(node)
        frames += LabeledFieldFrame(node, inlineFrames.size, nextChildParserPath("qh").first)
    }

    private fun openApartmentInfoCard(tag: ParsedTag) {
        val node = MutableApartmentInfoCard(newId("ap-info"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += ApartmentInfoCardFrame(node, inlineFrames.size, nextChildParserPath("ap-info").first)
    }

    private fun openSectionTitle() {
        val node = MutableSectionTitle(newId("qn2"))
        addNode(node)
        frames += InlineTextCaptureFrame(
            tag = "qn2",
            textReceiver = { node.text.append(it); markTreeChanged(node) },
            depth = inlineFrames.size,
            path = nextChildParserPath("qn2").first,
        )
    }

    private fun openRoomInfoItem(tag: ParsedTag) {
        val node = MutableRoomInfoItem(newId("rm-item"), parseVisualStyle(tag.attributes))
        addNode(node)
        frames += RoomInfoItemFrame(node, inlineFrames.size, nextChildParserPath("rm-item").first)
    }

    private fun openGenericCustomContainer(tag: ParsedTag) {
        val node = MutableGenericCustomContainer(newId("generic-custom"), tag.name, parseVisualStyle(tag.attributes))
        addNode(node)
        frames += GenericCustomContainerFrame(node, inlineFrames.size, nextChildParserPath("generic-custom").first)
    }

    private fun closeFrame(tag: String) {
        val index = frames.indexOfLast { it.tag == tag }
        if (index <= 0) return
        while (frames.lastIndex >= index) closeTopFrame()
    }

    private fun closeTopFrame() {
        if (frames.size <= 1) return
        val removed = frames.removeAt(frames.lastIndex)
        restoreInlineDepth(removed.inlineDepth)
        if (removed is DetailsFrame) {
            val frozen = removed.node.freeze() as DetailsNode
            diagnostics += ParserDiagnostic(
                DiagnosticLevel.INFO,
                "PARSER_DETAILS nodeId=${frozen.id} title=${frozen.summary.plainText} " +
                    "parserPath=${frozen.parserPath} startOffset=${frozen.startOffset} " +
                    "childrenCount=${frozen.children.size} descendantCount=${frozen.descendantCount()}",
            )
        }
    }

    private fun RenderNode.descendantCount(): Int = when (this) {
        is DetailsNode -> children.size + children.sumOf { it.descendantCount() }
        is ContainerNode -> children.size + children.sumOf { it.descendantCount() }
        is CardNode -> children.size + children.sumOf { it.descendantCount() }
        is ChatBubbleNode -> children.size + children.sumOf { it.descendantCount() }
        is HeadingNode -> children.size + children.sumOf { it.descendantCount() }
        is ListNode -> items.sumOf { it.children.size + it.children.sumOf { node -> node.descendantCount() } }
        is SummaryNode -> children.size + children.sumOf { it.descendantCount() }
        is UserProfileRootNode -> children.size + children.sumOf { it.descendantCount() }
        is UserProfileCardNode -> children.size + children.sumOf { it.descendantCount() }
        is ViewpointHeaderNode -> children.size + children.sumOf { it.descendantCount() }
        is IdentitySummaryNode -> children.size + children.sumOf { it.descendantCount() }
        is ProfileFieldGroupNode -> children.size + children.sumOf { it.descendantCount() }
        is LabeledFieldNode -> children.size + children.sumOf { it.descendantCount() }
        is ApartmentInfoCardNode -> children.size + children.sumOf { it.descendantCount() }
        is RoomInfoItemNode -> children.size + children.sumOf { it.descendantCount() }
        is GenericCustomContainerNode -> children.size + children.sumOf { it.descendantCount() }
        else -> 0
    }

    private fun restoreInlineDepth(depth: Int) {
        while (inlineFrames.size > depth) {
            inlineState = inlineFrames.removeAt(inlineFrames.lastIndex).previous
        }
    }

    private fun appendVisibleText(raw: String) {
        var text = decodeBasicEntities(raw)
        if (suppressStructuralWhitespace) {
            text = text.trimStart(' ', '\t', '\r', '\n')
            if (text.isEmpty()) return
            suppressStructuralWhitespace = false
        }
        if (text.isEmpty()) return

        var segmentStart = 0
        text.forEachIndexed { index, char ->
            if (char == '\n') {
                if (index > segmentStart) appendTextSegment(text.substring(segmentStart, index).trimEnd('\r'))
                addNode(MutableLineBreak(newId("br")))
                segmentStart = index + 1
            }
        }
        if (segmentStart < text.length) appendTextSegment(text.substring(segmentStart))
    }

    private fun appendTextSegment(text: String) {
        if (text.isEmpty()) return
        // Check if the current frame is an inline text capture frame
        val currentFrame = frames.lastOrNull()
        if (currentFrame is InlineTextCaptureFrame) {
            currentFrame.captureText(text)
            return
        }
        val children = currentChildren()
        val previous = children.lastOrNull() as? MutableText
        if (previous != null && previous.color == inlineState.color && previous.style == inlineState.style) {
            previous.text.append(text)
            markTreeChanged(previous)
        } else {
            addNode(MutableText(
                id = newId(if (inlineState.color == null) "text" else "colored"),
                color = inlineState.color,
                style = inlineState.style,
                initialText = text,
            ))
        }
    }

    private fun appendLineBreakIfNeeded() {
        if (currentChildren().lastOrNull() !is MutableLineBreak) {
            addNode(MutableLineBreak(newId("br")))
        }
    }

    private fun addNode(node: MutableNode) {
        currentChildren() += node
        markTreeChanged(node)
    }

    private fun appendCodeText(text: String) {
        if (text.isEmpty()) return
        val node = codeBlock ?: return
        node.text.append(text)
        markTreeChanged(node)
    }

    /**
     * Invalidates only the mutated node and its currently open structural ancestors.
     * Closed siblings retain their frozen value across streaming snapshots, so appending
     * to a long message does not recursively rebuild the complete render tree.
     */
    private fun markTreeChanged(node: MutableNode?) {
        node?.invalidate()
        frames.forEach { it.owner?.invalidate() }
        treeVersion++
    }

    private fun currentChildren(): MutableList<MutableNode> = frames.last().children

    private fun newId(kind: String): String = "${options.messageId}:$kind:${nextNodeNumber++}"

    /**
     * Returns a deterministic structural path plus the sibling index for [kind].
     * Unlike [newId], this path is unaffected by text nodes or token chunk boundaries.
     */
    private fun nextChildParserPath(kind: String): Pair<String, Int> {
        val parent = frames.last().parserPath
        val counterKey = "$parent/$kind"
        val index = nextStructuralIndex[counterKey] ?: 0
        nextStructuralIndex[counterKey] = index + 1
        return "$parent/$kind[$index]" to index
    }

    private fun parseTag(raw: String): ParsedTag? {
        // Some models emit `< img ...>` instead of `<img ...>`. It is a common
        // recoverable typo in group-chat templates and must not drop the avatar.
        val normalizedRaw = raw
            .replaceFirst(Regex("^<\\s+"), "<")
            // Smart quotes are common when a model copies a rich-text template.
            // Normalize only inside the bounded tag candidate; text content is
            // never rewritten here.
            .replace('“', '"')
            .replace('”', '"')
            .replace('‘', '\'')
            .replace('’', '\'')
            // Repair the frequent `<spanclass="...">`/`<divclass="...">`
            // typo without broadening the accepted protocol vocabulary.
            .replace(
                Regex("(?is)^<(span|div|section|article|p|font)class\\s*="),
                "<$1 class=",
            )
        if (normalizedRaw.startsWith("<!--")) return null
        val match = TAG_PATTERN.matchEntire(normalizedRaw) ?: return null
        val closing = match.groupValues[1].isNotEmpty()
        val name = match.groupValues[2].lowercase(Locale.ROOT)
        // Unknown but well-formed HTML is still safe to consume as a
        // transparent wrapper. Only the bounded tag vocabulary gets semantic
        // nodes; all other safe names preserve their visible child text.
        if (name !in KNOWN_TAG_NAMES && name !in options.allowedCustomTags) return null
        val body = match.groupValues[3]
        if (closing && body.isNotBlank()) return null
        if (!closing && !isAttributeSequence(body, allowPartial = false)) return null
        val selfClosing = body.trimEnd().endsWith('/') || name in VOID_TAGS
        return ParsedTag(
            name,
            closing,
            selfClosing,
            parseAttributes(body, allowRemoteImageSource = name == "img"),
        )
    }

    private fun parseAttributes(source: String, allowRemoteImageSource: Boolean = false): Map<String, String> {
        val result = linkedMapOf<String, String>()
        ATTRIBUTE_PATTERN.findAll(source).forEach { match ->
            val name = match.groupValues[1].lowercase(Locale.ROOT)
            if (name.startsWith("on") || name == "href" || (name == "src" && !allowRemoteImageSource)) return@forEach
            val value = match.groupValues.drop(2).firstOrNull { it.isNotEmpty() } ?: ""
            if (value.length <= MAX_ATTRIBUTE_LENGTH) result[name] = value
        }
        return result
    }

    private fun parseClassNames(value: String?): Set<String> = value.orEmpty()
        .split(CLASS_SEPARATOR)
        .asSequence()
        .map { it.trim().lowercase(Locale.ROOT) }
        .filter { it.matches(SAFE_CLASS_NAME) }
        .take(12)
        .toSet()

    private fun parseStyleDeclarations(attributes: Map<String, String>): Map<String, String> {
        val declarations = linkedMapOf<String, String>()
        attributes["style"]?.split(';')?.forEach { declaration ->
            val separator = declaration.indexOf(':')
            if (separator > 0) {
                val name = declaration.substring(0, separator).trim().lowercase(Locale.ROOT)
                val value = declaration.substring(separator + 1).trim()
                if (name in SAFE_STYLE_PROPERTIES && value.none { it == '<' || it == '>' }) {
                    declarations[name] = value
                }
            }
        }
        SAFE_STYLE_PROPERTIES.forEach { name -> attributes[name]?.let { declarations[name] = it } }
        return declarations
    }

    private fun parseVisualStyle(attributes: Map<String, String>): VisualStyle {
        val declarations = parseStyleDeclarations(attributes)

        val backgroundValue = declarations["background"] ?: declarations["background-color"]
        val gradient = parseGradient(backgroundValue)
        val background = if (gradient == null) ArgbColor.parseOrNull(backgroundValue) else null
        return VisualStyle(
            foreground = ArgbColor.parseOrNull(declarations["color"]),
            background = background,
            gradient = gradient,
            borderColor = ArgbColor.parseOrNull(declarations["border-color"]),
            borderWidthDp = parseDimension(declarations["border-width"], 0f, 8f),
            cornerRadiusDp = parseDimension(declarations["border-radius"], 0f, 40f),
            paddingDp = parseDimension(declarations["padding"], 0f, 32f),
            marginVerticalDp = parseDimension(
                declarations["margin-vertical"] ?: declarations["margin"],
                0f,
                32f,
            ),
            horizontalAlignment = when (declarations["text-align"]?.lowercase(Locale.ROOT)) {
                "center" -> TextAlignment.CENTER
                "right", "end" -> TextAlignment.END
                "left", "start" -> TextAlignment.START
                else -> null
            },
            alpha = declarations["opacity"]?.toFloatOrNull()?.coerceIn(0f, 1f),
            widthFraction = parsePercentage(declarations["width"]),
        )
    }

    private fun parseInlineTextStyle(
        attributes: Map<String, String>,
        inherited: InlineTextStyle,
    ): InlineTextStyle {
        val declarations = parseStyleDeclarations(attributes)
        val requestedSize = declarations["font-size"] ?: attributes["size"]
        val requestedWeight = declarations["font-weight"]?.trim()?.lowercase(Locale.ROOT)
        return inherited.copy(
            fontSizeSp = parseDimension(requestedSize, 10f, 28f) ?: inherited.fontSizeSp,
            weight = when (requestedWeight) {
                "bold", "700", "800", "900" -> FontWeight.BOLD
                "600", "semibold", "semi-bold" -> FontWeight.SEMIBOLD
                "500", "medium" -> FontWeight.MEDIUM
                "normal", "400" -> FontWeight.NORMAL
                else -> inherited.weight
            },
            italic = when (declarations["font-style"]?.trim()?.lowercase(Locale.ROOT)) {
                "italic", "oblique" -> true
                "normal" -> false
                else -> inherited.italic
            },
            underline = declarations["text-decoration"]
                ?.lowercase(Locale.ROOT)
                ?.contains("underline")
                ?: inherited.underline,
            lineHeightSp = parseDimension(declarations["line-height"], 10f, 40f)
                ?: inherited.lineHeightSp,
            alignment = when ((declarations["text-align"] ?: attributes["align"])?.lowercase(Locale.ROOT)) {
                "center" -> TextAlignment.CENTER
                "right", "end" -> TextAlignment.END
                "left", "start" -> TextAlignment.START
                else -> inherited.alignment
            },
        )
    }

    private fun parseGradient(source: String?): LinearGradientStyle? {
        val match = source?.let { GRADIENT_PATTERN.matchEntire(it.trim()) } ?: return null
        val angle = match.groupValues[1].toFloatOrNull()?.coerceIn(0f, 360f) ?: 180f
        val start = ArgbColor.parseOrNull(match.groupValues[2]) ?: return null
        val end = ArgbColor.parseOrNull(match.groupValues[3]) ?: return null
        return LinearGradientStyle(start, end, angle)
    }

    private fun parseDimension(value: String?, min: Float, max: Float): Float? {
        val number = value?.trim()?.replace(Regex("(?i)(sp|dp|px)$"), "")?.toFloatOrNull() ?: return null
        return number.coerceIn(min, max)
    }

    private fun parsePercentage(value: String?): Float? {
        val match = value?.trim()?.let(PERCENTAGE_PATTERN::matchEntire) ?: return null
        return (match.groupValues[1].toFloatOrNull() ?: return null).coerceIn(0f, 100f) / 100f
    }

    private fun decodeBasicEntities(value: String): String = value
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)

    private fun findTagEnd(source: CharSequence): Int {
        var quote: Char? = null
        for (index in 1 until source.length) {
            val char = source[index]
            if (quote != null) {
                if (char == quote) quote = null
            } else if (char == '\'' || char == '"') {
                quote = char
            } else if (char == '>') {
                return index
            }
        }
        return -1
    }

    private fun isPotentialTagPrefix(source: CharSequence): Boolean {
        if (source.isEmpty() || source[0] != '<') return false
        if (source.length == 1) return true
        var body = source.substring(1)
        if (body.firstOrNull()?.isWhitespace() == true) {
            body = body.trimStart()
            if (body.isEmpty()) return true
            val possibleName = body.removePrefix("/").takeWhile { it.isAsciiTagNameChar() }
                .lowercase(Locale.ROOT)
            // The only tolerated whitespace after '<' is the provider's common
            // malformed image spelling: < img ...>.  Treat comparisons such as
            // "a < b" as text even when the next letter happens to prefix <b>.
            if (possibleName.isEmpty() || !"img".startsWith(possibleName)) return false
        }
        if (COMMENT_PREFIX.startsWith(body) || body.startsWith(COMMENT_PREFIX) ||
            CDATA_PREFIX.startsWith(body) || body.startsWith(CDATA_PREFIX) ||
            body.startsWith("?")
        ) {
            return true
        }
        val nameStart = if (body.startsWith('/')) 1 else 0
        if (nameStart >= body.length) return true
        if (!body[nameStart].isAsciiTagNameStart()) return false
        val name = body.substring(nameStart).takeWhile { it.isAsciiTagNameChar() }
        if (name.isEmpty()) return false
        // A CJK character or punctuation immediately after the name means this is
        // prose, not an HTML token. Whitespace may begin an attribute list.
        val nextIndex = 1 + nameStart + name.length
        if (nextIndex < source.length) {
            val next = source[nextIndex]
            if (!next.isWhitespace() && next != '>' && next != '/' &&
                next != '?' && !next.isAsciiTagNameChar()
            ) return false
        }
        if (name.length > MAX_TAG_NAME_LENGTH) return false
        val normalizedName = name.lowercase(Locale.ROOT)
        val suffix = body.substring(nameStart + name.length)
        if (suffix.isEmpty()) {
            val completeClosing = body.startsWith("/") &&
                nextIndex < source.length && source[nextIndex] == '>'
            return normalizedName in KNOWN_TAG_NAMES ||
                normalizedName in options.allowedCustomTags ||
                completeClosing
        }
        if (suffix.first() == '>') return true
        if (!suffix.first().isWhitespace() && suffix.first() !in setOf('/', '?')) return false
        val complete = '>' in suffix
        if (
            !complete &&
            normalizedName !in KNOWN_TAG_NAMES &&
            normalizedName !in options.allowedCustomTags
        ) return false
        if (!complete && (suffix.contains('<') || suffix.contains('\n') || suffix.contains('\r'))) {
            return true
        }
        val attributePrefix = if (complete) suffix.substringBefore('>') else suffix
        return isAttributeSequence(attributePrefix, allowPartial = !complete)
    }

    private fun recoverIncompleteTag(final: Boolean) {
        val source = pending.toString()
        appendVisibleText(source)
        diagnostics += ParserDiagnostic(
            DiagnosticLevel.WARNING,
            if (final) "Recovered incomplete tag at end of stream"
            else "Recovered overlong incomplete tag (${source.length} chars)",
        )
        pending.clear()
    }

    /** Releases prose as soon as a tag head is followed by a non-attribute word. */
    private fun recoverClearlyProseAfterTagHead(): Boolean {
        val source = pending.toString()
        val nameStart = if (source.startsWith("</")) 2 else 1
        val name = source.substring(nameStart).takeWhile { it.isAsciiTagNameChar() }
        if (name.isBlank()) return false
        val nameEnd = nameStart + name.length
        if (nameEnd >= source.length || !source[nameEnd].isWhitespace()) return false
        if (looksLikeAttributeStart(source, nameEnd)) return false
        val known = KNOWN_TAG_NAMES.contains(name.lowercase(Locale.ROOT))
        val suffix = source.substring(nameEnd).trimStart()
        if (suffix.isEmpty()) {
            if (!known && name.length <= 2) {
                appendVisibleText(source.substring(0, nameEnd))
                pending.delete(0, nameEnd)
                return true
            }
            return false
        }
        // A known tag followed by an ASCII word may still be receiving a
        // fragmented attribute (`<font c` → `<font color=`). Wait for that
        // delimiter; non-ASCII prose/newline is unambiguously body text.
        if (known && suffix.isNotEmpty() && suffix.all { it.isAsciiTagNameChar() || it.isWhitespace() }) {
            return false
        }
        // Once this is known to be prose/invalid attribute syntax, release the
        // complete buffered candidate as text. Partial tag heads are never lost.
        appendVisibleText(source)
        pending.clear()
        return true
    }

    private fun looksLikeAttributeStart(source: String, nameEnd: Int): Boolean {
        if (nameEnd >= source.length) return false
        val suffix = source.substring(nameEnd).trimStart()
        if (suffix.isEmpty()) return false
        if (suffix.startsWith(">") || suffix.startsWith("/>") || suffix.startsWith("?>")) return true
        return Regex("^[A-Za-z_:][A-Za-z0-9_.:-]*\\s*=").containsMatchIn(suffix)
    }

    /** Strict, streaming-safe attribute lexer. Invalid prose can never borrow a
     * later structural `>` and become a synthetic tag candidate. */
    private fun isAttributeSequence(source: String, allowPartial: Boolean): Boolean {
        var index = 0
        while (index < source.length) {
            while (index < source.length && source[index].isWhitespace()) {
                if (source[index] == '\n' || source[index] == '\r') return false
                index++
            }
            if (index >= source.length) return true
            if (source[index] == '/' || source[index] == '?') {
                index++
                while (index < source.length && source[index].isWhitespace()) index++
                return index == source.length
            }
            if (!source[index].isAsciiAttributeNameStart()) return false
            index++
            while (index < source.length && source[index].isAsciiAttributeNameChar()) index++
            if (index < source.length && !source[index].isWhitespace() && source[index] != '=') return false
            while (index < source.length && source[index].isWhitespace()) {
                if (source[index] == '\n' || source[index] == '\r') return false
                index++
            }
            if (index >= source.length || source[index] != '=') continue // Boolean attribute.
            index++
            while (index < source.length && source[index].isWhitespace()) {
                if (source[index] == '\n' || source[index] == '\r') return false
                index++
            }
            if (index >= source.length) return allowPartial
            val quote = source[index].takeIf { it == '\'' || it == '"' }
            if (quote != null) {
                index++
                while (index < source.length && source[index] != quote) {
                    if (source[index] == '<' || source[index] == '>' || source[index] == '\n' || source[index] == '\r') {
                        return false
                    }
                    index++
                }
                if (index >= source.length) return allowPartial
                index++
            } else {
                val valueStart = index
                while (index < source.length && !source[index].isWhitespace()) {
                    if (source[index] in "<'\"=>`") return false
                    index++
                }
                if (index == valueStart) return false
            }
        }
        return true
    }

    private fun Char.isAsciiTagNameChar(): Boolean =
        this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9' || this == '-'

    private fun Char.isAsciiTagNameStart(): Boolean = this in 'a'..'z' || this in 'A'..'Z'

    private fun Char.isAsciiAttributeNameStart(): Boolean = isAsciiTagNameStart() || this == '_' || this == ':'

    private fun Char.isAsciiAttributeNameChar(): Boolean =
        isAsciiAttributeNameStart() || this in '0'..'9' || this == '.' || this == '-'

    companion object {
        private const val ROOT_PARSER_PATH = "root"
        private const val MAX_ATTRIBUTE_LENGTH = 1_024
        private const val MAX_LABEL_LENGTH = 80
        private const val MAX_TAG_NAME_LENGTH = 48
        private const val MAX_ENTITY_LENGTH = 8
        private const val COMMENT_PREFIX = "!--"
        private const val CDATA_PREFIX = "![CDATA["

        private val TAG_PATTERN = Regex("(?is)<\\s*(/)?\\s*([a-z][a-z0-9-]*)\\s*([^>]*)>")
        private val ATTRIBUTE_PATTERN = Regex(
            "(?is)([a-z_:][a-z0-9_:.\\-]*)\\s*(?:=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s'\"=<>`]+)))?",
        )
        private val CLASS_SEPARATOR = Regex("\\s+")
        private val SAFE_CLASS_NAME = Regex("[a-z0-9_-]{1,48}")
        private val GRADIENT_PATTERN = Regex(
            "(?i)linear-gradient\\(\\s*(?:(\\d+(?:\\.\\d+)?)deg\\s*,\\s*)?(#[0-9a-f]{3,8})\\s*,\\s*(#[0-9a-f]{3,8})\\s*\\)",
        )
        private val PERCENTAGE_PATTERN = Regex("(\\d+(?:\\.\\d+)?)%")
        private val BASIC_ENTITIES = setOf("&lt;", "&gt;", "&quot;", "&#39;", "&amp;")

        private val VOID_TAGS = setOf("br", "hr", "input", "img", "meta", "link")
        private val KNOWN_TAG_NAMES = setOf(
            "font", "span", "strong", "b", "em", "i", "u", "br", "hr", "img",
            "details", "summary", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li",
            "card", "info-card", "chat-bubble", "bubble", "container", "div", "section", "article", "p",
            "wechat-chat", "wechat", "chat-header", "chat-time", "chatpage", "chat-message", "avatar",
            "table", "thead", "tbody", "tfoot", "tr", "th", "td", "button", "progress",
            "statebar", "info", "time", "place", "env", "weather", "world", "event", "la",
            "ua", "qb", "qf", "qc", "qd", "qe", "qe2", "qg", "qh", "ap-info", "qn2", "rm-item",
            "script", "style", "iframe", "object", "embed", "form", "svg", "math", "canvas",
            "audio", "video", "input", "source", "link", "meta", "base",
        )
        private val BLOCKED_CONTENT_TAGS = setOf(
            "script", "style", "iframe", "object", "embed", "form",
            "svg", "math", "canvas", "audio", "video",
        )
        private val BLOCKED_STANDALONE_TAGS = setOf(
            "input", "img", "source", "link", "meta", "base",
        )
        private val STRUCTURAL_TAGS = setOf(
            "details", "summary", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li",
            "card", "info-card", "chat-bubble", "bubble", "container", "div", "section", "article", "p", "hr", "br",
            "wechat-chat", "wechat", "chat-header", "chat-time", "chat-message", "avatar",
            "info", "chatpage", "statebar", "table", "thead", "tbody", "tfoot", "tr", "th", "td",
            "button", "progress",
        )

        private fun isHttpsUrl(value: String): Boolean =
            runCatching { java.net.URI(value).scheme.equals("https", ignoreCase = true) }.getOrDefault(false)
        private val SAFE_STYLE_PROPERTIES = setOf(
            "color", "background", "background-color", "border-color", "border-width",
            "border-radius", "padding", "margin", "margin-vertical", "text-align", "opacity", "width",
            "font-size", "font-weight", "font-style", "text-decoration", "line-height",
        )

        private fun resolveDetailsTheme(classes: Set<String>, title: String): DetailsTheme {
            val key = (classes.joinToString(" ") + " " + title).lowercase(Locale.ROOT)
            return when {
                Regex("记忆|memory|(?:^|\\s)mem(?:\\s|$)").containsMatchIn(key) -> DetailsTheme.MEMORY
                Regex("战斗|combat|battle|status").containsMatchIn(key) -> DetailsTheme.COMBAT
                Regex("日记|diary|journal").containsMatchIn(key) -> DetailsTheme.DIARY
                Regex("当前情况|当前环境|场景信息|场景|scene|current[-_ ]?(?:scene|situation)")
                    .containsMatchIn(key) -> DetailsTheme.SCENE
                Regex("世界|world").containsMatchIn(key) -> DetailsTheme.WORLD
                Regex("角色|用户|npc|character|(?:^|\\s)(?:user|role|a)(?:\\s|$)").containsMatchIn(key) -> DetailsTheme.ROLE
                else -> DetailsTheme.DEFAULT
            }
        }
    }
}

/** Convenience for non-streaming stored messages. */
fun parseRichText(
    source: String,
    options: ParserOptions = ParserOptions(),
): ParseSnapshot = StreamingRichTextParser(options).apply { append(source) }.finish()

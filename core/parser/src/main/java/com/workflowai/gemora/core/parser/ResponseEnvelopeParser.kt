package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.GenerationPhase
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.ResponseSegment
import com.workflowai.gemora.core.model.render.ResponseSegmentPlacement
import com.workflowai.gemora.core.model.render.ResponseSegmentSyntax
import com.workflowai.gemora.core.model.render.ResponseSegmentType
import java.util.Locale

data class ResponseEnvelopeSnapshot(
    val document: RenderDocument,
    val visibleDelta: String = "",
    val visibleSource: String = "",
    val templateProcessText: String = "",
    val phase: GenerationPhase = GenerationPhase.CONTENT,
    val receivedCharacters: Int = 0,
)

/**
 * One lossless response entry point. Prompt-authored process/control blocks are
 * retained as non-rendered segments while all remaining content goes through the
 * same tolerant rich parser. Nothing is deleted before it has a durable lane.
 */
class ResponseEnvelopeParser(
    private val options: ParserOptions = ParserOptions(),
) {
    private val hiddenSplitter = HiddenProtocolSplitter(options.messageId)
    private val markdownSplitter = MarkdownProcessSplitter(options.messageId)
    private val detailsSplitter = DetailsProcessSplitter(options.messageId)
    private val richParser = StreamingRichTextParser(options)
    private val assembler = RenderDocumentAssembler()
    private val visibleSource = StringBuilder()
    private var receivedCharacters = 0
    private var finished = false

    @Synchronized
    fun append(chunk: String): ResponseEnvelopeSnapshot {
        check(!finished) { "Cannot append after finish()" }
        receivedCharacters += chunk.length
        val first = hiddenSplitter.append(chunk)
        val second = markdownSplitter.append(first)
        val visible = detailsSplitter.append(second)
        if (visible.isNotEmpty()) {
            visibleSource.append(visible)
            richParser.append(visible)
        }
        return snapshot(visible)
    }

    @Synchronized
    fun snapshot(): ResponseEnvelopeSnapshot = snapshot("")

    @Synchronized
    fun finish(): ResponseEnvelopeSnapshot {
        if (!finished) {
            val firstTail = hiddenSplitter.finish()
            val secondTail = markdownSplitter.append(firstTail) + markdownSplitter.finish()
            val visibleTail = detailsSplitter.append(secondTail) + detailsSplitter.finish()
            if (visibleTail.isNotEmpty()) {
                visibleSource.append(visibleTail)
                richParser.append(visibleTail)
            }
            finished = true
        }
        val parsed = richParser.finish()
        val document = assembler.assemble(
            nodes = parsed.nodes,
            source = visibleSource.toString(),
            diagnostics = parsed.diagnostics,
            isComplete = true,
            responseSegments = segments(),
        )
        return ResponseEnvelopeSnapshot(
            document = document,
            visibleSource = visibleSource.toString(),
            templateProcessText = displayTemplateText(),
            phase = phase(),
            receivedCharacters = receivedCharacters,
        )
    }

    private fun snapshot(visibleDelta: String): ResponseEnvelopeSnapshot {
        val parsed = richParser.snapshot()
        val document = assembler.assemble(
            nodes = parsed.nodes,
            source = visibleSource.toString(),
            diagnostics = parsed.diagnostics,
            responseSegments = segments(),
        )
        return ResponseEnvelopeSnapshot(
            document = document,
            visibleDelta = visibleDelta,
            visibleSource = visibleSource.toString(),
            templateProcessText = displayTemplateText(),
            phase = phase(),
            receivedCharacters = receivedCharacters,
        )
    }

    private fun segments(): List<ResponseSegment> =
        (
            hiddenSplitter.segments + listOfNotNull(hiddenSplitter.activeSegment) +
                markdownSplitter.segments + listOfNotNull(markdownSplitter.activeSegment) +
                detailsSplitter.segments + listOfNotNull(detailsSplitter.activeSegment)
            )
            .sortedBy { it.sourceStart }

    private fun displayTemplateText(): String {
        val active = listOf(
            hiddenSplitter.activeTemplateText,
            markdownSplitter.activeTemplateText,
            detailsSplitter.activeTemplateText,
        )
            .filter(String::isNotBlank)
            .joinToString("\n")
        if (active.isNotBlank()) return active
        if (visibleSource.any { !it.isWhitespace() }) return ""
        return segments().lastOrNull { it.type == ResponseSegmentType.TEMPLATE_PROCESS }?.text.orEmpty()
    }

    private fun phase(): GenerationPhase =
        if (displayTemplateText().isNotBlank() && visibleSource.none { !it.isWhitespace() }) {
            GenerationPhase.THINKING
        } else {
            GenerationPhase.CONTENT
        }
}

/**
 * Captures the prompt-authored Markdown thought block used by older Mora
 * templates. It is deliberately limited to the beginning of the visible lane
 * and requires an explicit thought marker, so `**Summary:** 当前情况` remains UI.
 */
private class MarkdownProcessSplitter(private val messageId: String) {
    private enum class Mode { UNDECIDED, CAPTURING, VISIBLE }

    private var mode = Mode.UNDECIDED
    private val pending = StringBuilder()
    private var totalCharacters = 0
    private var startOffset = 0
    val segments = mutableListOf<ResponseSegment>()

    val activeTemplateText: String
        get() = if (mode == Mode.CAPTURING) clean(pending.toString()) else ""

    val activeSegment: ResponseSegment?
        get() = activeTemplateText.takeIf(String::isNotBlank)?.let { text ->
            ResponseSegment(
                id = "$messageId:markdown-process:${segments.size}",
                type = ResponseSegmentType.TEMPLATE_PROCESS,
                syntax = ResponseSegmentSyntax.MARKDOWN,
                text = text.take(MAX_SEGMENT_CHARACTERS),
                placement = ResponseSegmentPlacement.BEFORE_VISIBLE,
                sourceStart = startOffset,
                sourceEnd = totalCharacters,
                complete = false,
            )
        }

    fun append(chunk: String): String {
        if (chunk.isEmpty()) return ""
        totalCharacters += chunk.length
        if (mode == Mode.VISIBLE) return chunk
        pending.append(chunk)
        return drain(final = false)
    }

    fun finish(): String = drain(final = true)

    private fun drain(final: Boolean): String {
        if (mode == Mode.VISIBLE) return ""
        val candidate = pending.toString()
        val trimmed = candidate.dropWhile(Char::isWhitespace)
        startOffset = candidate.length - trimmed.length

        if (mode == Mode.UNDECIDED) {
            if (!SUMMARY_PREFIX.startsWith(trimmed, ignoreCase = true) &&
                !trimmed.startsWith(SUMMARY_PREFIX, ignoreCase = true)
            ) {
                mode = Mode.VISIBLE
                return releaseAll()
            }
            if (!trimmed.startsWith(SUMMARY_PREFIX, ignoreCase = true)) {
                if (!final) return ""
                mode = Mode.VISIBLE
                return releaseAll()
            }

            val probe = trimmed.take(PROBE_LIMIT).lowercase(Locale.ROOT)
            val hasMarker = PROCESS_MARKERS.any { it in probe }
            if (hasMarker) {
                mode = Mode.CAPTURING
            } else if (hasCompletedNonProcessTitleLine(trimmed, final)) {
                mode = Mode.VISIBLE
                return releaseAll()
            } else if (final || probe.length >= PROBE_LIMIT || UI_ROOT.containsMatchIn(probe)) {
                mode = Mode.VISIBLE
                return releaseAll()
            } else {
                return ""
            }
        }

        val root = UI_ROOT.find(candidate)
        val endMarker = END_MARKER.find(candidate)
        val boundary = listOfNotNull(
            root?.range?.first,
            endMarker?.range?.last?.plus(1),
        ).minOrNull()
        if (boundary == null && !final) return ""
        val processEnd = boundary ?: candidate.length
        val process = candidate.substring(0, processEnd)
        addSegment(process, complete = boundary != null || final)
        val visible = candidate.substring(processEnd)
        pending.clear()
        mode = Mode.VISIBLE
        return visible
    }

    private fun releaseAll(): String = pending.toString().also { pending.clear() }

    private fun addSegment(source: String, complete: Boolean) {
        val text = clean(source)
        if (text.isBlank()) return
        segments += ResponseSegment(
            id = "$messageId:markdown-process:${segments.size}",
            type = ResponseSegmentType.TEMPLATE_PROCESS,
            syntax = ResponseSegmentSyntax.MARKDOWN,
            text = text.take(MAX_SEGMENT_CHARACTERS),
            placement = ResponseSegmentPlacement.BEFORE_VISIBLE,
            sourceStart = startOffset,
            sourceEnd = totalCharacters - pending.length + source.length,
            complete = complete,
        )
    }

    private fun clean(source: String): String = source
        .replaceFirst(SUMMARY_HEADER, "")
        .trim()

    private fun hasCompletedNonProcessTitleLine(source: String, final: Boolean): Boolean {
        val remainder = source.substring(SUMMARY_PREFIX.length)
        val lines = remainder.split('\n')
        val index = lines.indexOfFirst { it.isNotBlank() }
        if (index < 0 || (!final && index == lines.lastIndex)) return false
        val title = lines[index].trim().lowercase(Locale.ROOT)
        return PROCESS_MARKERS.none { it in title }
    }

    companion object {
        private const val SUMMARY_PREFIX = "**Summary:**"
        private const val PROBE_LIMIT = 512
        private const val MAX_SEGMENT_CHARACTERS = 128_000
        private val SUMMARY_HEADER = Regex("(?is)^\\s*\\*\\*summary:\\*\\*\\s*")
        private val PROCESS_MARKERS = listOf(
            "思维链", "思考链", "scene positioning", "player input analysis",
            "npc response strategy", "self-check list", "director's thought chain",
        )
        private val END_MARKER = Regex("(?is)\\*?\\s*end of thought chain\\s*\\*?")
        private val UI_ROOT = Regex(
            "(?is)<\\s*chatpage\\b|<\\s*statebar\\b|<\\s*div\\b[^>]*class\\s*=\\s*['\"][^'\"]*(?:mg-wrap|ui-frame|situation-panel)[^'\"]*['\"]|(?:main text \\+ forum ui)",
        )
    }
}

private class HiddenProtocolSplitter(private val messageId: String) {
    private enum class Mode { VISIBLE, THINK, COMMENT }

    private var mode = Mode.VISIBLE
    private val prefix = StringBuilder()
    private var prefixOffset = -1
    private var totalCharacters = 0
    private var thinkName = "think"
    private val captured = StringBuilder()
    private var capturedOffset = -1
    private var visibleSeen = false
    private var finished = false
    val segments = mutableListOf<ResponseSegment>()

    val activeTemplateText: String
        get() = when (mode) {
            Mode.THINK -> captured.toSafeProcessText()
            Mode.COMMENT -> captured.toString().takeIf {
                looksLikeTemplateProcess(it) ||
                    Regex("(?is)<\\s*(?:think|analysis|reasoning)\\b").containsMatchIn(it)
            }?.toSafeProcessText().orEmpty()
            Mode.VISIBLE -> ""
        }

    val activeSegment: ResponseSegment?
        get() {
            val raw = captured.toString()
            val text = raw.toSafeProcessText().trim()
            if (text.isBlank()) return null
            return when (mode) {
                Mode.THINK -> ResponseSegment(
                    id = "$messageId:process:${segments.size}",
                    type = ResponseSegmentType.TEMPLATE_PROCESS,
                    syntax = ResponseSegmentSyntax.THINK_TAG,
                    text = text.take(MAX_SEGMENT_CHARACTERS),
                    placement = placement(),
                    sourceStart = capturedOffset,
                    sourceEnd = totalCharacters,
                    complete = false,
                )
                Mode.COMMENT -> {
                    val hasThinkWrapper = Regex("(?is)<\\s*(?:think|analysis|reasoning)\\b").containsMatchIn(raw)
                    val process = looksLikeTemplateProcess(raw) || looksLikeTemplateProcess(text) || hasThinkWrapper
                    ResponseSegment(
                        id = "$messageId:${if (process) "process" else "control"}:${segments.size}",
                        type = if (process) ResponseSegmentType.TEMPLATE_PROCESS else ResponseSegmentType.CONTROL_METADATA,
                        syntax = if (hasThinkWrapper) ResponseSegmentSyntax.THINK_TAG else ResponseSegmentSyntax.HTML_COMMENT,
                        text = text.take(MAX_SEGMENT_CHARACTERS),
                        placement = placement(),
                        sourceStart = capturedOffset,
                        sourceEnd = totalCharacters,
                        complete = false,
                    )
                }
                Mode.VISIBLE -> null
            }
        }

    fun append(chunk: String): String {
        check(!finished) { "HiddenProtocolSplitter cannot append after finish()" }
        val visible = StringBuilder()
        chunk.forEach { character ->
            val offset = totalCharacters++
            val before = visible.length
            when (mode) {
                Mode.VISIBLE -> consumeVisible(character, offset, visible)
                Mode.THINK -> consumeThink(character)
                Mode.COMMENT -> consumeComment(character)
            }
            if (!visibleSeen && visible.length > before &&
                visible.substring(before).any { !it.isWhitespace() }
            ) {
                visibleSeen = true
            }
        }
        return visible.toString()
    }

    fun finish(): String {
        if (finished) return ""
        finished = true
        val visible = StringBuilder()
        when (mode) {
            Mode.VISIBLE -> visible.append(prefix)
            Mode.THINK -> finishTemplate(ResponseSegmentSyntax.THINK_TAG, complete = false)
            Mode.COMMENT -> finishComment(complete = false)
        }
        prefix.clear()
        mode = Mode.VISIBLE
        return visible.toString()
    }

    private fun consumeVisible(character: Char, offset: Int, visible: StringBuilder) {
        if (prefix.isEmpty()) {
            if (character == '<') {
                prefix.append(character)
                prefixOffset = offset
            } else {
                visible.append(character)
            }
            return
        }

        prefix.append(character)
        val value = prefix.toString()
        when {
            value == "<!--" -> {
                mode = Mode.COMMENT
                captured.clear()
                capturedOffset = prefixOffset
                prefix.clear()
            }
            OPEN_THINK_TAG.matches(value) -> {
                thinkName = OPEN_THINK_TAG.matchEntire(value)!!.groupValues[1].lowercase(Locale.ROOT)
                mode = Mode.THINK
                captured.clear()
                capturedOffset = prefixOffset
                prefix.clear()
            }
            isPossibleHiddenPrefix(value) && value.length <= MAX_CONTROL_PREFIX -> Unit
            else -> {
                visible.append(value)
                prefix.clear()
            }
        }
    }

    private fun consumeThink(character: Char) {
        captured.append(character)
        val closing = "</$thinkName>"
        if (captured.endsWith(closing, ignoreCase = true)) {
            captured.delete(captured.length - closing.length, captured.length)
            finishTemplate(ResponseSegmentSyntax.THINK_TAG, complete = true)
            mode = Mode.VISIBLE
        }
    }

    private fun consumeComment(character: Char) {
        captured.append(character)
        if (captured.endsWith("-->")) {
            captured.delete(captured.length - 3, captured.length)
            finishComment(complete = true)
            mode = Mode.VISIBLE
        }
    }

    private fun finishTemplate(syntax: ResponseSegmentSyntax, complete: Boolean) {
        val text = captured.toString().toSafeProcessText().trim()
        if (text.isNotBlank()) {
            segments += ResponseSegment(
                id = "$messageId:process:${segments.size}",
                type = ResponseSegmentType.TEMPLATE_PROCESS,
                syntax = syntax,
                text = text.take(MAX_SEGMENT_CHARACTERS),
                placement = placement(),
                sourceStart = capturedOffset,
                sourceEnd = totalCharacters,
                complete = complete,
            )
        }
        captured.clear()
    }

    private fun finishComment(complete: Boolean) {
        val raw = captured.toString().trim()
        val text = raw.toSafeProcessText().trim()
        if (text.isNotBlank()) {
            val hasThinkWrapper = Regex("(?is)<\\s*(?:think|analysis|reasoning)\\b").containsMatchIn(raw)
            val process = looksLikeTemplateProcess(raw) || looksLikeTemplateProcess(text) || hasThinkWrapper
            segments += ResponseSegment(
                id = "$messageId:${if (process) "process" else "control"}:${segments.size}",
                type = if (process) ResponseSegmentType.TEMPLATE_PROCESS else ResponseSegmentType.CONTROL_METADATA,
                syntax = if (hasThinkWrapper) ResponseSegmentSyntax.THINK_TAG else ResponseSegmentSyntax.HTML_COMMENT,
                text = text.take(MAX_SEGMENT_CHARACTERS),
                placement = placement(),
                sourceStart = capturedOffset,
                sourceEnd = totalCharacters,
                complete = complete,
            )
        }
        captured.clear()
    }

    private fun placement() = if (visibleSeen) {
        ResponseSegmentPlacement.AFTER_VISIBLE
    } else {
        ResponseSegmentPlacement.BEFORE_VISIBLE
    }

    private fun isPossibleHiddenPrefix(value: String): Boolean {
        val lower = value.lowercase(Locale.ROOT)
        if ("<!--".startsWith(lower)) return true
        return HIDDEN_NAMES.any { name ->
            val opening = "<$name"
            opening.startsWith(lower) ||
                (lower.startsWith(opening) && '>' !in lower && lower.drop(opening.length).all {
                    it.isWhitespace() || it.isLetterOrDigit() || it in "-_='\""
                })
        }
    }

    private fun looksLikeTemplateProcess(value: String): Boolean {
        val lower = value.lowercase(Locale.ROOT)
        return PROCESS_MARKERS.any { it in lower }
    }

    companion object {
        private const val MAX_CONTROL_PREFIX = 128
        private const val MAX_SEGMENT_CHARACTERS = 128_000
        private val HIDDEN_NAMES = listOf("think", "analysis", "reasoning")
        private val OPEN_THINK_TAG = Regex("(?is)<\\s*(think|analysis|reasoning)(?:\\s[^>]*)?>")
        private val PROCESS_MARKERS = listOf(
            "思维链", "思考链", "思考过程", "思维链思考", "director's thought chain",
            "scene positioning", "玩家输入分析", "npc response strategy", "解析玩家意图",
            "第一步：场景分析", "最终输出标签汇总", "end of thought chain",
        )
        /*
        private val HIDDEN_SECTION_MARKERS = listOf(
            "思考链", "思维链", "director's thought chain", "thought chain", "chain of thought",
        )
        */
        /*
        private val VISIBLE_SECTION_MARKERS = listOf(
            "主内容", "论坛主界面", "main content", "main text", "forum ui",
            "记忆区", "memory area", "角色档案", "character archive",
            "操作选项", "action options", "mg-nav",
        )
        */
    }
}

private class DetailsProcessSplitter(private val messageId: String) {
    private val pending = StringBuilder()
    private var receivedCharacters = 0
    private var visibleCharacters = 0
    private var activeStart = -1
    val segments = mutableListOf<ResponseSegment>()
    val activeTemplateText: String
        get() = pending.takeIf { activeStart >= 0 }?.toString()?.toSafeProcessText().orEmpty()

    val activeSegment: ResponseSegment?
        get() = activeTemplateText.trim().takeIf(String::isNotBlank)?.let { text ->
            ResponseSegment(
                id = "$messageId:details-process:${segments.size}",
                type = ResponseSegmentType.TEMPLATE_PROCESS,
                syntax = ResponseSegmentSyntax.DETAILS,
                text = text.take(MAX_SEGMENT_CHARACTERS),
                placement = if (visibleCharacters > 0) {
                    ResponseSegmentPlacement.AFTER_VISIBLE
                } else {
                    ResponseSegmentPlacement.BEFORE_VISIBLE
                },
                sourceStart = activeStart,
                sourceEnd = receivedCharacters,
                complete = false,
            )
        }

    fun append(chunk: String): String {
        receivedCharacters += chunk.length
        pending.append(chunk)
        return drain(final = false)
    }

    fun finish(): String = drain(final = true)

    private fun drain(final: Boolean): String {
        val visible = StringBuilder()
        while (pending.isNotEmpty()) {
            if (activeStart >= 0) {
                val end = matchingDetailsEnd(pending)
                if (end == null && !final) break
                val block = if (end == null) pending.toString() else pending.substring(0, end)
                addSegment(
                    block = block,
                    complete = end != null,
                    hasVisibleBefore = visibleCharacters + visible.length > 0,
                )
                pending.delete(0, end ?: pending.length)
                activeStart = -1
                continue
            }

            val opening = DETAILS_OPEN.find(pending)
            if (opening == null) {
                val keep = if (!final) potentialDetailsSuffixLength(pending) else 0
                val count = pending.length - keep
                if (count > 0) {
                    visible.append(pending.substring(0, count))
                    pending.delete(0, count)
                }
                break
            }
            if (opening.range.first > 0) {
                val prefix = pending.substring(0, opening.range.first)
                visible.append(prefix)
                pending.delete(0, opening.range.first)
                continue
            }

            val summary = findTopLevelSummary(pending)
            if (summary == null) {
                if (final) {
                    visible.append(pending)
                    pending.clear()
                }
                break
            }
            if (!isReasoningSummary(summary.text)) {
                visible.append(pending.substring(0, summary.endExclusive))
                pending.delete(0, summary.endExclusive)
                continue
            }
            activeStart = receivedCharacters - pending.length
        }
        visibleCharacters += visible.length
        return visible.toString()
    }

    private fun addSegment(block: String, complete: Boolean, hasVisibleBefore: Boolean) {
        val summary = findTopLevelSummary(block)
        val body = if (summary == null) block else block.substring(summary.endExclusive)
            .replace(DETAILS_CLOSE, "")
        val title = summary?.text?.toSafeProcessText()?.trim().orEmpty()
        val text = listOf(title, body.toSafeProcessText().trim()).filter(String::isNotBlank).joinToString("\n")
        if (text.isNotBlank()) {
            segments += ResponseSegment(
                id = "$messageId:details-process:${segments.size}",
                type = ResponseSegmentType.TEMPLATE_PROCESS,
                syntax = ResponseSegmentSyntax.DETAILS,
                text = text.take(MAX_SEGMENT_CHARACTERS),
                placement = if (hasVisibleBefore) ResponseSegmentPlacement.AFTER_VISIBLE else ResponseSegmentPlacement.BEFORE_VISIBLE,
                sourceStart = activeStart,
                sourceEnd = receivedCharacters - pending.length + block.length,
                complete = complete,
            )
        }
    }

    private data class SummarySlice(val text: String, val endExclusive: Int)

    private fun findTopLevelSummary(source: CharSequence): SummarySlice? {
        var detailsDepth = 0
        var summaryStart: Int? = null
        DETAILS_AND_SUMMARY_TAG.findAll(source).forEach { match ->
            val name = match.groupValues[2].lowercase(Locale.ROOT)
            val closing = match.groupValues[1].isNotBlank()
            if (name == "details") {
                detailsDepth += if (closing) -1 else 1
            } else if (detailsDepth == 1) {
                if (!closing) summaryStart = match.range.last + 1
                else summaryStart?.let { start ->
                    return SummarySlice(source.substring(start, match.range.first), match.range.last + 1)
                }
            }
        }
        return null
    }

    private fun isReasoningSummary(value: String): Boolean {
        val text = value.toSafeProcessText().lowercase(Locale.ROOT)
        return REASONING_MARKERS.any { it in text }
    }

    private fun matchingDetailsEnd(source: CharSequence): Int? {
        var depth = 0
        DETAILS_TAG.findAll(source).forEach { match ->
            depth += if (match.groupValues[1].isBlank()) 1 else -1
            if (depth == 0) return match.range.last + 1
        }
        return null
    }

    private fun potentialDetailsSuffixLength(source: CharSequence): Int {
        val value = source.toString().lowercase(Locale.ROOT)
        if (value.startsWith("<details") && '>' !in value && value.length <= MAX_TAG_CANDIDATE) {
            return value.length
        }
        val max = minOf(value.length, "<details".length)
        for (length in max downTo 1) {
            if ("<details".startsWith(value.takeLast(length))) return length
        }
        return 0
    }

    companion object {
        private const val MAX_SEGMENT_CHARACTERS = 128_000
        private const val MAX_TAG_CANDIDATE = 512
        private val DETAILS_OPEN = Regex("(?is)<\\s*details\\b[^>]*>")
        private val DETAILS_CLOSE = Regex("(?is)</\\s*details\\s*>")
        private val DETAILS_TAG = Regex("(?is)<\\s*(/?)\\s*details\\b[^>]*>")
        private val DETAILS_AND_SUMMARY_TAG = Regex("(?is)<\\s*(/?)\\s*(details|summary)\\b[^>]*>")
        private val REASONING_MARKERS = listOf(
            "思维链", "思考链", "推理链", "思考过程", "director's thought chain",
            "thinking", "reasoning", "chain of thought",
        )
    }
}

private val SAFE_PROCESS_TAG = Regex(
    "(?is)</?\\s*(?:think|analysis|reasoning|div|span|p|br|strong|b|em|i|u|ul|ol|li|summary|details)\\b[^>]*>",
)

private fun CharSequence.toSafeProcessText(): String = toString()
    .replace(SAFE_PROCESS_TAG) { match -> if (match.value.contains("br", true)) "\n" else "" }
    .replace("&lt;", "<", ignoreCase = true)
    .replace("&gt;", ">", ignoreCase = true)
    .replace("&quot;", "\"", ignoreCase = true)
    .replace("&#39;", "'", ignoreCase = true)
    .replace("&amp;", "&", ignoreCase = true)

private fun StringBuilder.endsWith(suffix: String, ignoreCase: Boolean = false): Boolean {
    if (length < suffix.length) return false
    return substring(length - suffix.length).equals(suffix, ignoreCase = ignoreCase)
}

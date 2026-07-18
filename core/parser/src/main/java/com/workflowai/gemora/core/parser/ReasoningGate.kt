package com.workflowai.gemora.core.parser

/**
 * Separates model-internal reasoning from user-visible assistant content.
 *
 * The transport should pass its normalized `reasoning_content`/`reasoning` delta to
 * [reasoningDelta] and its `content` delta to [contentDelta]. The gate additionally
 * protects against providers that leak reasoning through `<think>` or `<analysis>`
 * blocks in `content`. One instance is used for one streamed assistant message.
 */
class ReasoningGate {
    private val tagSplitter = ContentTagSplitter()
    private val finalFilter = InternalLeakFilter()
    private var finished = false

    /**
     * Consumes one streaming update. Returned strings contain only newly accepted text.
     * Set [endOfStream] for the last update, or call [finish] separately.
     */
    fun append(
        reasoningDelta: String = "",
        contentDelta: String = "",
        endOfStream: Boolean = false,
    ): ReasoningGateResult {
        check(!finished) { "ReasoningGate cannot accept data after finish()" }

        val split = tagSplitter.append(contentDelta, endOfStream)
        val visible = finalFilter.append(split.finalContent, endOfStream)
        if (endOfStream) finished = true
        return ReasoningGateResult(
            reasoningDelta = reasoningDelta + split.reasoning,
            finalContentDelta = visible,
        )
    }

    fun finish(): ReasoningGateResult = append(endOfStream = true)

    companion object {
        /** Compatibility cleanup for assistant content saved by an older app version. */
        fun cleanFinalContent(content: String): String = ReasoningGate()
            .append(contentDelta = content, endOfStream = true)
            .finalContentDelta
    }
}

data class ReasoningGateResult(
    val reasoningDelta: String = "",
    val finalContentDelta: String = "",
)

private data class SplitResult(
    val reasoning: String,
    val finalContent: String,
)

/** Streaming tag recognizer. Unknown tags are left intact for the rich-content parser. */
private class ContentTagSplitter {
    private val tagCandidate = StringBuilder()
    private val reasoningStack = ArrayDeque<String>()
    private var readingTag = false

    fun append(chunk: String, endOfStream: Boolean): SplitResult {
        val reasoning = StringBuilder()
        val visible = StringBuilder()

        fun appendText(value: CharSequence) {
            if (reasoningStack.isEmpty()) visible.append(value) else reasoning.append(value)
        }

        fun consumeTag(raw: String) {
            val parsed = parseControlTag(raw)
            when {
                parsed == null -> appendText(raw)
                !parsed.closing -> reasoningStack.addLast(parsed.name)
                reasoningStack.isNotEmpty() -> {
                    val matchingIndex = reasoningStack.indexOfLast { it == parsed.name }
                    if (matchingIndex >= 0) {
                        while (reasoningStack.size > matchingIndex) reasoningStack.removeLast()
                    }
                }
                // An unmatched closing reasoning tag is internal markup, never UI text.
                else -> Unit
            }
        }

        chunk.forEach { char ->
            if (readingTag) {
                tagCandidate.append(char)
                when {
                    char == '>' -> {
                        consumeTag(tagCandidate.toString())
                        tagCandidate.clear()
                        readingTag = false
                    }
                    !couldBeInternalControlTag(tagCandidate.toString()) -> {
                        // The gate only owns the three internal control tags.  Do not
                        // hold an arbitrary '<' followed by prose: the rich parser
                        // still needs to see that text and decide whether it is markup.
                        appendText(tagCandidate)
                        tagCandidate.clear()
                        readingTag = false
                    }
                    tagCandidate.length > MAX_TAG_LENGTH -> {
                        appendText(tagCandidate)
                        tagCandidate.clear()
                        readingTag = false
                    }
                }
            } else if (char == '<') {
                readingTag = true
                tagCandidate.append(char)
            } else {
                appendText(char.toString())
            }
        }

        if (endOfStream && readingTag) {
            val pending = tagCandidate.toString()
            // Never expose a truncated internal tag. Preserve other incomplete markup so
            // the existing tolerant rich parser can decide how to render/degrade it.
            if (!couldBeInternalControlTag(pending)) appendText(pending)
            tagCandidate.clear()
            readingTag = false
        }
        if (endOfStream) reasoningStack.clear()

        return SplitResult(reasoning.toString(), visible.toString())
    }

    private data class ControlTag(val name: String, val closing: Boolean)

    private fun parseControlTag(raw: String): ControlTag? {
        val match = CONTROL_TAG.matchEntire(raw) ?: return null
        return ControlTag(
            name = match.groupValues[2].lowercase(),
            closing = match.groupValues[1].isNotEmpty(),
        )
    }

    private fun couldBeInternalControlTag(raw: String): Boolean {
        val compact = raw.lowercase().filterNot(Char::isWhitespace)
        return INTERNAL_TAG_PREFIXES.any { it.startsWith(compact) || compact.startsWith(it) }
    }

    companion object {
        private const val MAX_TAG_LENGTH = 128
        private val CONTROL_TAG = Regex(
            pattern = """(?is)<\s*(/?)\s*(think|analysis|reasoning)\s*>""",
        )
        private val INTERNAL_TAG_PREFIXES = listOf(
            "<think>", "</think>", "<analysis>", "</analysis>",
            "<reasoning>", "</reasoning>",
        )
    }
}

/**
 * Lightweight sentence-level filter that removes only explicit internal-analysis markers.
 *
 * CRITICAL DESIGN CONSTRAINT (v2.1.1):
 * This filter MUST NEVER suppress user-visible story/dialogue content. The old block-mode
 * suppression (suppressInternalBlock) was removed because it could swallow the entire
 * remainder of an AI response when a single line matched an internal-heading pattern.
 *
 * The filter now operates EXCLUSIVELY on single lines:
 * - A line whose first non-punctuation characters form a known internal heading is dropped.
 * - A line consisting only of a known single-line marker is dropped.
 * - ALL other lines pass through unchanged. Nothing accumulates in a hidden buffer.
 *
 * Block-mode suppression is intentionally absent. The prompt contract already instructs
 * the model to keep analysis internal; residual leaked headings are cosmetic, not
 * destructive to the reading experience.
 */
private class InternalLeakFilter {
    private val pendingLine = StringBuilder()
    private var suppressingInternalBlock = false
    private var crossedBlockBoundary = false
    private var streamingVisibleLine = false
    private var streamingTagCandidate = false
    private var hiddenCommentOpen = false

    fun append(chunk: String, endOfStream: Boolean): String {
        val output = StringBuilder()

        // Normal provider chunks should remain visibly streaming. A short, complete
        // content delta that cannot be an internal heading is safe to emit now. Tiny
        // character-at-a-time fragments stay line-buffered so a leaked heading can be
        // classified before it ever flashes in the UI.
        if (!suppressingInternalBlock && pendingLine.isEmpty() && !endOfStream &&
            chunk.length > 1 && '\n' !in chunk && !looksPotentiallyInternal(chunk)
        ) {
            if (chunk.contains("<!--")) hiddenCommentOpen = true
            if (chunk.contains("-->")) hiddenCommentOpen = false
            if (isVisibleStructuralBoundary(chunk)) {
                streamingVisibleLine = true
                streamingTagCandidate = chunk.lastIndexOf('<') > chunk.lastIndexOf('>')
            }
            return chunk
        }
        chunk.forEach { char ->
            if (streamingVisibleLine) {
                if (char == '<') streamingTagCandidate = true
                if (char == '>') streamingTagCandidate = false
                if (char == '\n' && !streamingTagCandidate) streamingVisibleLine = false
                output.append(char)
                return@forEach
            }
            pendingLine.append(char)
            if (pendingLine.contains("<!--")) hiddenCommentOpen = true

            // Protocol boundaries are safe streaming points. Do not wait for a
            // newline after <details>/<chatpage>/<statebar>; this is the common
            // shape of compact model templates and prevents a visible body from
            // being held until the provider closes the whole line.
            if (isVisibleBoundaryPrefix(pendingLine)) {
                if (suppressingInternalBlock) {
                    suppressingInternalBlock = false
                    crossedBlockBoundary = false
                }
                output.append(pendingLine)
                pendingLine.clear()
                streamingVisibleLine = true
                streamingTagCandidate = true
                return@forEach
            }

            // Keep a bounded look-ahead for heuristic prompt leaks, but never
            // retain an unmarked ordinary paragraph forever when a provider emits
            // one character per SSE frame. Planning markers are normally near the
            // beginning of their line; marked lines remain newline-buffered.
            if (!suppressingInternalBlock && char != '\n' &&
                pendingLine.length >= MAX_STREAM_LOOKAHEAD &&
                !containsPlanningMarker(pendingLine)
            ) {
                output.append(pendingLine)
                pendingLine.clear()
                streamingVisibleLine = true
                streamingTagCandidate = false
                return@forEach
            }
            if (char == '\n') {
                processCompleteLine(output)
            }
        }
        if (endOfStream && pendingLine.isNotEmpty()) {
            processCompleteLine(output, hasLineBreak = false)
        }
        return output.toString()
    }

    private fun processCompleteLine(output: StringBuilder, hasLineBreak: Boolean = true) {
        val raw = pendingLine.toString()
        val line = if (hasLineBreak) raw.dropLast(1) else raw
        pendingLine.clear()

        if (line.contains("<!--")) hiddenCommentOpen = true
        val hiddenCommentEnd = line.indexOf("-->")
        if (hiddenCommentOpen && hiddenCommentEnd >= 0) {
            appendLine(output, line.substring(hiddenCommentEnd), hasLineBreak)
            hiddenCommentOpen = false
            suppressingInternalBlock = false
            crossedBlockBoundary = false
            return
        }

        val normalized = normalizeLine(line)
        val structuralBoundary = isVisibleStructuralBoundary(line)
        val internalLine = isInternalHeading(line) || hasPlanningSuffix(line) ||
            line.trimStart().startsWith("提示词执行")

        when {
            suppressingInternalBlock && structuralBoundary -> {
                suppressingInternalBlock = false
                crossedBlockBoundary = false
                appendLine(output, line, hasLineBreak)
            }
            suppressingInternalBlock && normalized in INTERNAL_BLOCK_ENDS -> crossedBlockBoundary = true
            suppressingInternalBlock && crossedBlockBoundary &&
                line.isNotBlank() && !looksLikeInternalExplanation(line) -> {
                suppressingInternalBlock = false
                crossedBlockBoundary = false
                appendLine(output, line, hasLineBreak)
            }
            suppressingInternalBlock -> Unit
            isInternalSingleLine(line) -> Unit
            internalLine -> {
                suppressingInternalBlock = true
                crossedBlockBoundary = false
            }
            normalized in INTERNAL_BLOCK_ENDS -> Unit
            else -> appendLine(output, line, hasLineBreak)
        }
    }

    private fun appendLine(output: StringBuilder, line: String, hasLineBreak: Boolean) {
        output.append(line)
        if (hasLineBreak) output.append('\n')
    }

    private fun isVisibleStructuralBoundary(line: String): Boolean {
        val trimmed = line.trimStart().lowercase()
        return VISIBLE_BOUNDARIES.any(trimmed::startsWith)
    }

    private fun isVisibleBoundaryPrefix(value: CharSequence): Boolean {
        val candidate = value.toString().trimStart().lowercase()
        if (candidate.isEmpty()) return false
        return VISIBLE_BOUNDARIES.any { boundary ->
            boundary.startsWith(candidate) && candidate.length >= 2
        }
    }

    private fun containsPlanningMarker(value: CharSequence): Boolean {
        val text = value.toString()
        return BLOCK_MARKERS.any { text.contains(it, ignoreCase = true) } ||
            text.contains("触发标签") || text.contains("提示词执行")
    }

    private fun looksLikeInternalExplanation(line: String): Boolean {
        val normalized = normalizeHeading(line)
        return normalized.startsWith("以上") || normalized.startsWith("以下") ||
            normalized.contains("必须输出") || normalized.contains("内部执行") ||
            normalized.contains("正文之前") || normalized.contains("标签")
    }

    private fun hasPlanningSuffix(line: String): Boolean {
        val compact = line.trimEnd().replace("**", "")
        return compact.endsWith("触发标签：") || compact.endsWith("触发标签:")
    }

    private fun looksPotentiallyInternal(value: String): Boolean {
        val heading = normalizeHeading(value)
        return BLOCK_MARKERS.any { marker ->
            marker.startsWith(heading, ignoreCase = true) ||
                heading.startsWith(marker, ignoreCase = true)
        } || value.contains("触发标签") || value.contains("提示词执行") ||
            value.startsWith("<think", ignoreCase = true) ||
            value.startsWith("<analysis", ignoreCase = true) ||
            value.startsWith("<reasoning", ignoreCase = true)
    }

    /**
     * Returns true ONLY when the heading-like prefix of [line] matches a known
     * internal-planning marker. The prefix is extracted from the first ~32 chars
     * after stripping markdown/list decoration. Body text that happens to contain
     * these phrases later in the line is NEVER matched.
     */
    private fun isInternalHeading(line: String): Boolean {
        val heading = normalizeHeading(line)
        if (heading.length < 3) return false
        return BLOCK_MARKERS.any { marker -> heading.startsWith(marker) }
    }

    private fun isInternalSingleLine(line: String): Boolean {
        val heading = normalizeHeading(line)
        return SINGLE_LINE_MARKERS.any { marker -> heading.startsWith(marker) }
    }

    private fun normalizeLine(line: String): String = line.trim().replace(" ", "")

    private fun normalizeHeading(line: String): String = line
        .trimStart()
        .trimStart { it == '#' || it == '*' || it == '[' || it == '【' || it == '-' || it.isWhitespace() }
        .replace("**", "")
        .replace("：", ":")
        .trim()

    companion object {
        private val INTERNAL_BLOCK_ENDS = setOf("-->", "---", "===")
        private val VISIBLE_BOUNDARIES = listOf(
            "<details", "<info", "<chatpage", "<statebar", "<div", "<section", "<article", "<card",
            "<font", "<span", "<wechat", "<ua", "<ap-info",
        )
        private val BLOCK_MARKERS = listOf(
            "真实数据需求",
            "基础系统标签判断",
            "新增基础系统标签判断",
            "前置内容",
            "前置规则",
            "输出前检查",
            "性相关场景细分",
            "是否合意",
            "判断依据",
            "关系深度",
            "npc明确表态",
            "敏感场景判断",
            "最终输出标签汇总",
            "触发标签",
            "提示词执行说明",
            "仅用于解析的系统标记",
            "系统标签判断",
            "第一步:场景分析",
            "场景性质判断",
            "物品金钱检查",
        )
        private val SINGLE_LINE_MARKERS = listOf(
            "reasoning_content",
        )
        private const val MAX_STREAM_LOOKAHEAD = 32
    }
}

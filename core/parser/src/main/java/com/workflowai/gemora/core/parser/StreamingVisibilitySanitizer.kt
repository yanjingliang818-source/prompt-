package com.workflowai.gemora.core.parser

/**
 * Incrementally removes comments and explicit model-reasoning tags before the
 * rich-content parser sees the visible stream. Incomplete tags stay buffered,
 * so fragments such as `<thi` are never flashed to the user.
 */
class StreamingVisibilitySanitizer {
    private sealed interface Mode {
        data object Visible : Mode
        data object Comment : Mode
        data class Reasoning(val name: String, val depth: Int = 1) : Mode
    }

    private var mode: Mode = Mode.Visible
    private val tagCandidate = StringBuilder()
    private val commentTail = StringBuilder()
    private var readingTag = false
    private var finished = false

    fun append(chunk: String): String {
        check(!finished) { "Cannot append after finish()" }
        val output = StringBuilder()

        chunk.forEach { char ->
            when (val current = mode) {
                Mode.Visible -> consumeVisible(char, output)
                Mode.Comment -> consumeComment(char)
                is Mode.Reasoning -> consumeReasoning(char, current)
            }
        }
        return output.toString()
    }

    fun finish(): String {
        check(!finished) { "finish() already called" }
        finished = true
        val output = if (mode == Mode.Visible && tagCandidate.isNotEmpty() &&
            !couldBeHiddenPrefix(tagCandidate.toString())
        ) tagCandidate.toString() else ""
        tagCandidate.clear()
        commentTail.clear()
        readingTag = false
        mode = Mode.Visible
        return output
    }

    private fun consumeVisible(char: Char, output: StringBuilder) {
        if (!readingTag) {
            if (char == '<') {
                readingTag = true
                tagCandidate.append(char)
            } else {
                output.append(char)
            }
            return
        }

        tagCandidate.append(char)
        if (char != '>' && tagCandidate.length <= MAX_TAG_LENGTH) return

        val raw = tagCandidate.toString()
        tagCandidate.clear()
        readingTag = false
        if (char != '>') {
            output.append(raw)
            return
        }

        when {
            raw.startsWith("<!--", ignoreCase = true) -> {
                if (!raw.endsWith("-->", ignoreCase = true)) mode = Mode.Comment
            }
            parseReasoningTag(raw)?.closing == false -> {
                val parsed = requireNotNull(parseReasoningTag(raw))
                mode = Mode.Reasoning(parsed.name)
            }
            // Unmatched closing reasoning tags are control markup, never UI.
            parseReasoningTag(raw)?.closing == true -> Unit
            else -> output.append(raw)
        }
    }

    private fun consumeComment(char: Char) {
        commentTail.append(char)
        if (commentTail.endsWith("-->")) {
            commentTail.clear()
            mode = Mode.Visible
        } else if (commentTail.length > 3) {
            commentTail.deleteCharAt(0)
        }
    }

    private fun consumeReasoning(char: Char, current: Mode.Reasoning) {
        if (!readingTag) {
            if (char == '<') {
                readingTag = true
                tagCandidate.append(char)
            }
            return
        }

        tagCandidate.append(char)
        if (char != '>' && tagCandidate.length <= MAX_TAG_LENGTH) return

        val raw = tagCandidate.toString()
        tagCandidate.clear()
        readingTag = false
        if (char != '>') return

        val parsed = parseReasoningTag(raw) ?: return
        when {
            !parsed.closing && parsed.name == current.name ->
                mode = current.copy(depth = current.depth + 1)
            parsed.closing && parsed.name == current.name && current.depth > 1 ->
                mode = current.copy(depth = current.depth - 1)
            parsed.closing && parsed.name == current.name -> mode = Mode.Visible
        }
    }

    private data class ControlTag(val name: String, val closing: Boolean)

    private fun parseReasoningTag(raw: String): ControlTag? {
        val match = CONTROL_TAG.matchEntire(raw) ?: return null
        return ControlTag(match.groupValues[2].lowercase(), match.groupValues[1].isNotEmpty())
    }

    private fun couldBeHiddenPrefix(raw: String): Boolean {
        val compact = raw.lowercase().filterNot(Char::isWhitespace)
        return HIDDEN_PREFIXES.any { it.startsWith(compact) || compact.startsWith(it) }
    }

    companion object {
        private const val MAX_TAG_LENGTH = 128
        private val CONTROL_TAG = Regex("""(?is)<\s*(/?)\s*(think|analysis|reasoning)(?:\s[^>]*)?>""")
        private val HIDDEN_PREFIXES = listOf(
            "<!--", "<think>", "</think>", "<analysis>", "</analysis>",
            "<reasoning>", "</reasoning>",
        )

        fun sanitizeFinal(raw: String): String {
            val sanitizer = StreamingVisibilitySanitizer()
            return sanitizer.append(raw) + sanitizer.finish()
        }

        fun isAllHidden(raw: String): Boolean = sanitizeFinal(raw).isBlank()
    }
}

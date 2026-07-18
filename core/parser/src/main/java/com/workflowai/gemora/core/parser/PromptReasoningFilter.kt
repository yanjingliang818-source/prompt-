package com.workflowai.gemora.core.parser

/**
 * Removes reasoning panels emitted by a prompt before they enter the visible
 * document. This is deliberately incremental: an unfinished details block is
 * buffered so a split SSE frame can never leak its opening tag or thought text.
 */
class PromptReasoningFilter {
    private val pending = StringBuilder()

    fun append(chunk: String): String {
        if (chunk.isEmpty()) return ""
        pending.append(chunk)
        return drain(final = false)
    }

    fun finish(): String = drain(final = true)

    private fun drain(final: Boolean): String {
        val output = StringBuilder()
        while (pending.isNotEmpty()) {
            val start = DETAILS_OPEN.find(pending)?.range?.first
            if (start == null) {
                val partialStart = partialDetailsStart(pending)
                if (partialStart != null && !final) {
                    output.append(pending.substring(0, partialStart))
                    pending.delete(0, partialStart)
                } else {
                    output.append(pending)
                    pending.clear()
                }
                break
            }
            if (start > 0) {
                output.append(pending.substring(0, start))
                pending.delete(0, start)
            }

            // Ordinary details must not wait for </details>.  A provider can stream a
            // long state/memory panel, or omit its closing tag when the user stops
            // generation.  Once the first summary closes we have enough information
            // to decide whether this is private reasoning; release visible headers and
            // bodies immediately, while keeping reasoning blocks private.
            val summary = findTopLevelSummary(pending)
            if (summary != null) {
                if (isReasoningSummary(summary.text)) {
                    val blockEnd = matchingDetailsEnd(pending)
                    if (blockEnd == null) {
                        if (final) pending.clear()
                        break
                    }
                    pending.delete(0, blockEnd)
                    continue
                }

                val visibleHeaderEnd = summary.endExclusive
                output.append(pending.substring(0, visibleHeaderEnd))
                pending.delete(0, visibleHeaderEnd)
                continue
            }

            if (final) {
                val incomplete = pending.toString()
                if (!isPromptReasoning(incomplete)) output.append(incomplete)
                pending.clear()
            }
            break
        }
        return output.toString()
    }

    private data class SummarySlice(
        val text: String,
        val endExclusive: Int,
    )

    /** Finds the first summary belonging to the current details block. */
    private fun findTopLevelSummary(source: CharSequence): SummarySlice? {
        val details = DETAILS_AND_SUMMARY_TAG.findAll(source)
        var detailsDepth = 0
        var summaryStart: Int? = null
        for (match in details) {
            val tagName = match.groupValues[2].lowercase()
            val closing = match.groupValues[1].isNotBlank()
            if (tagName == "details") {
                if (!closing) detailsDepth++ else detailsDepth--
                continue
            }
            if (tagName != "summary" || detailsDepth != 1) continue
            if (!closing) {
                summaryStart = match.range.last + 1
            } else if (summaryStart != null) {
                val end = match.range.last + 1
                return SummarySlice(source.substring(summaryStart, match.range.first), end)
            }
        }
        return null
    }

    private fun isReasoningSummary(summaryText: String): Boolean {
        val normalized = summaryText.replace(TAG, " ").lowercase()
        return REASONING_MARKERS.any(normalized::contains)
    }

    private fun matchingDetailsEnd(source: CharSequence): Int? {
        var depth = 0
        for (match in DETAILS_TAG.findAll(source)) {
            if (match.groupValues[1].isBlank()) depth++ else depth--
            if (depth == 0) return match.range.last + 1
        }
        return null
    }

    private fun partialDetailsStart(source: CharSequence): Int? {
        val lastOpen = source.toString().lastIndexOf('<')
        if (lastOpen < 0) return null
        val candidate = source.substring(lastOpen).replace(Regex("\\s+"), "").lowercase()
        return lastOpen.takeIf { "<details".startsWith(candidate) }
    }

    private fun isPromptReasoning(block: String): Boolean {
        val summary = SUMMARY.find(block)?.groupValues?.getOrNull(1).orEmpty()
        if (isReasoningSummary(summary)) return true

        // Some prompts omit a summary or split it across tags.  Only hide the
        // block when its visible text contains several unmistakable planning
        // markers; ordinary state/character details must remain visible.
        val body = block.replace(TAG, " ").lowercase()
        val markerCount = BODY_MARKERS.count(body::contains)
        return summary.isBlank() && markerCount >= 2
    }

    companion object {
        private val DETAILS_OPEN = Regex("""(?is)<\s*details\b[^>]*>""")
        private val DETAILS_TAG = Regex("""(?is)<\s*(/?)\s*details\b[^>]*>""")
        private val DETAILS_AND_SUMMARY_TAG = Regex(
            """(?is)<\s*(/?)\s*(details|summary)\b[^>]*>""",
        )
        private val SUMMARY = Regex("""(?is)<\s*summary\b[^>]*>(.*?)<\s*/\s*summary\s*>""")
        private val TAG = Regex("""(?is)<[^>]+>""")
        private val REASONING_MARKERS = listOf(
            "思维链", "思考链", "推理链", "思考过程", "thinking", "reasoning", "analysis", "chain of thought",
        )
        private val BODY_MARKERS = listOf(
            "场景定位", "玩家输入分析", "npc回应策略", "记忆与状态更新", "自检清单",
            "输出格式", "触发检测", "内部步骤", "最终输出标签", "思维链",
        )

        fun stripFinal(content: String): String = PromptReasoningFilter().run {
            append(content) + finish()
        }
    }
}

package com.workflowai.gemora.core.parser

/** Result of one response-channel update. */
data class VisibilityUpdate(
    val reasoningDelta: String = "",
    val visibleDelta: String = "",
)

/**
 * Single state machine for all content that can arrive from an OpenAI/DeepSeek
 * compatible stream.  The provider reasoning channel is kept separate from the
 * visible channel; prompt-authored reasoning panels are discarded before the
 * rich parser sees them.
 */
class ResponseVisibilityFilter {
    private val gate = ReasoningGate()
    private val sanitizer = StreamingVisibilitySanitizer()
    private val promptFilter = PromptReasoningFilter()
    private var finished = false

    fun append(
        reasoningDelta: String = "",
        contentDelta: String = "",
        endOfStream: Boolean = false,
    ): VisibilityUpdate {
        check(!finished) { "ResponseVisibilityFilter cannot accept data after finish()" }
        val gated = gate.append(
            reasoningDelta = reasoningDelta,
            contentDelta = contentDelta,
            endOfStream = endOfStream,
        )
        val sanitized = sanitizer.append(gated.finalContentDelta)
        val visible = promptFilter.append(sanitized)
        if (endOfStream) {
            finished = true
            return VisibilityUpdate(
                reasoningDelta = gated.reasoningDelta,
                visibleDelta = visible + finishTail(),
            )
        }
        return VisibilityUpdate(gated.reasoningDelta, visible)
    }

    fun finish(): VisibilityUpdate {
        if (finished) return VisibilityUpdate()
        val gated = gate.finish()
        val sanitized = sanitizer.append(gated.finalContentDelta) + sanitizer.finish()
        val visible = promptFilter.append(sanitized) + promptFilter.finish()
        finished = true
        return VisibilityUpdate(gated.reasoningDelta, visible)
    }

    private fun finishTail(): String {
        val sanitized = sanitizer.finish()
        return promptFilter.append(sanitized) + promptFilter.finish()
    }

    companion object {
        fun sanitizeFinal(content: String): String {
            val filter = ResponseVisibilityFilter()
            return filter.append(contentDelta = content, endOfStream = true).visibleDelta
        }
    }
}

package com.workflowai.gemora.core.parser

/**
 * Recovers a final answer from providers/proxies that incorrectly place the whole
 * assistant response in the dedicated reasoning field and never emit `content`.
 *
 * This is deliberately conservative: an explicit visible UI boundary is always
 * recoverable; plain prose is recovered only when it does not look like planning.
 */
object ReasoningFinalRecovery {
    /**
     * Completion-time recovery.  Structured/narrative answers use [recover].
     * A short, single-line final sentence is the one ambiguous provider failure
     * we can safely accept; multiline planning remains private by default.
     */
    fun recoverAtEnd(reasoning: String): String {
        recover(reasoning).takeIf { it.isNotBlank() }?.let { return it }
        val source = reasoning.trim()
        if (source.length !in 2..80 || source.contains('<') || source.contains('\n')) return ""
        if (INTERNAL_MARKERS.any { source.contains(it, ignoreCase = true) }) return ""
        return ReasoningGate.cleanFinalContent(source).trim()
    }

    fun recover(reasoning: String): String {
        val source = reasoning.trim()
        if (source.isBlank()) return ""

        val boundary = VISIBLE_BOUNDARIES
            .mapNotNull { marker -> source.indexOf(marker, ignoreCase = true).takeIf { it >= 0 } }
            .minOrNull()
        if (boundary != null) {
            return ReasoningGate.cleanFinalContent(source.substring(boundary)).trim()
        }

        val explicitFinal = FINAL_MARKERS
            .mapNotNull { marker ->
                source.indexOf(marker, ignoreCase = true)
                    .takeIf { it >= 0 }
                    ?.let { it + marker.length }
            }
            .minOrNull()
        if (explicitFinal != null) {
            return ReasoningGate.cleanFinalContent(source.substring(explicitFinal)).trim()
        }

        val planningHits = INTERNAL_MARKERS.count { source.contains(it, ignoreCase = true) }
        val proseLike = source.length >= 48 &&
            (source.count { it == '\n' } >= 1 || CHINESE_DIALOGUE.any(source::contains))
        return if (proseLike && planningHits == 0) {
            ReasoningGate.cleanFinalContent(source).trim()
        } else {
            ""
        }
    }

    /** Removes a recovered final suffix from the public reasoning panel. */
    fun remainingReasoning(reasoning: String, recoveredFinal: String): String {
        if (recoveredFinal.isBlank()) return reasoning.trim()
        val index = reasoning.indexOf(recoveredFinal)
        return if (index >= 0) reasoning.substring(0, index).trim() else reasoning.trim()
    }

    private val VISIBLE_BOUNDARIES = listOf(
        "<info", "<story-metadata", "<details", "<font", "<span", "<section",
        "<article", "<div class=\"story", "```story", "```html",
    )
    private val FINAL_MARKERS = listOf(
        "[final]", "<final>", "最终回答：", "正式回答：", "正文：",
    )
    private val INTERNAL_MARKERS = listOf(
        "基础系统标签判断", "最终输出标签汇总", "触发标签", "判断依据",
        "转化方案", "需要数据类型", "提示词执行", "step by step", "思考中",
        "分析", "推理", "自检", "步骤", "场景定位", "玩家", "npc", "状态更新",
        "结论", "策略", "输出格式", "记忆", "好感度",
    )
    private val CHINESE_DIALOGUE = listOf("「", "」", "“", "”", "她", "他", "你")
}

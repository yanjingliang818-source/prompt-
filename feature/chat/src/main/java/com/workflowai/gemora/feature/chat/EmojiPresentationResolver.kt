package com.workflowai.gemora.feature.chat

/** A single icon/label decision shared by status headings and field rows. */
internal data class EmojiPresentation(val emoji: String, val label: String)

internal object EmojiPresentationResolver {
    fun panel(rawTitle: String): EmojiPresentation {
        val normalized = stripFoldMarkers(rawTitle)
        val existing = leadingEmoji(normalized)
        val label = cleanLabel(removeExtraLeadingDecorations(existing?.let(normalized::removePrefix) ?: normalized))
        return EmojiPresentation(existing ?: panelFallback(label), label.ifBlank { "信息面板" })
    }

    fun section(rawTitle: String): EmojiPresentation = panel(rawTitle)

    fun field(rawLabel: String): EmojiPresentation {
        val normalized = stripFoldMarkers(rawLabel)
        val existing = leadingEmoji(normalized)
        val label = cleanLabel(removeExtraLeadingDecorations(existing?.let(normalized::removePrefix) ?: normalized))
        return EmojiPresentation(existing ?: fieldFallback(label), label.ifBlank { "信息" })
    }

    private fun panelFallback(label: String): String {
        val key = label.lowercase()
        return when {
            "记忆" in key || "memory" in key -> "🧠"
            "用户" in key || "主角" in key -> "👤"
            "npc" in key -> "👥"
            "角色" in key -> "🎭"
            listOf("外貌", "外形", "身体", "体征").any(key::contains) -> "🪞"
            listOf("环境", "场景", "感官").any(key::contains) -> "🌿"
            listOf("社会", "法律", "信用", "舆论").any(key::contains) -> "⚖️"
            listOf("经济", "财务", "资产", "收入").any(key::contains) -> "💰"
            listOf("关系", "人际", "羁绊").any(key::contains) -> "🤝"
            "状态" in key || "情况" in key -> "📊"
            "时间" in key -> "⏰"
            "地点" in key || "位置" in key -> "📍"
            "好感" in key -> "💗"
            "钱包" in key || "金钱" in key || "余额" in key -> "💰"
            "行动" in key || "建议" in key -> "💡"
            "世界" in key -> "🌍"
            "任务" in key -> "🎯"
            "日记" in key || "记录" in key || "聊天" in key -> "📖"
            "战斗" in key -> "⚔️"
            else -> "🗂️"
        }
    }

    private fun fieldFallback(label: String): String {
        val key = label.lowercase()
        return when {
            "世界" in key || "world" in key -> "🌍"
            listOf("场所", "住所", "居所", "房间").any(key::contains) -> "🏠"
            listOf("地点", "位置", "所在地", "地址").any(key::contains) -> "📍"
            "日期" in key -> "📅"
            "时间" in key -> "⏰"
            "天气" in key -> "🌤️"
            listOf("情节", "事件").any(key::contains) -> "📖"
            listOf("姓名", "身份").any(key::contains) -> "👤"
            listOf("昵称", "称号").any(key::contains) -> "🏷️"
            listOf("年龄", "生日").any(key::contains) -> "🎂"
            "性别" in key -> "⚧️"
            listOf("等级", "评分").any(key::contains) -> "⭐"
            listOf("外貌", "身高", "体型", "体重").any(key::contains) -> "📏"
            listOf("性格", "理智").any(key::contains) -> "🧠"
            listOf("健康", "伤势", "体力").any(key::contains) -> "❤️‍🩹"
            "关系" in key -> "🤝"
            "好感" in key -> "💗"
            listOf("金钱", "资产", "金币", "余额", "收入", "租金").any(key::contains) -> "💰"
            "任务" in key -> "🎯"
            listOf("能力", "技能").any(key::contains) -> "✨"
            listOf("装备", "物品").any(key::contains) -> "🎒"
            "记忆" in key -> "🧠"
            "建议" in key -> "💡"
            else -> "🏷️"
        }
    }

    private fun cleanLabel(raw: String): String = raw
        .trim()
        .replace(LEADING_MARKERS, "")
        .replace(Regex("\\s+$"), "")

    private fun stripFoldMarkers(raw: String): String = raw.trimStart().replace(LEADING_MARKERS, "").trimStart()

    /** Once the prompt's first icon is selected, remove repeated prefix icons/arrows. */
    private fun removeExtraLeadingDecorations(raw: String): String {
        var result = stripFoldMarkers(raw)
        while (true) {
            val duplicate = leadingEmoji(result) ?: break
            result = stripFoldMarkers(result.removePrefix(duplicate))
        }
        return result
    }

    /** Returns the first extended-pictographic-like grapheme, including VS/ZWJ. */
    private fun leadingEmoji(raw: String): String? {
        val value = raw.trimStart()
        if (value.isEmpty()) return null
        var index = 0
        var codePoint = value.codePointAt(index)
        val keycapBase = codePoint == '#'.code || codePoint == '*'.code || codePoint in '0'.code..'9'.code
        if (!isEmojiBase(codePoint) && !keycapBase) return null
        index += Character.charCount(codePoint)
        if (codePoint in 0x1F1E6..0x1F1FF && index < value.length) {
            val second = value.codePointAt(index)
            if (second in 0x1F1E6..0x1F1FF) index += Character.charCount(second)
        }
        while (index < value.length) {
            codePoint = value.codePointAt(index)
            when {
                codePoint == 0xFE0E || codePoint == 0xFE0F || codePoint in 0x1F3FB..0x1F3FF || codePoint == 0x20E3 -> index += Character.charCount(codePoint)
                codePoint == 0x200D && index + 1 < value.length -> {
                    val next = value.codePointAt(index + 1)
                    if (!isEmojiBase(next)) break
                    index += 1 + Character.charCount(next)
                }
                else -> break
            }
        }
        return value.substring(0, index)
    }

    private fun isEmojiBase(codePoint: Int): Boolean =
        codePoint in 0x1F000..0x1FAFF || codePoint in 0x2300..0x23FF ||
            codePoint in 0x2600..0x27BF || codePoint in 0x2B00..0x2BFF ||
            codePoint in setOf(0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x3030, 0x303D, 0x3297, 0x3299)

    private val LEADING_MARKERS = Regex(
        "^(?:(?:\\s*[-*•·▪◦#>`~▼▽▾▿▶▷▸►⌄⌃→]+)+\\s*)",
    )
}

package com.workflowai.gemora.core.parser

import java.util.Locale

enum class PromptUiProfile {
    FORUM,
    WECHAT,
    DETAILS_DASHBOARD,
    VISUAL_NOVEL,
    GENERIC_STRUCTURED,
    PLAIN,
}

/** Detects the UI vocabulary the Mora prompt already chose. */
object PromptUiProfileDetector {
    fun detect(prompt: String): PromptUiProfile {
        val value = prompt.lowercase(Locale.ROOT)
        return when {
            value.contains("mg-wrap") || value.contains("mg-nav") ||
                (value.contains("main text") && value.contains("forum ui")) -> PromptUiProfile.FORUM

            value.contains("<chatpage") || value.contains("<statebar") ||
                value.contains("wx-frame") || value.contains("wx-msg") -> PromptUiProfile.WECHAT

            value.contains("ui-frame") || value.contains("scene-header") ||
                value.contains("story-content") || value.contains("choices-container") ->
                PromptUiProfile.VISUAL_NOVEL

            value.contains("situation-panel") || value.contains("collapsible-panel") ||
                value.contains("npc-card") || value.contains("memory-core") ||
                (value.contains("<details") && value.contains("<summary")) ->
                PromptUiProfile.DETAILS_DASHBOARD

            STRUCTURED_MARKUP.containsMatchIn(value) || value.contains("class=") ->
                PromptUiProfile.GENERIC_STRUCTURED

            else -> PromptUiProfile.PLAIN
        }
    }

    /** A small protocol-specific suffix. It reinforces the Mora instead of replacing it. */
    fun reminder(profile: PromptUiProfile): String = when (profile) {
        PromptUiProfile.FORUM -> """
            【本轮界面协议：FORUM】
            严格输出一个完整 <div class="mg-wrap"> 根容器，并按角色设定保持 Director's Thought Chain、
            Main Text + Forum UI、Memory Area、Character Archive、Action Options（mg-nav）的既定顺序。
            思维链属于流式模板区，正文开始后由客户端隐藏但会保留在历史上下文；论坛正文、帖子、评论、
            标签、在线状态、档案与行动选项不得省略、改名或切换到其他 UI 词汇。
        """.trimIndent()

        PromptUiProfile.WECHAT -> """
            【本轮界面协议：WECHAT】
            严格复用角色设定中已有的微信根标签、wx-* 类名和模块顺序。剧情正文位于微信结构之前或之后时，
            必须保持角色设定规定的原始位置，不得由客户端规则重排。每次都输出完整的
            <chatpage>…</chatpage><statebar>…</statebar> 结构；保留全部时间线、群消息、头像、昵称、
            正在输入状态和尾部状态面板。不要改名、换组件、遗漏闭合标签，也不要额外套用其他风格的顶部面板。
        """.trimIndent()

        PromptUiProfile.DETAILS_DASHBOARD -> """
            【本轮界面协议：DETAILS_DASHBOARD】
            严格复用角色设定中已有的 details/summary 根结构、面板顺序和 class 名称。每轮都输出完整正文及
            全部尾部角色、NPC、环境、社会、记忆和行动面板；已有 Emoji 只保留一次，未指定时可由客户端补齐。
            不要把面板改写成另一套类名或省略闭合标签。
        """.trimIndent()

        PromptUiProfile.VISUAL_NOVEL -> """
            【本轮界面协议：VISUAL_NOVEL】
            严格复用 <div class="ui-frame"> 根节点，以及 scene-header、story-content、状态面板、记忆面板和
            choices-container 的既定顺序与类名。每轮输出完整结构，保留已有颜色、字重、进度和静态选项；
            不要改名、换主题或省略尾部模块。
        """.trimIndent()

        PromptUiProfile.GENERIC_STRUCTURED -> """
            【本轮界面协议：GENERIC_STRUCTURED】
            严格复用角色设定已经声明的根标签、模块顺序和 class 名称。每轮输出完整、正确嵌套且闭合的结构，
            保留正文、颜色、字重、进度、表格与尾部模块；不要自行切换到其他 UI 协议。
        """.trimIndent()

        PromptUiProfile.PLAIN -> """
            【本轮输出协议：PLAIN】
            按角色设定自然续写，不强制添加 HTML 面板。如果角色设定自行要求结构化界面，则完整复用其原有结构。
        """.trimIndent()
    }

    private val STRUCTURED_MARKUP = Regex("<(?:div|section|article|card|info|ua|qb|ap-info)\\b")
}

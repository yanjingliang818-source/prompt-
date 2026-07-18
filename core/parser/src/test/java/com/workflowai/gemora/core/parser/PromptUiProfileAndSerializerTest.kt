package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptUiProfileAndSerializerTest {
    @Test
    fun detectsEachPromptVocabularyWithoutCrossInjectingWechatAndDetails() {
        assertEquals(PromptUiProfile.WECHAT, PromptUiProfileDetector.detect("必须输出 <chatpage> 并使用 wx-msg"))
        assertEquals(PromptUiProfile.FORUM, PromptUiProfileDetector.detect("<div class=\"mg-wrap\">Main Text + Forum UI<div class=\"mg-nav\">"))
        assertEquals(PromptUiProfile.DETAILS_DASHBOARD, PromptUiProfileDetector.detect("<details><summary>NPC</summary><div class=\"npc-card\">"))
        assertEquals(PromptUiProfile.VISUAL_NOVEL, PromptUiProfileDetector.detect("<div class=\"ui-frame\"><div class=\"story-content\">"))
        assertEquals(PromptUiProfile.GENERIC_STRUCTURED, PromptUiProfileDetector.detect("<section class=\"custom-panel\">"))
        assertEquals(PromptUiProfile.PLAIN, PromptUiProfileDetector.detect("自然地续写这一段故事"))

        val wechat = PromptUiProfileDetector.reminder(PromptUiProfile.WECHAT)
        assertTrue(wechat.contains("<chatpage>"))
        assertFalse(wechat.contains("<details><summary>📊当前情况"))
    }

    @Test
    fun canonicalHistoryIncludesHiddenTemplateAndControlLanesWithoutShowingThemAsBody() {
        val source = "<!--<think>思维链：保持模板</think>--><!--【私聊】cutie--><chatpage><div>正文</div></chatpage>"
        val parser = ResponseEnvelopeParser(ParserOptions(messageId = "copy"))
        source.chunked(2).forEach(parser::append)
        val document = parser.finish().document

        val canonical = RenderContextSerializer.serialize(document)
        assertTrue(canonical.contains("<think>"))
        assertTrue(canonical.contains("保持模板"))
        assertTrue(canonical.contains("【私聊】cutie"))
        assertTrue(canonical.contains("<chatpage>"))
        assertFalse(document.visibleText.contains("思维链"))

        val replay = ResponseEnvelopeParser(ParserOptions(messageId = "replay"))
        canonical.map(Char::toString).forEach(replay::append)
        val replayed = replay.finish().document
        assertEquals(document.visibleText, replayed.visibleText)
        assertEquals(document.templateProcessText, replayed.templateProcessText)
        assertEquals(document.controlMetadataText, replayed.controlMetadataText)
    }

    @Test
    fun canonicalHistoryPreservesProtocolStylesAndOrderWithoutExecutableMarkup() {
        val source = """
            <chatpage><div class="wx-frame"><div class="wx-header"><div class="wx-title">群聊（2）</div></div><div class="wx-body">
              <div class="wx-msg wx-left"><div class="wx-name">甲</div><div class="wx-bubble"><span style="color:#FF1493;font-weight:600;font-size:18sp">你好&lt;script&gt;</span></div></div>
            </div></div></chatpage>
            <statebar><summary>🧠 记忆</summary><div class="progress-bar"><div class="fill" style="width:68%"></div></div></statebar>
        """.trimIndent()
        val first = parseDocument(source)
        val canonical = RenderContextSerializer.serialize(first)
        val second = parseDocument(canonical)

        assertTrue(canonical.contains("<chatpage>"))
        assertTrue(canonical.contains("<statebar"))
        assertTrue(canonical.contains("wx-msg wx-left"))
        assertTrue(canonical.contains("color:#FFFF1493"))
        assertTrue(canonical.contains("font-weight:600"))
        assertTrue(canonical.contains("width:68%"))
        assertTrue(canonical.contains("&lt;script&gt;"))
        assertFalse(canonical.contains("onclick"))
        assertFalse(canonical.contains("javascript:"))
        assertEquals(first.plainText, second.plainText)
        assertEquals(1, second.nodes.flatMap(::descendants).filterIsInstance<ChatBubbleNode>().size)
    }

    @Test
    fun fiveRoundsKeepEachProtocolsRootClassesColorsAndWeights() {
        val fixtures = listOf(
            Triple(
                PromptUiProfile.WECHAT,
                "<chatpage><div class=\"wx-frame\"><div class=\"wx-msg wx-left\"><div class=\"wx-bubble\"><span style=\"color:#0066CC;font-weight:600\">微信正文</span></div></div></div></chatpage><statebar><summary>记忆</summary>尾部</statebar>",
                listOf("<chatpage>", "wx-frame", "<statebar", "color:#FF0066CC", "font-weight:600"),
            ),
            Triple(
                PromptUiProfile.DETAILS_DASHBOARD,
                "<details class=\"npc-panel\"><summary>NPC信息</summary><div class=\"npc-card\"><span style=\"color:#8A2BE2;font-weight:700\">角色正文</span></div></details>",
                listOf("<details", "npc-panel", "npc-card", "color:#FF8A2BE2", "font-weight:700"),
            ),
            Triple(
                PromptUiProfile.VISUAL_NOVEL,
                "<div class=\"ui-frame\"><div class=\"scene-header\">场景</div><div class=\"story-content\"><p><span style=\"color:#FF1493;font-weight:500\">小说正文</span></p></div><div class=\"choices-container\"><button class=\"choice-btn\">选项</button></div></div>",
                listOf("ui-frame", "scene-header", "story-content", "choices-container", "choice-btn", "color:#FFFF1493", "font-weight:500"),
            ),
        )

        fixtures.forEach { (profile, source, markers) ->
            assertEquals(profile, PromptUiProfileDetector.detect(source))
            val rounds = generateSequence(source) { previous ->
                RenderContextSerializer.serialize(parseDocument(previous))
            }.drop(1).take(5).toList()
            val secondRound = rounds.first()
            val fifthRound = rounds.last()
            markers.forEach { marker ->
                assertTrue("profile=$profile marker=$marker\n$fifthRound", fifthRound.contains(marker))
            }
            assertEquals(secondRound, fifthRound)
        }
    }

    @Test
    fun wechatAndColoredNarrativeKeepPromptDefinedOrderBeforeOrAfterChatpage() {
        val chat = "<chatpage><div class=\"wx-frame\"><div class=\"wx-msg wx-left\"><div class=\"wx-bubble\">群消息</div></div></div></chatpage>"
        val story = "<p style=\"color:#8F2DCB\">剧情正文</p>"

        listOf(story + chat, chat + story).forEach { source ->
            val first = parseDocument(source)
            val firstText = first.nodes.joinToString("|") { it.plainText() }
            assertEquals(
                "source order must be preserved",
                source.indexOf("剧情正文") < source.indexOf("群消息"),
                firstText.indexOf("剧情正文") < firstText.indexOf("群消息"),
            )
            assertTrue(first.nodes.flatMap(::descendants).any {
                (it is ColoredTextNode && it.text.contains("剧情正文")) ||
                    (it is ContainerNode && it.plainText().contains("剧情正文") && it.style.foreground != null)
            })

            val replayed = parseDocument(RenderContextSerializer.serialize(first))
            val replayedText = replayed.nodes.joinToString("|") { it.plainText() }
            assertEquals(
                "canonical history must keep the same source order",
                firstText.indexOf("剧情正文") < firstText.indexOf("群消息"),
                replayedText.indexOf("剧情正文") < replayedText.indexOf("群消息"),
            )
            assertTrue(replayed.nodes.flatMap(::descendants).any {
                (it is ColoredTextNode && it.text.contains("剧情正文")) ||
                    (it is ContainerNode && it.plainText().contains("剧情正文") && it.style.foreground != null)
            })
        }
    }

    private fun parseDocument(source: String): RenderDocument {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "history"))
        source.chunked(3).forEach(parser::append)
        val snapshot = parser.finish()
        return RenderDocumentAssembler().assemble(snapshot.nodes, source, snapshot.diagnostics, true)
    }

    private fun descendants(node: RenderNode): List<RenderNode> = listOf(node) + when (node) {
        is ContainerNode -> node.children.flatMap(::descendants)
        is ChatBubbleNode -> node.children.flatMap(::descendants)
        is com.workflowai.gemora.core.model.render.DetailsNode -> node.children.flatMap(::descendants)
        else -> emptyList()
    }
}

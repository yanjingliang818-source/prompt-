package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.GenerationPhase
import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.OpeningStatusNode
import com.workflowai.gemora.core.model.render.ResponseSegmentSyntax
import com.workflowai.gemora.core.model.render.ResponseSegmentPlacement
import com.workflowai.gemora.core.model.render.ResponseSegmentType
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ResponseEnvelopeParserTest {
    @Test
    fun promptThoughtIsTemporarilyVisibleThenRetainedOutsideVisibleUi() {
        val parser = ResponseEnvelopeParser(ParserOptions(messageId = "phase"))
        val thinking = parser.append("<!--<think>第一步：场景分析\nNPC自主决策")

        assertEquals(GenerationPhase.THINKING, thinking.phase)
        assertTrue(thinking.templateProcessText.contains("场景分析"))
        assertTrue(thinking.visibleSource.isEmpty())

        val content = parser.append("</think>--><chatpage><div class=\"wx-msg wx-left\"><div class=\"wx-name\">cutie</div><div class=\"wx-bubble\">在在在！>w<</div></div></chatpage>")
        assertEquals(GenerationPhase.CONTENT, content.phase)
        assertTrue(content.templateProcessText.isEmpty())

        val final = parser.finish()
        assertTrue(final.document.templateProcessText.contains("场景分析"))
        assertFalse(final.document.visibleText.contains("场景分析"))
        assertTrue(final.document.visibleText.contains(">w<"))
        assertEquals(ResponseSegmentType.TEMPLATE_PROCESS, final.document.responseSegments.single().type)
    }

    @Test
    fun allChunkBoundariesProduceIdenticalEnvelopeBubblesAndTail() {
        val source = """
            <!--<think>思维链：四人依次发言</think>-->
            <!--【回群里】--><chatpage><div class="wx-frame"><div class="wx-body">
            <div class="wx-msg wx-left"><div class="wx-name">Funi</div><div class="wx-bubble">欢迎>w<</div></div>
            <div class="wx-msg wx-left"><div class="wx-name">cutie</div><div class="wx-bubble">脸红>///<继续</div></div>
            <div class="wx-msg wx-left"><div class="wx-name">Xingyu s</div><div class="wx-bubble">a < b，知道了</div></div>
            <div class="wx-msg wx-left"><div class="wx-name">Yuyuukkoo</div><div class="wx-bubble">观察中<3</div></div>
            </div></div></chatpage><statebar><summary>🧠 记忆</summary>尾部完整</statebar>
        """.trimIndent()
        val baseline = parse(source, listOf(source))

        for (split in 0..source.length) {
            val actual = parse(source, listOf(source.substring(0, split), source.substring(split)))
            assertEquals("split=$split", baseline.document, actual.document)
            assertEquals("split=$split", baseline.visibleSource, actual.visibleSource)
        }
        val characterStream = parse(source, source.map(Char::toString))
        assertEquals(baseline.document, characterStream.document)
        repeat(64) { seed ->
            val random = Random(seed)
            val chunks = buildList {
                var index = 0
                while (index < source.length) {
                    val end = (index + random.nextInt(1, 33)).coerceAtMost(source.length)
                    add(source.substring(index, end))
                    index = end
                }
            }
            assertEquals("random seed=$seed", baseline.document, parse(source, chunks).document)
        }
        assertEquals(4, baseline.document.nodes.flatMap(::descendants).filterIsInstance<ChatBubbleNode>().size)
        assertTrue(baseline.document.nodes.flatMap(::descendants).filterIsInstance<DetailsNode>().any { "statebar" in it.classNames })
    }

    @Test
    fun thoughtDetailsMarkdownAndControlCommentsUseSeparateDurableLanes() {
        val details = parse(
            "<details><summary>Director's Thought Chain</summary>计划A</details><div class=\"story-content\">正文A</div>",
        )
        assertTrue("segments=${details.document.responseSegments}; visible=${details.visibleSource}", details.document.responseSegments.isNotEmpty())
        assertEquals(ResponseSegmentSyntax.DETAILS, details.document.responseSegments.single().syntax)
        assertEquals("正文A", details.document.visibleText.trim())

        val markdown = parse(
            "**Summary:**\n思维链\n[1] Scene Positioning\n*End of Thought Chain\n<chatpage><div>正文B</div></chatpage>",
        )
        assertEquals(ResponseSegmentSyntax.MARKDOWN, markdown.document.responseSegments.single().syntax)
        assertTrue(markdown.document.templateProcessText.contains("Scene Positioning"))
        assertEquals("正文B", markdown.document.visibleText.trim())

        val control = parse("<!--【私聊】cutie--><chatpage><div>正文C</div></chatpage>")
        assertEquals(ResponseSegmentType.CONTROL_METADATA, control.document.responseSegments.single().type)
        assertEquals("正文C", control.document.visibleText.trim())

        val trailing = parse("<chatpage><div>正文D</div></chatpage><!--【私聊】Funi-->", listOf("<chatpage><div>正文D</div></chatpage><!--【私聊】Funi-->"))
        assertEquals(ResponseSegmentPlacement.AFTER_VISIBLE, trailing.document.responseSegments.single().placement)
    }

    @Test
    fun currentSituationKeepsOneStableOpeningNodeFromSummaryThroughFields() {
        val parser = ResponseEnvelopeParser(ParserOptions(messageId = "situation"))
        val first = parser.append("<details><summary>📊 当前情况</summary>")
        val firstNode = first.document.nodes.single() as OpeningStatusNode

        val second = parser.append("<div>时间：凌晨一点</div><div>地点：客厅</div></details><p>正文</p>")
        val secondNode = second.document.nodes.first() as OpeningStatusNode

        assertEquals(firstNode.id, secondNode.id)
        assertEquals("凌晨一点", secondNode.time)
        assertEquals("客厅", secondNode.location)
        assertTrue(second.document.visibleText.contains("正文"))
    }

    private fun parse(source: String, chunks: List<String> = source.map(Char::toString)) =
        ResponseEnvelopeParser(ParserOptions(messageId = "envelope")).run {
            chunks.forEach(::append)
            finish()
        }

    private fun descendants(node: RenderNode): List<RenderNode> = listOf(node) + when (node) {
        is ContainerNode -> node.children.flatMap(::descendants)
        is ChatBubbleNode -> node.children.flatMap(::descendants)
        is DetailsNode -> (listOf(node.summary) + node.children).flatMap(::descendants)
        else -> emptyList()
    }
}

package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.FontWeight
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.plainText
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredStabilityRegressionTest {
    @Test
    fun twelveGroupMessagesTimelineTypingAndTailSurviveEveryChunking() {
        val messages = (1..12).joinToString("") { index ->
            """
            <div class="wx-msg ${if (index % 3 == 0) "wx-right" else "wx-left"}">
              < img class="wx-avatar" src="https://example.com/$index.jpg">
              <div class="wx-col"><div class="wx-name">成员$index</div><div class="wx-bubble">群消息$index</div></div>
            </div>
            """.trimIndent()
        }
        val source = """
            <chatpage><div class="wx-frame">
              <div class="wx-header"><div class="wx-title">稳定测试群（12）</div></div>
              <div class="wx-body"><div class="wx-time">01:23</div>$messages<div class="wx-typing">正在输入…</div></div>
            </div></chatpage>
            <statebar><summary>🧠 记忆中枢</summary>
              <details><summary>长期记忆</summary><div class="memory-core">全部十二条消息之后的尾部内容</div></details>
              <details><summary>环境细节</summary><div class="env-panel">雨声与灯光</div></details>
            </statebar>
        """.trimIndent()

        val expected = parseWithChunks(source, listOf(source.length))
        val random = Random(235L)
        repeat(12) {
            val chunks = buildList {
                var remaining = source.length
                while (remaining > 0) {
                    val size = (random.nextInt(11) + 1).coerceAtMost(remaining)
                    add(size)
                    remaining -= size
                }
            }
            val actual = parseWithChunks(source, chunks)
            assertDocumentShape(actual)
            assertEquals(expected.nodes.map(RenderNode::plainText), actual.nodes.map(RenderNode::plainText))
        }
        assertDocumentShape(expected)
    }

    @Test
    fun unmatchedDivCannotCloseChatpageOrMoveFollowingMessagesOutsideIt() {
        val source = """
            <chatpage><div class="wx-frame"><div class="wx-body">
              <div class="wx-msg wx-left"><div class="wx-bubble">第一条</div></div>
            </div></div></div>
              <div class="wx-msg wx-left"><div class="wx-bubble">第二条</div></div>
            </chatpage>
            <statebar><summary>任务</summary><div class="task-panel">尾部仍存在</div></statebar>
        """.trimIndent()
        val snapshot = parseWithChunks(source, source.map { 1 })
        val chat = snapshot.nodes.filterIsInstance<ContainerNode>().single { "chatpage" in it.classNames }

        assertEquals(listOf("第一条", "第二条"), descendants(chat).filterIsInstance<ChatBubbleNode>().map { it.plainText() })
        assertTrue(snapshot.nodes.filterIsInstance<DetailsNode>().any { "statebar" in it.classNames })
    }

    @Test
    fun mobileTableStaticChoiceTypographyAndProgressStaySafeAndStructured() {
        val source = """
            <table class="mem-table"><tr><th>STM</th><td>刚刚发生的事</td></tr></table>
            <div class="progress-bar"><span style="font-size:40px;font-weight:600;font-style:italic;text-decoration:underline;color:#FF1493">好感度</span><div class="fill" style="width:72%"></div></div>
            <button class="choice-btn" onclick="steal()">继续观察</button>
        """.trimIndent()
        val snapshot = parseWithChunks(source, source.map { 1 })
        val all = snapshot.nodes.flatMap(::descendants)
        val table = all.filterIsInstance<ContainerNode>().single { "semantic-table" in it.classNames }
        val fill = all.filterIsInstance<ContainerNode>().single { "fill" in it.classNames }
        val choice = all.filterIsInstance<ContainerNode>().single { "choice-btn" in it.classNames }
        val styled = all.filterIsInstance<ColoredTextNode>().single()

        assertTrue(table.plainText().contains("STM"))
        assertEquals(0.72f, fill.style.widthFraction ?: -1f, 0.0001f)
        assertEquals("继续观察", choice.plainText())
        assertEquals(28f, styled.style.fontSizeSp ?: -1f, 0.001f)
        assertEquals(FontWeight.SEMIBOLD, styled.style.weight)
        assertTrue(styled.style.italic)
        assertTrue(styled.style.underline)
    }

    private fun assertDocumentShape(snapshot: com.workflowai.gemora.core.model.render.RenderDocument) {
        val chatIndex = snapshot.nodes.indexOfFirst { it is ContainerNode && "chatpage" in it.classNames }
        val stateIndex = snapshot.nodes.indexOfFirst { it is DetailsNode && "statebar" in it.classNames }
        val chat = snapshot.nodes[chatIndex] as ContainerNode
        val all = descendants(chat)
        assertEquals(12, all.filterIsInstance<ChatBubbleNode>().size)
        assertTrue(all.filterIsInstance<ContainerNode>().any { "wx-time" in it.classNames })
        assertTrue(all.filterIsInstance<ContainerNode>().any { "wx-typing" in it.classNames })
        assertTrue(stateIndex > chatIndex)
        assertTrue(snapshot.nodes[stateIndex].plainText().contains("全部十二条消息之后的尾部内容"))
    }

    private fun parseWithChunks(source: String, chunkSizes: List<Int>): com.workflowai.gemora.core.model.render.RenderDocument {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "stability"))
        var offset = 0
        chunkSizes.forEach { size ->
            if (offset < source.length) {
                val end = (offset + size).coerceAtMost(source.length)
                parser.append(source.substring(offset, end))
                offset = end
            }
        }
        if (offset < source.length) parser.append(source.substring(offset))
        val result = parser.finish()
        return RenderDocumentAssembler().assemble(result.nodes, source, result.diagnostics, true)
    }

    private fun descendants(node: RenderNode): List<RenderNode> = listOf(node) + when (node) {
        is ContainerNode -> node.children.flatMap(::descendants)
        is ChatBubbleNode -> node.children.flatMap(::descendants)
        is DetailsNode -> (listOf(node.summary) + node.children).flatMap(::descendants)
        else -> emptyList()
    }
}

package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.RemoteImageNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptReasoningFilterTest {
    @Test
    fun hidesPromptReasoningAcrossSseFrames() {
        val filter = PromptReasoningFilter()
        assertEquals("正文", filter.append("正文<det"))
        assertEquals("", filter.append("ails><summary>思维"))
        assertEquals("", filter.append("链</summary>不能显示"))
        assertEquals("结尾", filter.append("</details>结尾"))
        assertEquals("", filter.finish())
    }

    @Test
    fun preservesNormalDetailsAndIncompleteNonReasoningFallback() {
        val filter = PromptReasoningFilter()
        assertEquals(
            "<details><summary>主角信息</summary>林夜",
            filter.append("<details><summary>主角信息</summary>林夜"),
        )
        assertEquals("", filter.finish())
    }

    @Test
    fun normalDetailsStreamsAfterSummaryWithoutWaitingForClosingTag() {
        val filter = PromptReasoningFilter()
        assertEquals(
            "<details><summary>当前情况</summary>",
            filter.append("<details><summary>当前情况</summary>"),
        )
        assertEquals("地点：深圳", filter.append("地点：深圳"))
        assertEquals("", filter.finish())
    }

    @Test
    fun nestedReasoningDetailsAreDroppedWithoutBlockingVisibleParentBody() {
        val filter = PromptReasoningFilter()
        val source = "<details><summary>状态</summary>可见<details><summary>思维链</summary>内部</details>继续"
        val visible = buildString {
            source.chunked(2).forEach { append(filter.append(it)) }
            append(filter.finish())
        }
        assertEquals("<details><summary>状态</summary>可见继续", visible)
    }

    @Test
    fun chatpageStatebarAndMalformedAvatarBecomeNativeNodes() {
        val source = """
            <chatpage><div class="wx-frame"><div class="wx-body">
            <div class="wx-msg wx-left">< img class="wx-avatar" src="https://example.com/a.jpg">
            <div class="wx-col"><div class="wx-name">芙妮</div><div class="wx-bubble">欢迎\n新朋友</div></div></div>
            </div></div></chatpage>
            <statebar><summary>状态</summary><div class="wx-nrow">钱包 521元</div></statebar>
        """.trimIndent()
        val nodes = parseRichText(source, ParserOptions(messageId = "protocol")).nodes
        val chatPage = nodes.first() as ContainerNode
        assertTrue("chatpage" in chatPage.classNames)
        val bubble = find(chatPage) { it is ChatBubbleNode } as ChatBubbleNode
        assertTrue("bubble tree=${dump(bubble)}", find(bubble) { it is RemoteImageNode } is RemoteImageNode)
        val statebar = nodes.filterIsInstance<DetailsNode>().single()
        assertTrue("statebar" in statebar.classNames)
        assertFalse(nodes.joinToString("") { it.plainText() }.contains("<img"))
    }

    private fun find(node: Any, predicate: (Any) -> Boolean): Any? {
        if (predicate(node)) return node
        val children = when (node) {
            is ContainerNode -> node.children
            is ChatBubbleNode -> node.children
            is DetailsNode -> node.children
            else -> emptyList()
        }
        return children.firstNotNullOfOrNull { find(it, predicate) }
    }

    private fun dump(node: Any): String = when (node) {
        is ContainerNode -> "Container(${node.classNames})[${node.children.joinToString { dump(it) }}]"
        is ChatBubbleNode -> "Bubble[${node.children.joinToString { dump(it) }}]"
        is RemoteImageNode -> "Image(${node.url})"
        else -> node::class.simpleName.orEmpty()
    }
}

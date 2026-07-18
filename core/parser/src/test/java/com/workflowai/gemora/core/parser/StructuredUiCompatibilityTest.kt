package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.BubbleSide
import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ContainerDirection
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredUiCompatibilityTest {
    @Test
    fun sceneDetailsAliasesResolveToSceneTheme() {
        listOf(
            "<details><summary>当前情况</summary>地点：教室</details>",
            "<details class=\"scene-card\"><summary>信息</summary>天气：晴</details>",
            "<details><summary>场景信息</summary>时间：早晨</details>",
        ).forEachIndexed { index, source ->
            val details = parseRichText(
                source,
                ParserOptions(messageId = "scene-$index"),
            ).nodes.single() as DetailsNode

            assertEquals(DetailsTheme.SCENE, details.theme)
        }
    }

    @Test
    fun duplicateDetailsTitlesHaveUniqueStructuralIdsStableAcrossStreamingSnapshots() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "message-42"))
        val first = parser.append(
            "<details><summary>当前状态</summary>A</details>" +
                "<details><summary>当前状态</summary>",
        )
        val firstDetails = first.nodes.filterIsInstance<DetailsNode>()

        assertTrue(firstDetails[0].id.startsWith("message-42:offset-0:root/details[0]"))
        assertTrue(firstDetails[1].id.contains(":root/details[1]"))
        assertNotEquals(firstDetails[0].id, firstDetails[1].id)

        val second = parser.append("B")
        val secondDetails = second.nodes.filterIsInstance<DetailsNode>()
        assertSame(firstDetails[0], secondDetails[0])
        assertEquals(firstDetails.map(DetailsNode::id), secondDetails.map(DetailsNode::id))

        parser.append("</details>")
        assertEquals(
            firstDetails.map(DetailsNode::id),
            parser.finish().nodes.filterIsInstance<DetailsNode>().map(DetailsNode::id),
        )
    }

    @Test
    fun detailsIdsAreIndependentFromTextChunkBoundariesAndTextNodeCounts() {
        val source = "前文<container>容器文本" +
            "<details><summary>重复标题</summary>内容</details>" +
            "<details><summary>重复标题</summary>内容</details></container>"
        val full = parseRichText(source, ParserOptions(messageId = "stable"))
        val streamingParser = StreamingRichTextParser(ParserOptions(messageId = "stable"))
        source.chunked(3).forEach(streamingParser::append)
        val streaming = streamingParser.finish()

        val fullDetails = (full.nodes.last() as ContainerNode).children.filterIsInstance<DetailsNode>()
        val streamingDetails = (streaming.nodes.last() as ContainerNode).children.filterIsInstance<DetailsNode>()
        assertEquals(fullDetails.map(DetailsNode::id), streamingDetails.map(DetailsNode::id))
        assertEquals(
            listOf(
                "root/container[0]/details[0]",
                "root/container[0]/details[1]",
            ),
            streamingDetails.map(DetailsNode::parserPath),
        )
    }

    @Test
    fun explicitWechatTagsReuseScopedContainerAndBubbleNodes() {
        val source = """
            <wechat-chat>
              <chat-header>测试群（3人）</chat-header>
              <chat-time>21:48</chat-time>
              <chat-message speaker="小明" side="start"><avatar>明</avatar>你好</chat-message>
              <chat-message speaker="我" side="end">收到</chat-message>
            </wechat-chat>
        """.trimIndent()

        val wechat = parseRichText(source, ParserOptions(messageId = "wechat"))
            .nodes.single() as ContainerNode
        assertTrue("wechat-chat" in wechat.classNames)

        val header = wechat.children.filterIsInstance<ContainerNode>()
            .first { "chat-header" in it.classNames }
        val time = wechat.children.filterIsInstance<ContainerNode>()
            .first { "chat-time" in it.classNames }
        val bubbles = wechat.children.filterIsInstance<ChatBubbleNode>()

        assertEquals(ContainerDirection.HORIZONTAL, header.direction)
        assertEquals("测试群（3人）", header.plainText())
        assertEquals("21:48", time.plainText())
        assertEquals(listOf(BubbleSide.START, BubbleSide.END), bubbles.map(ChatBubbleNode::side))
        assertEquals(listOf("小明", "我"), bubbles.map(ChatBubbleNode::speaker))
        assertEquals("明你好", bubbles[0].plainText())
        assertTrue(
            bubbles[0].children.filterIsInstance<ContainerNode>()
                .any { "avatar" in it.classNames },
        )
    }

    @Test
    fun remoteImageMarkupBecomesSafeNativePlaceholder() {
        val source = "正文<img src=\"https://invalid.example/a.png\" alt=\"剧情插图\">结尾"

        val visible = parseRichText(source, ParserOptions(messageId = "image"))
            .nodes.joinToString("") { it.plainText() }

        assertEquals("正文🖼️ [剧情插图]结尾", visible)
    }
}

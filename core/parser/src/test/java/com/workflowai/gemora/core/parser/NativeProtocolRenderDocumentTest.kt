package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeProtocolRenderDocumentTest {
    @Test
    fun sceneFrameKeepsHeaderAndEachStoryParagraphAsNativeNodes() {
        val source = """
            <div class="ui-frame">
              <div class="scene-header">
                <div class="header-row"><span class="tag">🗺️ 【黑塔空间站-仓储区】</span><span class="tag">🎮 【世界难度：SSS】</span></div>
                <div class="info-grid"><div class="info-item">📅第1天，早晨</div><div class="info-item">⛅️空间站人工光源，温度18°C</div><div class="info-item">👣黑塔空间站→仓储区→B-7号货柜旁</div></div>
                <div class="scene-summary">在陌生舱室醒来的穿越者，正检查自身状态。</div>
              </div>
              <div class="story-content">
                <p>后脑勺传来钝痛。</p>
                <p>你睁开眼时，视野里是金属天花板。</p>
                <p style="color:#8f2dcb;">“你是谁？怎么进来的？”</p>
              </div>
            </div>
        """.trimIndent()

        val result = parse(source)
        val frame = result.nodes.filterIsInstance<ContainerNode>().single { "ui-frame" in it.classNames }
        val header = frame.children.filterIsInstance<ContainerNode>().single { "scene-header" in it.classNames }
        val story = frame.children.filterIsInstance<ContainerNode>().single { "story-content" in it.classNames }

        assertTrue(header.children.any { it is ContainerNode && "header-row" in it.classNames })
        assertTrue(header.children.any { it is ContainerNode && "scene-summary" in it.classNames })
        assertEquals(3, story.children.count { it is ContainerNode && "paragraph" in it.classNames })
        assertTrue(story.plainText().contains("你是谁？怎么进来的？"))
        val dialogue = story.children
            .filterIsInstance<ContainerNode>()
            .single { it.plainText().contains("你是谁？") }
        assertEquals("#FF8F2DCB", dialogue.style.foreground?.toHexString())
        assertFalse(result.nodes.joinToString { it.plainText() }.contains("<p>"))
    }

    @Test
    fun groupChatRetainsAllMessagesAndMalformedImageIsOnlyAnAvatarFallback() {
        val messages = (1..6).joinToString("") { index ->
            "<div class=\"wx-msg wx-left\">< img class=\"wx-avatar\" src=\"https://example.com/$index.jpg\"><div class=\"wx-col\"><div class=\"wx-name\">N$index</div><div class=\"wx-bubble\">消息$index</div></div></div>"
        }
        val source = "<chatpage><div class=\"wx-frame\"><div class=\"wx-header\">群聊（5）</div><div class=\"wx-body\">$messages</div></div></chatpage>"
        val result = parse(source)
        val chat = result.nodes.filterIsInstance<ContainerNode>().first { "chatpage" in it.classNames }
        val bubbles = descendants(chat).filterIsInstance<ChatBubbleNode>()

        assertEquals(6, bubbles.size)
        assertEquals((1..6).map { "消息$it" }, bubbles.map { it.plainText() })
        assertTrue(bubbles.all { it.findRemoteAvatarForTest() })
    }

    @Test
    fun statebarAndNestedDetailsRemainIndependentAndLongTextNeverBecomesRawHtml() {
        val source = """
            <statebar><div class="wx-box"><div class="wx-sec"><div class="wx-stit">🧠记忆区</div><div class="wx-mem-item">[2024-04-16 08:15] 八云幻想学园主教学楼前广场铃木悠真穿越，长字段必须自然换行。</div><details><summary>第一层</summary><details><summary>第二层</summary><details><summary>第三层</summary><details><summary>第四层</summary>末端记忆</details></details></details></details></div></div></statebar>
        """.trimIndent()
        val result = parse(source)
        val state = result.nodes.filterIsInstance<DetailsNode>().single { "statebar" in it.classNames }
        val nested = descendants(state).filterIsInstance<DetailsNode>()

        assertEquals("nested=${nested.size} nodes=${nested.joinToString { it::class.simpleName.orEmpty() }}", 4, nested.size - 1)
        assertTrue(state.plainText().contains("八云幻想学园主教学楼前广场"))
        assertFalse(state.plainText().contains("<details>"))
        assertFalse(result.fallbackText.contains("<"))
    }

    @Test
    fun visibilityFilterHidesPromptReasoningAcrossEveryChunkBoundary() {
        val source = "<details><summary>思维链</summary>场景定位：只允许内部分析</details><info><time>2025年7月14日 15:30</time></info><p>正文继续显示</p>"
        val filter = ResponseVisibilityFilter()
        val visible = buildString {
            source.forEach { append(filter.append(contentDelta = it.toString()).visibleDelta) }
            append(filter.finish().visibleDelta)
        }

        assertFalse(visible.contains("思维链"))
        assertFalse(visible.contains("场景定位"))
        assertTrue(visible.contains("<info>"))
        assertTrue(visible.contains("正文继续显示"))
    }

    @Test
    fun malformedProviderTemplateShowsVisibleBodyBeforeEndOfStream() {
        val source = """
            <!--<think>第一步：场景分析
            最终输出标签汇总</think>-->
            <details><summary>当前情况</
summary><div class="situation-panel">时间：2025年08月17日19:30</div>
            <div class="main-text">输出内容。</div>
        """.trimIndent()
        val filter = ResponseVisibilityFilter()
        var visible = ""
        var observedBeforeFinish = false
        source.forEach { character ->
            val delta = filter.append(contentDelta = character.toString()).visibleDelta
            visible += delta
            if (visible.contains("输出内容。")) observedBeforeFinish = true
        }
        visible += filter.finish().visibleDelta

        assertTrue("visible=$visible", observedBeforeFinish)
        assertTrue(visible.contains("当前情况"))
        assertTrue(visible.contains("输出内容。"))
        assertFalse(visible.contains("场景分析"))
        assertFalse(visible.contains("<think>"))
        val document = parse(visible)
        assertFalse(document.safeVisibleText().contains("class=\"situation-panel\""))
    }

    @Test
    fun plainSingleCharacterChunksAreNotHeldUntilNewline() {
        val filter = ResponseVisibilityFilter()
        var observed = false
        "一段没有换行的普通正文，内容持续生成时不应等待到停止按钮才显示。".forEach { character ->
            if (filter.append(contentDelta = character.toString()).visibleDelta.isNotEmpty()) {
                observed = true
            }
        }
        filter.finish()
        assertTrue("ordinary prose must stream before EOF", observed)
    }

    private fun parse(source: String) : com.workflowai.gemora.core.model.render.RenderDocument {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "conversation:message"))
        parser.append(source)
        val snapshot = parser.finish()
        return RenderDocumentAssembler().assemble(snapshot.nodes, source, snapshot.diagnostics, isComplete = true)
    }

    private fun descendants(node: RenderNode): List<RenderNode> =
        listOf(node) + childrenOf(node).flatMap(::descendants)

    private fun childrenOf(node: RenderNode): List<RenderNode> = when (node) {
        is ContainerNode -> node.children
        is ChatBubbleNode -> node.children
        is DetailsNode -> listOf(node.summary) + node.children
        else -> emptyList()
    }

    private fun ChatBubbleNode.findRemoteAvatarForTest(): Boolean =
        descendants(this).any { it::class.simpleName == "RemoteImageNode" }
}

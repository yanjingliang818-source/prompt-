package com.workflowai.gemora

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.workflowai.gemora.core.design.GemoraTheme
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.SummaryNode
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.MessageRole
import com.workflowai.gemora.core.model.MessageStatus
import com.workflowai.gemora.core.parser.ParserOptions
import com.workflowai.gemora.core.parser.parseRichText
import com.workflowai.gemora.feature.chat.NativeRichContent
import com.workflowai.gemora.feature.chat.ChatHeaderUi
import com.workflowai.gemora.feature.chat.ChatScreen
import com.workflowai.gemora.feature.chat.ChatUiMessage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NestedFoldUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun threeLevelsToggleIndependentlyAndChildStateSurvivesParentCollapse() {
        val (nodes, ids) = fixture()
        var states by mutableStateOf<Map<String, Boolean>>(emptyMap())
        compose.setContent {
            GemoraTheme {
                NativeRichContent(nodes, states, { id, default ->
                    states = states + (id to !(states[id] ?: default))
                })
            }
        }

        compose.onNodeWithTag("fold_content_${ids[0]}").assertDoesNotExist()
        compose.onNodeWithTag("fold_header_${ids[0]}").performClick()
        compose.onNodeWithTag("fold_header_${ids[1]}").performClick()
        compose.onNodeWithTag("fold_header_${ids[2]}").performClick()
        compose.onNodeWithTag("fold_content_${ids[2]}").assertExists()

        compose.onNodeWithTag("fold_header_${ids[0]}").performClick()
        compose.onNodeWithTag("fold_content_${ids[1]}").assertDoesNotExist()
        compose.onNodeWithTag("fold_header_${ids[0]}").performClick()
        compose.onNodeWithTag("fold_content_${ids[1]}").assertExists()
        compose.onNodeWithTag("fold_content_${ids[2]}").assertExists()
    }

    @Test
    fun fourNestedDetailsOpenInsideWechatTailWithoutChangingChatPresentation() {
        val nodes = parseRichText(
            """
                <chatpage><div class="wx-frame"><div class="wx-header">测试群（2）</div><div class="wx-body">
                  <div class="wx-msg wx-left"><div class="wx-name">甲</div><div class="wx-bubble">正文气泡</div></div>
                  <statebar><div class="wx-box"><div class="wx-sec"><div class="wx-stit">状态区</div>
                    <details><summary>第一层</summary><details><summary>第二层</summary><details><summary>第三层</summary><details><summary>第四层</summary>末端内容</details></details></details></details>
                  </div></div></statebar>
                </div></div></chatpage>
            """.trimIndent(),
            ParserOptions(messageId = "conversation:message"),
        ).nodes
        val details = nestedDetails(nodes)
        var states by mutableStateOf<Map<String, Boolean>>(emptyMap())
        compose.setContent {
            GemoraTheme {
                Box(Modifier.width(360.dp)) {
                    NativeRichContent(nodes, states, { key, default ->
                        states = states + (key to !(states[key] ?: default))
                    })
                }
            }
        }

        details.forEach { node ->
            compose.onNodeWithTag("fold_header_${node.id}").performClick()
        }
        compose.onNodeWithText("末端内容").assertIsDisplayed()
        compose.onNodeWithText("正文气泡").assertExists()
        compose.onNodeWithText("测试群（2）").assertExists()
    }

    @Test
    fun sameTitleCardsUseIndependentIdsAndStreamingAppendDoesNotResetOpenState() {
        val first = details("c:m:offset-1:root/details[0]", "NPC信息", "one")
        val second = details("c:m:offset-9:root/details[1]", "NPC信息", "two")
        var nodes by mutableStateOf<List<RenderNode>>(listOf(first, second))
        var states by mutableStateOf<Map<String, Boolean>>(emptyMap())
        compose.setContent {
            GemoraTheme {
                NativeRichContent(nodes, states, { id, default ->
                    states = states + (id to !(states[id] ?: default))
                })
            }
        }

        compose.onNodeWithTag("fold_header_${first.id}").performClick()
        compose.onNodeWithTag("fold_content_${first.id}").assertExists()
        compose.onNodeWithTag("fold_content_${second.id}").assertDoesNotExist()

        nodes = listOf(
            first.copy(children = first.children + PlainTextNode("${first.id}:stream", "streamed")),
            second,
        )
        compose.waitForIdle()
        compose.onNodeWithTag("fold_content_${first.id}").assertExists()
    }

    @Test
    fun longStatusValueUsesFullWidthLineBelowTitleAtPhoneWidth() {
        val value = "奶茶店门口张望，穿着藕色开衫与浅灰长裙，手里握着一杯温热的奶茶。"
        val nodes = statusNodes(value)
        val statebar = nodes.filterIsInstance<DetailsNode>().single { "statebar" in it.classNames }
        compose.setContent {
            GemoraTheme {
                Box(Modifier.width(360.dp)) {
                    NativeRichContent(nodes, mapOf(statebar.id to true), { _, _ -> })
                }
            }
        }

        val title = compose.onNodeWithText("当前状态：")
            .fetchSemanticsNode().boundsInRoot
        val body = compose.onNodeWithText(value)
            .fetchSemanticsNode().boundsInRoot
        assertTrue("body must be below title: title=$title body=$body", body.top >= title.bottom - 1f)
        assertTrue("body must keep a readable width: body=$body", body.width > 220f)
    }

    @Test
    fun longStatusValueSurvivesSystemFontScaleAt412Dp() {
        val value = "长记忆字段在系统字号放大后仍然需要自然换行，不能被压缩成单字竖排。"
        val nodes = statusNodes(value)
        val statebar = nodes.filterIsInstance<DetailsNode>().single { "statebar" in it.classNames }
        compose.setContent {
            GemoraTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalDensity provides Density(1f, 1.5f),
                ) {
                    Box(Modifier.width(412.dp)) {
                        NativeRichContent(nodes, mapOf(statebar.id to true), { _, _ -> })
                    }
                }
            }
        }
        compose.onNodeWithText("当前状态：").assertExists()
        compose.onNodeWithText(value).assertExists()
    }

    @Test
    fun fullChatScrollsToTailAnchorAboveComposerAt360Dp() {
        setLongChat(width = 360, fontScale = 1f)
        compose.onNodeWithTag("message_list").performScrollToNode(hasTestTag("chat_end_anchor"))
        compose.onNodeWithText("最后一个尾部状态字段").assertIsDisplayed()
        compose.onNodeWithTag("chat_end_anchor").assertIsDisplayed()
    }

    @Test
    fun fullChatTailRemainsReachableAt412DpWithLargeFont() {
        setLongChat(width = 412, fontScale = 1.5f)
        compose.onNodeWithTag("message_list").performScrollToNode(hasTestTag("chat_end_anchor"))
        compose.onNodeWithText("最后一个尾部状态字段").assertIsDisplayed()
        compose.onNodeWithText("输出达到长度上限，已保留当前内容，可点击重试生成完整回答。").assertIsDisplayed()
    }

    @Test
    fun embeddedWechatHeaderUsesCleanCenteredTitleAndKeepsTimelineRows() {
        val nodes = parseRichText(
            """
                <chatpage><div class="wx-frame">
                  <div class="wx-header"><div class="wx-title">‹</div><div class="wx-title">测试群（12）</div><div>...</div></div>
                  <div class="wx-body"><div class="wx-time">01:23</div><div class="wx-msg wx-left"><div class="wx-bubble">消息</div></div><div class="wx-time">01:24</div></div>
                </div></chatpage>
            """.trimIndent(),
            ParserOptions(messageId = "wechat-header"),
        ).nodes
        compose.setContent {
            GemoraTheme {
                Box(Modifier.width(360.dp)) {
                    NativeRichContent(nodes, emptyMap(), { _, _ -> })
                }
            }
        }

        compose.onNodeWithText("测试群（12）").assertIsDisplayed()
        compose.onNodeWithText("01:23").assertExists()
        compose.onNodeWithText("01:24").assertExists()
        compose.onNodeWithText("‹").assertDoesNotExist()
        compose.onNodeWithText("...").assertDoesNotExist()
    }

    private fun statusNodes(value: String): List<RenderNode> = parseRichText(
        """
            <statebar><div class="wx-box"><div class="wx-sec">
              <div class="wx-stit">📊状态</div>
              <div class="wx-nrow"><strong>当前状态</strong>$value</div>
            </div></div></statebar>
        """.trimIndent(),
        ParserOptions(messageId = "ui-status"),
    ).nodes

    private fun fixture(): Pair<List<RenderNode>, List<String>> {
        val first = "c:m:offset-1:root/details[0]"
        val second = "c:m:offset-2:root/details[0]/details[0]"
        val third = "c:m:offset-3:root/details[0]/details[0]/details[0]"
        val thirdNode = details(third, "third", "third content")
        val secondNode = details(second, "second", "second content", listOf(thirdNode))
        val firstNode = details(first, "first", "first content", listOf(secondNode))
        return listOf(firstNode) to listOf(first, second, third)
    }

    private fun nestedDetails(nodes: List<RenderNode>): List<DetailsNode> = nodes.flatMap { node ->
        when (node) {
            is DetailsNode -> listOf(node) + nestedDetails(node.children)
            is com.workflowai.gemora.core.model.render.ContainerNode -> nestedDetails(node.children)
            is com.workflowai.gemora.core.model.render.ChatBubbleNode -> nestedDetails(node.children)
            is com.workflowai.gemora.core.model.render.CardNode -> nestedDetails(node.children)
            else -> emptyList()
        }
    }

    private fun setLongChat(width: Int, fontScale: Float) {
        val tail = details(
            id = "long:tail",
            title = "任务信息",
            text = "最后一个尾部状态字段",
        ).copy(initiallyExpanded = true)
        val document = RenderDocument(
            nodes = (1..36).map { PlainTextNode("long:$it", "第 $it 段正文，用于验证长消息滚动边界。\n") } + tail,
            isComplete = true,
        )
        val message = ChatUiMessage(
            id = "assistant-long",
            role = MessageRole.ASSISTANT,
            content = document.plainText,
            nodes = document.nodes,
            document = document,
            status = MessageStatus.TRUNCATED,
        )
        compose.setContent {
            GemoraTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalDensity provides Density(1f, fontScale),
                ) {
                    Box(Modifier.width(width.dp).height(700.dp)) {
                        ChatScreen(
                            conversationId = "scroll-test",
                            header = ChatHeaderUi("mora", "测试 Mora", "", "✨", "", emptyList(), ""),
                            messages = listOf(message),
                            history = emptyList(),
                            modelId = "deepseek-chat",
                            memoryEnabled = false,
                            memoryDepth = 6,
                            streamingEnabled = true,
                            onStreamingToggled = {},
                            isGenerating = false,
                            onSend = { true },
                            onStop = {},
                            onBack = {},
                            onEditMora = {},
                            onNewConversation = {},
                            onOpenModelParameters = {},
                            onOpenHistory = {},
                            onDeleteConversation = {},
                            onSelectModel = {},
                            onMemoryChanged = { _, _ -> },
                            onCopyMessage = {},
                            onRememberMessage = {},
                            onRetryMessage = {},
                            onEditUserMessage = { _, _ -> true },
                            onPreviousVersion = {},
                            onNextVersion = {},
                            foldStates = emptyMap(),
                            onFoldToggle = { _, _ -> },
                        )
                    }
                }
            }
        }
    }

    private fun details(
        id: String,
        title: String,
        text: String,
        nested: List<RenderNode> = emptyList(),
    ) = DetailsNode(
        id = id,
        classNames = emptySet(),
        summary = SummaryNode("$id:summary", listOf(PlainTextNode("$id:title", title))),
        children = listOf(PlainTextNode("$id:text", text)) + nested,
    )
}

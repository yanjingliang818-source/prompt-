package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.OpeningStatusNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.SummaryNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningStatusNormalizerTest {

    private val normalizer = OpeningStatusNormalizer()

    @Test
    fun `Test 1 - opening scene details plus info block deduplicates fields`() {
        // Simulate parsed nodes: a scene details card followed by structured info text
        val sceneDetails = DetailsNode(
            id = "m:offset-0:root/details[0]",
            classNames = setOf("scene"),
            summary = SummaryNode("s", listOf(PlainTextNode("st", "📊当前情况"))),
            children = listOf(
                PlainTextNode("t1", "2025年7月14日・星期一・下午三点半・天气晴朗，微风"),
            ),
            theme = DetailsTheme.SCENE,
        )
        // Followed by structured info as plain text (from <info> block)
        val infoText = PlainTextNode("t2", "时间：2025年7月14日 星期一 15:30\n地点：中国 浙江省 杭州市 西湖区老街区 公寓一楼门口\n周围：梧桐树、旧自行车、小卖部、光影")

        val nodes = listOf(sceneDetails, infoText)
        val (statusNode, remaining) = normalizer.normalize(nodes)

        assertNotNull("Should produce an opening status node", statusNode)
        // Time should be deduplicated — structured time wins
        assertNotNull("Should have time", statusNode!!.time)
        assertNotNull("Should have location", statusNode.location)
        assertNotNull("Should have environment", statusNode.environment)

        // The scene details should be consumed (not in remaining)
        assertTrue("Scene details should be consumed", remaining.isEmpty() || remaining.none { it.id == sceneDetails.id })

        // Verify no raw tags in output
        val fullText = "${statusNode.plainText()} ${remaining.joinToString("") { it.plainText() }}"
        assertTrue("No raw tags in output", "<details" !in fullText && "<summary" !in fullText)
    }

    @Test
    fun `Test 2 - details summary with scene emoji is recognized`() {
        val sceneDetails = DetailsNode(
            id = "m:offset-0:root/details[0]",
            classNames = emptySet(),
            summary = SummaryNode("s", listOf(PlainTextNode("st", "🌍场景信息"))),
            children = listOf(
                PlainTextNode("t1", "时间：2025年7月14日 星期一 15:30"),
                PlainTextNode("t2", "地点：中国 浙江省 杭州市"),
                PlainTextNode("t3", "天气：晴朗，微风"),
            ),
            theme = DetailsTheme.DEFAULT,
        )

        val (statusNode, _) = normalizer.normalize(listOf(sceneDetails))
        assertNotNull("Should recognize scene details by summary", statusNode)
        assertEquals("2025年7月14日 星期一 15:30", statusNode!!.time)
        assertEquals("中国 浙江省 杭州市", statusNode.location)
        assertEquals("晴朗，微风", statusNode.weather)
    }

    @Test
    fun `Test 3 - no opening status when content starts with story text`() {
        val storyText = PlainTextNode("t1", "这是一个普通的下午，阳光透过窗户洒在桌面上。")
        val (statusNode, remaining) = normalizer.normalize(listOf(storyText))
        assertNull("Should not produce status node for plain story", statusNode)
        assertEquals(1, remaining.size)
    }

    @Test
    fun `streaming summary immediately becomes stable opening panel before fields arrive`() {
        val partial = DetailsNode(
            id = "partial-current-situation",
            classNames = emptySet(),
            summary = SummaryNode("summary", listOf(PlainTextNode("title", "📊 当前情况"))),
            children = emptyList(),
            theme = DetailsTheme.DEFAULT,
        )

        val (statusNode, remaining) = normalizer.normalize(listOf(partial))

        assertNotNull(statusNode)
        assertEquals("📊 当前情况", statusNode!!.title)
        assertTrue(remaining.isEmpty())
    }

    @Test
    fun `markdown summary plus situation container becomes one opening panel`() {
        val title = PlainTextNode("summary-prefix", "**Summary:** 当前情况")
        val panel = ContainerNode(
            id = "situation",
            classNames = setOf("situation-panel"),
            children = listOf(PlainTextNode("fields", "时间：清晨\n地点：阁楼")),
        )

        val (statusNode, remaining) = normalizer.normalize(listOf(title, panel, PlainTextNode("body", "正文")))

        assertEquals("清晨", statusNode?.time)
        assertEquals("阁楼", statusNode?.location)
        assertEquals("正文", remaining.single().plainText())
    }

    @Test
    fun `Test 4 - structured fields take priority over details plain text`() {
        val sceneDetails = DetailsNode(
            id = "m:offset-0:root/details[0]",
            classNames = setOf("scene"),
            summary = SummaryNode("s", listOf(PlainTextNode("st", "📊当前情况"))),
            children = listOf(
                PlainTextNode("t1", "下午三点半・天气晴朗"),
            ),
            theme = DetailsTheme.SCENE,
        )
        // Structured time should take priority
        val infoText = PlainTextNode("t2", "时间：15:30\n地点：杭州市")

        val (statusNode, _) = normalizer.normalize(listOf(sceneDetails, infoText))
        assertNotNull(statusNode)
        // Structured time from info block should win
        assertEquals("15:30", statusNode!!.time)
        assertEquals("杭州市", statusNode.location)
    }

    @Test
    fun duplicateSceneCardIsRemovedAfterOpeningMetadataWasNormalized() {
        val opening = PlainTextNode("opening", "天气：晴朗\n时间：20:18\n地点：美少女天团微信群")
        val duplicate = DetailsNode(
            id = "duplicate-scene",
            classNames = setOf("scene"),
            summary = SummaryNode("summary", listOf(PlainTextNode("title", "当前情况"))),
            children = listOf(PlainTextNode("fields", "天气：晴朗\n时间：20:18\n地点：美少女天团微信群")),
            theme = DetailsTheme.SCENE,
        )
        val (status, remaining) = normalizer.normalize(listOf(opening, duplicate, PlainTextNode("body", "正文")))
        assertNotNull(status)
        assertTrue(remaining.none { it.id == duplicate.id })
        assertTrue(remaining.joinToString("") { it.plainText() }.contains("正文"))
    }
}

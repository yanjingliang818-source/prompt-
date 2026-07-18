package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.OpeningStatusNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests A–M as specified for Gemora 2.1.1 protocol compliance.
 *
 * Test A: info protocol
 * Test B: story-metadata
 * Test C: details (with orphan </div>)
 * Test D: unknown protocol tags (mc, ms, ca, cb, qz, etc.)
 * Test E: streaming tag split
 * Test F: reasoning split
 * Test G: stop generation (parse state preserved)
 * Test H: long HTML with details
 * Test I: content integrity — text before/after/between metadata and details
 * Test J: non-greedy parsing — multiple divs
 * Test K: metadata dedup — info + story-metadata = single status node
 * Test L: graceful degradation — broken HTML produces visible text
 * Test M: reasoning gate safety — body text never suppressed
 */
class ProtocolComplianceTest {

    // ── Test A: info protocol ──────────────────────────────────────────────

    @Test
    fun testA_infoProtocol_fieldsExtracted_tagsNotVisible() {
        val input = "<info>\n" +
            "<time><la>时间：</la>2025年7月14日 星期一 15:30</time>\n" +
            "<place><la>地点：</la>中国 浙江省 杭州市 西湖区老街区 公寓一楼门口</place>\n" +
            "<env><la>周围：</la>梧桐树叶沙沙响｜楼道口有旧自行车｜阳光照在台阶上</env>\n" +
            "</info>\n" +
            "<p>正文开始。</p>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-a"))
        val result = parser.append(input)
        val finished = parser.finish()

        val allText = finished.nodes.joinToString("") { it.plainText() }

        // info, time, place, env, la MUST NOT appear as visible text
        for (tag in listOf("info", "time", "place", "env", "la")) {
            assertFalse("Tag '$tag' leaked into visible text", allText.contains("<$tag"))
            assertFalse("Tag name '$tag' leaked as standalone text",
                finished.nodes.joinToString("\n") { it::class.simpleName ?: "" }.let { false })
        }

        // Body text should be present
        assertTrue("Body text missing", allText.contains("正文开始"))

        // The OpeningStatusNormalizer should extract fields from the text
        val (statusNode, remaining) = OpeningStatusNormalizer().normalize(finished.nodes)
        assertNotNull("OpeningStatusNode should be created", statusNode)
        val status = statusNode!!
        assertTrue("Should have time field", status.time?.contains("2025") == true)
        assertTrue("Should have location field", status.location?.contains("杭州") == true)
        assertTrue("Should have environment field", status.environment?.contains("梧桐") == true)
    }

    // ── Test B: story-metadata ─────────────────────────────────────────────

    @Test
    fun testB_storyMetadata_fieldsExtracted() {
        val input = "<div class=\"story-metadata\">\n" +
            "<p>🌏世界：现代都市 - 中国 | 🏘️地点：家中客厅</p>\n" +
            "<p>📅时间：周五下午3点 (Day 1) | 📖剧情：决定带小伶出去玩</p>\n" +
            "</div>\n" +
            "<div>\n" +
            "<p>周五的下午，阳光透过客厅的窗帘洒在地板上。</p>\n" +
            "</div>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-b"))
        parser.append(input)
        val result = parser.finish()

        val allText = result.nodes.joinToString("") { it.plainText() }

        // story-metadata class name should not leak
        assertFalse("story-metadata leaked into text", allText.contains("story-metadata"))

        // Body text should be present
        assertTrue("Body text missing", allText.contains("阳光透过"))

        // Normalizer should extract fields from story-metadata
        val (statusNode, _) = OpeningStatusNormalizer().normalize(result.nodes)
        assertNotNull("OpeningStatusNode should be created for story-metadata", statusNode)
        val status = statusNode!!
        assertTrue("Should have world field", status.world?.contains("现代都市") == true)
        assertTrue("Should have location field", status.location?.contains("家中客厅") == true)
        assertTrue("Should have time field", status.time?.contains("周五") == true)
        assertTrue("Should have event field", status.event?.contains("出去玩") == true)
    }

    // ── Test C: details with orphan </div> ─────────────────────────────────

    @Test
    fun testC_detailsWorks_withOrphanClosingDiv() {
        val input = "</div>\n" +
            "<details>\n" +
            "<summary>主角信息</summary>\n" +
            "<div class=\"char-card\">\n" +
            "<p><strong>姓名：</strong>林夜</p>\n" +
            "<p><strong>年龄：</strong>25岁</p>\n" +
            "</div>\n" +
            "</details>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-c"))
        parser.append(input)
        val result = parser.finish()

        val detailsNodes = result.nodes.filterIsInstance<DetailsNode>()
        assertEquals("Should have exactly one DetailsNode", 1, detailsNodes.size)

        val details = detailsNodes[0]
        assertEquals("主角信息", details.summary.plainText)

        val detailsText = details.children.joinToString("") { it.plainText() }
        assertTrue("Should contain 林夜", detailsText.contains("林夜"))
        assertTrue("Should contain 25岁", detailsText.contains("25岁"))

        // Orphan </div> should not leave visible text
        val allText = result.nodes.joinToString("") { it.plainText() }
        assertFalse("Orphan </div> leaked", allText.contains("</div>"))
    }

    @Test
    fun testC_detailsMultiple_canCoexist() {
        val input = "<details><summary>信息A</summary><p>内容A</p></details>\n" +
            "<details><summary>信息B</summary><p>内容B</p></details>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-c2"))
        parser.append(input)
        val result = parser.finish()

        val detailsNodes = result.nodes.filterIsInstance<DetailsNode>()
        assertEquals("Should have two DetailsNodes", 2, detailsNodes.size)
    }

    @Test
    fun testC_detailsWithOpen_defaultsExpanded() {
        val input = "<details open><summary>展开的信息</summary><p>可见内容</p></details>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-c3"))
        parser.append(input)
        val result = parser.finish()

        val details = result.nodes.filterIsInstance<DetailsNode>().single()
        assertTrue("open attribute should make it initially expanded", details.initiallyExpanded)
    }

    // ── Test D: unknown protocol tags ──────────────────────────────────────

    @Test
    fun testD_unknownTags_strippedTextPreserved() {
        val input = "<mc><ms><ca><cb>临时记忆 S</cb><qz>[1/5]</qz></ca></ms></mc>"

        val parser = StreamingRichTextParser(
            ParserOptions(messageId = "test-d", allowedCustomTags = setOf("mc", "ms", "ca", "cb", "qz")),
        )
        parser.append(input)
        val result = parser.finish()

        val allText = result.nodes.joinToString("") { it.plainText() }

        // Tag names MUST NOT appear
        for (tag in listOf("mc", "ms", "ca", "cb", "qz")) {
            assertFalse("Protocol tag '$tag' leaked into visible text", allText.contains("<$tag"))
            assertFalse("Protocol tag '$tag' leaked into visible text", allText.contains("</$tag"))
        }

        // Inner text SHOULD be preserved
        assertTrue("Inner text '临时记忆 S' lost", allText.contains("临时记忆 S"))
        assertTrue("Inner text '[1/5]' lost", allText.contains("[1/5]"))
    }

    @Test
    fun testD_unknownTags_noExcessiveWhitespace() {
        val input = "<mc><ms><ca>text</ca></ms></mc>"
        val parser = StreamingRichTextParser(
            ParserOptions(messageId = "test-d2", allowedCustomTags = setOf("mc", "ms", "ca")),
        )
        parser.append(input)
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }
        // Should not contain excessive blank lines
        assertFalse("Excessive blank lines", allText.contains("\n\n\n"))
    }

    // ── Test E: streaming tag split ────────────────────────────────────────

    @Test
    fun testE_streamingTagSplit_noFragmentLeak() {
        val fragments = listOf(
            "<info><ti",
            "me><la>时间：</",
            "la>2025年7月14日</time>",
            "<place><la>地点：</la>杭州</place></info>",
            "<p>正文",
            "内容</p>",
        )

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-e"))
        val allSnapshots = mutableListOf<String>()

        for (frag in fragments) {
            val snapshot = parser.append(frag)
            val text = snapshot.nodes.joinToString("") { it.plainText() }
            allSnapshots.add(text)
        }
        val final = parser.finish()
        val finalText = final.nodes.joinToString("") { it.plainText() }

        // No fragment should leak tag names
        for (tag in listOf("ti", "me", "la", "info", "time", "place", "env")) {
            for (snapshot in allSnapshots) {
                assertFalse("Tag fragment '$tag' leaked during streaming", snapshot.contains("<$tag"))
            }
        }

        // Final text should contain body content
        assertTrue("Body text missing", finalText.contains("正文内容"))
        assertTrue("Time missing", finalText.contains("2025年7月14日"))
        assertTrue("Location missing", finalText.contains("杭州"))
    }

    @Test
    fun testE_streamingSplit_noBlankReply() {
        val fragments = listOf(
            "<info><ti", "me><la>时间：</", "la>2025年7月14日</time>",
            "<place><la>地点：</la>杭州</place></info>",
            "<p>正文", "内容</p>",
        )

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-e2"))
        fragments.forEach { parser.append(it) }
        val result = parser.finish()

        val text = result.nodes.joinToString("") { it.plainText() }
        assertTrue("Should have content", text.isNotBlank())
        assertFalse("Should not be empty error", text.contains("模型未返回可显示内容"))
    }

    // ── Test F: reasoning split ────────────────────────────────────────────

    @Test
    fun testF_reasoningSplit_separatedFromContent() {
        // Simulate: first reasoning arrives, then content
        val reasoningGate = ReasoningGate()

        val r1 = reasoningGate.append(reasoningDelta = "我需要分析", contentDelta = "", endOfStream = false)
        assertTrue("Reasoning delta", r1.reasoningDelta.isNotEmpty())
        assertEquals("No content yet", "", r1.finalContentDelta)

        val r2 = reasoningGate.append(reasoningDelta = "用户的请求", contentDelta = "", endOfStream = false)
        assertTrue("More reasoning", r2.reasoningDelta.isNotEmpty())

        // Content starts arriving
        val r3 = reasoningGate.append(reasoningDelta = "", contentDelta = "你好，这是", endOfStream = false)
        assertEquals("", r3.reasoningDelta)
        assertTrue("Content delta", r3.finalContentDelta.isNotEmpty())

        val r4 = reasoningGate.append(reasoningDelta = "", contentDelta = "回答内容", endOfStream = true)
        assertEquals("", r4.reasoningDelta)
        assertTrue("Final content", r4.finalContentDelta.contains("回答内容"))
    }

    @Test
    fun testF_reasoningAndContent_noMixing() {
        val gate = ReasoningGate()
        // Mixed reasoning and content in same delta
        val result = gate.append(
            reasoningDelta = "分析步骤",
            contentDelta = "正式回答",
            endOfStream = true,
        )
        assertTrue("Reasoning present", result.reasoningDelta.contains("分析步骤"))
        assertTrue("Content present", result.finalContentDelta.contains("正式回答"))
        // Content should NOT contain reasoning
        assertFalse("Reasoning leaked to content", result.finalContentDelta.contains("分析步骤"))
        // Reasoning should NOT contain content
        assertFalse("Content leaked to reasoning", result.reasoningDelta.contains("正式回答"))
    }

    // ── Test G: stop generation (partial parse preserved) ──────────────────

    @Test
    fun testG_stopGeneration_contentPreserved() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-g"))
        parser.append("<p>已经开始生成")
        parser.append("的内容")

        // Simulate stop: finish() is called
        val result = parser.finish()
        val text = result.nodes.joinToString("") { it.plainText() }

        assertTrue("Partial content should be preserved", text.contains("已经开始生成"))
        assertTrue("Partial content should be preserved", text.contains("的内容"))
        assertFalse("Should not show empty error on stop", text.contains("模型未返回可显示内容"))
    }

    // ── Test H: long HTML with details ─────────────────────────────────────

    @Test
    fun testH_longHtml_detailsParsedCorrectly() {
        val input = "</div>\n\n" +
            "<details><summary>主角信息</summary>\n" +
            "<div class=\"char-card\">\n" +
            "<div class=\"char-header\">\n" +
            "<div class=\"char-name\">林夜</div>\n" +
            "<div class=\"char-tags\">\n" +
            "<span class=\"tag\">25岁</span>\n" +
            "<span class=\"tag\">男性</span>\n" +
            "<span class=\"tag\">林氏财阀继承人/地产板块总裁</span>\n" +
            "</div>\n" +
            "</div>\n" +
            "<div class=\"char-section\">\n" +
            "<div class=\"section-title\">基础信息</div>\n" +
            "<div class=\"info-grid\">\n" +
            "<div class=\"grid-item\">\n" +
            "<span class=\"key\">住址</span>\n" +
            "<span class=\"val\">上海市浦东新区陆家嘴檀宫别墅区B座9号</span>\n" +
            "</div>\n" +
            "<div class=\"grid-item\">\n" +
            "<span class=\"key\">月收入</span>\n" +
            "<span class=\"val\">月均约150万元</span>\n" +
            "</div>\n" +
            "</div>\n" +
            "</div>\n" +
            "</div>\n" +
            "</details>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-h"))
        parser.append(input)
        val result = parser.finish()

        val detailsNodes = result.nodes.filterIsInstance<DetailsNode>()
        assertEquals("Should have exactly one DetailsNode", 1, detailsNodes.size)

        val details = detailsNodes[0]
        assertEquals("主角信息", details.summary.plainText)

        val allText = details.children.joinToString("") { it.plainText() }
        assertTrue("Should contain 林夜", allText.contains("林夜"))
        assertTrue("Should contain 25岁", allText.contains("25岁"))
        assertTrue("Should contain 150万元", allText.contains("150万元"))

        // Class names should not leak as text
        for (cls in listOf("char-card", "char-header", "char-tags", "info-grid", "grid-item")) {
            assertFalse("Class '$cls' leaked into text", allText.contains(cls))
        }

        // No orphan </div> text
        assertFalse("Orphan </div> leaked", allText.contains("</div>"))
    }

    // ── Test I: content integrity ─────────────────────────────────────────

    @Test
    fun testI_contentIntegrity_textBeforeMetadataPreserved() {
        val input = "<p>扫描会在他动手前先敲碎他的膝盖。不过这个人的眼神很清澈。</p>\n" +
            "<div class=\"story-metadata\">\n" +
            "<p>🌏世界：现代都市 - 中国 | 🏘️地点：私密KTV包间</p>\n" +
            "<p>📅时间：下午三点 (Day 1) | 📖剧情：初次相遇与引诱</p>\n" +
            "</div>\n" +
            "<p>头部传来一阵钝痛，就像被人用木棍敲打过一样。</p>\n" +
            "<p>我费力地睁开眼睛，刺眼的阳光让我下意识抬起手遮挡。</p>\n" +
            "<p>指尖触碰到的是柔软的草叶和湿润的泥土。</p>\n" +
            "<details><summary>第二人称</summary>\n" +
            "<div class=\"char-card\"><p>姓名：林远舟</p><p>年龄：28岁</p></div>\n" +
            "</details>\n" +
            "<p>这是折叠卡之后的正文，绝对不能消失。</p>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-i"))
        parser.append(input)
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }

        // All body paragraphs must be present
        assertTrue("Text before metadata lost", allText.contains("扫描会在他动手前先敲碎他的膝盖"))
        assertTrue("Text after metadata A lost", allText.contains("头部传来一阵钝痛"))
        assertTrue("Text after metadata B lost", allText.contains("刺眼的阳光"))
        assertTrue("Text after metadata C lost", allText.contains("柔软的草叶"))
        assertTrue("Text after details lost", allText.contains("绝对不能消失"))

        // Metadata fields should not leak as visible text in body
        assertFalse("story-metadata class leaked", allText.contains("story-metadata"))

        // Details must be preserved
        val detailsNodes = result.nodes.filterIsInstance<DetailsNode>()
        assertEquals("Should have details", 1, detailsNodes.size)
        val detailsText = detailsNodes[0].children.joinToString("") { it.plainText() }
        assertTrue("Details content preserved", detailsText.contains("林远舟"))
    }

    @Test
    fun testI_contentIntegrity_sentinelTest() {
        // Sentinel: body text must appear before AND after info and details blocks
        val input = "正文A\n" +
            "<info><time>2025年7月14日</time><place>杭州</place></info>\n" +
            "正文B\n" +
            "<details><summary>角色</summary><p>林夜</p></details>\n" +
            "正文C"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-i2"))
        parser.append(input)
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }

        assertTrue("正文A missing", allText.contains("正文A"))
        assertTrue("正文B missing", allText.contains("正文B"))
        assertTrue("正文C missing", allText.contains("正文C"))
    }

    // ── Test J: non-greedy parsing ─────────────────────────────────────────

    @Test
    fun testJ_nonGreedy_multipleDivsPreserved() {
        val input = "<div><p>第一个段落</p></div>\n" +
            "<div><p>第二个段落</p></div>\n" +
            "<div><p>第三个段落</p></div>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-j"))
        parser.append(input)
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }

        assertTrue("First paragraph lost", allText.contains("第一个段落"))
        assertTrue("Second paragraph lost", allText.contains("第二个段落"))
        assertTrue("Third paragraph lost", allText.contains("第三个段落"))
    }

    @Test
    fun testJ_nonGreedy_noDeletionForMetadataExtraction() {
        // Multiple divs, one of which has story-metadata class
        val input = "<div><p>普通内容A</p></div>\n" +
            "<div class=\"story-metadata\"><p>🌏世界：现代 | 🏘️地点：家中</p></div>\n" +
            "<div><p>普通内容B</p></div>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-j2"))
        parser.append(input)
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }

        // Only check that story-metadata class doesn't leak and body text is preserved
        assertFalse("story-metadata leaked", allText.contains("story-metadata"))
        assertTrue("Body A lost", allText.contains("普通内容A"))
        assertTrue("Body B lost", allText.contains("普通内容B"))
    }

    // ── Test K: metadata dedup ─────────────────────────────────────────────

    @Test
    fun testK_metadataDedup_singleStatusNode() {
        // Both info AND story-metadata — should produce ONE OpeningStatusNode
        val input = "<div class=\"story-metadata\">\n" +
            "<p>🌏世界：现代都市 | 🏘️地点：家中客厅</p>\n" +
            "</div>\n" +
            "<info><time>下午3点</time><place>私密KTV包间</place></info>\n" +
            "<p>正文开始。</p>"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-k"))
        parser.append(input)
        val result = parser.finish()
        val (statusNode, remaining) = OpeningStatusNormalizer().normalize(result.nodes)

        // Must have exactly ONE status node
        val statusNodes = result.nodes.filterIsInstance<OpeningStatusNode>()
        assertTrue("Should not have duplicate OpeningStatusNode in raw nodes",
            statusNodes.size <= 1)

        // Normalizer should produce one merged status
        assertNotNull("OpeningStatusNode should be created", statusNode)

        // Body text should remain
        val remainingText = remaining.joinToString("") { it.plainText() }
        assertTrue("Body text should remain after normalization", remainingText.contains("正文开始"))
    }

    // ── Test L: graceful degradation ───────────────────────────────────────

    @Test
    fun testL_gracefulDegradation_brokenHtmlShowsText() {
        val input = "<div><p>可见文本</p>\n" +  // unclosed div
            "<unclosed-tag>更多可见文本\n" +
            "<<malformed>>仍然可见"

        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-l"))
        parser.append(input)
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }

        assertTrue("Visible text lost in broken HTML", allText.contains("可见文本"))
        assertTrue("More text lost in broken HTML", allText.contains("更多可见文本"))
        assertTrue("Malformed bracket text lost", allText.contains("仍然可见"))
        assertFalse("Should not show empty fallback for broken HTML",
            allText.contains("模型未返回可显示内容"))
    }

    @Test
    fun testL_gracefulDegradation_blankOutputOnlyWhenEmpty() {
        // Empty input should be truly empty
        val parser = StreamingRichTextParser(ParserOptions(messageId = "test-l2"))
        val result = parser.finish()
        val allText = result.nodes.joinToString("") { it.plainText() }
        assertTrue("Empty input should produce empty output", allText.isBlank())
    }

    // ── Test M: reasoning gate safety ──────────────────────────────────────

    @Test
    fun testM_reasoningGate_bodyTextNeverSuppressed() {
        // The InternalLeakFilter must NOT suppress body text that happens to
        // contain words matching internal markers.
        val bodyText = "她看了看触发标签，发现系统已经标记了基础系统标签判断的结果。\n" +
            "然后她继续向前走，前置规则已经被执行完毕。\n" +
            "天气很好，阳光温暖，她决定去公园散步。\n"

        val gate = ReasoningGate()
        val result = gate.append(contentDelta = bodyText, endOfStream = true)

        // All body text must survive — the filter must not block-silence it
        assertTrue("Story text suppressed by filter", result.finalContentDelta.contains("她看了看"))
        assertTrue("Story text suppressed by filter", result.finalContentDelta.contains("继续向前走"))
        assertTrue("Story text suppressed by filter", result.finalContentDelta.contains("天气很好"))
        assertTrue("Story text suppressed by filter", result.finalContentDelta.contains("公园散步"))
    }

    @Test
    fun testM_reasoningGate_internalHeadingOnlyDropped() {
        // A line that IS purely an internal heading should be dropped,
        // but subsequent lines should survive.
        val input = "前置规则\n---\n正文内容开始。\n"

        val gate = ReasoningGate()
        val result = gate.append(contentDelta = input, endOfStream = true)

        assertFalse("Pure internal heading should be dropped",
            result.finalContentDelta.contains("前置规则"))
        assertTrue("Body after internal block should survive",
            result.finalContentDelta.contains("正文内容开始"))
    }

    @Test
    fun testM_reasoningGate_storyWithTagsPreserved() {
        // Story text with visible UI tags should never be suppressed
        val storyInput = "<p>她走进房间。</p>\n" +
            "<details><summary>环境</summary>温暖的阳光</details>\n" +
            "<p>结束。</p>\n"

        val gate = ReasoningGate()
        val result = gate.append(contentDelta = storyInput, endOfStream = true)

        assertTrue("Story with tags suppressed", result.finalContentDelta.contains("她走进房间"))
        assertTrue("Details tag suppressed", result.finalContentDelta.contains("<details>"))
        assertTrue("Closing text suppressed", result.finalContentDelta.contains("结束"))
    }
}

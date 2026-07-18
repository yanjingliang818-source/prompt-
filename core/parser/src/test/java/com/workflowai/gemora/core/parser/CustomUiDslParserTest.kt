package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomUiDslParserTest {

    @Test
    fun `Test 1 - user profile tags map to correct node types`() {
        val source = """
            <ua>
              <qb a>
                <qf a>👁️ 第二人称</qf>
                <qc>
                  <qd>李述</qd>
                  <qe c>♂</qe>
                  <qe2>29岁</qe2>
                </qc>
                <qg>
                  <qh d data-label="身份">老旧小区房东・自由职业设计师</qh>
                  <qh e data-label="住所">公寓一楼・2室一厅・独立厨卫</qh>
                </qg>
              </qb>
            </ua>
        """.trimIndent()

        val result = parseRichText(source, ParserOptions(messageId = "test"))
        val nodes = result.nodes

        val ua = nodes.filterIsInstance<UserProfileRootNode>().firstOrNull()
        assertNotNull("Should have UserProfileRootNode", ua)

        val qb = ua!!.children.filterIsInstance<UserProfileCardNode>().firstOrNull()
        assertNotNull("Should have UserProfileCardNode", qb)

        val qf = qb!!.children.filterIsInstance<ViewpointHeaderNode>().firstOrNull()
        assertNotNull("Should have ViewpointHeaderNode", qf)

        val qc = qb.children.filterIsInstance<IdentitySummaryNode>().firstOrNull()
        assertNotNull("Should have IdentitySummaryNode", qc)

        val qd = qc!!.children.filterIsInstance<ProfileNameNode>().firstOrNull()
        assertNotNull("Should have ProfileNameNode", qd)
        assertEquals("李述", qd!!.text)

        val qe = qc.children.filterIsInstance<GenderNode>().firstOrNull()
        assertNotNull("Should have GenderNode", qe)
        assertEquals("♂", qe!!.text)

        val qe2 = qc.children.filterIsInstance<AgeNode>().firstOrNull()
        assertNotNull("Should have AgeNode", qe2)
        assertEquals("29岁", qe2!!.text)

        val qg = qb.children.filterIsInstance<ProfileFieldGroupNode>().firstOrNull()
        assertNotNull("Should have ProfileFieldGroupNode", qg)

        val qhNodes = qg!!.children.filterIsInstance<LabeledFieldNode>()
        assertEquals("Should have 2 labeled fields", 2, qhNodes.size)
        assertEquals("身份", qhNodes[0].label)
        assertEquals("住所", qhNodes[1].label)
    }

    @Test
    fun `Test 2 - unknown custom tags become GenericCustomContainer (not bare text)`() {
        val source = "<unknown-tag>important content here</unknown-tag>"

        val result = parseRichText(
            source,
            ParserOptions(messageId = "test", allowedCustomTags = setOf("unknown-tag")),
        )
        val nodes = result.nodes

        val generic = nodes.filterIsInstance<GenericCustomContainerNode>().firstOrNull()
        assertNotNull("Unknown tag should become GenericCustomContainerNode", generic)

        val text = generic!!.children.joinToString("") { it.plainText() }
        assertTrue("Content should be preserved inside container", text.contains("important content here"))

        // Verify no bare text in root
        val bareTexts = nodes.filterIsInstance<PlainTextNode>()
        assertFalse("Should not have bare text at root for unknown custom tag",
            bareTexts.any { it.text.contains("important content here") })
    }

    @Test
    fun `Test 3 - custom DSL inside details works`() {
        val source = """
            <details>
              <summary>主角信息</summary>
              <ua>
                <qb a>
                  <qd>张三</qd>
                </qb>
              </ua>
              <details>
                <summary>外貌特征</summary>
                身高180cm
              </details>
            </details>
        """.trimIndent()

        val result = parseRichText(source, ParserOptions(messageId = "test"))
        val details = result.nodes.filterIsInstance<DetailsNode>().firstOrNull()
        assertNotNull("Should have outer details", details)

        val innerUa = details!!.children.filterIsInstance<UserProfileRootNode>().firstOrNull()
        assertNotNull("Should have ua inside details", innerUa)

        val innerDetails = details.children.filterIsInstance<DetailsNode>().firstOrNull()
        assertNotNull("Should have nested details", innerDetails)
        assertEquals("外貌特征", innerDetails!!.summary.plainText)
    }

    @Test
    fun `Test 4 - tags like ap-info and rm-item are recognized`() {
        val source = """
            <ap-info>
              <qn2>公寓信息</qn2>
              <rm-item>卧室：15㎡</rm-item>
              <rm-item>厨房：8㎡</rm-item>
            </ap-info>
        """.trimIndent()

        val result = parseRichText(source, ParserOptions(messageId = "test"))
        val apInfo = result.nodes.filterIsInstance<ApartmentInfoCardNode>().firstOrNull()
        assertNotNull("Should have ApartmentInfoCardNode", apInfo)

        val title = apInfo!!.children.filterIsInstance<SectionTitleNode>().firstOrNull()
        assertNotNull("Should have SectionTitleNode", title)
        assertEquals("公寓信息", title!!.text)

        val rooms = apInfo.children.filterIsInstance<RoomInfoItemNode>()
        assertEquals("Should have 2 room items", 2, rooms.size)
    }

    @Test
    fun `Test 5 - font color and wechat chat still work alongside custom DSL`() {
        val source = """
            <font color="#FF1493">「你好！」</font>
            <ua><qb><qd>张三</qd></qb></ua>
            <wechat-chat>
              <chat-message speaker="李四">在吗？</chat-message>
            </wechat-chat>
        """.trimIndent()

        val result = parseRichText(source, ParserOptions(messageId = "test"))

        val colored = result.nodes.filterIsInstance<ColoredTextNode>().firstOrNull()
        assertNotNull("Font color should still work", colored)

        val ua = result.nodes.filterIsInstance<UserProfileRootNode>().firstOrNull()
        assertNotNull("Custom DSL should still work", ua)

        val wechat = result.nodes.filterIsInstance<ContainerNode>()
            .firstOrNull { "wechat-chat" in it.classNames }
        assertNotNull("WeChat chat should still work", wechat)
    }
}

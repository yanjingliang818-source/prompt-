package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class StreamingRichTextParserIncrementalTest {
    @Test
    fun incompleteSyntaxReusesPreviouslyFrozenTree() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "cached"))

        val visible = parser.append("hello")
        val pending = parser.append("<fo")

        assertSame(visible.nodes, pending.nodes)
        assertSame(visible.nodes.single(), pending.nodes.single())
        assertEquals(true, pending.hasPendingSyntax)
    }

    @Test
    fun appendingInsideOpenDetailsOnlyRefreezesChangedBranch() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "branches"))
        parser.append("<details><summary>first</summary>stable</details>")
        val before = parser.append("<details><summary>second</summary>stream")
        val beforeDetails = before.nodes.filterIsInstance<DetailsNode>()

        val after = parser.append("ing")
        val afterDetails = after.nodes.filterIsInstance<DetailsNode>()

        assertSame(beforeDetails[0], afterDetails[0])
        assertNotSame(beforeDetails[1], afterDetails[1])
        assertEquals("streaming", afterDetails[1].children.single().plainText())
    }

    @Test
    fun detailsKeysStayStableAcrossStreamingAndDuplicateTitlesRemainIndependent() {
        val parser = StreamingRichTextParser(
            ParserOptions(messageId = "conversation-a:message-a"),
        )
        val first = parser.append("<details><summary>状态</summary>one</details><details><summary>状态</summary>")
        val firstKeys = first.nodes.filterIsInstance<DetailsNode>().map(DetailsNode::id)
        val second = parser.append("two</details>tail")
        val secondKeys = second.nodes.filterIsInstance<DetailsNode>().map(DetailsNode::id)

        assertEquals(firstKeys, secondKeys)
        assertEquals(2, secondKeys.distinct().size)
        assertEquals(true, secondKeys[0].startsWith("conversation-a:message-a:offset-0:root/details[0]"))
        assertEquals(true, secondKeys[1].contains(":root/details[1]"))
    }
}

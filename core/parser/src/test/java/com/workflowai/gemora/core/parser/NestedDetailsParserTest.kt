package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NestedDetailsParserTest {
    @Test
    fun threeNestedLevelsRemainARecursiveTreeAcrossStreamingChunks() {
        val source = """
            <details><summary>first</summary>
              <div class="panel">one
                <details><summary>second</summary>two
                  <details><summary>third</summary>three</details>
                </details>
              </div>
            </details>
        """.trimIndent()
        val parser = StreamingRichTextParser(ParserOptions(messageId = "c:m"))
        source.chunked(5).forEach(parser::append)
        val first = parser.finish().nodes.single() as DetailsNode
        val container = first.children.filterIsInstance<ContainerNode>().single()
        val second = container.children.filterIsInstance<DetailsNode>().single()
        val third = second.children.filterIsInstance<DetailsNode>().single()

        assertEquals("first", first.summary.plainText)
        assertEquals("second", second.summary.plainText)
        assertEquals("third", third.summary.plainText)
        assertTrue(first.id.contains(":offset-${source.indexOf("<details>")}:"))
        assertTrue(second.parserPath.endsWith("/div[0]/details[0]"))
        assertEquals("three", third.children.single().plainText())
    }

    @Test
    fun malformedAndEmptyDetailsAlwaysExposeFallbackContent() {
        val malformed = "<details><summary>broken</summary><p >text</p ></div>"
        val broken = parseRichText(malformed, ParserOptions(messageId = "broken"))
            .nodes.single() as DetailsNode
        assertTrue(broken.children.joinToString("") { it.plainText() }.contains("text"))

        val empty = parseRichText(
            "<details class=unknown><summary>empty</summary>",
            ParserOptions(messageId = "empty"),
        ).nodes.single() as DetailsNode
        assertTrue(empty.children.single().plainText().isNotBlank())
        assertTrue(empty.children.single().id.endsWith(":fallback"))
    }
}

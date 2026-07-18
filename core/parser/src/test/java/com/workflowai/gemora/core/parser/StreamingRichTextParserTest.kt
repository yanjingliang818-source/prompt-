package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.CodeBlockNode
import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.plainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamingRichTextParserTest {
    @Test
    fun fontTagCanBeSplitAtEveryBoundaryWithoutLeakingMarkup() {
        val source = "<font color=\"#F0A\">你好</font>普通文字"
        for (split in 1 until source.length) {
            val parser = StreamingRichTextParser(ParserOptions(messageId = "m-$split"))
            val first = parser.append(source.take(split))
            assertFalse(first.nodes.joinToString("") { it.plainText() }.contains("<font"))
            parser.append(source.drop(split))
            val result = parser.finish()
            assertEquals("split=$split", "你好普通文字", result.nodes.joinToString("") { it.plainText() })
            val colored = result.nodes.filterIsInstance<ColoredTextNode>().joinToString("") { it.text }
            assertEquals("你好", colored)
        }
    }

    @Test
    fun spanColorCanBeSplitAtEveryBoundaryAndKeepsNarrationUncolored() {
        val source = "旁白<span style=\"color:#FF1493\">「你是谁？」</span>结尾"
        for (split in 1 until source.length) {
            val parser = StreamingRichTextParser(ParserOptions(messageId = "span-$split"))
            parser.append(source.take(split))
            parser.append(source.drop(split))
            val result = parser.finish()
            assertEquals("split=$split", "旁白「你是谁？」结尾", result.nodes.joinToString("") { it.plainText() })
            val colored = result.nodes.filterIsInstance<ColoredTextNode>().single()
            assertEquals("「你是谁？」", colored.text)
            assertEquals("#FFFF1493", colored.color.toHexString())
        }
    }

    @Test
    fun invalidInlineColorFallsBackWithoutDroppingText() {
        val result = StreamingRichTextParser(ParserOptions(messageId = "invalid-color")).run {
            append("前<span style=\"color:not-a-color\">内容</span>后")
            finish()
        }
        assertEquals("前内容后", result.nodes.joinToString("") { it.plainText() })
        assertTrue(result.nodes.none { it is ColoredTextNode })
    }

    @Test
    fun detailsAndInformationFenceBecomeOneNativeCard() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "details"))
        val result = parser.run {
            append("正文<details class=\"memory\"><summary>🧠记忆区</summary>\n")
            append("```Memory\n短期记忆：雨夜相遇\n```\n</details>结尾")
            finish()
        }
        val details = result.nodes.filterIsInstance<DetailsNode>().single()
        assertEquals("🧠记忆区", details.summary.plainText)
        assertEquals(DetailsTheme.MEMORY, details.theme)
        assertEquals("短期记忆：雨夜相遇", details.children.filterIsInstance<CodeBlockNode>().single().text)
        assertEquals("正文🧠记忆区\n短期记忆：雨夜相遇结尾", result.nodes.joinToString("") { it.plainText() })
    }

    @Test
    fun unsafeExecutableTagsAreRemovedButTheirVisibleTextIsPreserved() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "safe"))
        parser.append("安全<script>alert('x')</scr")
        parser.append("ipt><iframe src='bad'>bad</iframe>尾")
        val text = parser.finish().nodes.joinToString("") { it.plainText() }
        assertEquals("安全alert('x')bad尾", text)
    }

    @Test
    fun incompleteFontAndDetailsAreClosedAtEndOfStream() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "tolerant"))
        parser.append("<details><font color=\"#22AAFF\">未闭合内容")
        val result = parser.finish()
        val details = result.nodes.filterIsInstance<DetailsNode>().single()
        assertEquals("信息面板", details.summary.plainText)
        assertTrue(details.children.filterIsInstance<ColoredTextNode>().single().text.contains("未闭合内容"))
        assertTrue(result.isFinished)
    }

    @Test
    fun literalLessThanDoesNotHoldFollowingProse() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "less-than"))
        parser.append("a <w ")
        assertTrue(parser.snapshot().nodes.joinToString("") { it.plainText() }.contains("<w"))
        "b，<3，后文".forEach { parser.append(it.toString()) }
        assertEquals("a <w b，<3，后文", parser.finish().nodes.joinToString("") { it.plainText() })
    }

    @Test
    fun literalLessThanComparisonsAreReleasedAcrossEveryChunkBoundary() {
        val source = "a < b，<3，<w，后文"
        val expected = source
        for (split in 0..source.length) {
            val parser = StreamingRichTextParser(ParserOptions(messageId = "literal-$split"))
            parser.append(source.take(split))
            parser.append(source.drop(split))
            assertEquals("split=$split", expected, parser.finish().nodes.joinToString("") { it.plainText() })
        }
        val oneChar = StreamingRichTextParser(ParserOptions(messageId = "literal-char"))
        source.forEach { oneChar.append(it.toString()) }
        assertEquals(expected, oneChar.finish().nodes.joinToString("") { it.plainText() })
    }

    @Test
    fun emoticonLessThanBeforeRealClosingTagsNeverConsumesTheTail() {
        val source = """
            <chatpage><div class="wx-frame"><div class="wx-body">
              <div class="wx-msg wx-left"><div class="wx-name">cutie</div><div class="wx-bubble">在在在！>w<怎么啦~</div></div>
              <div class="wx-msg wx-left"><div class="wx-name">cutie</div><div class="wx-bubble">脸好烫>///<</div></div>
              <div class="wx-msg wx-left"><div class="wx-name">Funi</div><div class="wx-bubble">后续消息不能丢</div></div>
            </div></div></chatpage><statebar><summary>记忆</summary>尾部仍存在</statebar>
        """.trimIndent()

        fun parse(chunks: List<String>): String {
            val parser = StreamingRichTextParser(ParserOptions(messageId = "emoticon"))
            chunks.forEach(parser::append)
            val result = parser.finish()
            val chat = result.nodes.filterIsInstance<ContainerNode>().single { "chatpage" in it.classNames }
            val bubbles = descendants(chat).filterIsInstance<ChatBubbleNode>()
            assertEquals(3, bubbles.size)
            assertEquals(listOf("在在在！>w<怎么啦~", "脸好烫>///<", "后续消息不能丢"), bubbles.map { it.plainText() })
            assertTrue(result.nodes.filterIsInstance<DetailsNode>().single().plainText().contains("尾部仍存在"))
            return result.nodes.joinToString("") { it.plainText() }
        }

        val expected = parse(listOf(source))
        for (split in 1 until source.length) {
            assertEquals("split=$split", expected, parse(listOf(source.take(split), source.drop(split))))
        }
        assertEquals(expected, parse(source.map(Char::toString)))
    }

    @Test
    fun comparisonsAndMalformedImageHaveUnambiguousLiteralFirstRules() {
        val source = "a < b，<3，>////<中文；< img class=\"wx-avatar\" src=\"https://example.com/a.jpg\">结束"
        val parser = StreamingRichTextParser(ParserOptions(messageId = "literal-first"))
        source.forEach { parser.append(it.toString()) }
        val text = parser.finish().nodes.joinToString("") { it.plainText() }
        assertEquals("a < b，<3，>////<中文；结束", text)
    }

    @Test
    fun incompleteKnownTagDropsOnlyItsHeaderAndKeepsFollowingText() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "broken-tag"))
        parser.append("<span broken\n后续正文")
        val text = parser.finish().nodes.joinToString("") { it.plainText() }
        assertTrue(text.contains("后续正文"))
        assertFalse(text.contains("<span"))
    }

    @Test
    fun unknownTagSplitAcrossChunksIsConsumedWithoutLeakingMarkup() {
        val parser = StreamingRichTextParser(
            ParserOptions(messageId = "unknown-tag", allowedCustomTags = setOf("custom")),
        )
        parser.append("前<custom")
        parser.append(" data-x='1'>后")
        assertEquals("前后", parser.finish().nodes.joinToString("") { it.plainText() })
    }

    @Test
    fun unregisteredCompleteTagIsTransparentAndCannotConsumeFollowingSafeClosures() {
        val parser = StreamingRichTextParser(ParserOptions(messageId = "unregistered"))
        parser.append("<mood>脸红>///<</mood><div>后续正文</div>")

        assertEquals(
            "脸红>///<后续正文",
            parser.finish().nodes.joinToString("") { it.plainText() },
        )
    }


    private fun descendants(node: com.workflowai.gemora.core.model.render.RenderNode): List<com.workflowai.gemora.core.model.render.RenderNode> =
        listOf(node) + when (node) {
            is ContainerNode -> node.children.flatMap(::descendants)
            is ChatBubbleNode -> node.children.flatMap(::descendants)
            is DetailsNode -> (listOf(node.summary) + node.children).flatMap(::descendants)
            else -> emptyList()
        }
}

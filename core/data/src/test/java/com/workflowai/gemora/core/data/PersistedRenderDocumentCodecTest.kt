package com.workflowai.gemora.core.data

import com.workflowai.gemora.core.model.render.ArgbColor
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.InlineTextStyle
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.ProtocolValidationReport
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.ResponseSegment
import com.workflowai.gemora.core.model.render.ResponseSegmentPlacement
import com.workflowai.gemora.core.model.render.ResponseSegmentSyntax
import com.workflowai.gemora.core.model.render.ResponseSegmentType
import com.workflowai.gemora.core.model.render.SummaryNode
import com.workflowai.gemora.core.model.render.VisualStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistedRenderDocumentCodecTest {
    @Test
    fun roundTripsDocumentNodesStylesAndFoldKeys() {
        val document = RenderDocument(
            nodes = listOf(
                ColoredTextNode(
                    id = "m:text",
                    text = "彩色正文",
                    color = ArgbColor.parseOrNull("#8F2DCB")!!,
                    style = InlineTextStyle(16f),
                ),
                DetailsNode(
                    id = "m:details",
                    classNames = setOf("memory"),
                    summary = SummaryNode("m:summary", listOf(PlainTextNode("m:title", "🧠记忆区"))),
                    children = listOf(PlainTextNode("m:body", "长记忆")),
                    theme = DetailsTheme.MEMORY,
                    initiallyExpanded = false,
                    style = VisualStyle(
                        foreground = ArgbColor.parseOrNull("#FF1493"),
                        widthFraction = 0.68f,
                    ),
                    parserPath = "root/details[0]",
                    startOffset = 12,
                ),
            ),
            responseSegments = listOf(
                ResponseSegment(
                    id = "m:process:0",
                    type = ResponseSegmentType.TEMPLATE_PROCESS,
                    syntax = ResponseSegmentSyntax.THINK_TAG,
                    text = "思维链模板",
                    placement = ResponseSegmentPlacement.BEFORE_VISIBLE,
                    sourceStart = 0,
                    sourceEnd = 12,
                ),
            ),
            validation = ProtocolValidationReport(
                isValid = false,
                profile = "WECHAT",
                sourceMessageCount = 4,
                renderedMessageCount = 4,
                speakers = listOf("Funi", "cutie"),
                missingParticipants = listOf("Xingyu s", "Yuyuukkoo"),
                notes = listOf("待修复"),
            ),
            fallbackText = "安全降级",
            metadataConsumed = true,
            diagnostics = listOf("INFO: parsed"),
            isComplete = true,
        )

        val encoded = PersistedRenderDocumentCodec.encode(document)
        assertTrue(encoded.contains("\"schemaVersion\":2"))
        val decoded = PersistedRenderDocumentCodec.decodeOrNull(encoded)
        assertNotNull(decoded)
        assertEquals(document, decoded)
    }

    @Test
    fun rejectsUnknownVersionAndNodeType() {
        assertNull(PersistedRenderDocumentCodec.decodeOrNull("{\"schemaVersion\":99,\"nodes\":[]}"))
        assertNull(PersistedRenderDocumentCodec.decodeOrNull("{\"schemaVersion\":1,\"nodes\":[{\"type\":\"rawHtml\",\"id\":\"x\"}]}"))
    }

    @Test
    fun decodesExistingSchemaOnePayloadThatPredatesWidthFraction() {
        val oldPayload = """
            {"schemaVersion":1,"nodes":[{"type":"divider","id":"old","style":{"type":"style"}}],
            "fallbackText":"","metadataConsumed":false,"diagnostics":[],"isComplete":true}
        """.trimIndent()

        val decoded = PersistedRenderDocumentCodec.decodeOrNull(oldPayload)
        assertNotNull(decoded)
        assertEquals(null, (decoded!!.nodes.single() as com.workflowai.gemora.core.model.render.DividerNode).style.widthFraction)
    }
}

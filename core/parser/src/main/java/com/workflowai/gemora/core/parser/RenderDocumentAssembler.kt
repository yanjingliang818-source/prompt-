package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.ResponseSegment
import com.workflowai.gemora.core.model.render.ProtocolValidationReport
import com.workflowai.gemora.core.model.render.plainText

/**
 * Applies the post-parser invariants shared by streaming and history paths.
 * Class names are treated as a bounded protocol vocabulary; unknown markup is
 * still rendered by the normal parser or by SafeHtmlTextExtractor.
 */
class RenderDocumentAssembler(
    private val openingStatusNormalizer: OpeningStatusNormalizer = OpeningStatusNormalizer(),
) {
    fun assemble(
        nodes: List<RenderNode>,
        source: String,
        diagnostics: List<ParserDiagnostic> = emptyList(),
        isComplete: Boolean = false,
        responseSegments: List<ResponseSegment> = emptyList(),
        validation: ProtocolValidationReport? = null,
    ): RenderDocument {
        val normalized = openingStatusNormalizer.normalize(nodes)
        val statusNode = normalized.first
        val remaining = normalized.second
        val outputNodes = if (statusNode == null) remaining else listOf(statusNode) + remaining
        val fallback = if (outputNodes.isEmpty()) SafeHtmlTextExtractor.extract(source) else ""
        val diagnosticText = diagnostics.map { "${it.level}: ${it.message}" }
        return RenderDocument(
            nodes = outputNodes,
            responseSegments = responseSegments,
            validation = validation,
            fallbackText = fallback,
            metadataConsumed = statusNode != null || containsConsumedMetadata(nodes),
            diagnostics = diagnosticText,
            isComplete = isComplete,
        )
    }

    private fun containsConsumedMetadata(nodes: List<RenderNode>): Boolean = nodes.any { node ->
        when (node) {
            is ContainerNode -> node.classNames.any {
                it in setOf("protocol-info", "story-metadata", "scene-header", "ui-frame")
            } || containsConsumedMetadata(node.children)
            is DetailsNode -> containsConsumedMetadata(node.children)
            else -> false
        }
    }
}

fun RenderDocument.safeVisibleText(): String = plainText.ifBlank { fallbackText }

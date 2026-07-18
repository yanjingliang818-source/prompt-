package com.workflowai.gemora.core.model.render

enum class ResponseSegmentType { TEMPLATE_PROCESS, CONTROL_METADATA }
enum class ResponseSegmentSyntax { THINK_TAG, HTML_COMMENT, DETAILS, MARKDOWN }
enum class ResponseSegmentPlacement { BEFORE_VISIBLE, AFTER_VISIBLE }

/**
 * A prompt-authored, non-rendered part of the response.  [text] is plain text;
 * executable markup and attributes are never persisted here.  The syntax field
 * is enough to rebuild a safe canonical template for clipboard/history context.
 */
data class ResponseSegment(
    val id: String,
    val type: ResponseSegmentType,
    val syntax: ResponseSegmentSyntax,
    val text: String,
    val placement: ResponseSegmentPlacement = ResponseSegmentPlacement.BEFORE_VISIBLE,
    val sourceStart: Int = -1,
    val sourceEnd: Int = -1,
    val complete: Boolean = true,
)

data class ProtocolValidationReport(
    val isValid: Boolean = true,
    val profile: String = "PLAIN",
    val rawCharacterCount: Int = 0,
    val envelopeSegmentCount: Int = 0,
    val composeItemCount: Int = 0,
    val sourceMessageCount: Int = 0,
    val renderedMessageCount: Int = 0,
    val speakers: List<String> = emptyList(),
    val missingParticipants: List<String> = emptyList(),
    val missingRoots: List<String> = emptyList(),
    val missingModules: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
)

/**
 * The only value that is allowed to cross from the response pipeline into the
 * native chat renderer.  The original response string is intentionally absent:
 * it is transport/debug data and must never become a UI fallback.
 */
data class RenderDocument(
    val nodes: List<RenderNode> = emptyList(),
    val responseSegments: List<ResponseSegment> = emptyList(),
    val validation: ProtocolValidationReport? = null,
    val fallbackText: String = "",
    val metadataConsumed: Boolean = false,
    val diagnostics: List<String> = emptyList(),
    val isComplete: Boolean = false,
) {
    val plainText: String
        get() = nodes.joinToString(separator = "") { it.plainText() }
            .ifBlank { fallbackText }

    val visibleText: String
        get() = plainText

    val templateProcessText: String
        get() = responseSegments.asSequence()
            .filter { it.type == ResponseSegmentType.TEMPLATE_PROCESS }
            .joinToString("\n") { it.text }

    val controlMetadataText: String
        get() = responseSegments.asSequence()
            .filter { it.type == ResponseSegmentType.CONTROL_METADATA }
            .joinToString("\n") { it.text }

    val isEmpty: Boolean
        get() = nodes.isEmpty() && fallbackText.isBlank()
}

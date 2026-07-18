package com.workflowai.gemora.core.parser

/**
 * Converts an unrecognised/incomplete response into readable text without
 * exposing markup.  This is deliberately a lexical fallback, not an HTML
 * renderer: no attribute, URL, script or tag is ever returned to the caller.
 */
object SafeHtmlTextExtractor {
    private val comment = Regex("(?is)<!--.*?(?:-->|$)")
    private val hiddenBlock = Regex(
        "(?is)<\\s*(think|analysis|reasoning)\\b[^>]*>.*?(?:<\\s*/\\s*\\1\\s*>|$)",
    )
    private val tag = Regex("(?is)<[^>]*>")
    private val blockTag = Regex("(?is)</?\\s*(p|div|section|article|br|li|tr|details|summary|h[1-6])\\b[^>]*>")

    fun extract(source: String): String {
        if (source.isBlank()) return ""
        var value = source.replace(comment, "")
        value = value.replace(hiddenBlock, "")
        value = value.replace(blockTag, "\n")
        value = value.replace(tag, "")
        value = decodeEntities(value)
        return value
            .replace("\r\n", "\n")
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex("\\n[\\t ]*\\n[\\t ]*\\n+"), "\n\n")
            .trim()
    }

    private fun decodeEntities(value: String): String = value
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&nbsp;", " ", ignoreCase = true)
}

package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.CardNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.HeadingNode
import com.workflowai.gemora.core.model.render.ListNode
import com.workflowai.gemora.core.model.render.CodeBlockNode
import com.workflowai.gemora.core.model.render.OpeningStatusNode
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.plainText

/**
 * Post-parser normalizer that identifies opening status structures at the start of
 * an AI reply and collapses them into a single [OpeningStatusNode].
 *
 * Key rules:
 * - Only consumes nodes at the VERY BEGINNING of the reply.
 * - Deduplicates fields (e.g. time from both details AND info).
 * - Structured fields from `<info>` take priority over `<details>` plain text.
 * - Consumed source nodes are removed from the AST.
 * - The result is a fixed, non-collapsible opening status card.
 */
class OpeningStatusNormalizer {

    private class FieldAccumulator {
        var date: String? = null
        var time: String? = null
        var location: String? = null
        var environment: String? = null
        var weather: String? = null
        var world: String? = null
        var event: String? = null

        fun hasAny(): Boolean =
            date != null || time != null || location != null || environment != null ||
                weather != null || world != null || event != null

        /** Merge source in, keeping existing values (target priority). */
        fun mergeFrom(source: FieldAccumulator) {
            if (date == null) date = source.date
            if (time == null) time = source.time
            if (location == null) location = source.location
            if (environment == null) environment = source.environment
            if (weather == null) weather = source.weather
            if (world == null) world = source.world
            if (event == null) event = source.event
        }

        fun mergeWithPriority(source: FieldAccumulator) {
            source.date?.let { date = it }
            source.time?.let { time = it }
            source.location?.let { location = it }
            source.environment?.let { environment = it }
            source.weather?.let { weather = it }
            source.world?.let { world = it }
            source.event?.let { event = it }
        }

        fun toNode(id: String, title: String, bodyText: String?) = OpeningStatusNode(
            id = id,
            date = date,
            time = time,
            location = location,
            environment = environment,
            weather = weather,
            world = world,
            event = event,
            title = title,
            bodyText = bodyText,
        )
    }

    /**
     * Normalizes the node list. Returns a pair of:
     * - The opening status node (null if none detected)
     * - The remaining nodes after removing consumed opening structures
     */
    fun normalize(nodes: List<RenderNode>): Pair<OpeningStatusNode?, List<RenderNode>> {
        if (nodes.isEmpty()) return null to nodes

        // Keep protocol metadata separate so <info> can win over the looser
        // story/details formats regardless of their source order.
        val infoFields = FieldAccumulator()
        val storyFields = FieldAccumulator()
        val sceneFields = FieldAccumulator()
        var openingTitle: String? = null
        var openingBody: String? = null
        var consumedCount = 0

        // Consume only the consecutive opening metadata structures. Whitespace-only
        // nodes between them are allowed, but the first real story node ends the scan.
        while (consumedCount < nodes.size) {
            val node = nodes[consumedCount]
            when {
                node.plainText().isBlank() -> consumedCount++
                isOpeningSituationTitle(node) -> {
                    openingTitle = openingTitle ?: node.plainText()
                        .replace("**", "")
                        .replace(Regex("(?i)^summary\\s*:\\s*"), "")
                        .trim()
                        .ifBlank { "当前情况" }
                    consumedCount++
                }
                node is ContainerNode && "protocol-info" in node.classNames -> {
                    infoFields.mergeFrom(parseLineFields(node.plainText()))
                    consumedCount++
                }
                node is ContainerNode && "story-metadata" in node.classNames -> {
                    storyFields.mergeFrom(extractStoryMetadataFields(node))
                    consumedCount++
                }
                node is ContainerNode && node.classNames.any {
                    it == "situation-panel" || it == "current-situation" || it == "scene-summary"
                } -> {
                    val body = node.children.joinToString("\n") { it.plainText() }
                    openingTitle = openingTitle ?: "当前情况"
                    openingBody = body
                    sceneFields.mergeFrom(parseLineFields(body))
                    consumedCount++
                }
                node is DetailsNode && isOpeningSceneDetails(node) -> {
                    openingTitle = openingTitle ?: node.summary.plainText.trim().ifBlank { "当前情况" }
                    openingBody = node.children.joinToString("\n") { it.plainText() }
                    sceneFields.mergeFrom(extractFields(node))
                    consumedCount++
                }
                else -> break
            }
        }

        val accumulator = FieldAccumulator().apply {
            mergeFrom(infoFields)
            mergeFrom(storyFields)
            mergeFrom(sceneFields)
        }

        // Phase 2: Look for follow-up structured text with info fields.
        // SAFETY LIMIT (v2.1.1): Consume at most 3 consecutive text-only nodes.
        // Body paragraphs that mention time/location/weather in passing must NOT
        // be mistaken for status metadata and removed from visible content.
        var i = consumedCount
        var consecutiveConsumed = 0
        val MAX_PHASE2_CONSUME = 3
        while (i < nodes.size && consecutiveConsumed < MAX_PHASE2_CONSUME) {
            val node = nodes[i]
            // Stop immediately at structural nodes — they are never metadata fields
            if (node is DetailsNode || node is CardNode || node is ContainerNode ||
                node is com.workflowai.gemora.core.model.render.HeadingNode ||
                node is com.workflowai.gemora.core.model.render.ListNode ||
                node is com.workflowai.gemora.core.model.render.CodeBlockNode) break

            val text = node.plainText().trim()
            if (text.isBlank()) {
                i++
                consumedCount = i
                continue
            }

            val hasExplicitFieldSyntax = text.lines().any { line ->
                line.indexOfFirst { it == '：' || it == ':' } in 1..32
            }
            val fields = if (hasExplicitFieldSyntax) parseLineFields(text) else FieldAccumulator()
            if (fields.hasAny() && text.length < 300) {
                // Only consume if the text is short AND field-like. Long paragraphs
                // that happen to mention time/place are body text, not metadata.
                accumulator.mergeWithPriority(fields)
                consecutiveConsumed++
                i++
                consumedCount = i
                continue
            }
            break // Stop at first non-status node
        }

        if (!accumulator.hasAny() && openingTitle == null) return null to nodes

        val statusNode = accumulator.toNode(
            id = "opening-status:${nodes.first().id}",
            title = openingTitle ?: "当前情况",
            bodyText = openingBody?.trim()?.takeIf { it.isNotBlank() && !accumulator.hasAny() },
        )
        val remaining = (if (consumedCount > 0) nodes.drop(consumedCount) else nodes)
            .filterNot { node -> statusNodeDuplicates(node, accumulator) }
        return statusNode to remaining
    }

    private fun isOpeningSituationTitle(node: RenderNode): Boolean {
        val value = node.plainText().replace("**", "").trim()
        if (value.length !in 1..80) return false
        val compact = value.replace(Regex("\\s+"), " ")
        val label = compact
            .replace(Regex("(?i)^summary\\s*:\\s*"), "")
            .replace(Regex("^[^\\p{L}]+"), "")
            .trimEnd('：', ':')
            .trim()
        return compact.equals("summary:", true) ||
            label in setOf("当前情况", "当前场景", "场景信息") ||
            label.equals("situation", true) || label.equals("current situation", true)
    }

    /** Removes a second scene card when the parser exposed the same metadata in
     * a separate details node (a common result of malformed/mixed model markup).
     * A scene node containing real prose is retained. */
    private fun statusNodeDuplicates(node: RenderNode, status: FieldAccumulator): Boolean {
        if (node !is DetailsNode || !isOpeningSceneDetails(node)) return false
        val fields = extractFields(node)
        val matched = listOf(
            status.date to fields.date,
            status.time to fields.time,
            status.location to fields.location,
            status.environment to fields.environment,
            status.weather to fields.weather,
            status.world to fields.world,
            status.event to fields.event,
        ).count { (left, right) -> left != null && right != null && left == right }
        val textLength = node.children.joinToString("") { it.plainText() }.trim().length
        return matched >= 2 || (matched == 1 && textLength <= 220)
    }

    private fun extractStoryMetadataFields(node: ContainerNode): FieldAccumulator {
        val result = FieldAccumulator()
        val text = node.children.joinToString("\n") { it.plainText() }
        // Parse pipe-delimited fields like: 🌏世界：现代都市 - 中国 | 🏘️地点：家中客厅
        val parts = text.split("|", "｜")
        for (part in parts) {
            val trimmed = part.trim()
            // Remove leading emoji
            val cleaned = trimmed.replace(Regex("^[^\\p{L}\\p{N}]+"), "").trim()
            val colonIdx = cleaned.indexOfFirst { it == '：' || it == ':' }
            if (colonIdx > 0) {
                val label = cleaned.substring(0, colonIdx).trim()
                val value = cleaned.substring(colonIdx + 1).trim()
                when {
                    label.contains("世界") || label.equals("world", ignoreCase = true) ->
                        result.world = result.world ?: value
                    label.contains("地点") || label.contains("位置") ->
                        result.location = result.location ?: value
                    label.contains("时间") || label.equals("time", ignoreCase = true) ->
                        result.time = result.time ?: value
                    label.contains("日期") || label.equals("date", ignoreCase = true) ->
                        result.date = result.date ?: value
                    label.contains("剧情") || label.contains("情节") || label.contains("事件") ->
                        result.event = result.event ?: value
                }
            }
        }
        // Also run standard line-based extraction as fallback
        result.mergeFrom(parseLineFields(text))
        return result
    }

    private fun isOpeningSceneDetails(node: DetailsNode): Boolean {
        if ("statebar" in node.classNames) return false
        if (node.theme == DetailsTheme.SCENE) return true
        val summary = node.summary.plainText.lowercase()
        val sceneMarkers = listOf("当前情况", "当前场景", "场景信息", "scene", "situation", "📊", "🌍", "📍")
        if (sceneMarkers.any { it in summary }) return true
        val content = node.children.joinToString("") { it.plainText() }.take(600)
        val fieldCount = listOf("天气", "时间", "地点", "环境", "周围", "世界").count { it in content }
        return fieldCount >= 2
    }

    private fun extractFields(node: DetailsNode): FieldAccumulator {
        val text = node.children.joinToString("\n") { it.plainText() }
        return parseLineFields(text)
    }

    private fun parseLineFields(text: String): FieldAccumulator {
        val result = FieldAccumulator()
        val lines = text.replace("\r\n", "\n").lines()

        for (rawLine in lines) {
            val line = rawLine.trim()
                .replace(Regex("</?[a-z][a-z0-9-]*\\s*>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("</?la\\s*>", RegexOption.IGNORE_CASE), "")
                .trim()

            if (line.isBlank()) continue

            val colonIdx = line.indexOfFirst { it == '：' || it == ':' }
            if (colonIdx <= 0) {
                // Try implicit field detection (e.g., "2025年7月14日・星期一・下午三点半・天气晴朗")
                detectImplicitFields(line, result)
                continue
            }

            val label = line.substring(0, colonIdx)
                .replace(Regex("^[^\\p{L}\\p{N}]+"), "")
                .trim()
            val rawValue = line.substring(colonIdx + 1).trim()
            val value = rawValue.replace(
                Regex("^(?:${Regex.escape(label)})\\s*[：:]\\s*", RegexOption.IGNORE_CASE),
                "",
            ).trim()

            when {
                label.contains("日期") || label.equals("date", ignoreCase = true) ->
                    result.date = result.date ?: value
                label.contains("时间") || label.equals("time", ignoreCase = true) ->
                    result.time = result.time ?: value
                label.contains("地点") || label.contains("位置") || label.contains("所在地") ||
                    label.equals("place", ignoreCase = true) || label.equals("location", ignoreCase = true) ->
                    result.location = result.location ?: value
                label.contains("环境") || label.contains("周围") || label.equals("env", ignoreCase = true) ||
                    label.equals("environment", ignoreCase = true) ->
                    result.environment = result.environment ?: value
                label.contains("天气") || label.equals("weather", ignoreCase = true) ->
                    result.weather = result.weather ?: value
                label.contains("世界") || label.equals("world", ignoreCase = true) ->
                    result.world = result.world ?: value
                label.contains("事件") || label.contains("情节") || label.equals("event", ignoreCase = true) ->
                    result.event = result.event ?: value
                label.contains("场所") || label.contains("住所") ->
                    result.location = result.location ?: value
            }
        }
        return result
    }

    private fun detectImplicitFields(line: String, result: FieldAccumulator) {
        val parts = line.split("・", "·", "、", "，", ",")
        for (part in parts) {
            val p = part.trim()
            when {
                p.contains("年") && (p.contains("月") || p.contains("日")) ->
                    result.date = result.date ?: p
                Regex("星期[一二三四五六日天]").containsMatchIn(p) ->
                    result.date = (result.date?.let { "$it $p" } ?: p)
                p.contains("午") || p.contains("点") || p.contains("时") || p.matches(Regex(".*\\d+:\\d+.*")) ->
                    result.time = result.time ?: p
                (p.contains("晴") || p.contains("雨") || p.contains("雪") || p.contains("风") ||
                    p.contains("阴") || p.contains("云")) && p.length <= 8 ->
                    result.weather = result.weather ?: p
            }
        }
    }
}

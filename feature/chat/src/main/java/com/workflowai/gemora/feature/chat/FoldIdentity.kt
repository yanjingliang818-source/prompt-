package com.workflowai.gemora.feature.chat

import com.workflowai.gemora.core.model.render.DetailsNode

internal fun currentFoldExpanded(
    node: DetailsNode,
    foldStates: Map<String, Boolean>,
): Boolean =
    foldStates[node.stableFoldKey()]
        ?: node.legacyFoldKeys().firstNotNullOfOrNull { foldStates[it] }
        ?: node.initiallyExpanded

internal fun DetailsNode.legacyFoldKeys(): List<String> = buildList {
    add(id)
    if (parserPath.isNotBlank()) {
        add(id.substringBefore(":details:") + ":details:" + parserPath)
    }
}.distinct()

internal fun DetailsNode.stableFoldKey(): String =
    if (parserPath.isBlank()) {
        id
    } else {
        val messageScope = id
            .substringBefore(":offset-", missingDelimiterValue = id)
            .substringBefore(":repair:")
            .substringBefore(":details:")
        "$messageScope:details:$parserPath"
    }

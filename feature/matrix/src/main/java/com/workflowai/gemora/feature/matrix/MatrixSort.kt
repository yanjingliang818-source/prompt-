package com.workflowai.gemora.feature.matrix

/** Stable product ordering shared by the Compose projection and unit tests. */
fun sortMatrixItems(
    items: List<MatrixMoraItem>,
    sortByCreatedAt: Boolean,
    newestFirst: Boolean,
): List<MatrixMoraItem> = items.sortedWith(
    compareBy<MatrixMoraItem> {
        !sortByCreatedAt && it.lastChatAt == null
    }.thenComparator { left, right ->
        val leftValue = if (sortByCreatedAt) left.createdAt else left.lastChatAt ?: Long.MIN_VALUE
        val rightValue = if (sortByCreatedAt) right.createdAt else right.lastChatAt ?: Long.MIN_VALUE
        val result = leftValue.compareTo(rightValue)
        if (result != 0) {
            if (newestFirst) -result else result
        } else {
            val created = right.createdAt.compareTo(left.createdAt)
            if (created != 0) created else left.id.compareTo(right.id)
        }
    },
)

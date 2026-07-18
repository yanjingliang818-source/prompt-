package com.workflowai.gemora.core.data

import com.workflowai.gemora.core.data.entity.MessageEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class GemoraRepositoryTest {
    @Test
    fun resolvesOnlyTheSelectedBranchFromRootToLeaf() {
        val messages = listOf(
            message("u1", null, 1),
            message("a1", "u1", 2),
            message("u2", "a1", 3),
            message("a2-left", "u2", 4),
            message("a2-right", "u2", 5),
        )
        assertEquals(
            listOf("u1", "a1", "u2", "a2-right"),
            GemoraRepository.resolvePath(messages, "a2-right").map(MessageEntity::id),
        )
    }

    @Test
    fun stopsSafelyWhenImportedDataContainsAParentCycle() {
        val messages = listOf(message("a", "b", 1), message("b", "a", 2))
        assertEquals(listOf("a", "b"), GemoraRepository.resolvePath(messages, "b").map(MessageEntity::id))
    }

    private fun message(id: String, parent: String?, timestamp: Long) = MessageEntity(
        id = id,
        conversationId = "conversation",
        parentId = parent,
        role = if (id.startsWith('u')) "user" else "assistant",
        content = id,
        createdAt = timestamp,
        updatedAt = timestamp,
    )
}

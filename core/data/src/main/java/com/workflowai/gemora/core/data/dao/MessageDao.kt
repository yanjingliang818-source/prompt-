package com.workflowai.gemora.core.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.workflowai.gemora.core.data.entity.MessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, branchOrdinal ASC")
    fun observeForConversation(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, branchOrdinal ASC")
    suspend fun getForConversation(conversationId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun get(id: String): MessageEntity?

    @Query("SELECT * FROM messages")
    suspend fun getAll(): List<MessageEntity>

    @Upsert
    suspend fun upsert(value: MessageEntity)

    @Upsert
    suspend fun upsertAll(values: List<MessageEntity>)

    @Query("UPDATE messages SET content = :content, renderDocumentJson = :renderDocumentJson, reasoning = :reasoning, reasoningDurationMs = :reasoningDurationMs, status = :status, updatedAt = :updatedAt WHERE id = :messageId")
    suspend fun updateStream(
        messageId: String,
        content: String,
        renderDocumentJson: String?,
        reasoning: String?,
        reasoningDurationMs: Long,
        status: String,
        updatedAt: Long,
    )

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun delete(id: String)
}

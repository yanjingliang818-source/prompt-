package com.workflowai.gemora.core.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.workflowai.gemora.core.data.entity.ConversationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query(
        "SELECT * FROM conversations WHERE EXISTS " +
            "(SELECT 1 FROM messages WHERE messages.conversationId = conversations.id) " +
            "ORDER BY updatedAt DESC",
    )
    fun observeAll(): Flow<List<ConversationEntity>>

    @Query(
        "SELECT * FROM conversations WHERE moraId = :moraId AND EXISTS " +
            "(SELECT 1 FROM messages WHERE messages.conversationId = conversations.id) " +
            "ORDER BY updatedAt DESC",
    )
    fun observeForMora(moraId: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    fun observe(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun get(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations")
    suspend fun getAll(): List<ConversationEntity>

    @Upsert
    suspend fun upsert(value: ConversationEntity)

    @Upsert
    suspend fun upsertAll(values: List<ConversationEntity>)

    @Query("UPDATE conversations SET selectedLeafMessageId = :messageId, updatedAt = :updatedAt WHERE id = :conversationId")
    suspend fun selectLeaf(conversationId: String, messageId: String?, updatedAt: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: String)
}

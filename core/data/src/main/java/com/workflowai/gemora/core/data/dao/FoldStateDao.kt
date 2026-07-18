package com.workflowai.gemora.core.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.workflowai.gemora.core.data.entity.FoldStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FoldStateDao {
    @Query("SELECT * FROM fold_states WHERE messageId = :messageId")
    fun observeForMessage(messageId: String): Flow<List<FoldStateEntity>>

    @Query("SELECT fold_states.* FROM fold_states INNER JOIN messages ON messages.id = fold_states.messageId WHERE messages.conversationId = :conversationId")
    fun observeForConversation(conversationId: String): Flow<List<FoldStateEntity>>

    @Query("SELECT * FROM fold_states")
    suspend fun getAll(): List<FoldStateEntity>

    @Upsert
    suspend fun upsert(value: FoldStateEntity)

    @Upsert
    suspend fun upsertAll(values: List<FoldStateEntity>)

    @Query("DELETE FROM fold_states WHERE messageId = :messageId")
    suspend fun clearMessage(messageId: String)
}

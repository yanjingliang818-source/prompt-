package com.workflowai.gemora.core.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.workflowai.gemora.core.data.entity.BranchStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BranchStateDao {
    @Query("SELECT * FROM branch_states WHERE conversationId = :conversationId")
    fun observeForConversation(conversationId: String): Flow<List<BranchStateEntity>>

    @Query("SELECT * FROM branch_states WHERE conversationId = :conversationId")
    suspend fun getForConversation(conversationId: String): List<BranchStateEntity>

    @Query("SELECT * FROM branch_states WHERE conversationId = :conversationId AND parentMessageId = :parentMessageId")
    suspend fun get(conversationId: String, parentMessageId: String): BranchStateEntity?

    @Upsert
    suspend fun upsert(value: BranchStateEntity)

    @Query("DELETE FROM branch_states WHERE conversationId = :conversationId")
    suspend fun clearConversation(conversationId: String)
}

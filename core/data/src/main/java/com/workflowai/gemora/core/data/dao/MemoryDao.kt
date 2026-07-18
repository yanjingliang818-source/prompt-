package com.workflowai.gemora.core.data.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.workflowai.gemora.core.data.entity.MemoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories WHERE moraId = :moraId AND enabled = 1 ORDER BY createdAt DESC")
    fun observeEnabledForMora(moraId: String): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE moraId = :moraId AND enabled = 1 ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getContext(moraId: String, limit: Int): List<MemoryEntity>

    @Query("SELECT * FROM memories")
    suspend fun getAll(): List<MemoryEntity>

    @Upsert
    suspend fun upsert(value: MemoryEntity)

    @Upsert
    suspend fun upsertAll(values: List<MemoryEntity>)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun delete(id: String)
}

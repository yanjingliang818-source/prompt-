package com.workflowai.gemora.core.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.workflowai.gemora.core.data.entity.MoraEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MoraDao {
    @Query("SELECT * FROM moras ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MoraEntity>>

    @Query("SELECT * FROM moras WHERE id = :id")
    fun observe(id: String): Flow<MoraEntity?>

    @Query("SELECT * FROM moras WHERE id = :id")
    suspend fun get(id: String): MoraEntity?

    @Query("SELECT * FROM moras")
    suspend fun getAll(): List<MoraEntity>

    @Upsert
    suspend fun upsert(value: MoraEntity)

    @Upsert
    suspend fun upsertAll(values: List<MoraEntity>)

    @Query("UPDATE moras SET defaultModel = :replacement WHERE defaultModel = :legacy")
    suspend fun replaceDefaultModel(legacy: String, replacement: String)

    @Delete
    suspend fun delete(value: MoraEntity)
}

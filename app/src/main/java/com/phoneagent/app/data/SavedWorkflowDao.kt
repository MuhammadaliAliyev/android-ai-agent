package com.phoneagent.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedWorkflowDao {
    @Insert
    suspend fun insert(workflow: SavedWorkflowEntity): Long

    @Update
    suspend fun update(workflow: SavedWorkflowEntity)

    @Query("DELETE FROM saved_workflows WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM saved_workflows WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SavedWorkflowEntity?

    @Query("SELECT * FROM saved_workflows ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<SavedWorkflowEntity>>

    @Query("SELECT * FROM saved_workflows WHERE isEnabled = 1 AND scheduleType != 'none'")
    suspend fun getEnabledScheduled(): List<SavedWorkflowEntity>

    @Query("UPDATE saved_workflows SET runCount = runCount + 1, lastRunAt = :timestamp WHERE id = :id")
    suspend fun markExecuted(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE saved_workflows SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)
}

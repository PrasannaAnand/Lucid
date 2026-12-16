package com.lucid.cognitivepacing.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface InterventionLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: InterventionLogEntity): Long

    @Query("SELECT * FROM intervention_logs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentLogs(limit: Int = 50): List<InterventionLogEntity>

    @Query("SELECT * FROM intervention_logs ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestLog(): InterventionLogEntity?

    @Query("UPDATE intervention_logs SET feedback = :feedback WHERE id = :id")
    suspend fun updateFeedback(id: Long, feedback: String)

    @Query("DELETE FROM intervention_logs")
    suspend fun clearAllLogs()
}

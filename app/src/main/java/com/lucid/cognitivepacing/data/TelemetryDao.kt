package com.lucid.cognitivepacing.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TelemetryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTelemetry(telemetry: TelemetryEntity)

    @Query("SELECT * FROM telemetry_logs WHERE timestamp >= :startTime ORDER BY timestamp DESC")
    suspend fun getRecentTelemetry(startTime: Long): List<TelemetryEntity>

    @Query("DELETE FROM telemetry_logs WHERE timestamp < :thresholdTime")
    suspend fun clearOldLogs(thresholdTime: Long)
}

package com.lucid.cognitivepacing.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "telemetry_logs")
data class TelemetryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val packageName: String,
    val scrollCount: Int,
    val typingCount: Int,
    val sessionDurationSeconds: Long
)

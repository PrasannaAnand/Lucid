package com.lucid.cognitivepacing.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "intervention_logs")
data class InterventionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val packageName: String,
    val level: String,
    val feedback: String? = null
)

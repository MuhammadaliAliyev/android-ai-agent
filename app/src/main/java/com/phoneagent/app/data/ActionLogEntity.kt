package com.phoneagent.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val userGoal: String,
    val stepNumber: Int,
    val thought: String,
    val action: String,
    val status: String
)

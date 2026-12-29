package com.phoneagent.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.phoneagent.app.llm.AgentStepDecision
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "saved_workflows")
data class SavedWorkflowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val goal: String,
    val stepsJson: String = "[]",
    val useMacroReplay: Boolean = true,
    val scheduleType: String = SCHEDULE_NONE,
    val scheduleHour: Int = 9,
    val scheduleMinute: Int = 0,
    val intervalHours: Int = 24,
    val isEnabled: Boolean = true,
    val runCount: Int = 0,
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val SCHEDULE_NONE = "none"
        const val SCHEDULE_DAILY = "daily"
        const val SCHEDULE_INTERVAL = "interval"
    }
}

object WorkflowCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeSteps(steps: List<AgentStepDecision>): String =
        runCatching { json.encodeToString(steps) }.getOrDefault("[]")

    fun decodeSteps(stepsJson: String): List<AgentStepDecision> {
        if (stepsJson.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AgentStepDecision>>(stepsJson) }
            .getOrDefault(emptyList())
    }
}

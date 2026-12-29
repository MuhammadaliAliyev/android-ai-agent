package com.phoneagent.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.phoneagent.app.llm.AgentStepDecision
import kotlinx.serialization.Serializable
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

@Serializable
data class ExportedWorkflow(
    val name: String,
    val goal: String,
    val stepsJson: String = "[]",
    val useMacroReplay: Boolean = true,
    val scheduleType: String = SavedWorkflowEntity.SCHEDULE_NONE,
    val scheduleHour: Int = 9,
    val scheduleMinute: Int = 0,
    val intervalHours: Int = 24,
    val isEnabled: Boolean = true
)

@Serializable
data class WorkflowBackupBundle(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val workflows: List<ExportedWorkflow> = emptyList()
)

object WorkflowCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun encodeSteps(steps: List<AgentStepDecision>): String =
        runCatching { json.encodeToString(steps) }.getOrDefault("[]")

    fun decodeSteps(stepsJson: String): List<AgentStepDecision> {
        if (stepsJson.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AgentStepDecision>>(stepsJson) }
            .getOrDefault(emptyList())
    }

    fun exportBackup(workflows: List<SavedWorkflowEntity>): String {
        val bundle = WorkflowBackupBundle(
            version = 1,
            workflows = workflows.map { w ->
                ExportedWorkflow(
                    name = w.name,
                    goal = w.goal,
                    stepsJson = w.stepsJson,
                    useMacroReplay = w.useMacroReplay,
                    scheduleType = w.scheduleType,
                    scheduleHour = w.scheduleHour,
                    scheduleMinute = w.scheduleMinute,
                    intervalHours = w.intervalHours,
                    isEnabled = w.isEnabled
                )
            }
        )
        return json.encodeToString(bundle)
    }

    fun importBackup(rawJson: String): Result<List<SavedWorkflowEntity>> = runCatching {
        require(rawJson.isNotBlank()) { "Empty backup JSON" }
        val bundle = json.decodeFromString<WorkflowBackupBundle>(rawJson)
        val validSchedules = setOf(
            SavedWorkflowEntity.SCHEDULE_NONE,
            SavedWorkflowEntity.SCHEDULE_DAILY,
            SavedWorkflowEntity.SCHEDULE_INTERVAL
        )
        bundle.workflows
            .filter { it.name.isNotBlank() && it.goal.isNotBlank() }
            .map { e ->
                SavedWorkflowEntity(
                    name = e.name.trim(),
                    goal = e.goal.trim(),
                    stepsJson = encodeSteps(decodeSteps(e.stepsJson)),
                    useMacroReplay = e.useMacroReplay,
                    scheduleType = if (e.scheduleType in validSchedules) e.scheduleType else SavedWorkflowEntity.SCHEDULE_NONE,
                    scheduleHour = e.scheduleHour.coerceIn(0, 23),
                    scheduleMinute = e.scheduleMinute.coerceIn(0, 59),
                    intervalHours = e.intervalHours.coerceIn(1, 168),
                    isEnabled = e.isEnabled
                )
            }
    }

    private val templateVarRegex = Regex("\\{([a-zA-Z0-9_]{1,24})\\}")

    fun extractTemplateVariables(goal: String, stepsJson: String = ""): List<String> {
        val found = LinkedHashSet<String>()
        templateVarRegex.findAll(goal).forEach { found.add(it.groupValues[1]) }
        templateVarRegex.findAll(stepsJson).forEach { found.add(it.groupValues[1]) }
        return found.toList()
    }

    fun applyTemplateVariables(text: String, values: Map<String, String>): String {
        if (values.isEmpty()) return text
        var result = text
        values.forEach { (key, value) ->
            result = result.replace("{$key}", value)
        }
        return result
    }

    fun resolveWorkflowWithVariables(
        workflow: SavedWorkflowEntity,
        values: Map<String, String>
    ): SavedWorkflowEntity {
        if (values.isEmpty()) return workflow
        return workflow.copy(
            goal = applyTemplateVariables(workflow.goal, values),
            stepsJson = applyTemplateVariables(workflow.stepsJson, values)
        )
    }
}

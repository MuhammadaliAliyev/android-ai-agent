package com.phoneagent.app.agent

import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.AgentStepDecision
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.StrictActionParser
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.safety.SafetyGuardrail
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class TraceItem(
    val step: Int,
    val thought: String,
    val action: String,
    val status: String
)

@Singleton
class AgentOrchestrator @Inject constructor(
    private val llmRouter: HybridLlmRouter,
    private val systemActions: SystemActionHandler,
    private val safetyGuardrail: SafetyGuardrail,
    private val settingsRepo: SettingsRepository,
    private val actionLogDao: ActionLogDao
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _trace = MutableStateFlow<List<TraceItem>>(emptyList())
    val trace: StateFlow<List<TraceItem>> = _trace

    @Volatile
    private var stopRequested = false

    private val systemPrompt = """
You are PhoneAgent, an autonomous Android controller.
Return ONLY a valid JSON object matching this schema:
{"thought":"short reasoning","action":"tap|long_press|input_text|scroll|global_action|open_app|wait|done","params":{},"requires_confirmation":false,"is_done":false,"message":"optional final message"}
Action params:
- tap / long_press: {"node_id": 12}
- input_text: {"node_id": 5, "text": "hello"}
- scroll: {"direction": "DOWN|UP|LEFT|RIGHT"}
- global_action: {"name": "BACK|HOME|RECENTS|NOTIFICATIONS|QUICK_SETTINGS"}
- open_app: {"app": "Telegram"}
- wait: {"ms": 1000}
Set requires_confirmation=true for payments, deletions, purchases, or sending final messages.
""".trimIndent()

    fun stop() {
        stopRequested = true
        _isRunning.value = false
        OverlayHudService.statusFlow.value = "Stopped"
    }

    suspend fun runTask(userGoal: String): String {
        val service = AgentAccessibilityService.instance
            ?: return "Accessibility Service is not enabled. Please enable it in Permissions."

        stopRequested = false
        _isRunning.value = true
        _trace.value = emptyList()
        OverlayHudService.onEmergencyStop = { stop() }

        val cfg = settingsRepo.settings.value
        val history = mutableListOf<String>()
        var lastUiHash = ""
        var sameUiCount = 0

        try {
            for (step in 1..cfg.maxSteps) {
                if (stopRequested) return "Stopped by user."

                OverlayHudService.statusFlow.value = "Step $step: Observing..."
                val uiJson = service.observeScreenJson()
                val pkg = AgentAccessibilityService.currentPackage.value

                if (uiJson == lastUiHash) sameUiCount++ else sameUiCount = 0
                lastUiHash = uiJson
                if (sameUiCount >= 3) {
                    return "Aborted: UI did not change after repeated actions."
                }

                OverlayHudService.statusFlow.value = "Step $step: Thinking..."
                val userPrompt = buildString {
                    appendLine("Goal: $userGoal")
                    appendLine("Current App: $pkg")
                    appendLine("Recent History: ${history.takeLast(5).joinToString(" | ")}")
                    appendLine("UI Elements: ${uiJson.take(6000)}")
                }

                val provider = llmRouter.activeProvider(step)
                val rawResp = provider.generateNextAction(systemPrompt, userPrompt)
                    .getOrElse { err ->
                        recordStep(userGoal, step, err.message ?: "LLM error", "error", "FAILED")
                        return "AI Error: ${err.message}"
                    }

                val parsed = StrictActionParser.parse(rawResp)
                if (parsed.isFailure) {
                    recordStep(userGoal, step, "Invalid JSON: ${parsed.exceptionOrNull()?.message}", "parse_error", "RETRY")
                continue
                }
                val decision = parsed.getOrThrow()

                if (decision.isDone || decision.action == "done") {
                    recordStep(userGoal, step, decision.thought, "done", "OK")
                    OverlayHudService.statusFlow.value = "Done"
                    return decision.message ?: "Task completed."
                }

                if (cfg.safetyConfirmEnabled && safetyGuardrail.isSensitiveAction(decision.thought, decision.params.toString(), decision.requiresConfirmation)) {
                    OverlayHudService.statusFlow.value = "Waiting for confirmation..."
                    val approved = safetyGuardrail.requestUserApproval("${decision.action}: ${decision.thought}")
                    if (!approved) {
                        recordStep(userGoal, step, decision.thought, decision.action, "CANCELLED")
                        return "Action cancelled by user."
                    }
                }

                OverlayHudService.statusFlow.value = "Step $step: ${decision.action}..."
                val ok = executeDecision(service, decision)
                val status = if (ok) "OK" else "FAILED"
                history.add("Step $step: ${decision.action}(${decision.params}) -> $status")
                recordStep(userGoal, step, decision.thought, decision.action, status)

                delay(900)
            }
            return "Reached max steps (${cfg.maxSteps})."
        } catch (e: CancellationException) {
            return "Cancelled."
        } finally {
            _isRunning.value = false
        }
    }

    private suspend fun executeDecision(service: AgentAccessibilityService, d: AgentStepDecision): Boolean {
        return when (d.action.lowercase()) {
            "tap" -> d.intParam("node_id")?.let { service.tapNode(it) } ?: false
            "long_press" -> d.intParam("node_id")?.let { service.longPressNode(it) } ?: false
            "input_text" -> {
                val id = d.intParam("node_id") ?: return false
                val text = d.stringParam("text") ?: return false
                service.inputText(id, text)
            }
            "scroll" -> service.scroll(d.stringParam("direction") ?: "DOWN")
            "global_action" -> service.executeGlobalAction(d.stringParam("name") ?: "BACK")
            "open_app" -> systemActions.openApp(d.stringParam("app") ?: "")
            "wait" -> {
                service.waitMs((d.intParam("ms") ?: 1000).toLong())
                true
            }
            else -> false
        }
    }

    private suspend fun recordStep(goal: String, step: Int, thought: String, action: String, status: String) {
        _trace.value = _trace.value + TraceItem(step, thought, action, status)
        actionLogDao.insert(
            ActionLogEntity(
                userGoal = goal,
                stepNumber = step,
                thought = thought,
                action = action,
                status = status
            )
        )
    }
}

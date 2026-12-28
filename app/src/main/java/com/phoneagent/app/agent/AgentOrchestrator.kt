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
import com.phoneagent.app.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class TraceItem(
    val step: Int,
    val thought: String,
    val action: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isError: Boolean = false,
    val stepsExecuted: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

@Singleton
class AgentOrchestrator @Inject constructor(
    private val llmRouter: HybridLlmRouter,
    private val systemActions: SystemActionHandler,
    private val safetyGuardrail: SafetyGuardrail,
    private val settingsRepo: SettingsRepository,
    private val actionLogDao: ActionLogDao,
    private val voiceManager: VoiceManager
) {
    private val orchestratorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    private val msgIdGen = AtomicLong(1L)

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _currentGoal = MutableStateFlow("")
    val currentGoal: StateFlow<String> = _currentGoal

    private val _currentStep = MutableStateFlow(0)
    val currentStep: StateFlow<Int> = _currentStep

    private val _statusMessage = MutableStateFlow("Idle")
    val statusMessage: StateFlow<String> = _statusMessage

    private val _lastResult = MutableStateFlow("")
    val lastResult: StateFlow<String> = _lastResult

    private val _trace = MutableStateFlow<List<TraceItem>>(emptyList())
    val trace: StateFlow<List<TraceItem>> = _trace

    private val _conversation = MutableStateFlow<List<ChatMessage>>(emptyList())
    val conversation: StateFlow<List<ChatMessage>> = _conversation

    @Volatile
    private var stopRequested = false

    private fun buildSystemPrompt(langCode: String): String {
        val replyLang = if (langCode == "uz") "Uzbek (O'zbek tilida)" else "English"
        return """
You are PhoneAgent, an autonomous Android AI Assistant capable of controlling the phone and answering user requests.
Always write `thought` and final `message` in $replyLang.
Return ONLY a valid JSON object matching this exact schema:
{"thought":"short reasoning","action":"tap|tap_coordinates|long_press|input_text|scroll|global_action|open_app|open_settings|flashlight|volume|set_alarm|dial|open_sms|wait|done","params":{},"requires_confirmation":false,"is_done":false,"message":"optional final answer"}

Action params reference:
- tap / long_press: {"node_id": 12}
- tap_coordinates: {"x": 540, "y": 1200}
- input_text: {"node_id": 5, "text": "hello"}
- scroll: {"direction": "DOWN|UP|LEFT|RIGHT"}
- global_action: {"name": "BACK|HOME|RECENTS|NOTIFICATIONS|QUICK_SETTINGS"}
- open_app: {"app": "Telegram"}
- open_settings: {"panel": "WIFI|BLUETOOTH|DISPLAY|SOUND|LOCATION|BATTERY|SETTINGS"}
- flashlight: {"enable": true}
- volume: {"direction": "UP|DOWN"}
- set_alarm: {"hour": 7, "minute": 30, "message": "Alarm"}
- dial: {"phone": "+998901234567"}
- open_sms: {"phone": "+998901234567", "body": "Text"}
- wait: {"ms": 1000}
- done: {"message": "Final response to user"} (also set "is_done": true)

Rules:
1. If the user asks a general question or the goal is already achieved, immediately return action="done", is_done=true, and put your helpful answer in `message`.
2. Set requires_confirmation=true before payments, money transfers, deleting data/messages, purchases, or sending final messages.
""".trimIndent()
    }

    /**
     * Launches the task inside the application-scoped [orchestratorScope] so the agent continues
     * running reliably in the background even if the user leaves or closes MainActivity.
     */
    fun startTask(userGoal: String, onStarted: (() -> Unit)? = null) {
        val cleanGoal = userGoal.trim()
        if (cleanGoal.isEmpty() || _isRunning.value) return

        appendMessage(isUser = true, text = cleanGoal)
        onStarted?.invoke()

        activeJob = orchestratorScope.launch {
            val cfg = settingsRepo.settings.value
            val runningLabel = if (cfg.language == "uz") "Bajarilmoqda..." else "Running..."
            _lastResult.value = runningLabel
            val result = runTask(cleanGoal)
            _lastResult.value = result
            val isErr = result.startsWith("AI Error") ||
                result.startsWith("AI xatosi") ||
                result.contains("Accessibility Service") ||
                result.contains("Maxsus imkoniyatlar")
            appendMessage(
                isUser = false,
                text = result,
                isError = isErr,
                stepsExecuted = _trace.value.size
            )
            if (settingsRepo.settings.value.voiceOutputEnabled) {
                voiceManager.speak(result, settingsRepo.settings.value.language)
            }
        }
    }

    fun clearConversation() {
        _conversation.value = emptyList()
        _trace.value = emptyList()
        _lastResult.value = ""
    }

    fun stop() {
        stopRequested = true
        safetyGuardrail.resolve(false)
        activeJob?.cancel()
        activeJob = null
        _isRunning.value = false
        _currentStep.value = 0
        voiceManager.stopSpeaking()
        val isUz = settingsRepo.settings.value.language == "uz"
        val stoppedText = if (isUz) "To'xtatildi" else "Stopped"
        updateStatus(stoppedText)
    }

    suspend fun runTask(userGoal: String): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"

        val service = AgentAccessibilityService.instance
        if (service == null) {
            val msg = if (isUz) {
                "Maxsus imkoniyatlar (Accessibility Service) yoqilmagan. 'Sozlash' bo'limidan PhoneAgent Boshqaruv Tizimini yoqing."
            } else {
                "Accessibility Service is not enabled. Please enable it in the Setup tab."
            }
            updateStatus(if (isUz) "Ruxsat kerak" else "Setup needed")
            return msg
        }

        stopRequested = false
        _isRunning.value = true
        _currentGoal.value = userGoal
        _currentStep.value = 0
        _trace.value = emptyList()
        OverlayHudService.onEmergencyStop = { stop() }

        val history = mutableListOf<String>()
        var lastUiSignature = ""
        var sameUiCount = 0
        val maxSteps = cfg.maxSteps
        val sysPrompt = buildSystemPrompt(cfg.language)

        try {
            for (step in 1..maxSteps) {
                if (stopRequested) {
                    return if (isUz) "Foydalanuvchi tomonidan to'xtatildi." else "Stopped by user."
                }
                _currentStep.value = step

                updateStatus(
                    if (isUz) "$step/$maxSteps • Ekran kuzatilmoqda..." else "Step $step/$maxSteps • Observing..."
                )
                val uiJson = service.observeScreenJson()
                val pkg = AgentAccessibilityService.currentPackage.value

                val currentSignature = "$pkg|$uiJson"
                if (step > 1 && currentSignature == lastUiSignature) {
                    sameUiCount++
                } else {
                    sameUiCount = 0
                }
                lastUiSignature = currentSignature

                if (sameUiCount >= cfg.loopThreshold) {
                    val abortMsg = if (isUz) {
                        "To'xtatildi: ekran ${cfg.loopThreshold} marta ketma-ket o'zgarmadi."
                    } else {
                        "Aborted: UI did not change after ${cfg.loopThreshold} repeated actions."
                    }
                    updateStatus(if (isUz) "To'xtatildi" else "Aborted")
                    return abortMsg
                }

                updateStatus(
                    if (isUz) "$step/$maxSteps • AI o'ylamoqda..." else "Step $step/$maxSteps • Thinking..."
                )
                val userPrompt = buildString {
                    appendLine("Goal: $userGoal")
                    appendLine("Step: $step of $maxSteps")
                    appendLine("Current Foreground App: ${pkg.ifBlank { "unknown" }}")
                    appendLine("Recent History: ${history.takeLast(5).joinToString(" | ").ifBlank { "none" }}")
                    if (sameUiCount >= 1) {
                        appendLine("WARNING: Screen did not change after the previous action. Try a different node, scroll, or open_app.")
                    }
                    appendLine("Visible UI Elements: ${uiJson.take(6500)}")
                }

                val provider = llmRouter.activeProvider(step)
                val rawResp = provider.generateNextAction(sysPrompt, userPrompt)
                    .getOrElse { err ->
                        val errMsg = err.message ?: "LLM error"
                        recordStep(userGoal, step, errMsg, "error", "FAILED")
                        updateStatus(if (isUz) "Xatolik" else "Error")
                        return if (isUz) "AI xatosi: $errMsg" else "AI Error: $errMsg"
                    }

                val parsed = StrictActionParser.parse(rawResp)
                if (parsed.isFailure) {
                    recordStep(
                        userGoal,
                        step,
                        "Invalid JSON: ${parsed.exceptionOrNull()?.message}",
                        "parse_error",
                        "RETRY"
                    )
                    continue
                }
                val decision = parsed.getOrThrow()

                if (decision.isDone || decision.action.equals("done", ignoreCase = true)) {
                    val doneText = decision.message?.takeIf { it.isNotBlank() }
                        ?: decision.thought.takeIf { it.isNotBlank() }
                        ?: if (isUz) "Vazifa bajarildi." else "Task completed."
                    recordStep(userGoal, step, decision.thought.ifBlank { doneText }, "done", "OK")
                    updateStatus(if (isUz) "Bajarildi ✓" else "Done ✓")
                    return doneText
                }

                if (cfg.safetyConfirmEnabled &&
                    safetyGuardrail.isSensitiveAction(decision.thought, decision.params.toString(), decision.requiresConfirmation)
                ) {
                    updateStatus(
                        if (isUz) "Tasdiqlash kutilmoqda..." else "Waiting for confirmation..."
                    )
                    val approved = safetyGuardrail.requestUserApproval("${decision.action}: ${decision.thought}")
                    if (!approved) {
                        recordStep(userGoal, step, decision.thought, decision.action, "CANCELLED")
                        updateStatus(if (isUz) "Bekor qilindi" else "Cancelled")
                        return if (isUz) "Amal foydalanuvchi tomonidan bekor qilindi." else "Action cancelled by user."
                    }
                }

                updateStatus("$step/$maxSteps • ${decision.action}")
                val ok = executeDecision(service, decision)
                val status = if (ok) "OK" else "FAILED"
                history.add("Step $step: ${decision.action}(${decision.params}) -> $status")
                recordStep(userGoal, step, decision.thought, decision.action, status)

                delay(cfg.stepDelayMs.toLong())
            }

            updateStatus(if (isUz) "Limitga yetdi ($maxSteps)" else "Max steps ($maxSteps)")
            return if (isUz) {
                "Maksimal qadamlar soniga ($maxSteps) yetildi. Sozlamalardan Max Steps qiymatini oshirishingiz mumkin."
            } else {
                "Reached max steps ($maxSteps). You can increase Max Steps in Settings."
            }
        } catch (_: CancellationException) {
            updateStatus(if (isUz) "To'xtatildi" else "Cancelled")
            return if (isUz) "To'xtatildi." else "Cancelled."
        } finally {
            _isRunning.value = false
            _currentStep.value = 0
        }
    }

    internal suspend fun executeDecision(service: AgentAccessibilityService?, d: AgentStepDecision): Boolean {
        return when (d.action.lowercase()) {
            "tap" -> {
                val s = service ?: return false
                d.intParam("node_id")?.let { s.tapNode(it) } ?: false
            }
            "tap_coordinates" -> {
                val s = service ?: return false
                val x = d.intParam("x")?.toFloat() ?: return false
                val y = d.intParam("y")?.toFloat() ?: return false
                s.tapCoordinates(x, y)
            }
            "long_press" -> {
                val s = service ?: return false
                d.intParam("node_id")?.let { s.longPressNode(it) } ?: false
            }
            "input_text" -> {
                val s = service ?: return false
                val id = d.intParam("node_id") ?: return false
                val text = d.stringParam("text") ?: return false
                s.inputText(id, text)
            }
            "scroll" -> service?.scroll(d.stringParam("direction") ?: "DOWN") ?: false
            "global_action" -> service?.executeGlobalAction(d.stringParam("name") ?: "BACK") ?: false
            "open_app" -> systemActions.openApp(d.stringParam("app") ?: d.stringParam("package") ?: "")
            "open_settings" -> systemActions.openSettingsPanel(d.stringParam("panel") ?: "SETTINGS")
            "flashlight" -> systemActions.toggleFlashlight(d.booleanParam("enable") ?: true)
            "volume" -> {
                val dir = (d.stringParam("direction") ?: "UP").uppercase()
                systemActions.adjustVolume(raise = dir != "DOWN")
            }
            "set_alarm" -> {
                val hour = d.intParam("hour") ?: return false
                val minute = d.intParam("minute") ?: 0
                val msg = d.stringParam("message") ?: "PhoneAgent"
                systemActions.setAlarm(hour, minute, msg)
            }
            "dial" -> systemActions.dialNumber(d.stringParam("phone") ?: "")
            "open_sms" -> systemActions.openSms(
                d.stringParam("phone") ?: "",
                d.stringParam("body") ?: d.stringParam("text") ?: ""
            )
            "wait" -> {
                val ms = (d.intParam("ms") ?: 1000).toLong().coerceIn(100L, 10_000L)
                if (service != null) service.waitMs(ms) else delay(ms)
                true
            }
            else -> false
        }
    }

    private fun updateStatus(status: String) {
        _statusMessage.value = status
        OverlayHudService.statusFlow.value = status
    }

    private fun appendMessage(
        isUser: Boolean,
        text: String,
        isError: Boolean = false,
        stepsExecuted: Int = 0
    ) {
        val next = ChatMessage(
            id = msgIdGen.getAndIncrement(),
            isUser = isUser,
            text = text,
            isError = isError,
            stepsExecuted = stepsExecuted
        )
        _conversation.value = (_conversation.value + next).takeLast(60)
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

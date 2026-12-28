#!/bin/bash
set -e

mkdir -p app/src/main/java/com/phoneagent/app/voice \
         app/src/main/java/com/phoneagent/app/agent \
         app/src/main/java/com/phoneagent/app/ui/screens

cat << 'EOF' > app/src/main/java/com/phoneagent/app/voice/VoiceManager.kt
package com.phoneagent.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("uz", "UZ")
            }
        }
    }

    fun speak(text: String, langCode: String = "uz") {
        val locale = if (langCode == "uz") Locale("uz", "UZ") else Locale.US
        tts?.language = locale
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "agent_tts")
    }

    fun startListening(langCode: String, onResult: (String) -> Unit, onError: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition not available")
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) { onError("STT Error: $error") }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!text.isNullOrBlank()) onResult(text)
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (langCode == "uz") "uz-UZ" else "en-US")
        }
        speechRecognizer?.startListening(intent)
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
    }
}
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/agent/AgentOrchestrator.kt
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

                val decision = StrictActionParser.parse(rawResp)
                    .getOrElse { err ->
                        recordStep(userGoal, step, "Invalid JSON: ${err.message}", "parse_error", "RETRY")
                        continue
                    }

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
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/ui/MainViewModel.kt
package com.phoneagent.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.voice.VoiceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val orchestrator: AgentOrchestrator,
    private val settingsRepo: SettingsRepository,
    private val actionLogDao: ActionLogDao,
    val voiceManager: VoiceManager
) : ViewModel() {

    val settings: StateFlow<AgentSettings> = settingsRepo.settings
    val isRunning = orchestrator.isRunning
    val trace = orchestrator.trace
    val logs = actionLogDao.observeRecentLogs().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _lastResult = MutableStateFlow("")
    val lastResult: StateFlow<String> = _lastResult

    private var currentJob: Job? = null

    fun submitGoal(goal: String) {
        if (goal.isBlank() || isRunning.value) return
        currentJob = viewModelScope.launch {
            _lastResult.value = "Running..."
            val result = orchestrator.runTask(goal)
            _lastResult.value = result
            voiceManager.speak(result, settings.value.language)
        }
    }

    fun stopAgent() {
        orchestrator.stop()
        currentJob?.cancel()
    }

    fun setAiMode(mode: AiMode) = settingsRepo.update { it.copy(aiMode = mode) }
    fun updateSettings(transform: (AgentSettings) -> AgentSettings) = settingsRepo.update(transform)
    fun clearLogs() = viewModelScope.launch { actionLogDao.clearAll() }
}
EOF

cat << 'EOF' > app/src/main/java/com/phoneagent/app/ui/screens/PhoneAgentScreens.kt
package com.phoneagent.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel

@Composable
fun ChatHomeScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val trace by vm.trace.collectAsState()
    val lastResult by vm.lastResult.collectAsState()
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("PhoneAgent AI", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.aiMode == mode,
                    onClick = { vm.setAiMode(mode) },
                    label = { Text(mode.name.replace("_", " ")) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (lastResult.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(lastResult, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(trace) { item ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Step ${item.step}: ${item.action} [${item.status}]", style = MaterialTheme.typography.labelLarge)
                        Text(item.thought, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Buyruq yozing / Type command...") }
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = {
                vm.voiceManager.startListening(
                    langCode = settings.language,
                    onResult = { recognized -> input = recognized },
                    onError = {}
                )
            }) { Icon(Icons.Default.Mic, contentDescription = "Voice") }

            if (isRunning) {
                Button(onClick = { vm.stopAgent() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text("STOP")
                }
            } else {
                Button(onClick = {
                    val goal = input
                    input = ""
                    vm.submitGoal(goal)
                }) { Text("Run") }
            }
        }
    }
}

@Composable
fun PermissionsWizardScreen() {
    val context = LocalContext.current
    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayGranted = Settings.canDrawOverlays(context)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Permissions & Setup", style = MaterialTheme.typography.headlineSmall)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("1. Accessibility Service: ${if (accessibilityConnected) "ENABLED" else "DISABLED"}")
                Spacer(Modifier.height(6.dp))
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text("Open Accessibility Settings")
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("2. Display Over Other Apps (HUD): ${if (overlayGranted) "ENABLED" else "DISABLED"}")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }) { Text("Grant Overlay") }
                    if (overlayGranted) {
                        OutlinedButton(onClick = {
                            context.startService(Intent(context, OverlayHudService::class.java))
                        }) { Text("Start HUD") }
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("3. Battery Optimization Exemption")
                Spacer(Modifier.height(6.dp))
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                    Text("Open Battery Settings")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var modelName by remember(settings.cloudModelName) { mutableStateOf(settings.cloudModelName) }
    var baseUrl by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var localPath by remember(settings.localModelPath) { mutableStateOf(settings.localModelPath) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Models & API Settings", style = MaterialTheme.typography.headlineSmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CloudProviderType.entries.forEach { p ->
                FilterChip(
                    selected = settings.cloudProvider == p,
                    onClick = { vm.updateSettings { it.copy(cloudProvider = p) } },
                    label = { Text(p.name) }
                )
            }
        }

        OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Cloud Model (e.g. gemini-2.5-flash)") }, modifier = Modifier.fillMaxWidth())
        if (settings.cloudProvider == CloudProviderType.OPENAI_COMPATIBLE) {
            OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(value = localPath, onValueChange = { localPath = it }, label = { Text("Local SLM Path (.task / .bin)") }, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Safety Confirmation", modifier = Modifier.weight(1f))
            Switch(checked = settings.safetyConfirmEnabled, onCheckedChange = { checked -> vm.updateSettings { it.copy(safetyConfirmEnabled = checked) } })
        }

        Button(onClick = {
            vm.updateSettings {
                it.copy(apiKey = apiKey.trim(), cloudModelName = modelName.trim(), baseUrl = baseUrl.trim(), localModelPath = localPath.trim())
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Save Settings")
        }
    }
}

@Composable
fun ActionLogsScreen(vm: MainViewModel) {
    val logs by vm.logs.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Action Logs", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.clearLogs() }) { Text("Clear") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(logs) { log ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${log.userGoal} (Step ${log.stepNumber})", style = MaterialTheme.typography.labelLarge)
                        Text("${log.action} -> ${log.status}", style = MaterialTheme.typography.bodySmall)
                        Text(log.thought, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
EOF

echo "✅ Yetishmayotgan fayllar yaratildi!"
package com.phoneagent.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.agent.TraceItem
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.ThemeMode
import com.phoneagent.app.data.VisionMode
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.safety.PendingConfirmation
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val voiceManager: VoiceManager,
    private val safetyGuardrail: SafetyGuardrail,
    private val cloudApiProvider: CloudApiProvider,
    private val localSlmProvider: LocalSlmProvider
) : ViewModel() {

    val settings: StateFlow<AgentSettings> = settingsRepo.settings
    val isRunning: StateFlow<Boolean> = orchestrator.isRunning
    val isLiveMode: StateFlow<Boolean> = orchestrator.isLiveMode
    val isVisionActive: StateFlow<Boolean> = orchestrator.isVisionActive
    val currentStep: StateFlow<Int> = orchestrator.currentStep
    val currentGoal: StateFlow<String> = orchestrator.currentGoal
    val statusMessage: StateFlow<String> = orchestrator.statusMessage
    val trace: StateFlow<List<TraceItem>> = orchestrator.trace
    val conversation: StateFlow<List<ChatMessage>> = orchestrator.conversation
    val lastResult: StateFlow<String> = orchestrator.lastResult
    val pendingConfirmation: StateFlow<PendingConfirmation?> = safetyGuardrail.pendingConfirmation

    val isLocalModelLoaded: StateFlow<Boolean> = localSlmProvider.isModelLoaded
    val localTokensPerSec: StateFlow<Float> = localSlmProvider.lastTokensPerSec

    val logs = actionLogDao.observeRecentLogs()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus

    fun submitGoal(goal: String) {
        if (goal.isBlank() || isRunning.value) return
        orchestrator.startTask(goal)
    }

    fun toggleLiveMode() {
        orchestrator.toggleLiveMode()
    }

    fun stopLiveMode() {
        orchestrator.stopLiveMode()
    }

    fun interruptAndListenInLiveMode() {
        orchestrator.interruptAndListenInLiveMode()
    }

    fun stopAgent() {
        orchestrator.stop()
    }

    fun clearConversation() {
        orchestrator.clearConversation()
    }

    fun resolveConfirmation(approved: Boolean) {
        safetyGuardrail.resolve(approved)
    }

    fun setAiMode(mode: AiMode) = settingsRepo.update { it.copy(aiMode = mode) }

    fun cycleVisionMode() {
        settingsRepo.update {
            val next = when (it.visionMode) {
                VisionMode.AUTO_FALLBACK -> VisionMode.ALWAYS
                VisionMode.ALWAYS -> VisionMode.OFF
                VisionMode.OFF -> VisionMode.AUTO_FALLBACK
            }
            it.copy(visionMode = next)
        }
    }

    fun cycleThemeMode() {
        settingsRepo.update {
            val next = when (it.themeMode) {
                ThemeMode.SYSTEM -> ThemeMode.DARK
                ThemeMode.DARK -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.SYSTEM
            }
            it.copy(themeMode = next)
        }
    }

    fun toggleLanguage() {
        settingsRepo.update {
            it.copy(language = if (it.language == "uz") "en" else "uz")
        }
    }

    fun updateSettings(transform: (AgentSettings) -> AgentSettings) {
        settingsRepo.update(transform)
    }

    fun addQuickCommand(command: String) {
        val clean = command.trim()
        if (clean.isEmpty()) return
        settingsRepo.update { cfg ->
            if (cfg.quickCommands.any { it.equals(clean, ignoreCase = true) }) cfg
            else cfg.copy(quickCommands = (cfg.quickCommands + clean).takeLast(12))
        }
    }

    fun removeQuickCommand(command: String) {
        settingsRepo.update { cfg ->
            cfg.copy(quickCommands = cfg.quickCommands.filterNot { it == command })
        }
    }

    fun addProtectedPackage(pkg: String) {
        val clean = pkg.trim().lowercase()
        if (clean.isEmpty()) return
        settingsRepo.update { cfg ->
            cfg.copy(protectedPackages = (cfg.protectedPackages + clean).distinct())
        }
    }

    fun removeProtectedPackage(pkg: String) {
        settingsRepo.update { cfg ->
            cfg.copy(protectedPackages = cfg.protectedPackages.filterNot { it == pkg })
        }
    }

    fun resetProtectedPackages() {
        settingsRepo.update { cfg ->
            cfg.copy(protectedPackages = SafetyGuardrail.DEFAULT_PROTECTED_PACKAGES.sorted())
        }
    }

    fun testCloudApiConnection() {
        if (_isTestingApi.value) return
        viewModelScope.launch {
            _isTestingApi.value = true
            _apiTestStatus.value = null
            val isUz = settings.value.language == "uz"
            val res = cloudApiProvider.testConnection()
            _apiTestStatus.value = res.fold(
                onSuccess = {
                    if (isUz) "✓ Ulanish muvaffaqiyatli! API tayyor." else "✓ Connection successful! API is ready."
                },
                onFailure = { err ->
                    val prefix = if (isUz) "✕ Xatolik: " else "✕ Error: "
                    prefix + (err.message ?: "Unknown error")
                }
            )
            _isTestingApi.value = false
        }
    }

    fun clearApiTestStatus() {
        _apiTestStatus.value = null
    }

    fun unloadLocalModel() {
        localSlmProvider.unload()
    }

    fun getMemorySummaryMb(): Pair<Long, Long> = localSlmProvider.getMemorySummaryMb()

    fun clearLogs() = viewModelScope.launch { actionLogDao.clearAll() }
}

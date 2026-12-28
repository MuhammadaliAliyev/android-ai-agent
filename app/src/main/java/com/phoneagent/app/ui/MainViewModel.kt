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

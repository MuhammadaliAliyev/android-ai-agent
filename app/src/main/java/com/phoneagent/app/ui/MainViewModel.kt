package com.phoneagent.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.agent.TraceItem
import com.phoneagent.app.agent.WorkflowDraft
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.ApiUsageStats
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.ThemeMode
import com.phoneagent.app.data.VisionMode
import com.phoneagent.app.data.WorkflowCodec
import com.phoneagent.app.llm.AvailableModelsResult
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.DownloadedLocalModel
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.safety.PendingConfirmation
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import com.phoneagent.app.workflow.WorkflowScheduler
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
    private val savedWorkflowDao: SavedWorkflowDao,
    private val workflowScheduler: WorkflowScheduler,
    val voiceManager: VoiceManager,
    private val safetyGuardrail: SafetyGuardrail,
    private val cloudApiProvider: CloudApiProvider,
    private val localSlmProvider: LocalSlmProvider,
    private val localModelDownloadManager: LocalModelDownloadManager
) : ViewModel() {

    val settings: StateFlow<AgentSettings> = settingsRepo.settings
    val usageStats: StateFlow<ApiUsageStats> = settingsRepo.usageStats
    val threadUsageStats: StateFlow<Map<Long, ApiUsageStats>> = settingsRepo.threadUsageStats
    val offlinePromptQueue: StateFlow<List<com.phoneagent.app.data.PendingOfflinePrompt>> = settingsRepo.offlinePromptQueue
    val onboardingCompleted: StateFlow<Boolean> = settingsRepo.onboardingCompleted
    val chatThreads: StateFlow<List<com.phoneagent.app.data.ChatThread>> = settingsRepo.chatThreads
    val activeThreadId: StateFlow<Long> = settingsRepo.activeThreadId
    val userMemories: StateFlow<List<com.phoneagent.app.data.UserMemoryFact>> = settingsRepo.userMemories
    val isRunning: StateFlow<Boolean> = orchestrator.isRunning
    val isLiveMode: StateFlow<Boolean> = orchestrator.isLiveMode
    val isVisionActive: StateFlow<Boolean> = orchestrator.isVisionActive
    val currentStep: StateFlow<Int> = orchestrator.currentStep
    val currentGoal: StateFlow<String> = orchestrator.currentGoal
    val statusMessage: StateFlow<String> = orchestrator.statusMessage
    val trace: StateFlow<List<TraceItem>> = orchestrator.trace
    val conversation: StateFlow<List<ChatMessage>> = orchestrator.conversation
    val allChatMessages: StateFlow<List<com.phoneagent.app.data.ChatMessageEntity>> = orchestrator.allChatMessages
    val bookmarkedMessages: StateFlow<List<com.phoneagent.app.data.ChatMessageEntity>> = orchestrator.bookmarkedMessages
    val streamingReply: StateFlow<String> = orchestrator.streamingReply
    val lastResult: StateFlow<String> = orchestrator.lastResult
    val lastWorkflowDraft: StateFlow<WorkflowDraft?> = orchestrator.lastWorkflowDraft
    val pendingConfirmation: StateFlow<PendingConfirmation?> = safetyGuardrail.pendingConfirmation

    val isLocalModelLoaded: StateFlow<Boolean> = localSlmProvider.isModelLoaded
    val loadedLocalModelName: StateFlow<String?> = localSlmProvider.loadedModelName
    val localActiveBackend: StateFlow<String> = localSlmProvider.activeBackend
    val localTokensPerSec: StateFlow<Float> = localSlmProvider.lastTokensPerSec
    val modelDownloadState: StateFlow<ModelDownloadState> = localModelDownloadManager.downloadState
    val downloadedLocalModels: StateFlow<List<DownloadedLocalModel>> = localModelDownloadManager.downloadedModels

    val logs = actionLogDao.observeRecentLogs()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val workflows: StateFlow<List<SavedWorkflowEntity>> = savedWorkflowDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isTestingApi = MutableStateFlow(false)
    val isTestingApi: StateFlow<Boolean> = _isTestingApi

    private val _apiTestStatus = MutableStateFlow<String?>(null)
    val apiTestStatus: StateFlow<String?> = _apiTestStatus

    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels

    private val _availableModels = MutableStateFlow<AvailableModelsResult?>(null)
    val availableModels: StateFlow<AvailableModelsResult?> = _availableModels

    private val _modelsFetchStatus = MutableStateFlow<String?>(null)
    val modelsFetchStatus: StateFlow<String?> = _modelsFetchStatus

    private val _pendingAttachments = MutableStateFlow<List<com.phoneagent.app.data.ChatAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<com.phoneagent.app.data.ChatAttachment>> = _pendingAttachments

    private val _pendingAttachment = MutableStateFlow<com.phoneagent.app.data.ChatAttachment?>(null)
    val pendingAttachment: StateFlow<com.phoneagent.app.data.ChatAttachment?> = _pendingAttachment

    private val _isLoadingAttachment = MutableStateFlow(false)
    val isLoadingAttachment: StateFlow<Boolean> = _isLoadingAttachment

    private val _attachmentError = MutableStateFlow<String?>(null)
    val attachmentError: StateFlow<String?> = _attachmentError

    private val _sharedInputText = MutableStateFlow<String?>(null)
    val sharedInputText: StateFlow<String?> = _sharedInputText

    private val _pendingQuickAction = MutableStateFlow<String?>(null)
    val pendingQuickAction: StateFlow<String?> = _pendingQuickAction

    val recentNotifications: StateFlow<List<com.phoneagent.app.system.CapturedNotification>> =
        com.phoneagent.app.system.NotificationStore.recent

    private val _pendingMemorySuggestion = MutableStateFlow<com.phoneagent.app.data.MemorySuggestion?>(null)
    val pendingMemorySuggestion: StateFlow<com.phoneagent.app.data.MemorySuggestion?> = _pendingMemorySuggestion

    fun enqueueQuickAction(action: String) {
        val clean = action.trim()
        if (clean.isNotEmpty()) {
            _pendingQuickAction.value = clean
        }
    }

    fun consumePendingQuickAction() {
        _pendingQuickAction.value = null
    }

    fun submitGoal(goal: String) {
        val combinedAttachment = com.phoneagent.app.data.AttachmentProcessor.combineAttachments(_pendingAttachments.value)
            ?: _pendingAttachment.value
        if ((goal.isBlank() && combinedAttachment == null) || isRunning.value) return
        _pendingAttachments.value = emptyList()
        _pendingAttachment.value = null
        _attachmentError.value = null
        val candidate = com.phoneagent.app.data.SmartAssistantHelpers.detectMemoryCandidate(
            userMessage = goal,
            existingMemories = userMemories.value
        )
        if (candidate != null) {
            _pendingMemorySuggestion.value = candidate
        }
        orchestrator.startTask(goal, attachment = combinedAttachment)
    }

    fun acceptMemorySuggestion(): Boolean {
        val s = _pendingMemorySuggestion.value ?: return false
        _pendingMemorySuggestion.value = null
        return settingsRepo.addUserMemory(s.fact, s.category) != null
    }

    fun dismissMemorySuggestion() {
        _pendingMemorySuggestion.value = null
    }

    fun startNotificationDigest(listenerEnabled: Boolean = true) {
        if (isRunning.value) return
        orchestrator.startNotificationDigest(listenerEnabled)
    }

    fun startDailyBriefing() {
        if (isRunning.value) return
        orchestrator.startDailyBriefing()
    }

    fun submitVoiceNote(transcript: String) {
        if (isRunning.value || transcript.isBlank()) return
        orchestrator.startVoiceNoteSummary(transcript)
    }

    fun retryOfflinePrompt(item: com.phoneagent.app.data.PendingOfflinePrompt) {
        if (isRunning.value) return
        settingsRepo.removeOfflinePrompt(item.id)
        if (settingsRepo.activeThreadId.value != item.threadId) {
            settingsRepo.selectThread(item.threadId)
        }
        val voicePrefixes = listOf("🎙 Ovozli eslatma:\n", "🎙 Voice Note:\n")
        val matchedPrefix = voicePrefixes.firstOrNull { item.text.startsWith(it) }
        if (matchedPrefix != null) {
            orchestrator.startVoiceNoteSummary(item.text.removePrefix(matchedPrefix).trim())
        } else {
            orchestrator.startTask(item.text)
        }
    }

    fun dismissOfflinePrompt(id: Long) {
        settingsRepo.removeOfflinePrompt(id)
    }

    fun clearOfflineQueue() {
        settingsRepo.clearOfflinePromptQueue()
    }

    fun cycleTtsSpeed(): Float {
        val next = com.phoneagent.app.data.SlashCommandCatalog.nextTtsSpeed(settings.value.ttsSpeed)
        settingsRepo.update { it.copy(ttsSpeed = next) }
        voiceManager.applyLiveTtsSpeed(next)
        return next
    }

    val smartTasks: StateFlow<List<com.phoneagent.app.data.SmartTaskItem>> = settingsRepo.smartTasks

    fun addSmartTask(title: String): Boolean =
        settingsRepo.addSmartTask(title, settingsRepo.activeThreadId.value) != null

    fun addSmartTasksBulk(titles: List<String>): Int =
        settingsRepo.addSmartTasksBulk(titles, settingsRepo.activeThreadId.value)

    fun toggleSmartTask(id: Long) {
        settingsRepo.toggleSmartTask(id)
    }

    fun setSmartTaskDue(id: Long, dueAt: Long) {
        settingsRepo.setSmartTaskDue(id, dueAt)
    }

    fun deleteSmartTask(id: Long) {
        settingsRepo.deleteSmartTask(id)
    }

    fun clearCompletedSmartTasks() {
        settingsRepo.clearCompletedSmartTasks()
    }

    fun toggleMessageChecklistLine(messageId: Long, currentText: String, lineIndex: Int) {
        orchestrator.toggleMessageChecklistLine(messageId, currentText, lineIndex)
    }

    fun toggleMessageBookmark(messageId: Long, currentlyBookmarked: Boolean) {
        orchestrator.toggleMessageBookmark(messageId, currentlyBookmarked)
    }

    fun attachFromUri(context: android.content.Context, uri: android.net.Uri) {
        attachFromUris(context, listOf(uri))
    }

    fun attachFromUris(context: android.content.Context, uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isLoadingAttachment.value = true
            _attachmentError.value = null
            val current = _pendingAttachments.value.toMutableList()
            val maxItems = com.phoneagent.app.data.AttachmentProcessor.MAX_BATCH_ATTACHMENTS
            var firstErr: String? = null
            for (uri in uris) {
                if (current.size >= maxItems) {
                    firstErr = if (settings.value.language == "uz") {
                        "Maksimal $maxItems ta fayl biriktirish mumkin"
                    } else {
                        "You can attach up to $maxItems files at once"
                    }
                    break
                }
                val res = com.phoneagent.app.data.AttachmentProcessor.loadFromUri(
                    context = context,
                    uri = uri,
                    redactSensitiveData = settings.value.redactSensitiveData
                )
                res.fold(
                    onSuccess = { current.add(it) },
                    onFailure = { err ->
                        if (firstErr == null) firstErr = err.message ?: "Could not load attachment"
                    }
                )
            }
            _pendingAttachments.value = current.toList()
            _pendingAttachment.value = current.firstOrNull()
            _attachmentError.value = firstErr
            _isLoadingAttachment.value = false
        }
    }

    fun removeAttachmentAt(index: Int) {
        val current = _pendingAttachments.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _pendingAttachments.value = current.toList()
            _pendingAttachment.value = current.firstOrNull()
            _attachmentError.value = null
        }
    }

    fun clearAttachment() {
        _pendingAttachments.value = emptyList()
        _pendingAttachment.value = null
        _attachmentError.value = null
    }

    fun clearResponseCache() {
        com.phoneagent.app.data.PromptResponseCache.clear()
    }

    fun receiveSharedText(text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            _sharedInputText.value = clean
        }
    }

    fun consumeSharedInputText() {
        _sharedInputText.value = null
    }

    fun startScreenQa(question: String = "") {
        if (isRunning.value) return
        orchestrator.startScreenQa(question)
    }

    fun createChatThread(title: String = "") = settingsRepo.createThread(title)
    fun selectChatThread(threadId: Long) = settingsRepo.selectThread(threadId)
    fun renameChatThread(threadId: Long, newTitle: String) = settingsRepo.renameThread(threadId, newTitle)
    fun deleteChatThread(threadId: Long) {
        orchestrator.deleteThreadMessages(threadId)
        settingsRepo.deleteThread(threadId)
    }

    fun searchChatMessages(query: String): List<com.phoneagent.app.data.ChatSearchHit> =
        com.phoneagent.app.data.ChatUtilities.searchChatMessages(
            messages = orchestrator.allChatMessages.value,
            threads = chatThreads.value,
            query = query
        )

    fun exportActiveConversationMarkdown(): String {
        val activeTitle = chatThreads.value.firstOrNull { it.id == activeThreadId.value }?.title.orEmpty()
        return com.phoneagent.app.data.ChatUtilities.exportConversationAsMarkdown(
            threadTitle = activeTitle,
            messages = conversation.value,
            isUz = settings.value.language == "uz"
        )
    }

    fun regenerateAssistantMessage(assistantMessageId: Long) {
        orchestrator.regenerateMessage(assistantMessageId)
    }

    fun editAndResendUserMessage(userMessageId: Long, newText: String) {
        orchestrator.editAndResendMessage(userMessageId, newText)
    }

    fun addUserMemory(fact: String, category: String = "general") = settingsRepo.addUserMemory(fact, category)
    fun deleteUserMemory(id: Long) = settingsRepo.deleteUserMemory(id)
    fun clearUserMemories() = settingsRepo.clearUserMemories()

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

    fun fetchAvailableModels() {
        if (_isFetchingModels.value) return
        viewModelScope.launch {
            _isFetchingModels.value = true
            _modelsFetchStatus.value = null
            val isUz = settings.value.language == "uz"
            val res = cloudApiProvider.fetchAvailableModels()
            res.fold(
                onSuccess = { result ->
                    _availableModels.value = result
                    val total = result.chatModels.size + result.ttsModels.size + result.sttModels.size
                    _modelsFetchStatus.value = if (isUz) {
                        "✓ $total ta model yuklandi (${result.chatModels.size} chat, ${result.ttsModels.size} TTS)"
                    } else {
                        "✓ Loaded $total models (${result.chatModels.size} chat, ${result.ttsModels.size} TTS)"
                    }
                },
                onFailure = { err ->
                    val prefix = if (isUz) "✕ Yuklab bo'lmadi: " else "✕ Fetch failed: "
                    _modelsFetchStatus.value = prefix + (err.message ?: "Unknown error")
                }
            )
            _isFetchingModels.value = false
        }
    }

    fun clearModelsFetchStatus() {
        _modelsFetchStatus.value = null
    }

    fun resetUsageStats() {
        settingsRepo.resetUsageStats()
    }

    fun resetThreadUsageStats(threadId: Long) {
        settingsRepo.resetThreadUsageStats(threadId)
    }

    fun getThreadDraft(threadId: Long): String = settingsRepo.getThreadDraft(threadId)

    fun saveThreadDraft(threadId: Long, draft: String) {
        settingsRepo.saveThreadDraft(threadId, draft)
    }

    fun toggleThreadPinned(threadId: Long) {
        settingsRepo.toggleThreadPinned(threadId)
    }

    fun updateThreadPersona(threadId: Long, persona: String) {
        settingsRepo.updateThreadPersona(threadId, persona)
    }

    fun markOnboardingCompleted() {
        settingsRepo.markOnboardingCompleted()
    }

    fun reopenOnboardingWizard() {
        settingsRepo.reopenOnboardingWizard()
    }

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate

    private val _updateCheckResult = MutableStateFlow<com.phoneagent.app.system.UpdateCheckResult?>(null)
    val updateCheckResult: StateFlow<com.phoneagent.app.system.UpdateCheckResult?> = _updateCheckResult

    private val _updateCheckError = MutableStateFlow<String?>(null)
    val updateCheckError: StateFlow<String?> = _updateCheckError

    val apkInstallState: StateFlow<com.phoneagent.app.system.ApkInstallState> =
        com.phoneagent.app.system.InAppApkInstaller.state

    fun checkForAppUpdate(currentVersion: String = "6.2.0") {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            _updateCheckError.value = null
            cloudApiProvider.checkLatestRelease(currentVersion).fold(
                onSuccess = { _updateCheckResult.value = it },
                onFailure = { err -> _updateCheckError.value = err.message ?: "Update check failed" }
            )
            _isCheckingUpdate.value = false
        }
    }

    fun downloadAndInstallUpdateApk(
        context: android.content.Context,
        url: String,
        onInstallResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = com.phoneagent.app.system.InAppApkInstaller.downloadApk(context, url)
            res.fold(
                onSuccess = { file ->
                    onInstallResult(com.phoneagent.app.system.InAppApkInstaller.launchSystemInstaller(context, file))
                },
                onFailure = { err -> onInstallResult(Result.failure(err)) }
            )
        }
    }

    fun stageAndInstallLocalApk(
        context: android.content.Context,
        uri: android.net.Uri,
        onInstallResult: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = com.phoneagent.app.system.InAppApkInstaller.stageLocalApkUri(context, uri)
            res.fold(
                onSuccess = { file ->
                    onInstallResult(com.phoneagent.app.system.InAppApkInstaller.launchSystemInstaller(context, file))
                },
                onFailure = { err -> onInstallResult(Result.failure(err)) }
            )
        }
    }

    fun resetApkInstallState() = com.phoneagent.app.system.InAppApkInstaller.resetState()

    /**
     * 1-tap error recovery helper: swaps to configured backup Cloud API if present,
     * otherwise switches to Local SLM if a local model file is configured.
     */
    fun switchToBackupOrLocalProvider(): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        if (cfg.fallbackApiKey.isNotBlank()) {
            settingsRepo.update { cur ->
                cur.copy(
                    aiMode = AiMode.CLOUD_API,
                    cloudProvider = cur.fallbackProvider,
                    apiKey = cur.fallbackApiKey,
                    baseUrl = cur.fallbackBaseUrl,
                    cloudModelName = cur.fallbackModelName,
                    fallbackProvider = cur.cloudProvider,
                    fallbackApiKey = cur.apiKey,
                    fallbackBaseUrl = cur.baseUrl,
                    fallbackModelName = cur.cloudModelName
                )
            }
            return if (isUz) "🔄 Zaxira API provayderiga o'tildi (${cfg.fallbackModelName})"
            else "🔄 Switched to backup API (${cfg.fallbackModelName})"
        }
        if (cfg.localModelPath.isNotBlank() && java.io.File(cfg.localModelPath).exists()) {
            settingsRepo.update { it.copy(aiMode = AiMode.LOCAL) }
            return if (isUz) "📱 Lokal SLM rejimiga o'tildi" else "📱 Switched to Local SLM mode"
        }
        return if (isUz) "Zaxira provayder sozlanmagan" else "No backup provider configured"
    }

    fun exportFullBackupJson(password: String = ""): String {
        val plain = com.phoneagent.app.data.FullBackupCodec.exportAll(
            settings = settingsRepo.settings.value,
            memories = settingsRepo.userMemories.value,
            workflows = workflows.value,
            smartTasks = settingsRepo.smartTasks.value
        )
        return if (password.isBlank()) plain
        else com.phoneagent.app.data.BackupCrypto.encrypt(plain, password)
    }

    fun importFullBackupJson(rawInput: String, password: String = "", onDone: (Result<String>) -> Unit) {
        val isUzMsg = settingsRepo.settings.value.language == "uz"
        val rawJson = if (com.phoneagent.app.data.BackupCrypto.isEncrypted(rawInput)) {
            if (password.isBlank()) {
                onDone(Result.failure(IllegalArgumentException(
                    if (isUzMsg) "Bu zaxira parol bilan himoyalangan — parolni kiriting" else "This backup is password-protected — enter the password"
                )))
                return
            }
            com.phoneagent.app.data.BackupCrypto.decrypt(rawInput, password).getOrElse {
                onDone(Result.failure(IllegalArgumentException(
                    if (isUzMsg) "Parol noto'g'ri yoki fayl buzilgan" else "Wrong password or corrupted file"
                )))
                return
            }
        } else rawInput
        val parsed = com.phoneagent.app.data.FullBackupCodec.importAll(rawJson)
        val data = parsed.getOrElse { err ->
            onDone(Result.failure(err))
            return
        }
        viewModelScope.launch {
            settingsRepo.update { current ->
                com.phoneagent.app.data.FullBackupCodec.applySnapshotToSettings(current, data.settingsSnapshot)
            }
            var memAdded = 0
            data.memories.forEach { m ->
                if (settingsRepo.addUserMemory(m.fact, m.category) != null) memAdded++
            }
            val tasksAdded = settingsRepo.restoreSmartTasks(data.smartTasks)
            val existingWf = workflows.value.map { it.name.trim().lowercase() }.toSet()
            var wfAdded = 0
            data.workflows.forEach { wf ->
                if (wf.name.trim().lowercase() !in existingWf) {
                    val id = savedWorkflowDao.insert(wf)
                    workflowScheduler.syncSchedule(wf.copy(id = id))
                    wfAdded++
                }
            }
            val isUz = settingsRepo.settings.value.language == "uz"
            val summary = if (isUz) {
                "✓ Tiklandi: sozlamalar, $memAdded xotira, $wfAdded makros, $tasksAdded vazifa"
            } else {
                "✓ Restored: settings, $memAdded memories, $wfAdded workflows, $tasksAdded tasks"
            }
            onDone(Result.success(summary))
        }
    }

    fun unloadLocalModel() {
        localSlmProvider.unload()
    }

    fun getMemorySummaryMb(): Pair<Long, Long> = localSlmProvider.getMemorySummaryMb()

    fun clearLogs() = viewModelScope.launch { actionLogDao.clearAll() }

    fun saveWorkflow(
        name: String,
        goal: String,
        stepsJson: String = "[]",
        useMacroReplay: Boolean = true,
        scheduleType: String = SavedWorkflowEntity.SCHEDULE_NONE,
        scheduleHour: Int = 9,
        scheduleMinute: Int = 0,
        intervalHours: Int = 24,
        isEnabled: Boolean = true
    ) {
        val cleanName = name.trim()
        val cleanGoal = goal.trim()
        if (cleanName.isEmpty() || cleanGoal.isEmpty()) return
        viewModelScope.launch {
            val entity = SavedWorkflowEntity(
                name = cleanName,
                goal = cleanGoal,
                stepsJson = stepsJson,
                useMacroReplay = useMacroReplay,
                scheduleType = scheduleType,
                scheduleHour = scheduleHour.coerceIn(0, 23),
                scheduleMinute = scheduleMinute.coerceIn(0, 59),
                intervalHours = intervalHours.coerceIn(1, 168),
                isEnabled = isEnabled
            )
            val id = savedWorkflowDao.insert(entity)
            workflowScheduler.syncSchedule(entity.copy(id = id))
        }
    }

    fun saveLastTaskAsWorkflow(
        name: String,
        useMacroReplay: Boolean = true,
        scheduleType: String = SavedWorkflowEntity.SCHEDULE_NONE,
        scheduleHour: Int = 9,
        scheduleMinute: Int = 0,
        intervalHours: Int = 24
    ) {
        val draft = orchestrator.lastWorkflowDraft.value ?: return
        saveWorkflow(
            name = name.ifBlank { draft.goal.take(32) },
            goal = draft.goal,
            stepsJson = WorkflowCodec.encodeSteps(draft.steps),
            useMacroReplay = useMacroReplay,
            scheduleType = scheduleType,
            scheduleHour = scheduleHour,
            scheduleMinute = scheduleMinute,
            intervalHours = intervalHours
        )
        orchestrator.clearWorkflowDraft()
    }

    fun updateWorkflow(workflow: SavedWorkflowEntity) {
        viewModelScope.launch {
            savedWorkflowDao.update(workflow)
            workflowScheduler.syncSchedule(workflow)
        }
    }

    fun toggleWorkflowEnabled(workflow: SavedWorkflowEntity, enabled: Boolean) {
        viewModelScope.launch {
            val updated = workflow.copy(isEnabled = enabled)
            savedWorkflowDao.setEnabled(workflow.id, enabled)
            workflowScheduler.syncSchedule(updated)
        }
    }

    fun deleteWorkflow(workflowId: Long) {
        viewModelScope.launch {
            workflowScheduler.cancelSchedule(workflowId)
            savedWorkflowDao.deleteById(workflowId)
        }
    }

    fun runWorkflow(workflow: SavedWorkflowEntity) {
        if (isRunning.value) return
        orchestrator.startWorkflow(workflow)
    }

    fun dismissWorkflowDraft() {
        orchestrator.clearWorkflowDraft()
    }

    fun exportWorkflowsJson(): String = WorkflowCodec.exportBackup(workflows.value)

    fun importWorkflowsJson(rawJson: String, onComplete: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val parsed = WorkflowCodec.importBackup(rawJson)
            if (parsed.isFailure) {
                onComplete(Result.failure(parsed.exceptionOrNull() ?: IllegalArgumentException("Invalid JSON")))
                return@launch
            }
            val existingKeys = workflows.value.map { "${it.name.lowercase()}|${it.goal.lowercase()}" }.toMutableSet()
            var added = 0
            for (entity in parsed.getOrThrow()) {
                val key = "${entity.name.lowercase()}|${entity.goal.lowercase()}"
                if (existingKeys.add(key)) {
                    val newId = savedWorkflowDao.insert(entity)
                    workflowScheduler.syncSchedule(entity.copy(id = newId))
                    added++
                }
            }
            onComplete(Result.success(added))
        }
    }

    fun downloadLocalModel(modelId: String, url: String, fileName: String? = null) {
        localModelDownloadManager.startDownload(modelId, url, fileName)
    }

    fun cancelModelDownload() {
        localModelDownloadManager.cancelDownload()
    }

    fun clearModelDownloadStatus() {
        localModelDownloadManager.clearDownloadStatus()
    }

    fun deleteDownloadedModel(absolutePath: String) {
        val removed = localModelDownloadManager.deleteModel(absolutePath)
        if (removed && settings.value.localModelPath == absolutePath) {
            settingsRepo.update { it.copy(localModelPath = "") }
        }
    }

    fun refreshDownloadedModels() {
        localModelDownloadManager.refreshDownloadedModels()
    }
}

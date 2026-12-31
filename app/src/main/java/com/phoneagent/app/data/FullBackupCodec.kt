package com.phoneagent.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Safe full-app backup format (v4.2).
 * Explicitly EXCLUDES `apiKey` and `fallbackApiKey` so exported JSON files never leak secrets.
 */
@Serializable
data class SafeSettingsSnapshot(
    val aiMode: String = AiMode.CLOUD_API.name,
    val cloudProvider: String = CloudProviderType.GEMINI.name,
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val cloudModelName: String = "gemini-2.5-flash",
    val streamingChatEnabled: Boolean = true,
    val webSearchEnabled: Boolean = true,
    val sttEngine: String = SttEngine.ANDROID_NATIVE.name,
    val sttModelName: String = "whisper-large-v3-turbo",
    val ttsEngine: String = TtsEngine.ANDROID_NATIVE.name,
    val ttsModelName: String = "gemini-2.5-flash-preview-tts",
    val ttsVoiceName: String = "Kore",
    val ttsSpeed: Float = 1.0f,
    val visionMode: String = VisionMode.AUTO_FALLBACK.name,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val language: String = "uz",
    val maxSteps: Int = 15,
    val stepDelayMs: Int = 900,
    val loopThreshold: Int = 3,
    val temperature: Float = 0.1f,
    val safetyConfirmEnabled: Boolean = true,
    val biometricConfirmEnabled: Boolean = false,
    val redactSensitiveData: Boolean = true,
    val protectBankingApps: Boolean = true,
    val protectedPackages: List<String> = emptyList(),
    val voiceOutputEnabled: Boolean = true,
    val streamingTtsEnabled: Boolean = true,
    val autoSendVoice: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val instantLocalCommandsEnabled: Boolean = true,
    val assistantTone: String = AssistantTone.BALANCED.name,
    val chatFontScale: String = ChatFontScale.NORMAL.name,
    val tokenBudgetLimit: Long = 0L,
    val smartClipboardEnabled: Boolean = true,
    val responseCacheEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val shakeToAskEnabled: Boolean = false,
    val floatingBubbleEnabled: Boolean = true,
    val bubbleOnlyDuringTasks: Boolean = true,
    val quickCommands: List<String> = emptyList()
)

@Serializable
data class FullBackupBundle(
    val formatVersion: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val settings: SafeSettingsSnapshot = SafeSettingsSnapshot(),
    val memories: List<UserMemoryFact> = emptyList(),
    val workflows: List<ExportedWorkflow> = emptyList(),
    val smartTasks: List<SmartTaskItem> = emptyList()
)

data class RestoredBackupData(
    val settingsSnapshot: SafeSettingsSnapshot,
    val memories: List<UserMemoryFact>,
    val workflows: List<SavedWorkflowEntity>,
    val smartTasks: List<SmartTaskItem> = emptyList()
)

object FullBackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun exportAll(
        settings: AgentSettings,
        memories: List<UserMemoryFact>,
        workflows: List<SavedWorkflowEntity>,
        smartTasks: List<SmartTaskItem> = emptyList()
    ): String {
        val snapshot = SafeSettingsSnapshot(
            aiMode = settings.aiMode.name,
            cloudProvider = settings.cloudProvider.name,
            baseUrl = settings.baseUrl,
            cloudModelName = settings.cloudModelName,
            streamingChatEnabled = settings.streamingChatEnabled,
            webSearchEnabled = settings.webSearchEnabled,
            sttEngine = settings.sttEngine.name,
            sttModelName = settings.sttModelName,
            ttsEngine = settings.ttsEngine.name,
            ttsModelName = settings.ttsModelName,
            ttsVoiceName = settings.ttsVoiceName,
            ttsSpeed = settings.ttsSpeed,
            visionMode = settings.visionMode.name,
            themeMode = settings.themeMode.name,
            language = settings.language,
            maxSteps = settings.maxSteps,
            stepDelayMs = settings.stepDelayMs,
            loopThreshold = settings.loopThreshold,
            temperature = settings.temperature,
            safetyConfirmEnabled = settings.safetyConfirmEnabled,
            biometricConfirmEnabled = settings.biometricConfirmEnabled,
            redactSensitiveData = settings.redactSensitiveData,
            protectBankingApps = settings.protectBankingApps,
            protectedPackages = settings.protectedPackages,
            voiceOutputEnabled = settings.voiceOutputEnabled,
            streamingTtsEnabled = settings.streamingTtsEnabled,
            autoSendVoice = settings.autoSendVoice,
            hapticFeedbackEnabled = settings.hapticFeedbackEnabled,
            instantLocalCommandsEnabled = settings.instantLocalCommandsEnabled,
            assistantTone = settings.assistantTone.name,
            chatFontScale = settings.chatFontScale.name,
            tokenBudgetLimit = settings.tokenBudgetLimit,
            smartClipboardEnabled = settings.smartClipboardEnabled,
            responseCacheEnabled = settings.responseCacheEnabled,
            appLockEnabled = settings.appLockEnabled,
            shakeToAskEnabled = settings.shakeToAskEnabled,
            floatingBubbleEnabled = settings.floatingBubbleEnabled,
            bubbleOnlyDuringTasks = settings.bubbleOnlyDuringTasks,
            quickCommands = settings.quickCommands
        )
        val exportedWorkflows = workflows.map { w ->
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
        return json.encodeToString(
            FullBackupBundle(
                formatVersion = 2,
                settings = snapshot,
                memories = memories,
                workflows = exportedWorkflows,
                smartTasks = smartTasks.filter { it.title.isNotBlank() }.take(100)
            )
        )
    }

    fun importAll(rawJson: String): Result<RestoredBackupData> = runCatching {
        require(rawJson.isNotBlank()) { "Empty backup JSON" }
        val bundle = json.decodeFromString<FullBackupBundle>(rawJson)
        val validSchedules = setOf(
            SavedWorkflowEntity.SCHEDULE_NONE,
            SavedWorkflowEntity.SCHEDULE_DAILY,
            SavedWorkflowEntity.SCHEDULE_INTERVAL
        )
        val restoredWorkflows = bundle.workflows
            .filter { it.name.isNotBlank() && it.goal.isNotBlank() }
            .map { e ->
                SavedWorkflowEntity(
                    name = e.name.trim(),
                    goal = e.goal.trim(),
                    stepsJson = WorkflowCodec.encodeSteps(WorkflowCodec.decodeSteps(e.stepsJson)),
                    useMacroReplay = e.useMacroReplay,
                    scheduleType = if (e.scheduleType in validSchedules) e.scheduleType else SavedWorkflowEntity.SCHEDULE_NONE,
                    scheduleHour = e.scheduleHour.coerceIn(0, 23),
                    scheduleMinute = e.scheduleMinute.coerceIn(0, 59),
                    intervalHours = e.intervalHours.coerceIn(1, 168),
                    isEnabled = e.isEnabled
                )
            }
        RestoredBackupData(
            settingsSnapshot = bundle.settings,
            memories = bundle.memories.filter { it.fact.isNotBlank() },
            workflows = restoredWorkflows,
            smartTasks = bundle.smartTasks.filter { it.title.isNotBlank() }.take(100)
        )
    }

    fun applySnapshotToSettings(current: AgentSettings, snap: SafeSettingsSnapshot): AgentSettings {
        return current.copy(
            aiMode = runCatching { AiMode.valueOf(snap.aiMode) }.getOrDefault(current.aiMode),
            cloudProvider = runCatching { CloudProviderType.valueOf(snap.cloudProvider) }.getOrDefault(current.cloudProvider),
            baseUrl = snap.baseUrl.ifBlank { current.baseUrl },
            cloudModelName = snap.cloudModelName.ifBlank { current.cloudModelName },
            streamingChatEnabled = snap.streamingChatEnabled,
            webSearchEnabled = snap.webSearchEnabled,
            sttEngine = runCatching { SttEngine.valueOf(snap.sttEngine) }.getOrDefault(current.sttEngine),
            sttModelName = snap.sttModelName.ifBlank { current.sttModelName },
            ttsEngine = runCatching { TtsEngine.valueOf(snap.ttsEngine) }.getOrDefault(current.ttsEngine),
            ttsModelName = snap.ttsModelName.ifBlank { current.ttsModelName },
            ttsVoiceName = snap.ttsVoiceName.ifBlank { current.ttsVoiceName },
            ttsSpeed = snap.ttsSpeed,
            visionMode = runCatching { VisionMode.valueOf(snap.visionMode) }.getOrDefault(current.visionMode),
            themeMode = runCatching { ThemeMode.valueOf(snap.themeMode) }.getOrDefault(current.themeMode),
            language = snap.language,
            maxSteps = snap.maxSteps,
            stepDelayMs = snap.stepDelayMs,
            loopThreshold = snap.loopThreshold,
            temperature = snap.temperature,
            safetyConfirmEnabled = snap.safetyConfirmEnabled,
            biometricConfirmEnabled = snap.biometricConfirmEnabled,
            appLockEnabled = snap.appLockEnabled,
            redactSensitiveData = snap.redactSensitiveData,
            protectBankingApps = snap.protectBankingApps,
            protectedPackages = snap.protectedPackages.ifEmpty { current.protectedPackages },
            voiceOutputEnabled = snap.voiceOutputEnabled,
            streamingTtsEnabled = snap.streamingTtsEnabled,
            autoSendVoice = snap.autoSendVoice,
            hapticFeedbackEnabled = snap.hapticFeedbackEnabled,
            instantLocalCommandsEnabled = snap.instantLocalCommandsEnabled,
            assistantTone = runCatching { AssistantTone.valueOf(snap.assistantTone) }.getOrDefault(current.assistantTone),
            chatFontScale = runCatching { ChatFontScale.valueOf(snap.chatFontScale) }.getOrDefault(current.chatFontScale),
            tokenBudgetLimit = snap.tokenBudgetLimit,
            smartClipboardEnabled = snap.smartClipboardEnabled,
            responseCacheEnabled = snap.responseCacheEnabled,
            shakeToAskEnabled = snap.shakeToAskEnabled,
            floatingBubbleEnabled = snap.floatingBubbleEnabled,
            bubbleOnlyDuringTasks = snap.bubbleOnlyDuringTasks,
            quickCommands = snap.quickCommands
        ).normalized()
    }
}

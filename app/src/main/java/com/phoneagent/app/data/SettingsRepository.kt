package com.phoneagent.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.phoneagent.app.safety.SafetyGuardrail
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

enum class AiMode { LOCAL, CLOUD_API, HYBRID_AUTO }
enum class CloudProviderType { GEMINI, OPENAI_COMPATIBLE }
enum class SttEngine { ANDROID_NATIVE, CLOUD_AI_AUDIO }
enum class TtsEngine { ANDROID_NATIVE, CLOUD_AI }
enum class VisionMode { OFF, AUTO_FALLBACK, ALWAYS }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class LocalDelegate { AUTO, CPU, GPU }
enum class AssistantTone { BALANCED, CONCISE, DETAILED, FORMAL, DEVELOPER }
enum class ChatFontScale(val multiplier: Float) {
    SMALL(0.90f),
    NORMAL(1.00f),
    LARGE(1.16f)
}

@Serializable
data class ChatThread(
    val id: Long,
    val title: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val customPersona: String = ""
)

@Serializable
data class UserMemoryFact(
    val id: Long,
    val fact: String,
    val category: String = "general",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class PendingOfflinePrompt(
    val id: Long,
    val threadId: Long,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
data class SmartTaskItem(
    val id: Long,
    val title: String,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val sourceThreadId: Long = 1L,
    val dueAt: Long = 0L
)

@Serializable
data class ApiUsageStats(
    val totalRequests: Long = 0L,
    val promptTokens: Long = 0L,
    val completionTokens: Long = 0L,
    val visionCalls: Long = 0L,
    val ttsCalls: Long = 0L,
    val fallbackSaves: Long = 0L
) {
    val totalTokens: Long get() = promptTokens + completionTokens

    fun plusApiCall(
        prompt: Long,
        completion: Long,
        usedVision: Boolean,
        usedFallback: Boolean
    ): ApiUsageStats = copy(
        totalRequests = totalRequests + 1L,
        promptTokens = promptTokens + prompt.coerceAtLeast(0L),
        completionTokens = completionTokens + completion.coerceAtLeast(0L),
        visionCalls = visionCalls + if (usedVision) 1L else 0L,
        fallbackSaves = fallbackSaves + if (usedFallback) 1L else 0L
    )

    companion object {
        fun formatCompact(value: Long): String {
            val safe = value.coerceAtLeast(0L)
            return when {
                safe >= 1_000_000L -> String.format(java.util.Locale.US, "%.2fM", safe / 1_000_000.0)
                safe >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", safe / 1_000.0)
                else -> safe.toString()
            }
        }
    }
}

data class AgentSettings(
    val aiMode: AiMode = AiMode.CLOUD_API,
    val cloudProvider: CloudProviderType = CloudProviderType.GEMINI,
    val sttEngine: SttEngine = SttEngine.ANDROID_NATIVE,
    val sttModelName: String = "whisper-large-v3-turbo",
    val ttsEngine: TtsEngine = TtsEngine.ANDROID_NATIVE,
    val ttsModelName: String = "gemini-2.5-flash-preview-tts",
    val ttsVoiceName: String = "Kore",
    val ttsSpeed: Float = 1.0f,
    val visionMode: VisionMode = VisionMode.AUTO_FALLBACK,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val apiKey: String = "",
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val cloudModelName: String = "gemini-2.5-flash",
    val streamingChatEnabled: Boolean = true,
    val webSearchEnabled: Boolean = true,
    val fallbackEnabled: Boolean = false,
    val fallbackProvider: CloudProviderType = CloudProviderType.OPENAI_COMPATIBLE,
    val fallbackApiKey: String = "",
    val fallbackBaseUrl: String = "https://api.groq.com/openai/v1",
    val fallbackModelName: String = "llama-3.3-70b-versatile",
    val localModelPath: String = "",
    val localDelegate: LocalDelegate = LocalDelegate.AUTO,
    val localIdleUnloadMinutes: Int = 3,
    val language: String = "uz",
    val maxSteps: Int = 15,
    val stepDelayMs: Int = 900,
    val loopThreshold: Int = 3,
    val temperature: Float = 0.1f,
    val localMaxTokens: Int = 1024,
    val safetyConfirmEnabled: Boolean = true,
    val biometricConfirmEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val redactSensitiveData: Boolean = true,
    val protectBankingApps: Boolean = true,
    val protectedPackages: List<String> = SafetyGuardrail.DEFAULT_PROTECTED_PACKAGES.sorted(),
    val voiceOutputEnabled: Boolean = true,
    val streamingTtsEnabled: Boolean = true,
    val autoSendVoice: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val instantLocalCommandsEnabled: Boolean = true,
    val assistantTone: AssistantTone = AssistantTone.BALANCED,
    val chatFontScale: ChatFontScale = ChatFontScale.NORMAL,
    val tokenBudgetLimit: Long = 0L,
    val smartClipboardEnabled: Boolean = true,
    val responseCacheEnabled: Boolean = true,
    val shakeToAskEnabled: Boolean = false,
    val floatingBubbleEnabled: Boolean = true,
    val bubbleOnlyDuringTasks: Boolean = true,
    val quickCommands: List<String> = emptyList()
) {
    fun normalized(): AgentSettings = copy(
        language = if (language == "en") "en" else "uz",
        maxSteps = maxSteps.coerceIn(3, 50),
        stepDelayMs = stepDelayMs.coerceIn(300, 3000),
        loopThreshold = loopThreshold.coerceIn(2, 6),
        temperature = temperature.coerceIn(0.0f, 1.0f),
        ttsSpeed = ttsSpeed.coerceIn(0.75f, 1.50f),
        localMaxTokens = localMaxTokens.coerceIn(256, 2048),
        localIdleUnloadMinutes = localIdleUnloadMinutes.coerceIn(0, 30),
        tokenBudgetLimit = tokenBudgetLimit.coerceAtLeast(0L),
        sttModelName = sttModelName.trim().ifBlank { "whisper-large-v3-turbo" },
        ttsModelName = ttsModelName.trim().ifBlank {
            if (cloudProvider == CloudProviderType.GEMINI) "gemini-2.5-flash-preview-tts"
            else "gpt-4o-mini-tts"
        },
        ttsVoiceName = ttsVoiceName.trim().ifBlank {
            if (cloudProvider == CloudProviderType.GEMINI) "Kore" else "alloy"
        },
        fallbackBaseUrl = fallbackBaseUrl.trim().ifBlank { "https://api.groq.com/openai/v1" },
        fallbackModelName = fallbackModelName.trim().ifBlank {
            if (fallbackProvider == CloudProviderType.GEMINI) "gemini-2.5-flash"
            else "llama-3.3-70b-versatile"
        },
        protectedPackages = protectedPackages
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
    )
}

@Singleton
class SettingsRepository(
    private val prefs: SharedPreferences
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(createSecurePrefs(context))

    private val json = Json { ignoreUnknownKeys = true }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AgentSettings> = _settings

    private val _usageStats = MutableStateFlow(loadUsageStats())
    val usageStats: StateFlow<ApiUsageStats> = _usageStats

    private val _threadUsageStats = MutableStateFlow(loadThreadUsageStats())
    val threadUsageStats: StateFlow<Map<Long, ApiUsageStats>> = _threadUsageStats

    private val _threadDrafts = MutableStateFlow(loadThreadDrafts())
    val threadDrafts: StateFlow<Map<Long, String>> = _threadDrafts

    private val _offlinePromptQueue = MutableStateFlow(loadOfflinePromptQueue())
    val offlinePromptQueue: StateFlow<List<PendingOfflinePrompt>> = _offlinePromptQueue

    private val _smartTasks = MutableStateFlow(loadSmartTasks())
    val smartTasks: StateFlow<List<SmartTaskItem>> = _smartTasks

    private val _chatThreads = MutableStateFlow(loadChatThreads())
    val chatThreads: StateFlow<List<ChatThread>> = _chatThreads

    private val _activeThreadId = MutableStateFlow(loadActiveThreadId())
    val activeThreadId: StateFlow<Long> = _activeThreadId

    private val _userMemories = MutableStateFlow(loadUserMemories())
    val userMemories: StateFlow<List<UserMemoryFact>> = _userMemories

    private val _onboardingCompleted = MutableStateFlow(loadOnboardingCompleted())
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted

    private fun loadOnboardingCompleted(): Boolean {
        if (prefs.contains("onboarding_completed")) {
            return prefs.getBoolean("onboarding_completed", false)
        }
        // Automatically treat existing configured installs as onboarded so upgrades aren't interrupted
        val s = _settings.value
        return s.apiKey.isNotBlank() || s.localModelPath.isNotBlank()
    }

    fun markOnboardingCompleted() {
        prefs.edit().putBoolean("onboarding_completed", true).apply()
        _onboardingCompleted.value = true
    }

    fun reopenOnboardingWizard() {
        prefs.edit().putBoolean("onboarding_completed", false).apply()
        _onboardingCompleted.value = false
    }

    private fun sortThreads(threads: List<ChatThread>): List<ChatThread> =
        threads.sortedWith(compareByDescending<ChatThread> { it.isPinned }.thenByDescending { it.updatedAt })

    private fun loadChatThreads(): List<ChatThread> {
        val raw = prefs.getString("chat_threads", null)
        val parsed = if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<ChatThread>>(raw) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return if (parsed.isEmpty()) {
            listOf(ChatThread(id = 1L, title = "Asosiy suhbat"))
        } else {
            sortThreads(parsed)
        }
    }

    private fun loadActiveThreadId(): Long {
        val saved = prefs.getLong("active_thread_id", 1L)
        return if (_chatThreads.value.any { it.id == saved }) saved
        else _chatThreads.value.first().id
    }

    private fun saveChatThreads(threads: List<ChatThread>, activeId: Long = _activeThreadId.value) {
        val nonEmpty = if (threads.isEmpty()) {
            listOf(ChatThread(id = 1L, title = "Asosiy suhbat"))
        } else {
            sortThreads(threads)
        }
        val validActive = if (nonEmpty.any { it.id == activeId }) activeId else nonEmpty.first().id
        prefs.edit()
            .putString("chat_threads", json.encodeToString(nonEmpty))
            .putLong("active_thread_id", validActive)
            .apply()
        _chatThreads.value = nonEmpty
        _activeThreadId.value = validActive
    }

    fun createThread(title: String = ""): ChatThread {
        val nextId = (_chatThreads.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val defaultTitle = if (_settings.value.language == "uz") "Yangi suhbat #$nextId" else "New Chat #$nextId"
        val thread = ChatThread(
            id = nextId,
            title = title.trim().ifBlank { defaultTitle },
            updatedAt = System.currentTimeMillis()
        )
        saveChatThreads(listOf(thread) + _chatThreads.value, activeId = thread.id)
        return thread
    }

    fun selectThread(threadId: Long) {
        if (_chatThreads.value.any { it.id == threadId }) {
            prefs.edit().putLong("active_thread_id", threadId).apply()
            _activeThreadId.value = threadId
        }
    }

    fun renameThread(threadId: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        val updated = _chatThreads.value.map {
            if (it.id == threadId) it.copy(title = clean, updatedAt = System.currentTimeMillis()) else it
        }
        saveChatThreads(updated)
    }

    fun toggleThreadPinned(threadId: Long) {
        val updated = _chatThreads.value.map {
            if (it.id == threadId) it.copy(isPinned = !it.isPinned) else it
        }
        saveChatThreads(updated)
    }

    fun updateThreadPersona(threadId: Long, persona: String) {
        val clean = persona.trim().take(320)
        val updated = _chatThreads.value.map {
            if (it.id == threadId) it.copy(customPersona = clean) else it
        }
        saveChatThreads(updated)
    }

    fun activeThreadPersona(): String =
        _chatThreads.value.firstOrNull { it.id == _activeThreadId.value }?.customPersona.orEmpty()

    fun touchThread(threadId: Long, firstUserMessage: String? = null) {
        val updated = _chatThreads.value.map { t ->
            if (t.id == threadId) {
                val isAutoTitle = t.title.startsWith("Yangi suhbat") ||
                    t.title.startsWith("New Chat") ||
                    t.title == "Asosiy suhbat" ||
                    t.title == "Main Chat"
                val nextTitle = if (isAutoTitle && !firstUserMessage.isNullOrBlank()) {
                    ChatUtilities.generateSmartThreadTitle(firstUserMessage).ifBlank { t.title }
                } else {
                    t.title
                }
                t.copy(title = nextTitle, updatedAt = System.currentTimeMillis())
            } else {
                t
            }
        }
        saveChatThreads(updated)
    }

    fun deleteThread(threadId: Long) {
        val remaining = _chatThreads.value.filterNot { it.id == threadId }
        val nextActive = if (_activeThreadId.value == threadId) {
            remaining.firstOrNull()?.id ?: 1L
        } else {
            _activeThreadId.value
        }
        saveChatThreads(remaining, activeId = nextActive)
        if (_threadUsageStats.value.containsKey(threadId)) {
            saveThreadUsageStats(_threadUsageStats.value - threadId)
        }
        if (_threadDrafts.value.containsKey(threadId)) {
            persistThreadDrafts(_threadDrafts.value - threadId)
        }
        if (_offlinePromptQueue.value.any { it.threadId == threadId }) {
            persistOfflinePromptQueue(_offlinePromptQueue.value.filterNot { it.threadId == threadId })
        }
    }

    private fun loadOfflinePromptQueue(): List<PendingOfflinePrompt> {
        val raw = prefs.getString("offline_prompt_queue", null)
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PendingOfflinePrompt>>(raw)
                .filter { it.text.isNotBlank() }
                .take(15)
        }.getOrDefault(emptyList())
    }

    private fun persistOfflinePromptQueue(list: List<PendingOfflinePrompt>) {
        val bounded = list.filter { it.text.isNotBlank() }.takeLast(15)
        prefs.edit().putString("offline_prompt_queue", json.encodeToString(bounded)).apply()
        _offlinePromptQueue.value = bounded
    }

    fun enqueueOfflinePrompt(threadId: Long, text: String): PendingOfflinePrompt? {
        val clean = text.trim().take(2000)
        if (clean.isEmpty()) return null
        // Deduplicate identical consecutive queued prompt in the same thread
        if (_offlinePromptQueue.value.any { it.threadId == threadId && it.text.equals(clean, ignoreCase = true) }) {
            return _offlinePromptQueue.value.first { it.threadId == threadId && it.text.equals(clean, ignoreCase = true) }
        }
        val nextId = (_offlinePromptQueue.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val item = PendingOfflinePrompt(
            id = nextId,
            threadId = threadId,
            text = clean,
            createdAt = System.currentTimeMillis()
        )
        persistOfflinePromptQueue(_offlinePromptQueue.value + item)
        return item
    }

    fun removeOfflinePrompt(id: Long) {
        persistOfflinePromptQueue(_offlinePromptQueue.value.filterNot { it.id == id })
    }

    fun clearOfflinePromptQueue() {
        persistOfflinePromptQueue(emptyList())
    }

    private fun sortSmartTasks(list: List<SmartTaskItem>): List<SmartTaskItem> =
        list.sortedWith(compareBy<SmartTaskItem> { it.isDone }.thenByDescending { it.createdAt })

    private fun loadSmartTasks(): List<SmartTaskItem> {
        val raw = prefs.getString("smart_tasks", null)
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            sortSmartTasks(
                json.decodeFromString<List<SmartTaskItem>>(raw)
                    .filter { it.title.isNotBlank() }
                    .take(100)
            )
        }.getOrDefault(emptyList())
    }

    private fun persistSmartTasks(list: List<SmartTaskItem>) {
        val bounded = sortSmartTasks(list.filter { it.title.isNotBlank() }).take(100)
        prefs.edit().putString("smart_tasks", json.encodeToString(bounded)).apply()
        _smartTasks.value = bounded
    }

    fun addSmartTask(title: String, sourceThreadId: Long = _activeThreadId.value): SmartTaskItem? {
        val clean = title.trim().take(240)
        if (clean.isEmpty()) return null
        val existing = _smartTasks.value.firstOrNull { !it.isDone && it.title.equals(clean, ignoreCase = true) }
        if (existing != null) return existing
        val nextId = (_smartTasks.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val item = SmartTaskItem(
            id = nextId,
            title = clean,
            isDone = false,
            createdAt = System.currentTimeMillis(),
            sourceThreadId = sourceThreadId
        )
        persistSmartTasks(listOf(item) + _smartTasks.value)
        return item
    }

    fun addSmartTasksBulk(titles: List<String>, sourceThreadId: Long = _activeThreadId.value): Int {
        var added = 0
        val current = _smartTasks.value.toMutableList()
        var nextId = (current.maxOfOrNull { it.id } ?: 0L) + 1L
        val now = System.currentTimeMillis()
        for (raw in titles) {
            val clean = raw.trim().take(240)
            if (clean.isEmpty()) continue
            val dup = current.any { !it.isDone && it.title.equals(clean, ignoreCase = true) }
            if (!dup) {
                current.add(
                    0,
                    SmartTaskItem(
                        id = nextId++,
                        title = clean,
                        isDone = false,
                        createdAt = now + added,
                        sourceThreadId = sourceThreadId
                    )
                )
                added++
            }
        }
        if (added > 0) {
            persistSmartTasks(current)
        }
        return added
    }

    fun toggleSmartTask(id: Long) {
        val updated = _smartTasks.value.map { item ->
            if (item.id == id) item.copy(isDone = !item.isDone) else item
        }
        persistSmartTasks(updated)
    }

    fun markSmartTaskDone(id: Long) {
        persistSmartTasks(_smartTasks.value.map { item ->
            if (item.id == id) item.copy(isDone = true) else item
        })
    }

    /** Sets (dueAt > 0) or clears (dueAt = 0) the reminder time for a task. */
    fun setSmartTaskDue(id: Long, dueAt: Long) {
        persistSmartTasks(_smartTasks.value.map { item ->
            if (item.id == id) item.copy(dueAt = dueAt.coerceAtLeast(0L)) else item
        })
    }

    fun deleteSmartTask(id: Long) {
        persistSmartTasks(_smartTasks.value.filterNot { it.id == id })
    }

    fun clearCompletedSmartTasks() {
        persistSmartTasks(_smartTasks.value.filterNot { it.isDone })
    }

    fun restoreSmartTasks(tasks: List<SmartTaskItem>): Int {
        if (tasks.isEmpty()) return 0
        val current = _smartTasks.value.toMutableList()
        var nextId = (current.maxOfOrNull { it.id } ?: 0L) + 1L
        var added = 0
        for (incoming in tasks) {
            val clean = incoming.title.trim().take(240)
            if (clean.isEmpty()) continue
            val exists = current.any { it.title.equals(clean, ignoreCase = true) }
            if (!exists) {
                current.add(
                    SmartTaskItem(
                        id = nextId++,
                        title = clean,
                        isDone = incoming.isDone,
                        createdAt = incoming.createdAt,
                        sourceThreadId = incoming.sourceThreadId,
                        dueAt = incoming.dueAt
                    )
                )
                added++
            }
        }
        if (added > 0) {
            persistSmartTasks(current)
        }
        return added
    }

    private fun loadThreadDrafts(): Map<Long, String> {
        val raw = prefs.getString("thread_drafts", null)
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val decoded = json.decodeFromString<Map<String, String>>(raw)
            decoded.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }
                .filter { it.second.isNotBlank() }
                .toMap()
        }.getOrDefault(emptyMap())
    }

    private fun persistThreadDrafts(map: Map<Long, String>) {
        val bounded = map.entries
            .filter { it.value.isNotBlank() }
            .take(30)
            .associate { (k, v) -> k.toString() to v.take(2000) }
        prefs.edit().putString("thread_drafts", json.encodeToString(bounded)).apply()
        _threadDrafts.value = bounded.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
    }

    fun getThreadDraft(threadId: Long): String = _threadDrafts.value[threadId].orEmpty()

    fun saveThreadDraft(threadId: Long, draft: String) {
        val bounded = draft.take(2000)
        val existing = _threadDrafts.value[threadId].orEmpty()
        if (bounded == existing) return
        val next = if (bounded.isBlank()) {
            _threadDrafts.value - threadId
        } else {
            _threadDrafts.value + (threadId to bounded)
        }
        persistThreadDrafts(next)
    }

    private fun loadUserMemories(): List<UserMemoryFact> {
        val raw = prefs.getString("user_memories", null)
        return if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<UserMemoryFact>>(raw) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }

    private fun saveUserMemories(list: List<UserMemoryFact>) {
        prefs.edit().putString("user_memories", json.encodeToString(list)).apply()
        _userMemories.value = list
    }

    fun addUserMemory(fact: String, category: String = "general"): UserMemoryFact? {
        val clean = fact.trim()
        if (clean.isEmpty()) return null
        if (_userMemories.value.any { it.fact.equals(clean, ignoreCase = true) }) return null
        val nextId = (_userMemories.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val item = UserMemoryFact(
            id = nextId,
            fact = clean.take(240),
            category = category.trim().ifBlank { "general" },
            createdAt = System.currentTimeMillis()
        )
        saveUserMemories((listOf(item) + _userMemories.value).take(50))
        return item
    }

    fun deleteUserMemory(id: Long) {
        saveUserMemories(_userMemories.value.filterNot { it.id == id })
    }

    fun clearUserMemories() {
        saveUserMemories(emptyList())
    }

    private fun loadUsageStats(): ApiUsageStats = ApiUsageStats(
        totalRequests = prefs.getLong("usage_total_requests", 0L),
        promptTokens = prefs.getLong("usage_prompt_tokens", 0L),
        completionTokens = prefs.getLong("usage_completion_tokens", 0L),
        visionCalls = prefs.getLong("usage_vision_calls", 0L),
        ttsCalls = prefs.getLong("usage_tts_calls", 0L),
        fallbackSaves = prefs.getLong("usage_fallback_saves", 0L)
    )

    private fun loadThreadUsageStats(): Map<Long, ApiUsageStats> {
        val raw = prefs.getString("thread_usage_stats", null)
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val decoded = json.decodeFromString<Map<String, ApiUsageStats>>(raw)
            decoded.mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun saveThreadUsageStats(map: Map<Long, ApiUsageStats>) {
        val serializable = map.entries.associate { (k, v) -> k.toString() to v }
        prefs.edit().putString("thread_usage_stats", json.encodeToString(serializable)).apply()
        _threadUsageStats.value = map
    }

    fun usageForThread(threadId: Long): ApiUsageStats =
        _threadUsageStats.value[threadId] ?: ApiUsageStats()

    fun recordApiUsage(
        promptTokens: Long = 0L,
        completionTokens: Long = 0L,
        usedVision: Boolean = false,
        usedFallback: Boolean = false,
        threadId: Long = _activeThreadId.value
    ) {
        val nextGlobal = _usageStats.value.plusApiCall(
            prompt = promptTokens,
            completion = completionTokens,
            usedVision = usedVision,
            usedFallback = usedFallback
        )
        saveUsageStats(nextGlobal)

        val prevThread = _threadUsageStats.value[threadId] ?: ApiUsageStats()
        val nextThread = prevThread.plusApiCall(
            prompt = promptTokens,
            completion = completionTokens,
            usedVision = usedVision,
            usedFallback = usedFallback
        )
        saveThreadUsageStats(_threadUsageStats.value + (threadId to nextThread))
    }

    fun recordTtsCall(threadId: Long = _activeThreadId.value) {
        val prevGlobal = _usageStats.value
        saveUsageStats(prevGlobal.copy(ttsCalls = prevGlobal.ttsCalls + 1L))

        val prevThread = _threadUsageStats.value[threadId] ?: ApiUsageStats()
        saveThreadUsageStats(
            _threadUsageStats.value + (threadId to prevThread.copy(ttsCalls = prevThread.ttsCalls + 1L))
        )
    }

    fun resetThreadUsageStats(threadId: Long) {
        if (_threadUsageStats.value.containsKey(threadId)) {
            saveThreadUsageStats(_threadUsageStats.value - threadId)
        }
    }

    fun resetUsageStats() {
        saveUsageStats(ApiUsageStats())
        saveThreadUsageStats(emptyMap())
    }

    private fun saveUsageStats(stats: ApiUsageStats) {
        prefs.edit()
            .putLong("usage_total_requests", stats.totalRequests)
            .putLong("usage_prompt_tokens", stats.promptTokens)
            .putLong("usage_completion_tokens", stats.completionTokens)
            .putLong("usage_vision_calls", stats.visionCalls)
            .putLong("usage_tts_calls", stats.ttsCalls)
            .putLong("usage_fallback_saves", stats.fallbackSaves)
            .apply()
        _usageStats.value = stats
    }

    private fun load(): AgentSettings {
        val rawQuick = prefs.getString("quick_commands", null)
        val parsedQuick = if (!rawQuick.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<String>>(rawQuick) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val rawProtected = prefs.getString("protected_packages", null)
        val parsedProtected = if (!rawProtected.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<String>>(rawProtected) }
                .getOrDefault(SafetyGuardrail.DEFAULT_PROTECTED_PACKAGES.sorted())
        } else {
            SafetyGuardrail.DEFAULT_PROTECTED_PACKAGES.sorted()
        }

        return AgentSettings(
            aiMode = runCatching {
                AiMode.valueOf(prefs.getString("ai_mode", AiMode.CLOUD_API.name) ?: AiMode.CLOUD_API.name)
            }.getOrDefault(AiMode.CLOUD_API),
            cloudProvider = runCatching {
                CloudProviderType.valueOf(
                    prefs.getString("cloud_provider", CloudProviderType.GEMINI.name) ?: CloudProviderType.GEMINI.name
                )
            }.getOrDefault(CloudProviderType.GEMINI),
            sttEngine = runCatching {
                SttEngine.valueOf(
                    prefs.getString("stt_engine", SttEngine.ANDROID_NATIVE.name) ?: SttEngine.ANDROID_NATIVE.name
                )
            }.getOrDefault(SttEngine.ANDROID_NATIVE),
            sttModelName = prefs.getString("stt_model_name", "whisper-large-v3-turbo") ?: "whisper-large-v3-turbo",
            ttsEngine = runCatching {
                TtsEngine.valueOf(
                    prefs.getString("tts_engine", TtsEngine.ANDROID_NATIVE.name) ?: TtsEngine.ANDROID_NATIVE.name
                )
            }.getOrDefault(TtsEngine.ANDROID_NATIVE),
            ttsModelName = prefs.getString("tts_model_name", "gemini-2.5-flash-preview-tts") ?: "gemini-2.5-flash-preview-tts",
            ttsVoiceName = prefs.getString("tts_voice_name", "Kore") ?: "Kore",
            ttsSpeed = prefs.getFloat("tts_speed", 1.0f),
            visionMode = runCatching {
                VisionMode.valueOf(
                    prefs.getString("vision_mode", VisionMode.AUTO_FALLBACK.name) ?: VisionMode.AUTO_FALLBACK.name
                )
            }.getOrDefault(VisionMode.AUTO_FALLBACK),
            themeMode = runCatching {
                ThemeMode.valueOf(
                    prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
                )
            }.getOrDefault(ThemeMode.SYSTEM),
            apiKey = KeystoreSecretCipher.decrypt(prefs.getString("api_key", "") ?: ""),
            baseUrl = prefs.getString("base_url", "https://openrouter.ai/api/v1") ?: "https://openrouter.ai/api/v1",
            cloudModelName = prefs.getString("cloud_model", "gemini-2.5-flash") ?: "gemini-2.5-flash",
            streamingChatEnabled = prefs.getBoolean("streaming_chat_enabled", true),
            webSearchEnabled = prefs.getBoolean("web_search_enabled", true),
            fallbackEnabled = prefs.getBoolean("fallback_enabled", false),
            fallbackProvider = runCatching {
                CloudProviderType.valueOf(
                    prefs.getString("fallback_provider", CloudProviderType.OPENAI_COMPATIBLE.name)
                        ?: CloudProviderType.OPENAI_COMPATIBLE.name
                )
            }.getOrDefault(CloudProviderType.OPENAI_COMPATIBLE),
            fallbackApiKey = KeystoreSecretCipher.decrypt(prefs.getString("fallback_api_key", "") ?: ""),
            fallbackBaseUrl = prefs.getString("fallback_base_url", "https://api.groq.com/openai/v1")
                ?: "https://api.groq.com/openai/v1",
            fallbackModelName = prefs.getString("fallback_model_name", "llama-3.3-70b-versatile")
                ?: "llama-3.3-70b-versatile",
            localModelPath = prefs.getString("local_model_path", "") ?: "",
            localDelegate = runCatching {
                LocalDelegate.valueOf(
                    prefs.getString("local_delegate", LocalDelegate.AUTO.name) ?: LocalDelegate.AUTO.name
                )
            }.getOrDefault(LocalDelegate.AUTO),
            localIdleUnloadMinutes = prefs.getInt("local_idle_unload_minutes", 3),
            language = prefs.getString("language", "uz") ?: "uz",
            maxSteps = prefs.getInt("max_steps", 15),
            stepDelayMs = prefs.getInt("step_delay_ms", 900),
            loopThreshold = prefs.getInt("loop_threshold", 3),
            temperature = prefs.getFloat("temperature", 0.1f),
            localMaxTokens = prefs.getInt("local_max_tokens", 1024),
            safetyConfirmEnabled = prefs.getBoolean("safety_confirm", true),
            biometricConfirmEnabled = prefs.getBoolean("biometric_confirm", false),
            appLockEnabled = prefs.getBoolean("app_lock_enabled", false),
            redactSensitiveData = prefs.getBoolean("redact_sensitive_data", true),
            protectBankingApps = prefs.getBoolean("protect_banking_apps", true),
            protectedPackages = parsedProtected,
            voiceOutputEnabled = prefs.getBoolean("voice_output", true),
            streamingTtsEnabled = prefs.getBoolean("streaming_tts_enabled", true),
            autoSendVoice = prefs.getBoolean("auto_send_voice", true),
            hapticFeedbackEnabled = prefs.getBoolean("haptic_feedback_enabled", true),
            instantLocalCommandsEnabled = prefs.getBoolean("instant_local_commands_enabled", true),
            assistantTone = runCatching {
                AssistantTone.valueOf(
                    prefs.getString("assistant_tone", AssistantTone.BALANCED.name) ?: AssistantTone.BALANCED.name
                )
            }.getOrDefault(AssistantTone.BALANCED),
            chatFontScale = runCatching {
                ChatFontScale.valueOf(
                    prefs.getString("chat_font_scale", ChatFontScale.NORMAL.name) ?: ChatFontScale.NORMAL.name
                )
            }.getOrDefault(ChatFontScale.NORMAL),
            tokenBudgetLimit = prefs.getLong("token_budget_limit", 0L),
            smartClipboardEnabled = prefs.getBoolean("smart_clipboard_enabled", true),
            responseCacheEnabled = prefs.getBoolean("response_cache_enabled", true),
            shakeToAskEnabled = prefs.getBoolean("shake_to_ask", false),
            floatingBubbleEnabled = prefs.getBoolean("floating_bubble", true),
            bubbleOnlyDuringTasks = prefs.getBoolean("bubble_only_during_tasks", true),
            quickCommands = parsedQuick
        ).normalized()
    }

    fun update(transform: (AgentSettings) -> AgentSettings) {
        val updated = transform(_settings.value).normalized()
        prefs.edit()
            .putString("ai_mode", updated.aiMode.name)
            .putString("cloud_provider", updated.cloudProvider.name)
            .putString("stt_engine", updated.sttEngine.name)
            .putString("stt_model_name", updated.sttModelName)
            .putString("tts_engine", updated.ttsEngine.name)
            .putString("tts_model_name", updated.ttsModelName)
            .putString("tts_voice_name", updated.ttsVoiceName)
            .putFloat("tts_speed", updated.ttsSpeed)
            .putString("vision_mode", updated.visionMode.name)
            .putString("theme_mode", updated.themeMode.name)
            .putString("api_key", KeystoreSecretCipher.encrypt(updated.apiKey))
            .putString("base_url", updated.baseUrl)
            .putString("cloud_model", updated.cloudModelName)
            .putBoolean("streaming_chat_enabled", updated.streamingChatEnabled)
            .putBoolean("web_search_enabled", updated.webSearchEnabled)
            .putBoolean("fallback_enabled", updated.fallbackEnabled)
            .putString("fallback_provider", updated.fallbackProvider.name)
            .putString("fallback_api_key", KeystoreSecretCipher.encrypt(updated.fallbackApiKey))
            .putString("fallback_base_url", updated.fallbackBaseUrl)
            .putString("fallback_model_name", updated.fallbackModelName)
            .putString("local_model_path", updated.localModelPath)
            .putString("local_delegate", updated.localDelegate.name)
            .putInt("local_idle_unload_minutes", updated.localIdleUnloadMinutes)
            .putString("language", updated.language)
            .putInt("max_steps", updated.maxSteps)
            .putInt("step_delay_ms", updated.stepDelayMs)
            .putInt("loop_threshold", updated.loopThreshold)
            .putFloat("temperature", updated.temperature)
            .putInt("local_max_tokens", updated.localMaxTokens)
            .putBoolean("safety_confirm", updated.safetyConfirmEnabled)
            .putBoolean("biometric_confirm", updated.biometricConfirmEnabled)
            .putBoolean("app_lock_enabled", updated.appLockEnabled)
            .putBoolean("redact_sensitive_data", updated.redactSensitiveData)
            .putBoolean("protect_banking_apps", updated.protectBankingApps)
            .putString("protected_packages", json.encodeToString(updated.protectedPackages))
            .putBoolean("voice_output", updated.voiceOutputEnabled)
            .putBoolean("streaming_tts_enabled", updated.streamingTtsEnabled)
            .putBoolean("auto_send_voice", updated.autoSendVoice)
            .putBoolean("haptic_feedback_enabled", updated.hapticFeedbackEnabled)
            .putBoolean("instant_local_commands_enabled", updated.instantLocalCommandsEnabled)
            .putString("assistant_tone", updated.assistantTone.name)
            .putString("chat_font_scale", updated.chatFontScale.name)
            .putLong("token_budget_limit", updated.tokenBudgetLimit)
            .putBoolean("smart_clipboard_enabled", updated.smartClipboardEnabled)
            .putBoolean("response_cache_enabled", updated.responseCacheEnabled)
            .putBoolean("shake_to_ask", updated.shakeToAskEnabled)
            .putBoolean("floating_bubble", updated.floatingBubbleEnabled)
            .putBoolean("bubble_only_during_tasks", updated.bubbleOnlyDuringTasks)
            .putString("quick_commands", json.encodeToString(updated.quickCommands))
            .apply()
        _settings.value = updated
    }

    companion object {
        private const val PREFS_V2 = "phone_agent_prefs_v2"
        private const val KEY_MIGRATED_FROM_LEGACY = "_migrated_from_legacy_v64"

        /**
         * Stores non-secret preferences in standard private SharedPreferences (fast, no
         * EncryptedSharedPreferences ANR risk) while individual secrets (`api_key`,
         * `fallback_api_key`) are encrypted via hardware-backed Android Keystore AES-256-GCM.
         * Transparently migrates existing v6.3 `phone_agent_secure_prefs` data once.
         */
        private fun createSecurePrefs(context: Context): SharedPreferences {
            val target = context.getSharedPreferences(PREFS_V2, Context.MODE_PRIVATE)
            if (!target.getBoolean(KEY_MIGRATED_FROM_LEGACY, false)) {
                migrateFromLegacyPrefs(context, target)
            }
            return target
        }

        private fun migrateFromLegacyPrefs(context: Context, target: SharedPreferences) {
            val legacy = runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    "phone_agent_secure_prefs",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrNull() ?: context.getSharedPreferences("phone_agent_fallback_prefs", Context.MODE_PRIVATE)

            val editor = target.edit()
            runCatching {
                legacy.all.forEach { (k, v) ->
                    when (v) {
                        is String -> {
                            val outVal = if (k == "api_key" || k == "fallback_api_key") {
                                KeystoreSecretCipher.encrypt(v)
                            } else v
                            editor.putString(k, outVal)
                        }
                        is Boolean -> editor.putBoolean(k, v)
                        is Int -> editor.putInt(k, v)
                        is Long -> editor.putLong(k, v)
                        is Float -> editor.putFloat(k, v)
                    }
                }
            }
            editor.putBoolean(KEY_MIGRATED_FROM_LEGACY, true).apply()
        }
    }
}

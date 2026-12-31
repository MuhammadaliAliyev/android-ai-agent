package com.phoneagent.app.agent

import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.AnnotatedVisionFrame
import com.phoneagent.app.control.SetOfMarkAnnotator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.VisionMode
import com.phoneagent.app.data.WorkflowCodec
import com.phoneagent.app.llm.AgentStepDecision
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.StrictActionParser
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.safety.SensitiveDataRedactor
import com.phoneagent.app.system.NotificationStore
import com.phoneagent.app.voice.VoiceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class TraceItem(
    val step: Int,
    val thought: String,
    val action: String,
    val status: String,
    val usedVision: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isError: Boolean = false,
    val stepsExecuted: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val isBookmarked: Boolean = false,
    val latencyMs: Long = 0L
)

data class WorkflowDraft(
    val goal: String,
    val steps: List<AgentStepDecision>,
    val completedAt: Long = System.currentTimeMillis()
)

@Singleton
class AgentOrchestrator @Inject constructor(
    private val llmRouter: HybridLlmRouter,
    private val systemActions: SystemActionHandler,
    private val safetyGuardrail: SafetyGuardrail,
    private val settingsRepo: SettingsRepository,
    private val actionLogDao: ActionLogDao,
    private val chatMessageDao: ChatMessageDao,
    private val savedWorkflowDao: SavedWorkflowDao,
    private val voiceManager: VoiceManager
) {
    private val orchestratorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning

    private val _isLiveMode = MutableStateFlow(false)
    val isLiveMode: StateFlow<Boolean> = _isLiveMode

    private val _isVisionActive = MutableStateFlow(false)
    val isVisionActive: StateFlow<Boolean> = _isVisionActive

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

    private val _lastWorkflowDraft = MutableStateFlow<WorkflowDraft?>(null)
    val lastWorkflowDraft: StateFlow<WorkflowDraft?> = _lastWorkflowDraft

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply

    val allChatMessages: StateFlow<List<ChatMessageEntity>> = chatMessageDao.observeAll()
        .stateIn(orchestratorScope, SharingStarted.Eagerly, emptyList())

    val bookmarkedMessages: StateFlow<List<ChatMessageEntity>> = allChatMessages
        .map { entities -> com.phoneagent.app.data.PersonalizationHelpers.filterBookmarkedMessages(entities) }
        .stateIn(orchestratorScope, SharingStarted.Eagerly, emptyList())

    val conversation: StateFlow<List<ChatMessage>> = kotlinx.coroutines.flow.combine(
        allChatMessages,
        settingsRepo.activeThreadId
    ) { entities, threadId ->
        entities
            .filter { it.threadId == threadId }
            .takeLast(80)
            .map { entity ->
                ChatMessage(
                    id = entity.id,
                    isUser = entity.isUser,
                    text = entity.text,
                    isError = entity.isError,
                    stepsExecuted = entity.stepsExecuted,
                    timestamp = entity.timestamp,
                    isBookmarked = entity.isBookmarked,
                    latencyMs = entity.latencyMs
                )
            }
    }.stateIn(orchestratorScope, SharingStarted.Eagerly, emptyList())

    @Volatile
    private var stopRequested = false

    @Volatile
    private var activeTurnUsedStreamingTts = false

    internal fun buildMemoryContextBlock(): String {
        val memories = settingsRepo.userMemories.value.take(15)
        if (memories.isEmpty()) return ""
        return buildString {
            append("\nPersonal User Memory (facts the user asked you to remember):\n")
            memories.forEach { m ->
                append("- [${m.category}] ${m.fact}\n")
            }
        }
    }

    internal fun buildToneContextBlock(): String {
        val cfg = settingsRepo.settings.value
        val tonePart = com.phoneagent.app.data.PersonalizationHelpers.buildToneInstruction(
            tone = cfg.assistantTone,
            langCode = cfg.language
        )
        val personaPart = com.phoneagent.app.data.UsageCostEstimator.buildPersonaContextBlock(
            settingsRepo.activeThreadPersona()
        )
        return "$tonePart$personaPart"
    }

    private fun buildSystemPrompt(
        langCode: String,
        accessibilityAvailable: Boolean,
        hasVisionImage: Boolean
    ): String {
        val replyLang = if (langCode == "uz") "Uzbek (O'zbek tilida)" else "English"
        val modeNote = if (accessibilityAvailable) {
            "Phone screen control (Accessibility Service) IS ENABLED."
        } else {
            "Phone screen control (Accessibility Service) is currently OFF. You can STILL chat naturally and answer any question, or execute direct system actions (open_app, open_settings, flashlight, volume, set_alarm, dial, open_sms)."
        }
        val memoryNote = buildMemoryContextBlock()
        val toneNote = buildToneContextBlock()

        val visionNote = if (hasVisionImage) {
            """
VISION (SET-OF-MARK) SCREENSHOT ATTACHED:
- An annotated screenshot of the current phone screen is attached.
- Interactive elements have colored boxes and numeric badges (1, 2, 3...) matching `id` in Visible UI Elements.
- Prefer `tap` / `input_text` with `{"node_id": <badge_number>}` when a numbered badge covers your target.
- If a visual icon, canvas item, WebView button, or photo has NO badge, use `tap_coordinates` with exact pixel `{"x": <px>, "y": <px>}` matching the Screen Resolution.
""".trimIndent()
        } else ""

        return """
You are PhoneAgent AI, a friendly, smart conversational assistant AND autonomous Android controller.
$modeNote
$visionNote$memoryNote$toneNote
Always reply naturally in $replyLang.

Return a valid JSON object matching this schema:
{"thought":"short reasoning","action":"chat|tap|tap_coordinates|long_press|input_text|clear_text|paste_text|press_enter|scroll|swipe|global_action|open_app|open_settings|flashlight|volume|set_alarm|set_timer|add_calendar_event|open_url|share_text|get_clipboard|search_contacts|web_search|fetch_webpage|exchange_rate|dial|open_sms|read_notifications|reply_notification|set_clipboard|wait|done","params":{},"requires_confirmation":false,"is_done":false,"message":"reply to user"}

CRITICAL CONVERSATION RULE:
- If the user is greeting you, chatting casually, asking a general knowledge question, asking for advice/translation/coding/explanations, or anything that does NOT require operating apps on the phone:
  DO NOT touch the screen and DO NOT return an error! Immediately reply naturally with:
  {"thought":"Casual chat or Q&A","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your friendly, helpful conversational reply in $replyLang>"}

Device control action params (prefer direct system tools over UI tapping whenever applicable):
- tap / long_press: {"node_id": 12}
- tap_coordinates: {"x": 540, "y": 1200}
- input_text: {"node_id": 5, "text": "hello"}
- clear_text: {"node_id": 5}
- paste_text: {"node_id": 5, "text": "optional text to copy & paste"}
- press_enter: {"node_id": 5} (node_id optional; submits search/keyboard IME)
- scroll: {"direction": "DOWN|UP|LEFT|RIGHT"}
- swipe: {"x1": 500, "y1": 1500, "x2": 500, "y2": 500, "duration_ms": 300}
- global_action: {"name": "BACK|HOME|RECENTS|NOTIFICATIONS|QUICK_SETTINGS"}
- open_app: {"app": "Telegram"}
- open_settings: {"panel": "WIFI|BLUETOOTH|DISPLAY|SOUND|LOCATION|BATTERY|SETTINGS"}
- flashlight: {"enable": true}
- volume: {"direction": "UP|DOWN"}
- set_alarm: {"hour": 7, "minute": 30, "message": "Alarm"}
- set_timer: {"seconds": 300, "message": "Tea timer"}
- add_calendar_event: {"title": "Meeting", "minutes_from_now": 60, "duration_minutes": 45, "location": "Office"}
- open_url: {"url": "https://example.com"}
- share_text: {"text": "Message to share", "subject": "Optional title"}
- get_clipboard: {} (reads current clipboard text safely into next step context)
- search_contacts: {"query": "Name"} (looks up contact phone numbers or opens Contacts)
- web_search: {"query": "latest news or facts"} (searches the web without opening browser; result returned in next step)
- fetch_webpage: {"url": "https://example.com/article"} (fetches readable text from a public URL to summarize/translate)
- exchange_rate: {"base": "USD", "target": "UZS"} (fetches live currency exchange rate)
- dial: {"phone": "+998901234567"}
- open_sms: {"phone": "+998901234567", "body": "Text"}
- read_notifications: {"app": "Telegram", "limit": 5} (app optional; returns redacted recent notifications without opening apps)
- reply_notification: {"key": "<notification_key>", "text": "Reply text"} (replies directly via RemoteInput; requires confirmation)
- set_clipboard: {"text": "copied text"}
- wait: {"ms": 1000}
- done / chat: {"message": "Final response"} (also set "is_done": true)

Safety Rule:
- Set requires_confirmation=true before payments, money transfers, deleting data/messages, purchases, or sending final messages.
""".trimIndent()
    }

    fun toggleLiveMode() {
        if (_isLiveMode.value) {
            stopLiveMode()
        } else {
            startLiveMode()
        }
    }

    fun startLiveMode() {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        if (!voiceManager.hasMicPermission()) {
            updateStatus(if (isUz) "Mikrofon ruxsati kerak" else "Mic permission needed")
            return
        }
        _isLiveMode.value = true
        OverlayHudService.onEmergencyStop = { stop() }
        updateStatus(if (isUz) "✨ Live rejim faol • Gapiring" else "✨ Live mode active • Speak")
        listenNextLiveTurn()
    }

    fun stopLiveMode() {
        _isLiveMode.value = false
        voiceManager.cancelListening()
        voiceManager.stopSpeaking()
        val isUz = settingsRepo.settings.value.language == "uz"
        if (!_isRunning.value) {
            updateStatus(if (isUz) "Tayyor" else "Ready")
        }
    }

    fun interruptAndListenInLiveMode() {
        if (!_isLiveMode.value) {
            startLiveMode()
            return
        }
        voiceManager.stopSpeaking()
        if (!_isRunning.value) {
            listenNextLiveTurn()
        }
    }

    private fun listenNextLiveTurn() {
        if (!_isLiveMode.value || _isRunning.value) return
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        updateStatus(if (isUz) "✨ Live • Tinglanmoqda..." else "✨ Live • Listening...")

        voiceManager.startListening(
            langCode = cfg.language,
            onResult = { spoken ->
                if (!_isLiveMode.value) return@startListening
                if (isLiveExitPhrase(spoken)) {
                    stopLiveMode()
                    val bye = if (isUz) "Live suhbat tugatildi." else "Live conversation ended."
                    updateStatus(bye)
                    if (cfg.voiceOutputEnabled) {
                        voiceManager.speak(bye, cfg.language)
                    }
                    return@startListening
                }
                startTask(spoken)
            },
            onError = { _ ->
                if (!_isLiveMode.value || _isRunning.value) return@startListening
                orchestratorScope.launch {
                    delay(1200)
                    if (_isLiveMode.value && !_isRunning.value) {
                        listenNextLiveTurn()
                    }
                }
            }
        )
    }

    fun isLiveExitPhrase(text: String): Boolean {
        val normalized = text.trim().lowercase()
        val exitPhrases = setOf(
            "to'xta", "toxta", "to'xtat", "yetarli", "bas", "tugat", "suhbatni tugat", "live ni yop",
            "stop", "end live", "stop live", "bye", "exit", "cancel", "xayr"
        )
        return normalized in exitPhrases
    }

    fun startTask(
        userGoal: String,
        attachment: com.phoneagent.app.data.ChatAttachment? = null,
        bypassCache: Boolean = false,
        onStarted: (() -> Unit)? = null
    ) {
        val cleanGoal = userGoal.trim()
        if ((cleanGoal.isEmpty() && attachment == null) || _isRunning.value) return

        val effectiveGoal = cleanGoal.ifBlank {
            val isUz = settingsRepo.settings.value.language == "uz"
            if (isUz) "Biriktirilgan faylni tahlil qilib tushuntirib ber."
            else "Analyze and summarize the attached file."
        }
        val displayUserText = if (attachment != null) {
            val tag = if (!attachment.pageInfo.isNullOrBlank()) {
                "📎 ${attachment.displayName} (${attachment.pageInfo})"
            } else {
                "📎 ${attachment.displayName}"
            }
            if (cleanGoal.isNotBlank()) "$tag\n$cleanGoal" else tag
        } else {
            effectiveGoal
        }

        onStarted?.invoke()

        activeJob = orchestratorScope.launch {
            val threadId = settingsRepo.activeThreadId.value
            val priorContext = chatMessageDao.getRecent(limit = 16).filter { it.threadId == threadId }.takeLast(8)
            chatMessageDao.insert(ChatMessageEntity(isUser = true, text = displayUserText, threadId = threadId))
            settingsRepo.touchThread(threadId, firstUserMessage = displayUserText)

            val cfg = settingsRepo.settings.value
            val runningLabel = if (cfg.language == "uz") "O'ylamoqda..." else "Thinking..."
            _lastResult.value = runningLabel

            val startedAtMs = System.currentTimeMillis()
            val result = runTask(effectiveGoal, priorContext, attachment, bypassCache)
            val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
            _lastResult.value = result
            val isErr = result.startsWith("AI Error") || result.startsWith("AI xatosi")
            if (isErr && attachment == null && com.phoneagent.app.data.VoiceNoteAndQueueHelper.isLikelyNetworkError(result)) {
                settingsRepo.enqueueOfflinePrompt(threadId, effectiveGoal)
            }

            chatMessageDao.insert(
                ChatMessageEntity(
                    isUser = false,
                    text = result,
                    isError = isErr,
                    stepsExecuted = _trace.value.count { it.action != "chat" && it.action != "done" && it.action != "offline_calc" },
                    threadId = threadId,
                    latencyMs = elapsedMs
                )
            )
            settingsRepo.touchThread(threadId)

            val usedStreamTts = activeTurnUsedStreamingTts
            activeTurnUsedStreamingTts = false
            val shouldResumeLive = _isLiveMode.value && !stopRequested
            val onSpeechDone: () -> Unit = {
                if (_isLiveMode.value && !stopRequested) {
                    orchestratorScope.launch {
                        delay(450)
                        listenNextLiveTurn()
                    }
                }
            }
            if (usedStreamTts) {
                voiceManager.finishStreamingSpeech(
                    onAllDone = if (shouldResumeLive) onSpeechDone else null
                )
            } else if (settingsRepo.settings.value.voiceOutputEnabled || shouldResumeLive) {
                voiceManager.speak(
                    text = result,
                    langCode = settingsRepo.settings.value.language,
                    onDone = onSpeechDone
                )
            }
        }
    }

    /**
     * Read-only Screen Q&A ("👁 Ekranga qara"): captures the current screen's redacted UI tree
     * and optional screenshot, then explains, translates, or answers the user's question WITHOUT
     * tapping or modifying anything on the phone.
     */
    fun startScreenQa(question: String = "") {
        if (_isRunning.value) return
        activeJob = orchestratorScope.launch {
            val cfg = settingsRepo.settings.value
            val isUz = cfg.language == "uz"
            val threadId = settingsRepo.activeThreadId.value
            val effectiveQuestion = question.trim().ifBlank {
                if (isUz) "Ekranda nima borligini qisqacha tushuntirib ber (agar chet tilida bo'lsa tarjima qil)."
                else "Briefly explain what is on my screen right now (and summarize key info)."
            }
            chatMessageDao.insert(
                ChatMessageEntity(isUser = true, text = "👁 $effectiveQuestion", threadId = threadId)
            )
            settingsRepo.touchThread(threadId, firstUserMessage = "👁 $effectiveQuestion")

            val startedAtMs = System.currentTimeMillis()
            val reply = analyzeCurrentScreen(effectiveQuestion)
            val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
            _lastResult.value = reply
            chatMessageDao.insert(
                ChatMessageEntity(
                    isUser = false,
                    text = reply,
                    isError = reply.startsWith("AI Error") || reply.startsWith("AI xatosi"),
                    stepsExecuted = 0,
                    threadId = threadId,
                    latencyMs = elapsedMs
                )
            )
            settingsRepo.touchThread(threadId)

            if (settingsRepo.settings.value.voiceOutputEnabled) {
                voiceManager.speak(reply, settingsRepo.settings.value.language)
            }
        }
    }

    suspend fun analyzeCurrentScreen(question: String): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        stopRequested = false
        _isRunning.value = true
        _isVisionActive.value = false
        _streamingReply.value = ""
        _currentGoal.value = question
        _currentStep.value = 1
        _trace.value = emptyList()

        try {
            val service = AgentAccessibilityService.instance
            val pkg = if (service != null) AgentAccessibilityService.currentPackage.value else "unknown"
            updateStatus(if (isUz) "👁 Ekran tahlil qilinmoqda..." else "👁 Analyzing screen...")

            val uiJson = service?.observeScreenJson(redactSensitiveData = cfg.redactSensitiveData)
                ?: "[]"
            val visionFrame = if (service != null && cfg.visionMode != VisionMode.OFF) {
                _isVisionActive.value = true
                service.captureAnnotatedVisionFrame(redactPasswords = cfg.redactSensitiveData)
            } else {
                null
            }

            val replyLang = if (isUz) "Uzbek (O'zbek tili)" else "English"
            val memoryNote = buildMemoryContextBlock()
            val sysPrompt = """
You are PhoneAgent AI in READ-ONLY Screen Q&A mode.
Analyze the user's current Android screen (package: $pkg) using the UI elements and attached screenshot (if any).
Answer the user's question clearly and concisely in $replyLang.
DO NOT perform any taps or control the phone.
Return ONLY valid JSON: {"thought":"screen analysis","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your helpful answer in $replyLang>"}$memoryNote
""".trimIndent()
            val userPrompt = buildString {
                append("User Question: ").append(question).append("\n")
                append("Current App Package: ").append(pkg).append("\n")
                append("Visible UI Elements (redacted):\n").append(uiJson.take(4000))
            }

            val provider = llmRouter.activeProvider(1, requiresVision = visionFrame != null)
            val rawRes = provider.generateNextAction(sysPrompt, userPrompt, visionFrame?.base64Jpeg)
            val raw = rawRes.getOrElse { err ->
                return if (isUz) "AI xatosi: ${err.message}" else "AI Error: ${err.message}"
            }
            val parsed = StrictActionParser.parseOrChatFallback(raw)
            val answer = parsed.getOrNull()?.message?.trim().orEmpty().ifBlank { raw.trim() }
            recordStep(question, 1, "Screen Q&A ($pkg)", "chat", "SUCCESS", usedVision = visionFrame != null)
            updateStatus(if (isUz) "Tayyor" else "Ready")
            return answer
        } finally {
            _isRunning.value = false
            _isVisionActive.value = false
            _currentStep.value = 0
        }
    }

    /**
     * 1-Tap Notification Digest ("🔔 Xabarlar"): reads the bounded in-memory NotificationStore
     * on demand (zero background battery drain) and summarizes recent notifications + reply ideas.
     */
    fun startNotificationDigest(listenerEnabled: Boolean = true) {
        if (_isRunning.value) return
        activeJob = orchestratorScope.launch {
            val cfg = settingsRepo.settings.value
            val isUz = cfg.language == "uz"
            val threadId = settingsRepo.activeThreadId.value
            val notifications = NotificationStore.query(limit = 15)

            if (notifications.isEmpty()) {
                val emptyReply = when {
                    !listenerEnabled -> if (isUz) {
                        "🔔 Bildirishnomalarni o'qish ruxsati hali yoqilmagan. **Ruxsatlar** bo'limidan \"Bildirishnomalarga kirish\"ni yoqing."
                    } else {
                        "🔔 Notification access isn't enabled yet. Turn on Notification Access in the **Setup** tab."
                    }
                    else -> if (isUz) {
                        "🔔 Hozircha yangi bildirishnomalar yo'q."
                    } else {
                        "🔔 No recent unread notifications right now."
                    }
                }
                chatMessageDao.insert(
                    ChatMessageEntity(
                        isUser = false,
                        text = emptyReply,
                        isError = false,
                        stepsExecuted = 0,
                        threadId = threadId
                    )
                )
                settingsRepo.touchThread(threadId)
                return@launch
            }

            val userLabel = if (isUz) {
                "🔔 Bildirishnomalar xulosasi (${notifications.size} ta)"
            } else {
                "🔔 Notification Digest (${notifications.size})"
            }
            chatMessageDao.insert(
                ChatMessageEntity(isUser = true, text = userLabel, threadId = threadId)
            )
            settingsRepo.touchThread(threadId, firstUserMessage = userLabel)

            val summary = summarizeNotifications(notifications)
            _lastResult.value = summary
            chatMessageDao.insert(
                ChatMessageEntity(
                    isUser = false,
                    text = summary,
                    isError = summary.startsWith("AI Error") || summary.startsWith("AI xatosi"),
                    stepsExecuted = 0,
                    threadId = threadId
                )
            )
            settingsRepo.touchThread(threadId)

            val usedStreamTts = activeTurnUsedStreamingTts
            activeTurnUsedStreamingTts = false
            if (usedStreamTts) {
                voiceManager.finishStreamingSpeech()
            } else if (settingsRepo.settings.value.voiceOutputEnabled) {
                voiceManager.speak(summary, settingsRepo.settings.value.language)
            }
        }
    }

    suspend fun summarizeNotifications(notifications: List<com.phoneagent.app.system.CapturedNotification>): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        stopRequested = false
        activeTurnUsedStreamingTts = false
        _isRunning.value = true
        _isVisionActive.value = false
        _streamingReply.value = ""
        _currentGoal.value = if (isUz) "Bildirishnomalar xulosasi" else "Notification Digest"
        _currentStep.value = 1
        _trace.value = emptyList()

        try {
            updateStatus(if (isUz) "🔔 Xabarlar tahlil qilinmoqda..." else "🔔 Summarizing notifications...")
            val replyLang = if (isUz) "Uzbek (O'zbek tili)" else "English"
            val memoryNote = buildMemoryContextBlock()
            val digestPrompt = com.phoneagent.app.data.SmartAssistantHelpers.buildNotificationDigestPrompt(
                notifications = notifications,
                isUz = isUz
            )
            val provider = llmRouter.activeProvider(1, requiresVision = false)

            if (cfg.streamingChatEnabled && provider is com.phoneagent.app.llm.CloudApiProvider) {
                val sys = "You are PhoneAgent AI summarizing the user's phone notifications clearly and concisely in $replyLang. " +
                    "Use clean Markdown bullets. Do NOT output JSON.$memoryNote"
                val enableStreamTts = cfg.streamingTtsEnabled && (cfg.voiceOutputEnabled || _isLiveMode.value)
                val extractor = if (enableStreamTts) com.phoneagent.app.voice.StreamingSentenceExtractor() else null
                var startedTts = false
                val streamRes = provider.streamChatReply(
                    systemPrompt = sys,
                    userPrompt = digestPrompt,
                    onPartialText = { partial ->
                        if (!stopRequested) {
                            _streamingReply.value = partial
                            if (extractor != null) {
                                val sentences = extractor.feed(partial)
                                if (sentences.isNotEmpty()) {
                                    if (!startedTts) {
                                        startedTts = true
                                        voiceManager.beginStreamingSpeech(cfg.language)
                                    }
                                    sentences.forEach { voiceManager.enqueueStreamingSentence(it) }
                                }
                            }
                        }
                    }
                )
                val streamed = streamRes.getOrNull()?.trim().orEmpty()
                if (streamed.isNotBlank()) {
                    if (extractor != null && !stopRequested) {
                        val tail = extractor.flushRemaining(streamed)
                        if (!tail.isNullOrBlank()) {
                            if (!startedTts) {
                                startedTts = true
                                voiceManager.beginStreamingSpeech(cfg.language)
                            }
                            voiceManager.enqueueStreamingSentence(tail)
                        }
                        if (startedTts) activeTurnUsedStreamingTts = true
                    }
                    _streamingReply.value = ""
                    recordStep(_currentGoal.value, 1, "Notification digest (${notifications.size})", "chat", "SUCCESS")
                    updateStatus(if (isUz) "Tayyor" else "Ready")
                    return streamed
                }
                if (startedTts) voiceManager.stopSpeaking()
                _streamingReply.value = ""
            }

            val jsonSys = """
You are PhoneAgent AI summarizing the user's phone notifications clearly and concisely in $replyLang.
DO NOT perform any phone taps or actions.
Return ONLY valid JSON: {"thought":"notification digest","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your concise Markdown digest in $replyLang>"}$memoryNote
""".trimIndent()
            val rawRes = provider.generateNextAction(jsonSys, digestPrompt, null)
            val raw = rawRes.getOrElse { err ->
                return if (isUz) "AI xatosi: ${err.message}" else "AI Error: ${err.message}"
            }
            val parsed = StrictActionParser.parseOrChatFallback(raw)
            val answer = parsed.getOrNull()?.message?.trim().orEmpty().ifBlank { raw.trim() }
            recordStep(_currentGoal.value, 1, "Notification digest (${notifications.size})", "chat", "SUCCESS")
            updateStatus(if (isUz) "Tayyor" else "Ready")
            return answer
        } finally {
            _isRunning.value = false
            _isVisionActive.value = false
            _currentStep.value = 0
            _streamingReply.value = ""
        }
    }

    /**
     * 1-Tap 30-Second Daily Briefing ("☀️ Kunlik xulosa"): gathers live USD->UZS rate (best-effort),
     * recent unread notifications, and personal memory into a crisp spoken-friendly briefing.
     */
    fun startDailyBriefing() {
        if (_isRunning.value) return
        activeJob = orchestratorScope.launch {
            val cfg = settingsRepo.settings.value
            val isUz = cfg.language == "uz"
            val threadId = settingsRepo.activeThreadId.value
            val userLabel = if (isUz) "☀️ Kunlik xulosa" else "☀️ Daily Briefing"

            chatMessageDao.insert(
                ChatMessageEntity(isUser = true, text = userLabel, threadId = threadId)
            )
            settingsRepo.touchThread(threadId, firstUserMessage = userLabel)

            val briefing = generateDailyBriefing()
            _lastResult.value = briefing
            chatMessageDao.insert(
                ChatMessageEntity(
                    isUser = false,
                    text = briefing,
                    isError = briefing.startsWith("AI Error") || briefing.startsWith("AI xatosi"),
                    stepsExecuted = 0,
                    threadId = threadId
                )
            )
            settingsRepo.touchThread(threadId)

            val usedStreamTts = activeTurnUsedStreamingTts
            activeTurnUsedStreamingTts = false
            if (usedStreamTts) {
                voiceManager.finishStreamingSpeech()
            } else if (settingsRepo.settings.value.voiceOutputEnabled) {
                voiceManager.speak(briefing, settingsRepo.settings.value.language)
            }
        }
    }

    suspend fun generateDailyBriefing(): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        stopRequested = false
        activeTurnUsedStreamingTts = false
        _isRunning.value = true
        _isVisionActive.value = false
        _streamingReply.value = ""
        _currentGoal.value = if (isUz) "Kunlik xulosa" else "Daily Briefing"
        _currentStep.value = 1
        _trace.value = emptyList()

        try {
            updateStatus(if (isUz) "☀️ Kunlik xulosa tayyorlanmoqda..." else "☀️ Preparing daily briefing...")
            val rateLine = kotlinx.coroutines.withTimeoutOrNull(4500L) {
                com.phoneagent.app.system.LiveWebTools.fetchExchangeRate("USD", "UZS").getOrNull()
            }
            val notifications = NotificationStore.query(limit = 8)
            val openTasks = settingsRepo.smartTasks.value.filterNot { it.isDone }.take(8)
            val basePrompt = com.phoneagent.app.data.SmartAssistantHelpers.buildDailyBriefingPrompt(
                exchangeRateLine = rateLine,
                notifications = notifications,
                isUz = isUz
            )
            val prompt = if (openTasks.isEmpty()) {
                basePrompt
            } else {
                val taskBlock = openTasks.joinToString("\n") { "- ${it.title}" }
                if (isUz) {
                    "$basePrompt\n\nBajarilmagan shaxsiy vazifalar (${openTasks.size} ta) — bularni ham qisqacha eslatib o't:\n$taskBlock"
                } else {
                    "$basePrompt\n\nPending personal tasks (${openTasks.size}) — briefly remind me of these too:\n$taskBlock"
                }
            }

            val replyLang = if (isUz) "Uzbek (O'zbek tili)" else "English"
            val memoryNote = buildMemoryContextBlock()
            val provider = llmRouter.activeProvider(1, requiresVision = false)

            if (cfg.streamingChatEnabled && provider is com.phoneagent.app.llm.CloudApiProvider) {
                val sys = "You are PhoneAgent AI delivering a warm, concise 30-second daily briefing in $replyLang. " +
                    "Use short readable bullet points suitable for voice playback. Do NOT output JSON.$memoryNote"
                val enableStreamTts = cfg.streamingTtsEnabled && (cfg.voiceOutputEnabled || _isLiveMode.value)
                val extractor = if (enableStreamTts) com.phoneagent.app.voice.StreamingSentenceExtractor() else null
                var startedTts = false
                val streamRes = provider.streamChatReply(
                    systemPrompt = sys,
                    userPrompt = prompt,
                    onPartialText = { partial ->
                        if (!stopRequested) {
                            _streamingReply.value = partial
                            if (extractor != null) {
                                val sentences = extractor.feed(partial)
                                if (sentences.isNotEmpty()) {
                                    if (!startedTts) {
                                        startedTts = true
                                        voiceManager.beginStreamingSpeech(cfg.language)
                                    }
                                    sentences.forEach { voiceManager.enqueueStreamingSentence(it) }
                                }
                            }
                        }
                    }
                )
                val streamed = streamRes.getOrNull()?.trim().orEmpty()
                if (streamed.isNotBlank()) {
                    if (extractor != null && !stopRequested) {
                        val tail = extractor.flushRemaining(streamed)
                        if (!tail.isNullOrBlank()) {
                            if (!startedTts) {
                                startedTts = true
                                voiceManager.beginStreamingSpeech(cfg.language)
                            }
                            voiceManager.enqueueStreamingSentence(tail)
                        }
                        if (startedTts) activeTurnUsedStreamingTts = true
                    }
                    _streamingReply.value = ""
                    recordStep(_currentGoal.value, 1, "Daily briefing generated", "chat", "SUCCESS")
                    updateStatus(if (isUz) "Tayyor" else "Ready")
                    return streamed
                }
                if (startedTts) voiceManager.stopSpeaking()
                _streamingReply.value = ""
            }

            val jsonSys = """
You are PhoneAgent AI delivering a concise 30-second daily briefing in $replyLang.
DO NOT perform any phone taps or actions.
Return ONLY valid JSON: {"thought":"daily briefing","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your concise daily briefing in $replyLang>"}$memoryNote
""".trimIndent()
            val rawRes = provider.generateNextAction(jsonSys, prompt, null)
            val raw = rawRes.getOrElse { err ->
                return if (isUz) "AI xatosi: ${err.message}" else "AI Error: ${err.message}"
            }
            val parsed = StrictActionParser.parseOrChatFallback(raw)
            val answer = parsed.getOrNull()?.message?.trim().orEmpty().ifBlank { raw.trim() }
            recordStep(_currentGoal.value, 1, "Daily briefing generated", "chat", "SUCCESS")
            updateStatus(if (isUz) "Tayyor" else "Ready")
            return answer
        } finally {
            _isRunning.value = false
            _isVisionActive.value = false
            _currentStep.value = 0
            _streamingReply.value = ""
        }
    }

    /**
     * 1-Tap Quick Voice Note ("🎙 Eslatma -> Xulosa + Vazifalar", v5.6):
     * Turns a spoken idea or meeting transcript into a structured Markdown summary + action checklist.
     */
    fun startVoiceNoteSummary(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty() || _isRunning.value) return
        activeJob = orchestratorScope.launch {
            val cfg = settingsRepo.settings.value
            val isUz = cfg.language == "uz"
            val threadId = settingsRepo.activeThreadId.value
            val userBubble = com.phoneagent.app.data.VoiceNoteAndQueueHelper.formatVoiceNoteUserBubble(clean, isUz)

            chatMessageDao.insert(
                ChatMessageEntity(isUser = true, text = userBubble, threadId = threadId)
            )
            settingsRepo.touchThread(threadId, firstUserMessage = userBubble)

            val startedAtMs = System.currentTimeMillis()
            val summary = summarizeVoiceNote(clean)
            val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
            _lastResult.value = summary
            val isErr = summary.startsWith("AI Error") || summary.startsWith("AI xatosi")
            if (isErr && com.phoneagent.app.data.VoiceNoteAndQueueHelper.isLikelyNetworkError(summary)) {
                settingsRepo.enqueueOfflinePrompt(threadId, userBubble)
            }
            chatMessageDao.insert(
                ChatMessageEntity(
                    isUser = false,
                    text = summary,
                    isError = isErr,
                    stepsExecuted = 0,
                    threadId = threadId,
                    latencyMs = elapsedMs
                )
            )
            settingsRepo.touchThread(threadId)

            val usedStreamTts = activeTurnUsedStreamingTts
            activeTurnUsedStreamingTts = false
            if (usedStreamTts) {
                voiceManager.finishStreamingSpeech()
            } else if (settingsRepo.settings.value.voiceOutputEnabled) {
                voiceManager.speak(summary, settingsRepo.settings.value.language)
            }
        }
    }

    suspend fun summarizeVoiceNote(transcript: String): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        stopRequested = false
        activeTurnUsedStreamingTts = false
        _isRunning.value = true
        _isVisionActive.value = false
        _streamingReply.value = ""
        _currentGoal.value = if (isUz) "Ovozli eslatma xulosasi" else "Voice Note Summary"
        _currentStep.value = 1
        _trace.value = emptyList()

        try {
            updateStatus(if (isUz) "🎙 Ovozli eslatma tuzilmoqda..." else "🎙 Structuring voice note...")
            val replyLang = if (isUz) "Uzbek (O'zbek tili)" else "English"
            val memoryNote = buildMemoryContextBlock()
            val prompt = com.phoneagent.app.data.VoiceNoteAndQueueHelper.buildVoiceNoteSummaryPrompt(
                transcript = transcript,
                isUz = isUz
            )
            val provider = llmRouter.activeProvider(1, requiresVision = false)

            if (cfg.streamingChatEnabled && provider is com.phoneagent.app.llm.CloudApiProvider) {
                val sys = "You are PhoneAgent AI turning a voice note into a clear, actionable Markdown summary + task checklist in $replyLang. " +
                    "Do NOT output JSON.$memoryNote"
                val enableStreamTts = cfg.streamingTtsEnabled && (cfg.voiceOutputEnabled || _isLiveMode.value)
                val extractor = if (enableStreamTts) com.phoneagent.app.voice.StreamingSentenceExtractor() else null
                var startedTts = false
                val streamRes = provider.streamChatReply(
                    systemPrompt = sys,
                    userPrompt = prompt,
                    onPartialText = { partial ->
                        if (!stopRequested) {
                            _streamingReply.value = partial
                            if (extractor != null) {
                                val sentences = extractor.feed(partial)
                                if (sentences.isNotEmpty()) {
                                    if (!startedTts) {
                                        startedTts = true
                                        voiceManager.beginStreamingSpeech(cfg.language)
                                    }
                                    sentences.forEach { voiceManager.enqueueStreamingSentence(it) }
                                }
                            }
                        }
                    }
                )
                val streamed = streamRes.getOrNull()?.trim().orEmpty()
                if (streamed.isNotBlank()) {
                    if (extractor != null && !stopRequested) {
                        val tail = extractor.flushRemaining(streamed)
                        if (!tail.isNullOrBlank()) {
                            if (!startedTts) {
                                startedTts = true
                                voiceManager.beginStreamingSpeech(cfg.language)
                            }
                            voiceManager.enqueueStreamingSentence(tail)
                        }
                        if (startedTts) activeTurnUsedStreamingTts = true
                    }
                    _streamingReply.value = ""
                    recordStep(_currentGoal.value, 1, "Voice note summarized", "chat", "SUCCESS")
                    updateStatus(if (isUz) "Tayyor" else "Ready")
                    return streamed
                }
                if (startedTts) voiceManager.stopSpeaking()
                _streamingReply.value = ""
            }

            val jsonSys = """
You are PhoneAgent AI turning a voice note into a crisp Markdown summary and task checklist in $replyLang.
DO NOT perform any phone taps or actions.
Return ONLY valid JSON: {"thought":"voice note summary","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your Markdown summary and tasks in $replyLang>"}$memoryNote
""".trimIndent()
            val rawRes = provider.generateNextAction(jsonSys, prompt, null)
            val raw = rawRes.getOrElse { err ->
                return if (isUz) "AI xatosi: ${err.message}" else "AI Error: ${err.message}"
            }
            val parsed = StrictActionParser.parseOrChatFallback(raw)
            val answer = parsed.getOrNull()?.message?.trim().orEmpty().ifBlank { raw.trim() }
            recordStep(_currentGoal.value, 1, "Voice note summarized", "chat", "SUCCESS")
            updateStatus(if (isUz) "Tayyor" else "Ready")
            return answer
        } finally {
            _isRunning.value = false
            _isVisionActive.value = false
            _currentStep.value = 0
            _streamingReply.value = ""
        }
    }

    fun clearConversation() {
        val threadId = settingsRepo.activeThreadId.value
        orchestratorScope.launch {
            chatMessageDao.deleteByThread(threadId)
        }
        _trace.value = emptyList()
        _lastResult.value = ""
    }

    fun toggleMessageBookmark(messageId: Long, currentlyBookmarked: Boolean) {
        if (messageId <= 0L) return
        orchestratorScope.launch {
            chatMessageDao.setBookmarked(messageId, !currentlyBookmarked)
        }
    }

    fun toggleMessageChecklistLine(messageId: Long, currentText: String, lineIndex: Int) {
        if (messageId <= 0L) return
        val updated = com.phoneagent.app.data.SmartTasksHelper.toggleCheckboxAtLine(currentText, lineIndex)
        if (updated == currentText) return
        orchestratorScope.launch {
            chatMessageDao.updateText(messageId, updated)
        }
    }

    fun deleteThreadMessages(threadId: Long) {
        orchestratorScope.launch {
            chatMessageDao.deleteByThread(threadId)
        }
    }

    /**
     * Regenerates an assistant reply by locating the preceding user prompt,
     * trimming that turn in the active thread, and re-running the prompt.
     */
    fun regenerateMessage(assistantMessageId: Long) {
        if (_isRunning.value) return
        val threadId = settingsRepo.activeThreadId.value
        val resolved = com.phoneagent.app.data.ChatUtilities.findPromptForAssistantMessage(
            messages = conversation.value,
            assistantMessageId = assistantMessageId
        ) ?: return
        val (userMsgId, promptText) = resolved
        if (promptText.isBlank()) return
        orchestratorScope.launch {
            chatMessageDao.deleteFromMessage(threadId, userMsgId)
            startTask(promptText, bypassCache = true)
        }
    }

    /**
     * Edits a previous user message in-place by trimming from that message onward
     * in the active thread and sending the updated prompt.
     */
    fun editAndResendMessage(userMessageId: Long, newText: String) {
        val clean = newText.trim()
        if (clean.isEmpty() || _isRunning.value) return
        val threadId = settingsRepo.activeThreadId.value
        orchestratorScope.launch {
            chatMessageDao.deleteFromMessage(threadId, userMessageId)
            startTask(clean)
        }
    }

    fun stop() {
        stopRequested = true
        activeTurnUsedStreamingTts = false
        _isLiveMode.value = false
        _isVisionActive.value = false
        _streamingReply.value = ""
        safetyGuardrail.resolve(false)
        activeJob?.cancel()
        activeJob = null
        _isRunning.value = false
        _currentStep.value = 0
        voiceManager.cancelListening()
        voiceManager.stopSpeaking()
        val isUz = settingsRepo.settings.value.language == "uz"
        val stoppedText = if (isUz) "To'xtatildi" else "Stopped"
        updateStatus(stoppedText)
    }

    suspend fun runTask(
        userGoal: String,
        priorConversation: List<ChatMessageEntity> = emptyList(),
        attachment: com.phoneagent.app.data.ChatAttachment? = null,
        bypassCache: Boolean = false
    ): String {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"

        stopRequested = false
        activeTurnUsedStreamingTts = false
        _isRunning.value = true
        _isVisionActive.value = false
        _streamingReply.value = ""
        _currentGoal.value = userGoal
        _currentStep.value = 0
        _trace.value = emptyList()
        OverlayHudService.onEmergencyStop = { stop() }

        val history = mutableListOf<String>()
        val recordedSteps = mutableListOf<AgentStepDecision>()
        var lastNotificationsContext = ""
        var lastToolOutput = ""
        var lastActionName = ""
        val approvedProtectedPackages = mutableSetOf<String>()
        var lastUiSignature = ""
        var sameUiCount = 0
        val maxSteps = cfg.maxSteps
        val conversationSummary = com.phoneagent.app.voice.SmartContextCompressor.buildCompactHistory(
            messages = priorConversation
        )
        val activePersona = settingsRepo.chatThreads.value
            .firstOrNull { it.id == settingsRepo.activeThreadId.value }
            ?.customPersona.orEmpty()
        val cacheKey: String? = if (
            attachment == null &&
            cfg.responseCacheEnabled &&
            com.phoneagent.app.data.PromptResponseCache.isCacheablePrompt(
                prompt = userGoal,
                hasPriorContext = priorConversation.isNotEmpty()
            )
        ) {
            com.phoneagent.app.data.PromptResponseCache.buildKey(
                prompt = userGoal,
                language = cfg.language,
                tone = cfg.assistantTone.name,
                persona = activePersona
            )
        } else {
            null
        }

        try {
            // v5.3: 0-ms, 0-token Local Fast-Path for unambiguous quick device commands & offline calculator
            if (attachment == null && cfg.instantLocalCommandsEnabled) {
                val instantCmd = com.phoneagent.app.system.InstantCommandRouter.match(userGoal, isUz)
                if (instantCmd != null) {
                    val outcome = com.phoneagent.app.system.InstantCommandRouter.execute(
                        command = instantCmd,
                        systemActions = systemActions,
                        isUz = isUz
                    )
                    if (outcome.succeeded) {
                        recordStep(userGoal, 1, "Instant local fast-path (0 token)", outcome.actionName, "SUCCESS")
                        updateStatus(if (isUz) "Tayyor" else "Ready")
                        return outcome.message
                    }
                }
            }

            // v5.9: 0-ms, 0-token Smart Response Cache for repeated standalone questions/translations
            if (cacheKey != null && !bypassCache) {
                val cached = com.phoneagent.app.data.PromptResponseCache.get(cacheKey)
                if (!cached.isNullOrBlank()) {
                    recordStep(userGoal, 1, "Smart response cache hit (0 token)", "chat", "SUCCESS")
                    updateStatus(if (isUz) "Tayyor ⚡" else "Ready ⚡")
                    return cached
                }
            }

            // v4.3: Direct multimodal attachment analysis (Image, PDF render, or Text/JSON/CSV file)
            if (attachment != null) {
                val hasImg = !attachment.imageBase64Jpeg.isNullOrBlank()
                _isVisionActive.value = hasImg
                updateStatus(
                    if (isUz) "📎 ${attachment.displayName} tahlil qilinmoqda..."
                    else "📎 Analyzing ${attachment.displayName}..."
                )
                val replyLang = if (isUz) "Uzbek (O'zbek tili)" else "English"
                val memoryNote = buildMemoryContextBlock()
                val toneNote = buildToneContextBlock()
                val attachSys = """
You are PhoneAgent AI analyzing a user-attached file (${attachment.kind.name}: ${attachment.displayName}).
Answer clearly, accurately, and concisely in $replyLang. Use clean Markdown (headings, bullets, code blocks) where helpful.
Return ONLY valid JSON: {"thought":"attachment analysis","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your detailed answer in $replyLang>"}$memoryNote$toneNote
""".trimIndent()
                val attachPrompt = buildString {
                    if (conversationSummary.isNotBlank()) {
                        appendLine("Previous Conversation:")
                        appendLine(conversationSummary)
                    }
                    appendLine("Attached File: ${attachment.displayName} (${attachment.mimeType}${attachment.pageInfo?.let { ", $it" }.orEmpty()})")
                    if (!attachment.extractedText.isNullOrBlank()) {
                        appendLine("Extracted Document Content:")
                        appendLine(attachment.extractedText)
                    }
                    appendLine("User Request: $userGoal")
                }
                val provider = llmRouter.activeProvider(1, requiresVision = hasImg)
                val rawRes = provider.generateNextAction(
                    systemPrompt = attachSys,
                    userPrompt = attachPrompt,
                    imageBase64Jpeg = attachment.imageBase64Jpeg
                )
                val raw = rawRes.getOrElse { err ->
                    val errMsg = err.message ?: "LLM error"
                    recordStep(userGoal, 1, errMsg, "error", "FAILED", hasImg)
                    updateStatus(if (isUz) "Xatolik" else "Error")
                    return if (isUz) "AI xatosi: $errMsg" else "AI Error: $errMsg"
                }
                val parsed = StrictActionParser.parseOrChatFallback(raw)
                val answer = parsed.getOrNull()?.message?.trim().orEmpty().ifBlank { raw.trim() }
                recordStep(userGoal, 1, "Analyzed attachment: ${attachment.displayName}", "chat", "SUCCESS", hasImg)
                updateStatus(if (isUz) "Tayyor" else "Ready")
                return answer
            }

            // v3.8 + v5.0: Fast SSE streaming + Streaming Sentence TTS for pure conversational chat
            if (cfg.streamingChatEnabled && isPureConversationalPrompt(userGoal)) {
                val initialProvider = llmRouter.activeProvider(1, requiresVision = false)
                if (initialProvider is com.phoneagent.app.llm.CloudApiProvider) {
                    updateStatus(if (isUz) "Javob yozilmoqda..." else "Streaming reply...")
                    val replyLang = if (isUz) "Uzbek (O'zbek tili)" else "English"
                    val memoryNote = buildMemoryContextBlock()
                    val toneNote = buildToneContextBlock()
                    val chatSys = "You are PhoneAgent AI, a friendly, concise, and helpful assistant. " +
                        "Reply naturally in $replyLang. Do NOT output JSON — reply in plain natural text.$memoryNote$toneNote"
                    val chatPrompt = buildString {
                        if (conversationSummary.isNotBlank()) {
                            append("Previous Conversation:\n")
                            append(conversationSummary)
                            append("\n\n")
                        }
                        append("User: ")
                        append(userGoal)
                    }
                    val enableStreamTts = cfg.streamingTtsEnabled && (cfg.voiceOutputEnabled || _isLiveMode.value)
                    val sentenceExtractor = if (enableStreamTts) com.phoneagent.app.voice.StreamingSentenceExtractor() else null
                    var startedStreamTts = false
                    val streamRes = initialProvider.streamChatReply(
                        systemPrompt = chatSys,
                        userPrompt = chatPrompt,
                        onPartialText = { partial ->
                            if (!stopRequested) {
                                _streamingReply.value = partial
                                if (sentenceExtractor != null) {
                                    val readySentences = sentenceExtractor.feed(partial)
                                    if (readySentences.isNotEmpty()) {
                                        if (!startedStreamTts) {
                                            startedStreamTts = true
                                            voiceManager.beginStreamingSpeech(cfg.language)
                                        }
                                        readySentences.forEach { s ->
                                            voiceManager.enqueueStreamingSentence(s)
                                        }
                                    }
                                }
                            }
                        }
                    )
                    val streamedText = streamRes.getOrNull()?.trim().orEmpty()
                    if (streamedText.isNotBlank()) {
                        if (sentenceExtractor != null && !stopRequested) {
                            val tail = sentenceExtractor.flushRemaining(streamedText)
                            if (!tail.isNullOrBlank()) {
                                if (!startedStreamTts) {
                                    startedStreamTts = true
                                    voiceManager.beginStreamingSpeech(cfg.language)
                                }
                                voiceManager.enqueueStreamingSentence(tail)
                            }
                            if (startedStreamTts) {
                                activeTurnUsedStreamingTts = true
                            }
                        }
                        _streamingReply.value = ""
                        if (cacheKey != null) {
                            com.phoneagent.app.data.PromptResponseCache.put(cacheKey, streamedText)
                        }
                        recordStep(userGoal, 1, "Streaming conversational reply", "chat", "SUCCESS")
                        updateStatus(if (isUz) "Tayyor" else "Ready")
                        return streamedText
                    }
                    if (startedStreamTts) {
                        voiceManager.stopSpeaking()
                    }
                    _streamingReply.value = ""
                }
            }

            for (step in 1..maxSteps) {
                if (stopRequested) {
                    return if (isUz) "Foydalanuvchi tomonidan to'xtatildi." else "Stopped by user."
                }
                _currentStep.value = step

                val service = AgentAccessibilityService.instance
                val uiJson: String
                val pkg: String
                var visionFrame: AnnotatedVisionFrame? = null

                if (service != null) {
                    updateStatus(
                        if (isUz) "$step/$maxSteps • Ekran kuzatilmoqda..." else "Step $step/$maxSteps • Observing..."
                    )
                    uiJson = service.observeScreenJson(redactSensitiveData = cfg.redactSensitiveData)
                    pkg = AgentAccessibilityService.currentPackage.value

                    // Banking / Protected App Guardrail
                    if (cfg.protectBankingApps &&
                        pkg.isNotBlank() &&
                        pkg !in approvedProtectedPackages &&
                        safetyGuardrail.isProtectedPackage(pkg, cfg.protectedPackages.toSet())
                    ) {
                        updateStatus(
                            if (isUz) "Himoyalangan ilova aniqlandi..." else "Protected app detected..."
                        )
                        val promptDesc = if (isUz) {
                            "Himoyalangan moliya/bank ilovasi ($pkg) ochiq. Agent bu ilovada davom etishiga ruxsat berasizmi?"
                        } else {
                            "Protected banking/payment app ($pkg) is in foreground. Allow PhoneAgent to continue inside it?"
                        }
                        val allowed = safetyGuardrail.requestUserApproval(promptDesc)
                        if (!allowed) {
                            recordStep(userGoal, step, "Blocked protected app: $pkg", "protected_app", "BLOCKED")
                            updateStatus(if (isUz) "Bloklandi" else "Blocked")
                            return if (isUz) {
                                "Xavfsizlik sababli himoyalangan ilovada ($pkg) bajarish to'xtatildi."
                            } else {
                                "Stopped for safety: protected app ($pkg) was blocked by user."
                            }
                        }
                        approvedProtectedPackages.add(pkg)
                    }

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

                    // Smart Vision (Set-of-Mark) decision
                    val inOwnAppChat = pkg == "com.phoneagent.app" && step == 1
                    val wantVision = when (cfg.visionMode) {
                        VisionMode.OFF -> false
                        VisionMode.ALWAYS -> !inOwnAppChat || SetOfMarkAnnotator.shouldTriggerAutoVision(
                            userGoal = userGoal,
                            nodes = emptyList(),
                            sameUiCount = 0
                        ) && userGoalMentionsScreen(userGoal)
                        VisionMode.AUTO_FALLBACK -> {
                            if (inOwnAppChat) {
                                userGoalMentionsScreen(userGoal)
                            } else {
                                SetOfMarkAnnotator.shouldTriggerAutoVision(
                                    userGoal = userGoal,
                                    nodes = service.getLastCompactNodes(),
                                    sameUiCount = sameUiCount
                                )
                            }
                        }
                    }

                    if (wantVision) {
                        _isVisionActive.value = true
                        updateStatus(
                            if (isUz) "$step/$maxSteps • 👁 Vision skrinshot olinmoqda..."
                            else "Step $step/$maxSteps • 👁 Capturing Vision..."
                        )
                        visionFrame = service.captureAnnotatedVisionFrame(
                            redactPasswords = cfg.redactSensitiveData
                        )
                    } else {
                        _isVisionActive.value = false
                    }
                } else {
                    uiJson = "[]"
                    pkg = ""
                    _isVisionActive.value = false
                }

                val usedVisionThisStep = visionFrame != null
                _isVisionActive.value = usedVisionThisStep
                val sysPrompt = buildSystemPrompt(
                    langCode = cfg.language,
                    accessibilityAvailable = service != null,
                    hasVisionImage = usedVisionThisStep
                )

                updateStatus(
                    if (usedVisionThisStep) {
                        if (isUz) "$step/$maxSteps • 👁 Vision AI tahlil qilmoqda..."
                        else "Step $step/$maxSteps • 👁 Vision AI analyzing..."
                    } else {
                        if (isUz) "AI javob tayyorlamoqda..." else "AI is thinking..."
                    }
                )

                val userPrompt = buildString {
                    if (conversationSummary.isNotBlank()) {
                        appendLine("Previous Conversation:")
                        appendLine(conversationSummary)
                    }
                    appendLine("User Message / Goal: $userGoal")
                    appendLine("Step: $step of $maxSteps")
                    if (service != null) {
                        val (screenW, screenH) = service.getScreenSize()
                        appendLine("Current Foreground App: ${pkg.ifBlank { "unknown" }}")
                        if (screenW > 0 && screenH > 0) {
                            appendLine("Screen Resolution: ${screenW}x${screenH} px")
                        }
                        if (visionFrame != null) {
                            appendLine(
                                "Set-of-Mark Vision Attached: ${visionFrame.markedNodesCount} numbered badges drawn (original ${visionFrame.originalWidth}x${visionFrame.originalHeight})."
                            )
                        }
                        appendLine("Recent Action History: ${history.takeLast(5).joinToString(" | ").ifBlank { "none" }}")
                        val selfVerify = buildSelfVerifyHint(sameUiCount, lastActionName)
                        if (selfVerify.isNotBlank()) {
                            appendLine(selfVerify)
                        }
                        appendLine("Visible UI Elements: ${uiJson.take(6500)}")
                    } else {
                        appendLine("Accessibility Service: OFF (reply normally as chat, or use direct system actions if requested).")
                    }
                    if (lastNotificationsContext.isNotBlank()) {
                        appendLine("Recent Notifications (redacted):")
                        appendLine(lastNotificationsContext)
                    }
                    if (lastToolOutput.isNotBlank()) {
                        appendLine("Previous Direct Tool Output:")
                        appendLine(lastToolOutput)
                    }
                }

                val provider = llmRouter.activeProvider(step, requiresVision = usedVisionThisStep)
                val rawResp = provider.generateNextAction(
                    systemPrompt = sysPrompt,
                    userPrompt = userPrompt,
                    imageBase64Jpeg = visionFrame?.base64Jpeg
                ).getOrElse { err ->
                    val errMsg = err.message ?: "LLM error"
                    recordStep(userGoal, step, errMsg, "error", "FAILED", usedVisionThisStep)
                    updateStatus(if (isUz) "Xatolik" else "Error")
                    return if (isUz) "AI xatosi: $errMsg" else "AI Error: $errMsg"
                }

                val parsed = StrictActionParser.parseOrChatFallback(rawResp)
                if (parsed.isFailure) {
                    recordStep(
                        userGoal,
                        step,
                        "Invalid JSON: ${parsed.exceptionOrNull()?.message}",
                        "parse_error",
                        "RETRY",
                        usedVisionThisStep
                    )
                    continue
                }
                val decision = parsed.getOrThrow()

                val actionLower = decision.action.lowercase()
                if (decision.isDone || actionLower == "done" || actionLower == "chat") {
                    val doneText = decision.message?.takeIf { it.isNotBlank() }
                        ?: decision.thought.takeIf { it.isNotBlank() }
                        ?: if (isUz) "Vazifa bajarildi." else "Task completed."
                    val logAction = if (actionLower == "chat") "chat" else "done"
                    if (logAction == "done" && recordedSteps.isNotEmpty()) {
                        _lastWorkflowDraft.value = WorkflowDraft(
                            goal = userGoal,
                            steps = recordedSteps.toList()
                        )
                    }
                    if (logAction == "chat" && step == 1 && recordedSteps.isEmpty() && cacheKey != null) {
                        com.phoneagent.app.data.PromptResponseCache.put(cacheKey, doneText)
                    }
                    recordStep(userGoal, step, decision.thought.ifBlank { doneText.take(120) }, logAction, "OK", usedVisionThisStep)
                    updateStatus(if (isUz) "Tayyor ✓" else "Done ✓")
                    return doneText
                }

                if (service == null && requiresAccessibilityService(actionLower)) {
                    val needAccMsg = if (isUz) {
                        "Bu buyruqni ekranda bajarish uchun Maxsus imkoniyatlar (Accessibility Service) kerak. 'Sozlash' bo'limidan yoqing."
                    } else {
                        "This phone action requires Accessibility Service. Please enable it in the Setup tab."
                    }
                    recordStep(userGoal, step, needAccMsg, actionLower, "NEEDS_SETUP", usedVisionThisStep)
                    updateStatus(if (isUz) "Ruxsat kerak" else "Setup needed")
                    return needAccMsg
                }

                if (actionLower == "read_notifications") {
                    if (!NotificationStore.isConnected.value && NotificationStore.recent.value.isEmpty()) {
                        val setupMsg = if (isUz) {
                            "Bildirishnomalarni o'qish uchun 'Sozlash' bo'limidan Bildirishnoma ruxsatini (Notification Access) yoqing."
                        } else {
                            "To read notifications, please enable Notification Access in the Setup tab."
                        }
                        recordStep(userGoal, step, setupMsg, actionLower, "NEEDS_SETUP", usedVisionThisStep)
                        updateStatus(if (isUz) "Ruxsat kerak" else "Setup needed")
                        return setupMsg
                    }
                    lastNotificationsContext = NotificationStore.formatForPrompt(
                        appFilter = decision.stringParam("app"),
                        limit = decision.intParam("limit") ?: 5
                    )
                    lastActionName = actionLower
                    history.add("Step $step: read_notifications -> loaded")
                    recordStep(userGoal, step, decision.thought.ifBlank { "Read notifications" }, actionLower, "OK", usedVisionThisStep)
                    continue
                }

                if (actionLower == "get_clipboard") {
                    val clipText = systemActions.readClipboard(redactSensitiveData = cfg.redactSensitiveData)
                    lastToolOutput = if (clipText.isBlank()) "Clipboard is empty." else "Clipboard: $clipText"
                    lastActionName = actionLower
                    history.add("Step $step: get_clipboard -> ${if (clipText.isBlank()) "EMPTY" else "OK"}")
                    recordStep(userGoal, step, decision.thought.ifBlank { "Read clipboard" }, actionLower, "OK", usedVisionThisStep)
                    continue
                }

                if (actionLower == "search_contacts") {
                    val query = decision.stringParam("query") ?: decision.stringParam("name") ?: ""
                    val contactRes = systemActions.searchContacts(query)
                    lastToolOutput = if (contactRes.isBlank()) "No contacts found for '$query'." else "Contacts:\n$contactRes"
                    lastActionName = actionLower
                    history.add("Step $step: search_contacts($query) -> OK")
                    recordStep(userGoal, step, decision.thought.ifBlank { "Search contacts: $query" }, actionLower, "OK", usedVisionThisStep)
                    continue
                }

                if (actionLower == "web_search") {
                    val query = decision.stringParam("query") ?: decision.stringParam("q") ?: userGoal
                    updateStatus(if (isUz) "🌐 Internetdan qidirilmoqda..." else "🌐 Searching web...")
                    val searchText = if (!cfg.webSearchEnabled) {
                        "Web search is currently disabled in Settings."
                    } else {
                        com.phoneagent.app.system.LiveWebTools.searchWeb(query)
                            .getOrElse { "Web search error: ${it.message}" }
                    }
                    lastToolOutput = "Web Search ($query):\n$searchText"
                    lastActionName = actionLower
                    history.add("Step $step: web_search($query) -> OK")
                    recordStep(userGoal, step, decision.thought.ifBlank { "Web search: $query" }, actionLower, "OK", usedVisionThisStep)
                    continue
                }

                if (actionLower == "fetch_webpage") {
                    val targetUrl = decision.stringParam("url") ?: ""
                    updateStatus(if (isUz) "🌐 Sahifa o'qilmoqda..." else "🌐 Reading webpage...")
                    val pageText = if (!cfg.webSearchEnabled) {
                        "Web access is currently disabled in Settings."
                    } else {
                        com.phoneagent.app.system.LiveWebTools.fetchWebpage(
                            rawUrl = targetUrl,
                            redactSensitiveData = cfg.redactSensitiveData
                        ).fold(
                            onSuccess = { page ->
                                buildString {
                                    if (page.title.isNotBlank()) appendLine("Title: ${page.title}")
                                    appendLine("URL: ${page.url}")
                                    appendLine(page.content)
                                }
                            },
                            onFailure = { "Webpage fetch error: ${it.message}" }
                        )
                    }
                    lastToolOutput = pageText
                    lastActionName = actionLower
                    history.add("Step $step: fetch_webpage($targetUrl) -> OK")
                    recordStep(userGoal, step, decision.thought.ifBlank { "Fetch webpage: $targetUrl" }, actionLower, "OK", usedVisionThisStep)
                    continue
                }

                if (actionLower == "exchange_rate") {
                    val base = decision.stringParam("base") ?: decision.stringParam("from") ?: "USD"
                    val target = decision.stringParam("target") ?: decision.stringParam("to") ?: "UZS"
                    updateStatus(if (isUz) "💱 Valyuta kursi olinmoqda..." else "💱 Fetching exchange rate...")
                    val rateText = com.phoneagent.app.system.LiveWebTools.fetchExchangeRate(base, target)
                        .getOrElse { "Exchange rate error: ${it.message}" }
                    lastToolOutput = "Live Exchange Rate: $rateText"
                    lastActionName = actionLower
                    history.add("Step $step: exchange_rate($base->$target) -> OK")
                    recordStep(userGoal, step, decision.thought.ifBlank { "Exchange rate $base/$target" }, actionLower, "OK", usedVisionThisStep)
                    continue
                }

                if (cfg.safetyConfirmEnabled &&
                    (actionLower == "reply_notification" ||
                        safetyGuardrail.isSensitiveAction(decision.thought, decision.params.toString(), decision.requiresConfirmation))
                ) {
                    updateStatus(
                        if (isUz) "Tasdiqlash kutilmoqda..." else "Waiting for confirmation..."
                    )
                    val approved = safetyGuardrail.requestUserApproval("${decision.action}: ${decision.thought}")
                    if (!approved) {
                        recordStep(userGoal, step, decision.thought, decision.action, "CANCELLED", usedVisionThisStep)
                        updateStatus(if (isUz) "Bekor qilindi" else "Cancelled")
                        return if (isUz) "Amal foydalanuvchi tomonidan bekor qilindi." else "Action cancelled by user."
                    }
                }

                updateStatus("$step/$maxSteps • ${decision.action}")
                val ok = executeDecision(service, decision)
                val status = if (ok) "OK" else "FAILED"
                lastActionName = decision.action
                if (ok) {
                    sanitizeStepForMacro(decision)?.let { recordedSteps.add(it) }
                }
                history.add("Step $step: ${decision.action}(${decision.params}) -> $status")
                recordStep(userGoal, step, decision.thought, decision.action, status, usedVisionThisStep)

                if (service == null && ok && actionLower != "wait") {
                    if (recordedSteps.isNotEmpty()) {
                        _lastWorkflowDraft.value = WorkflowDraft(
                            goal = userGoal,
                            steps = recordedSteps.toList()
                        )
                    }
                    val directDone = decision.message?.takeIf { it.isNotBlank() }
                        ?: decision.thought.takeIf { it.isNotBlank() }
                        ?: if (isUz) "Bajarildi." else "Done."
                    updateStatus(if (isUz) "Bajarildi ✓" else "Done ✓")
                    return directDone
                }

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
            _isVisionActive.value = false
            _currentStep.value = 0
        }
    }

    fun clearWorkflowDraft() {
        _lastWorkflowDraft.value = null
    }

    fun startWorkflow(workflow: SavedWorkflowEntity, onStarted: (() -> Unit)? = null) {
        if (_isRunning.value) return
        onStarted?.invoke()
        activeJob = orchestratorScope.launch {
            val result = runWorkflowNow(workflow)
            _lastResult.value = result
            val cfg = settingsRepo.settings.value
            if (cfg.voiceOutputEnabled) {
                voiceManager.speak(text = result, langCode = cfg.language)
            }
        }
    }

    suspend fun runWorkflowNow(workflow: SavedWorkflowEntity): String {
        val label = "▶ ${workflow.name}"
        chatMessageDao.insert(ChatMessageEntity(isUser = true, text = label))
        if (workflow.id > 0L) {
            savedWorkflowDao.markExecuted(workflow.id)
        }

        val steps = if (workflow.useMacroReplay) {
            WorkflowCodec.decodeSteps(workflow.stepsJson)
        } else {
            emptyList()
        }

        val result = if (steps.isNotEmpty()) {
            val replayOutcome = replayMacroSteps(workflow, steps)
            if (replayOutcome != null) {
                replayOutcome
            } else {
                // Macro replay hit a changed screen — fall back to autonomous LLM execution
                val fallbackPrior = chatMessageDao.getRecent(limit = 4)
                runTask(workflow.goal, fallbackPrior)
            }
        } else {
            val priorContext = chatMessageDao.getRecent(limit = 4)
            runTask(workflow.goal, priorContext)
        }

        val isErr = result.startsWith("AI Error") || result.startsWith("AI xatosi")
        chatMessageDao.insert(
            ChatMessageEntity(
                isUser = false,
                text = result,
                isError = isErr,
                stepsExecuted = _trace.value.count { it.action != "chat" && it.action != "done" }
            )
        )
        return result
    }

    /**
     * Replays recorded macro actions directly with zero LLM calls while preserving safety guardrails.
     * Returns a final message if replay finished (or was cancelled/blocked), or null to trigger LLM fallback.
     */
    private suspend fun replayMacroSteps(
        workflow: SavedWorkflowEntity,
        steps: List<AgentStepDecision>
    ): String? {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"

        stopRequested = false
        _isRunning.value = true
        _isVisionActive.value = false
        _currentGoal.value = workflow.name
        _currentStep.value = 0
        _trace.value = emptyList()
        OverlayHudService.onEmergencyStop = { stop() }

        val approvedProtectedPackages = mutableSetOf<String>()
        try {
            for ((index, stepDecision) in steps.withIndex()) {
                val stepNum = index + 1
                if (stopRequested) {
                    return if (isUz) "Ssenariy to'xtatildi." else "Workflow stopped."
                }
                _currentStep.value = stepNum

                val service = AgentAccessibilityService.instance
                val actionLower = stepDecision.action.lowercase()
                if (service == null && requiresAccessibilityService(actionLower)) {
                    return null // let runTask report setup message or handle fallback
                }

                if (service != null && cfg.protectBankingApps) {
                    val pkg = AgentAccessibilityService.currentPackage.value
                    if (pkg.isNotBlank() &&
                        pkg !in approvedProtectedPackages &&
                        safetyGuardrail.isProtectedPackage(pkg, cfg.protectedPackages.toSet())
                    ) {
                        val promptDesc = if (isUz) {
                            "Himoyalangan ilova ($pkg) ochiq. '${workflow.name}' ssenariysiga ruxsat berasizmi?"
                        } else {
                            "Protected app ($pkg) is open. Allow workflow '${workflow.name}' to continue?"
                        }
                        if (!safetyGuardrail.requestUserApproval(promptDesc)) {
                            recordStep(workflow.name, stepNum, "Blocked protected app: $pkg", "protected_app", "BLOCKED")
                            return if (isUz) "Xavfsizlik sababli bloklandi ($pkg)." else "Blocked for safety ($pkg)."
                        }
                        approvedProtectedPackages.add(pkg)
                    }
                }

                if (cfg.safetyConfirmEnabled &&
                    safetyGuardrail.isSensitiveAction(stepDecision.thought, stepDecision.params.toString(), stepDecision.requiresConfirmation)
                ) {
                    val approved = safetyGuardrail.requestUserApproval("${workflow.name}: ${stepDecision.action}")
                    if (!approved) {
                        recordStep(workflow.name, stepNum, stepDecision.thought, stepDecision.action, "CANCELLED")
                        return if (isUz) "Ssenariy bekor qilindi." else "Workflow cancelled by user."
                    }
                }

                updateStatus(
                    if (isUz) "Makro $stepNum/${steps.size} • ${stepDecision.action}"
                    else "Macro $stepNum/${steps.size} • ${stepDecision.action}"
                )
                val ok = executeDecision(service, stepDecision)
                recordStep(
                    goal = workflow.name,
                    step = stepNum,
                    thought = "Macro: ${stepDecision.thought}".trim(),
                    action = stepDecision.action,
                    status = if (ok) "OK" else "FAILED"
                )
                if (!ok) {
                    updateStatus(
                        if (isUz) "Makro o'xshamadi • AI ga o'tilmoqda..."
                        else "Macro step failed • Falling back to AI..."
                    )
                    return null
                }
                if (index < steps.lastIndex) {
                    delay(cfg.stepDelayMs.toLong())
                }
            }
            updateStatus(if (isUz) "Ssenariy tayyor ✓" else "Workflow done ✓")
            return if (isUz) {
                "✓ '${workflow.name}' ssenariysi ${steps.size} qadamda bajarildi (0 AI chaqiruv)."
            } else {
                "✓ Workflow '${workflow.name}' completed in ${steps.size} steps (0 AI calls)."
            }
        } catch (_: CancellationException) {
            updateStatus(if (isUz) "To'xtatildi" else "Cancelled")
            return if (isUz) "To'xtatildi." else "Cancelled."
        } finally {
            _isRunning.value = false
            _isVisionActive.value = false
            _currentStep.value = 0
        }
    }

    internal fun sanitizeStepForMacro(decision: AgentStepDecision): AgentStepDecision? {
        val actionLower = decision.action.lowercase()
        if (actionLower in setOf("done", "chat", "error", "parse_error", "reply_notification")) return null
        val textParam = decision.stringParam("text")
        if (textParam != null) {
            val redacted = SensitiveDataRedactor.redact(textParam, isPasswordField = false, enabled = true)
            if (redacted != textParam) return null
        }
        val thoughtLower = decision.thought.lowercase()
        val sensitiveKeywords = listOf("password", "parol", "otp", "cvv", "pin code", "karta raqam")
        if (sensitiveKeywords.any { thoughtLower.contains(it) }) return null
        return decision
    }

    private fun userGoalMentionsScreen(goal: String): Boolean {
        val lower = goal.lowercase()
        val keywords = listOf(
            "ekranda", "ekranga", "rasm", "skrinshot", "screenshot",
            "on screen", "look at", "describe screen", "what do you see"
        )
        return keywords.any { lower.contains(it) }
    }

    private fun requiresAccessibilityService(actionLower: String): Boolean {
        return actionLower in setOf(
            "tap", "tap_coordinates", "long_press", "input_text", "clear_text",
            "paste_text", "press_enter", "scroll", "swipe", "global_action", "set_clipboard"
        )
    }

    internal suspend fun executeDecision(service: AgentAccessibilityService?, d: AgentStepDecision): Boolean {
        return when (d.action.lowercase()) {
            "tap" -> {
                val s = service ?: return false
                d.intParam("node_id")?.let { s.tapNode(it) } ?: false
            }
            "tap_coordinates" -> {
                val s = service ?: return false
                val rawX = d.intParam("x") ?: return false
                val rawY = d.intParam("y") ?: return false
                val isNormalized = d.booleanParam("normalized") == true
                val (sw, sh) = s.getScreenSize()
                val finalX = if (isNormalized && sw > 0) (rawX / 1000f) * sw else rawX.toFloat()
                val finalY = if (isNormalized && sh > 0) (rawY / 1000f) * sh else rawY.toFloat()
                s.tapCoordinates(finalX, finalY)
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
            "clear_text" -> {
                val s = service ?: return false
                val id = d.intParam("node_id") ?: return false
                s.clearText(id)
            }
            "paste_text" -> {
                val s = service ?: return false
                val id = d.intParam("node_id") ?: return false
                s.pasteText(id, d.stringParam("text"))
            }
            "press_enter" -> {
                val s = service ?: return false
                s.pressEnter(d.intParam("node_id"))
            }
            "scroll" -> service?.scroll(d.stringParam("direction") ?: "DOWN") ?: false
            "swipe" -> {
                val s = service ?: return false
                val x1 = d.intParam("x1")?.toFloat() ?: return false
                val y1 = d.intParam("y1")?.toFloat() ?: return false
                val x2 = d.intParam("x2")?.toFloat() ?: return false
                val y2 = d.intParam("y2")?.toFloat() ?: return false
                val duration = (d.intParam("duration_ms") ?: 320).toLong()
                s.swipeCoordinates(x1, y1, x2, y2, duration)
            }
            "set_clipboard" -> {
                val s = service ?: return false
                val text = d.stringParam("text") ?: return false
                s.setClipboard(text)
            }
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
            "set_timer" -> {
                val seconds = d.intParam("seconds") ?: ((d.intParam("minutes") ?: return false) * 60)
                val msg = d.stringParam("message") ?: "PhoneAgent Timer"
                systemActions.setTimer(seconds, msg)
            }
            "add_calendar_event" -> {
                val title = d.stringParam("title") ?: return false
                systemActions.addCalendarEvent(
                    title = title,
                    description = d.stringParam("description") ?: "",
                    location = d.stringParam("location") ?: "",
                    beginTimeMs = d.longParam("begin_time_ms"),
                    minutesFromNow = d.intParam("minutes_from_now"),
                    durationMinutes = d.intParam("duration_minutes") ?: 60
                )
            }
            "open_url" -> systemActions.openUrl(d.stringParam("url") ?: "")
            "share_text" -> systemActions.shareText(
                text = d.stringParam("text") ?: "",
                subject = d.stringParam("subject") ?: ""
            )
            "get_clipboard", "search_contacts" -> true
            "dial" -> systemActions.dialNumber(d.stringParam("phone") ?: "")
            "open_sms" -> systemActions.openSms(
                d.stringParam("phone") ?: "",
                d.stringParam("body") ?: d.stringParam("text") ?: ""
            )
            "read_notifications" -> true
            "reply_notification" -> {
                val key = d.stringParam("key") ?: return false
                val text = d.stringParam("text") ?: d.stringParam("message") ?: return false
                NotificationStore.reply(key, text)
            }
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

    private suspend fun recordStep(
        goal: String,
        step: Int,
        thought: String,
        action: String,
        status: String,
        usedVision: Boolean = false
    ) {
        _trace.value = _trace.value + TraceItem(step, thought, action, status, usedVision)
        val actionLabel = if (usedVision && action != "chat") "$action [👁]" else action
        actionLogDao.insert(
            ActionLogEntity(
                userGoal = goal,
                stepNumber = step,
                thought = thought,
                action = actionLabel,
                status = status
            )
        )
    }

    companion object {
        private val DEVICE_ACTION_KEYWORDS = listOf(
            "och", "ochib", "bos", "bosing", "kir", "yoz", "jo'nat", "yubor", "qo'y", "yoq", "o'chir",
            "chiroq", "fonar", "budilnik", "taymer", "soat", "kalendar", "eslatma", "qo'ng'iroq", "telefon qil",
            "sms", "xabar", "bildirishnoma", "ekran", "skrinshot", "sozlama", "ovozni", "tovush", "nusxa",
            "ulash", "kontakt", "telegram", "youtube", "instagram", "whatsapp", "chrome", "gmail", "maps",
            "spotify", "wifi", "wi-fi", "bluetooth", "flashlight", "alarm", "timer", "calendar", "volume",
            "settings", "dial", "contact", "share", "http://", "https://",
            "open ", "tap ", "click ", "press ", "scroll", "swipe", "type ", "send ", "call ",
            "turn on", "turn off", "screen", "notification", "clipboard", "paste", "back", "home"
        )

        private val CONVERSATIONAL_PREFIXES = listOf(
            "salom", "assalomu", "qalaysan", "qandaysan", "rahmat", "kim", "nima", "nega",
            "qanday", "qayerda", "qachon", "tushuntir", "tarjima", "maslahat", "hisobla",
            "hello", "hi ", "hey ", "thanks", "thank you", "who ", "what ", "why ", "how ",
            "explain", "translate", "give me", "tell me", "help me understand"
        )

        internal fun isPureConversationalPrompt(goal: String): Boolean {
            val lower = goal.trim().lowercase()
            if (lower.isBlank()) return false
            if (DEVICE_ACTION_KEYWORDS.any { lower.contains(it) }) return false
            if (lower.endsWith("?")) return true
            if (CONVERSATIONAL_PREFIXES.any { lower.startsWith(it) || lower == it.trim() }) return true
            return false
        }

        internal fun buildSelfVerifyHint(sameUiCount: Int, lastAction: String): String {
            if (sameUiCount < 1) return ""
            val actionNote = if (lastAction.isNotBlank()) " ('$lastAction')" else ""
            return "SELF-VERIFY WARNING (stuck x$sameUiCount): The previous action$actionNote did NOT change the screen! " +
                "Do NOT repeat the exact same tap. Try scrolling, tapping a different badge/coordinate, pressing press_enter/BACK, or using a direct system tool."
        }
    }
}

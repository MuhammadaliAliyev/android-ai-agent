package com.phoneagent.app.overlay

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.phoneagent.app.MainActivity
import com.phoneagent.app.R
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs

/**
 * Gemini Live-inspired Floating Round Bubble & Mini-Assistant Overlay Service (v2.2).
 *
 * - Collapsed state: draggable circular glowing orb with magnetic edge-snap.
 *   - Tap: expands mini-assistant card.
 *   - Long-press: toggles voice listening (or barge-in interrupt if Live Mode is active).
 * - Expanded card:
 *   - Live status + voice transcript + Gemini Live hands-free toggle (`✨ Live`).
 *   - Direct text input bar (`⌨️`) with dynamic focus flag so it never steals keyboard focus unless opened.
 *   - Quick 1-tap command chips right inside the floating card.
 *   - Emergency STOP & Safety Confirmation controls.
 */
@AndroidEntryPoint
class OverlayHudService : Service() {

    @Inject lateinit var orchestrator: AgentOrchestrator
    @Inject lateinit var voiceManager: VoiceManager
    @Inject lateinit var safetyGuardrail: SafetyGuardrail
    @Inject lateinit var settingsRepo: SettingsRepository
    @Inject lateinit var savedWorkflowDao: SavedWorkflowDao

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var cachedWorkflows: List<SavedWorkflowEntity> = emptyList()
    private lateinit var windowManager: WindowManager
    private var rootContainer: FrameLayout? = null
    private var windowParams: WindowManager.LayoutParams? = null

    private lateinit var collapsedOrb: FrameLayout
    private lateinit var orbBackground: GradientDrawable
    private lateinit var orbIconText: TextView

    private lateinit var expandedCard: LinearLayout
    private lateinit var headerBadgeText: TextView
    private lateinit var statusBodyText: TextView
    private lateinit var micActionBtn: TextView
    private lateinit var liveActionBtn: TextView
    private lateinit var stopActionBtn: TextView
    private lateinit var textInputRow: LinearLayout
    private lateinit var overlayEditText: EditText
    private lateinit var quickChipsContainer: LinearLayout
    private lateinit var confirmContainer: LinearLayout
    private lateinit var confirmPromptText: TextView

    private var isExpanded = false
    private var isTextInputOpen = false
    private var isAppInForeground = false
    private var isPinnedInApp = false
    private var hadActiveTaskSinceStart = false
    private var idleAutoHideJob: Job? = null
    private var edgeSnapAnimator: ValueAnimator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        if (Settings.canDrawOverlays(this)) {
            setupFloatingViews()
        }
        AgentAccessibilityService.onBeforeScreenshotCapture = {
            rootContainer?.post { rootContainer?.alpha = 0f }
        }
        AgentAccessibilityService.onAfterScreenshotCapture = {
            rootContainer?.post { rootContainer?.alpha = 1f }
        }
        observeAgentAndVoiceState()
        _isRunningService.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this) || intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (rootContainer == null) {
            setupFloatingViews()
        }

        when (intent.action) {
            ACTION_STOP_AGENT -> {
                orchestrator.stop()
                safetyGuardrail.resolve(false)
            }
            ACTION_DISMISS_OVERLAY -> {
                idleAutoHideJob?.cancel()
                isPinnedInApp = false
                setTextInputMode(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_APP_FOREGROUNDED -> {
                isAppInForeground = true
                setTextInputMode(false)
                updateOverlayVisibility()
            }
            ACTION_APP_BACKGROUNDED -> {
                isAppInForeground = false
                setTextInputMode(false)
                setExpandedState(false)
                if (!currentShouldBeVisible()) {
                    idleAutoHideJob?.cancel()
                    stopSelf()
                    return START_NOT_STICKY
                }
                updateOverlayVisibility()
            }
            ACTION_PIN_BUBBLE -> {
                idleAutoHideJob?.cancel()
                isPinnedInApp = true
                setTextInputMode(false)
                setExpandedState(false)
                updateOverlayVisibility()
            }
            ACTION_SHOW_EXPANDED -> {
                idleAutoHideJob?.cancel()
                isPinnedInApp = true
                setExpandedState(true)
                updateOverlayVisibility()
            }
            ACTION_SHOW_BUBBLE -> {
                idleAutoHideJob?.cancel()
                hadActiveTaskSinceStart = true
                updateOverlayVisibility()
            }
            else -> {
                updateOverlayVisibility()
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        runCatching {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PhoneAgent Floating Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps PhoneAgent AI active in the background"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)

            val notification = buildForegroundNotification("PhoneAgent AI tayyor / Ready")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildForegroundNotification(statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, OverlayHudService::class.java).apply { action = ACTION_STOP_AGENT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, OverlayHudService::class.java).apply { action = ACTION_DISMISS_OVERLAY },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isUz = settingsRepo.settings.value.language == "uz"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_agent_logo)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, if (isUz) "TO'XTATISH" else "STOP", stopIntent)
            .addAction(0, if (isUz) "YOPISH" else "HIDE", dismissIntent)
            .build()
    }

    private fun updateNotificationText(text: String) {
        runCatching {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildForegroundNotification(text))
        }
    }

    private fun setupFloatingViews() {
        val container = FrameLayout(this)

        val orbSize = dp(58)
        orbBackground = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#4F46E5"),
                Color.parseColor("#7C3AED"),
                Color.parseColor("#06B6D4")
            )
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(dp(2), Color.parseColor("#80FFFFFF"))
        }

        orbIconText = TextView(this).apply {
            text = "✦"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        collapsedOrb = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(orbSize, orbSize)
            background = orbBackground
            elevation = dp(8).toFloat()
            addView(
                orbIconText,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }

        expandedCard = buildExpandedAssistantCard()
        expandedCard.visibility = View.GONE

        container.addView(collapsedOrb)
        container.addView(expandedCard)

        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        val initialX = (screenWidth - orbSize - dp(14)).coerceAtLeast(0)
        val initialY = (screenHeight * 0.28f).toInt()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        attachDragAndTapBehavior(
            dragHandle = collapsedOrb,
            onSingleTap = { setExpandedState(true) },
            onLongPress = { triggerVoiceFromOverlay() }
        )

        rootContainer = container
        windowParams = params
        runCatching { windowManager.addView(container, params) }
    }

    private fun buildExpandedAssistantCard(): LinearLayout {
        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#F5131724"))
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.parseColor("#3DFFFFFF"))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(dp(308), FrameLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(14), dp(12), dp(14), dp(14))
            background = cardBg
            elevation = dp(10).toFloat()
        }

        // Top header row (draggable)
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(this).apply {
            text = "✦ PhoneAgent"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        headerBadgeText = TextView(this).apply {
            text = "Tayyor"
            setTextColor(Color.parseColor("#A5B4FC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(6), dp(2), dp(6), dp(2))
        }

        val typeToggleBtn = makeHeaderIconButton("⌨") {
            setTextInputMode(!isTextInputOpen)
        }
        val openAppBtn = makeHeaderIconButton("↗") {
            setTextInputMode(false)
            openMainApp()
        }
        val minimizeBtn = makeHeaderIconButton("—") {
            setTextInputMode(false)
            setExpandedState(false)
            snapToNearestEdge()
        }
        val closeBtn = makeHeaderIconButton("✕") {
            isPinnedInApp = false
            setTextInputMode(false)
            stopSelf()
        }

        headerRow.addView(titleView)
        headerRow.addView(headerBadgeText)
        headerRow.addView(typeToggleBtn)
        headerRow.addView(openAppBtn)
        headerRow.addView(minimizeBtn)
        headerRow.addView(closeBtn)

        attachDragAndTapBehavior(
            dragHandle = headerRow,
            onSingleTap = null,
            onLongPress = null
        )

        // Live status / voice transcript line
        statusBodyText = TextView(this).apply {
            text = getString(R.string.status_idle)
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(8), 0, dp(10))
        }

        // Quick 1-tap shortcut chips row
        val chipScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }
        quickChipsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        chipScroll.addView(quickChipsContainer)
        rebuildQuickChips()

        // Optional expandable text command row (only grabs focus when user opens it)
        textInputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

        overlayEditText = EditText(this).apply {
            hint = if (settingsRepo.settings.value.language == "uz") "Buyruq yoki savol..." else "Command or chat..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#242B3D"))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submitOverlayTextCommand()
                    true
                } else false
            }
        }

        val sendTextBtn = buildPillButton("➤", "#4F46E5") {
            submitOverlayTextCommand()
        }.apply {
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }

        textInputRow.addView(overlayEditText)
        textInputRow.addView(sendTextBtn)

        // Action buttons row: [Voice Mic] [Live] [STOP]
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        micActionBtn = buildPillButton("🎙 Ovoz", "#4F46E5") {
            triggerVoiceFromOverlay()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }

        liveActionBtn = buildPillButton("✨ Live", "#0F766E") {
            triggerLiveFromOverlay()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }

        stopActionBtn = buildPillButton("⏹ " + getString(R.string.btn_emergency_stop), "#DC2626") {
            onEmergencyStop?.invoke()
            orchestrator.stop()
            safetyGuardrail.resolve(false)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f)
        }

        controlsRow.addView(micActionBtn)
        controlsRow.addView(liveActionBtn)
        controlsRow.addView(stopActionBtn)

        // Safety confirmation box
        confirmContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#33F59E0B"))
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), Color.parseColor("#F59E0B"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }

        confirmPromptText = TextView(this).apply {
            setTextColor(Color.parseColor("#FEF3C7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, 0, 0, dp(8))
        }

        val confirmBtnsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val confirmYesBtn = buildPillButton("✓ " + getString(R.string.btn_confirm), "#16A34A") {
            safetyGuardrail.resolve(true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }

        val confirmNoBtn = buildPillButton("✕ " + getString(R.string.btn_cancel), "#475569") {
            safetyGuardrail.resolve(false)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        confirmBtnsRow.addView(confirmYesBtn)
        confirmBtnsRow.addView(confirmNoBtn)
        confirmContainer.addView(confirmPromptText)
        confirmContainer.addView(confirmBtnsRow)

        card.addView(headerRow)
        card.addView(statusBodyText)
        card.addView(chipScroll)
        card.addView(textInputRow)
        card.addView(controlsRow)
        card.addView(confirmContainer)
        return card
    }

    private fun rebuildQuickChips() {
        if (!::quickChipsContainer.isInitialized) return
        quickChipsContainer.removeAllViews()
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"

        // v3.9: 1-tap Read-Only Screen Q&A chip right from any app
        val screenQaChip = TextView(this).apply {
            text = if (isUz) "👁 Ekranga qara" else "👁 Screen Q&A"
            setTextColor(Color.parseColor("#FFFFFF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0D9488"))
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                setTextInputMode(false)
                setExpandedState(false)
                snapToNearestEdge()
                orchestrator.startScreenQa()
            }
        }
        quickChipsContainer.addView(screenQaChip)

        // Top 3 enabled saved macros / workflows (1-tap launch right from floating bubble)
        cachedWorkflows.filter { it.isEnabled }.take(3).forEach { wf ->
            val macroChip = TextView(this).apply {
                text = "⚡ ${wf.name.take(18)}"
                setTextColor(Color.parseColor("#FFFFFF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#4338CA"))
                    cornerRadius = dp(14).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    setTextInputMode(false)
                    setExpandedState(false)
                    snapToNearestEdge()
                    orchestrator.startWorkflow(wf)
                }
            }
            quickChipsContainer.addView(macroChip)
        }

        val items = if (cfg.quickCommands.isNotEmpty()) {
            cfg.quickCommands.take(3)
        } else if (isUz) {
            listOf("Chiroqni yoq", "Wi-Fi sozlamalari", "Telegramni och")
        } else {
            listOf("Turn on flashlight", "Wi-Fi settings", "Open Telegram")
        }

        items.forEach { cmd ->
            val chip = TextView(this).apply {
                text = cmd
                setTextColor(Color.parseColor("#E0E7FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#2A324B"))
                    cornerRadius = dp(14).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = dp(6)
                }
                setOnClickListener {
                    setTextInputMode(false)
                    setExpandedState(false)
                    snapToNearestEdge()
                    orchestrator.startTask(cmd)
                }
            }
            quickChipsContainer.addView(chip)
        }
    }

    private fun submitOverlayTextCommand() {
        val text = overlayEditText.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        overlayEditText.setText("")
        setTextInputMode(false)
        setExpandedState(false)
        snapToNearestEdge()
        orchestrator.startTask(text)
    }

    private fun setTextInputMode(open: Boolean) {
        isTextInputOpen = open
        if (!::textInputRow.isInitialized) return
        textInputRow.visibility = if (open) View.VISIBLE else View.GONE
        val params = windowParams ?: return
        if (open) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            runCatching { rootContainer?.let { windowManager.updateViewLayout(it, params) } }
            overlayEditText.requestFocus()
            runCatching {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(overlayEditText, InputMethodManager.SHOW_IMPLICIT)
            }
        } else {
            runCatching {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(overlayEditText.windowToken, 0)
            }
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            runCatching { rootContainer?.let { windowManager.updateViewLayout(it, params) } }
        }
    }

    private fun makeHeaderIconButton(symbol: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(4), dp(7), dp(4))
            setOnClickListener { onClick() }
        }
    }

    private fun buildPillButton(label: String, bgColor: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgColor))
                cornerRadius = dp(18).toFloat()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun triggerVoiceFromOverlay() {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        if (!voiceManager.hasMicPermission()) {
            statusFlow.value = if (isUz) "Mikrofon ruxsati uchun ilova ochilmoqda..." else "Opening app for mic permission..."
            openMainApp(requestMic = true)
            return
        }
        if (orchestrator.isLiveMode.value) {
            orchestrator.interruptAndListenInLiveMode()
            return
        }
        voiceManager.toggleListening(
            langCode = cfg.language,
            onResult = { spoken ->
                statusFlow.value = "🎙 \"$spoken\""
                setTextInputMode(false)
                setExpandedState(false)
                snapToNearestEdge()
                orchestrator.startTask(spoken)
            },
            onError = { err ->
                statusFlow.value = err
            }
        )
    }

    private fun triggerLiveFromOverlay() {
        val cfg = settingsRepo.settings.value
        val isUz = cfg.language == "uz"
        if (!voiceManager.hasMicPermission()) {
            statusFlow.value = if (isUz) "Mikrofon ruxsati kerak..." else "Mic permission needed..."
            openMainApp(requestMic = true)
            return
        }
        orchestrator.toggleLiveMode()
        if (orchestrator.isLiveMode.value) {
            setTextInputMode(false)
            setExpandedState(false)
            snapToNearestEdge()
        }
    }

    private fun openMainApp(requestMic: Boolean = false) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (requestMic) putExtra(EXTRA_REQUEST_MIC, true)
        }
        runCatching { startActivity(intent) }
    }

    private fun observeAgentAndVoiceState() {
        scope.launch {
            settingsRepo.settings.collect {
                rebuildQuickChips()
            }
        }

        scope.launch {
            savedWorkflowDao.observeAll().collect { workflows ->
                cachedWorkflows = workflows
                rebuildQuickChips()
            }
        }

        scope.launch {
            combine(
                statusFlow,
                orchestrator.isRunning,
                orchestrator.currentStep,
                orchestrator.isLiveMode,
                combine(
                    voiceManager.isListening,
                    voiceManager.isTranscribing,
                    voiceManager.isSpeaking,
                    voiceManager.partialText
                ) { listening, transcribing, speaking, partial ->
                    VoiceSnapshot(listening, transcribing, speaking, partial)
                }
            ) { status, running, step, live, voice ->
                OverlayUiSnapshot(
                    status = status,
                    running = running,
                    step = step,
                    liveMode = live,
                    listening = voice.listening,
                    transcribing = voice.transcribing,
                    speaking = voice.speaking,
                    partial = voice.partial
                )
            }.collect { snap ->
                val cfg = settingsRepo.settings.value
                val isUz = cfg.language == "uz"
                if (!::orbIconText.isInitialized) return@collect

                (liveActionBtn.background as? GradientDrawable)?.setColor(
                    Color.parseColor(if (snap.liveMode) "#059669" else "#0F766E")
                )
                liveActionBtn.text = if (snap.liveMode) {
                    if (isUz) "● Live ON" else "● Live ON"
                } else {
                    "✨ Live"
                }

                when {
                    snap.transcribing -> {
                        orbBackground.colors = intArrayOf(
                            Color.parseColor("#0284C7"),
                            Color.parseColor("#7C3AED")
                        )
                        orbIconText.text = "⋯"
                        orbIconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        headerBadgeText.text = if (isUz) "Matnga..." else "STT..."
                        statusBodyText.text = if (isUz) "AI ovozni matnga aylantirmoqda..." else "Transcribing speech..."
                    }
                    snap.listening -> {
                        orbBackground.colors = intArrayOf(
                            Color.parseColor("#06B6D4"),
                            Color.parseColor("#10B981")
                        )
                        orbIconText.text = if (snap.liveMode) "✨" else "🎙"
                        orbIconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        headerBadgeText.text = if (snap.liveMode) "LIVE" else (if (isUz) "Tinglash" else "Listen")
                        micActionBtn.text = if (isUz) "⏹ Tugatish" else "⏹ Finish"
                        statusBodyText.text = if (snap.partial.isNotBlank()) {
                            "🎙 ${snap.partial}"
                        } else {
                            if (isUz) "🎙 Gapiring, eshityapman..." else "🎙 Speak now..."
                        }
                    }
                    snap.speaking && snap.liveMode -> {
                        orbBackground.colors = intArrayOf(
                            Color.parseColor("#8B5CF6"),
                            Color.parseColor("#EC4899")
                        )
                        orbIconText.text = "🔊"
                        orbIconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                        headerBadgeText.text = "LIVE 🔊"
                        micActionBtn.text = if (isUz) "🎙 Bo'lish" else "🎙 Interrupt"
                        statusBodyText.text = snap.status
                    }
                    snap.running -> {
                        orbBackground.colors = intArrayOf(
                            Color.parseColor("#2563EB"),
                            Color.parseColor("#7C3AED"),
                            Color.parseColor("#EC4899")
                        )
                        val stepText = if (snap.step > 0) "${snap.step}/${cfg.maxSteps}" else "•••"
                        orbIconText.text = stepText
                        orbIconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        headerBadgeText.text = stepText
                        micActionBtn.text = if (isUz) "🎙 Ovoz" else "🎙 Voice"
                        statusBodyText.text = snap.status
                    }
                    snap.liveMode -> {
                        orbBackground.colors = intArrayOf(
                            Color.parseColor("#06B6D4"),
                            Color.parseColor("#4F46E5"),
                            Color.parseColor("#10B981")
                        )
                        orbIconText.text = "✨"
                        orbIconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        headerBadgeText.text = "LIVE"
                        micActionBtn.text = if (isUz) "🎙 Ovoz" else "🎙 Voice"
                        statusBodyText.text = snap.status
                    }
                    else -> {
                        orbBackground.colors = intArrayOf(
                            Color.parseColor("#4F46E5"),
                            Color.parseColor("#7C3AED"),
                            Color.parseColor("#06B6D4")
                        )
                        orbIconText.text = "✦"
                        orbIconText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                        headerBadgeText.text = if (isUz) "Tayyor" else "Ready"
                        micActionBtn.text = if (isUz) "🎙 Ovoz" else "🎙 Voice"
                        val idleHint = if (isUz) {
                            "Tayyor • 🎙 ovoz yoki ✨ Live bosing"
                        } else {
                            "Ready • Tap 🎙 voice or ✨ Live"
                        }
                        statusBodyText.text = if (snap.status == "Idle" || snap.status.isBlank()) idleHint else snap.status
                    }
                }

                stopActionBtn.alpha = if (snap.running || snap.listening || snap.liveMode) 1.0f else 0.65f
                updateNotificationText(statusBodyText.text.toString())

                val isActiveNow = snap.running ||
                    snap.liveMode ||
                    snap.listening ||
                    snap.transcribing ||
                    snap.speaking ||
                    safetyGuardrail.pendingConfirmation.value != null
                if (isActiveNow) {
                    hadActiveTaskSinceStart = true
                    idleAutoHideJob?.cancel()
                    idleAutoHideJob = null
                } else if (cfg.bubbleOnlyDuringTasks && !isPinnedInApp && !isExpanded && hadActiveTaskSinceStart) {
                    scheduleIdleAutoHide()
                }

                updateOverlayVisibility()
            }
        }

        scope.launch {
            voiceManager.audioLevel.collect { level ->
                if (::collapsedOrb.isInitialized && voiceManager.isListening.value) {
                    val scale = 1.0f + (level * 0.16f)
                    collapsedOrb.scaleX = scale
                    collapsedOrb.scaleY = scale
                } else if (::collapsedOrb.isInitialized) {
                    collapsedOrb.scaleX = 1.0f
                    collapsedOrb.scaleY = 1.0f
                }
            }
        }

        scope.launch {
            safetyGuardrail.pendingConfirmation.collect { pending ->
                if (!::confirmContainer.isInitialized) return@collect
                if (pending != null) {
                    idleAutoHideJob?.cancel()
                    val isUz = settingsRepo.settings.value.language == "uz"
                    val prefix = if (isUz) "Tasdiqlaysizmi?" else "Confirm action?"
                    confirmPromptText.text = "$prefix\n${pending.actionDescription}"
                    confirmContainer.visibility = View.VISIBLE
                    setExpandedState(true)
                    updateOverlayVisibility()
                } else {
                    confirmContainer.visibility = View.GONE
                    updateOverlayVisibility()
                }
            }
        }
    }

    private fun scheduleIdleAutoHide() {
        if (idleAutoHideJob?.isActive == true) return
        idleAutoHideJob = scope.launch {
            delay(IDLE_AUTO_HIDE_DELAY_MS)
            if (!currentShouldBeVisible()) {
                stopSelf()
            }
        }
    }

    private fun currentShouldBeVisible(): Boolean {
        val cfg = settingsRepo.settings.value
        return shouldKeepOverlayVisible(
            isAppInForeground = isAppInForeground,
            isPinnedByUser = isPinnedInApp,
            bubbleOnlyDuringTasks = cfg.bubbleOnlyDuringTasks,
            floatingBubbleEnabled = cfg.floatingBubbleEnabled,
            isRunning = orchestrator.isRunning.value,
            isLiveMode = orchestrator.isLiveMode.value,
            isListening = voiceManager.isListening.value,
            isTranscribing = voiceManager.isTranscribing.value,
            isSpeaking = voiceManager.isSpeaking.value,
            hasPendingConfirmation = safetyGuardrail.pendingConfirmation.value != null,
            isExpanded = isExpanded
        )
    }

    private fun setExpandedState(expanded: Boolean) {
        isExpanded = expanded
        if (!::collapsedOrb.isInitialized || !::expandedCard.isInitialized) return
        val params = windowParams ?: return
        val screenWidth = resources.displayMetrics.widthPixels

        if (expanded) {
            idleAutoHideJob?.cancel()
            collapsedOrb.visibility = View.GONE
            expandedCard.visibility = View.VISIBLE
            val cardWidth = dp(308)
            params.x = params.x.coerceIn(dp(10), (screenWidth - cardWidth - dp(10)).coerceAtLeast(dp(10)))
        } else {
            expandedCard.visibility = View.GONE
            collapsedOrb.visibility = View.VISIBLE
        }
        runCatching { rootContainer?.let { windowManager.updateViewLayout(it, params) } }
    }

    private fun updateOverlayVisibility() {
        val root = rootContainer ?: return
        val mustBeVisible = currentShouldBeVisible()
        root.visibility = if (mustBeVisible) View.VISIBLE else View.GONE
    }

    private fun attachDragAndTapBehavior(
        dragHandle: View,
        onSingleTap: (() -> Unit)?,
        onLongPress: (() -> Unit)?
    ) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startRawX = 0f
        var startRawY = 0f
        var initialWindowX = 0
        var initialWindowY = 0
        var isDragging = false
        var longPressTriggered = false

        val longPressRunnable = Runnable {
            if (!isDragging && onLongPress != null) {
                longPressTriggered = true
                onLongPress.invoke()
            }
        }

        dragHandle.setOnTouchListener { v, event ->
            val params = windowParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    edgeSnapAnimator?.cancel()
                    startRawX = event.rawX
                    startRawY = event.rawY
                    initialWindowX = params.x
                    initialWindowY = params.y
                    isDragging = false
                    longPressTriggered = false
                    if (onLongPress != null) {
                        v.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startRawX
                    val dy = event.rawY - startRawY
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                        v.removeCallbacks(longPressRunnable)
                    }
                    if (isDragging) {
                        val metrics = resources.displayMetrics
                        val viewW = (rootContainer?.width ?: dp(58)).coerceAtLeast(dp(58))
                        val viewH = (rootContainer?.height ?: dp(58)).coerceAtLeast(dp(58))
                        params.x = (initialWindowX + dx.toInt()).coerceIn(0, (metrics.widthPixels - viewW).coerceAtLeast(0))
                        params.y = (initialWindowY + dy.toInt()).coerceIn(dp(36), (metrics.heightPixels - viewH - dp(24)).coerceAtLeast(dp(36)))
                        runCatching { rootContainer?.let { windowManager.updateViewLayout(it, params) } }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(longPressRunnable)
                    if (!isDragging && !longPressTriggered && event.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                        onSingleTap?.invoke()
                    } else if (isDragging && !isExpanded) {
                        snapToNearestEdge()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun snapToNearestEdge() {
        val params = windowParams ?: return
        val root = rootContainer ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        val orbWidth = dp(58)
        val margin = dp(12)
        val targetX = if (params.x + orbWidth / 2 < screenWidth / 2) {
            margin
        } else {
            (screenWidth - orbWidth - margin).coerceAtLeast(margin)
        }

        edgeSnapAnimator?.cancel()
        edgeSnapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(root, params) }
            }
            start()
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    override fun onDestroy() {
        super.onDestroy()
        AgentAccessibilityService.onBeforeScreenshotCapture = null
        AgentAccessibilityService.onAfterScreenshotCapture = null
        _isRunningService.value = false
        idleAutoHideJob?.cancel()
        edgeSnapAnimator?.cancel()
        scope.cancel()
        runCatching { rootContainer?.let { windowManager.removeView(it) } }
        rootContainer = null
    }

    private data class VoiceSnapshot(
        val listening: Boolean,
        val transcribing: Boolean,
        val speaking: Boolean,
        val partial: String
    )

    private data class OverlayUiSnapshot(
        val status: String,
        val running: Boolean,
        val step: Int,
        val liveMode: Boolean,
        val listening: Boolean,
        val transcribing: Boolean,
        val speaking: Boolean,
        val partial: String
    )

    companion object {
        private const val CHANNEL_ID = "phone_agent_floating_hud"
        private const val NOTIFICATION_ID = 4201
        private const val IDLE_AUTO_HIDE_DELAY_MS = 2_200L

        const val ACTION_SHOW_BUBBLE = "com.phoneagent.app.action.SHOW_BUBBLE"
        const val ACTION_SHOW_EXPANDED = "com.phoneagent.app.action.SHOW_EXPANDED"
        const val ACTION_PIN_BUBBLE = "com.phoneagent.app.action.PIN_BUBBLE"
        const val ACTION_APP_FOREGROUNDED = "com.phoneagent.app.action.APP_FOREGROUNDED"
        const val ACTION_APP_BACKGROUNDED = "com.phoneagent.app.action.APP_BACKGROUNDED"
        const val ACTION_STOP_AGENT = "com.phoneagent.app.action.STOP_AGENT"
        const val ACTION_DISMISS_OVERLAY = "com.phoneagent.app.action.DISMISS_OVERLAY"
        const val EXTRA_REQUEST_MIC = "extra_request_mic"

        val statusFlow = MutableStateFlow("Idle")
        var onEmergencyStop: (() -> Unit)? = null

        private val _isRunningService = MutableStateFlow(false)
        val isRunningService: StateFlow<Boolean> = _isRunningService

        internal fun shouldKeepOverlayVisible(
            isAppInForeground: Boolean,
            isPinnedByUser: Boolean,
            bubbleOnlyDuringTasks: Boolean,
            floatingBubbleEnabled: Boolean,
            isRunning: Boolean,
            isLiveMode: Boolean,
            isListening: Boolean,
            isTranscribing: Boolean,
            isSpeaking: Boolean,
            hasPendingConfirmation: Boolean,
            isExpanded: Boolean
        ): Boolean {
            val hasActiveSession = isRunning ||
                isLiveMode ||
                isListening ||
                isTranscribing ||
                isSpeaking ||
                hasPendingConfirmation
            if (hasActiveSession) return true
            if (isPinnedByUser || isExpanded) return true
            if (!isAppInForeground && floatingBubbleEnabled && !bubbleOnlyDuringTasks) return true
            return false
        }

        fun sendAction(context: Context, action: String) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, OverlayHudService::class.java).apply {
                this.action = action
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure {
                runCatching { context.startService(intent) }
            }
        }
    }
}

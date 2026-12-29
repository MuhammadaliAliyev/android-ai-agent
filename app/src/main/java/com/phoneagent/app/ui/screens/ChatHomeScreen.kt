package com.phoneagent.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.agent.TraceItem
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.SttEngine
import com.phoneagent.app.data.ThemeMode
import com.phoneagent.app.data.VisionMode
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatHomeScreen(
    vm: MainViewModel,
    onNavigateToTab: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    val isRunning by vm.isRunning.collectAsState()
    val isLiveMode by vm.isLiveMode.collectAsState()
    val isVisionActive by vm.isVisionActive.collectAsState()
    val currentStep by vm.currentStep.collectAsState()
    val statusMessage by vm.statusMessage.collectAsState()
    val trace by vm.trace.collectAsState()
    val conversation by vm.conversation.collectAsState()
    val pendingConfirmation by vm.pendingConfirmation.collectAsState()

    val isListening by vm.voiceManager.isListening.collectAsState()
    val isTranscribing by vm.voiceManager.isTranscribing.collectAsState()
    val partialSpeech by vm.voiceManager.partialText.collectAsState()
    val audioLevel by vm.voiceManager.audioLevel.collectAsState()
    val voiceError by vm.voiceManager.voiceError.collectAsState()
    val isSpeaking by vm.voiceManager.isSpeaking.collectAsState()

    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayServiceActive by OverlayHudService.isRunningService.collectAsState()

    var input by rememberSaveable { mutableStateOf("") }
    var micPermissionDeniedBanner by remember { mutableStateOf(false) }
    var pendingLiveStartAfterPermission by remember { mutableStateOf(false) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showQuickPromptsSheet by remember { mutableStateOf(false) }
    var showQuickTuningSheet by remember { mutableStateOf(false) }
    var copiedMsgId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(copiedMsgId) {
        if (copiedMsgId != null) {
            delay(1600)
            copiedMsgId = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                if (vm.voiceManager.hasMicPermission()) {
                    micPermissionDeniedBanner = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val listState = rememberLazyListState()
    val actionTrace = remember(trace) { trace.filter { it.action != "chat" } }
    val hasActionTrace = actionTrace.isNotEmpty()
    val showScrollToBottom by remember {
        derivedStateOf { listState.canScrollForward && conversation.size > 2 }
    }

    LaunchedEffect(conversation.size, actionTrace.size, isRunning) {
        val totalItems = conversation.size + (if (hasActionTrace || isRunning) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val dispatchGoal: (String) -> Unit = { rawGoal ->
        val clean = rawGoal.trim()
        if (clean.isNotEmpty() && !isRunning) {
            if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context)) {
                OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
            }
            vm.submitGoal(clean)
        }
    }

    val handleRecognizedSpeech: (String) -> Unit = { recognized ->
        if (settings.autoSendVoice) {
            input = ""
            dispatchGoal(recognized)
        } else {
            input = recognized
        }
    }

    val speechFallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val text = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            if (!text.isNullOrBlank()) {
                handleRecognizedSpeech(text)
            }
        }
    }

    val startVoiceCapture: () -> Unit = {
        vm.voiceManager.toggleListening(
            langCode = settings.language,
            onResult = handleRecognizedSpeech,
            onError = {},
            onUseFallbackIntent = { intent ->
                runCatching { speechFallbackLauncher.launch(intent) }
            }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDeniedBanner = false
            vm.voiceManager.clearError()
            if (pendingLiveStartAfterPermission) {
                pendingLiveStartAfterPermission = false
                vm.toggleLiveMode()
            } else {
                startVoiceCapture()
            }
        } else {
            pendingLiveStartAfterPermission = false
            micPermissionDeniedBanner = true
        }
    }

    // Clear chat confirmation dialog
    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(if (isUz) "Suhbatni tozalash" else "Clear Conversation") },
            text = {
                Text(
                    if (isUz) "Barcha yozishmalar tarixini o'chirishni tasdiqlaysizmi?"
                    else "Are you sure you want to clear the conversation history?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.clearConversation()
                        showClearConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(if (isUz) "Tozalash" else "Clear")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirmDialog = false }) {
                    Text(if (isUz) "Bekor qilish" else "Cancel")
                }
            }
        )
    }

    // Safety Guardrail Confirmation Dialog
    pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { vm.resolveConfirmation(false) },
            icon = { Icon(Icons.Default.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = {
                Text(if (isUz) "Xavfsizlik tasdig'i" else "Safety Confirmation")
            },
            text = {
                Text(
                    if (isUz) "Quyidagi muhim amalni bajarishga ruxsat berasizmi?\n\n${pending.actionDescription}"
                    else "Do you approve executing this sensitive action?\n\n${pending.actionDescription}"
                )
            },
            confirmButton = {
                Button(onClick = { vm.resolveConfirmation(true) }) {
                    Text(if (isUz) "Tasdiqlash" else "Confirm")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { vm.resolveConfirmation(false) }) {
                    Text(if (isUz) "Bekor qilish" else "Cancel")
                }
            }
        )
    }

    // Anytime Quick Prompts Bottom Sheet
    if (showQuickPromptsSheet) {
        ModalBottomSheet(onDismissRequest = { showQuickPromptsSheet = false }) {
            QuickPromptsSheetContent(
                isUz = isUz,
                customCommands = settings.quickCommands,
                onSelectPrompt = { prompt ->
                    showQuickPromptsSheet = false
                    dispatchGoal(prompt)
                },
                onAddCustomPrompt = { newCmd -> vm.addQuickCommand(newCmd) },
                onRemoveCustomPrompt = { cmd -> vm.removeQuickCommand(cmd) }
            )
        }
    }

    // In-Chat Quick Tuning Bottom Sheet (Max Steps, Vision Mode, STT, TTS without leaving Chat!)
    if (showQuickTuningSheet) {
        ModalBottomSheet(onDismissRequest = { showQuickTuningSheet = false }) {
            QuickTuningSheetContent(
                settings = settings,
                isUz = isUz,
                onUpdate = { transform -> vm.updateSettings(transform) },
                onOpenFullSettings = {
                    showQuickTuningSheet = false
                    onNavigateToTab(2)
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (isVisionActive) {
                                listOf(Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFF8B5CF6))
                            } else {
                                listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF06B6D4))
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isVisionActive) Icons.Default.RemoveRedEye else Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PhoneAgent AI",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = when {
                    isLiveMode -> if (isUz) "✨ Live ovozli suhbat faol" else "✨ Live voice active"
                    isRunning -> statusMessage
                    else -> if (isUz) "v2.5 • Chat, Live & Vision" else "v2.5 • Chat, Live & Vision"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRunning || isLiveMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 1-tap Theme Switcher (System / Dark / Light)
            IconButton(
                onClick = { vm.cycleThemeMode() },
                modifier = Modifier
                    .size(34.dp)
                    .testTag("theme_toggle_button")
            ) {
                val themeIcon = when (settings.themeMode) {
                    ThemeMode.DARK -> Icons.Default.DarkMode
                    ThemeMode.LIGHT -> Icons.Default.LightMode
                    ThemeMode.SYSTEM -> Icons.Default.Contrast
                }
                Icon(
                    themeIcon,
                    contentDescription = if (isUz) "Mavzuni almashtirish" else "Switch theme",
                    modifier = Modifier.size(19.dp)
                )
            }

            // 1-tap Language pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .clickable { vm.toggleLanguage() }
            ) {
                Text(
                    text = settings.language.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.width(4.dp))

            // Floating Bubble toggle
            FilledTonalIconButton(
                onClick = {
                    if (Settings.canDrawOverlays(context)) {
                        if (overlayServiceActive) {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                        } else {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_PIN_BUBBLE)
                        }
                    } else {
                        onNavigateToTab(1)
                    }
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Default.PictureInPictureAlt,
                    contentDescription = if (isUz) "Suzuvchi tugma" else "Floating Bubble",
                    tint = if (overlayServiceActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (conversation.isNotEmpty() && !isRunning) {
                IconButton(
                    onClick = { showClearConfirmDialog = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = if (isUz) "Tozalash" else "Clear chat",
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Horizontal Quick-Control Strip: AI Mode + Vision Mode + Quick Tuning Sheet trigger
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiMode.entries.forEach { mode ->
                val label = when (mode) {
                    AiMode.LOCAL -> "Local"
                    AiMode.CLOUD_API -> "Cloud"
                    AiMode.HYBRID_AUTO -> "Hybrid"
                }
                FilterChip(
                    selected = settings.aiMode == mode,
                    onClick = { vm.setAiMode(mode) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                )
            }

            // 1-tap Vision Mode quick toggle chip
            val visionLabel = when (settings.visionMode) {
                VisionMode.AUTO_FALLBACK -> if (isUz) "Vision: Avto" else "Vision: Auto"
                VisionMode.ALWAYS -> if (isUz) "Vision: Doim" else "Vision: Always"
                VisionMode.OFF -> if (isUz) "Vision: O'chiq" else "Vision: Off"
            }
            AssistChip(
                onClick = { vm.cycleVisionMode() },
                leadingIcon = {
                    Icon(
                        imageVector = if (settings.visionMode == VisionMode.OFF) Icons.Default.VisibilityOff
                        else Icons.Default.RemoveRedEye,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = if (settings.visionMode == VisionMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary
                    )
                },
                label = { Text(visionLabel, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("vision_mode_chip")
            )

            // 1-tap In-Chat Quick Tuning trigger (Max Steps & Voice without leaving chat!)
            AssistChip(
                onClick = { showQuickTuningSheet = true },
                leadingIcon = {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                },
                label = {
                    Text(
                        if (isUz) "${settings.maxSteps} qadam" else "${settings.maxSteps} steps",
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                modifier = Modifier.testTag("quick_tuning_chip")
            )

            if (settings.redactSensitiveData || settings.protectBankingApps) {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = "Privacy Shield",
                    tint = Color(0xFF16A34A),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onNavigateToTab(2) }
                )
            }
        }

        ReadinessBanner(
            isUz = isUz,
            accessibilityConnected = accessibilityConnected,
            overlayGranted = overlayGranted,
            settings = settings,
            onGoSetup = { onNavigateToTab(1) },
            onGoSettings = { onNavigateToTab(2) }
        )

        Spacer(Modifier.height(6.dp))

        // Main Chat / Categorized Welcome Area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (conversation.isEmpty() && !hasActionTrace && !isRunning) {
                EmptyAssistantWelcome(
                    isUz = isUz,
                    customCommands = settings.quickCommands,
                    currentInput = input,
                    onSelectCommand = { cmd -> dispatchGoal(cmd) },
                    onSaveCurrentAsQuick = {
                        if (input.isNotBlank()) {
                            vm.addQuickCommand(input)
                        }
                    },
                    onRemoveCustomCommand = { vm.removeQuickCommand(it) },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    items(conversation, key = { it.id }) { msg ->
                        ChatMessageBubble(
                            msg = msg,
                            isUz = isUz,
                            isSpeaking = isSpeaking,
                            isCopied = copiedMsgId == msg.id,
                            onCopy = {
                                copyToDeviceClipboard(context, msg.text)
                                copiedMsgId = msg.id
                            },
                            onEditToInput = { input = msg.text },
                            onSpeak = {
                                if (isSpeaking) vm.voiceManager.stopSpeaking()
                                else vm.voiceManager.speak(msg.text, settings.language)
                            },
                            onRetry = { dispatchGoal(msg.text) }
                        )
                    }

                    if (isRunning || hasActionTrace) {
                        item(key = "live_execution_trace") {
                            LiveExecutionTraceCard(
                                isUz = isUz,
                                isRunning = isRunning,
                                isVisionActive = isVisionActive,
                                currentStep = currentStep,
                                maxSteps = settings.maxSteps,
                                statusMessage = statusMessage,
                                trace = actionTrace
                            )
                        }
                    }
                }

                if (showScrollToBottom) {
                    SmallFloatingActionButton(
                        onClick = {
                            scope.launch {
                                val last = (conversation.size - 1).coerceAtLeast(0)
                                listState.animateScrollToItem(last)
                            }
                        },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "Scroll to bottom"
                        )
                    }
                }
            }
        }

        // Active Gemini Live Voice Banner
        if (isLiveMode) {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("live_mode_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isUz) "Gemini Live rejimi faol" else "Live Voice Mode Active",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when {
                                isTranscribing -> if (isUz) "AI matnga aylantirmoqda..." else "Transcribing..."
                                isListening -> if (isUz) "Gapiring, eshityapman..." else "Listening..."
                                isSpeaking -> if (isUz) "Javob o'qilmoqda (bo'lish uchun bosing)" else "Speaking (tap to interrupt)"
                                isRunning -> statusMessage
                                else -> if (isUz) "Suhbat davom etmoqda..." else "Hands-free conversation..."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (isSpeaking) {
                        TextButton(onClick = { vm.interruptAndListenInLiveMode() }) {
                            Text(if (isUz) "Gapirish" else "Speak")
                        }
                    }
                    TextButton(onClick = { vm.stopLiveMode() }) {
                        Text(if (isUz) "Tugatish" else "End", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        if (micPermissionDeniedBanner) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUz) "Mikrofon ruxsati berilmadi. Ilova sozlamalaridan Mikrofonga ruxsat bering."
                        else "Microphone permission denied. Enable Microphone in App Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                    }) {
                        Text(if (isUz) "Ochish" else "Open")
                    }
                }
            }
        } else if (!voiceError.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = voiceError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { vm.voiceManager.clearError() },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (isListening || isTranscribing) {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isTranscribing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                Icons.Default.Mic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                isTranscribing -> if (isUz) "Cloud AI ovozni matnga aylantirmoqda..." else "Cloud AI transcribing audio..."
                                else -> if (isUz) "Tinglanmoqda (${settings.language.uppercase()})... Gapiring"
                                else "Listening (${settings.language.uppercase()})... Speak now"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (isListening) {
                            TextButton(onClick = { vm.voiceManager.stopListening() }) {
                                Text(if (isUz) "Tayyor" else "Done")
                            }
                        }
                        IconButton(
                            onClick = { vm.voiceManager.cancelListening() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        }
                    }
                    if (isListening) {
                        LinearProgressIndicator(
                            progress = { audioLevel.coerceIn(0.08f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                    if (partialSpeech.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "\"$partialSpeech\"",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Ergonomic Bottom Composer Bar with Quick Prompts (`⚡`), Text Input, Mic, Live, and Send/STOP
        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Anytime Quick Prompts / Templates Drawer button
                IconButton(
                    onClick = { showQuickPromptsSheet = true },
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("quick_prompts_button")
                ) {
                    Icon(
                        Icons.Default.Bolt,
                        contentDescription = if (isUz) "Tezkor buyruqlar" else "Quick prompts",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input"),
                    placeholder = {
                        Text(
                            if (isUz) "Suhbat yoki buyruq..."
                            else "Chat or command...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = if (input.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { input = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Clear text", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    maxLines = 3,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (input.isNotBlank() && !isRunning) {
                                val goal = input.trim()
                                input = ""
                                dispatchGoal(goal)
                            }
                        }
                    )
                )

                Spacer(Modifier.width(4.dp))

                FilledIconButton(
                    onClick = {
                        if (vm.voiceManager.hasMicPermission()) {
                            startVoiceCapture()
                        } else {
                            pendingLiveStartAfterPermission = false
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("mic_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = if (isListening) MaterialTheme.colorScheme.onError
                        else MaterialTheme.colorScheme.onSecondaryContainer
                    )
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isUz) "Ovozli buyruq" else "Voice input",
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                FilledIconButton(
                    onClick = {
                        if (vm.voiceManager.hasMicPermission()) {
                            if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context)) {
                                OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
                            }
                            vm.toggleLiveMode()
                        } else {
                            pendingLiveStartAfterPermission = true
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("live_mode_button"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isLiveMode) Color(0xFF059669)
                        else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (isLiveMode) Color.White
                        else MaterialTheme.colorScheme.onTertiaryContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = if (isUz) "Live ovozli suhbat" else "Live voice mode",
                        modifier = Modifier.size(19.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                if (isRunning) {
                    Button(
                        onClick = { vm.stopAgent() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("STOP")
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            val goal = input.trim()
                            if (goal.isNotEmpty()) {
                                input = ""
                                dispatchGoal(goal)
                            }
                        },
                        enabled = input.isNotBlank(),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isUz) "Yuborish" else "Run",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun getCategorizedTemplates(isUz: Boolean): List<Pair<String, List<String>>> {
    return if (isUz) {
        listOf(
            "💬 Suhbat" to listOf(
                "Salom! Bugun samarali ishlash uchun 3 ta maslahat ber",
                "Ingliz tilida kundalik suhbatni mashq qilaylik",
                "Sun'iy intellekt agentlari qanday ishlaydi? Qisqa tushuntir"
            ),
            "📱 Tizim" to listOf(
                "Chiroqni yoq",
                "Wi-Fi sozlamalarini och",
                "Bluetooth sozlamalarini och",
                "Soat 07:30 ga budilnik qo'y",
                "Ovozni balandlat"
            ),
            "👁 Vision & Ilovalar" to listOf(
                "Ekranda nima borligini ko'rib tushuntirib ber",
                "Telegramni och",
                "YouTube'ni ochib tinchlantiruvchi musiqa qidir",
                "Chrome brauzerini och"
            )
        )
    } else {
        listOf(
            "💬 Chat" to listOf(
                "Hello! Give me 3 productivity tips for today",
                "Let's practice conversational English together",
                "Explain briefly how multimodal AI agents work"
            ),
            "📱 System" to listOf(
                "Turn on flashlight",
                "Open Wi-Fi settings",
                "Open Bluetooth settings",
                "Set an alarm for 07:30",
                "Turn volume up"
            ),
            "👁 Vision & Apps" to listOf(
                "Look at the screen and describe what you see",
                "Open Telegram",
                "Open YouTube and search relaxing music",
                "Open Chrome browser"
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyAssistantWelcome(
    isUz: Boolean,
    customCommands: List<String>,
    currentInput: String,
    onSelectCommand: (String) -> Unit,
    onSaveCurrentAsQuick: () -> Unit,
    onRemoveCustomCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val categories = remember(isUz) { getCategorizedTemplates(isUz) }
    var selectedCategory by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        ElevatedCard(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = if (isUz) "Salom! Men PhoneAgent AI v2.5 yordamchisiman ✦"
                    else "Hello! I'm PhoneAgent AI v2.5 ✦",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isUz) {
                        "Oddiy chat sifatida suhbatlashing, ✨ Live rejimda ovozli gaplashing yoki telefonni boshqarishni topshiring. Endi 👁 Vision orqali ekranni ko'rib tushuna olaman!"
                    } else {
                        "Chat naturally, talk hands-free with ✨ Live voice, or let me operate apps for you. With 👁 Vision (Set-of-Mark), I can now visually see and understand complex screens!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Category selector tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEachIndexed { idx, (title, _) ->
                FilterChip(
                    selected = selectedCategory == idx,
                    onClick = { selectedCategory = idx },
                    label = { Text(title) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        val activeItems = categories.getOrNull(selectedCategory)?.second.orEmpty()
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            activeItems.forEach { cmd ->
                AssistChip(
                    onClick = { onSelectCommand(cmd) },
                    label = { Text(cmd) }
                )
            }
        }

        if (customCommands.isNotEmpty() || currentInput.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isUz) "⭐ Saqlangan buyruqlarim:" else "⭐ Saved shortcuts:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (currentInput.isNotBlank()) {
                    TextButton(onClick = onSaveCurrentAsQuick) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isUz) "Saqlash" else "Pin current")
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                customCommands.forEach { saved ->
                    InputChip(
                        selected = false,
                        onClick = { onSelectCommand(saved) },
                        label = { Text(saved) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveCustomCommand(saved) }
                            )
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickPromptsSheetContent(
    isUz: Boolean,
    customCommands: List<String>,
    onSelectPrompt: (String) -> Unit,
    onAddCustomPrompt: (String) -> Unit,
    onRemoveCustomPrompt: (String) -> Unit
) {
    val categories = remember(isUz) { getCategorizedTemplates(isUz) }
    var newShortcut by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isUz) "⚡ Tezkor buyruqlar va shablonlar" else "⚡ Quick Prompts & Shortcuts",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newShortcut,
                onValueChange = { newShortcut = it },
                placeholder = {
                    Text(if (isUz) "Yangi tezkor buyruq qo'shish..." else "Save a custom shortcut...")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    if (newShortcut.isNotBlank()) {
                        onAddCustomPrompt(newShortcut)
                        newShortcut = ""
                    }
                }
            ) {
                Text(if (isUz) "Saqlash" else "Save")
            }
        }

        if (customCommands.isNotEmpty()) {
            Text(
                text = if (isUz) "⭐ Saqlanganlar" else "⭐ Saved Shortcuts",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                customCommands.forEach { cmd ->
                    InputChip(
                        selected = false,
                        onClick = { onSelectPrompt(cmd) },
                        label = { Text(cmd) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove",
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { onRemoveCustomPrompt(cmd) }
                            )
                        }
                    )
                }
            }
        }

        categories.forEach { (catTitle, items) ->
            Text(
                text = catTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items.forEach { item ->
                    AssistChip(
                        onClick = { onSelectPrompt(item) },
                        label = { Text(item) }
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun QuickTuningSheetContent(
    settings: AgentSettings,
    isUz: Boolean,
    onUpdate: ((AgentSettings) -> AgentSettings) -> Unit,
    onOpenFullSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isUz) "Tezkor sozlash" else "Quick Tuning",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenFullSettings) {
                Text(if (isUz) "Barcha sozlamalar →" else "All Settings →")
            }
        }

        Text(
            text = if (isUz) "👁 Vision (Ekran ko'rish) rejimi:" else "👁 Vision Screen Mode:",
            style = MaterialTheme.typography.labelLarge
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VisionMode.entries.forEach { mode ->
                val label = when (mode) {
                    VisionMode.OFF -> if (isUz) "O'chiq" else "Off"
                    VisionMode.AUTO_FALLBACK -> if (isUz) "Aqlli Avto" else "Smart Auto"
                    VisionMode.ALWAYS -> if (isUz) "Har doim" else "Always"
                }
                FilterChip(
                    selected = settings.visionMode == mode,
                    onClick = { onUpdate { it.copy(visionMode = mode) } },
                    label = { Text(label) }
                )
            }
        }

        HorizontalDivider()

        Text(
            text = if (isUz) "Maksimal qadamlar (Max Steps): ${settings.maxSteps}"
            else "Max Steps: ${settings.maxSteps}",
            style = MaterialTheme.typography.labelLarge
        )
        Slider(
            value = settings.maxSteps.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(maxSteps = v.roundToInt()) } },
            valueRange = 3f..50f
        )

        SettingSwitchRow(
            title = if (isUz) "Cloud AI Audio STT (Aniq o'zbekcha)" else "Cloud AI Audio STT",
            subtitle = if (isUz) "Gemini Audio yoki Whisper orqali aniq ovoz tanish"
            else "High-accuracy speech recognition via Gemini Audio / Whisper",
            checked = settings.sttEngine == SttEngine.CLOUD_AI_AUDIO,
            onCheckedChange = { enabled ->
                onUpdate {
                    it.copy(sttEngine = if (enabled) SttEngine.CLOUD_AI_AUDIO else SttEngine.ANDROID_NATIVE)
                }
            }
        )

        SettingSwitchRow(
            title = if (isUz) "Ovozli javob (TTS)" else "Voice Reply (TTS)",
            subtitle = if (isUz) "Javoblarni ovoz chiqarib o'qish" else "Read assistant replies aloud",
            checked = settings.voiceOutputEnabled,
            onCheckedChange = { checked -> onUpdate { it.copy(voiceOutputEnabled = checked) } }
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ChatMessageBubble(
    msg: ChatMessage,
    isUz: Boolean,
    isSpeaking: Boolean,
    isCopied: Boolean,
    onCopy: () -> Unit,
    onEditToInput: () -> Unit,
    onSpeak: () -> Unit,
    onRetry: () -> Unit
) {
    val align = if (msg.isUser) Alignment.End else Alignment.Start
    val bgColor = when {
        msg.isUser -> MaterialTheme.colorScheme.primary
        msg.isError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        msg.isUser -> MaterialTheme.colorScheme.onPrimary
        msg.isError -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (msg.isUser) 18.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 332.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = msg.text,
                    color = textColor,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = timeFormatter.format(Date(msg.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.65f)
                    )
                    if (!msg.isUser && msg.stepsExecuted > 0) {
                        Text(
                            text = if (isUz) "• ${msg.stepsExecuted} qadam" else "• ${msg.stepsExecuted} steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.75f)
                        )
                    }
                    Spacer(Modifier.weight(1f))

                    // Copy action on every message
                    IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy",
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (!msg.isUser) {
                        IconButton(onClick = onSpeak, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Stop TTS" else "Speak",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = onEditToInput, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = if (isUz) "Tahrirlash" else "Edit",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        IconButton(onClick = onRetry, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = if (isUz) "Qayta" else "Re-run",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveExecutionTraceCard(
    isUz: Boolean,
    isRunning: Boolean,
    isVisionActive: Boolean,
    currentStep: Int,
    maxSteps: Int,
    statusMessage: String,
    trace: List<TraceItem>
) {
    var expanded by remember { mutableStateOf(true) }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { expanded = !expanded }
            ) {
                if (isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (isRunning) statusMessage
                    else if (isUz) "Bajarilgan qadamlar (${trace.size}/$maxSteps)"
                    else "Execution Trace (${trace.size}/$maxSteps)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isVisionActive || trace.any { it.usedVision }) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.RemoveRedEye,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Vision",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
            if (isRunning && maxSteps > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (currentStep.toFloat() / maxSteps.toFloat()).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            if (expanded && trace.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                trace.takeLast(6).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        StatusPill(status = item.status)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            val visionTag = if (item.usedVision) " • 👁 Vision" else ""
                            Text(
                                text = "#${item.step} • ${item.action}$visionTag",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (item.thought.isNotBlank()) {
                                Text(
                                    text = item.thought,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyToDeviceClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("PhoneAgent AI", text))
    }
}

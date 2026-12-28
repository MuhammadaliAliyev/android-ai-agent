package com.phoneagent.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.agent.TraceItem
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatHomeScreen(
    vm: MainViewModel,
    onNavigateToTab: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    val isRunning by vm.isRunning.collectAsState()
    val currentStep by vm.currentStep.collectAsState()
    val statusMessage by vm.statusMessage.collectAsState()
    val trace by vm.trace.collectAsState()
    val conversation by vm.conversation.collectAsState()
    val pendingConfirmation by vm.pendingConfirmation.collectAsState()

    val isListening by vm.voiceManager.isListening.collectAsState()
    val partialSpeech by vm.voiceManager.partialText.collectAsState()
    val audioLevel by vm.voiceManager.audioLevel.collectAsState()
    val voiceError by vm.voiceManager.voiceError.collectAsState()
    val isSpeaking by vm.voiceManager.isSpeaking.collectAsState()

    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayServiceActive by OverlayHudService.isRunningService.collectAsState()

    var input by rememberSaveable { mutableStateOf("") }
    var micPermissionDeniedBanner by remember { mutableStateOf(false) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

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
    LaunchedEffect(conversation.size, trace.size, isRunning) {
        val totalItems = conversation.size + (if (trace.isNotEmpty() || isRunning) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val handleRecognizedSpeech: (String) -> Unit = { recognized ->
        if (settings.autoSendVoice) {
            input = ""
            if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context)) {
                OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
            }
            vm.submitGoal(recognized)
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
            startVoiceCapture()
        } else {
            micPermissionDeniedBanner = true
        }
    }

    // In-app confirmation dialog so SafetyGuardrail never deadlocks even if overlay is off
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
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
                            listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF06B6D4))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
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
                val subtitle = if (isRunning) {
                    statusMessage
                } else {
                    if (isUz) "Tayyor • Maks ${settings.maxSteps} qadam"
                    else "Ready • Max ${settings.maxSteps} steps"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Language quick switch (UZ / EN)
            AssistChip(
                onClick = { vm.toggleLanguage() },
                label = { Text(settings.language.uppercase(), fontWeight = FontWeight.SemiBold) },
                leadingIcon = {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )

            Spacer(Modifier.width(4.dp))

            // Gemini-style Floating Bubble toggle / launch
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
                }
            ) {
                Icon(
                    Icons.Default.PictureInPictureAlt,
                    contentDescription = if (isUz) "Suzuvchi tugma" else "Floating Bubble",
                    tint = if (overlayServiceActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (conversation.isNotEmpty() && !isRunning) {
                IconButton(onClick = { vm.clearConversation() }) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = if (isUz) "Tozalash" else "Clear chat"
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // AI Mode selector + Max Steps pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiMode.entries.forEach { mode ->
                val label = when (mode) {
                    AiMode.LOCAL -> "Local SLM"
                    AiMode.CLOUD_API -> "Cloud API"
                    AiMode.HYBRID_AUTO -> "Hybrid"
                }
                FilterChip(
                    selected = settings.aiMode == mode,
                    onClick = { vm.setAiMode(mode) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.clickable { onNavigateToTab(2) }
            ) {
                Text(
                    text = "${settings.maxSteps} step",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }

        // Smart Readiness Warning Banner
        ReadinessBanner(
            isUz = isUz,
            accessibilityConnected = accessibilityConnected,
            overlayGranted = overlayGranted,
            settings = settings,
            onGoSetup = { onNavigateToTab(1) },
            onGoSettings = { onNavigateToTab(2) }
        )

        Spacer(Modifier.height(6.dp))

        // Main Content Area: Empty State Templates OR Conversation + Live Trace
        if (conversation.isEmpty() && trace.isEmpty() && !isRunning) {
            EmptyAssistantWelcome(
                isUz = isUz,
                customCommands = settings.quickCommands,
                currentInput = input,
                onSelectCommand = { cmd ->
                    if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context)) {
                        OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
                    }
                    vm.submitGoal(cmd)
                },
                onSaveCurrentAsQuick = {
                    if (input.isNotBlank()) {
                        vm.addQuickCommand(input)
                    }
                },
                onRemoveCustomCommand = { vm.removeQuickCommand(it) },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                items(conversation, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        msg = msg,
                        isUz = isUz,
                        isSpeaking = isSpeaking,
                        onSpeak = {
                            if (isSpeaking) vm.voiceManager.stopSpeaking()
                            else vm.voiceManager.speak(msg.text, settings.language)
                        },
                        onRetry = { vm.submitGoal(msg.text) }
                    )
                }

                if (isRunning || trace.isNotEmpty()) {
                    item(key = "live_execution_trace") {
                        LiveExecutionTraceCard(
                            isUz = isUz,
                            isRunning = isRunning,
                            currentStep = currentStep,
                            maxSteps = settings.maxSteps,
                            statusMessage = statusMessage,
                            trace = trace
                        )
                    }
                }
            }
        }

        // Microphone permission or voice error feedback banner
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

        // Live Voice Listening Card (shown while user is speaking into microphone!)
        if (isListening) {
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
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isUz) "Tinglanmoqda (${settings.language.uppercase()})... Gapiring"
                            else "Listening (${settings.language.uppercase()})... Speak now",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { vm.voiceManager.stopListening() }) {
                            Text(if (isUz) "Tayyor" else "Done")
                        }
                        IconButton(
                            onClick = { vm.voiceManager.cancelListening() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", modifier = Modifier.size(18.dp))
                        }
                    }
                    LinearProgressIndicator(
                        progress = { audioLevel.coerceIn(0.08f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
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

        // Bottom Gemini-style Composer Bar
        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input"),
                    placeholder = {
                        Text(
                            if (isUz) "Buyruq yozing yoki 🎙 bosing..."
                            else "Type command or tap 🎙...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    maxLines = 3,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (input.isNotBlank() && !isRunning) {
                                val goal = input.trim()
                                input = ""
                                if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context)) {
                                    OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
                                }
                                vm.submitGoal(goal)
                            }
                        }
                    )
                )

                Spacer(Modifier.width(6.dp))

                // Microphone Button (with automatic runtime permission check!)
                FilledIconButton(
                    onClick = {
                        if (vm.voiceManager.hasMicPermission()) {
                            startVoiceCapture()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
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
                        contentDescription = if (isUz) "Ovozli buyruq" else "Voice input"
                    )
                }

                Spacer(Modifier.width(6.dp))

                // Run / STOP Action Button
                if (isRunning) {
                    Button(
                        onClick = { vm.stopAgent() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.testTag("stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isUz) "STOP" else "STOP")
                    }
                } else {
                    FilledIconButton(
                        onClick = {
                            val goal = input.trim()
                            if (goal.isNotEmpty()) {
                                input = ""
                                if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context)) {
                                    OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
                                }
                                vm.submitGoal(goal)
                            }
                        },
                        enabled = input.isNotBlank(),
                        modifier = Modifier
                            .size(46.dp)
                            .testTag("send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isUz) "Yuborish" else "Run"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessBanner(
    isUz: Boolean,
    accessibilityConnected: Boolean,
    overlayGranted: Boolean,
    settings: AgentSettings,
    onGoSetup: () -> Unit,
    onGoSettings: () -> Unit
) {
    val missingApiKey = (settings.aiMode == AiMode.CLOUD_API || settings.aiMode == AiMode.HYBRID_AUTO) &&
        settings.apiKey.isBlank()
    val missingLocalModel = settings.aiMode == AiMode.LOCAL && settings.localModelPath.isBlank()

    when {
        !accessibilityConnected -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Telefonni boshqarish uchun Maxsus imkoniyatlar (Accessibility) xizmatini yoqing."
                        else "Enable Accessibility Service so PhoneAgent can control the screen.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSetup) {
                        Text(if (isUz) "Yoqish" else "Enable")
                    }
                }
            }
        }
        missingApiKey -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Cloud AI ishlashi uchun API kalitni (Gemini / OpenRouter) kiriting."
                        else "Enter your Cloud API key (Gemini / OpenRouter) in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSettings) {
                        Text(if (isUz) "Kiritish" else "Set Key")
                    }
                }
            }
        }
        missingLocalModel -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Local SLM rejimi uchun .task yoki .bin model faylini tanlang."
                        else "Select a .task or .bin local model file in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSettings) {
                        Text(if (isUz) "Tanlash" else "Select")
                    }
                }
            }
        }
        !overlayGranted && settings.floatingBubbleEnabled -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Fonda yumaloq suzuvchi tugma chiqishi uchun Ustida ko'rsatish ruxsatini bering."
                        else "Grant Overlay permission for the Gemini-style floating background bubble.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onGoSetup) {
                        Text(if (isUz) "Ruxsat" else "Grant")
                    }
                }
            }
        }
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
    val templates = if (isUz) {
        listOf(
            "Chiroqni yoq",
            "Wi-Fi sozlamalarini och",
            "Telegramni och",
            "YouTube'ni ochib musiqa qidir",
            "Soat 07:30 ga budilnik qo'y",
            "Bluetooth sozlamalarini och"
        )
    } else {
        listOf(
            "Turn on flashlight",
            "Open Wi-Fi settings",
            "Open Telegram",
            "Open YouTube and search relaxing music",
            "Set an alarm for 07:30",
            "Open Bluetooth settings"
        )
    }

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
            Column(Modifier.padding(18.dp)) {
                Text(
                    text = if (isUz) "Salom! Men PhoneAgent AI yordamchisiman ✦"
                    else "Hello! I'm PhoneAgent AI ✦",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isUz) {
                        "Matn yoki 🎙 ovoz orqali buyruq bering. Ilovadan chiqsangiz ham ekranning bir burchagida yumaloq suzuvchi tugma bo'lib fonda ishlayveraman!"
                    } else {
                        "Give commands by text or 🎙 voice. Even when you leave the app, I stay active as a round floating bubble in the corner of your screen!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = if (isUz) "Tezkor buyruqlar:" else "Quick commands:",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            templates.forEach { cmd ->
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
                    text = if (isUz) "Saqlangan buyruqlarim:" else "Saved shortcuts:",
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

@Composable
private fun ChatMessageBubble(
    msg: ChatMessage,
    isUz: Boolean,
    isSpeaking: Boolean,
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
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(
                    text = msg.text,
                    color = textColor,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!msg.isUser) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (msg.stepsExecuted > 0) {
                            Text(
                                text = if (isUz) "${msg.stepsExecuted} qadam" else "${msg.stepsExecuted} steps",
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.75f)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onSpeak, modifier = Modifier.size(26.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Stop TTS" else "Speak",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isUz) "Qayta" else "Re-run",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.clickable { onRetry() }
                        )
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
    currentStep: Int,
    maxSteps: Int,
    statusMessage: String,
    trace: List<TraceItem>
) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
            if (trace.isNotEmpty()) {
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
                            Text(
                                text = "#${item.step} • ${item.action}",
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

@Composable
private fun StatusPill(status: String) {
    val bg = when (status.uppercase()) {
        "OK" -> Color(0xFF16A34A)
        "FAILED" -> Color(0xFFDC2626)
        "CANCELLED" -> Color(0xFFD97706)
        else -> Color(0xFF4F46E5)
    }
    Surface(
        color = bg.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = status,
            color = bg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun PermissionsWizardScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayServiceActive by OverlayHudService.isRunningService.collectAsState()
    val isListening by vm.voiceManager.isListening.collectAsState()
    val partialSpeech by vm.voiceManager.partialText.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    var micTestResult by remember { mutableStateOf("") }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val micGranted = remember(refreshTick) { vm.voiceManager.hasMicPermission() }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    val batteryIgnored = remember(refreshTick) {
        powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }
    val notifGranted = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshTick++
    }

    val completedCount = listOf(accessibilityConnected, overlayGranted, micGranted, batteryIgnored).count { it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isUz) "Ruxsatlar va Sozlash" else "Permissions & Setup",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    text = if (isUz) "Tayyorgarlik holati: $completedCount / 4"
                    else "Readiness status: $completedCount / 4",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { completedCount / 4f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        // 1. Accessibility
        PermissionStepCard(
            title = if (isUz) "1. Maxsus imkoniyatlar (Accessibility)" else "1. Accessibility Service",
            description = if (isUz) "Ekrandagi tugmalarni ko'rish va avtomatik bosish uchun 'PhoneAgent Boshqaruv Tizimi'ni yoqing."
            else "Allows PhoneAgent to read UI elements and perform taps/gestures across apps.",
            isGranted = accessibilityConnected
        ) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }) {
                Text(if (isUz) "Maxsus imkoniyatlarni ochish" else "Open Accessibility Settings")
            }
        }

        // 2. Floating Bubble Overlay (Gemini-style)
        PermissionStepCard(
            title = if (isUz) "2. Yumaloq suzuvchi tugma (Overlay)" else "2. Floating Round Bubble (Overlay)",
            description = if (isUz) "Ilovadan chiqqaningizda ham Gemini kabi burchakda yumaloq suzuvchi yordamchi ko'rinib turadi."
            else "Keeps a Gemini-style draggable round assistant bubble in the corner when you leave the app.",
            isGranted = overlayGranted
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!overlayGranted) {
                    Button(onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    }) {
                        Text(if (isUz) "Ruxsat berish" else "Grant Overlay")
                    }
                } else {
                    Button(onClick = {
                        OverlayHudService.sendAction(context, OverlayHudService.ACTION_PIN_BUBBLE)
                    }) {
                        Text(if (isUz) "Yumaloq tugmani ko'rsatish" else "Show Round Bubble")
                    }
                    if (overlayServiceActive) {
                        OutlinedButton(onClick = {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                        }) {
                            Text(if (isUz) "Yashirish" else "Hide")
                        }
                    }
                }
            }
        }

        // 3. Microphone & Speech Test
        PermissionStepCard(
            title = if (isUz) "3. Mikrofon va Ovozli boshqaruv" else "3. Microphone & Voice Control",
            description = if (isUz) "O'zbek va ingliz tillarida ovozli buyruq berish uchun mikrofon ruxsatini yoqing."
            else "Required for Uzbek & English voice commands both inside the app and from the floating bubble.",
            isGranted = micGranted
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!micGranted) {
                    Button(onClick = {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }) {
                        Text(if (isUz) "Mikrofonga ruxsat berish" else "Grant Microphone")
                    }
                } else {
                    FilledTonalButton(onClick = {
                        vm.voiceManager.toggleListening(
                            langCode = settings.language,
                            onResult = { spoken ->
                                micTestResult = if (isUz) "✓ Eshitildi: \"$spoken\"" else "✓ Heard: \"$spoken\""
                            },
                            onError = { err ->
                                micTestResult = "✕ $err"
                            }
                        )
                    }) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isListening) (if (isUz) "Tinglanmoqda... (To'xtatish)" else "Listening... (Stop)")
                            else (if (isUz) "Mikrofonni sinash" else "Test Microphone")
                        )
                    }
                }
            }
            if (isListening && partialSpeech.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text("🎙 $partialSpeech", style = MaterialTheme.typography.bodySmall)
            } else if (micTestResult.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(micTestResult, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
            }
        }

        // 4. Background Execution & Battery Optimization + Notifications
        PermissionStepCard(
            title = if (isUz) "4. Fonda uzluksiz ishlash (Batareya)" else "4. Background Reliability & Battery",
            description = if (isUz) "Ilovadan chiqqanda tizim PhoneAgent'ni to'xtatib qo'ymasligi uchun batareya cheklovini o'chiring."
            else "Prevents Android from killing PhoneAgent while it executes multi-step tasks in the background.",
            isGranted = batteryIgnored && notifGranted
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!batteryIgnored) {
                    Button(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }.onFailure {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }) {
                        Text(if (isUz) "Fonda ishlashga ruxsat" else "Allow Unrestricted Battery")
                    }
                }
                if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    OutlinedButton(onClick = {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) {
                        Text(if (isUz) "Bildirishnoma" else "Notifications")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    title: String,
    description: String,
    isGranted: Boolean,
    actions: @Composable () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = if (isGranted) Color(0xFF16A34A) else Color(0xFFD97706)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            actions()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    val isTestingApi by vm.isTestingApi.collectAsState()
    val apiTestStatus by vm.apiTestStatus.collectAsState()
    val isLocalLoaded by vm.isLocalModelLoaded.collectAsState()
    val localTokPerSec by vm.localTokensPerSec.collectAsState()

    var showApiKey by remember { mutableStateOf(false) }
    var isImportingModel by remember { mutableStateOf(false) }
    var modelImportFeedback by remember { mutableStateOf<String?>(null) }

    val (usedRamMb, totalRamMb) = remember(isLocalLoaded) { vm.getMemorySummaryMb() }

    // Scoped-storage safe local model file picker (.task / .bin / .litertlm)
    val modelFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isImportingModel = true
                modelImportFeedback = null
                val importedPath = importModelUriToLocalStorage(context, uri)
                isImportingModel = false
                if (importedPath != null) {
                    vm.updateSettings { it.copy(localModelPath = importedPath) }
                    modelImportFeedback = if (isUz) "✓ Model ulandi: $importedPath"
                    else "✓ Model ready: $importedPath"
                } else {
                    modelImportFeedback = if (isUz) "✕ Faylni o'qib bo'lmadi"
                    else "✕ Could not import selected file"
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (isUz) "Sozlamalar va AI Boshqaruvi" else "Settings & AI Controls",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // SECTION 1: AGENT EXECUTION CONTROLS (MAX STEPS, DELAY, LOOP, SAFETY)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "Agent Boshqaruvi (Max Steps va Tezlik)" else "Agent Execution (Max Steps & Timing)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Max Steps Slider + Stepper Buttons + Presets
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isUz) "Maksimal qadamlar (Max Steps):" else "Max Steps per task:",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = { vm.updateSettings { it.copy(maxSteps = (it.maxSteps - 1).coerceAtLeast(3)) } },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("max_steps_minus")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${settings.maxSteps}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .testTag("max_steps_value")
                    )
                    FilledTonalIconButton(
                        onClick = { vm.updateSettings { it.copy(maxSteps = (it.maxSteps + 1).coerceAtMost(50)) } },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("max_steps_plus")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                    }
                }

                Slider(
                    value = settings.maxSteps.toFloat(),
                    onValueChange = { v ->
                        vm.updateSettings { it.copy(maxSteps = v.roundToInt()) }
                    },
                    valueRange = 3f..50f,
                    modifier = Modifier.testTag("max_steps_slider")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8, 15, 25, 40, 50).forEach { preset ->
                        FilterChip(
                            selected = settings.maxSteps == preset,
                            onClick = { vm.updateSettings { it.copy(maxSteps = preset) } },
                            label = { Text("$preset") }
                        )
                    }
                }

                HorizontalDivider()

                // Step Delay ms
                Text(
                    text = if (isUz) "Qadamlar orasidagi kutish: ${settings.stepDelayMs} ms"
                    else "Delay between steps: ${settings.stepDelayMs} ms",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.stepDelayMs.toFloat(),
                    onValueChange = { v ->
                        val rounded = ((v / 100f).roundToInt() * 100).coerceIn(300, 3000)
                        vm.updateSettings { it.copy(stepDelayMs = rounded) }
                    },
                    valueRange = 300f..3000f
                )

                // Loop detection threshold
                Text(
                    text = if (isUz) "Qotib qolishni aniqlash: ${settings.loopThreshold} ta bir xil ekran"
                    else "Stuck loop threshold: ${settings.loopThreshold} identical screens",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.loopThreshold.toFloat(),
                    onValueChange = { v ->
                        vm.updateSettings { it.copy(loopThreshold = v.roundToInt()) }
                    },
                    valueRange = 2f..6f,
                    steps = 3
                )

                // Safety Confirmation toggle
                SettingSwitchRow(
                    title = if (isUz) "Xavfsizlik tasdig'i (Safety Guardrail)" else "Safety Confirmation Guardrail",
                    subtitle = if (isUz) "To'lov, o'chirish va yakuniy xabar yuborishdan oldin tasdiq so'rash"
                    else "Ask Confirm / Cancel before payments, deletions, or sending messages",
                    checked = settings.safetyConfirmEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(safetyConfirmEnabled = checked) }
                    }
                )
            }
        }

        // SECTION 2: BACKGROUND FLOATING BUBBLE & VOICE SETTINGS
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "Fonda ishlash, Til va Ovoz" else "Background Bubble, Language & Voice",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.language == "uz",
                        onClick = { vm.updateSettings { it.copy(language = "uz") } },
                        label = { Text("O'zbekcha (UZ)") }
                    )
                    FilterChip(
                        selected = settings.language == "en",
                        onClick = { vm.updateSettings { it.copy(language = "en") } },
                        label = { Text("English (EN)") }
                    )
                }

                SettingSwitchRow(
                    title = if (isUz) "Yumaloq suzuvchi yordamchi (Gemini uslubida)" else "Floating Round Bubble in Background",
                    subtitle = if (isUz) "Ilovadan chiqqaningizda ekranning burchagida yumaloq tugma qoladi"
                    else "Automatically show a round corner bubble when leaving the app",
                    checked = settings.floatingBubbleEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(floatingBubbleEnabled = checked) }
                        if (!checked) {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                        }
                    }
                )

                if (Settings.canDrawOverlays(context)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_PIN_BUBBLE)
                        }) {
                            Text(if (isUz) "Tugmani hozir ko'rsatish" else "Show Bubble Now")
                        }
                        OutlinedButton(onClick = {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                        }) {
                            Text(if (isUz) "Yashirish" else "Hide Bubble")
                        }
                    }
                }

                HorizontalDivider()

                SettingSwitchRow(
                    title = if (isUz) "Ovozli buyruqni darhol bajarish" else "Auto-Run Voice Commands",
                    subtitle = if (isUz) "Mikrofonga gapirib bo'lishingiz bilan buyruq avtomatik boshlanadi"
                    else "Immediately execute spoken commands without extra tap",
                    checked = settings.autoSendVoice,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(autoSendVoice = checked) }
                    }
                )

                SettingSwitchRow(
                    title = if (isUz) "Natijani ovoz chiqarib o'qish (TTS)" else "Speak Final Result (TTS)",
                    subtitle = if (isUz) "Vazifa yakunlanganda ovozli xabar berish"
                    else "Read out assistant responses aloud when completed",
                    checked = settings.voiceOutputEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(voiceOutputEnabled = checked) }
                    }
                )
            }
        }

        // SECTION 3: CLOUD AI API SETTINGS
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "Cloud AI Model va API" else "Cloud AI Model & API",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CloudProviderType.entries.forEach { provider ->
                        val label = when (provider) {
                            CloudProviderType.GEMINI -> "Google Gemini"
                            CloudProviderType.OPENAI_COMPATIBLE -> "OpenAI / OpenRouter"
                        }
                        FilterChip(
                            selected = settings.cloudProvider == provider,
                            onClick = {
                                vm.clearApiTestStatus()
                                vm.updateSettings { cfg ->
                                    val defaultModel = if (provider == CloudProviderType.GEMINI &&
                                        !cfg.cloudModelName.startsWith("gemini")
                                    ) "gemini-2.5-flash" else cfg.cloudModelName
                                    cfg.copy(cloudProvider = provider, cloudModelName = defaultModel)
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.apiKey,
                    onValueChange = { newKey ->
                        vm.clearApiTestStatus()
                        vm.updateSettings { it.copy(apiKey = newKey.trim()) }
                    },
                    label = { Text("API Key") },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle API key visibility"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input")
                )

                if (settings.cloudProvider == CloudProviderType.OPENAI_COMPATIBLE) {
                    OutlinedTextField(
                        value = settings.baseUrl,
                        onValueChange = { url ->
                            vm.updateSettings { it.copy(baseUrl = url.trim()) }
                        },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val endpointPresets = listOf(
                            "OpenRouter" to "https://openrouter.ai/api/v1",
                            "Groq" to "https://api.groq.com/openai/v1",
                            "OpenAI" to "https://api.openai.com/v1",
                            "DeepSeek" to "https://api.deepseek.com/v1"
                        )
                        endpointPresets.forEach { (name, url) ->
                            AssistChip(
                                onClick = { vm.updateSettings { it.copy(baseUrl = url) } },
                                label = { Text(name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = settings.cloudModelName,
                    onValueChange = { model ->
                        vm.updateSettings { it.copy(cloudModelName = model.trim()) }
                    },
                    label = { Text(if (isUz) "Model nomi" else "Cloud Model Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val modelPresets = if (settings.cloudProvider == CloudProviderType.GEMINI) {
                    listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
                } else {
                    listOf(
                        "google/gemini-2.5-flash",
                        "openai/gpt-4o-mini",
                        "llama-3.3-70b-versatile",
                        "deepseek-chat"
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    modelPresets.forEach { preset ->
                        FilterChip(
                            selected = settings.cloudModelName == preset,
                            onClick = { vm.updateSettings { it.copy(cloudModelName = preset) } },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Temperature slider
                val tempFormatted = String.format(Locale.US, "%.2f", settings.temperature)
                Text(
                    text = "AI Temperature: $tempFormatted",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.temperature,
                    onValueChange = { v ->
                        val rounded = (v * 20f).roundToInt() / 20f
                        vm.updateSettings { it.copy(temperature = rounded) }
                    },
                    valueRange = 0.0f..1.0f
                )

                Button(
                    onClick = { vm.testCloudApiConnection() },
                    enabled = !isTestingApi,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isTestingApi) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isUz) "API ulanishni tekshirish" else "Test API Connection")
                }

                apiTestStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg.startsWith("✓")) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // SECTION 4: LOCAL SLM (ON-DEVICE MEDIAPIPE)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "Local SLM (Telefondagi oflayn model)" else "Local SLM (On-Device MediaPipe)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                if (totalRamMb > 0) {
                    Text(
                        text = buildString {
                            append("RAM: $usedRamMb / $totalRamMb MB")
                            if (localTokPerSec > 0f) {
                                append(" • ")
                                append(String.format(Locale.US, "%.1f tok/s", localTokPerSec))
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = settings.localModelPath,
                    onValueChange = { path ->
                        vm.updateSettings { it.copy(localModelPath = path.trim()) }
                    },
                    label = { Text(if (isUz) "Model fayl manzili (.task / .bin)" else "Local Model Path (.task / .bin)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { modelFilePicker.launch(arrayOf("*/*")) },
                        enabled = !isImportingModel
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isImportingModel) (if (isUz) "Yuklanmoqda..." else "Importing...")
                            else (if (isUz) "Fayl tanlash" else "Pick Model File")
                        )
                    }

                    if (isLocalLoaded) {
                        OutlinedButton(onClick = { vm.unloadLocalModel() }) {
                            Text(if (isUz) "RAM bo'shatish" else "Unload RAM")
                        }
                    }
                }

                modelImportFeedback?.let { fb ->
                    Text(fb, style = MaterialTheme.typography.bodySmall)
                }

                Text(
                    text = "Max Context Tokens: ${settings.localMaxTokens}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.localMaxTokens.toFloat(),
                    onValueChange = { v ->
                        val rounded = ((v / 128f).roundToInt() * 128).coerceIn(256, 2048)
                        vm.updateSettings { it.copy(localMaxTokens = rounded) }
                    },
                    valueRange = 256f..2048f
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private suspend fun importModelUriToLocalStorage(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            var fileName = "local_slm_model.task"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(idx) ?: fileName
                }
            }
            val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
            val destFile = File(modelsDir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            destFile.absolutePath
        }.getOrNull()
    }

@Composable
fun ActionLogsScreen(
    vm: MainViewModel,
    onRunGoalAgain: (String) -> Unit = {}
) {
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"
    val logs by vm.logs.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }

    val filtered = remember(logs, query) {
        if (query.isBlank()) logs
        else logs.filter {
            it.userGoal.contains(query, ignoreCase = true) ||
                it.action.contains(query, ignoreCase = true) ||
                it.thought.contains(query, ignoreCase = true)
        }
    }

    val formatter = remember { SimpleDateFormat("HH:mm:ss • dd MMM", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isUz) "Amallar tarixi (${logs.size})" else "Action Logs (${logs.size})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (logs.isNotEmpty()) {
                TextButton(onClick = { vm.clearLogs() }) {
                    Text(if (isUz) "Tozalash" else "Clear")
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text(if (isUz) "Tarixdan qidirish..." else "Search logs...") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (isUz) "Hozircha bajarilgan amallar yo'q" else "No action logs yet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.id }) { log ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(log.status)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Step ${log.stepNumber} • ${log.action}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatter.format(Date(log.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = log.userGoal,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRunGoalAgain(log.userGoal) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = if (isUz) "Qayta bajarish" else "Run again",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (log.thought.isNotBlank()) {
                                Text(
                                    text = log.thought,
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

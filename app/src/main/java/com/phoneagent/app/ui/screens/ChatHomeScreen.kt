package com.phoneagent.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel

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
    val isLiveMode by vm.isLiveMode.collectAsState()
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
    val hasActionTrace = trace.any { it.action != "chat" }
    LaunchedEffect(conversation.size, trace.size, isRunning) {
        val totalItems = conversation.size + (if (hasActionTrace || isRunning) 1 else 0)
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
                val subtitle = when {
                    isLiveMode -> if (isUz) "✨ Live suhbat faol" else "✨ Live voice active"
                    isRunning -> statusMessage
                    else -> if (isUz) "v2.2 • Chat & Agent (${settings.maxSteps} step)"
                    else "v2.2 • Chat & Agent (${settings.maxSteps} step)"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRunning || isLiveMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            AssistChip(
                onClick = { vm.toggleLanguage() },
                label = { Text(settings.language.uppercase(), fontWeight = FontWeight.SemiBold) },
                leadingIcon = {
                    Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )

            Spacer(Modifier.width(4.dp))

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

        // AI Mode selector + Privacy/Max-Steps quick badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiMode.entries.forEach { mode ->
                val label = when (mode) {
                    AiMode.LOCAL -> "Local"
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
            if (settings.redactSensitiveData || settings.protectBankingApps) {
                Icon(
                    Icons.Default.Shield,
                    contentDescription = "Privacy Guard active",
                    tint = Color(0xFF16A34A),
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onNavigateToTab(2) }
                )
            }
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

        ReadinessBanner(
            isUz = isUz,
            accessibilityConnected = accessibilityConnected,
            overlayGranted = overlayGranted,
            settings = settings,
            onGoSetup = { onNavigateToTab(1) },
            onGoSettings = { onNavigateToTab(2) }
        )

        Spacer(Modifier.height(6.dp))

        if (conversation.isEmpty() && !hasActionTrace && !isRunning) {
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

                if (isRunning || hasActionTrace) {
                    item(key = "live_execution_trace") {
                        LiveExecutionTraceCard(
                            isUz = isUz,
                            isRunning = isRunning,
                            currentStep = currentStep,
                            maxSteps = settings.maxSteps,
                            statusMessage = statusMessage,
                            trace = trace.filter { it.action != "chat" }
                        )
                    }
                }
            }
        }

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

        Surface(
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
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
                            if (isUz) "Suhbatlashing yoki buyruq bering..."
                            else "Chat or give a command...",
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

                Spacer(Modifier.width(5.dp))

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
                        .size(42.dp)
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
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(5.dp))

                // Gemini Live Continuous Voice Mode button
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
                        .size(42.dp)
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
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(5.dp))

                if (isRunning) {
                    Button(
                        onClick = { vm.stopAgent() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("STOP")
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
                            .size(42.dp)
                            .testTag("send_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isUz) "Yuborish" else "Run",
                            modifier = Modifier.size(20.dp)
                        )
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
                        "Matn yoki 🎙 ovoz orqali buyruq bering. Suhbatlar saqlanib qoladi, parol va OTP kodlar himoyalanadi, ilovadan chiqqaningizda esa yumaloq suzuvchi tugma fonda ishlayveradi."
                    } else {
                        "Give commands by text or 🎙 voice. Conversations are remembered, passwords & OTP codes are automatically redacted, and a round floating bubble stays active in the background."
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

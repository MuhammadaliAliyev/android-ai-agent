package com.phoneagent.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.filled.AttachFile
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
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.platform.LocalView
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
import com.phoneagent.app.system.HapticFeedbackHelper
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
    val view = LocalView.current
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
    val allChatMessages by vm.allChatMessages.collectAsState()
    val bookmarkedMessages by vm.bookmarkedMessages.collectAsState()
    val streamingReply by vm.streamingReply.collectAsState()
    val chatThreads by vm.chatThreads.collectAsState()
    val activeThreadId by vm.activeThreadId.collectAsState()
    val usageStats by vm.usageStats.collectAsState()
    val threadUsageStats by vm.threadUsageStats.collectAsState()
    val userMemories by vm.userMemories.collectAsState()
    val pendingAttachment by vm.pendingAttachment.collectAsState()
    val pendingAttachments by vm.pendingAttachments.collectAsState()
    val isLoadingAttachment by vm.isLoadingAttachment.collectAsState()
    val attachmentError by vm.attachmentError.collectAsState()
    val sharedInputText by vm.sharedInputText.collectAsState()
    val pendingQuickAction by vm.pendingQuickAction.collectAsState()
    val pendingConfirmation by vm.pendingConfirmation.collectAsState()
    val recentNotifications by vm.recentNotifications.collectAsState()
    val pendingMemorySuggestion by vm.pendingMemorySuggestion.collectAsState()
    val offlinePromptQueue by vm.offlinePromptQueue.collectAsState()
    val smartTasks by vm.smartTasks.collectAsState()

    val isListening by vm.voiceManager.isListening.collectAsState()
    val isTranscribing by vm.voiceManager.isTranscribing.collectAsState()
    val partialSpeech by vm.voiceManager.partialText.collectAsState()
    val audioLevel by vm.voiceManager.audioLevel.collectAsState()
    val voiceError by vm.voiceManager.voiceError.collectAsState()
    val isSpeaking by vm.voiceManager.isSpeaking.collectAsState()

    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayServiceActive by OverlayHudService.isRunningService.collectAsState()

    var input by rememberSaveable { mutableStateOf(vm.getThreadDraft(activeThreadId)) }
    var loadedDraftThreadId by remember { mutableStateOf(activeThreadId) }
    var micPermissionDeniedBanner by remember { mutableStateOf(false) }
    var pendingLiveStartAfterPermission by remember { mutableStateOf(false) }
    var pendingVoiceNoteAfterPermission by remember { mutableStateOf(false) }
    var isRecordingVoiceNote by remember { mutableStateOf(false) }
    var isNetworkOnline by remember { mutableStateOf(true) }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showQuickPromptsSheet by remember { mutableStateOf(false) }
    var showQuickTuningSheet by remember { mutableStateOf(false) }
    var showThreadsMemorySheet by remember { mutableStateOf(false) }
    var showChatSearchSheet by remember { mutableStateOf(false) }
    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatSearchQuery by remember { mutableStateOf("") }
    var inChatSearchCursor by remember { mutableIntStateOf(0) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showSmartTasksSheet by remember { mutableStateOf(false) }
    var showChatStatsDialog by remember { mutableStateOf(false) }
    var showExportChatDialog by remember { mutableStateOf(false) }
    var showNotifAccessDialog by remember { mutableStateOf(false) }
    var showHandsFreeOverlay by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var editingUserMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editingUserText by remember { mutableStateOf("") }
    var quotedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var clipboardSuggestion by remember { mutableStateOf<com.phoneagent.app.data.ClipboardSuggestion?>(null) }
    var lastDismissedClipboard by remember { mutableStateOf<String?>(null) }
    var copiedMsgId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(activeThreadId) {
        if (loadedDraftThreadId != activeThreadId) {
            vm.saveThreadDraft(loadedDraftThreadId, input)
            input = vm.getThreadDraft(activeThreadId)
            loadedDraftThreadId = activeThreadId
        }
    }

    LaunchedEffect(activeThreadId, input) {
        if (loadedDraftThreadId == activeThreadId) {
            delay(250)
            vm.saveThreadDraft(activeThreadId, input)
        }
    }

    LaunchedEffect(isLiveMode) {
        showHandsFreeOverlay = isLiveMode
    }

    LaunchedEffect(sharedInputText) {
        val shared = sharedInputText
        if (!shared.isNullOrBlank()) {
            input = if (input.isBlank()) shared else "$input\n$shared"
            vm.consumeSharedInputText()
        }
    }

    val attachmentPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            vm.attachFromUris(context, uris)
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            vm.attachFromUri(context, captured)
        }
    }

    LaunchedEffect(copiedMsgId) {
        if (copiedMsgId != null) {
            delay(1600)
            copiedMsgId = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, settings.smartClipboardEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                if (vm.voiceManager.hasMicPermission()) {
                    micPermissionDeniedBanner = false
                }
                if (settings.smartClipboardEnabled) {
                    val clipText = runCatching {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                    }.getOrNull()
                    clipboardSuggestion = com.phoneagent.app.data.SmartTasksHelper.detectClipboardSuggestion(
                        rawText = clipText,
                        lastDismissed = lastDismissedClipboard
                    )
                } else {
                    clipboardSuggestion = null
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Live network connectivity state for Smart Offline Retry Queue banner (v5.6)
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            onDispose { }
        } else {
            val checkNow: () -> Boolean = {
                runCatching {
                    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                    caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }.getOrDefault(true)
            }
            isNetworkOnline = checkNow()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isNetworkOnline = true
                }
                override fun onLost(network: Network) {
                    isNetworkOnline = checkNow()
                }
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    isNetworkOnline = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            }
            val registered = runCatching {
                cm.registerDefaultNetworkCallback(callback)
                true
            }.getOrDefault(false)
            onDispose {
                if (registered) {
                    runCatching { cm.unregisterNetworkCallback(callback) }
                }
            }
        }
    }

    val listState = rememberLazyListState()
    val actionTrace = remember(trace) { trace.filter { it.action != "chat" } }
    val hasActionTrace = actionTrace.isNotEmpty()
    val showScrollToBottom by remember {
        derivedStateOf { listState.canScrollForward && conversation.size > 2 }
    }

    val inChatSearchMatches = remember(conversation, showInChatSearch, inChatSearchQuery) {
        if (showInChatSearch) {
            com.phoneagent.app.data.ChatEnhancementsHelper.findMatchingMessageIndices(
                messages = conversation,
                rawQuery = inChatSearchQuery
            )
        } else {
            emptyList()
        }
    }
    val safeSearchCursor = if (inChatSearchMatches.isEmpty()) {
        0
    } else {
        inChatSearchCursor.coerceIn(0, inChatSearchMatches.lastIndex)
    }
    val activeSearchMatchId = inChatSearchMatches.getOrNull(safeSearchCursor)
        ?.let { conversation.getOrNull(it)?.id }

    LaunchedEffect(activeThreadId) {
        if (showInChatSearch) {
            showInChatSearch = false
            inChatSearchQuery = ""
            inChatSearchCursor = 0
        }
    }

    LaunchedEffect(showInChatSearch, inChatSearchQuery, inChatSearchMatches.size) {
        if (showInChatSearch && inChatSearchMatches.isNotEmpty()) {
            inChatSearchCursor = inChatSearchMatches.lastIndex
        } else if (inChatSearchMatches.isEmpty()) {
            inChatSearchCursor = 0
        }
    }

    LaunchedEffect(showInChatSearch, activeSearchMatchId, safeSearchCursor) {
        if (showInChatSearch && inChatSearchMatches.isNotEmpty()) {
            val targetIdx = inChatSearchMatches.getOrNull(safeSearchCursor)
            if (targetIdx != null && targetIdx in conversation.indices) {
                listState.animateScrollToItem(targetIdx)
            }
        }
    }

    LaunchedEffect(conversation.size, actionTrace.size, isRunning) {
        if (showInChatSearch && inChatSearchQuery.isNotBlank()) return@LaunchedEffect
        val totalItems = conversation.size + (if (hasActionTrace || isRunning) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val dispatchGoal: (String) -> Unit = { rawGoal ->
        val clean = rawGoal.trim()
        if ((clean.isNotEmpty() || pendingAttachment != null) && !isRunning) {
            HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
            vm.saveThreadDraft(activeThreadId, "")
            if (settings.floatingBubbleEnabled && Settings.canDrawOverlays(context) && pendingAttachment == null) {
                OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_BUBBLE)
            }
            vm.submitGoal(clean)
        }
    }

    val handleRecognizedSpeech: (String) -> Unit = { recognized ->
        if (isRecordingVoiceNote) {
            isRecordingVoiceNote = false
            vm.submitVoiceNote(recognized)
        } else if (settings.autoSendVoice) {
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
            } else {
                isRecordingVoiceNote = false
            }
        } else {
            isRecordingVoiceNote = false
        }
    }

    val startVoiceCapture: () -> Unit = {
        isRecordingVoiceNote = false
        HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
        vm.voiceManager.toggleListening(
            langCode = settings.language,
            onResult = handleRecognizedSpeech,
            onError = {},
            onUseFallbackIntent = { intent ->
                runCatching { speechFallbackLauncher.launch(intent) }
            }
        )
    }

    val startVoiceNoteCapture: () -> Unit = {
        if (!isRunning) {
            HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
            isRecordingVoiceNote = true
            vm.voiceManager.startListening(
                langCode = settings.language,
                onResult = { text ->
                    isRecordingVoiceNote = false
                    vm.submitVoiceNote(text)
                },
                onError = {
                    isRecordingVoiceNote = false
                },
                onUseFallbackIntent = { intent ->
                    runCatching { speechFallbackLauncher.launch(intent) }
                        .onFailure { isRecordingVoiceNote = false }
                }
            )
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDeniedBanner = false
            vm.voiceManager.clearError()
            when {
                pendingLiveStartAfterPermission -> {
                    pendingLiveStartAfterPermission = false
                    vm.toggleLiveMode()
                }
                pendingVoiceNoteAfterPermission -> {
                    pendingVoiceNoteAfterPermission = false
                    startVoiceNoteCapture()
                }
                else -> startVoiceCapture()
            }
        } else {
            pendingLiveStartAfterPermission = false
            pendingVoiceNoteAfterPermission = false
            isRecordingVoiceNote = false
            micPermissionDeniedBanner = true
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val executeSlashAction: (com.phoneagent.app.data.SlashCommandId) -> Unit = { cmdId ->
        HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
        when (cmdId) {
            com.phoneagent.app.data.SlashCommandId.VOICE_NOTE -> {
                if (vm.voiceManager.hasMicPermission()) {
                    startVoiceNoteCapture()
                } else {
                    pendingVoiceNoteAfterPermission = true
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            com.phoneagent.app.data.SlashCommandId.TASKS -> {
                showSmartTasksSheet = true
            }
            com.phoneagent.app.data.SlashCommandId.DAILY_BRIEF -> {
                if (!isRunning) vm.startDailyBriefing()
            }
            com.phoneagent.app.data.SlashCommandId.NOTIF_DIGEST -> {
                if (!isRunning) {
                    val enabled = com.phoneagent.app.system.NotificationStore.isListenerEnabledInSettings(context)
                    if (!enabled && recentNotifications.isEmpty()) {
                        showNotifAccessDialog = true
                    } else {
                        vm.startNotificationDigest(listenerEnabled = enabled)
                    }
                }
            }
            com.phoneagent.app.data.SlashCommandId.SCREEN_QA -> {
                if (!isRunning) vm.startScreenQa()
            }
            com.phoneagent.app.data.SlashCommandId.FIND_IN_CHAT -> {
                showInChatSearch = true
                inChatSearchQuery = ""
                inChatSearchCursor = 0
            }
            com.phoneagent.app.data.SlashCommandId.CLEAR_CHAT -> {
                if (conversation.isNotEmpty() && !isRunning) {
                    showClearConfirmDialog = true
                }
            }
            else -> Unit
        }
    }

    val dispatchInput: (String) -> Unit = { raw ->
        val clean = raw.trim()
        val activeQuote = quotedMessage
        if (pendingAttachment == null && clean.startsWith("/")) {
            when (val res = com.phoneagent.app.data.SlashCommandCatalog.resolve(clean, isUz)) {
                is com.phoneagent.app.data.SlashResolution.Action -> {
                    vm.saveThreadDraft(activeThreadId, "")
                    executeSlashAction(res.id)
                }
                is com.phoneagent.app.data.SlashResolution.Prompt -> {
                    quotedMessage = null
                    dispatchGoal(res.promptText)
                }
                null -> dispatchGoal(clean)
            }
        } else if (activeQuote != null && clean.isNotEmpty()) {
            quotedMessage = null
            val combined = com.phoneagent.app.data.SmartTasksHelper.buildQuotedPrompt(
                quotedText = activeQuote.text,
                userQuestion = clean,
                isUz = isUz
            )
            dispatchGoal(combined)
        } else {
            dispatchGoal(clean)
        }
    }

    LaunchedEffect(pendingQuickAction) {
        val action = pendingQuickAction ?: return@LaunchedEffect
        vm.consumePendingQuickAction()
        when (action) {
            com.phoneagent.app.system.QuickEntryActions.ACTION_LIVE_VOICE -> {
                if (vm.voiceManager.hasMicPermission()) {
                    if (!isLiveMode) vm.toggleLiveMode()
                } else {
                    pendingLiveStartAfterPermission = true
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            com.phoneagent.app.system.QuickEntryActions.ACTION_DAILY_BRIEF -> {
                vm.startDailyBriefing()
            }
            com.phoneagent.app.system.QuickEntryActions.ACTION_NOTIF_DIGEST -> {
                val enabled = com.phoneagent.app.system.NotificationStore.isListenerEnabledInSettings(context)
                if (!enabled && recentNotifications.isEmpty()) {
                    showNotifAccessDialog = true
                } else {
                    vm.startNotificationDigest(listenerEnabled = enabled)
                }
            }
            com.phoneagent.app.system.QuickEntryActions.ACTION_SCREEN_QA -> {
                vm.startScreenQa()
            }
        }
    }

    // Clear active chat confirmation dialog
    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(if (isUz) "Suhbatni tozalash" else "Clear Conversation") },
            text = {
                Text(
                    if (isUz) "Faol suhbatdagi xabarlarni o'chirishni tasdiqlaysizmi?"
                    else "Are you sure you want to clear messages in this chat?"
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

    // Edit & Resend User Message Dialog (v4.5)
    editingUserMessage?.let { msgToEdit ->
        AlertDialog(
            onDismissRequest = { editingUserMessage = null },
            title = { Text(if (isUz) "Xabarni tahrirlash" else "Edit & Resend") },
            text = {
                OutlinedTextField(
                    value = editingUserText,
                    onValueChange = { editingUserText = it },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_message_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = editingUserText.trim()
                        editingUserMessage = null
                        if (updated.isNotEmpty() && !isRunning) {
                            vm.editAndResendUserMessage(msgToEdit.id, updated)
                        }
                    },
                    enabled = editingUserText.isNotBlank() && !isRunning
                ) {
                    Text(if (isUz) "Qayta yuborish" else "Resend")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { editingUserMessage = null }) {
                    Text(if (isUz) "Bekor qilish" else "Cancel")
                }
            }
        )
    }

    // Export Active Conversation Dialog (v4.5)
    if (showExportChatDialog) {
        AlertDialog(
            onDismissRequest = { showExportChatDialog = false },
            title = { Text(if (isUz) "Suhbatni eksport qilish" else "Export Conversation") },
            text = {
                Text(
                    if (isUz) "Faol suhbat (${conversation.size} ta xabar) toza Markdown shaklida tayyorlanadi."
                    else "Export this active chat (${conversation.size} messages) as clean Markdown."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val md = vm.exportActiveConversationMarkdown()
                        showExportChatDialog = false
                        shareTextWithIntent(
                            context = context,
                            text = md,
                            chooserTitle = if (isUz) "Suhbatni ulashish" else "Share conversation"
                        )
                    }
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isUz) "Ulashish" else "Share")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        val md = vm.exportActiveConversationMarkdown()
                        copyToDeviceClipboard(context, md)
                        showExportChatDialog = false
                        Toast.makeText(
                            context,
                            if (isUz) "Suhbat nusxalandi" else "Conversation copied",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isUz) "Nusxalash" else "Copy")
                }
            }
        )
    }

    // Safety Guardrail Confirmation Dialog
    LaunchedEffect(pendingConfirmation) {
        if (pendingConfirmation != null) {
            HapticFeedbackHelper.performWarning(view, settings.hapticFeedbackEnabled)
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
                Button(onClick = {
                    HapticFeedbackHelper.performConfirm(view, settings.hapticFeedbackEnabled)
                    if (settings.biometricConfirmEnabled) {
                        com.phoneagent.app.safety.BiometricAuthHelper.authenticate(
                            context = context,
                            title = if (isUz) "Biometrik tasdiq" else "Biometric Confirmation",
                            subtitle = pending.actionDescription.take(120),
                            cancelLabel = if (isUz) "Bekor qilish" else "Cancel",
                            onAuthenticated = { vm.resolveConfirmation(true) },
                            onCancelled = {}
                        )
                    } else {
                        vm.resolveConfirmation(true)
                    }
                }) {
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

    // Fullscreen Hands-Free Voice Mode Overlay (v4.7)
    if (isLiveMode && showHandsFreeOverlay) {
        val latestReply = streamingReply.ifBlank {
            conversation.lastOrNull { !it.isUser }?.text.orEmpty()
        }
        HandsFreeVoiceOverlay(
            isUz = isUz,
            isListening = isListening,
            isTranscribing = isTranscribing,
            isRunning = isRunning,
            isSpeaking = isSpeaking,
            audioLevel = audioLevel,
            partialSpeech = partialSpeech,
            latestAssistantText = latestReply,
            statusMessage = statusMessage,
            onInterruptAndSpeak = {
                HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                vm.interruptAndListenInLiveMode()
            },
            onFinishListening = {
                HapticFeedbackHelper.performConfirm(view, settings.hapticFeedbackEnabled)
                vm.voiceManager.stopListening()
            },
            onStopCurrentTurn = {
                HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                vm.stopAgent()
            },
            onTriggerBriefing = {
                HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                vm.startDailyBriefing()
            },
            onMinimizeToChat = { showHandsFreeOverlay = false },
            onEndVoiceMode = {
                HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                showHandsFreeOverlay = false
                vm.stopLiveMode()
            }
        )
    }

    // Notification Access Setup Helper Dialog (v4.6)
    if (showNotifAccessDialog) {
        AlertDialog(
            onDismissRequest = { showNotifAccessDialog = false },
            title = { Text(if (isUz) "🔔 Bildirishnomalarga kirish" else "🔔 Notification Access") },
            text = {
                Text(
                    if (isUz) "O'qilmagan xabarlarni 1 bosishda xulosalash uchun Ruxsatlar bo'limidan \"Bildirishnomalarga kirish\"ni yoqing."
                    else "Enable Notification Access in Setup to summarize unread messages with 1 tap."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotifAccessDialog = false
                        onNavigateToTab(1)
                    }
                ) {
                    Text(if (isUz) "Ruxsatni yoqish" else "Open Setup")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showNotifAccessDialog = false }) {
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
                onSelectTextTemplate = { tpl ->
                    showQuickPromptsSheet = false
                    if (input.isNotBlank()) {
                        val wrapped = tpl.wrapInput(input, isUz)
                        input = ""
                        dispatchGoal(wrapped)
                    } else {
                        input = tpl.emptyStarter(isUz)
                    }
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

    // Cross-Thread Chat Search Sheet (v4.5)
    if (showChatSearchSheet) {
        ModalBottomSheet(onDismissRequest = { showChatSearchSheet = false }) {
            ChatSearchSheetContent(
                isUz = isUz,
                allMessages = allChatMessages,
                threads = chatThreads,
                onSelectThread = { threadId ->
                    vm.selectChatThread(threadId)
                    showChatSearchSheet = false
                }
            )
        }
    }

    // Bookmarked / Pinned Messages Sheet (v5.1)
    if (showBookmarksSheet) {
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            BookmarkedMessagesSheetContent(
                isUz = isUz,
                bookmarkedMessages = bookmarkedMessages,
                threads = chatThreads,
                onCopy = { text ->
                    copyToDeviceClipboard(context, text)
                    Toast.makeText(
                        context,
                        if (isUz) "Nusxalandi" else "Copied",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onShare = { text ->
                    shareTextWithIntent(
                        context = context,
                        text = text,
                        chooserTitle = if (isUz) "Saqlangan javobni ulashish" else "Share saved message"
                    )
                },
                onOpenThread = { threadId ->
                    vm.selectChatThread(threadId)
                    showBookmarksSheet = false
                },
                onRemoveBookmark = { msgId ->
                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                    vm.toggleMessageBookmark(msgId, currentlyBookmarked = true)
                }
            )
        }
    }

    // Interactive Personal Tasks Checklist Sheet (v5.8)
    if (showSmartTasksSheet) {
        ModalBottomSheet(onDismissRequest = { showSmartTasksSheet = false }) {
            SmartTasksSheetContent(
                isUz = isUz,
                tasks = smartTasks,
                onAddTask = { title ->
                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                    vm.addSmartTask(title)
                },
                onToggleTask = { id ->
                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                    val wasOpen = smartTasks.firstOrNull { it.id == id }?.isDone == false
                    vm.toggleSmartTask(id)
                    if (wasOpen) com.phoneagent.app.workflow.TaskReminderScheduler.cancel(context, id)
                },
                onDeleteTask = { id ->
                    vm.deleteSmartTask(id)
                    com.phoneagent.app.workflow.TaskReminderScheduler.cancel(context, id)
                },
                onClearCompleted = {
                    vm.clearCompletedSmartTasks()
                },
                onSetReminder = { id, dueAt ->
                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                    vm.setSmartTaskDue(id, dueAt)
                    com.phoneagent.app.workflow.TaskReminderScheduler.schedule(context, id, dueAt)
                    if (dueAt > 0L) {
                        if (android.os.Build.VERSION.SDK_INT >= 33 &&
                            androidx.core.content.ContextCompat.checkSelfPermission(
                                context, Manifest.permission.POST_NOTIFICATIONS
                            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        Toast.makeText(
                            context,
                            "⏰ " + com.phoneagent.app.data.TaskReminderHelper.formatDueLabel(dueAt, isUz = isUz),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        }
    }

    // Active Chat vs Overall Token & Usage Breakdown Dialog (v5.2 + v5.5 USD cost & budget)
    if (showChatStatsDialog) {
        val currentStats = threadUsageStats[activeThreadId] ?: com.phoneagent.app.data.ApiUsageStats()
        val activeTitle = chatThreads.firstOrNull { it.id == activeThreadId }?.title
            ?: if (isUz) "Joriy suhbat" else "Current chat"
        val currentCost = com.phoneagent.app.data.UsageCostEstimator.formatUsd(
            com.phoneagent.app.data.UsageCostEstimator.estimateUsd(currentStats, settings.cloudModelName, settings.aiMode)
        )
        val totalCost = com.phoneagent.app.data.UsageCostEstimator.formatUsd(
            com.phoneagent.app.data.UsageCostEstimator.estimateUsd(usageStats, settings.cloudModelName, settings.aiMode)
        )
        val budgetStatus = com.phoneagent.app.data.UsageCostEstimator.evaluateBudget(
            usageStats.totalTokens,
            settings.tokenBudgetLimit
        )
        AlertDialog(
            onDismissRequest = { showChatStatsDialog = false },
            title = {
                Text(if (isUz) "📊 Token va xarajat statistikasi" else "📊 Token & Cost Stats")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isUz) "💬 Joriy suhbat: $activeTitle" else "💬 Current chat: $activeTitle",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (isUz) {
                            "• So'rovlar: ${currentStats.totalRequests} • Taxminiy narx: ~$currentCost\n" +
                                "• Jami tokenlar: ${currentStats.totalTokens} (Kirish: ${currentStats.promptTokens}, Chiqish: ${currentStats.completionTokens})\n" +
                                "• Vision: ${currentStats.visionCalls} • Cloud TTS: ${currentStats.ttsCalls} • Zaxira: ${currentStats.fallbackSaves}"
                        } else {
                            "• Requests: ${currentStats.totalRequests} • Est. cost: ~$currentCost\n" +
                                "• Total tokens: ${currentStats.totalTokens} (In: ${currentStats.promptTokens}, Out: ${currentStats.completionTokens})\n" +
                                "• Vision: ${currentStats.visionCalls} • Cloud TTS: ${currentStats.ttsCalls} • Fallbacks: ${currentStats.fallbackSaves}"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    HorizontalDivider()
                    Text(
                        text = if (isUz) "🌐 Barcha suhbatlar (Umumiy)" else "🌐 All chats (Overall)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isUz) {
                            "• So'rovlar: ${usageStats.totalRequests} • Taxminiy narx: ~$totalCost\n" +
                                "• Jami tokenlar: ${usageStats.totalTokens} (Kirish: ${usageStats.promptTokens}, Chiqish: ${usageStats.completionTokens})\n" +
                                "• Vision: ${usageStats.visionCalls} • Cloud TTS: ${usageStats.ttsCalls} • Zaxira: ${usageStats.fallbackSaves}"
                        } else {
                            "• Requests: ${usageStats.totalRequests} • Est. cost: ~$totalCost\n" +
                                "• Total tokens: ${usageStats.totalTokens} (In: ${usageStats.promptTokens}, Out: ${usageStats.completionTokens})\n" +
                                "• Vision: ${usageStats.visionCalls} • Cloud TTS: ${usageStats.ttsCalls} • Fallbacks: ${usageStats.fallbackSaves}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    budgetStatus?.let { b ->
                        val limitFmt = com.phoneagent.app.data.ApiUsageStats.formatCompact(b.limitTokens)
                        val usedFmt = com.phoneagent.app.data.ApiUsageStats.formatCompact(b.usedTokens)
                        Text(
                            text = if (isUz) "💰 Token limiti: $usedFmt / $limitFmt" else "💰 Token budget: $usedFmt / $limitFmt",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (b.isExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            progress = { b.ratio },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChatStatsDialog = false }) {
                    Text(if (isUz) "Yopish" else "Close")
                }
            },
            dismissButton = if (currentStats.totalRequests > 0L || currentStats.ttsCalls > 0L) {
                {
                    TextButton(onClick = { vm.resetThreadUsageStats(activeThreadId) }) {
                        Text(if (isUz) "Bu chatni 0 ga tushirish" else "Reset This Chat")
                    }
                }
            } else null
        )
    }

    // Multi-Chat Threads, Encrypted Personal Memory & Screen Q&A Sheet (v3.9+)
    if (showThreadsMemorySheet) {
        ModalBottomSheet(onDismissRequest = { showThreadsMemorySheet = false }) {
            ThreadsAndMemorySheetContent(
                isUz = isUz,
                threads = chatThreads,
                activeThreadId = activeThreadId,
                memories = userMemories,
                threadUsageStats = threadUsageStats,
                modelName = settings.cloudModelName,
                aiMode = settings.aiMode,
                hasActiveMessages = conversation.isNotEmpty(),
                onSelectThread = { id ->
                    vm.selectChatThread(id)
                    showThreadsMemorySheet = false
                },
                onCreateThread = {
                    vm.createChatThread()
                    showThreadsMemorySheet = false
                },
                onRenameThread = { id, title -> vm.renameChatThread(id, title) },
                onDeleteThread = { id -> vm.deleteChatThread(id) },
                onResetThreadUsage = { id -> vm.resetThreadUsageStats(id) },
                onTogglePinThread = { id -> vm.toggleThreadPinned(id) },
                onUpdateThreadPersona = { id, persona -> vm.updateThreadPersona(id, persona) },
                onExportActiveChatCopy = {
                    copyToDeviceClipboard(context, vm.exportActiveConversationMarkdown())
                    showThreadsMemorySheet = false
                    Toast.makeText(
                        context,
                        if (isUz) "Suhbat nusxalandi" else "Conversation copied",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onExportActiveChatShare = {
                    val md = vm.exportActiveConversationMarkdown()
                    showThreadsMemorySheet = false
                    shareTextWithIntent(
                        context = context,
                        text = md,
                        chooserTitle = if (isUz) "Suhbatni ulashish" else "Share conversation"
                    )
                },
                onAddMemory = { fact, cat -> vm.addUserMemory(fact, cat) },
                onDeleteMemory = { id -> vm.deleteUserMemory(id) },
                onRunScreenQa = {
                    showThreadsMemorySheet = false
                    vm.startScreenQa()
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
                    )
                    .clickable { showThreadsMemorySheet = true },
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
            val activeThreadTitle = chatThreads.firstOrNull { it.id == activeThreadId }?.title
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { showThreadsMemorySheet = true }
                    .testTag("threads_memory_button")
            ) {
                Text(
                    text = "PhoneAgent AI",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = when {
                    isLiveMode -> if (isUz) "✨ Live ovozli suhbat faol" else "✨ Live voice active"
                    isRunning -> statusMessage
                    !activeThreadTitle.isNullOrBlank() && chatThreads.size > 1 -> "💬 $activeThreadTitle"
                    else -> if (isUz) "v6.2 • Vazifa Eslatmalari & Qidiruv" else "v6.2 • Task Reminders & Find"
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isRunning || isLiveMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 1-tap In-Chat Quick Find / Cross-Thread Search (v4.5 + v6.1)
            IconButton(
                onClick = {
                    if (conversation.isNotEmpty()) {
                        if (showInChatSearch) {
                            showInChatSearch = false
                            inChatSearchQuery = ""
                            inChatSearchCursor = 0
                        } else {
                            showInChatSearch = true
                            inChatSearchCursor = 0
                        }
                    } else {
                        showChatSearchSheet = true
                    }
                },
                modifier = Modifier
                    .size(34.dp)
                    .testTag("chat_search_button")
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = if (isUz) "Suhbatda qidirish" else "Find in chat",
                    tint = if (showInChatSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(19.dp)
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

        Spacer(Modifier.height(4.dp))

        // Compact Smart Quick-Control Strip (v5.7+): 1-tap AI mode cycler + Vision + Tuning + High-frequency tools
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Single 1-tap AI Mode cycler chip (replaces 3 wide chips, freeing ~180dp of screen width)
            val modeLabel = when (settings.aiMode) {
                AiMode.LOCAL -> "📱 Local"
                AiMode.CLOUD_API -> "☁️ Cloud"
                AiMode.HYBRID_AUTO -> "⚡ Hybrid"
            }
            val nextAiMode = when (settings.aiMode) {
                AiMode.HYBRID_AUTO -> AiMode.CLOUD_API
                AiMode.CLOUD_API -> AiMode.LOCAL
                AiMode.LOCAL -> AiMode.HYBRID_AUTO
            }
            FilterChip(
                selected = true,
                onClick = {
                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                    vm.setAiMode(nextAiMode)
                },
                label = { Text(modeLabel, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("ai_mode_chip")
            )

            // 1-tap Vision Mode quick toggle chip
            val visionLabel = when (settings.visionMode) {
                VisionMode.AUTO_FALLBACK -> if (isUz) "Avto" else "Auto"
                VisionMode.ALWAYS -> if (isUz) "Doim" else "Always"
                VisionMode.OFF -> if (isUz) "O'chiq" else "Off"
            }
            AssistChip(
                onClick = { vm.cycleVisionMode() },
                leadingIcon = {
                    Icon(
                        imageVector = if (settings.visionMode == VisionMode.OFF) Icons.Default.VisibilityOff
                        else Icons.Default.RemoveRedEye,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (settings.visionMode == VisionMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.primary
                    )
                },
                label = { Text(visionLabel, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("vision_mode_chip")
            )

            // 1-tap In-Chat Quick Tuning trigger (Tone, Font, Max Steps & Voice)
            AssistChip(
                onClick = { showQuickTuningSheet = true },
                leadingIcon = {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                },
                label = {
                    Text(
                        "${settings.maxSteps}",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("quick_tuning_chip")
            )

            // 1-tap Quick Voice Note → Summary + Action Items chip ("🎙 Eslatma") (v5.6)
            AssistChip(
                onClick = { executeSlashAction(com.phoneagent.app.data.SlashCommandId.VOICE_NOTE) },
                enabled = !isRunning && !isListening && !isTranscribing,
                label = {
                    Text(
                        text = if (isUz) "🎙 Eslatma" else "🎙 Note",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("voice_note_chip")
            )

            // 1-tap My Tasks checklist chip ("✅ Vazifa") (v5.8)
            val openTaskCount = smartTasks.count { !it.isDone }
            AssistChip(
                onClick = { showSmartTasksSheet = true },
                label = {
                    val taskLbl = if (openTaskCount > 0) "✅ $openTaskCount"
                    else if (isUz) "✅ Vazifa" else "✅ Tasks"
                    Text(text = taskLbl, style = MaterialTheme.typography.labelSmall)
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("smart_tasks_chip")
            )

            // 1-tap 30-second Daily Briefing chip ("☀️ Kunlik") (v4.7)
            AssistChip(
                onClick = { executeSlashAction(com.phoneagent.app.data.SlashCommandId.DAILY_BRIEF) },
                enabled = !isRunning,
                label = {
                    Text(
                        text = if (isUz) "☀️ Kunlik" else "☀️ Brief",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("daily_briefing_chip")
            )

            // 1-tap Notification Digest chip ("🔔 Xabarlar") (v4.6)
            val notifCount = recentNotifications.size
            AssistChip(
                onClick = { executeSlashAction(com.phoneagent.app.data.SlashCommandId.NOTIF_DIGEST) },
                enabled = !isRunning,
                label = {
                    val lbl = when {
                        notifCount > 0 && isUz -> "🔔 $notifCount"
                        notifCount > 0 -> "🔔 $notifCount"
                        isUz -> "🔔 Xabarlar"
                        else -> "🔔 Digest"
                    }
                    Text(lbl, style = MaterialTheme.typography.labelSmall)
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("notification_digest_chip")
            )

            // 1-tap Bookmarked Messages (v5.1)
            AssistChip(
                onClick = { showBookmarksSheet = true },
                label = {
                    val savedLabel = if (bookmarkedMessages.isNotEmpty()) {
                        "⭐ ${bookmarkedMessages.size}"
                    } else {
                        if (isUz) "⭐ Saqlangan" else "⭐ Saved"
                    }
                    Text(savedLabel, style = MaterialTheme.typography.labelSmall)
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("bookmarks_chip")
            )

            // 1-tap Active Chat Token & Usage Breakdown chip (v5.2 + v5.5)
            val activeStats = threadUsageStats[activeThreadId] ?: com.phoneagent.app.data.ApiUsageStats()
            AssistChip(
                onClick = { showChatStatsDialog = true },
                label = {
                    val tokText = com.phoneagent.app.data.ApiUsageStats.formatCompact(activeStats.totalTokens)
                    val chipText = if (activeStats.totalRequests > 0L) {
                        "📊 $tokText"
                    } else {
                        if (isUz) "📊 Sarf" else "📊 Usage"
                    }
                    Text(chipText, style = MaterialTheme.typography.labelSmall)
                },
                modifier = Modifier
                    .height(30.dp)
                    .testTag("chat_usage_chip")
            )

            // Active Chat Custom Persona badge when set (v5.5)
            val activeThreadObj = chatThreads.firstOrNull { it.id == activeThreadId }
            if (activeThreadObj != null && activeThreadObj.customPersona.isNotBlank()) {
                AssistChip(
                    onClick = { showThreadsMemorySheet = true },
                    label = {
                        Text(
                            text = if (isUz) "🎭 Rol" else "🎭 Persona",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier
                        .height(30.dp)
                        .testTag("active_persona_chip")
                )
            }

            // 1-tap Export Chat chip when conversation has messages (v4.5)
            if (conversation.isNotEmpty() && !isRunning) {
                AssistChip(
                    onClick = { showExportChatDialog = true },
                    leadingIcon = {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                    },
                    label = {
                        Text(
                            if (isUz) "Eksport" else "Export",
                            style = MaterialTheme.typography.labelSmall
                        )
                    },
                    modifier = Modifier
                        .height(30.dp)
                        .testTag("export_chat_chip")
                )
            }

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

        // Soft Token Budget Warning Banner (v5.5)
        val chatBudgetStatus = com.phoneagent.app.data.UsageCostEstimator.evaluateBudget(
            usageStats.totalTokens,
            settings.tokenBudgetLimit
        )
        if (chatBudgetStatus != null && (chatBudgetStatus.isWarning || chatBudgetStatus.isExceeded)) {
            val usedFmt = com.phoneagent.app.data.ApiUsageStats.formatCompact(chatBudgetStatus.usedTokens)
            val limFmt = com.phoneagent.app.data.ApiUsageStats.formatCompact(chatBudgetStatus.limitTokens)
            Surface(
                color = if (chatBudgetStatus.isExceeded) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("token_budget_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (chatBudgetStatus.isExceeded) {
                            if (isUz) "⚠️ Token limiti oshdi: $usedFmt / $limFmt"
                            else "⚠️ Token limit exceeded: $usedFmt / $limFmt"
                        } else {
                            if (isUz) "💰 Token limitiga yaqinlashdingiz: $usedFmt / $limFmt"
                            else "💰 Approaching token budget: $usedFmt / $limFmt"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showChatStatsDialog = true }) {
                        Text(if (isUz) "Ko'rish" else "View")
                    }
                }
            }
        }

        // Compact In-Chat Quick Find Bar (v6.1)
        if (showInChatSearch) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("in_chat_search_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    OutlinedTextField(
                        value = inChatSearchQuery,
                        onValueChange = { inChatSearchQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = if (isUz) "Chatda qidirish..." else "Find in chat...",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("in_chat_search_input")
                    )
                    val countText = if (inChatSearchMatches.isEmpty()) {
                        "0/0"
                    } else {
                        "${safeSearchCursor + 1}/${inChatSearchMatches.size}"
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (inChatSearchMatches.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("in_chat_search_count")
                    )
                    IconButton(
                        onClick = {
                            if (inChatSearchMatches.isNotEmpty()) {
                                inChatSearchCursor = if (safeSearchCursor > 0) {
                                    safeSearchCursor - 1
                                } else {
                                    inChatSearchMatches.lastIndex
                                }
                            }
                        },
                        enabled = inChatSearchMatches.size > 1,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("in_chat_search_prev")
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowUp,
                            contentDescription = if (isUz) "Oldingi topilma" else "Previous match",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (inChatSearchMatches.isNotEmpty()) {
                                inChatSearchCursor = if (safeSearchCursor < inChatSearchMatches.lastIndex) {
                                    safeSearchCursor + 1
                                } else {
                                    0
                                }
                            }
                        },
                        enabled = inChatSearchMatches.size > 1,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("in_chat_search_next")
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = if (isUz) "Keyingi topilma" else "Next match",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    TextButton(
                        onClick = {
                            showInChatSearch = false
                            inChatSearchQuery = ""
                            inChatSearchCursor = 0
                            showChatSearchSheet = true
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("in_chat_search_all_threads")
                    ) {
                        Text(
                            text = if (isUz) "Barchasi" else "All",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(
                        onClick = {
                            showInChatSearch = false
                            inChatSearchQuery = ""
                            inChatSearchCursor = 0
                        },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("in_chat_search_close")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isUz) "Yopish" else "Close",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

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
                    itemsIndexed(conversation, key = { _, msg -> msg.id }) { idx, msg ->
                        val showDateDivider = idx == 0 ||
                            com.phoneagent.app.data.ChatEnhancementsHelper.dayKey(conversation[idx - 1].timestamp) !=
                            com.phoneagent.app.data.ChatEnhancementsHelper.dayKey(msg.timestamp)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (showDateDivider) {
                                DateDividerPill(
                                    label = com.phoneagent.app.data.ChatEnhancementsHelper.formatDayDividerLabel(
                                        timestampMs = msg.timestamp,
                                        isUz = isUz
                                    ),
                                    modifier = Modifier.testTag("date_divider_${msg.id}")
                                )
                            }
                            ChatMessageBubble(
                                msg = msg,
                                isUz = isUz,
                                isSpeaking = isSpeaking,
                                isCopied = copiedMsgId == msg.id,
                                isRunning = isRunning,
                                hasBackupApi = settings.fallbackApiKey.isNotBlank(),
                                hasLocalModel = settings.localModelPath.isNotBlank(),
                                fontScale = settings.chatFontScale.multiplier,
                                isHighlightedSearchMatch = activeSearchMatchId == msg.id,
                                onEntityAction = { entity ->
                                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                                    launchEntityActionIntent(context, entity)
                                },
                                onCopy = {
                                    lastDismissedClipboard = msg.text
                                    copyToDeviceClipboard(context, msg.text)
                                    copiedMsgId = msg.id
                                },
                                onEditToInput = {
                                    editingUserMessage = msg
                                    editingUserText = msg.text
                                },
                                onSpeak = {
                                    if (isSpeaking) vm.voiceManager.stopSpeaking()
                                    else vm.voiceManager.speak(msg.text, settings.language)
                                },
                                onRetry = { dispatchGoal(msg.text) },
                                onShare = {
                                    shareTextWithIntent(
                                        context = context,
                                        text = msg.text,
                                        chooserTitle = if (isUz) "Javobni ulashish" else "Share reply"
                                    )
                                },
                                onRegenerate = { vm.regenerateAssistantMessage(msg.id) },
                                onToggleBookmark = {
                                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                                    vm.toggleMessageBookmark(msg.id, msg.isBookmarked)
                                },
                                onQuote = {
                                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                                    quotedMessage = msg
                                },
                                onToggleChecklistLine = { lineIdx ->
                                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                                    vm.toggleMessageChecklistLine(msg.id, msg.text, lineIdx)
                                },
                                onSaveTasksToMyList = { titles ->
                                    HapticFeedbackHelper.performConfirm(view, settings.hapticFeedbackEnabled)
                                    val addedCount = vm.addSmartTasksBulk(titles)
                                    Toast.makeText(
                                        context,
                                        if (addedCount > 0) {
                                            if (isUz) "✅ $addedCount ta vazifa saqlandi" else "✅ Saved $addedCount task(s)"
                                        } else {
                                            if (isUz) "Vazifalar allaqachon ro'yxatda bor" else "Tasks already in your list"
                                        },
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onRecoveryAction = { action ->
                                    when (action) {
                                        com.phoneagent.app.data.ErrorRecoveryAction.RETRY_MESSAGE -> {
                                            vm.regenerateAssistantMessage(msg.id)
                                        }
                                        com.phoneagent.app.data.ErrorRecoveryAction.OPEN_API_SETTINGS -> {
                                            onNavigateToTab(2)
                                        }
                                        com.phoneagent.app.data.ErrorRecoveryAction.OPEN_PERMISSIONS -> {
                                            onNavigateToTab(1)
                                        }
                                        com.phoneagent.app.data.ErrorRecoveryAction.SWITCH_TO_BACKUP -> {
                                            val note = vm.switchToBackupOrLocalProvider()
                                            Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (streamingReply.isNotBlank()) {
                        item(key = "streaming_reply_bubble") {
                            ChatMessageBubble(
                                msg = ChatMessage(
                                    id = -1L,
                                    isUser = false,
                                    text = "$streamingReply▌",
                                    timestamp = System.currentTimeMillis()
                                ),
                                isUz = isUz,
                                isSpeaking = false,
                                isCopied = false,
                                fontScale = settings.chatFontScale.multiplier,
                                onCopy = { copyToDeviceClipboard(context, streamingReply) },
                                onEditToInput = {},
                                onSpeak = {},
                                onRetry = {}
                            )
                        }
                    }

                    // 0-token Smart Follow-Up Suggestion Chips below latest AI reply (v5.4)
                    val latestReplyMsg = conversation.lastOrNull()
                    if (!isRunning &&
                        streamingReply.isBlank() &&
                        latestReplyMsg != null &&
                        !latestReplyMsg.isUser &&
                        !latestReplyMsg.isError &&
                        latestReplyMsg.id > 0L
                    ) {
                        val followUps = com.phoneagent.app.data.SmartFollowUpGenerator.suggest(
                            assistantReply = latestReplyMsg.text,
                            isUz = isUz
                        )
                        if (followUps.isNotEmpty()) {
                            item(key = "smart_follow_ups_${latestReplyMsg.id}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    followUps.forEachIndexed { idx, chip ->
                                        AssistChip(
                                            onClick = { dispatchGoal(chip.prompt) },
                                            label = {
                                                Text(
                                                    text = chip.label,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.testTag("follow_up_chip_$idx")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if ((isRunning && streamingReply.isBlank()) || hasActionTrace) {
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
                    TextButton(onClick = { showHandsFreeOverlay = true }) {
                        Text(if (isUz) "Katta ekran" else "Expand")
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
                                isTranscribing && isRecordingVoiceNote ->
                                    if (isUz) "🎙 Ovozli eslatma matnga aylantirilmoqda..." else "🎙 Transcribing voice note..."
                                isTranscribing ->
                                    if (isUz) "Cloud AI ovozni matnga aylantirmoqda..." else "Cloud AI transcribing audio..."
                                isRecordingVoiceNote ->
                                    if (isUz) "🎙 Ovozli eslatma (${settings.language.uppercase()})... Gapiring"
                                    else "🎙 Voice Note (${settings.language.uppercase()})... Speak now"
                                else ->
                                    if (isUz) "Tinglanmoqda (${settings.language.uppercase()})... Gapiring"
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
                            onClick = {
                                isRecordingVoiceNote = false
                                vm.voiceManager.cancelListening()
                            },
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

        // Smart Offline Retry Queue Banner (v5.6)
        if (offlinePromptQueue.isNotEmpty() && !isRunning) {
            val nextQueued = offlinePromptQueue.first()
            Surface(
                color = if (isNetworkOnline) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("offline_queue_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isNetworkOnline) {
                                if (isUz) "🌐 Aloqa qaytdi • Oflayn navbat (${offlinePromptQueue.size})"
                                else "🌐 Back online • Offline queue (${offlinePromptQueue.size})"
                            } else {
                                if (isUz) "📡 Oflayn navbat (${offlinePromptQueue.size} ta kutilmoqda)"
                                else "📡 Offline queue (${offlinePromptQueue.size} pending)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isNetworkOnline) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = nextQueued.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNetworkOnline) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(
                        onClick = {
                            HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                            vm.retryOfflinePrompt(nextQueued)
                        },
                        modifier = Modifier.testTag("offline_queue_retry_button")
                    ) {
                        Text(if (isUz) "Yuborish" else "Retry")
                    }
                    IconButton(
                        onClick = { vm.dismissOfflinePrompt(nextQueued.id) },
                        modifier = Modifier
                            .size(26.dp)
                            .testTag("offline_queue_dismiss_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = if (isUz) "O'chirish" else "Dismiss",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // One-Tap Save to Memory Suggestion Banner (v4.6)
        pendingMemorySuggestion?.let { suggestion ->
            if (!isRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("memory_suggestion_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (isUz) "💾 Xotiraga saqlash?" else "💾 Save to memory?",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = suggestion.fact,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        TextButton(
                            onClick = {
                                if (vm.acceptMemorySuggestion()) {
                                    Toast.makeText(
                                        context,
                                        if (isUz) "💾 Xotiraga saqlandi" else "💾 Saved to memory",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.testTag("accept_memory_suggestion_button")
                        ) {
                            Text(if (isUz) "Saqlash" else "Save")
                        }
                        IconButton(
                            onClick = { vm.dismissMemorySuggestion() },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isUz) "Yopish" else "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Interactive TTS Mini-Player Bar when reading aloud outside Live Mode (v5.7)
        if (isSpeaking && !isLiveMode) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("tts_mini_player")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Javob o'qilmoqda..." else "Reading aloud...",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clickable {
                                HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                                vm.cycleTtsSpeed()
                            }
                            .testTag("tts_speed_toggle")
                    ) {
                        Text(
                            text = com.phoneagent.app.data.SlashCommandCatalog.formatTtsSpeed(settings.ttsSpeed),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    FilledTonalIconButton(
                        onClick = {
                            HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                            vm.voiceManager.stopSpeaking()
                        },
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("tts_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = if (isUz) "Ovozni to'xtatish" else "Stop speaking",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // `/` Slash Command Autocomplete Popover right above composer (v5.7)
        val slashMatches = remember(input, isUz, isRunning) {
            if (!isRunning && com.phoneagent.app.data.SlashCommandCatalog.shouldShowSuggestions(input)) {
                com.phoneagent.app.data.SlashCommandCatalog.matching(input, isUz)
            } else {
                emptyList()
            }
        }
        if (slashMatches.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("slash_command_menu")
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    slashMatches.forEachIndexed { idx, cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
                                    if (cmd.expectsArgument) {
                                        input = "${cmd.commandToken(isUz)} "
                                    } else {
                                        input = ""
                                        vm.saveThreadDraft(activeThreadId, "")
                                        executeSlashAction(cmd.id)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("slash_cmd_${cmd.id.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = cmd.icon, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = cmd.commandToken(isUz),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = cmd.hint(isUz),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < slashMatches.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }

        // Contextual 1-Tap Text Templates Row when typing/pasting text (v4.6)
        if (input.trim().length >= 3 && !input.trimStart().startsWith("/") && !isRunning && !isListening && !isTranscribing && pendingAttachment == null) {
            QuickTextTemplatesRow(
                isUz = isUz,
                onSelectTemplate = { tpl ->
                    val wrapped = tpl.wrapInput(input, isUz)
                    input = ""
                    dispatchGoal(wrapped)
                },
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Quote & Ask Reply Banner (v5.8)
        quotedMessage?.let { quoted ->
            if (!isRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag("quote_reply_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (isUz) "↩️ Iqtibos bo'yicha savol" else "↩️ Replying to quote",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = com.phoneagent.app.data.SmartTasksHelper.quotePreview(quoted.text),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { quotedMessage = null },
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("clear_quote_button")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isUz) "Iqtibosni yopish" else "Clear quote",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Opt-in Foreground Smart Clipboard Assistant Pill (v5.8)
        val activeClipboard = clipboardSuggestion
        if (settings.smartClipboardEnabled &&
            activeClipboard != null &&
            !isRunning &&
            input.isBlank() &&
            quotedMessage == null &&
            pendingAttachment == null
        ) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("clipboard_suggestion_banner")
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isUz) "📋 Bufer: ${activeClipboard.preview}" else "📋 Copied: ${activeClipboard.preview}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                lastDismissedClipboard = activeClipboard.rawText
                                clipboardSuggestion = null
                            },
                            modifier = Modifier
                                .size(22.dp)
                                .testTag("dismiss_clipboard_button")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = if (isUz) "Yopish" else "Dismiss",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        val runClipboardAction: (com.phoneagent.app.data.ClipboardAction) -> Unit = { action ->
                            lastDismissedClipboard = activeClipboard.rawText
                            clipboardSuggestion = null
                            val prompt = com.phoneagent.app.data.SmartTasksHelper.buildClipboardPrompt(
                                suggestion = activeClipboard,
                                action = action,
                                isUz = isUz
                            )
                            dispatchGoal(prompt)
                        }
                        AssistChip(
                            onClick = { runClipboardAction(com.phoneagent.app.data.ClipboardAction.TRANSLATE) },
                            label = {
                                Text(
                                    if (isUz) "🌐 Tarjima" else "🌐 Translate",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("clipboard_translate_chip")
                        )
                        AssistChip(
                            onClick = { runClipboardAction(com.phoneagent.app.data.ClipboardAction.SUMMARIZE) },
                            label = {
                                Text(
                                    if (isUz) "📝 Xulosa" else "📝 Summarize",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("clipboard_summarize_chip")
                        )
                        AssistChip(
                            onClick = { runClipboardAction(com.phoneagent.app.data.ClipboardAction.EXPLAIN) },
                            label = {
                                Text(
                                    if (isUz) "💡 Tushuntir" else "💡 Explain",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("clipboard_explain_chip")
                        )
                    }
                }
            }
        }

        // Pending Multi-Attachment (up to 3 files) / Loading / Error Strip (v4.3 -> v5.9)
        if (isLoadingAttachment || pendingAttachments.isNotEmpty() || pendingAttachment != null || attachmentError != null) {
            val activeList = if (pendingAttachments.isNotEmpty()) pendingAttachments
            else listOfNotNull(pendingAttachment)
            Surface(
                color = if (attachmentError != null) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .testTag("pending_attachments_strip")
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    if (isLoadingAttachment) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isUz) "Fayl tayyorlanmoqda..." else "Preparing attachment...",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else if (attachmentError != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "✕ $attachmentError",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { vm.clearAttachment() }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else if (activeList.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${activeList.size}/${com.phoneagent.app.data.AttachmentProcessor.MAX_BATCH_ATTACHMENTS}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                activeList.forEachIndexed { idx, att ->
                                    val icon = when (att.kind) {
                                        com.phoneagent.app.data.AttachmentKind.IMAGE -> "🖼"
                                        com.phoneagent.app.data.AttachmentKind.PDF -> "📄"
                                        com.phoneagent.app.data.AttachmentKind.TEXT -> "📝"
                                    }
                                    InputChip(
                                        selected = true,
                                        onClick = { vm.removeAttachmentAt(idx) },
                                        label = {
                                            Text(
                                                text = "$icon ${att.displayName.take(18)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        trailingIcon = {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Remove",
                                                modifier = Modifier.size(13.dp)
                                            )
                                        },
                                        modifier = Modifier
                                            .height(28.dp)
                                            .testTag("attachment_chip_$idx")
                                    )
                                }
                            }
                            IconButton(
                                onClick = { vm.clearAttachment() },
                                modifier = Modifier
                                    .size(24.dp)
                                    .testTag("clear_attachment_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Remove all attachments", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Ergonomic Bottom Composer Bar with Quick Prompts (`⚡`), Attach (`📎`), Text Input, Mic, Live, and Send/STOP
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
                        .size(34.dp)
                        .testTag("quick_prompts_button")
                ) {
                    Icon(
                        Icons.Default.Bolt,
                        contentDescription = if (isUz) "Tezkor buyruqlar" else "Quick prompts",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Attach Camera Photo / Gallery / PDF / Text Document menu (v4.9 -> v5.9 up to 3 files)
                Box {
                    IconButton(
                        onClick = { showAttachMenu = true },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("attach_file_button")
                    ) {
                        Icon(
                            Icons.Default.AttachFile,
                            contentDescription = if (isUz) "Kamera, rasm yoki hujjat" else "Camera, image, or file",
                            tint = if (pendingAttachments.isNotEmpty() || pendingAttachment != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false }
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Text(if (isUz) "📷 Rasmga olish (Kamera)" else "📷 Take Photo (Camera)")
                            },
                            onClick = {
                                showAttachMenu = false
                                runCatching {
                                    val (_, uri) = com.phoneagent.app.system.QuickEntryActions.createCameraCaptureUri(context)
                                    pendingCameraUri = uri
                                    cameraCaptureLauncher.launch(uri)
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        if (isUz) "Kamerani ochib bo'lmadi" else "Could not open camera",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier.testTag("attach_camera_item")
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Text(if (isUz) "📁 Fayl / Galereya (3 tagacha: Rasm, PDF)" else "📁 Files / Gallery (up to 3: Image, PDF)")
                            },
                            onClick = {
                                showAttachMenu = false
                                attachmentPickerLauncher.launch(
                                    arrayOf("image/*", "application/pdf", "text/*", "application/json")
                                )
                            },
                            modifier = Modifier.testTag("attach_gallery_item")
                        )
                    }
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input"),
                    placeholder = {
                        Text(
                            if (pendingAttachment != null) {
                                if (isUz) "Fayl haqida savol..." else "Ask about file..."
                            } else {
                                if (isUz) "Xabar yoki /buyruq..." else "Message or /command..."
                            },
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
                            if ((input.isNotBlank() || pendingAttachment != null) && !isRunning) {
                                val goal = input.trim()
                                input = ""
                                dispatchInput(goal)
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
                        HapticFeedbackHelper.performTap(view, settings.hapticFeedbackEnabled)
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
                            if (goal.isNotEmpty() || pendingAttachment != null) {
                                input = ""
                                dispatchInput(goal)
                            }
                        },
                        enabled = input.isNotBlank() || pendingAttachment != null,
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

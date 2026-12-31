package com.phoneagent.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.system.NotificationStore
import com.phoneagent.app.system.PhoneAgentVoiceInteractionService
import com.phoneagent.app.ui.MainViewModel
import androidx.compose.ui.platform.testTag

@Composable
fun PermissionsWizardScreen(
    vm: MainViewModel,
    onNavigateToSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayServiceActive by OverlayHudService.isRunningService.collectAsState()
    val notificationConnected by NotificationStore.isConnected.collectAsState()
    val isListening by vm.voiceManager.isListening.collectAsState()
    val partialSpeech by vm.voiceManager.partialText.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    var micTestResult by remember { mutableStateOf("") }
    var showHealthReport by remember { mutableStateOf(false) }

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
    val notifListenerEnabled = remember(refreshTick, notificationConnected) {
        notificationConnected || NotificationStore.isListenerEnabledInSettings(context)
    }
    val isDefaultAssistant = remember(refreshTick) {
        PhoneAgentVoiceInteractionService.isDefaultAssistant(context)
    }
    val localModelReady = remember(refreshTick, settings.localModelPath) {
        settings.localModelPath.isNotBlank() && java.io.File(settings.localModelPath).let { it.exists() && it.length() > 0L }
    }
    val healthReport = remember(
        refreshTick,
        settings,
        accessibilityConnected,
        overlayGranted,
        micGranted,
        notifListenerEnabled,
        batteryIgnored,
        localModelReady,
        isUz
    ) {
        val storage = com.phoneagent.app.data.StorageHygieneManager.inspectStorage(context)
        com.phoneagent.app.system.SystemHealthChecker.evaluate(
            com.phoneagent.app.system.SystemHealthInputs(
                settings = settings,
                accessibilityConnected = accessibilityConnected,
                overlayGranted = overlayGranted,
                micGranted = micGranted,
                notificationListenerEnabled = notifListenerEnabled,
                batteryUnrestricted = batteryIgnored,
                storageCacheBytes = storage.totalCacheBytes,
                localModelReady = localModelReady,
                isUz = isUz
            )
        )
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
    val supportsNativeVision = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isUz) "Ruxsatlar va Sozlash" else "Permissions & Setup",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { vm.reopenOnboardingWizard() },
                modifier = Modifier.testTag("reopen_quick_setup_button")
            ) {
                Text(if (isUz) "🚀 Usta" else "🚀 Wizard")
            }
        }

        // 1-Tap System Health Check Card (v5.2)
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("system_health_card")
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (isUz) "🩺 Tizim tekshiruvi: ${healthReport.scorePercent}%"
                            else "🩺 System Health: ${healthReport.scorePercent}%",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = healthReport.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            refreshTick++
                            showHealthReport = !showHealthReport
                        },
                        modifier = Modifier.testTag("run_health_check_button")
                    ) {
                        Text(
                            if (showHealthReport) {
                                if (isUz) "Yopish" else "Hide"
                            } else {
                                if (isUz) "Tekshirish" else "Check"
                            }
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { healthReport.scorePercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                if (showHealthReport) {
                    healthReport.items.forEach { item ->
                        val iconBadge = when (item.status) {
                            com.phoneagent.app.system.HealthStatus.OK -> "✅"
                            com.phoneagent.app.system.HealthStatus.WARN -> "⚠️"
                            com.phoneagent.app.system.HealthStatus.ACTION_NEEDED -> "❌"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "$iconBadge ${item.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (item.fixTarget != com.phoneagent.app.system.HealthFixTarget.NONE && item.fixLabel.isNotBlank()) {
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        when (item.fixTarget) {
                                            com.phoneagent.app.system.HealthFixTarget.OPEN_SETTINGS_AI -> onNavigateToSettings()
                                            com.phoneagent.app.system.HealthFixTarget.OPEN_ACCESSIBILITY -> {
                                                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                                            }
                                            com.phoneagent.app.system.HealthFixTarget.REQUEST_MIC -> {
                                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                            com.phoneagent.app.system.HealthFixTarget.OPEN_OVERLAY -> {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(
                                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                            Uri.parse("package:${context.packageName}")
                                                        )
                                                    )
                                                }
                                            }
                                            com.phoneagent.app.system.HealthFixTarget.OPEN_NOTIF_LISTENER -> {
                                                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                                            }
                                            com.phoneagent.app.system.HealthFixTarget.CLEAN_CACHE -> {
                                                com.phoneagent.app.data.StorageHygieneManager.clearAllCaches(context)
                                                refreshTick++
                                            }
                                            com.phoneagent.app.system.HealthFixTarget.NONE -> Unit
                                        }
                                    }
                                ) {
                                    Text(item.fixLabel, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isUz) "Tayyorgarlik holati: $completedCount / 4"
                        else "Readiness status: $completedCount / 4",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (supportsNativeVision) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.RemoveRedEye,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Vision Ready",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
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

        PermissionStepCard(
            title = if (isUz) "1. Maxsus imkoniyatlar & Vision" else "1. Accessibility & Vision Engine",
            description = if (isUz) "Ekrandagi tugmalarni ko'rish, Set-of-Mark skrinshot olish va avtomatik bosish uchun 'PhoneAgent Boshqaruv Tizimi'ni yoqing."
            else "Allows PhoneAgent to read UI elements, capture Set-of-Mark Vision screenshots, and perform gestures across apps.",
            isGranted = accessibilityConnected
        ) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }) {
                Text(if (isUz) "Maxsus imkoniyatlarni ochish" else "Open Accessibility Settings")
            }
        }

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

        PermissionStepCard(
            title = if (isUz) "3. Mikrofon va Ovozli boshqaruv" else "3. Microphone & Voice Control",
            description = if (isUz) "O'zbek va ingliz tillarida ovozli buyruq hamda Gemini Live suhbat uchun mikrofon ruxsatini yoqing."
            else "Required for Uzbek & English voice commands and continuous Live Voice conversation.",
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

        PermissionStepCard(
            title = if (isUz) "4. Fonda uzluksiz ishlash (Batareya)" else "4. Background Reliability & Battery",
            description = if (isUz) "Ilovadan chiqqanda tizim PhoneAgent'ni to'xtatib qo'ymasligi uchun batareya cheklovini o'chiring."
            else "Prevents Android from killing PhoneAgent while it executes multi-step tasks in the background.",
            isGranted = batteryIgnored && notifGranted
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!batteryIgnored) {
                    Button(onClick = {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }) {
                        Text(if (isUz) "Batareya sozlamalari" else "Battery Settings")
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

        PermissionStepCard(
            title = if (isUz) "5. Bildirishnomalarni o'qish va javob berish" else "5. Notification Reader & Direct Reply",
            description = if (isUz) "Ilovani ochmasdan oxirgi Telegram/SMS xabarlarni o'qish va javob yozish imkonini beradi (OTP/karta kodlari niqoblanadi)."
            else "Lets PhoneAgent read recent redacted notifications and reply directly without opening apps.",
            isGranted = notifListenerEnabled
        ) {
            Button(
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                },
                modifier = Modifier.testTag("open_notification_listener_button")
            ) {
                Text(if (isUz) "Bildirishnoma ruxsatini ochish" else "Open Notification Access")
            }
        }

        PermissionStepCard(
            title = if (isUz) "6. Standart Raqamli Yordamchi (Assistant)" else "6. Default Digital Assistant",
            description = if (isUz) "Quvvat tugmasini bosib turganda yoki burchakdan surilganda PhoneAgent AI ochilishi uchun standart yordamchi qilib tanlang."
            else "Choose PhoneAgent AI as your system digital assistant for power-button or corner-swipe launch.",
            isGranted = isDefaultAssistant
        ) {
            Button(
                onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                },
                modifier = Modifier.testTag("open_default_assistant_button")
            ) {
                Text(if (isUz) "Standart yordamchini tanlash" else "Choose Default Assistant")
            }
        }

        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quick_access_tip_card")
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isUz) "Tezkor kirish: Quick Settings va Vidjet" else "Quick Access: Tile & Home Widget",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isUz) {
                        "Yuqori pardadan 'PhoneAgent' tugmasini qo'shing (1 bosishda yumaloq tugma) yoki bosh ekranga PhoneAgent AI vidjetini joylashtiring."
                    } else {
                        "Add the 'PhoneAgent' Quick Settings tile to toggle the bubble in 1 tap, or place the PhoneAgent AI widget on your home screen."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

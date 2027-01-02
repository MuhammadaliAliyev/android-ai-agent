package com.phoneagent.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.ActionLogsScreen
import com.phoneagent.app.ui.screens.ChatHomeScreen
import com.phoneagent.app.ui.screens.PermissionsWizardScreen
import com.phoneagent.app.ui.screens.SettingsScreen
import com.phoneagent.app.ui.screens.WorkflowsScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var pendingMicRequestFromOverlay by mutableStateOf(false)
    private var forceChatTabNonce by mutableIntStateOf(0)
    private var isAppLocked by mutableStateOf(false)
    private var backgroundedAtMs: Long = 0L

    private fun requestBiometricUnlock() {
        val isUz = vm.settings.value.language == "uz"
        com.phoneagent.app.safety.BiometricAuthHelper.authenticate(
            context = this,
            title = "PhoneAgent AI",
            subtitle = if (isUz) "Ilovani ochish uchun tasdiqlang" else "Authenticate to unlock PhoneAgent AI",
            cancelLabel = if (isUz) "Bekor qilish" else "Cancel",
            onAuthenticated = {
                isAppLocked = false
                backgroundedAtMs = 0L
            },
            onCancelled = { /* Keep AppLockGateOverlay visible until authenticated */ }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (vm.settings.value.appLockEnabled &&
            com.phoneagent.app.safety.BiometricAuthHelper.isDeviceAuthAvailable(this)
        ) {
            isAppLocked = true
        }
        handleIncomingIntent(intent)

        setContent {
            val settings by vm.settings.collectAsState()
            PhoneAgentTheme(themeMode = settings.themeMode) {
                val isUz = settings.language == "uz"
                val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
                val isRunning by vm.isRunning.collectAsState()
                val isLiveMode by vm.isLiveMode.collectAsState()
                val workflowDraft by vm.lastWorkflowDraft.collectAsState()
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }

                LaunchedEffect(forceChatTabNonce) {
                    if (forceChatTabNonce > 0) {
                        selectedTab = 0
                    }
                }

                LaunchedEffect(isAppLocked, settings.appLockEnabled) {
                    if (settings.appLockEnabled && isAppLocked) {
                        requestBiometricUnlock()
                    }
                }

                val overlayMicPermissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { _ ->
                    pendingMicRequestFromOverlay = false
                }

                LaunchedEffect(pendingMicRequestFromOverlay) {
                    if (pendingMicRequestFromOverlay) {
                        overlayMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }

                val needsSetupAttention = !accessibilityConnected ||
                    !Settings.canDrawOverlays(this@MainActivity) ||
                    !vm.voiceManager.hasMicPermission()

                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (isRunning || isLiveMode) {
                                                    Badge(containerColor = Color(0xFF10B981))
                                                }
                                            }
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                                        }
                                    },
                                    label = { Text(if (isUz) "Yordamchi" else "Agent") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (needsSetupAttention) {
                                                    Badge()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Build, contentDescription = null)
                                        }
                                    },
                                    label = { Text(if (isUz) "Sozlash" else "Setup") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                    label = { Text(if (isUz) "Sozlamalar" else "Settings") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 },
                                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                                    label = { Text(if (isUz) "Tarix" else "Logs") }
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 4,
                                    onClick = { selectedTab = 4 },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (workflowDraft != null) {
                                                    Badge()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Bolt, contentDescription = null)
                                        }
                                    },
                                    label = { Text(if (isUz) "Makros" else "Macros") }
                                )
                            }
                        }
                    ) { padding ->
                        Box(modifier = Modifier.padding(padding)) {
                            Crossfade(targetState = selectedTab, label = "tab_crossfade") { tab ->
                                when (tab) {
                                    0 -> ChatHomeScreen(
                                        vm = vm,
                                        onNavigateToTab = { nextTab -> selectedTab = nextTab }
                                    )
                                    1 -> PermissionsWizardScreen(
                                        vm = vm,
                                        onNavigateToSettings = { selectedTab = 2 }
                                    )
                                    2 -> SettingsScreen(vm = vm)
                                    3 -> ActionLogsScreen(
                                        vm = vm,
                                        onRunGoalAgain = { goal ->
                                            selectedTab = 0
                                            vm.submitGoal(goal)
                                        }
                                    )
                                    4 -> WorkflowsScreen(
                                        vm = vm,
                                        onRunWorkflow = { workflow ->
                                            selectedTab = 0
                                            vm.runWorkflow(workflow)
                                        }
                                    )
                                }
                            }

                            val onboardingDone by vm.onboardingCompleted.collectAsState()
                            if (!onboardingDone) {
                                com.phoneagent.app.ui.screens.QuickSetupWizardDialog(
                                    vm = vm,
                                    onOpenPermissionsTab = { selectedTab = 1 },
                                    onFinish = { vm.markOnboardingCompleted() }
                                )
                            }
                        }
                    }

                    // Full-screen Biometric App Lock shield (v6.0)
                    if (settings.appLockEnabled && isAppLocked) {
                        com.phoneagent.app.ui.screens.AppLockGateOverlay(
                            isUz = isUz,
                            onUnlockRequest = { requestBiometricUnlock() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(OverlayHudService.EXTRA_REQUEST_MIC, false)) {
            pendingMicRequestFromOverlay = true
            intent.removeExtra(OverlayHudService.EXTRA_REQUEST_MIC)
        }

        val incomingText = com.phoneagent.app.system.QuickEntryActions.extractIncomingText(intent)
        if (!incomingText.isNullOrBlank()) {
            vm.receiveSharedText(incomingText)
            forceChatTabNonce++
        }

        if (intent.action == Intent.ACTION_SEND) {
            val sharedUri: android.net.Uri? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (sharedUri != null) {
                vm.attachFromUri(applicationContext, sharedUri)
                forceChatTabNonce++
            }
        }

        val quickAction = com.phoneagent.app.system.QuickEntryActions.extractQuickAction(intent)
        if (!quickAction.isNullOrBlank()) {
            intent.removeExtra(com.phoneagent.app.system.QuickEntryActions.EXTRA_QUICK_ACTION)
            vm.enqueueQuickAction(quickAction)
            forceChatTabNonce++
        }
    }

    override fun onStart() {
        super.onStart()
        if (com.phoneagent.app.ui.screens.AppLockPolicy.shouldRelock(
                appLockEnabled = vm.settings.value.appLockEnabled,
                backgroundedAtMs = backgroundedAtMs,
                nowMs = System.currentTimeMillis()
            ) && com.phoneagent.app.safety.BiometricAuthHelper.isDeviceAuthAvailable(this)
        ) {
            isAppLocked = true
        }
        if (OverlayHudService.isRunningService.value) {
            OverlayHudService.sendAction(this, OverlayHudService.ACTION_APP_FOREGROUNDED)
        }
    }

    private var lastShakeTimestampMs = 0L
    private val shakeListener = object : android.hardware.SensorEventListener {
        override fun onSensorChanged(event: android.hardware.SensorEvent?) {
            val vals = event?.values ?: return
            if (!vm.settings.value.shakeToAskEnabled) return
            val gx = vals[0] / android.hardware.SensorManager.GRAVITY_EARTH
            val gy = vals[1] / android.hardware.SensorManager.GRAVITY_EARTH
            val gz = vals[2] / android.hardware.SensorManager.GRAVITY_EARTH
            val gForce = kotlin.math.sqrt((gx * gx + gy * gy + gz * gz).toDouble())
            val now = System.currentTimeMillis()
            if (gForce >= 2.7 && (now - lastShakeTimestampMs) >= 2_500L) {
                lastShakeTimestampMs = now
                if (vm.voiceManager.hasMicPermission()) {
                    vm.toggleLiveMode()
                }
            }
        }

        override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) = Unit
    }

    override fun onResume() {
        super.onResume()
        runCatching {
            val sm = getSystemService(android.hardware.SensorManager::class.java)
            val accel = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER)
            if (accel != null) {
                sm.registerListener(shakeListener, accel, android.hardware.SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching {
            getSystemService(android.hardware.SensorManager::class.java)?.unregisterListener(shakeListener)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            val cfg = vm.settings.value
            if (cfg.appLockEnabled) {
                backgroundedAtMs = System.currentTimeMillis()
            }
            val hasActiveWork = vm.isRunning.value || vm.isLiveMode.value
            val shouldShowInBackground = hasActiveWork ||
                (cfg.floatingBubbleEnabled && !cfg.bubbleOnlyDuringTasks) ||
                OverlayHudService.isRunningService.value
            if (shouldShowInBackground && Settings.canDrawOverlays(this)) {
                OverlayHudService.sendAction(this, OverlayHudService.ACTION_APP_BACKGROUNDED)
            }
        }
    }
}

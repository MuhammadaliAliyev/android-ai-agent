#!/bin/bash
set -e

echo "🚀 PhoneAgent loyihasi (1-bosqich) yaratilmoqda..."

# 1. Papkalar strukturasi
mkdir -p app/src/main/java/com/phoneagent/app/control
mkdir -p app/src/main/java/com/phoneagent/app/overlay
mkdir -p app/src/main/java/com/phoneagent/app/safety
mkdir -p app/src/main/java/com/phoneagent/app/ui/theme
mkdir -p app/src/main/res/values
mkdir -p app/src/main/res/values-uz
mkdir -p app/src/main/res/xml
mkdir -p app/src/test/java/com/phoneagent/app
mkdir -p gradle/wrapper

# 2. settings.gradle.kts
cat << 'EOF' > settings.gradle.kts
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "PhoneAgent"
include(":app")
EOF

# 3. gradle.properties
cat << 'EOF' > gradle.properties
org.gradle.jvmargs=-Xmx4096m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
EOF

# 4. Root build.gradle.kts
cat << 'EOF' > build.gradle.kts
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.27" apply false
    id("com.google.dagger.hilt.android") version "2.52" apply false
}
EOF

# 5. app/build.gradle.kts
cat << 'EOF' > app/build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.phoneagent.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.phoneagent.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // Coroutines & Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Hilt DI
    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-android-compiler:2.52")

    // Room DB
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // EncryptedSharedPreferences
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Unit Testing
    testImplementation("junit:junit:4.13.2")
}
EOF

# 6. AndroidManifest.xml
cat << 'EOF' > app/src/main/AndroidManifest.xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />

    <application
        android:name=".PhoneAgentApp"
        android:allowBackup="true"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".control.AgentAccessibilityService"
            android:exported="false"
            android:label="@string/accessibility_service_label"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>

        <service
            android:name=".overlay.OverlayHudService"
            android:exported="false"
            android:foregroundServiceType="specialUse" />

    </application>
</manifest>
EOF

# 7. Accessibility Service Config
cat << 'EOF' > app/src/main/res/xml/accessibility_service_config.xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagReportViewIds|flagRetrieveInteractiveWindows|flagIncludeNotImportantViews"
    android:canPerformGestures="true"
    android:canRetrieveWindowContent="true"
    android:description="@string/accessibility_service_description"
    android:notificationTimeout="100" />
EOF

# 8. Localization (EN & UZ)
cat << 'EOF' > app/src/main/res/values/strings.xml
<resources>
    <string name="app_name">PhoneAgent AI</string>
    <string name="accessibility_service_label">PhoneAgent Control Engine</string>
    <string name="accessibility_service_description">Allows PhoneAgent AI to observe screen elements and perform actions on your behalf.</string>
    <string name="status_idle">Idle</string>
    <string name="btn_emergency_stop">STOP</string>
    <string name="btn_confirm">Confirm</string>
    <string name="btn_cancel">Cancel</string>
</resources>
EOF

cat << 'EOF' > app/src/main/res/values-uz/strings.xml
<resources>
    <string name="app_name">PhoneAgent SI</string>
    <string name="accessibility_service_label">PhoneAgent Boshqaruv Tizimi</string>
    <string name="accessibility_service_description">PhoneAgent SI yordamchisiga ekranni ko‘rish va sizning nomingizdan amallarni bajarishga ruxsat beradi.</string>
    <string name="status_idle">Kutish rejimida</string>
    <string name="btn_emergency_stop">TO‘XTATISH</string>
    <string name="btn_confirm">Tasdiqlash</string>
    <string name="btn_cancel">Bekor qilish</string>
</resources>
EOF

# 9. Application Class
cat << 'EOF' > app/src/main/java/com/phoneagent/app/PhoneAgentApp.kt
package com.phoneagent.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class PhoneAgentApp : Application()
EOF

# 10. UiTreeParser.kt
cat << 'EOF' > app/src/main/java/com/phoneagent/app/control/UiTreeParser.kt
package com.phoneagent.app.control

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CompactUiNode(
    val id: Int,
    val cls: String,
    val text: String? = null,
    val desc: String? = null,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val bounds: List<Int>
)

class UiTreeParser {
    private val json = Json { encodeDefaults = false }
    private val nodeMap = mutableMapOf<Int, AccessibilityNodeInfo>()
    private var nextId = 1

    fun parse(root: AccessibilityNodeInfo?): Pair<String, Map<Int, AccessibilityNodeInfo>> {
        nodeMap.clear()
        nextId = 1
        if (root == null) return "[]" to emptyMap()

        val nodes = mutableListOf<CompactUiNode>()
        traverse(root, nodes)
        return json.encodeToString(nodes) to nodeMap.toMap()
    }

    private fun traverse(node: AccessibilityNodeInfo, out: MutableList<CompactUiNode>) {
        if (!node.isVisibleToUser) return

        val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val isInteractive = node.isClickable || node.isEditable || node.isCheckable || node.isLongClickable

        if (isInteractive || text != null || desc != null) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                val id = nextId++
                nodeMap[id] = node
                val shortClass = node.className?.toString()?.substringAfterLast('.') ?: "View"
                out.add(
                    CompactUiNode(
                        id = id,
                        cls = shortClass,
                        text = text?.take(80),
                        desc = desc?.take(80),
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        bounds = listOf(rect.left, rect.top, rect.right, rect.bottom)
                    )
                )
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            traverse(child, out)
        }
    }
}
EOF

# 11. SystemActionHandler.kt
cat << 'EOF' > app/src/main/java/com/phoneagent/app/control/SystemActionHandler.kt
package com.phoneagent.app.control

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SystemActionHandler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun openApp(packageNameOrName: String): Boolean {
        val pm = context.packageManager
        val directIntent = pm.getLaunchIntentForPackage(packageNameOrName)
        val intent = directIntent ?: pm.getInstalledApplications(0)
            .firstOrNull { pm.getApplicationLabel(it).toString().equals(packageNameOrName, ignoreCase = true) }
            ?.let { pm.getLaunchIntentForPackage(it.packageName) }

        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } else false
    }

    fun dialNumber(phone: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openSms(phone: String, body: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun setAlarm(hour: Int, minute: Int, message: String) {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun adjustVolume(raise: Boolean) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audio.adjustVolume(direction, AudioManager.FLAG_SHOW_UI)
    }

    fun toggleFlashlight(enable: Boolean): Boolean {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull() ?: return false
            camManager.setTorchMode(cameraId, enable)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun openSettingsPanel(panel: String) {
        val action = when (panel.uppercase()) {
            "WIFI" -> Settings.ACTION_WIFI_SETTINGS
            "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "BRIGHTNESS", "DISPLAY" -> Settings.ACTION_DISPLAY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
EOF

# 12. AgentAccessibilityService.kt
cat << 'EOF' > app/src/main/java/com/phoneagent/app/control/AgentAccessibilityService.kt
package com.phoneagent.app.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class AgentAccessibilityService : AccessibilityService() {

    private val parser = UiTreeParser()
    private var lastNodeMap: Map<Int, AccessibilityNodeInfo> = emptyMap()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { _currentPackage.value = it }
    }

    override fun onInterrupt() {
        _isConnected.value = false
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isConnected.value = false
    }

    fun observeScreenJson(): String {
        val (json, map) = parser.parse(rootInActiveWindow)
        lastNodeMap = map
        return json
    }

    fun tapNode(nodeId: Int): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    fun longPressNode(nodeId: Int): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        return node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
    }

    fun inputText(nodeId: Int, text: String): Boolean {
        val node = lastNodeMap[nodeId] ?: return false
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun tapCoordinates(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 50)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun scroll(direction: String): Boolean {
        val metrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val cy = metrics.heightPixels / 2f
        val path = Path()
        when (direction.uppercase()) {
            "DOWN" -> { path.moveTo(cx, cy * 1.5f); path.lineTo(cx, cy * 0.5f) }
            "UP" -> { path.moveTo(cx, cy * 0.5f); path.lineTo(cx, cy * 1.5f) }
            "LEFT" -> { path.moveTo(cx * 1.6f, cy); path.lineTo(cx * 0.4f, cy) }
            "RIGHT" -> { path.moveTo(cx * 0.4f, cy); path.lineTo(cx * 1.6f, cy) }
            else -> return false
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 300)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun executeGlobalAction(actionName: String): Boolean {
        val code = when (actionName.uppercase()) {
            "BACK" -> GLOBAL_ACTION_BACK
            "HOME" -> GLOBAL_ACTION_HOME
            "RECENTS" -> GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
            "QUICK_SETTINGS" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false
        }
        return performGlobalAction(code)
    }

    suspend fun waitMs(ms: Long) {
        delay(ms.coerceIn(100L, 10_000L))
    }

    companion object {
        @Volatile
        var instance: AgentAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected

        private val _currentPackage = MutableStateFlow("")
        val currentPackage: StateFlow<String> = _currentPackage
    }
}
EOF

# 13. SafetyGuardrail.kt
cat << 'EOF' > app/src/main/java/com/phoneagent/app/safety/SafetyGuardrail.kt
package com.phoneagent.app.safety

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class PendingConfirmation(
    val actionDescription: String,
    val deferred: CompletableDeferred<Boolean>
)

@Singleton
class SafetyGuardrail @Inject constructor() {

    private val sensitiveKeywords = listOf(
        "pay", "transfer", "send money", "purchase", "buy", "delete", "remove", "erase",
        "o'chirish", "to'lash", "o'tkazma", "sotib olish", "yuborish", "confirm"
    )

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation

    fun isSensitiveAction(thought: String, targetText: String?, explicitFlag: Boolean): Boolean {
        if (explicitFlag) return true
        val combined = "$thought ${targetText.orEmpty()}".lowercase()
        return sensitiveKeywords.any { combined.contains(it) }
    }

    suspend fun requestUserApproval(description: String): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        _pendingConfirmation.value = PendingConfirmation(description, deferred)
        return try {
            deferred.await()
        } finally {
            _pendingConfirmation.value = null
        }
    }

    fun resolve(approved: Boolean) {
        _pendingConfirmation.value?.deferred?.complete(approved)
    }
}
EOF

# 14. OverlayHudService.kt
cat << 'EOF' > app/src/main/java/com/phoneagent/app/overlay/OverlayHudService.kt
package com.phoneagent.app.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.phoneagent.app.R
import com.phoneagent.app.safety.SafetyGuardrail
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class OverlayHudService : Service() {

    @Inject lateinit var safetyGuardrail: SafetyGuardrail

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private var rootView: LinearLayout? = null
    private lateinit var statusText: TextView
    private lateinit var confirmRow: LinearLayout

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        setupOverlayView()
        observeState()
    }

    private fun setupOverlayView() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 18, 28, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E61A1C1E"))
                cornerRadius = 48f
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        statusText = TextView(this).apply {
            text = getString(R.string.status_idle)
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(0, 0, 24, 0)
        }

        val stopButton = Button(this).apply {
            text = getString(R.string.btn_emergency_stop)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#D32F2F"))
            textSize = 12f
            setOnClickListener {
                onEmergencyStop?.invoke()
                safetyGuardrail.resolve(false)
                statusFlow.value = "Stopped"
            }
        }

        topRow.addView(statusText)
        topRow.addView(stopButton)
        container.addView(topRow)

        confirmRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, 12, 0, 0)
        }

        val confirmBtn = Button(this).apply {
            text = getString(R.string.btn_confirm)
            setOnClickListener { safetyGuardrail.resolve(true) }
        }
        val cancelBtn = Button(this).apply {
            text = getString(R.string.btn_cancel)
            setOnClickListener { safetyGuardrail.resolve(false) }
        }
        confirmRow.addView(confirmBtn)
        confirmRow.addView(cancelBtn)
        container.addView(confirmRow)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 120
        }

        rootView = container
        windowManager.addView(container, params)
    }

    private fun observeState() {
        scope.launch {
            statusFlow.collect { statusText.text = it }
        }
        scope.launch {
            safetyGuardrail.pendingConfirmation.collect { pending ->
                if (pending != null) {
                    statusText.text = "Confirm: ${pending.actionDescription}"
                    confirmRow.visibility = View.VISIBLE
                } else {
                    confirmRow.visibility = View.GONE
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        rootView?.let { windowManager.removeView(it) }
    }

    companion object {
        val statusFlow = MutableStateFlow("Idle")
        var onEmergencyStop: (() -> Unit)? = null
    }
}
EOF

# 15. Placeholder MainActivity.kt
cat << 'EOF' > app/src/main/java/com/phoneagent/app/MainActivity.kt
package com.phoneagent.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = "PhoneAgent AI — Phase 1 Ready")
                    }
                }
            }
        }
    }
}
EOF

# 16. Gradle Wrapper (8.10.2) yuklab sozlash
if [ ! -f "./gradlew" ]; then
    echo "📦 Gradle 8.10.2 wrapper o'rnatilmoqda..."
    wget -q https://services.gradle.org/distributions/gradle-8.10.2-bin.zip -O /tmp/gradle.zip
    unzip -q -o /tmp/gradle.zip -d /tmp/
    /tmp/gradle-8.10.2/bin/gradle wrapper --gradle-version 8.10.2
    rm -rf /tmp/gradle.zip /tmp/gradle-8.10.2
fi

chmod +x gradlew
echo "✅ 1-bosqich fayllari tayyor! Endi './gradlew assembleDebug' buyrug'ini ishga tushiring."
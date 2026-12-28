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
    private val commonAppAliases = mapOf(
        "telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
        "youtube" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "instagram" to listOf("com.instagram.android"),
        "gmail" to listOf("com.google.android.gm"),
        "maps" to listOf("com.google.android.apps.maps"),
        "xarita" to listOf("com.google.android.apps.maps"),
        "settings" to listOf("com.android.settings"),
        "sozlamalar" to listOf("com.android.settings"),
        "camera" to listOf("com.android.camera", "com.android.camera2", "com.sec.android.app.camera"),
        "kamera" to listOf("com.android.camera", "com.android.camera2", "com.sec.android.app.camera")
    )

    fun openApp(packageNameOrName: String): Boolean {
        val query = packageNameOrName.trim()
        if (query.isEmpty()) return false
        if (query.equals("settings", ignoreCase = true) || query.equals("sozlamalar", ignoreCase = true)) {
            return openSettingsPanel("SETTINGS")
        }

        val pm = context.packageManager
        val directIntent = pm.getLaunchIntentForPackage(query)
        val aliasIntent = commonAppAliases[query.lowercase()]
            ?.firstNotNullOfOrNull { pkg -> pm.getLaunchIntentForPackage(pkg) }

        val installed by lazy { pm.getInstalledApplications(0) }
        val exactLabelIntent = installed
            .firstOrNull { pm.getApplicationLabel(it).toString().equals(query, ignoreCase = true) }
            ?.let { pm.getLaunchIntentForPackage(it.packageName) }

        val partialLabelIntent = installed
            .firstOrNull { pm.getApplicationLabel(it).toString().contains(query, ignoreCase = true) }
            ?.let { pm.getLaunchIntentForPackage(it.packageName) }

        val intent = directIntent ?: aliasIntent ?: exactLabelIntent ?: partialLabelIntent
        return if (intent != null) {
            runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }.isSuccess
        } else {
            false
        }
    }

    fun dialNumber(phone: String): Boolean = runCatching {
        if (phone.isBlank()) return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.trim()}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openSms(phone: String, body: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${phone.trim()}")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun setAlarm(hour: Int, minute: Int, message: String): Boolean = runCatching {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, message)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun adjustVolume(raise: Boolean): Boolean = runCatching {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audio.adjustVolume(direction, AudioManager.FLAG_SHOW_UI)
        true
    }.getOrDefault(false)

    fun toggleFlashlight(enable: Boolean): Boolean {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull() ?: return false
            camManager.setTorchMode(cameraId, enable)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSettingsPanel(panel: String): Boolean = runCatching {
        val action = when (panel.uppercase()) {
            "WIFI" -> Settings.ACTION_WIFI_SETTINGS
            "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "BRIGHTNESS", "DISPLAY" -> Settings.ACTION_DISPLAY_SETTINGS
            "SOUND", "AUDIO" -> Settings.ACTION_SOUND_SETTINGS
            "LOCATION", "GPS" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "AIRPLANE" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            "BATTERY" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "ACCESSIBILITY" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

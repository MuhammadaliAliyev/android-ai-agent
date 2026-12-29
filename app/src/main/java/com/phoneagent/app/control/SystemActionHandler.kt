package com.phoneagent.app.control

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.phoneagent.app.safety.SensitiveDataRedactor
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

    fun setTimer(seconds: Int, message: String = "PhoneAgent Timer"): Boolean = runCatching {
        val safeSec = seconds.coerceIn(1, 86_400)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSec)
            putExtra(AlarmClock.EXTRA_MESSAGE, message.ifBlank { "PhoneAgent Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun addCalendarEvent(
        title: String,
        description: String = "",
        location: String = "",
        beginTimeMs: Long? = null,
        minutesFromNow: Int? = null,
        durationMinutes: Int = 60
    ): Boolean = runCatching {
        if (title.isBlank()) return false
        val startMs = beginTimeMs
            ?: (System.currentTimeMillis() + (minutesFromNow ?: 60).coerceAtLeast(1) * 60_000L)
        val endMs = startMs + durationMinutes.coerceIn(5, 1440) * 60_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.trim())
            if (description.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, description.trim())
            if (location.isNotBlank()) putExtra(CalendarContract.Events.EVENT_LOCATION, location.trim())
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openUrl(rawUrl: String): Boolean = runCatching {
        val normalized = normalizeSafeHttpUrl(rawUrl) ?: return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun shareText(text: String, subject: String = ""): Boolean = runCatching {
        if (text.isBlank()) return false
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text.trim())
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject.trim())
        }
        val chooser = Intent.createChooser(sendIntent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)

    fun readClipboard(redactSensitiveData: Boolean = true): String {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return ""
            val clip = cm.primaryClip ?: return ""
            if (clip.itemCount <= 0) return ""
            val raw = clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
            if (raw.isBlank()) ""
            else if (redactSensitiveData) SensitiveDataRedactor.redact(raw).orEmpty() else raw
        }.getOrDefault("")
    }

    /**
     * Searches contacts by name when READ_CONTACTS is granted (returning up to 5 formatted entries),
     * or opens the Contacts search screen as a safe fallback without requiring extra permissions.
     */
    fun searchContacts(query: String): String {
        val clean = query.trim()
        if (clean.isEmpty()) return ""
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPerm) {
            val results = mutableListOf<String>()
            runCatching {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                    arrayOf("%$clean%"),
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext() && results.size < 5) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val num = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                        if (name.isNotBlank() && num.isNotBlank()) {
                            results.add("$name: $num")
                        }
                    }
                }
            }
            if (results.isNotEmpty()) {
                return results.joinToString("\n")
            }
        }

        // Fallback: open Contacts app directly
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        return "Opened Contacts app for query: $clean"
    }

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

    companion object {
        fun normalizeSafeHttpUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return null
            val candidate = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else if (!trimmed.contains("://") && trimmed.contains(".")) {
                "https://$trimmed"
            } else {
                return null
            }
            val parsed = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
            val scheme = parsed.scheme?.lowercase()
            return if ((scheme == "http" || scheme == "https") && !parsed.host.isNullOrBlank()) {
                candidate
            } else {
                null
            }
        }
    }
}

package com.phoneagent.app.system

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import com.phoneagent.app.safety.SensitiveDataRedactor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val canReply: Boolean
)

/**
 * Bounded, privacy-aware in-memory buffer of recent device notifications for PhoneAgent AI v3.5.
 * Sensitive content (OTP codes, card numbers, passwords) is redacted via [SensitiveDataRedactor].
 */
object NotificationStore {
    private const val MAX_ITEMS = 40
    private val lock = Any()
    private val items = ArrayDeque<CapturedNotification>()
    private val replyHandlers = ConcurrentHashMap<String, (String) -> Boolean>()

    private val _recent = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val recent: StateFlow<List<CapturedNotification>> = _recent

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    fun setConnected(connected: Boolean) {
        _isConnected.value = connected
    }

    fun upsert(
        key: String,
        packageName: String,
        appLabel: String,
        title: String,
        text: String,
        timestamp: Long = System.currentTimeMillis(),
        redactSensitive: Boolean = true,
        replyHandler: ((String) -> Boolean)? = null
    ) {
        val cleanTitle = SensitiveDataRedactor.redact(title.trim(), enabled = redactSensitive).orEmpty()
        val cleanText = SensitiveDataRedactor.redact(text.trim(), enabled = redactSensitive).orEmpty()
        if (cleanTitle.isEmpty() && cleanText.isEmpty()) return

        val entry = CapturedNotification(
            key = key,
            packageName = packageName,
            appLabel = appLabel.ifBlank { packageName },
            title = cleanTitle,
            text = cleanText,
            timestamp = timestamp,
            canReply = replyHandler != null
        )

        synchronized(lock) {
            items.removeAll { it.key == key }
            items.addFirst(entry)
            while (items.size > MAX_ITEMS) {
                val dropped = items.removeLast()
                replyHandlers.remove(dropped.key)
            }
            if (replyHandler != null) {
                replyHandlers[key] = replyHandler
            } else {
                replyHandlers.remove(key)
            }
            _recent.value = items.toList()
        }
    }

    fun remove(key: String) {
        synchronized(lock) {
            items.removeAll { it.key == key }
            replyHandlers.remove(key)
            _recent.value = items.toList()
        }
    }

    fun clear() {
        synchronized(lock) {
            items.clear()
            replyHandlers.clear()
            _recent.value = emptyList()
        }
    }

    fun query(appFilter: String? = null, limit: Int = 5): List<CapturedNotification> {
        val safeLimit = limit.coerceIn(1, 20)
        val filter = appFilter?.trim()?.lowercase(Locale.US).orEmpty()
        return synchronized(lock) {
            items.filter { n ->
                filter.isEmpty() ||
                    n.appLabel.lowercase(Locale.US).contains(filter) ||
                    n.packageName.lowercase(Locale.US).contains(filter)
            }.take(safeLimit)
        }
    }

    fun formatForPrompt(appFilter: String? = null, limit: Int = 5): String {
        val list = query(appFilter, limit)
        if (list.isEmpty()) return "No matching recent notifications."
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return list.joinToString("\n") { n ->
            val time = fmt.format(Date(n.timestamp))
            val replyFlag = if (n.canReply) " [replyable]" else ""
            "- [${n.appLabel} | key=${n.key} | $time$replyFlag] ${n.title}: ${n.text}"
        }
    }

    fun reply(key: String, replyText: String): Boolean {
        val cleanKey = key.trim()
        val cleanText = replyText.trim()
        if (cleanKey.isEmpty() || cleanText.isEmpty()) return false
        val handler = replyHandlers[cleanKey] ?: return false
        return runCatching { handler(cleanText) }.getOrDefault(false)
    }

    fun isListenerEnabledInSettings(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val expected = ComponentName(context, AgentNotificationListenerService::class.java)
            .flattenToString()
        val expectedShort = ComponentName(context, AgentNotificationListenerService::class.java)
            .flattenToShortString()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) || it.equals(expectedShort, ignoreCase = true) }
    }
}

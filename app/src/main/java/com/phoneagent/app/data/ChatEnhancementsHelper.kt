package com.phoneagent.app.data

import com.phoneagent.app.agent.ChatMessage
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class EntityActionKind {
    CALL,
    EMAIL,
    CALENDAR,
    OPEN_URL
}

data class MessageEntityAction(
    val kind: EntityActionKind,
    val value: String,
    val label: String
)

/**
 * Pure v6.1 helpers for:
 * 1. Day divider pills ("Bugun" / "Kecha" / "31 Dekabr") in long conversations.
 * 2. Fast in-thread text search with match index navigation.
 * 3. 0-token, permission-free Smart Entity Action Chips (Dial / Email / Calendar / Open URL).
 */
object ChatEnhancementsHelper {

    private val UZ_MONTHS = arrayOf(
        "Yanvar", "Fevral", "Mart", "Aprel", "May", "Iyun",
        "Iyul", "Avgust", "Sentabr", "Oktabr", "Noyabr", "Dekabr"
    )

    private val EN_MONTHS = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val PHONE_REGEX = Regex("""(?<!\d)(\+\d{1,3}[\s-]?\(?\d{2,3}\)?[\s-]?\d{3}[\s-]?\d{2}[\s-]?\d{2}|\+\d{10,13})(?!\d)""")
    private val CARD_NUMBER_REGEX = Regex("""\b\d{4}[\s-]?\d{4}[\s-]?\d{4}[\s-]?\d{4}\b""")
    private val EMAIL_REGEX = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val URL_REGEX = Regex("""https?://[^\s<>()\[\]"]+""")
    private val SCHEDULE_CUE_REGEX = Regex(
        """(?i)(?:\b(?:ertaga|bugun|dushanba|seshanba|chorshanba|payshanba|juma|shanba|yakshanba|tomorrow|today|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b.{0,24}\b\d{1,2}[:.]\d{2}\b|\bsoat\s+\d{1,2}(?:[:.]\d{2})?\b|\bat\s+\d{1,2}(?::\d{2})?\s*(?:am|pm)\b)"""
    )

    fun dayKey(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    fun formatDayDividerLabel(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        isUz: Boolean = true,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val target = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
        val today = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val yesterday = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, -1)
        }

        val targetKey = target.get(Calendar.YEAR) * 1000 + target.get(Calendar.DAY_OF_YEAR)
        val todayKey = today.get(Calendar.YEAR) * 1000 + today.get(Calendar.DAY_OF_YEAR)
        val yesterdayKey = yesterday.get(Calendar.YEAR) * 1000 + yesterday.get(Calendar.DAY_OF_YEAR)

        if (targetKey == todayKey) return if (isUz) "Bugun" else "Today"
        if (targetKey == yesterdayKey) return if (isUz) "Kecha" else "Yesterday"

        val monthIdx = target.get(Calendar.MONTH).coerceIn(0, 11)
        val day = target.get(Calendar.DAY_OF_MONTH)
        val year = target.get(Calendar.YEAR)
        val sameYear = year == today.get(Calendar.YEAR)

        return if (isUz) {
            if (sameYear) "$day ${UZ_MONTHS[monthIdx]}" else "$day ${UZ_MONTHS[monthIdx]} $year"
        } else {
            if (sameYear) "${EN_MONTHS[monthIdx]} $day" else "${EN_MONTHS[monthIdx]} $day, $year"
        }
    }

    fun findMatchingMessageIndices(messages: List<ChatMessage>, rawQuery: String): List<Int> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return emptyList()
        return messages.mapIndexedNotNull { idx, msg ->
            if (msg.text.contains(query, ignoreCase = true)) idx else null
        }
    }

    fun extractEntityActions(
        text: String,
        isUz: Boolean,
        maxActions: Int = 3
    ): List<MessageEntityAction> {
        if (text.isBlank()) return emptyList()
        // Strip fenced code blocks so code examples don't spawn dial/email chips
        val cleaned = text.replace(Regex("""```[\s\S]*?```"""), " ")
            .replace(CARD_NUMBER_REGEX, " ")
        val actions = mutableListOf<MessageEntityAction>()

        PHONE_REGEX.find(cleaned)?.value?.trim()?.let { rawPhone ->
            val digits = rawPhone.filter { it.isDigit() || it == '+' }
            if (digits.length in 10..15) {
                actions.add(
                    MessageEntityAction(
                        kind = EntityActionKind.CALL,
                        value = digits,
                        label = if (isUz) "📞 Qo'ng'iroq" else "📞 Call"
                    )
                )
            }
        }

        if (actions.size < maxActions) {
            EMAIL_REGEX.find(cleaned)?.value?.trim()?.let { email ->
                actions.add(
                    MessageEntityAction(
                        kind = EntityActionKind.EMAIL,
                        value = email,
                        label = if (isUz) "✉️ Email" else "✉️ Email"
                    )
                )
            }
        }

        if (actions.size < maxActions) {
            SCHEDULE_CUE_REGEX.find(cleaned)?.let { match ->
                val title = cleaned.lines()
                    .firstOrNull { it.contains(match.value, ignoreCase = true) }
                    ?.replace(Regex("""^[#*\-\s\[\]xX•]+"""), "")
                    ?.trim()
                    ?.take(72)
                    .orEmpty()
                    .ifBlank { match.value.trim() }
                actions.add(
                    MessageEntityAction(
                        kind = EntityActionKind.CALENDAR,
                        value = title,
                        label = if (isUz) "🗓 Taqvim" else "🗓 Calendar"
                    )
                )
            }
        }

        if (actions.size < maxActions) {
            URL_REGEX.find(cleaned)?.value?.trimEnd('.', ',', ';', '!', '?', ')')?.let { url ->
                val host = runCatching {
                    java.net.URI(url).host?.removePrefix("www.").orEmpty()
                }.getOrDefault("").lowercase(Locale.US)
                val label = if (host.isNotBlank()) "🔗 ${host.take(18)}" else if (isUz) "🔗 Ochish" else "🔗 Open"
                actions.add(
                    MessageEntityAction(
                        kind = EntityActionKind.OPEN_URL,
                        value = url,
                        label = label
                    )
                )
            }
        }

        return actions.take(maxActions)
    }
}

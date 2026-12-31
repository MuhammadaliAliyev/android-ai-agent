package com.phoneagent.app.data

/**
 * Pure v5.6 helpers for:
 * 1. Quick Voice Note -> Structured Summary + Action Items ("🎙 Eslatma").
 * 2. Transient network/offline error classification for Smart Offline Retry Queue.
 */
object VoiceNoteAndQueueHelper {

    private val NETWORK_ERROR_KEYWORDS = listOf(
        "unknownhostexception",
        "unable to resolve host",
        "no address associated",
        "failed to connect",
        "connectexception",
        "sockettimeoutexception",
        "socketexception",
        "connection reset",
        "connection refused",
        "network is unreachable",
        "timeout",
        "timed out",
        "internet",
        "offline",
        "err_internet_disconnected",
        "sslhandshakeexception"
    )

    fun isLikelyNetworkError(rawError: String): Boolean {
        val lower = rawError.trim().lowercase()
        if (lower.isEmpty()) return false
        return NETWORK_ERROR_KEYWORDS.any { lower.contains(it) }
    }

    fun formatVoiceNoteUserBubble(transcript: String, isUz: Boolean): String {
        val clean = transcript.trim()
        return if (isUz) "🎙 Ovozli eslatma:\n$clean" else "🎙 Voice Note:\n$clean"
    }

    fun buildVoiceNoteSummaryPrompt(transcript: String, isUz: Boolean): String {
        val clean = transcript.trim().take(4000)
        return if (isUz) {
            """
Quyidagi ovozli eslatma (yoki majlis/fikr yozuvi) matnini tahlil qilib, toza Markdown shaklida tuzib ber:

1. **📝 Qisqa xulosa** — eng asosiy fikrlar (2–4 punkt).
2. **✅ Vazifalar ro'yxati** — bajarilishi kerak bo'lgan aniq ishlar (agar bor bo'lsa).
3. **📌 Muhim sanalar / raqamlar** — faqat matnda tilga olingan bo'lsa.

Ovozli eslatma matni:
"$clean"
""".trimIndent()
        } else {
            """
Analyze this dictated voice note / meeting thought and organize it in clean Markdown:

1. **📝 Key Summary** — main points (2–4 crisp bullets).
2. **✅ Action Items** — concrete tasks or follow-ups (if any).
3. **📌 Dates / Numbers** — only if mentioned in the note.

Voice note transcript:
"$clean"
""".trimIndent()
        }
    }
}

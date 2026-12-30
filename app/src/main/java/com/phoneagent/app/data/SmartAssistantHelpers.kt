package com.phoneagent.app.data

import com.phoneagent.app.system.CapturedNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class QuickTextTemplate(val id: String) {
    TRANSLATE("translate"),
    POLISH("polish"),
    SUMMARIZE("summarize"),
    PROOFREAD("proofread");

    fun chipLabel(isUz: Boolean): String = when (this) {
        TRANSLATE -> if (isUz) "🌐 Tarjima" else "🌐 Translate"
        POLISH -> if (isUz) "✨ Chiroyli yoz" else "✨ Rewrite"
        SUMMARIZE -> if (isUz) "📝 Xulosa" else "📝 Summarize"
        PROOFREAD -> if (isUz) "✅ Tekshir" else "✅ Proofread"
    }

    fun emptyStarter(isUz: Boolean): String = when (this) {
        TRANSLATE -> if (isUz) "Tarjima qil: " else "Translate: "
        POLISH -> if (isUz) "Matnni chiroyli qayta yoz: " else "Rewrite clearly: "
        SUMMARIZE -> if (isUz) "Qisqacha xulosa ber: " else "Summarize briefly: "
        PROOFREAD -> if (isUz) "Xatolarini tekshirib tuzat: " else "Proofread and fix: "
    }

    fun wrapInput(rawText: String, isUz: Boolean): String {
        val clean = rawText.trim()
        if (clean.isEmpty()) return emptyStarter(isUz)
        return when (this) {
            TRANSLATE -> if (isUz) {
                "Quyidagi matnni aniq va tabiiy qilib tarjima qil (agar o'zbekcha bo'lsa inglizchaga, chet tilida bo'lsa o'zbekchaga):\n\n$clean"
            } else {
                "Translate the following text accurately and naturally (to English if non-English, or to Uzbek if English):\n\n$clean"
            }
            POLISH -> if (isUz) {
                "Quyidagi matnni yanada ravon, chiroyli va tushunarli qilib qayta yoz:\n\n$clean"
            } else {
                "Rewrite the following text so it sounds clear, polite, and well-structured:\n\n$clean"
            }
            SUMMARIZE -> if (isUz) {
                "Quyidagi matndan eng muhim fikrlarni qisqa punktlar ko'rinishida xulosa qilib ber:\n\n$clean"
            } else {
                "Summarize the key points from the following text in concise bullet points:\n\n$clean"
            }
            PROOFREAD -> if (isUz) {
                "Quyidagi matndagi imlo, grammatika va uslubiy xatolarni tekshirib, to'g'rilangan variantini ber:\n\n$clean"
            } else {
                "Check grammar, spelling, and clarity in the following text and provide the corrected version:\n\n$clean"
            }
        }
    }
}

data class MemorySuggestion(
    val fact: String,
    val category: String
)

/**
 * Pure v4.6 helpers for:
 * - 1-tap contextual text prompt templates
 * - Offline personal memory fact detection ("💾 Save to memory?")
 * - 1-tap notification digest prompt generation (zero background battery drain)
 */
object SmartAssistantHelpers {

    private val SENSITIVE_KEYWORDS = listOf(
        "parol", "password", "pin", "cvv", "otp", "karta raqami", "card number",
        "[card_redacted]", "[otp_redacted]", "[password_redacted]"
    )

    private val EXPLICIT_REMEMBER_REGEX = Regex(
        pattern = """^(?:eslab\s+qol|yodingda\s+tut|xotiraga\s+saqla|remember(?:\s+that)?|save\s+to\s+memory)[\s:,-]+(.+)""",
        option = RegexOption.IGNORE_CASE
    )

    private val CONTACT_PATTERNS = listOf(
        Regex("""\b(?:onam|otam|akam|ukam|opam|singlim|xotinim|turmush\s+o['’`]?rtog['’`]?im|do['’`]?stim|rahbarim|ustozim)(?:ning)?\s+(?:ismi|raqami|telegrami|nomeri|kontakti)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bmy\s+(?:mom|mother|dad|father|wife|husband|brother|sister|boss|friend)(?:'s)?\s+(?:name|number|phone|telegram|contact|email)\s+is\b""", RegexOption.IGNORE_CASE)
    )

    private val WORK_PATTERNS = listOf(
        Regex("""\b(?:men|o['’`]?zim)\s+.{2,45}\s+(?:bo['’`]?lib\s+ishlayman|sifatida\s+ishlayman)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:ish\s+joyim|kasbim|kompaniyam)\s*[:—-]?\s*.{2,}""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:i\s+work\s+(?:as|at)|my\s+job\s+is|my\s+company\s+is)\s+.{2,}""", RegexOption.IGNORE_CASE)
    )

    private val PREFERENCE_PATTERNS = listOf(
        Regex("""\b(?:men\s+(?:har\s+doim|odatda)|menga\s+.{2,40}\s+(?:yoqadi|ma['’`]?qul)|men\s+.{2,40}\s+yoqtiraman)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:i\s+(?:prefer|always\s+prefer|like\s+my)|my\s+favorite\s+\w+\s+is)\s+.{2,}""", RegexOption.IGNORE_CASE)
    )

    private val GENERAL_PERSONAL_PATTERNS = listOf(
        Regex("""\b(?:mening\s+ismim|ismim)\s+[a-zA-Z\u0400-\u04FF'’`-]{2,}""", RegexOption.IGNORE_CASE),
        Regex("""\bmen\s+[a-zA-Z\u0400-\u04FF'’`-]{3,}(?:da|shahrida|viloyatida)\s+yashayman\b""", RegexOption.IGNORE_CASE),
        Regex("""\btug['’`]?ilgan\s+kunim\s+.{3,}""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:my\s+name\s+is|i\s+live\s+in|my\s+birthday\s+is|i\s+am\s+from)\s+.{2,}""", RegexOption.IGNORE_CASE)
    )

    /**
     * Detects whether a user's message contains a clear, reusable personal fact
     * worth offering as a 1-tap "Save to Memory?" chip. Returns null for questions,
     * sensitive secrets, or facts already saved in [existingMemories].
     */
    fun detectMemoryCandidate(
        userMessage: String,
        existingMemories: List<UserMemoryFact>
    ): MemorySuggestion? {
        val raw = userMessage.trim()
        if (raw.length < 10 || raw.length > 220) return null
        if (raw.endsWith("?")) return null

        val lower = raw.lowercase(Locale.getDefault())
        if (SENSITIVE_KEYWORDS.any { lower.contains(it) }) return null

        var extractedFact = raw
        val category: String? = when {
            EXPLICIT_REMEMBER_REGEX.containsMatchIn(raw) -> {
                val match = EXPLICIT_REMEMBER_REGEX.find(raw)
                extractedFact = match?.groupValues?.getOrNull(1)?.trim().orEmpty()
                guessSubCategory(extractedFact)
            }
            CONTACT_PATTERNS.any { it.containsMatchIn(raw) } -> "contacts"
            WORK_PATTERNS.any { it.containsMatchIn(raw) } -> "work"
            PREFERENCE_PATTERNS.any { it.containsMatchIn(raw) } -> "preferences"
            GENERAL_PERSONAL_PATTERNS.any { it.containsMatchIn(raw) } -> "general"
            else -> null
        }

        if (category == null) return null

        val cleanFact = extractedFact
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('.', '!')
            .take(160)
        if (cleanFact.length < 6) return null

        val normalizedCandidate = cleanFact.lowercase(Locale.getDefault())
        val alreadySaved = existingMemories.any { existing ->
            val normExisting = existing.fact.trim().lowercase(Locale.getDefault())
            normExisting == normalizedCandidate ||
                normExisting.contains(normalizedCandidate) ||
                normalizedCandidate.contains(normExisting)
        }
        if (alreadySaved) return null

        return MemorySuggestion(fact = cleanFact, category = category)
    }

    private fun guessSubCategory(fact: String): String = when {
        CONTACT_PATTERNS.any { it.containsMatchIn(fact) } -> "contacts"
        WORK_PATTERNS.any { it.containsMatchIn(fact) } -> "work"
        PREFERENCE_PATTERNS.any { it.containsMatchIn(fact) } -> "preferences"
        else -> "general"
    }

    /**
     * Builds a concise, structured prompt for 1-tap Notification Digest ("🔔 Xabarlar").
     */
    fun buildNotificationDigestPrompt(
        notifications: List<CapturedNotification>,
        isUz: Boolean
    ): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        val rows = notifications.take(15).joinToString("\n") { n ->
            val time = fmt.format(Date(n.timestamp))
            val replyTag = if (n.canReply) " [replyable]" else ""
            val titlePart = n.title.take(80)
            val bodyPart = n.text.replace('\n', ' ').take(220)
            "- [${n.appLabel} | $time$replyTag] $titlePart: $bodyPart"
        }

        return if (isUz) {
            """
Quyida telefonimdagi oxirgi bildirishnomalar ro'yxati bor (${notifications.size} ta).
Iltimos, ularni qisqa va tartibli xulosalab ber:
1. Muhim / shoshilinch xabarlarni birinchi bo'lib ajratib ko'rsat.
2. Qolganlarini ilovalar bo'yicha qisqa guruhla.
3. Agar `[replyable]` deb belgilangan shaxsiy xabarlar bo'lsa, eng muhim 1-2 tasiga qisqa javob variantini taklif qil.
(Hech qanday telefon harakati bajarmagin, faqat qisqa matnli xulosa ber.)

Bildirishnomalar:
$rows
            """.trimIndent()
        } else {
            """
Here are my recent phone notifications (${notifications.size} items).
Please provide a clear, concise digest:
1. Highlight urgent or important messages first.
2. Group the rest briefly by app.
3. For the top 1-2 `[replyable]` messages, suggest a short ready-to-send reply.
(Do not perform any device actions; only return a concise summary.)

Notifications:
$rows
            """.trimIndent()
        }
    }

    /**
     * Builds a concise, spoken-friendly 30-second Daily Briefing prompt ("☀️ Kunlik xulosa")
     * combining current date/time, optional live USD->UZS exchange rate, and recent notifications.
     */
    fun buildDailyBriefingPrompt(
        nowMillis: Long = System.currentTimeMillis(),
        exchangeRateLine: String?,
        notifications: List<CapturedNotification>,
        isUz: Boolean
    ): String {
        val locale = if (isUz) Locale("uz") else Locale.US
        val dateText = SimpleDateFormat("EEEE, d MMMM yyyy • HH:mm", locale).format(Date(nowMillis))
        val hour = SimpleDateFormat("HH", Locale.US).format(Date(nowMillis)).toIntOrNull() ?: 9
        val period = when {
            hour < 12 -> if (isUz) "Ertalabki" else "Morning"
            hour < 18 -> if (isUz) "Kunduzgi" else "Afternoon"
            else -> if (isUz) "Kechki" else "Evening"
        }

        val notifBlock = if (notifications.isEmpty()) {
            if (isUz) "Yangi o'qilmagan bildirishnomalar yo'q." else "No unread notifications."
        } else {
            val fmt = SimpleDateFormat("HH:mm", Locale.US)
            notifications.take(8).joinToString("\n") { n ->
                "- [${n.appLabel} | ${fmt.format(Date(n.timestamp))}] ${n.title.take(60)}: ${n.text.replace('\n', ' ').take(150)}"
            }
        }

        val rateBlock = exchangeRateLine?.trim().takeUnless { it.isNullOrBlank() }
            ?: if (isUz) "Valyuta kursi vaqtincha yuklanmadi." else "Exchange rate temporarily unavailable."

        return if (isUz) {
            """
Menga qisqa, 30 soniyalik $period kunlik xulosa (briefing) tayyorla.
Javobing ovozda o'qishga qulay, 4-5 ta lo'nda punktdan iborat bo'lsin:
1. Qisqa salom va bugungi sana ($dateText).
2. Valyuta kursi: $rateBlock
3. Muhim bildirishnomalar xulosasi (agar bo'lsa).
4. Bugungi ob-havo yoki asosiy foydali eslatma / kunlik fokus maslahati.
(Hech qanday telefon harakati bajarmagin, faqat qisqa brifing yoz.)

Oxirgi bildirishnomalar:
$notifBlock
            """.trimIndent()
        } else {
            """
Prepare a concise, 30-second $period daily briefing for me.
Keep it spoken-friendly with 4-5 crisp bullet points:
1. Short greeting and today's date ($dateText).
2. Live exchange rate: $rateBlock
3. Key notifications summary (if any).
4. Today's weather/top note or 1 practical focus tip.
(Do not perform any phone actions; only return the concise briefing.)

Recent notifications:
$notifBlock
            """.trimIndent()
        }
    }
}

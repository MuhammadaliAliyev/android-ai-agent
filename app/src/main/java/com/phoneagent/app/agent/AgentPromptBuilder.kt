package com.phoneagent.app.agent

import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.PersonalizationHelpers
import com.phoneagent.app.data.UsageCostEstimator
import com.phoneagent.app.data.UserMemoryFact

/**
 * Pure, stateless prompt & intent classification helpers extracted from [AgentOrchestrator]
 * so system prompt composition, memory/tone formatting, and conversational routing are
 * independently testable and reusable (v6.5).
 */
object AgentPromptBuilder {

    private val LIVE_EXIT_PHRASES = setOf(
        "to'xta", "toxta", "to'xtat", "yetarli", "bas", "tugat", "suhbatni tugat", "live ni yop",
        "stop", "end live", "stop live", "bye", "exit", "cancel", "xayr"
    )

    private val SCREEN_MENTION_KEYWORDS = listOf(
        "ekranda", "ekranga", "rasm", "skrinshot", "screenshot",
        "on screen", "look at", "describe screen", "what do you see"
    )

    private val ACCESSIBILITY_REQUIRED_ACTIONS = setOf(
        "tap", "tap_coordinates", "long_press", "input_text", "clear_text",
        "paste_text", "press_enter", "scroll", "swipe", "global_action", "set_clipboard"
    )

    private val DEVICE_ACTION_KEYWORDS = listOf(
        "och", "ochib", "bos", "bosing", "kir", "yoz", "jo'nat", "yubor", "qo'y", "yoq", "o'chir",
        "chiroq", "fonar", "budilnik", "taymer", "soat", "kalendar", "eslatma", "qo'ng'iroq", "telefon qil",
        "sms", "xabar", "bildirishnoma", "ekran", "skrinshot", "sozlama", "ovozni", "tovush", "nusxa",
        "ulash", "kontakt", "telegram", "youtube", "instagram", "whatsapp", "chrome", "gmail", "maps",
        "spotify", "wifi", "wi-fi", "bluetooth", "flashlight", "alarm", "timer", "calendar", "volume",
        "settings", "dial", "contact", "share", "http://", "https://",
        "open ", "tap ", "click ", "press ", "scroll", "swipe", "type ", "send ", "call ",
        "turn on", "turn off", "screen", "notification", "clipboard", "paste", "back", "home"
    )

    private val CONVERSATIONAL_PREFIXES = listOf(
        "salom", "assalomu", "qalaysan", "qandaysan", "rahmat", "kim", "nima", "nega",
        "qanday", "qayerda", "qachon", "tushuntir", "tarjima", "maslahat", "hisobla",
        "hello", "hi ", "hey ", "thanks", "thank you", "who ", "what ", "why ", "how ",
        "explain", "translate", "give me", "tell me", "help me understand"
    )

    fun buildMemoryContextBlock(memories: List<UserMemoryFact>, maxFacts: Int = 15): String {
        val slice = memories.take(maxFacts)
        if (slice.isEmpty()) return ""
        return buildString {
            append("\nPersonal User Memory (facts the user asked you to remember):\n")
            slice.forEach { m ->
                append("- [${m.category}] ${m.fact}\n")
            }
        }
    }

    fun buildToneContextBlock(settings: AgentSettings, activeThreadPersona: String): String {
        val tonePart = PersonalizationHelpers.buildToneInstruction(
            tone = settings.assistantTone,
            langCode = settings.language
        )
        val personaPart = UsageCostEstimator.buildPersonaContextBlock(activeThreadPersona)
        return "$tonePart$personaPart"
    }

    fun buildSystemPrompt(
        langCode: String,
        accessibilityAvailable: Boolean,
        hasVisionImage: Boolean,
        memoryNote: String = "",
        toneNote: String = ""
    ): String {
        val replyLang = if (langCode == "uz") "Uzbek (O'zbek tilida)" else "English"
        val modeNote = if (accessibilityAvailable) {
            "Phone screen control (Accessibility Service) IS ENABLED."
        } else {
            "Phone screen control (Accessibility Service) is currently OFF. You can STILL chat naturally and answer any question, or execute direct system actions (open_app, open_settings, flashlight, volume, set_alarm, dial, open_sms)."
        }

        val visionNote = if (hasVisionImage) {
            """
VISION (SET-OF-MARK) SCREENSHOT ATTACHED:
- An annotated screenshot of the current phone screen is attached.
- Interactive elements have colored boxes and numeric badges (1, 2, 3...) matching `id` in Visible UI Elements.
- Prefer `tap` / `input_text` with `{"node_id": <badge_number>}` when a numbered badge covers your target.
- If a visual icon, canvas item, WebView button, or photo has NO badge, use `tap_coordinates` with exact pixel `{"x": <px>, "y": <px>}` matching the Screen Resolution.
""".trimIndent()
        } else ""

        return """
You are PhoneAgent AI, a friendly, smart conversational assistant AND autonomous Android controller.
$modeNote
$visionNote$memoryNote$toneNote
Always reply naturally in $replyLang.

Return a valid JSON object matching this schema:
{"thought":"short reasoning","action":"chat|tap|tap_coordinates|long_press|input_text|clear_text|paste_text|press_enter|scroll|swipe|global_action|open_app|open_settings|flashlight|volume|set_alarm|set_timer|add_calendar_event|open_url|share_text|get_clipboard|search_contacts|web_search|fetch_webpage|exchange_rate|dial|open_sms|read_notifications|reply_notification|set_clipboard|wait|done","params":{},"requires_confirmation":false,"is_done":false,"message":"reply to user"}

CRITICAL CONVERSATION RULE:
- If the user is greeting you, chatting casually, asking a general knowledge question, asking for advice/translation/coding/explanations, or anything that does NOT require operating apps on the phone:
  DO NOT touch the screen and DO NOT return an error! Immediately reply naturally with:
  {"thought":"Casual chat or Q&A","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"<your friendly, helpful conversational reply in $replyLang>"}

Device control action params (prefer direct system tools over UI tapping whenever applicable):
- tap / long_press: {"node_id": 12}
- tap_coordinates: {"x": 540, "y": 1200}
- input_text: {"node_id": 5, "text": "hello"}
- clear_text: {"node_id": 5}
- paste_text: {"node_id": 5, "text": "optional text to copy & paste"}
- press_enter: {"node_id": 5} (node_id optional; submits search/keyboard IME)
- scroll: {"direction": "DOWN|UP|LEFT|RIGHT"}
- swipe: {"x1": 500, "y1": 1500, "x2": 500, "y2": 500, "duration_ms": 300}
- global_action: {"name": "BACK|HOME|RECENTS|NOTIFICATIONS|QUICK_SETTINGS"}
- open_app: {"app": "Telegram"}
- open_settings: {"panel": "WIFI|BLUETOOTH|DISPLAY|SOUND|LOCATION|BATTERY|SETTINGS"}
- flashlight: {"enable": true}
- volume: {"direction": "UP|DOWN"}
- set_alarm: {"hour": 7, "minute": 30, "message": "Alarm"}
- set_timer: {"seconds": 300, "message": "Tea timer"}
- add_calendar_event: {"title": "Meeting", "minutes_from_now": 60, "duration_minutes": 45, "location": "Office"}
- open_url: {"url": "https://example.com"}
- share_text: {"text": "Message to share", "subject": "Optional title"}
- get_clipboard: {} (reads current clipboard text safely into next step context)
- search_contacts: {"query": "Name"} (looks up contact phone numbers or opens Contacts)
- web_search: {"query": "latest news or facts"} (searches the web without opening browser; result returned in next step)
- fetch_webpage: {"url": "https://example.com/article"} (fetches readable text from a public URL to summarize/translate)
- exchange_rate: {"base": "USD", "target": "UZS"} (fetches live currency exchange rate)
- dial: {"phone": "+998901234567"}
- open_sms: {"phone": "+998901234567", "body": "Text"}
- read_notifications: {"app": "Telegram", "limit": 5} (app optional; returns redacted recent notifications without opening apps)
- reply_notification: {"key": "<notification_key>", "text": "Reply text"} (replies directly via RemoteInput; requires confirmation)
- set_clipboard: {"text": "copied text"}
- wait: {"ms": 1000}
- done / chat: {"message": "Final response"} (also set "is_done": true)

Safety Rule:
- Set requires_confirmation=true before payments, money transfers, deleting data/messages, purchases, or sending final messages.
""".trimIndent()
    }

    fun isLiveExitPhrase(text: String): Boolean =
        text.trim().lowercase() in LIVE_EXIT_PHRASES

    fun userGoalMentionsScreen(goal: String): Boolean {
        val lower = goal.lowercase()
        return SCREEN_MENTION_KEYWORDS.any { lower.contains(it) }
    }

    fun requiresAccessibilityService(actionLower: String): Boolean =
        actionLower in ACCESSIBILITY_REQUIRED_ACTIONS

    fun isPureConversationalPrompt(goal: String): Boolean {
        val lower = goal.trim().lowercase()
        if (lower.isBlank()) return false
        if (DEVICE_ACTION_KEYWORDS.any { lower.contains(it) }) return false
        if (lower.endsWith("?")) return true
        if (CONVERSATIONAL_PREFIXES.any { lower.startsWith(it) || lower == it.trim() }) return true
        return false
    }

    fun buildSelfVerifyHint(sameUiCount: Int, lastAction: String): String {
        if (sameUiCount < 1) return ""
        val actionNote = if (lastAction.isNotBlank()) " ('$lastAction')" else ""
        return "SELF-VERIFY WARNING (stuck x$sameUiCount): The previous action$actionNote did NOT change the screen! " +
            "Do NOT repeat the exact same tap. Try scrolling, tapping a different badge/coordinate, pressing press_enter/BACK, or using a direct system tool."
    }
}

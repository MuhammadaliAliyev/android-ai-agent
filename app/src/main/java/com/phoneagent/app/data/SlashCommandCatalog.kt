package com.phoneagent.app.data

import kotlin.math.abs

enum class SlashCommandId {
    VOICE_NOTE,
    TASKS,
    DAILY_BRIEF,
    NOTIF_DIGEST,
    SCREEN_QA,
    TRANSLATE,
    SUMMARIZE,
    CODE,
    CALCULATE,
    FIND_IN_CHAT,
    CLEAR_CHAT
}

data class SlashCommandSpec(
    val id: SlashCommandId,
    val primaryUz: String,
    val primaryEn: String,
    val aliases: List<String>,
    val icon: String,
    val titleUz: String,
    val titleEn: String,
    val hintUz: String,
    val hintEn: String,
    val expectsArgument: Boolean
) {
    fun commandToken(isUz: Boolean): String = if (isUz) primaryUz else primaryEn
    fun title(isUz: Boolean): String = if (isUz) titleUz else titleEn
    fun hint(isUz: Boolean): String = if (isUz) hintUz else hintEn
}

sealed class SlashResolution {
    data class Action(val id: SlashCommandId) : SlashResolution()
    data class Prompt(val promptText: String) : SlashResolution()
}

/**
 * Pure v5.7+ catalog for `/` slash-command autocomplete & instant execution,
 * plus TTS mini-player speed stepping helpers.
 */
object SlashCommandCatalog {

    val allCommands: List<SlashCommandSpec> = listOf(
        SlashCommandSpec(
            id = SlashCommandId.VOICE_NOTE,
            primaryUz = "/eslatma",
            primaryEn = "/note",
            aliases = listOf("/voice", "/ovoz", "/voicenote"),
            icon = "🎙",
            titleUz = "Ovozli eslatma",
            titleEn = "Voice Note",
            hintUz = "Gapirib → xulosa va vazifalar tuzish",
            hintEn = "Dictate → summary + action items",
            expectsArgument = false
        ),
        SlashCommandSpec(
            id = SlashCommandId.TASKS,
            primaryUz = "/vazifa",
            primaryEn = "/tasks",
            aliases = listOf("/todo", "/vazifalar"),
            icon = "✅",
            titleUz = "Vazifalarim",
            titleEn = "My Tasks",
            hintUz = "Shaxsiy vazifalar ro'yxatini ochish",
            hintEn = "Open your personal task checklist",
            expectsArgument = false
        ),
        SlashCommandSpec(
            id = SlashCommandId.DAILY_BRIEF,
            primaryUz = "/kunlik",
            primaryEn = "/brief",
            aliases = listOf("/daily", "/kun"),
            icon = "☀️",
            titleUz = "Kunlik xulosa",
            titleEn = "Daily Brief",
            hintUz = "30 soniyalik kundalik hisobot",
            hintEn = "30-second daily briefing",
            expectsArgument = false
        ),
        SlashCommandSpec(
            id = SlashCommandId.NOTIF_DIGEST,
            primaryUz = "/xabarlar",
            primaryEn = "/digest",
            aliases = listOf("/notif", "/bildirishnoma"),
            icon = "🔔",
            titleUz = "Xabarlar xulosasi",
            titleEn = "Unread Digest",
            hintUz = "O'qilmagan bildirishnomalarni jamlash",
            hintEn = "Summarize unread notifications",
            expectsArgument = false
        ),
        SlashCommandSpec(
            id = SlashCommandId.SCREEN_QA,
            primaryUz = "/ekran",
            primaryEn = "/screen",
            aliases = listOf("/vision", "/ko'r"),
            icon = "👀",
            titleUz = "Ekran tahlili",
            titleEn = "Screen Q&A",
            hintUz = "Hozirgi ekranni tushuntirib berish",
            hintEn = "Analyze what is on your screen",
            expectsArgument = false
        ),
        SlashCommandSpec(
            id = SlashCommandId.TRANSLATE,
            primaryUz = "/tarjima",
            primaryEn = "/translate",
            aliases = listOf("/tr", "/uz", "/en"),
            icon = "🌐",
            titleUz = "Tarjima qilish",
            titleEn = "Translate",
            hintUz = "/tarjima <matn>",
            hintEn = "/translate <text>",
            expectsArgument = true
        ),
        SlashCommandSpec(
            id = SlashCommandId.SUMMARIZE,
            primaryUz = "/xulosa",
            primaryEn = "/summarize",
            aliases = listOf("/sum", "/qisqa"),
            icon = "📝",
            titleUz = "Qisqa xulosa",
            titleEn = "Summarize",
            hintUz = "/xulosa <matn>",
            hintEn = "/summarize <text>",
            expectsArgument = true
        ),
        SlashCommandSpec(
            id = SlashCommandId.CODE,
            primaryUz = "/kod",
            primaryEn = "/code",
            aliases = listOf("/dev", "/bug"),
            icon = "💻",
            titleUz = "Kod yordamchisi",
            titleEn = "Code Helper",
            hintUz = "/kod <savol yoki kod>",
            hintEn = "/code <question or snippet>",
            expectsArgument = true
        ),
        SlashCommandSpec(
            id = SlashCommandId.CALCULATE,
            primaryUz = "/hisob",
            primaryEn = "/calc",
            aliases = listOf("/math", "/="),
            icon = "🧮",
            titleUz = "Tezkor hisoblash",
            titleEn = "Quick Calculate",
            hintUz = "/hisob 15% of 240000",
            hintEn = "/calc 15% of 240000",
            expectsArgument = true
        ),
        SlashCommandSpec(
            id = SlashCommandId.FIND_IN_CHAT,
            primaryUz = "/qidir",
            primaryEn = "/find",
            aliases = listOf("/search", "/top"),
            icon = "🔍",
            titleUz = "Chat ichidan qidirish",
            titleEn = "Find in Chat",
            hintUz = "Faol suhbatdagi so'zlarni tezkor topish",
            hintEn = "Jump to matching messages in this chat",
            expectsArgument = false
        ),
        SlashCommandSpec(
            id = SlashCommandId.CLEAR_CHAT,
            primaryUz = "/tozala",
            primaryEn = "/clear",
            aliases = listOf("/reset"),
            icon = "🧹",
            titleUz = "Suhbatni tozalash",
            titleEn = "Clear Chat",
            hintUz = "Faol suhbat xabarlarini o'chirish",
            hintEn = "Clear messages in current chat",
            expectsArgument = false
        )
    )

    fun shouldShowSuggestions(rawInput: String): Boolean {
        if (!rawInput.startsWith("/")) return false
        if (rawInput.contains('\n') || rawInput.contains(' ')) return false
        return rawInput.length <= 24
    }

    fun matching(rawInput: String, isUz: Boolean, maxItems: Int = 6): List<SlashCommandSpec> {
        if (!shouldShowSuggestions(rawInput)) return emptyList()
        val query = rawInput.trim().lowercase()
        if (query == "/") return allCommands.take(maxItems)

        val tokenQuery = query.removePrefix("/")
        val scored = allCommands.mapNotNull { spec ->
            val allTokens = buildList {
                add(spec.commandToken(isUz).lowercase())
                add(spec.primaryUz.lowercase())
                add(spec.primaryEn.lowercase())
                addAll(spec.aliases.map { it.lowercase() })
            }
            val score = when {
                allTokens.any { it == query } -> 0
                allTokens.any { it.startsWith(query) } -> 1
                spec.title(isUz).lowercase().contains(tokenQuery) -> 2
                allTokens.any { it.contains(tokenQuery) } -> 3
                else -> return@mapNotNull null
            }
            score to spec
        }
        return scored.sortedBy { it.first }.map { it.second }.take(maxItems)
    }

    fun resolve(rawInput: String, isUz: Boolean): SlashResolution? {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("/")) return null
        val firstSpace = trimmed.indexOfFirst { it.isWhitespace() }
        val token = (if (firstSpace == -1) trimmed else trimmed.substring(0, firstSpace)).lowercase()
        val arg = if (firstSpace == -1) "" else trimmed.substring(firstSpace).trim()

        val spec = allCommands.firstOrNull { cmd ->
            cmd.primaryUz.equals(token, ignoreCase = true) ||
                cmd.primaryEn.equals(token, ignoreCase = true) ||
                cmd.aliases.any { it.equals(token, ignoreCase = true) }
        } ?: return null

        if (!spec.expectsArgument) {
            return SlashResolution.Action(spec.id)
        }
        if (arg.isEmpty()) return null

        val expanded = when (spec.id) {
            SlashCommandId.TRANSLATE -> if (isUz) {
                "Quyidagi matnni tabiiy va tushunarli qilib tarjima qil (agar o'zbekcha bo'lsa ingliz tiliga, boshqa tilda bo'lsa o'zbek tiliga):\n\n$arg"
            } else {
                "Translate the following text naturally (to English, or to Uzbek if already English):\n\n$arg"
            }
            SlashCommandId.SUMMARIZE -> if (isUz) {
                "Quyidagi matnni eng asosiy 3–5 punktda qisqa va aniq xulosa qilib ber:\n\n$arg"
            } else {
                "Summarize the following text into 3–5 crisp key bullet points:\n\n$arg"
            }
            SlashCommandId.CODE -> if (isUz) {
                "Senior dasturchi sifatida qisqa, toza va ishlaydigan yechim/tushuntirish ber:\n\n$arg"
            } else {
                "As a senior software engineer, provide a clean, concise solution or explanation:\n\n$arg"
            }
            SlashCommandId.CALCULATE -> arg
            else -> arg
        }
        return SlashResolution.Prompt(expanded)
    }

    private val TTS_SPEED_STEPS = listOf(1.0f, 1.25f, 1.5f, 0.85f)

    fun nextTtsSpeed(currentSpeed: Float): Float {
        val currentIdx = TTS_SPEED_STEPS.indexOfFirst { abs(it - currentSpeed) < 0.06f }
        val nextIdx = if (currentIdx == -1) 1 else (currentIdx + 1) % TTS_SPEED_STEPS.size
        return TTS_SPEED_STEPS[nextIdx]
    }

    fun formatTtsSpeed(speed: Float): String {
        val rounded = (speed * 100f).toInt()
        return when {
            rounded % 100 == 0 -> "${rounded / 100}.0x"
            rounded % 10 == 0 -> "${rounded / 100}.${(rounded % 100) / 10}x"
            else -> "${rounded / 100}.${(rounded % 100).toString().padStart(2, '0')}x"
        }
    }
}

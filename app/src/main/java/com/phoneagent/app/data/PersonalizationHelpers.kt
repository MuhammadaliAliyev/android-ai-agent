package com.phoneagent.app.data

/**
 * Pure personalization helpers (v5.1):
 * - Assistant response tone directives (zero extra prompt tokens in default BALANCED mode).
 * - Human-readable localized labels for tone presets and chat font scales.
 * - Filtering/ordering helper for bookmarked ("⭐ Saqlanganlar") messages.
 */
object PersonalizationHelpers {

    fun buildToneInstruction(tone: AssistantTone, langCode: String): String {
        val isUz = langCode == "uz"
        return when (tone) {
            AssistantTone.BALANCED -> ""
            AssistantTone.CONCISE -> if (isUz) {
                "\nResponse Style: Be ultra-concise (1-3 short sentences or tight bullets). Skip filler words."
            } else {
                "\nResponse Style: Be ultra-concise (1-3 short sentences or tight bullets). Skip filler words."
            }
            AssistantTone.DETAILED ->
                "\nResponse Style: Give thorough, well-structured, step-by-step explanations with helpful examples."
            AssistantTone.FORMAL ->
                "\nResponse Style: Use a polite, respectful, formal professional tone suitable for business communication."
            AssistantTone.DEVELOPER ->
                "\nResponse Style: Be direct and technical. Prefer exact commands, clean code snippets, and concrete trade-offs."
        }
    }

    fun toneLabel(tone: AssistantTone, isUz: Boolean): String = when (tone) {
        AssistantTone.BALANCED -> if (isUz) "⚖️ Oddiy" else "⚖️ Balanced"
        AssistantTone.CONCISE -> if (isUz) "⚡ Juda qisqa" else "⚡ Concise"
        AssistantTone.DETAILED -> if (isUz) "🎓 Batafsil" else "🎓 Detailed"
        AssistantTone.FORMAL -> if (isUz) "💼 Rasmiy" else "💼 Formal"
        AssistantTone.DEVELOPER -> if (isUz) "💻 Dasturchi" else "💻 Developer"
    }

    fun fontScaleLabel(scale: ChatFontScale, isUz: Boolean): String = when (scale) {
        ChatFontScale.SMALL -> if (isUz) "Kichik" else "Small"
        ChatFontScale.NORMAL -> if (isUz) "O'rta" else "Normal"
        ChatFontScale.LARGE -> if (isUz) "Katta" else "Large"
    }

    fun filterBookmarkedMessages(
        messages: List<ChatMessageEntity>,
        query: String = ""
    ): List<ChatMessageEntity> {
        val q = query.trim().lowercase()
        return messages
            .asSequence()
            .filter { it.isBookmarked }
            .filter { q.isEmpty() || it.text.lowercase().contains(q) }
            .sortedByDescending { it.timestamp }
            .toList()
    }
}

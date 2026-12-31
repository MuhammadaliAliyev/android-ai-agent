package com.phoneagent.app.data

/**
 * Lightweight, zero-dependency 0-ms / 0-token Smart Response Cache (v5.9).
 * Caches standalone factual/translation/explanation replies for 24h (max 60 entries, LRU),
 * while automatically bypassing time-sensitive queries, device commands, quote replies,
 * context-dependent follow-ups, and explicit regenerate requests.
 */
object PromptResponseCache {

    const val MAX_ENTRIES = 60
    const val DEFAULT_TTL_MS = 24L * 60L * 60L * 1000L

    private data class CacheEntry(
        val response: String,
        val cachedAtMs: Long
    )

    private val entries = LinkedHashMap<String, CacheEntry>(MAX_ENTRIES + 4, 0.75f, true)

    private val TIME_OR_LIVE_KEYWORDS = listOf(
        "bugun", "hozir", "kecha", "ertaga", "ob-havo", "havo", "kurs", "dollar", "valyuta",
        "yangilik", "narx", "soat", "qancha bo'ldi", "today", "now", "yesterday", "tomorrow",
        "weather", "price", "news", "rate", "latest", "live", "current time", "right now"
    )

    private val DEVICE_ACTION_KEYWORDS = listOf(
        "och", "yoq", "o'chir", "qo'ng'iroq", "yubor", "yozib qo'y", "budilnik", "taymer",
        "open ", "launch ", "turn on", "turn off", "call ", "send ", "set alarm", "set timer",
        "screenshot", "ekran", "wi-fi", "wifi", "bluetooth", "flashlight", "chiroq"
    )

    private val CONTEXT_PRONOUN_STARTERS = listOf(
        "buni ", "uni ", "shuni ", "bundan ", "undan ", "oldingi", "yuqoridagi", "yana ",
        "davom et", "qisqaroq", "batafsilroq", "explain this", "explain that", "more details",
        "continue", "shorter", "translate it", "summarize it", "above"
    )

    fun normalizePrompt(prompt: String): String =
        prompt.trim().lowercase().replace(Regex("""\s+"""), " ")

    fun isCacheablePrompt(prompt: String, hasPriorContext: Boolean = false): Boolean {
        val norm = normalizePrompt(prompt)
        if (norm.length < 4 || norm.length > 400) return false
        if (norm.startsWith("oldingi xabardan iqtibos:") || norm.startsWith("quoted from previous message:")) {
            return false
        }
        if (TIME_OR_LIVE_KEYWORDS.any { norm.contains(it) }) return false
        if (DEVICE_ACTION_KEYWORDS.any { norm.contains(it) }) return false
        if (hasPriorContext && CONTEXT_PRONOUN_STARTERS.any { norm.contains(it) }) return false
        return true
    }

    fun buildKey(
        prompt: String,
        language: String,
        tone: String,
        persona: String = ""
    ): String {
        val normPrompt = normalizePrompt(prompt)
        val normPersona = persona.trim().lowercase().hashCode()
        return "${language.lowercase()}|${tone.uppercase()}|$normPersona|$normPrompt"
    }

    @Synchronized
    fun get(key: String, nowMs: Long = System.currentTimeMillis(), ttlMs: Long = DEFAULT_TTL_MS): String? {
        val entry = entries[key] ?: return null
        if (nowMs - entry.cachedAtMs > ttlMs) {
            entries.remove(key)
            return null
        }
        return entry.response
    }

    @Synchronized
    fun put(key: String, response: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = response.trim()
        if (clean.length < 2 || clean.length > 8000) return
        if (clean.startsWith("AI Error") || clean.startsWith("AI xatosi")) return
        entries[key] = CacheEntry(response = clean, cachedAtMs = nowMs)
        while (entries.size > MAX_ENTRIES) {
            val eldestKey = entries.entries.firstOrNull()?.key ?: break
            entries.remove(eldestKey)
        }
    }

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun clear() {
        entries.clear()
    }
}

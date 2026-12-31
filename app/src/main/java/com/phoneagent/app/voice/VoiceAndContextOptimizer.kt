package com.phoneagent.app.voice

import com.phoneagent.app.data.ChatMessageEntity

/**
 * Pure, dependency-free v5.0 helpers for:
 * 1. Streaming Sentence TTS ([StreamingSentenceExtractor]): extracts completed, speech-clean
 *    sentences incrementally from SSE streaming replies so TTS begins speaking immediately.
 * 2. Smart Context Compression ([SmartContextCompressor]): packs multi-turn conversation history
 *    into a tight character/token budget favoring recent turns for faster TTFT.
 */
class StreamingSentenceExtractor(
    private val minSentenceChars: Int = DEFAULT_MIN_SENTENCE_CHARS,
    private val minNewlineChars: Int = DEFAULT_MIN_NEWLINE_CHARS,
    private val maxTotalSpokenChars: Int = DEFAULT_MAX_SPOKEN_CHARS
) {
    private var consumedIndex: Int = 0
    private var totalSpokenChars: Int = 0
    private var insideCodeFence: Boolean = false
    private var reachedSourcesFooter: Boolean = false

    /**
     * Feeds the latest cumulative [fullText] from an SSE stream and returns any newly completed,
     * speech-sanitized sentences ready to enqueue into TTS immediately.
     */
    fun feed(fullText: String): List<String> {
        if (fullText.length <= consumedIndex || reachedSourcesFooter || totalSpokenChars >= maxTotalSpokenChars) {
            return emptyList()
        }

        val out = mutableListOf<String>()
        var cursor = consumedIndex

        while (cursor < fullText.length) {
            if (totalSpokenChars >= maxTotalSpokenChars) {
                consumedIndex = fullText.length
                break
            }

            // Detect sources footer (e.g. "### 🌐 Manbalar" / "### 🌐 Sources") and stop speaking there
            val sourcesIdx = findSourcesFooterStart(fullText, cursor)
            if (sourcesIdx != -1) {
                val beforeSources = fullText.substring(cursor, sourcesIdx)
                emitSanitized(beforeSources, out)
                reachedSourcesFooter = true
                consumedIndex = fullText.length
                break
            }

            // Skip over fenced code blocks (``` ... ```) so raw code isn't read aloud
            val fenceIdx = fullText.indexOf("```", cursor)
            if (insideCodeFence) {
                if (fenceIdx == -1) {
                    consumedIndex = fullText.length
                    break
                } else {
                    insideCodeFence = false
                    cursor = fenceIdx + 3
                    consumedIndex = cursor
                    continue
                }
            } else if (fenceIdx != -1) {
                val splitBeforeFence = findNextSplitPoint(fullText, cursor, fenceIdx)
                if (splitBeforeFence != -1) {
                    val chunk = fullText.substring(cursor, splitBeforeFence)
                    emitSanitized(chunk, out)
                    cursor = splitBeforeFence
                    consumedIndex = cursor
                    continue
                }
                // Flush prose immediately before the opening code fence
                val beforeFence = fullText.substring(cursor, fenceIdx)
                emitSanitized(beforeFence, out)
                insideCodeFence = true
                cursor = fenceIdx + 3
                consumedIndex = cursor
                continue
            }

            val splitIdx = findNextSplitPoint(fullText, cursor, fullText.length)
            if (splitIdx == -1) break

            val rawChunk = fullText.substring(cursor, splitIdx)
            emitSanitized(rawChunk, out)
            cursor = splitIdx
            consumedIndex = cursor
        }

        return out
    }

    /**
     * Flushes any trailing fragment once the SSE stream finishes.
     */
    fun flushRemaining(fullText: String): String? {
        if (reachedSourcesFooter || insideCodeFence || totalSpokenChars >= maxTotalSpokenChars) {
            consumedIndex = fullText.length
            return null
        }
        if (consumedIndex >= fullText.length) return null

        val rawTail = fullText.substring(consumedIndex)
        consumedIndex = fullText.length
        val clean = sanitizeForSpeech(rawTail)
        if (clean.isBlank()) return null

        val remainingBudget = (maxTotalSpokenChars - totalSpokenChars).coerceAtLeast(0)
        if (remainingBudget == 0) return null
        val bounded = clean.take(remainingBudget).trim()
        if (bounded.isBlank()) return null
        totalSpokenChars += bounded.length
        return bounded
    }

    private fun emitSanitized(raw: String, out: MutableList<String>) {
        val clean = sanitizeForSpeech(raw)
        if (clean.isBlank()) return
        val remainingBudget = (maxTotalSpokenChars - totalSpokenChars).coerceAtLeast(0)
        if (remainingBudget == 0) return
        val bounded = clean.take(remainingBudget).trim()
        if (bounded.isNotBlank()) {
            totalSpokenChars += bounded.length
            out.add(bounded)
        }
    }

    private fun findNextSplitPoint(text: String, start: Int, endExclusive: Int): Int {
        var i = start
        while (i < endExclusive) {
            val ch = text[i]
            val segLen = i - start + 1

            if (ch == '\n') {
                val isDoubleNewline = (i + 1 < endExclusive && text[i + 1] == '\n')
                if (segLen >= minNewlineChars || (isDoubleNewline && segLen >= 10)) {
                    return i + 1
                }
            } else if (ch == '.' || ch == '!' || ch == '?' || ch == '…') {
                val hasFollowingBoundary = (i + 1 < endExclusive && text[i + 1].isWhitespace())
                if (hasFollowingBoundary && segLen >= minSentenceChars) {
                    if (ch != '.' || !isNonTerminalPeriod(text, start, i)) {
                        return i + 1
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun isNonTerminalPeriod(text: String, segmentStart: Int, dotIdx: Int): Boolean {
        // Decimal or version number like 12.85 or v5.0 (followed by digit — already excluded by whitespace,
        // but check preceding digit for numbered list markers like "1. " or "2. ")
        val beforeDot = text.substring(segmentStart, dotIdx).trimStart()
        if (beforeDot.isEmpty()) return true
        // Numbered list prefix at start of line, e.g., "1." or "12."
        if (beforeDot.length <= 3 && beforeDot.all { it.isDigit() }) return true
        // Common abbreviations
        val lastTokenStart = text.lastIndexOfAny(charArrayOf(' ', '\n', '\t', '('), dotIdx - 1) + 1
        val token = text.substring(lastTokenStart.coerceAtLeast(segmentStart), dotIdx).lowercase()
        if (token in ABBREVIATIONS) return true
        // Single-letter initial like "A."
        if (token.length == 1 && token[0].isLetter()) return true
        return false
    }

    private fun findSourcesFooterStart(text: String, fromIndex: Int): Int {
        for (marker in SOURCES_MARKERS) {
            val idx = text.indexOf(marker, fromIndex, ignoreCase = true)
            if (idx != -1) return idx
        }
        return -1
    }

    companion object {
        const val DEFAULT_MIN_SENTENCE_CHARS = 18
        const val DEFAULT_MIN_NEWLINE_CHARS = 16
        const val DEFAULT_MAX_SPOKEN_CHARS = 900

        private val SOURCES_MARKERS = listOf(
            "### 🌐 Manbalar",
            "### 🌐 Sources",
            "### Manbalar",
            "### Sources"
        )

        private val ABBREVIATIONS = setOf(
            "mr", "mrs", "ms", "dr", "prof", "st", "jr", "sr", "vs", "etc",
            "e.g", "i.e", "mln", "mlrd", "ming", "tel", "sh", "t", "no"
        )

        private val FENCED_CODE_REGEX = Regex("```[\\s\\S]*?```")
        private val INLINE_CODE_REGEX = Regex("`([^`]*)`")
        private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\((https?://[^)]+)\\)")
        private val RAW_URL_REGEX = Regex("https?://\\S+")
        private val HEADING_OR_BULLET_REGEX = Regex("(?m)^\\s*(?:#{1,6}\\s+|[-*•]+\\s+)")
        private val EMPHASIS_REGEX = Regex("[*_~]+")
        private val WHITESPACE_REGEX = Regex("\\s+")

        /**
         * Strips Markdown formatting, URLs, code blocks, and source footers so TTS sounds natural.
         */
        fun sanitizeForSpeech(raw: String): String {
            if (raw.isBlank()) return ""
            var text = raw
            for (marker in SOURCES_MARKERS) {
                val idx = text.indexOf(marker, ignoreCase = true)
                if (idx != -1) {
                    text = text.substring(0, idx)
                }
            }
            text = FENCED_CODE_REGEX.replace(text, " ")
            text = MARKDOWN_LINK_REGEX.replace(text, "$1")
            text = RAW_URL_REGEX.replace(text, "")
            text = INLINE_CODE_REGEX.replace(text, "$1")
            text = HEADING_OR_BULLET_REGEX.replace(text, "")
            text = EMPHASIS_REGEX.replace(text, "")
            text = WHITESPACE_REGEX.replace(text, " ").trim()
            return text
        }
    }
}

/**
 * Budget-aware multi-turn conversation history compressor (v5.0).
 * Preserves full detail for the newest turns while compressing earlier turns into crisp 1-line
 * summaries so prompts stay lean and Time-To-First-Token (TTFT) stays fast.
 */
object SmartContextCompressor {
    private val FENCED_CODE_REGEX = Regex("```[\\s\\S]*?```")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val SOURCES_MARKERS = listOf("### 🌐 Manbalar", "### 🌐 Sources")

    fun buildCompactHistory(
        messages: List<ChatMessageEntity>,
        maxTotalChars: Int = 1400,
        recentFullTurns: Int = 4,
        maxOlderTurns: Int = 4
    ): String {
        val valid = messages.filter { it.text.isNotBlank() }
        if (valid.isEmpty() || maxTotalChars <= 0) return ""

        val window = valid.takeLast((recentFullTurns + maxOlderTurns).coerceAtLeast(1))
        val splitBoundary = (window.size - recentFullTurns).coerceAtLeast(0)

        // Format each message with higher detail for recent turns and compact 1-line form for older turns
        val formatted = window.mapIndexed { idx, msg ->
            val role = if (msg.isUser) "User" else "Assistant"
            val isRecent = idx >= splitBoundary
            val perMsgCap = if (isRecent) 260 else 95
            val body = cleanForContext(msg.text, perMsgCap)
            if (body.isBlank()) "" else "$role: $body"
        }.filter { it.isNotBlank() }

        if (formatted.isEmpty()) return ""

        // Pack newest-first within maxTotalChars budget, then restore chronological order
        val selectedReversed = mutableListOf<String>()
        var usedChars = 0
        for (line in formatted.asReversed()) {
            val needed = line.length + if (selectedReversed.isEmpty()) 0 else 1
            if (usedChars + needed <= maxTotalChars) {
                selectedReversed.add(line)
                usedChars += needed
            } else if (selectedReversed.isEmpty()) {
                selectedReversed.add(line.take(maxTotalChars))
                break
            } else {
                break
            }
        }
        return selectedReversed.asReversed().joinToString("\n")
    }

    internal fun cleanForContext(raw: String, maxChars: Int): String {
        var text = raw.trim()
        for (marker in SOURCES_MARKERS) {
            val idx = text.indexOf(marker, ignoreCase = true)
            if (idx != -1) {
                text = text.substring(0, idx).trim()
            }
        }
        text = FENCED_CODE_REGEX.replace(text, "[code]")
        text = WHITESPACE_REGEX.replace(text, " ").trim()
        if (text.length <= maxChars) return text
        return text.take((maxChars - 1).coerceAtLeast(1)).trimEnd() + "…"
    }
}

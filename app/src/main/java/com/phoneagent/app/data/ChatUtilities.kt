package com.phoneagent.app.data

import com.phoneagent.app.agent.ChatMessage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatSearchHit(
    val messageId: Long,
    val threadId: Long,
    val threadTitle: String,
    val isUser: Boolean,
    val snippet: String,
    val timestamp: Long
)

/**
 * Pure utility functions for v4.5 daily chat productivity:
 * - Smart auto-titling for chat threads
 * - Cross-thread keyword search with contextual snippets
 * - Clean Markdown conversation export
 * - Prompt resolution for 1-tap assistant reply regeneration
 */
object ChatUtilities {

    private val LEADING_FILLER_REGEX = Regex(
        pattern = """^(?:assalomu\s+alaykum|salom|hey|hello|hi|iltimos|please|menga|men\s+uchun|can\s+you|could\s+you)[\s,!.:;-]+""",
        option = RegexOption.IGNORE_CASE
    )
    private val MARKDOWN_NOISE_REGEX = Regex("""[*_`#>~]+""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    /**
     * Generates a concise, readable chat thread title from the first user message.
     */
    fun generateSmartThreadTitle(rawMessage: String, maxLen: Int = 40): String {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty()) return ""

        // Handle attachment-prefixed messages: "📎 report.pdf (3 pages)\nSummarize this"
        val lines = trimmed.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val baseLine = if (lines.size >= 2 && lines.first().startsWith("📎")) {
            lines.drop(1).joinToString(" ")
        } else {
            lines.joinToString(" ")
        }

        // Remove leading read-only Screen Q&A icon if present
        var cleaned = baseLine.removePrefix("👁").trim()

        // Strip common conversational greeting / filler prefix only when enough meaning remains
        val withoutFiller = LEADING_FILLER_REGEX.replaceFirst(cleaned, "").trim()
        if (withoutFiller.length >= 6) {
            cleaned = withoutFiller
        }

        // Clean markdown noise and collapse whitespace
        cleaned = MARKDOWN_NOISE_REGEX.replace(cleaned, " ")
        cleaned = WHITESPACE_REGEX.replace(cleaned, " ").trim()
        cleaned = cleaned.trimEnd('?', '.', '!', ':', ';', ',')

        if (cleaned.isEmpty()) {
            return trimmed.take(maxLen)
        }

        // Capitalize first letter cleanly
        cleaned = cleaned.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
        }

        if (cleaned.length <= maxLen) return cleaned

        // Truncate cleanly on a word boundary when possible
        val cut = cleaned.take(maxLen - 1)
        val lastSpace = cut.lastIndexOf(' ')
        val bounded = if (lastSpace >= maxLen / 2) cut.substring(0, lastSpace) else cut
        return bounded.trimEnd(' ', ',', '-', ':') + "…"
    }

    /**
     * Searches messages across all chat threads using case-insensitive multi-token matching.
     * Matches against message content and/or thread title, returning newest hits first.
     */
    fun searchChatMessages(
        messages: List<ChatMessageEntity>,
        threads: List<ChatThread>,
        query: String,
        maxResults: Int = 40
    ): List<ChatSearchHit> {
        val tokens = query.trim()
            .split(WHITESPACE_REGEX)
            .map { it.lowercase(Locale.getDefault()) }
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()

        val threadMap = threads.associateBy { it.id }

        return messages
            .asSequence()
            .sortedByDescending { it.timestamp }
            .mapNotNull { msg ->
                val threadTitle = threadMap[msg.threadId]?.title ?: "Asosiy suhbat"
                val searchable = "${msg.text}\n$threadTitle".lowercase(Locale.getDefault())
                if (tokens.all { token -> searchable.contains(token) }) {
                    ChatSearchHit(
                        messageId = msg.id,
                        threadId = msg.threadId,
                        threadTitle = threadTitle,
                        isUser = msg.isUser,
                        snippet = buildSnippet(msg.text, tokens.first()),
                        timestamp = msg.timestamp
                    )
                } else {
                    null
                }
            }
            .take(maxResults)
            .toList()
    }

    internal fun buildSnippet(text: String, primaryToken: String, maxLen: Int = 110): String {
        val singleLine = WHITESPACE_REGEX.replace(text.trim(), " ")
        if (singleLine.length <= maxLen) return singleLine

        val matchIdx = singleLine.lowercase(Locale.getDefault()).indexOf(primaryToken)
        if (matchIdx < 0) {
            return singleLine.take(maxLen - 1).trimEnd() + "…"
        }

        val start = (matchIdx - 28).coerceAtLeast(0)
        val end = (start + maxLen).coerceAtMost(singleLine.length)
        val core = singleLine.substring(start, end).trim()
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < singleLine.length) "…" else ""
        return "$prefix$core$suffix"
    }

    /**
     * Exports a conversation thread into clean, shareable Markdown text.
     */
    fun exportConversationAsMarkdown(
        threadTitle: String,
        messages: List<ChatMessage>,
        isUz: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val title = threadTitle.trim().ifBlank { if (isUz) "Suhbat" else "Conversation" }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val userLabel = if (isUz) "Siz" else "You"
        val assistantLabel = "PhoneAgent AI"

        return buildString {
            appendLine("# $title")
            if (isUz) {
                appendLine("_Eksport qilindi: ${dateFmt.format(Date(nowMillis))} • ${messages.size} ta xabar_")
            } else {
                appendLine("_Exported: ${dateFmt.format(Date(nowMillis))} • ${messages.size} messages_")
            }
            appendLine()
            if (messages.isEmpty()) {
                appendLine(if (isUz) "_Suhbat bo'sh._" else "_No messages._")
            } else {
                messages.forEachIndexed { idx, msg ->
                    val role = if (msg.isUser) "👤 **$userLabel**" else "✦ **$assistantLabel**"
                    val time = timeFmt.format(Date(msg.timestamp))
                    val steps = if (!msg.isUser && msg.stepsExecuted > 0) {
                        if (isUz) " • ${msg.stepsExecuted} qadam" else " • ${msg.stepsExecuted} steps"
                    } else ""
                    appendLine("### $role ($time$steps)")
                    appendLine(msg.text.trim())
                    if (idx < messages.lastIndex) {
                        appendLine()
                        appendLine("---")
                        appendLine()
                    }
                }
            }
        }.trimEnd()
    }

    /**
     * Given an assistant message ID in the active conversation, finds the immediately preceding
     * user message so Regenerate can cleanly replace and re-run that turn.
     */
    fun findPromptForAssistantMessage(
        messages: List<ChatMessage>,
        assistantMessageId: Long
    ): Pair<Long, String>? {
        val assistantIdx = messages.indexOfFirst { it.id == assistantMessageId && !it.isUser }
        if (assistantIdx <= 0) return null
        for (i in (assistantIdx - 1) downTo 0) {
            val candidate = messages[i]
            if (candidate.isUser && candidate.text.isNotBlank()) {
                return candidate.id to stripDisplayPrefix(candidate.text)
            }
        }
        return null
    }

    internal fun stripDisplayPrefix(rawUserText: String): String {
        val trimmed = rawUserText.trim()
        if (trimmed.startsWith("👁")) {
            return trimmed.removePrefix("👁").trim()
        }
        if (trimmed.startsWith("📎")) {
            val nl = trimmed.indexOf('\n')
            if (nl >= 0 && nl + 1 < trimmed.length) {
                return trimmed.substring(nl + 1).trim()
            }
        }
        return trimmed
    }
}

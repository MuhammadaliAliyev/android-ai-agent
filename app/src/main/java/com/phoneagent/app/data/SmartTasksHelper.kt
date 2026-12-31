package com.phoneagent.app.data

data class ChecklistMatch(
    val lineIndex: Int,
    val isChecked: Boolean,
    val text: String
)

enum class ClipboardContentKind {
    URL,
    CODE,
    MATH,
    TEXT
}

enum class ClipboardAction {
    TRANSLATE,
    SUMMARIZE,
    EXPLAIN
}

data class ClipboardSuggestion(
    val rawText: String,
    val preview: String,
    val kind: ClipboardContentKind
)

/**
 * Pure v5.8 helpers for:
 * 1. Interactive Markdown checkboxes (`- [ ]` / `- [x]`) parsing & line toggling.
 * 2. Quote & Ask prompt composition ("↩️ Xabardan iqtibos").
 * 3. Privacy-safe Smart Clipboard Assistant classification & prompt building.
 */
object SmartTasksHelper {

    private val CHECKBOX_LINE_REGEX = Regex("""^(\s*(?:[-*•]|\d+\.)\s*)\[([ xX])](\s+.+)$""")

    private val SENSITIVE_CLIPBOARD_REGEXES = listOf(
        Regex("""\b\d{4}[\s-]?\d{4}[\s-]?\d{4}[\s-]?\d{4}\b"""), // 16-digit card number
        Regex("""\b(?:sk-[A-Za-z0-9_-]{12,}|AIza[A-Za-z0-9_-]{16,}|ghp_[A-Za-z0-9]{16,})\b"""), // API tokens
        Regex("""(?i)(?:password|parol|secret|bearer|otp|pin)\s*[:=]\s*\S+""")
    )

    fun extractChecklistItems(markdown: String): List<ChecklistMatch> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.replace("\r\n", "\n").split("\n")
        val results = mutableListOf<ChecklistMatch>()
        var inCodeBlock = false
        for (idx in lines.indices) {
            val line = lines[idx]
            if (line.trimStart().startsWith("```")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (inCodeBlock) continue
            val m = CHECKBOX_LINE_REGEX.matchEntire(line) ?: continue
            val mark = m.groupValues[2]
            val itemText = m.groupValues[3].trim()
            if (itemText.isNotEmpty()) {
                results.add(
                    ChecklistMatch(
                        lineIndex = idx,
                        isChecked = mark.equals("x", ignoreCase = true),
                        text = itemText
                    )
                )
            }
        }
        return results
    }

    fun extractPendingChecklistTitles(markdown: String): List<String> =
        extractChecklistItems(markdown)
            .filterNot { it.isChecked }
            .map { it.text }
            .distinctBy { it.lowercase() }

    fun toggleCheckboxAtLine(markdown: String, targetLineIndex: Int): String {
        val normalized = markdown.replace("\r\n", "\n")
        val lines = normalized.split("\n").toMutableList()
        if (targetLineIndex !in lines.indices) return markdown
        val match = CHECKBOX_LINE_REGEX.matchEntire(lines[targetLineIndex]) ?: return markdown
        val prefix = match.groupValues[1]
        val wasChecked = match.groupValues[2].equals("x", ignoreCase = true)
        val suffix = match.groupValues[3]
        val nextMark = if (wasChecked) " " else "x"
        lines[targetLineIndex] = "$prefix[$nextMark]$suffix"
        return lines.joinToString("\n")
    }

    fun buildQuotedPrompt(quotedText: String, userQuestion: String, isUz: Boolean): String {
        val snippet = quotedText
            .replace("\r\n", "\n")
            .trim()
            .take(450)
            .lines()
            .joinToString("\n") { "> $it" }
        val question = userQuestion.trim()
        return if (isUz) {
            "Oldingi xabardan iqtibos:\n$snippet\n\nSavolim: $question"
        } else {
            "Quoted from previous message:\n$snippet\n\nQuestion: $question"
        }
    }

    fun quotePreview(rawText: String, maxChars: Int = 72): String {
        val singleLine = rawText.replace(Regex("""\s+"""), " ").trim()
        return if (singleLine.length <= maxChars) singleLine else singleLine.take(maxChars - 1).trimEnd() + "…"
    }

    fun detectClipboardSuggestion(
        rawText: String?,
        lastDismissed: String?
    ): ClipboardSuggestion? {
        val clean = rawText?.trim().orEmpty()
        if (clean.length < 8 || clean.length > 1200) return null
        if (!lastDismissed.isNullOrBlank() && clean == lastDismissed.trim()) return null
        // Never suggest on purely numeric strings (OTP / phone numbers / PINs)
        if (clean.all { it.isDigit() || it == '+' || it == '-' || it == ' ' }) return null
        if (SENSITIVE_CLIPBOARD_REGEXES.any { it.containsMatchIn(clean) }) return null

        val lower = clean.lowercase()
        val kind = when {
            lower.startsWith("http://") || lower.startsWith("https://") -> ClipboardContentKind.URL
            clean.any { it.isDigit() } &&
                clean.any { it in "+-*/%^=" } &&
                clean.length <= 64 &&
                !clean.contains('\n') -> ClipboardContentKind.MATH
            clean.contains("```") ||
                clean.contains("fun ") ||
                clean.contains("def ") ||
                clean.contains("class ") ||
                clean.contains("const ") ||
                clean.contains("import ") ||
                (clean.contains('{') && clean.contains('}')) -> ClipboardContentKind.CODE
            else -> ClipboardContentKind.TEXT
        }

        return ClipboardSuggestion(
            rawText = clean,
            preview = quotePreview(clean, maxChars = 54),
            kind = kind
        )
    }

    fun buildClipboardPrompt(
        suggestion: ClipboardSuggestion,
        action: ClipboardAction,
        isUz: Boolean
    ): String {
        return when (action) {
            ClipboardAction.TRANSLATE -> if (isUz) {
                "Quyidagi matnni tabiiy va tushunarli qilib tarjima qil (agar o'zbekcha bo'lsa ingliz tiliga, boshqa tilda bo'lsa o'zbek tiliga):\n\n${suggestion.rawText}"
            } else {
                "Translate the following text naturally (to English, or to Uzbek if already English):\n\n${suggestion.rawText}"
            }
            ClipboardAction.SUMMARIZE -> if (isUz) {
                "Quyidagi matnni 3–5 punktda qisqa va aniq xulosa qilib ber:\n\n${suggestion.rawText}"
            } else {
                "Summarize the following text into 3–5 crisp bullet points:\n\n${suggestion.rawText}"
            }
            ClipboardAction.EXPLAIN -> if (isUz) {
                "Quyidagini sodda va tushunarli tilda tushuntirib ber:\n\n${suggestion.rawText}"
            } else {
                "Explain the following clearly and concisely:\n\n${suggestion.rawText}"
            }
        }
    }
}

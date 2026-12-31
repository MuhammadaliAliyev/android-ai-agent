package com.phoneagent.app.data

data class FollowUpChip(
    val label: String,
    val prompt: String
)

/**
 * Pure 0-ms, 0-token contextual follow-up suggestion generator (v5.4).
 * Inspects the latest assistant reply locally and surfaces up to 3 high-signal 1-tap next actions
 * without making any extra LLM API calls.
 */
object SmartFollowUpGenerator {

    private val TABLE_SEP_REGEX = Regex("""\|?\s*:?-{3,}:?\s*\|""")

    fun suggest(assistantReply: String, isUz: Boolean): List<FollowUpChip> {
        val text = assistantReply.trim()
        // Skip trivial 1-line confirmations & offline calculator outputs
        if (text.length < 24 || text.startsWith("🧮")) return emptyList()

        val hasCode = text.contains("```")
        val hasTable = TABLE_SEP_REGEX.containsMatchIn(text)
        val hasSources = text.contains("### 🌐 Manbalar", ignoreCase = true) ||
            text.contains("### 🌐 Sources", ignoreCase = true)
        val isLong = text.length >= 320

        return when {
            hasCode -> if (isUz) {
                listOf(
                    FollowUpChip("🔍 Kodni tushuntir", "Yuqoridagi kodni sodda qilib qadam-baqadam tushuntirib ber."),
                    FollowUpChip("⚡ Qisqaroq yoz", "Yuqoridagi kodni yanada ixcham va toza qilib yozib ber."),
                    FollowUpChip("🧪 Test yoz", "Yuqoridagi kod uchun asosiy unit-test yozib ber.")
                )
            } else {
                listOf(
                    FollowUpChip("🔍 Explain code", "Explain the code above step by step simply."),
                    FollowUpChip("⚡ Simplify", "Rewrite the code above to be cleaner and shorter."),
                    FollowUpChip("🧪 Write tests", "Write focused unit tests for the code above.")
                )
            }

            hasTable -> if (isUz) {
                listOf(
                    FollowUpChip("📝 Qisqa xulosa", "Jadvaldan eng muhim 3 ta xulosani chiqarib ber."),
                    FollowUpChip("💡 Eng yaxshisi", "Ushbu jadval bo'yicha eng optimal variantni tavsiya qil."),
                    FollowUpChip("📤 Xabar qilib yoz", "Ushbu ma'lumotni Telegramda yuborish uchun qisqa xabar qilib tayyorla.")
                )
            } else {
                listOf(
                    FollowUpChip("📝 Summarize", "Give the top 3 takeaways from the table above."),
                    FollowUpChip("💡 Best option", "Recommend the best choice from the table and why."),
                    FollowUpChip("📤 Draft message", "Turn this comparison into a concise message I can share.")
                )
            }

            hasSources -> if (isUz) {
                listOf(
                    FollowUpChip("📝 3 qator xulosa", "Yuqoridagi ma'lumotni 3 qatorga qisqartirib ber."),
                    FollowUpChip("🎓 Batafsilroq", "Bu mavzu bo'yicha yana batafsilroq ma'lumot ber."),
                    FollowUpChip("❓ Keyingi qadam", "Bu bo'yicha qanday amaliy qadam tashlashni maslahat berasan?")
                )
            } else {
                listOf(
                    FollowUpChip("📝 3-line summary", "Summarize the findings above in 3 crisp lines."),
                    FollowUpChip("🎓 Go deeper", "Provide more detail on this topic."),
                    FollowUpChip("❓ Next step", "What practical next step do you recommend?")
                )
            }

            isLong -> if (isUz) {
                listOf(
                    FollowUpChip("📝 3 qator xulosa", "Yuqoridagi javobni eng muhim 3 qatorga qisqartirib ber."),
                    FollowUpChip("📋 Asosiy punktlar", "Yuqoridagi fikrlarni qisqa ro'yxat (bullet) shaklida ber."),
                    FollowUpChip("🇺🇸 Inglizchaga", "Yuqoridagi matnni tabiiy ingliz tiliga tarjima qilib ber.")
                )
            } else {
                listOf(
                    FollowUpChip("📝 3-line summary", "Summarize your reply above in 3 concise lines."),
                    FollowUpChip("📋 Key bullets", "Convert the reply above into short actionable bullet points."),
                    FollowUpChip("🇺🇿 To Uzbek", "Translate your reply above naturally into Uzbek.")
                )
            }

            else -> if (isUz) {
                listOf(
                    FollowUpChip("🎓 Batafsilroq", "Buni misollar bilan yanada batafsilroq tushuntirib ber."),
                    FollowUpChip("💡 Misol keltir", "Bunga hayotiy va aniq misol keltirib ber."),
                    FollowUpChip("⚡ Qisqartir", "Buni 1-2 gapda juda qisqa qilib aytib ber.")
                )
            } else {
                listOf(
                    FollowUpChip("🎓 More details", "Explain this in more detail with clear steps."),
                    FollowUpChip("💡 Give example", "Give a concrete real-world example of this."),
                    FollowUpChip("⚡ Make shorter", "Condense that into 1-2 crisp sentences.")
                )
            }
        }
    }
}

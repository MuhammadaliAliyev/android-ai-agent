package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SmartFollowUpGenerator
import com.phoneagent.app.ui.screens.MarkdownBlock
import com.phoneagent.app.ui.screens.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MarkdownFollowUpsAndDraftsV54Test {

    @Test
    fun markdownParser_parsesTablesWithNormalizedColumnsAndSurroundingText() {
        val md = """
            Valyuta kurslari:

            | Valyuta | Kurs (UZS) | Izoh |
            | --- | :---: | ---: |
            | USD | 12 850 | Barqaror |
            | EUR | 13 920 |

            Manba: Markaziy bank.
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(md)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Paragraph)
        val table = blocks[1] as MarkdownBlock.Table
        assertEquals(listOf("Valyuta", "Kurs (UZS)", "Izoh"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("USD", "12 850", "Barqaror"), table.rows[0])
        assertEquals(listOf("EUR", "13 920", ""), table.rows[1])
        assertTrue(blocks[2] is MarkdownBlock.Paragraph)
    }

    @Test
    fun markdownParser_parseInlineCreatesClickableLinkAnnotationsForMarkdownAndBareUrls() {
        val input = "Batafsil [Google AI](https://ai.google.dev) va https://example.com/docs."
        val annotated = MarkdownParser.parseInline(input, codeBg = Color.LightGray, linkColor = Color.Blue)

        assertTrue(annotated.text.contains("Google AI"))
        assertTrue(annotated.text.contains("https://example.com/docs."))
        val links = annotated.getLinkAnnotations(0, annotated.length)
        assertEquals(2, links.size)
        val urls = links.map { (it.item as LinkAnnotation.Url).url }
        assertEquals(listOf("https://ai.google.dev", "https://example.com/docs"), urls)
    }

    @Test
    fun smartFollowUpGenerator_adaptsSuggestionsToReplyTypeAndSkipsTrivialConfirmations() {
        // Trivial confirmation & calculator -> empty
        assertTrue(SmartFollowUpGenerator.suggest("Chiroq yoqildi!", isUz = true).isEmpty())
        assertTrue(SmartFollowUpGenerator.suggest("🧮 `12 * 5` = **60**", isUz = true).isEmpty())

        // Code reply -> code-focused actions
        val codeChips = SmartFollowUpGenerator.suggest(
            "Mana funksiya:\n```kotlin\nfun sum(a: Int, b: Int) = a + b\n```",
            isUz = true
        )
        assertEquals(3, codeChips.size)
        assertTrue(codeChips.any { it.label.contains("tushuntir", ignoreCase = true) })

        // Table reply -> table-focused actions
        val tableChips = SmartFollowUpGenerator.suggest(
            "| Model | Tezlik |\n| --- | --- |\n| Flash | Juda tez |",
            isUz = false
        )
        assertEquals(3, tableChips.size)
        assertTrue(tableChips.any { it.label.contains("Best", ignoreCase = true) })

        // Long text reply -> summary / bullets / translation
        val longChips = SmartFollowUpGenerator.suggest("a".repeat(360), isUz = true)
        assertEquals(3, longChips.size)
        assertTrue(longChips.any { it.label.contains("3 qator", ignoreCase = true) })
    }

    @Test
    fun settingsRepository_persistsPerThreadDraftsAndCleansUpOnThreadDelete() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v54_drafts_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        val mainId = repo.activeThreadId.value
        val second = repo.createThread("Ingliz tili")

        repo.saveThreadDraft(mainId, "Salom, menga reja tuzib ber")
        repo.saveThreadDraft(second.id, "Translate this paragraph")

        val reloaded = SettingsRepository(prefs)
        assertEquals("Salom, menga reja tuzib ber", reloaded.getThreadDraft(mainId))
        assertEquals("Translate this paragraph", reloaded.getThreadDraft(second.id))

        // Clearing draft removes it cleanly
        reloaded.saveThreadDraft(mainId, "   ")
        assertEquals("", reloaded.getThreadDraft(mainId))

        // Deleting a thread cleans up its draft
        reloaded.deleteThread(second.id)
        assertEquals("", reloaded.getThreadDraft(second.id))
    }
}

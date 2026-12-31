package com.phoneagent.app

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.AttachmentKind
import com.phoneagent.app.data.AttachmentProcessor
import com.phoneagent.app.data.ChatAttachment
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.PromptResponseCache
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.screens.MarkdownBlock
import com.phoneagent.app.ui.screens.MarkdownChatText
import com.phoneagent.app.ui.screens.MarkdownParser
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MultiAttachCsvCacheV59Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        PromptResponseCache.clear()
    }

    @After
    fun tearDown() {
        PromptResponseCache.clear()
    }

    @Test
    fun promptResponseCache_filtersLiveDeviceContextPromptsAndHonorsTtlAndLruCap() {
        // Standalone factual / translation prompts are cacheable
        assertTrue(PromptResponseCache.isCacheablePrompt("Kotlin coroutines nima?"))
        assertTrue(PromptResponseCache.isCacheablePrompt("Translate 'hello world' to Uzbek"))

        // Time-sensitive, device action, quote, and context-dependent follow-ups are bypassed
        assertFalse(PromptResponseCache.isCacheablePrompt("Bugun dollar kursi qancha?"))
        assertFalse(PromptResponseCache.isCacheablePrompt("What is the weather right now?"))
        assertFalse(PromptResponseCache.isCacheablePrompt("Chiroqni yoq"))
        assertFalse(PromptResponseCache.isCacheablePrompt("Open YouTube"))
        assertFalse(PromptResponseCache.isCacheablePrompt("Oldingi xabardan iqtibos:\n> test\n\nSavolim: nima?"))
        assertFalse(PromptResponseCache.isCacheablePrompt("Buni qisqaroq tushuntir", hasPriorContext = true))
        assertFalse(PromptResponseCache.isCacheablePrompt("hi"))

        // Key differentiates language, tone, and persona
        val k1 = PromptResponseCache.buildKey("Kotlin nima?", "uz", "BALANCED", "")
        val k2 = PromptResponseCache.buildKey("Kotlin nima?", "uz", "CONCISE", "")
        val k3 = PromptResponseCache.buildKey("Kotlin nima?", "uz", "BALANCED", "Senior Dev")
        assertTrue(k1 != k2 && k1 != k3)

        // TTL expiration
        val t0 = 1_000_000L
        PromptResponseCache.put(k1, "Kotlin — zamonaviy til.", nowMs = t0)
        assertEquals("Kotlin — zamonaviy til.", PromptResponseCache.get(k1, nowMs = t0 + 1000L))
        assertNull(PromptResponseCache.get(k1, nowMs = t0 + PromptResponseCache.DEFAULT_TTL_MS + 1L))

        // Error responses are never cached
        PromptResponseCache.put("err_key", "AI xatosi: Timeout")
        assertNull(PromptResponseCache.get("err_key"))

        // LRU cap bounded to MAX_ENTRIES
        for (i in 1..(PromptResponseCache.MAX_ENTRIES + 15)) {
            PromptResponseCache.put("k_$i", "Answer #$i")
        }
        assertEquals(PromptResponseCache.MAX_ENTRIES, PromptResponseCache.size())
    }

    @Test
    fun orchestrator_servesRepeatedStandalonePromptFromCacheAndBypassesOnRegenerate() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v59_cache_orch_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)
        repo.update {
            it.copy(
                language = "uz",
                streamingChatEnabled = false,
                voiceOutputEnabled = false,
                instantLocalCommandsEnabled = false,
                responseCacheEnabled = true
            )
        }
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long = 1L
            override fun observeAll(): Flow<List<ChatMessageEntity>> = MutableStateFlow(emptyList())
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = emptyList()
            override suspend fun clearAll() {}
            override suspend fun deleteByThread(threadId: Long) {}
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
            override suspend fun updateText(messageId: Long, newText: String) {}
        }
        val logDao = object : ActionLogDao {
            override suspend fun insert(log: ActionLogEntity) {}
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun clearAll() {}
        }

        var llmCallCount = 0
        val fakeProvider = object : LlmProvider {
            override val name: String = "CacheTestLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                llmCallCount++
                return Result.success(
                    """{"thought":"ok","action":"chat","params":{},"is_done":true,"message":"Javob #$llmCallCount: Fotosintez bu o'simliklarning yorug'lik energiyasini oziqaga aylantirishi."}"""
                )
            }
        }
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), any()) } returns fakeProvider
        }
        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            settingsRepo = repo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk(relaxed = true),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        // 1st call hits LLM and populates cache
        val first = orchestrator.runTask("Fotosintez nima?")
        assertEquals(1, llmCallCount)
        assertTrue(first.contains("Javob #1"))

        // 2nd identical call returns from 0-ms cache WITHOUT calling LLM
        val second = orchestrator.runTask("  fotosintez   nima? ")
        assertEquals(1, llmCallCount)
        assertEquals(first, second)

        // 3rd call with bypassCache = true (Regenerate) hits LLM for a fresh answer
        val refreshed = orchestrator.runTask("Fotosintez nima?", bypassCache = true)
        assertEquals(2, llmCallCount)
        assertTrue(refreshed.contains("Javob #2"))
    }

    @Test
    fun attachmentProcessor_combinesMultipleImagesAndDocsAndCapsAtThree() {
        val bmp1 = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val bmp2 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val b64One = AttachmentProcessor.encodeBitmapToBase64Jpeg(bmp1)
        val b64Two = AttachmentProcessor.encodeBitmapToBase64Jpeg(bmp2)
        bmp1.recycle()
        bmp2.recycle()

        val att1 = ChatAttachment("chek_1.jpg", "image/jpeg", AttachmentKind.IMAGE, imageBase64Jpeg = b64One)
        val att2 = ChatAttachment("chek_2.jpg", "image/jpeg", AttachmentKind.IMAGE, imageBase64Jpeg = b64Two)
        val att3 = ChatAttachment("izoh.txt", "text/plain", AttachmentKind.TEXT, extractedText = "Umumiy byudjet 500 ming")
        val att4 = ChatAttachment("ortiqcha.txt", "text/plain", AttachmentKind.TEXT, extractedText = "Should be ignored")

        assertNull(AttachmentProcessor.combineAttachments(emptyList()))
        assertEquals(att1, AttachmentProcessor.combineAttachments(listOf(att1)))

        val combined = AttachmentProcessor.combineAttachments(listOf(att1, att2, att3, att4))
        assertNotNull(combined)
        assertEquals(AttachmentKind.IMAGE, combined!!.kind)
        assertEquals("3 items", combined.pageInfo)
        assertTrue(combined.displayName.startsWith("3 files:"))
        assertFalse(combined.displayName.contains("ortiqcha.txt"))
        assertFalse(combined.imageBase64Jpeg.isNullOrBlank())
        assertTrue(combined.extractedText.orEmpty().contains("Panel #1: chek_1.jpg"))
        assertTrue(combined.extractedText.orEmpty().contains("Panel #2: chek_2.jpg"))
        assertTrue(combined.extractedText.orEmpty().contains("Umumiy byudjet 500 ming"))
        assertFalse(combined.extractedText.orEmpty().contains("Should be ignored"))
    }

    @Test
    fun markdownParser_convertsTablesToRfc4180CsvWithEscaping() {
        val table = MarkdownBlock.Table(
            headers = listOf("Mahsulot", "Narx, so'm", "Izoh"),
            rows = listOf(
                listOf("Olma", "12,000", """"Yangi" hosil"""),
                listOf("Non", "4000", "Issiq")
            )
        )
        val csv = MarkdownParser.tableToCsv(table)
        val expected = "Mahsulot,\"Narx, so'm\",Izoh\nOlma,\"12,000\",\"\"\"Yangi\"\" hosil\"\nNon,4000,Issiq"
        assertEquals(expected, csv)
    }

    @Test
    fun settingsRepository_persistsResponseCacheEnabledToggle() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "v59_prefs_${System.nanoTime()}"
        val repo = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertTrue(repo.settings.value.responseCacheEnabled)

        repo.update { it.copy(responseCacheEnabled = false) }
        val reloaded = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertFalse(reloaded.settings.value.responseCacheEnabled)
    }

    @Test
    fun composeUi_rendersTableCsvCopyAndCodeCopyButtonsAndCopiesToClipboard() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val markdown = """
            | Ism | Ball |
            | --- | --- |
            | Ali | 95 |
            | Vali | 88 |

            ```kotlin
            fun sum(a: Int, b: Int) = a + b
            ```
        """.trimIndent()

        composeRule.setContent {
            PhoneAgentTheme {
                MarkdownChatText(
                    text = markdown,
                    textColor = ComposeColor.Black
                )
            }
        }
        composeRule.waitForIdle()

        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        composeRule.onNodeWithTag("copy_table_csv_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val copiedCsv = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertEquals("Ism,Ball\nAli,95\nVali,88", copiedCsv)

        composeRule.onNodeWithTag("copy_code_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val copiedCode = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertEquals("fun sum(a: Int, b: Int) = a + b", copiedCode)
    }
}

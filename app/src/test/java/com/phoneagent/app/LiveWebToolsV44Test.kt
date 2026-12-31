package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.system.LiveWebTools
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveWebToolsV44Test {

    @After
    fun tearDown() {
        LiveWebTools.testFetcherOverride = null
    }

    @Test
    fun ssrfGuardBlocksPrivateAndLocalHostsWhileAllowingPublicUrls() {
        assertEquals("https://kun.uz/news", LiveWebTools.normalizeAndValidatePublicUrl("kun.uz/news"))
        assertEquals("https://example.com", LiveWebTools.normalizeAndValidatePublicUrl("https://example.com"))

        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("http://localhost:8080/admin"))
        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("http://127.0.0.1/secret"))
        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("http://192.168.1.1/router"))
        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("http://10.0.0.5/internal"))
        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("http://169.254.169.254/latest/meta-data"))
        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("file:///etc/passwd"))
        assertNull(LiveWebTools.normalizeAndValidatePublicUrl("javascript:alert(1)"))
    }

    @Test
    fun extractsReadableHtmlAndRedactsSensitivePatterns() {
        val html = """
            <html>
              <head>
                <title>Test &amp; News</title>
                <style>body { color: red; }</style>
                <script>alert('xss')</script>
              </head>
              <body>
                <h1>Salom Dunyo</h1>
                <p>Karta raqam: 8600 1234 5678 9012 &nbsp; barcha yangiliklar.</p>
              </body>
            </html>
        """.trimIndent()

        val (title, body) = LiveWebTools.extractReadableHtml(html, redactSensitiveData = true)
        assertEquals("Test & News", title)
        assertTrue(body.contains("Salom Dunyo"))
        assertTrue(body.contains("[CARD_REDACTED]"))
        assertFalse(body.contains("alert('xss')"))
        assertFalse(body.contains("color: red"))
    }

    @Test
    fun parsesDuckDuckGoWikipediaAndExchangeRateResponses() {
        val ddgJson = """
            {
              "Heading": "Tashkent",
              "AbstractText": "Capital of Uzbekistan.",
              "AbstractURL": "https://en.wikipedia.org/wiki/Tashkent",
              "RelatedTopics": [
                {"Text": "Uzbekistan is in Central Asia", "FirstURL": "https://duckduckgo.com/Uzbekistan"}
              ]
            }
        """.trimIndent()
        val ddg = LiveWebTools.parseDuckDuckGoJson(ddgJson)
        assertTrue(ddg.contains("Tashkent: Capital of Uzbekistan."))
        assertTrue(ddg.contains("https://en.wikipedia.org/wiki/Tashkent"))

        val wikiJson = """["Tashkent",["Tashkent","Tashkent Metro"],["",""],["https://en.wikipedia.org/wiki/Tashkent","https://en.wikipedia.org/wiki/Tashkent_Metro"]]"""
        val wiki = LiveWebTools.parseWikipediaOpenSearchJson(wikiJson)
        assertTrue(wiki.contains("Tashkent Metro"))

        val rateJson = """{"time_last_update_utc":"Wed, 30 Dec 2026","rates":{"UZS":12850.5}}"""
        val rate = LiveWebTools.parseExchangeRateJson(rateJson, "USD", "UZS")
        assertTrue(rate.contains("1 USD = 12,850.50 UZS"))
    }

    @Test
    fun geminiStreamRequestTogglesGoogleSearchGroundingAndParsesSources() {
        val withSearch = CloudApiProvider.buildGeminiStreamBodyJson(
            systemPrompt = "Sys",
            userPrompt = "Bugun Toshkentda ob-havo qanday?",
            temperature = 0.2f,
            enableWebSearch = true
        )
        assertTrue(withSearch.contains("\"google_search\""))

        val withoutSearch = CloudApiProvider.buildGeminiStreamBodyJson(
            systemPrompt = "Sys",
            userPrompt = "Salom",
            temperature = 0.2f,
            enableWebSearch = false
        )
        assertFalse(withoutSearch.contains("\"google_search\""))

        val ssePayload = """
            {
              "candidates": [{
                "content": {"parts": [{"text": "Havo ochiq, +12°C."}]},
                "groundingMetadata": {
                  "groundingChunks": [
                    {"web": {"uri": "https://weather.example/tashkent", "title": "Weather Tashkent"}}
                  ]
                }
              }]
            }
        """.trimIndent()
        val chunk = CloudApiProvider.parseGeminiSseChunk(ssePayload)
        assertEquals("Havo ochiq, +12°C.", chunk.textDelta)
        assertEquals(1, chunk.groundingSources.size)
        assertEquals("Weather Tashkent", chunk.groundingSources[0].first)
        assertEquals("https://weather.example/tashkent", chunk.groundingSources[0].second)
    }

    @Test
    fun settingsRepositoryPersistsWebSearchEnabledAndOrchestratorRunsExchangeRateTool() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v44_web_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        assertTrue(repo.settings.value.webSearchEnabled)
        repo.update { it.copy(webSearchEnabled = false) }
        assertFalse(SettingsRepository(prefs).settings.value.webSearchEnabled)
        repo.update { it.copy(webSearchEnabled = true) }

        LiveWebTools.testFetcherOverride = { key ->
            when (key) {
                "rate:USD:UZS" -> Result.success("1 USD = 12,850.00 UZS")
                else -> Result.success("Mock web content")
            }
        }

        var step2Prompt = ""
        var stepCount = 0
        val fakeProvider = object : LlmProvider {
            override val name: String = "FakeWeb"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                stepCount++
                return if (stepCount == 1) {
                    Result.success("""{"thought":"check usd","action":"exchange_rate","params":{"base":"USD","target":"UZS"},"is_done":false}""")
                } else {
                    step2Prompt = userPrompt
                    Result.success("""{"thought":"done","action":"chat","params":{},"is_done":true,"message":"1 dollar 12,850 so'm."}""")
                }
            }
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = repo,
            actionLogDao = object : ActionLogDao {
                override suspend fun insert(log: ActionLogEntity) {}
                override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
                override suspend fun clearAll() {}
            },
            chatMessageDao = object : ChatMessageDao {
                override suspend fun insert(message: ChatMessageEntity): Long = 1L
                override fun observeAll(): Flow<List<ChatMessageEntity>> = MutableStateFlow(emptyList())
                override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = emptyList()
                override suspend fun clearAll() {}
                override suspend fun deleteByThread(threadId: Long) {}
                override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
                override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
            },
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        val reply = orchestrator.runTask("Dollar kursini tekshir https://example.com")
        assertTrue(step2Prompt.contains("1 USD = 12,850.00 UZS"))
        assertEquals("1 dollar 12,850 so'm.", reply)
    }
}

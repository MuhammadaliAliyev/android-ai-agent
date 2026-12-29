package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamingAndMultiApiV38Test {

    @Test
    fun settingsPersistsFallbackProfileStreamingAndUsageStats() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v38_settings_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        assertTrue(repo.settings.value.streamingChatEnabled)
        assertFalse(repo.settings.value.fallbackEnabled)

        repo.update {
            it.copy(
                streamingChatEnabled = false,
                fallbackEnabled = true,
                fallbackProvider = CloudProviderType.GEMINI,
                fallbackApiKey = "backup-key-123",
                fallbackModelName = "gemini-2.5-flash"
            )
        }
        repo.recordApiUsage(promptTokens = 120, completionTokens = 45, usedVision = true, usedFallback = true)
        repo.recordTtsCall()

        val reloaded = SettingsRepository(prefs)
        assertFalse(reloaded.settings.value.streamingChatEnabled)
        assertTrue(reloaded.settings.value.fallbackEnabled)
        assertEquals(CloudProviderType.GEMINI, reloaded.settings.value.fallbackProvider)
        assertEquals("backup-key-123", reloaded.settings.value.fallbackApiKey)
        assertEquals("gemini-2.5-flash", reloaded.settings.value.fallbackModelName)

        val stats = reloaded.usageStats.value
        assertEquals(1L, stats.totalRequests)
        assertEquals(120L, stats.promptTokens)
        assertEquals(45L, stats.completionTokens)
        assertEquals(165L, stats.totalTokens)
        assertEquals(1L, stats.visionCalls)
        assertEquals(1L, stats.ttsCalls)
        assertEquals(1L, stats.fallbackSaves)

        reloaded.resetUsageStats()
        assertEquals(0L, reloaded.usageStats.value.totalRequests)
        assertEquals(0L, reloaded.usageStats.value.totalTokens)
    }

    @Test
    fun parsesLiveGeminiAndOpenAiModelCatalogs() {
        val geminiRaw = """
            {
              "models": [
                {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-2.5-flash-preview-tts", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]}
              ]
            }
        """.trimIndent()
        val geminiModels = CloudApiProvider.parseGeminiModelsJson(geminiRaw)
        assertTrue("gemini-2.5-flash" in geminiModels.chatModels)
        assertTrue("gemini-2.5-flash-preview-tts" in geminiModels.ttsModels)
        assertFalse("text-embedding-004" in geminiModels.chatModels)

        val openAiRaw = """
            {
              "data": [
                {"id": "gpt-4o-mini"},
                {"id": "gpt-4o-mini-tts"},
                {"id": "whisper-large-v3-turbo"},
                {"id": "text-embedding-3-small"}
              ]
            }
        """.trimIndent()
        val openAiModels = CloudApiProvider.parseOpenAiModelsJson(openAiRaw)
        assertTrue("gpt-4o-mini" in openAiModels.chatModels)
        assertTrue("gpt-4o-mini-tts" in openAiModels.ttsModels)
        assertTrue("whisper-large-v3-turbo" in openAiModels.sttModels)
        assertFalse("text-embedding-3-small" in openAiModels.chatModels)
    }

    @Test
    fun parsesGeminiAndOpenAiSseChunks() {
        val geminiChunk = CloudApiProvider.parseGeminiSseChunk(
            """{"candidates":[{"content":{"parts":[{"text":"Salom! "}]}}],"usageMetadata":{"promptTokenCount":10,"candidatesTokenCount":4}}"""
        )
        assertEquals("Salom! ", geminiChunk.textDelta)
        assertEquals(10L, geminiChunk.promptTokens)
        assertEquals(4L, geminiChunk.completionTokens)

        val openAiChunk = CloudApiProvider.parseOpenAiSseChunk(
            """{"choices":[{"delta":{"content":"Yaxshimisiz?"}}],"usage":{"prompt_tokens":12,"completion_tokens":5}}"""
        )
        assertEquals("Yaxshimisiz?", openAiChunk.textDelta)
        assertEquals(12L, openAiChunk.promptTokens)
        assertEquals(5L, openAiChunk.completionTokens)
    }

    @Test
    fun classifiesFallbackEligibleErrorsAccurately() {
        assertTrue(CloudApiProvider.isFallbackEligibleError(IllegalStateException("Gemini API (429): RESOURCE_EXHAUSTED")))
        assertTrue(CloudApiProvider.isFallbackEligibleError(IllegalStateException("API (503): Service Unavailable")))
        assertTrue(CloudApiProvider.isFallbackEligibleError(IOException("Connection reset")))
        assertFalse(CloudApiProvider.isFallbackEligibleError(IllegalStateException("API (401): Invalid API key")))
    }

    @Test
    fun conversationalPromptClassifierProtectsDeviceActions() {
        assertTrue(AgentOrchestrator.isPureConversationalPrompt("Salom, qalaysan?"))
        assertTrue(AgentOrchestrator.isPureConversationalPrompt("Sun'iy intellekt qanday ishlaydi?"))
        assertTrue(AgentOrchestrator.isPureConversationalPrompt("Explain quantum computing briefly"))

        assertFalse(AgentOrchestrator.isPureConversationalPrompt("Telegramni och"))
        assertFalse(AgentOrchestrator.isPureConversationalPrompt("Chiroqni yoq"))
        assertFalse(AgentOrchestrator.isPureConversationalPrompt("Open Wi-Fi settings"))
        assertFalse(AgentOrchestrator.isPureConversationalPrompt("Oxirgi bildirishnomalarni o'qi"))
    }
}

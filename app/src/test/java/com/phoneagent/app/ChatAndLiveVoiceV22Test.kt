package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SttEngine
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.llm.StrictActionParser
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.WavAudioRecorder
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatAndLiveVoiceV22Test {

    private fun buildOrchestratorWithoutAccessibility(
        provider: LlmProvider,
        systemActions: SystemActionHandler = mockk(relaxed = true)
    ): AgentOrchestrator {
        AgentAccessibilityService.instance = null
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v22_chat_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)
        val logDao = object : ActionLogDao {
            override suspend fun insert(log: ActionLogEntity) {}
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun clearAll() {}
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
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), any()) } returns provider
        }
        return AgentOrchestrator(
            llmRouter = router,
            systemActions = systemActions,
            safetyGuardrail = SafetyGuardrail(),
            settingsRepo = repo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk(relaxed = true),
            voiceManager = mockk(relaxed = true)
        )
    }

    @Test
    fun parseOrChatFallbackHandlesPlainTextConversationWithoutError() {
        val raw = "Salom! Men yaxshiman, sizga bugun qanday yordam bera olaman?"
        val parsed = StrictActionParser.parseOrChatFallback(raw)
        assertTrue(parsed.isSuccess)
        val decision = parsed.getOrThrow()
        assertTrue(decision.isDone)
        assertEquals("done", decision.action)
        assertEquals(raw, decision.message)

        val brokenJson = """{"thought":"Tap","action":"tap","params":{"node_id":"""
        assertTrue(StrictActionParser.parseOrChatFallback(brokenJson).isFailure)
    }

    @Test
    fun casualChatWorksEvenWhenAccessibilityServiceIsDisabled() = runBlocking {
        val chatProvider = object : LlmProvider {
            override val name: String = "ChatLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> =
                Result.success("Va alaykum assalom! Men PhoneAgent AI yordamchisiman.")
        }

        val orchestrator = buildOrchestratorWithoutAccessibility(chatProvider)
        val answer = orchestrator.runTask("Salom, o'zing haqingda gapirib ber")
        assertEquals("Va alaykum assalom! Men PhoneAgent AI yordamchisiman.", answer)
    }

    @Test
    fun directSystemIntentWorksWithoutAccessibilityWhileScreenTapExplainsSetup() = runBlocking {
        val sysActions = mockk<SystemActionHandler>(relaxed = true)
        every { sysActions.toggleFlashlight(true) } returns true

        val flashProvider = object : LlmProvider {
            override val name: String = "FlashLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> =
                Result.success("""{"thought":"Chiroqni yoqaman","action":"flashlight","params":{"enable":true},"is_done":false,"message":"Chiroq yoqildi!"}""")
        }
        val orch1 = buildOrchestratorWithoutAccessibility(flashProvider, sysActions)
        val res1 = orch1.runTask("Chiroqni yoq")
        assertEquals("Chiroq yoqildi!", res1)
        verify(exactly = 1) { sysActions.toggleFlashlight(true) }

        val tapProvider = object : LlmProvider {
            override val name: String = "TapLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> =
                Result.success("""{"thought":"Tugmani bosaman","action":"tap","params":{"node_id":4},"is_done":false}""")
        }
        val orch2 = buildOrchestratorWithoutAccessibility(tapProvider)
        val res2 = orch2.runTask("Telegramda xabar yubor")
        assertTrue(res2.contains("Accessibility"))
    }

    @Test
    fun liveExitPhrasesAndWavEncodingAndSttSettingsWorkCorrectly() {
        val dummyProvider = object : LlmProvider {
            override val name: String = "Dummy"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> =
                Result.success("ok")
        }
        val orch = buildOrchestratorWithoutAccessibility(dummyProvider)
        assertTrue(orch.isLiveExitPhrase("to'xta"))
        assertTrue(orch.isLiveExitPhrase("Yetarli"))
        assertTrue(orch.isLiveExitPhrase("STOP"))
        assertFalse(orch.isLiveExitPhrase("Telegramni och"))

        val pcm = ByteArray(640) { 1 }
        val wav = WavAudioRecorder.encodePcmToWav(pcm)
        assertEquals(44 + 640, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))

        val loud = ShortArray(100) { 2000 }
        assertTrue(WavAudioRecorder.computeRms(loud, 100) > 1900.0)

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("stt_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update { it.copy(sttEngine = SttEngine.CLOUD_AI_AUDIO, sttModelName = "whisper-1") }
        val reloaded = SettingsRepository(prefs).settings.value
        assertEquals(SttEngine.CLOUD_AI_AUDIO, reloaded.sttEngine)
        assertEquals("whisper-1", reloaded.sttModelName)
    }
}

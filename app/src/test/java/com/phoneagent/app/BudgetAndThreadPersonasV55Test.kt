package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.ApiUsageStats
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.FullBackupCodec
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.UsageCostEstimator
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BudgetAndThreadPersonasV55Test {

    @Test
    fun usageCostEstimator_calculatesModelCostsAndEvaluatesBudgetCorrectly() {
        val stats = ApiUsageStats(totalRequests = 10, promptTokens = 100_000, completionTokens = 50_000)

        // Gemini Flash: 0.1M * 0.15 + 0.05M * 0.60 = 0.015 + 0.030 = $0.045
        val flashUsd = UsageCostEstimator.estimateUsd(stats, "gemini-2.5-flash", AiMode.CLOUD_API)
        assertEquals(0.045, flashUsd, 0.0001)
        assertEquals("$0.05", UsageCostEstimator.formatUsd(flashUsd))

        // Local mode is always free ($0.00)
        val localUsd = UsageCostEstimator.estimateUsd(stats, "gemini-2.5-flash", AiMode.LOCAL)
        assertEquals(0.0, localUsd, 0.00001)
        assertEquals("$0.00", UsageCostEstimator.formatUsd(localUsd))

        // Budget evaluation: off / warning / exceeded
        assertNull(UsageCostEstimator.evaluateBudget(500_000L, 0L))

        val warn = UsageCostEstimator.evaluateBudget(85_000L, 100_000L)
        assertNotNull(warn)
        assertTrue(warn!!.isWarning)
        assertFalse(warn.isExceeded)

        val over = UsageCostEstimator.evaluateBudget(120_000L, 100_000L)
        assertNotNull(over)
        assertTrue(over!!.isExceeded)
        assertEquals(1.0f, over.ratio, 0.001f)
    }

    @Test
    fun settingsRepository_pinsThreadsFirstPersistsPersonasAndBacksUpBudgetLimit() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v55_threads_budget_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        val firstId = repo.activeThreadId.value
        val second = repo.createThread("Ingliz tili")
        val third = repo.createThread("Dasturlash")

        // Pin the oldest thread -> must jump to index 0
        repo.toggleThreadPinned(firstId)
        assertEquals(firstId, repo.chatThreads.value.first().id)
        assertTrue(repo.chatThreads.value.first().isPinned)

        // Assign custom persona to second thread and verify persistence
        val tutorPrompt = UsageCostEstimator.PERSONA_PRESETS.first { it.id == "english_tutor" }.instruction
        repo.updateThreadPersona(second.id, tutorPrompt)
        repo.selectThread(second.id)
        assertEquals(tutorPrompt, repo.activeThreadPersona())

        // Persist token budget limit and verify FullBackupCodec round-trip
        repo.update { it.copy(tokenBudgetLimit = 500_000L) }
        val reloaded = SettingsRepository(prefs)
        assertEquals(firstId, reloaded.chatThreads.value.first().id)
        assertEquals(tutorPrompt, reloaded.activeThreadPersona())
        assertEquals(500_000L, reloaded.settings.value.tokenBudgetLimit)

        val backupJson = FullBackupCodec.exportAll(reloaded.settings.value, emptyList(), emptyList())
        val restored = FullBackupCodec.importAll(backupJson).getOrThrow()
        assertEquals(500_000L, restored.settingsSnapshot.tokenBudgetLimit)

        // Verify third thread has no persona by default
        reloaded.selectThread(third.id)
        assertEquals("", reloaded.activeThreadPersona())
    }

    @Test
    fun orchestrator_injectsActiveThreadCustomPersonaIntoSystemPrompt() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v55_orch_persona_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update { it.copy(language = "uz", streamingChatEnabled = true, voiceOutputEnabled = false) }

        val devThread = repo.createThread("Kotlin Pro")
        repo.updateThreadPersona(devThread.id, "Act as a Kotlin compiler expert.")
        repo.selectThread(devThread.id)

        var capturedSystemPrompt = ""
        val cloudProvider = mockk<CloudApiProvider>()
        coEvery { cloudProvider.streamChatReply(any(), any(), any()) } coAnswers {
            capturedSystemPrompt = firstArg()
            Result.success("Kotlin javobi")
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns cloudProvider

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = repo,
            actionLogDao = object : ActionLogDao {
                override suspend fun insert(log: ActionLogEntity) {}
                override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = flowOf(emptyList())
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

        val reply = orchestrator.runTask("Salom, inline function nima?")
        assertEquals("Kotlin javobi", reply)
        assertTrue(
            "Active chat persona must be injected into system prompt",
            capturedSystemPrompt.contains("Act as a Kotlin compiler expert.")
        )
    }
}

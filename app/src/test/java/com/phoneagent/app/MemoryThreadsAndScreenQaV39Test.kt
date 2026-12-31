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
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryThreadsAndScreenQaV39Test {

    @Test
    fun multiChatThreadsCreateRenameTouchDeleteAndPersist() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v39_threads_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        assertEquals(1, repo.chatThreads.value.size)
        assertEquals(1L, repo.activeThreadId.value)

        val second = repo.createThread()
        assertEquals(2, repo.chatThreads.value.size)
        assertEquals(second.id, repo.activeThreadId.value)

        // Auto-titling from first message
        repo.touchThread(second.id, firstUserMessage = "Ingliz tilini o'rganamiz")
        assertEquals("Ingliz tilini o'rganamiz", repo.chatThreads.value.first { it.id == second.id }.title)

        // Explicit rename
        repo.renameThread(second.id, "Ingliz tili darsi")
        assertEquals("Ingliz tili darsi", repo.chatThreads.value.first { it.id == second.id }.title)

        // Persistence across reload
        val reloaded = SettingsRepository(prefs)
        assertEquals(2, reloaded.chatThreads.value.size)
        assertEquals(second.id, reloaded.activeThreadId.value)

        // Delete active thread switches back cleanly
        reloaded.deleteThread(second.id)
        assertEquals(1, reloaded.chatThreads.value.size)
        assertEquals(1L, reloaded.activeThreadId.value)
    }

    @Test
    fun personalMemoryDeduplicatesPersistsAndClears() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v39_mem_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        val added = repo.addUserMemory("Onamning Telegram kontakti — Oyim", "contacts")
        assertNotNull(added)
        // Duplicate ignored (case-insensitive)
        assertNull(repo.addUserMemory("onamning telegram kontakti — oyim", "contacts"))
        assertEquals(1, repo.userMemories.value.size)

        val reloaded = SettingsRepository(prefs)
        assertEquals(1, reloaded.userMemories.value.size)
        assertEquals("contacts", reloaded.userMemories.value.first().category)

        reloaded.deleteUserMemory(added!!.id)
        assertTrue(reloaded.userMemories.value.isEmpty())
    }

    @Test
    fun screenQaReadsScreenAndInjectsPersonalMemoryWithoutTapping() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v39_qa_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)
        repo.addUserMemory("Asosiy tilim o'zbek tili", "preferences")

        var capturedSystemPrompt = ""
        val fakeProvider = object : LlmProvider {
            override val name: String = "FakeQA"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                capturedSystemPrompt = systemPrompt
                return Result.success(
                    """{"thought":"read screen","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"Ekranda asosiy menyu ko'rinmoqda."}"""
                )
            }
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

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

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = repo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        val reply = orchestrator.analyzeCurrentScreen("Ekranda nima bor?")
        assertEquals("Ekranda asosiy menyu ko'rinmoqda.", reply)
        assertTrue(capturedSystemPrompt.contains("READ-ONLY Screen Q&A"))
        assertTrue(capturedSystemPrompt.contains("Asosiy tilim o'zbek tili"))
    }
}

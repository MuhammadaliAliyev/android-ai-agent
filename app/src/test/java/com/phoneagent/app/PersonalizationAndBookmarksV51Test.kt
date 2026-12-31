package com.phoneagent.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.AssistantTone
import com.phoneagent.app.data.ChatFontScale
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.FullBackupCodec
import com.phoneagent.app.data.PersonalizationHelpers
import com.phoneagent.app.data.PhoneAgentDatabase
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.StorageHygieneManager
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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
class PersonalizationAndBookmarksV51Test {

    @Test
    fun storageHygienePruning_preservesBookmarkedMessagesForever() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, PhoneAgentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.chatMessageDao()
            val firstId = dao.insert(ChatMessageEntity(isUser = false, text = "Muhim retsept #1", threadId = 1L))
            val secondId = dao.insert(ChatMessageEntity(isUser = false, text = "Muhim formula #2", threadId = 1L))
            dao.setBookmarked(firstId, true)
            dao.setBookmarked(secondId, true)

            repeat(65) { i ->
                dao.insert(ChatMessageEntity(isUser = i % 2 == 0, text = "Oddiy xabar #$i", threadId = 1L))
            }

            StorageHygieneManager.pruneDatabaseIfNeeded(db, maxMessages = 50, maxLogs = 50)

            val remaining = dao.observeAll().first()
            val bookmarked = remaining.filter { it.isBookmarked }
            val regular = remaining.filterNot { it.isBookmarked }

            assertEquals(2, bookmarked.size)
            assertTrue(bookmarked.any { it.text == "Muhim retsept #1" })
            assertTrue(bookmarked.any { it.text == "Muhim formula #2" })
            assertEquals(50, regular.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun personalizationHelpers_buildsToneInstructionsAndFiltersBookmarks() {
        assertEquals("", PersonalizationHelpers.buildToneInstruction(AssistantTone.BALANCED, "uz"))
        assertTrue(PersonalizationHelpers.buildToneInstruction(AssistantTone.CONCISE, "uz").contains("ultra-concise"))
        assertTrue(PersonalizationHelpers.buildToneInstruction(AssistantTone.DETAILED, "en").contains("step-by-step"))
        assertTrue(PersonalizationHelpers.buildToneInstruction(AssistantTone.FORMAL, "uz").contains("formal"))
        assertTrue(PersonalizationHelpers.buildToneInstruction(AssistantTone.DEVELOPER, "en").contains("technical"))

        assertTrue(PersonalizationHelpers.toneLabel(AssistantTone.DEVELOPER, isUz = true).contains("Dasturchi"))
        assertTrue(PersonalizationHelpers.fontScaleLabel(ChatFontScale.LARGE, isUz = true).contains("Katta"))

        val msgs = listOf(
            ChatMessageEntity(id = 1, isUser = false, text = "Osh retsepti", isBookmarked = true, timestamp = 100L),
            ChatMessageEntity(id = 2, isUser = false, text = "Oddiy javob", isBookmarked = false, timestamp = 200L),
            ChatMessageEntity(id = 3, isUser = false, text = "Kotlin coroutines qo'llanma", isBookmarked = true, timestamp = 300L)
        )
        val allSaved = PersonalizationHelpers.filterBookmarkedMessages(msgs)
        assertEquals(listOf(3L, 1L), allSaved.map { it.id })

        val filtered = PersonalizationHelpers.filterBookmarkedMessages(msgs, "kotlin")
        assertEquals(1, filtered.size)
        assertEquals(3L, filtered[0].id)
    }

    @Test
    fun settingsAndFullBackup_persistAssistantToneAndChatFontScale() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v51_settings_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        assertEquals(AssistantTone.BALANCED, repo.settings.value.assistantTone)
        assertEquals(ChatFontScale.NORMAL, repo.settings.value.chatFontScale)

        repo.update { it.copy(assistantTone = AssistantTone.DEVELOPER, chatFontScale = ChatFontScale.LARGE) }
        val reloaded = SettingsRepository(prefs)
        assertEquals(AssistantTone.DEVELOPER, reloaded.settings.value.assistantTone)
        assertEquals(ChatFontScale.LARGE, reloaded.settings.value.chatFontScale)
        assertEquals(1.16f, reloaded.settings.value.chatFontScale.multiplier, 0.001f)

        val backupJson = FullBackupCodec.exportAll(reloaded.settings.value, emptyList(), emptyList())
        val restored = FullBackupCodec.importAll(backupJson).getOrThrow()
        assertEquals("DEVELOPER", restored.settingsSnapshot.assistantTone)
        assertEquals("LARGE", restored.settingsSnapshot.chatFontScale)

        val applied = FullBackupCodec.applySnapshotToSettings(
            current = SettingsRepository(ctx.getSharedPreferences("v51_fresh", Context.MODE_PRIVATE)).settings.value,
            snap = restored.settingsSnapshot
        )
        assertEquals(AssistantTone.DEVELOPER, applied.assistantTone)
        assertEquals(ChatFontScale.LARGE, applied.chatFontScale)
    }

    @Test
    fun orchestrator_togglesBookmarksAndInjectsSelectedToneIntoSystemPrompt() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v51_orch_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update {
            it.copy(
                language = "uz",
                assistantTone = AssistantTone.CONCISE,
                streamingChatEnabled = true,
                voiceOutputEnabled = false
            )
        }

        val stored = mutableListOf(
            ChatMessageEntity(id = 10L, isUser = false, text = "Foydali javob", isBookmarked = false, threadId = 1L)
        )
        val flow = MutableStateFlow(stored.toList())
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long {
                val id = (stored.maxOfOrNull { it.id } ?: 0L) + 1L
                stored.add(message.copy(id = id))
                flow.value = stored.toList()
                return id
            }
            override fun observeAll(): Flow<List<ChatMessageEntity>> = flow
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = stored.takeLast(limit)
            override suspend fun clearAll() { stored.clear(); flow.value = emptyList() }
            override suspend fun deleteByThread(threadId: Long) {
                stored.removeAll { it.threadId == threadId }
                flow.value = stored.toList()
            }
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {
                stored.removeAll { it.threadId == threadId && it.id >= fromMessageId }
                flow.value = stored.toList()
            }
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {
                val idx = stored.indexOfFirst { it.id == messageId }
                if (idx >= 0) {
                    stored[idx] = stored[idx].copy(isBookmarked = bookmarked)
                    flow.value = stored.toList()
                }
            }
            override suspend fun updateText(messageId: Long, newText: String) {}
        }

        var capturedSystemPrompt = ""
        val cloudProvider = mockk<CloudApiProvider>()
        coEvery { cloudProvider.streamChatReply(any(), any(), any()) } coAnswers {
            capturedSystemPrompt = firstArg()
            Result.success("Qisqa javob!")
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
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        // Toggle bookmark ON
        orchestrator.toggleMessageBookmark(10L, currentlyBookmarked = false)
        repeat(40) {
            if (orchestrator.bookmarkedMessages.value.size == 1) return@repeat
            delay(20)
        }
        assertEquals(1, orchestrator.bookmarkedMessages.value.size)
        assertTrue(orchestrator.bookmarkedMessages.value.first().isBookmarked)

        // Toggle bookmark OFF
        orchestrator.toggleMessageBookmark(10L, currentlyBookmarked = true)
        repeat(40) {
            if (orchestrator.bookmarkedMessages.value.isEmpty()) return@repeat
            delay(20)
        }
        assertFalse(stored.first { it.id == 10L }.isBookmarked)

        // Verify tone instruction is injected into streaming chat prompt
        val reply = orchestrator.runTask("Salom, qisqacha yordam ber")
        assertEquals("Qisqa javob!", reply)
        assertTrue("Selected CONCISE tone must appear in system prompt", capturedSystemPrompt.contains("ultra-concise"))
    }
}

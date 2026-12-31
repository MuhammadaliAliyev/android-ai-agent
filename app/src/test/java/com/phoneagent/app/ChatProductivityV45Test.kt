package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.ChatThread
import com.phoneagent.app.data.ChatUtilities
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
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
class ChatProductivityV45Test {

    private class InMemoryChatDao : ChatMessageDao {
        private var seq = 1L
        val items = mutableListOf<ChatMessageEntity>()
        private val state = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

        override suspend fun insert(message: ChatMessageEntity): Long {
            val id = seq++
            items.add(message.copy(id = id))
            state.value = items.toList()
            return id
        }

        override fun observeAll(): Flow<List<ChatMessageEntity>> = state

        override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = items.takeLast(limit)

        override suspend fun clearAll() {
            items.clear()
            state.value = emptyList()
        }

        override suspend fun deleteByThread(threadId: Long) {
            items.removeAll { it.threadId == threadId }
            state.value = items.toList()
        }

        override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {
            items.removeAll { it.threadId == threadId && it.id >= fromMessageId }
            state.value = items.toList()
        }
        override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
    }

    @Test
    fun smartThreadTitleStripsGreetingsAttachmentsAndTruncatesOnWordBoundary() {
        val t1 = ChatUtilities.generateSmartThreadTitle("Salom, bugun Toshkentda ob-havo qanday?")
        assertEquals("Bugun Toshkentda ob-havo qanday", t1)

        val t2 = ChatUtilities.generateSmartThreadTitle("📎 shartnoma.pdf (3 pages)\nIltimos, asosiy bandlarni xulosa qil!")
        assertEquals("Asosiy bandlarni xulosa qil", t2)

        val t3 = ChatUtilities.generateSmartThreadTitle(
            "Assalomu alaykum! Android Compose ilovasida ma'lumotlar bazasini qanday optimallashtirish kerak?",
            maxLen = 36
        )
        assertTrue(t3.length <= 36)
        assertTrue(t3.endsWith("…"))
        assertTrue(t3.startsWith("Android Compose"))

        val t4 = ChatUtilities.generateSmartThreadTitle("👁 Ekrandagi matnni tarjima qil")
        assertEquals("Ekrandagi matnni tarjima qil", t4)
    }

    @Test
    fun searchChatMessagesMatchesMultiTokenAcrossThreadsWithSnippets() {
        val threads = listOf(
            ChatThread(id = 1L, title = "Valyuta va Bozor"),
            ChatThread(id = 2L, title = "Sayohat rejalari")
        )
        val messages = listOf(
            ChatMessageEntity(
                id = 1,
                isUser = true,
                text = "Bugungi dollar kursi qancha?",
                timestamp = 1000L,
                threadId = 1L
            ),
            ChatMessageEntity(
                id = 2,
                isUser = false,
                text = "Bugun 1 USD taxminan 12 850 UZS atrofida.",
                timestamp = 2000L,
                threadId = 1L
            ),
            ChatMessageEntity(
                id = 3,
                isUser = true,
                text = "Samarqandga poyezd chiptasi va mehmonxona narxlari haqida yoz",
                timestamp = 3000L,
                threadId = 2L
            )
        )

        val hits = ChatUtilities.searchChatMessages(messages, threads, "usd 12")
        assertEquals(1, hits.size)
        assertEquals(1L, hits.first().threadId)
        assertEquals("Valyuta va Bozor", hits.first().threadTitle)
        assertTrue(hits.first().snippet.contains("USD"))

        // Multi-token match across thread title + message text
        val crossHits = ChatUtilities.searchChatMessages(messages, threads, "sayohat samarqand")
        assertEquals(1, crossHits.size)
        assertEquals(2L, crossHits.first().threadId)

        // Blank query yields empty list
        assertTrue(ChatUtilities.searchChatMessages(messages, threads, "   ").isEmpty())
    }

    @Test
    fun exportConversationAsMarkdownFormatsHeaderRolesAndSteps() {
        val msgs = listOf(
            ChatMessage(id = 1, isUser = true, text = "Chiroqni yoq", timestamp = 1_700_000_000_000L),
            ChatMessage(id = 2, isUser = false, text = "Chiroq yoqildi.", stepsExecuted = 1, timestamp = 1_700_000_060_000L)
        )

        val uzMd = ChatUtilities.exportConversationAsMarkdown("Uy buyruqlari", msgs, isUz = true)
        assertTrue(uzMd.contains("# Uy buyruqlari"))
        assertTrue(uzMd.contains("👤 **Siz**"))
        assertTrue(uzMd.contains("✦ **PhoneAgent AI**"))
        assertTrue(uzMd.contains("1 qadam"))
        assertTrue(uzMd.contains("Chiroq yoqildi."))

        val enMd = ChatUtilities.exportConversationAsMarkdown("Home Tasks", msgs, isUz = false)
        assertTrue(enMd.contains("# Home Tasks"))
        assertTrue(enMd.contains("👤 **You**"))
        assertTrue(enMd.contains("1 steps"))
    }

    @Test
    fun findPromptForAssistantMessageResolvesPrecedingUserTurn() {
        val msgs = listOf(
            ChatMessage(id = 10, isUser = true, text = "📎 doc.txt\nBuni tarjima qil"),
            ChatMessage(id = 11, isUser = false, text = "Tarjima tayyor"),
            ChatMessage(id = 12, isUser = true, text = "👁 Ekranda nima bor?"),
            ChatMessage(id = 13, isUser = false, text = "Sozlamalar oynasi")
        )

        val p1 = ChatUtilities.findPromptForAssistantMessage(msgs, 11)
        assertNotNull(p1)
        assertEquals(10L, p1?.first)
        assertEquals("Buni tarjima qil", p1?.second)

        val p2 = ChatUtilities.findPromptForAssistantMessage(msgs, 13)
        assertNotNull(p2)
        assertEquals(12L, p2?.first)
        assertEquals("Ekranda nima bor?", p2?.second)

        assertNull(ChatUtilities.findPromptForAssistantMessage(msgs, 10))
        assertNull(ChatUtilities.findPromptForAssistantMessage(msgs, 999))
    }

    @Test
    fun orchestratorClearIsThreadScopedAndEditRegenerateReplaceTurnCleanly() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v45_chat_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val settingsRepo = SettingsRepository(prefs)
        val chatDao = InMemoryChatDao()

        val fakeProvider = mockk<LlmProvider>()
        var callCount = 0
        coEvery { fakeProvider.generateNextAction(any(), any(), any()) } answers {
            callCount++
            Result.success("""{"thought":"chat","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"Javob #$callCount"}""")
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

        val voiceManager = mockk<VoiceManager>(relaxed = true)
        val systemHandler = mockk<SystemActionHandler>(relaxed = true)
        val actionLogDao = object : ActionLogDao {
            override suspend fun insert(log: ActionLogEntity) {}
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = flowOf(emptyList())
            override suspend fun clearAll() {}
        }

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = settingsRepo,
            actionLogDao = actionLogDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk<com.phoneagent.app.data.SavedWorkflowDao>(relaxed = true),
            systemActions = systemHandler,
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = voiceManager
        )

        // Create Thread 2 and seed Thread 1 & Thread 2
        val t1Id = settingsRepo.activeThreadId.value
        chatDao.insert(ChatMessageEntity(isUser = true, text = "Thread 1 xabar", threadId = t1Id))
        val t2 = settingsRepo.createThread()
        settingsRepo.touchThread(t2.id, firstUserMessage = "Salom, Kotlin haqida ma'lumot ber?")
        assertEquals("Kotlin haqida ma'lumot ber", settingsRepo.chatThreads.value.first { it.id == t2.id }.title)

        chatDao.insert(ChatMessageEntity(isUser = true, text = "Eski savol", threadId = t2.id))
        val assistantId = chatDao.insert(ChatMessageEntity(isUser = false, text = "Eski javob", threadId = t2.id))
        repeat(20) {
            if (orchestrator.conversation.value.size == 2) return@repeat
            delay(25)
        }

        // Regenerate assistant message -> trims old turn and creates new reply
        orchestrator.regenerateMessage(assistantId)
        repeat(80) {
            if (!orchestrator.isRunning.value && chatDao.items.any { it.text == "Javob #1" }) return@repeat
            delay(25)
        }
        val t2AfterRegen = chatDao.items.filter { it.threadId == t2.id }
        assertEquals(2, t2AfterRegen.size)
        assertEquals("Eski savol", t2AfterRegen[0].text)
        assertEquals("Javob #1", t2AfterRegen[1].text)

        // Edit & Resend user message -> replaces prompt and reply
        val currentUserId = t2AfterRegen[0].id
        orchestrator.editAndResendMessage(currentUserId, "Yangilangan savol")
        repeat(80) {
            if (!orchestrator.isRunning.value && chatDao.items.any { it.text == "Javob #2" }) return@repeat
            delay(25)
        }
        val t2AfterEdit = chatDao.items.filter { it.threadId == t2.id }
        assertEquals(2, t2AfterEdit.size)
        assertEquals("Yangilangan savol", t2AfterEdit[0].text)
        assertEquals("Javob #2", t2AfterEdit[1].text)

        // Clear active conversation (Thread 2) -> Thread 1 must stay intact!
        orchestrator.clearConversation()
        repeat(40) {
            if (chatDao.items.none { it.threadId == t2.id }) return@repeat
            delay(25)
        }
        assertTrue(chatDao.items.none { it.threadId == t2.id })
        assertEquals(1, chatDao.items.count { it.threadId == t1Id })
        assertFalse(chatDao.items.isEmpty())
    }
}

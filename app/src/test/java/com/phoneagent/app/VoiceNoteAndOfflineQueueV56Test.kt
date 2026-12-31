package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.VoiceNoteAndQueueHelper
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceNoteAndOfflineQueueV56Test {

    private lateinit var prefsName: String
    private lateinit var context: Context

    private class InMemoryActionLogDao : ActionLogDao {
        private val flow = MutableStateFlow<List<ActionLogEntity>>(emptyList())
        override suspend fun insert(log: ActionLogEntity) {
            flow.value = flow.value + log
        }
        override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = flow
        override suspend fun clearAll() {
            flow.value = emptyList()
        }
    }

    private class InMemoryChatDao : ChatMessageDao {
        private var seq = 1L
        val messages = mutableListOf<ChatMessageEntity>()
        private val flow = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

        override suspend fun insert(message: ChatMessageEntity): Long {
            val id = seq++
            messages.add(message.copy(id = id))
            flow.value = messages.toList()
            return id
        }

        override fun observeAll(): Flow<List<ChatMessageEntity>> = flow
        override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = messages.takeLast(limit)
        override suspend fun clearAll() {
            messages.clear()
            flow.value = emptyList()
        }
        override suspend fun deleteByThread(threadId: Long) {
            messages.removeAll { it.threadId == threadId }
            flow.value = messages.toList()
        }
        override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {
            messages.removeAll { it.threadId == threadId && it.id >= fromMessageId }
            flow.value = messages.toList()
        }
        override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefsName = "v56_test_prefs_${System.nanoTime()}"
    }

    private fun newRepo(): SettingsRepository {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        return SettingsRepository(prefs)
    }

    private fun buildOrchestrator(
        repo: SettingsRepository,
        chatDao: InMemoryChatDao,
        provider: LlmProvider,
        voiceManager: VoiceManager = mockk(relaxed = true)
    ): AgentOrchestrator {
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), any()) } returns provider
        }
        return AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            settingsRepo = repo,
            actionLogDao = InMemoryActionLogDao(),
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk(relaxed = true),
            voiceManager = voiceManager
        )
    }

    @Test
    fun voiceNoteHelper_detectsNetworkErrorsAndRejectsNonNetworkErrors() {
        assertTrue(VoiceNoteAndQueueHelper.isLikelyNetworkError("AI xatosi: java.net.UnknownHostException: Unable to resolve host"))
        assertTrue(VoiceNoteAndQueueHelper.isLikelyNetworkError("AI Error: SocketTimeoutException timed out"))
        assertTrue(VoiceNoteAndQueueHelper.isLikelyNetworkError("Network is unreachable (offline)"))
        assertTrue(VoiceNoteAndQueueHelper.isLikelyNetworkError("ERR_INTERNET_DISCONNECTED"))

        assertFalse(VoiceNoteAndQueueHelper.isLikelyNetworkError(""))
        assertFalse(VoiceNoteAndQueueHelper.isLikelyNetworkError("AI Error: HTTP 401 Unauthorized - Invalid API key"))
        assertFalse(VoiceNoteAndQueueHelper.isLikelyNetworkError("AI xatosi: Model topilmadi (404)"))
    }

    @Test
    fun voiceNoteHelper_formatsUserBubbleAndSummaryPromptInUzAndEn() {
        val uzBubble = VoiceNoteAndQueueHelper.formatVoiceNoteUserBubble("  Ertaga soat 10 da uchrashuv  ", isUz = true)
        assertEquals("🎙 Ovozli eslatma:\nErtaga soat 10 da uchrashuv", uzBubble)

        val enBubble = VoiceNoteAndQueueHelper.formatVoiceNoteUserBubble("Call Ali at 5 PM", isUz = false)
        assertEquals("🎙 Voice Note:\nCall Ali at 5 PM", enBubble)

        val uzPrompt = VoiceNoteAndQueueHelper.buildVoiceNoteSummaryPrompt("Hisobotni yuborish kerak", isUz = true)
        assertTrue(uzPrompt.contains("Qisqa xulosa"))
        assertTrue(uzPrompt.contains("Vazifalar ro'yxati"))
        assertTrue(uzPrompt.contains("Hisobotni yuborish kerak"))

        val longTranscript = "a".repeat(5000)
        val enPrompt = VoiceNoteAndQueueHelper.buildVoiceNoteSummaryPrompt(longTranscript, isUz = false)
        assertTrue(enPrompt.contains("Key Summary"))
        assertTrue(enPrompt.contains("Action Items"))
        assertTrue(enPrompt.length < 4400)
    }

    @Test
    fun settingsRepository_offlineQueuePersistsDeduplicatesCapsAndCleansOnThreadDelete() {
        val repo = newRepo()
        val secondThread = repo.createThread("Ish chat")

        // Deduplicate same prompt (case-insensitive) in the same thread
        repo.enqueueOfflinePrompt(1L, "Ob-havo qanday?")
        repo.enqueueOfflinePrompt(1L, "ob-havo qanday?")
        assertEquals(1, repo.offlinePromptQueue.value.size)

        // Same text in a different thread is allowed
        repo.enqueueOfflinePrompt(secondThread.id, "Ob-havo qanday?")
        assertEquals(2, repo.offlinePromptQueue.value.size)

        // Persists across repository reload
        val reloaded = newRepo()
        assertEquals(2, reloaded.offlinePromptQueue.value.size)

        // Deleting secondThread automatically removes its queued prompts
        reloaded.deleteThread(secondThread.id)
        assertEquals(1, reloaded.offlinePromptQueue.value.size)
        assertEquals(1L, reloaded.offlinePromptQueue.value.first().threadId)

        // Cap at 15 items max
        for (i in 1..20) {
            reloaded.enqueueOfflinePrompt(1L, "So'rov #$i")
        }
        assertEquals(15, reloaded.offlinePromptQueue.value.size)
        assertEquals("So'rov #20", reloaded.offlinePromptQueue.value.last().text)
    }

    @Test
    fun settingsRepository_offlineQueueRemoveAndClearWorkCleanly() {
        val repo = newRepo()
        repo.enqueueOfflinePrompt(1L, "Birinchi so'rov")
        repo.enqueueOfflinePrompt(1L, "Ikkinchi so'rov")
        assertEquals(2, repo.offlinePromptQueue.value.size)

        val firstId = repo.offlinePromptQueue.value.first().id
        repo.removeOfflinePrompt(firstId)
        assertEquals(1, repo.offlinePromptQueue.value.size)
        assertEquals("Ikkinchi so'rov", repo.offlinePromptQueue.value.first().text)

        repo.clearOfflinePromptQueue()
        assertTrue(repo.offlinePromptQueue.value.isEmpty())
    }

    @Test
    fun orchestrator_autoEnqueuesPromptOnNetworkFailureAndSkipsAuthErrors() = runBlocking {
        val repo = newRepo()
        repo.update {
            it.copy(
                language = "uz",
                streamingChatEnabled = false,
                voiceOutputEnabled = false,
                instantLocalCommandsEnabled = false
            )
        }
        val chatDao = InMemoryChatDao()

        val networkFailProvider = object : LlmProvider {
            override val name: String = "OfflineFake"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64: String?
            ): Result<String> = Result.failure(RuntimeException("Unable to resolve host api.openai.com"))
        }

        val orchestrator = buildOrchestrator(repo, chatDao, networkFailProvider)
        orchestrator.startTask("Bugungi rejalarni tuzib ber")
        repeat(40) {
            if (!orchestrator.isRunning.value && chatDao.messages.size >= 2) return@repeat
            delay(25)
        }

        assertEquals(1, repo.offlinePromptQueue.value.size)
        assertEquals("Bugungi rejalarni tuzib ber", repo.offlinePromptQueue.value.first().text)

        // Now test non-network error (HTTP 401): should NOT enqueue
        repo.clearOfflinePromptQueue()
        val authFailProvider = object : LlmProvider {
            override val name: String = "AuthFailFake"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64: String?
            ): Result<String> = Result.failure(RuntimeException("HTTP 401 Unauthorized: invalid api key"))
        }
        val orchestrator2 = buildOrchestrator(repo, chatDao, authFailProvider)
        orchestrator2.startTask("Tarjima qilib ber")
        repeat(40) {
            if (!orchestrator2.isRunning.value && chatDao.messages.size >= 4) return@repeat
            delay(25)
        }

        assertTrue(repo.offlinePromptQueue.value.isEmpty())
    }

    @Test
    fun orchestrator_startVoiceNoteSummaryGeneratesStructuredReplyAndRecordsLatency() = runBlocking {
        val repo = newRepo()
        repo.update {
            it.copy(
                language = "uz",
                streamingChatEnabled = false,
                voiceOutputEnabled = true,
                instantLocalCommandsEnabled = false
            )
        }
        val chatDao = InMemoryChatDao()
        val mockVoice = mockk<VoiceManager>(relaxed = true)

        var capturedUserPrompt = ""
        val fakeProvider = object : LlmProvider {
            override val name: String = "VoiceNoteFake"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64: String?
            ): Result<String> {
                capturedUserPrompt = userPrompt
                return Result.success(
                    """{"thought":"summary ready","action":"chat","params":{},"is_done":true,"message":"**📝 Qisqa xulosa**\n- Ertaga 10:00 da jamoa uchrashuvi\n\n**✅ Vazifalar ro'yxati**\n- [ ] Slayd tayyorlash"}"""
                )
            }
        }

        val orchestrator = buildOrchestrator(repo, chatDao, fakeProvider, mockVoice)
        orchestrator.startVoiceNoteSummary("Ertaga soat 10 da jamoa uchrashuvi bor, slayd tayyorlashim kerak")

        repeat(40) {
            if (!orchestrator.isRunning.value && chatDao.messages.size >= 2) return@repeat
            delay(25)
        }

        assertEquals(2, chatDao.messages.size)
        assertTrue(chatDao.messages[0].isUser)
        assertTrue(chatDao.messages[0].text.startsWith("🎙 Ovozli eslatma:"))

        val assistantMsg = chatDao.messages[1]
        assertFalse(assistantMsg.isUser)
        assertFalse(assistantMsg.isError)
        assertTrue(assistantMsg.text.contains("Qisqa xulosa"))
        assertTrue(assistantMsg.text.contains("Slayd tayyorlash"))
        assertTrue(assistantMsg.latencyMs > 0L)
        assertTrue(capturedUserPrompt.contains("Vazifalar ro'yxati"))
        assertTrue(repo.offlinePromptQueue.value.isEmpty())
        verify(timeout = 1500, atLeast = 1) { mockVoice.speak(any(), eq("uz"), any()) }
    }
}

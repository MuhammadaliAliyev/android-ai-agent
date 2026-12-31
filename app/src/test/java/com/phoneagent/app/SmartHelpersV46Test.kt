package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.QuickTextTemplate
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SmartAssistantHelpers
import com.phoneagent.app.data.UserMemoryFact
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.system.CapturedNotification
import com.phoneagent.app.system.NotificationStore
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class SmartHelpersV46Test {

    @After
    fun tearDown() {
        NotificationStore.clear()
    }

    @Test
    fun quickTextTemplatesWrapInputAndProvideEmptyStarters() {
        val uzTranslate = QuickTextTemplate.TRANSLATE.wrapInput("Hello world", isUz = true)
        assertTrue(uzTranslate.contains("tarjima qil"))
        assertTrue(uzTranslate.endsWith("Hello world"))

        val enSummary = QuickTextTemplate.SUMMARIZE.wrapInput("Long paragraph here", isUz = false)
        assertTrue(enSummary.contains("Summarize"))
        assertTrue(enSummary.endsWith("Long paragraph here"))

        assertEquals("Tarjima qil: ", QuickTextTemplate.TRANSLATE.wrapInput("   ", isUz = true))
        assertEquals("Proofread and fix: ", QuickTextTemplate.PROOFREAD.emptyStarter(isUz = false))
    }

    @Test
    fun memoryCandidateDetectionRecognizesPersonalFactsAndSkipsSecretsOrDuplicates() {
        val m1 = SmartAssistantHelpers.detectMemoryCandidate("Mening ismim Alisher.", emptyList())
        assertNotNull(m1)
        assertEquals("general", m1?.category)
        assertEquals("Mening ismim Alisher", m1?.fact)

        val m2 = SmartAssistantHelpers.detectMemoryCandidate("Men Android dasturchi bo'lib ishlayman", emptyList())
        assertNotNull(m2)
        assertEquals("work", m2?.category)

        val m3 = SmartAssistantHelpers.detectMemoryCandidate("Onamning raqami +998901234567", emptyList())
        assertNotNull(m3)
        assertEquals("contacts", m3?.category)

        val m4 = SmartAssistantHelpers.detectMemoryCandidate("Eslab qol: men qisqa javoblarni yoqtiraman", emptyList())
        assertNotNull(m4)
        assertEquals("preferences", m4?.category)
        assertEquals("men qisqa javoblarni yoqtiraman", m4?.fact)

        // Must skip questions
        assertNull(SmartAssistantHelpers.detectMemoryCandidate("Mening ismim nima?", emptyList()))

        // Must skip sensitive secrets (passwords/OTP/card)
        assertNull(SmartAssistantHelpers.detectMemoryCandidate("Eslab qol: mening parolim 123456", emptyList()))
        assertNull(SmartAssistantHelpers.detectMemoryCandidate("Remember my OTP code is 998877", emptyList()))

        // Must skip duplicates already stored in memory
        val existing = listOf(UserMemoryFact(id = 1L, fact = "Mening ismim Alisher", category = "general"))
        assertNull(SmartAssistantHelpers.detectMemoryCandidate("Mening ismim Alisher", existing))
    }

    @Test
    fun notificationDigestPromptFormatsRecentMessagesWithReplyableTag() {
        val sample = listOf(
            CapturedNotification(
                key = "k1",
                packageName = "org.telegram.messenger",
                appLabel = "Telegram",
                title = "Sardor",
                text = "Soat 18:00 da uchrashamizmi?",
                timestamp = 1_700_000_000_000L,
                canReply = true
            ),
            CapturedNotification(
                key = "k2",
                packageName = "com.android.mms",
                appLabel = "SMS",
                title = "Bank",
                text = "Hisobingizga o'tkazma keldi",
                timestamp = 1_700_000_060_000L,
                canReply = false
            )
        )
        val prompt = SmartAssistantHelpers.buildNotificationDigestPrompt(sample, isUz = true)
        assertTrue(prompt.contains("Telegram"))
        assertTrue(prompt.contains("[replyable]"))
        assertTrue(prompt.contains("Sardor"))
        assertTrue(prompt.contains("SMS"))
    }

    @Test
    fun orchestratorNotificationDigestHandlesEmptyAndPopulatedStoreCleanly() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v46_digest_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)

        val storedMessages = mutableListOf<ChatMessageEntity>()
        val state = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        val chatDao = object : ChatMessageDao {
            private var seq = 1L
            override suspend fun insert(message: ChatMessageEntity): Long {
                val id = seq++
                storedMessages.add(message.copy(id = id))
                state.value = storedMessages.toList()
                return id
            }
            override fun observeAll(): Flow<List<ChatMessageEntity>> = state
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = storedMessages.takeLast(limit)
            override suspend fun clearAll() { storedMessages.clear(); state.value = emptyList() }
            override suspend fun deleteByThread(threadId: Long) {
                storedMessages.removeAll { it.threadId == threadId }
                state.value = storedMessages.toList()
            }
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {
                storedMessages.removeAll { it.threadId == threadId && it.id >= fromMessageId }
                state.value = storedMessages.toList()
            }
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
        }

        val fakeProvider = mockk<LlmProvider>()
        var capturedPrompt = ""
        coEvery { fakeProvider.generateNextAction(any(), any(), any()) } answers {
            capturedPrompt = secondArg()
            Result.success("""{"thought":"digest","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"1. Telegram (Sardor): 18:00 da uchrashuv."}""")
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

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

        // 1. Empty store -> zero LLM calls, helpful message added
        NotificationStore.clear()
        orchestrator.startNotificationDigest(listenerEnabled = true)
        repeat(40) {
            if (storedMessages.isNotEmpty()) return@repeat
            delay(25)
        }
        assertEquals(1, storedMessages.size)
        assertTrue(storedMessages[0].text.contains("bildirishnomalar yo'q"))

        // 2. Populated store -> calls LLM with formatted digest prompt & saves clean summary
        NotificationStore.upsert(
            key = "tg_1",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            title = "Sardor",
            text = "18:00 da uchrashamizmi?",
            replyHandler = { true }
        )
        orchestrator.startNotificationDigest(listenerEnabled = true)
        repeat(80) {
            if (!orchestrator.isRunning.value && storedMessages.size >= 3) return@repeat
            delay(25)
        }
        assertTrue(capturedPrompt.contains("Telegram"))
        assertTrue(capturedPrompt.contains("Sardor"))
        assertTrue(storedMessages.last().text.contains("18:00 da uchrashuv"))
    }
}

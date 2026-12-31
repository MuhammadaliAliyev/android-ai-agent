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
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentOrchestratorTest {

    private lateinit var settingsRepo: SettingsRepository
    private lateinit var fakeDao: FakeActionLogDao
    private lateinit var fakeChatDao: FakeChatMessageDao
    private lateinit var mockAccessibility: AgentAccessibilityService
    private lateinit var mockSystemActions: SystemActionHandler
    private lateinit var mockVoiceManager: VoiceManager
    private lateinit var safetyGuardrail: SafetyGuardrail

    private class FakeActionLogDao : ActionLogDao {
        val inserted = mutableListOf<ActionLogEntity>()
        private val flow = MutableStateFlow<List<ActionLogEntity>>(emptyList())

        override suspend fun insert(log: ActionLogEntity) {
            inserted.add(log)
            flow.value = inserted.toList()
        }

        override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = flow

        override suspend fun clearAll() {
            inserted.clear()
            flow.value = emptyList()
        }
    }

    private class FakeChatMessageDao : ChatMessageDao {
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
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("orch_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        settingsRepo = SettingsRepository(prefs)
        fakeDao = FakeActionLogDao()
        fakeChatDao = FakeChatMessageDao()
        mockAccessibility = mockk(relaxed = true)
        every { mockAccessibility.getScreenSize() } returns (1080 to 2400)
        coEvery { mockAccessibility.captureAnnotatedVisionFrame(any()) } returns null
        mockSystemActions = mockk(relaxed = true)
        mockVoiceManager = mockk(relaxed = true)
        safetyGuardrail = SafetyGuardrail()
        AgentAccessibilityService.instance = mockAccessibility
    }

    @After
    fun tearDown() {
        AgentAccessibilityService.instance = null
    }

    private fun buildOrchestrator(provider: LlmProvider): AgentOrchestrator {
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), any()) } returns provider
        }
        return AgentOrchestrator(
            llmRouter = router,
            systemActions = mockSystemActions,
            safetyGuardrail = safetyGuardrail,
            settingsRepo = settingsRepo,
            actionLogDao = fakeDao,
            chatMessageDao = fakeChatDao,
            savedWorkflowDao = mockk(relaxed = true),
            voiceManager = mockVoiceManager
        )
    }

    @Test
    fun executesFlashlightAndPressEnterAndPassesPriorContext() = runBlocking {
        settingsRepo.update { it.copy(stepDelayMs = 300, maxSteps = 5, language = "uz", instantLocalCommandsEnabled = false) }

        var uiVersion = 1
        every { mockAccessibility.observeScreenJson(any()) } answers { "[{\"id\":${uiVersion++}}]" }
        every { mockAccessibility.pressEnter(5) } returns true
        every { mockSystemActions.toggleFlashlight(true) } returns true

        var capturedPrompt = ""
        val responses = ArrayDeque(
            listOf(
                """{"thought":"Qidiruvni tasdiqlayman","action":"press_enter","params":{"node_id":5},"is_done":false}""",
                """{"thought":"Chiroqni yoqaman","action":"flashlight","params":{"enable":true},"is_done":false}""",
                """{"thought":"Tayyor","action":"done","params":{},"is_done":true,"message":"Bajarildi!"}"""
            )
        )

        val fakeProvider = object : LlmProvider {
            override val name: String = "FakeLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                if (capturedPrompt.isEmpty()) capturedPrompt = userPrompt
                return Result.success(responses.removeFirst())
            }
        }

        val prior = listOf(
            ChatMessageEntity(id = 1, isUser = true, text = "Telegramni och"),
            ChatMessageEntity(id = 2, isUser = false, text = "Telegram ochildi")
        )
        val orchestrator = buildOrchestrator(fakeProvider)
        val result = orchestrator.runTask("Chiroqni yoq", prior)

        assertEquals("Bajarildi!", result)
        assertTrue(capturedPrompt.contains("Previous Conversation:"))
        assertTrue(capturedPrompt.contains("Telegramni och"))
        verify(exactly = 1) { mockAccessibility.pressEnter(5) }
        verify(exactly = 1) { mockSystemActions.toggleFlashlight(true) }
        assertEquals(3, fakeDao.inserted.size)
    }

    @Test
    fun respectsUserConfiguredMaxSteps() = runBlocking {
        settingsRepo.update { it.copy(maxSteps = 3, stepDelayMs = 300, loopThreshold = 6, language = "en") }

        var counter = 0
        every { mockAccessibility.observeScreenJson(any()) } answers { "[{\"id\":${++counter}}]" }
        every { mockAccessibility.scroll(any()) } returns true

        val infiniteScrollProvider = object : LlmProvider {
            override val name: String = "LoopLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> =
                Result.success("""{"thought":"Keep scrolling","action":"scroll","params":{"direction":"DOWN"},"is_done":false}""")
        }

        val orchestrator = buildOrchestrator(infiniteScrollProvider)
        val result = orchestrator.runTask("Scroll feed")
        assertTrue(result.contains("Reached max steps (3)"))
        assertEquals(3, fakeDao.inserted.size)
    }

    @Test
    fun blocksExecutionInProtectedBankingAppWhenUserDeclines() = runBlocking {
        settingsRepo.update { it.copy(protectBankingApps = true, language = "uz") }

        val field = AgentAccessibilityService::class.java.getDeclaredField("_currentPackage")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val pkgFlow = field.get(null) as MutableStateFlow<String>
        pkgFlow.value = "uz.dida.payme"

        every { mockAccessibility.observeScreenJson(any()) } returns """[{"id":1,"text":"Payme"}]"""

        val neverCalledProvider = object : LlmProvider {
            override val name: String = "Unused"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> =
                error("LLM should not be called before banking approval")
        }

        val orchestrator = buildOrchestrator(neverCalledProvider)
        val job = async { orchestrator.runTask("Balansni tekshir") }
        delay(60)
        safetyGuardrail.resolve(false)
        val result = job.await()
        pkgFlow.value = ""

        assertTrue(result.contains("uz.dida.payme"))
        assertEquals("BLOCKED", fakeDao.inserted.first().status)
    }
}

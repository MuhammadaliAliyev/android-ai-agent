package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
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

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("orch_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        settingsRepo = SettingsRepository(prefs)
        fakeDao = FakeActionLogDao()
        mockAccessibility = mockk(relaxed = true)
        mockSystemActions = mockk(relaxed = true)
        mockVoiceManager = mockk(relaxed = true)
        safetyGuardrail = SafetyGuardrail()
        AgentAccessibilityService.instance = mockAccessibility
    }

    @After
    fun tearDown() {
        AgentAccessibilityService.instance = null
    }

    @Test
    fun executesFlashlightAndCompletesTask() = runBlocking {
        settingsRepo.update { it.copy(stepDelayMs = 300, maxSteps = 5, language = "uz") }

        var uiVersion = 1
        every { mockAccessibility.observeScreenJson() } answers { "[{\"id\":${uiVersion++}}]" }
        every { mockSystemActions.toggleFlashlight(true) } returns true

        val responses = ArrayDeque(
            listOf(
                """{"thought":"Chiroqni yoqaman","action":"flashlight","params":{"enable":true},"requires_confirmation":false,"is_done":false}""",
                """{"thought":"Chiroq yoqildi","action":"done","params":{},"requires_confirmation":false,"is_done":true,"message":"Chiroq yoqildi!"}"""
            )
        )

        val fakeProvider = object : LlmProvider {
            override val name: String = "FakeLLM"
            override suspend fun generateNextAction(systemPrompt: String, userPrompt: String): Result<String> =
                Result.success(responses.removeFirst())
        }
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any()) } returns fakeProvider
        }

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockSystemActions,
            safetyGuardrail = safetyGuardrail,
            settingsRepo = settingsRepo,
            actionLogDao = fakeDao,
            voiceManager = mockVoiceManager
        )

        val result = orchestrator.runTask("Chiroqni yoq")
        assertEquals("Chiroq yoqildi!", result)
        verify(exactly = 1) { mockSystemActions.toggleFlashlight(true) }
        assertEquals(2, fakeDao.inserted.size)
    }

    @Test
    fun respectsUserConfiguredMaxSteps() = runBlocking {
        settingsRepo.update { it.copy(maxSteps = 3, stepDelayMs = 300, loopThreshold = 6, language = "en") }

        var counter = 0
        every { mockAccessibility.observeScreenJson() } answers { "[{\"id\":${++counter}}]" }
        every { mockAccessibility.scroll(any()) } returns true

        val infiniteScrollProvider = object : LlmProvider {
            override val name: String = "LoopLLM"
            override suspend fun generateNextAction(systemPrompt: String, userPrompt: String): Result<String> =
                Result.success("""{"thought":"Keep scrolling","action":"scroll","params":{"direction":"DOWN"},"is_done":false}""")
        }
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any()) } returns infiniteScrollProvider
        }

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockSystemActions,
            safetyGuardrail = safetyGuardrail,
            settingsRepo = settingsRepo,
            actionLogDao = fakeDao,
            voiceManager = mockVoiceManager
        )

        val result = orchestrator.runTask("Scroll feed")
        assertTrue(result.contains("Reached max steps (3)"))
        assertEquals(3, fakeDao.inserted.size)
    }
}

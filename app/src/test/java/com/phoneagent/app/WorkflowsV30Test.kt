package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.WorkflowCodec
import com.phoneagent.app.llm.AgentStepDecision
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.WorkflowsScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.VoiceManager
import com.phoneagent.app.workflow.WorkflowScheduler
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkflowsV30Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var ctx: Context
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var fakeWorkflowDao: FakeSavedWorkflowDao
    private lateinit var fakeLogDao: FakeActionLogDao
    private lateinit var fakeChatDao: FakeChatMessageDao
    private lateinit var mockSystemActions: SystemActionHandler
    private lateinit var mockAccessibility: AgentAccessibilityService

    private class FakeActionLogDao : ActionLogDao {
        val items = mutableListOf<ActionLogEntity>()
        override suspend fun insert(log: ActionLogEntity) { items.add(log) }
        override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(items)
        override suspend fun clearAll() { items.clear() }
    }

    private class FakeChatMessageDao : ChatMessageDao {
        private var seq = 1L
        val items = mutableListOf<ChatMessageEntity>()
        override suspend fun insert(message: ChatMessageEntity): Long {
            val id = seq++
            items.add(message.copy(id = id))
            return id
        }
        override fun observeAll(): Flow<List<ChatMessageEntity>> = MutableStateFlow(items)
        override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = items.takeLast(limit)
        override suspend fun clearAll() { items.clear() }
        override suspend fun deleteByThread(threadId: Long) { items.removeAll { it.threadId == threadId } }
        override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) { items.removeAll { it.threadId == threadId && it.id >= fromMessageId } }
        override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
    }

    private class FakeSavedWorkflowDao : SavedWorkflowDao {
        private var seq = 1L
        val items = mutableListOf<SavedWorkflowEntity>()
        private val flow = MutableStateFlow<List<SavedWorkflowEntity>>(emptyList())

        private fun emit() {
            flow.value = items.sortedByDescending { it.id }
        }

        override suspend fun insert(workflow: SavedWorkflowEntity): Long {
            val id = seq++
            items.add(workflow.copy(id = id))
            emit()
            return id
        }

        override suspend fun update(workflow: SavedWorkflowEntity) {
            val idx = items.indexOfFirst { it.id == workflow.id }
            if (idx >= 0) {
                items[idx] = workflow
                emit()
            }
        }

        override suspend fun deleteById(id: Long) {
            items.removeAll { it.id == id }
            emit()
        }

        override suspend fun getById(id: Long): SavedWorkflowEntity? = items.firstOrNull { it.id == id }

        override fun observeAll(): Flow<List<SavedWorkflowEntity>> = flow

        override suspend fun getEnabledScheduled(): List<SavedWorkflowEntity> =
            items.filter { it.isEnabled && it.scheduleType != SavedWorkflowEntity.SCHEDULE_NONE }

        override suspend fun markExecuted(id: Long, timestamp: Long) {
            val idx = items.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val cur = items[idx]
                items[idx] = cur.copy(runCount = cur.runCount + 1, lastRunAt = timestamp)
                emit()
            }
        }

        override suspend fun setEnabled(id: Long, enabled: Boolean) {
            val idx = items.indexOfFirst { it.id == id }
            if (idx >= 0) {
                items[idx] = items[idx].copy(isEnabled = enabled)
                emit()
            }
        }
    }

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val prefs = ctx.getSharedPreferences("wf_test_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        settingsRepo = SettingsRepository(prefs)
        settingsRepo.update { it.copy(stepDelayMs = 100) }
        fakeWorkflowDao = FakeSavedWorkflowDao()
        fakeLogDao = FakeActionLogDao()
        fakeChatDao = FakeChatMessageDao()
        mockSystemActions = mockk(relaxed = true)
        mockAccessibility = mockk(relaxed = true)
        every { mockAccessibility.observeScreenJson(any()) } returns """[{"id":1,"text":"OK"}]"""
        every { mockAccessibility.getScreenSize() } returns (1080 to 2400)
        coEvery { mockAccessibility.captureAnnotatedVisionFrame(any()) } returns null
        AgentAccessibilityService.instance = mockAccessibility
    }

    @After
    fun tearDown() {
        AgentAccessibilityService.instance = null
    }

    private fun buildOrchestrator(llmCalls: MutableList<String>? = null, provider: LlmProvider? = null): AgentOrchestrator {
        val active = provider ?: object : LlmProvider {
            override val name = "Fake"
            override suspend fun generateNextAction(systemPrompt: String, userPrompt: String, imageBase64Jpeg: String?): Result<String> {
                llmCalls?.add(userPrompt)
                return Result.success("""{"thought":"done","action":"done","params":{},"is_done":true,"message":"LLM fallback done"}""")
            }
        }
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), any()) } returns active
        }
        return AgentOrchestrator(
            llmRouter = router,
            systemActions = mockSystemActions,
            safetyGuardrail = SafetyGuardrail(),
            settingsRepo = settingsRepo,
            actionLogDao = fakeLogDao,
            chatMessageDao = fakeChatDao,
            savedWorkflowDao = fakeWorkflowDao,
            voiceManager = mockk(relaxed = true)
        )
    }

    @Test
    fun workflowCodecRoundTripsStepsAndHandlesCorruptJson() {
        val steps = listOf(
            AgentStepDecision(
                thought = "Open Telegram",
                action = "open_app",
                params = buildJsonObject { put("app", "Telegram") }
            ),
            AgentStepDecision(
                thought = "Scroll down",
                action = "scroll",
                params = buildJsonObject { put("direction", "DOWN") }
            )
        )
        val encoded = WorkflowCodec.encodeSteps(steps)
        val decoded = WorkflowCodec.decodeSteps(encoded)
        assertEquals(2, decoded.size)
        assertEquals("open_app", decoded[0].action)
        assertEquals("Telegram", decoded[0].stringParam("app"))
        assertEquals("DOWN", decoded[1].stringParam("direction"))
        assertTrue(WorkflowCodec.decodeSteps("{broken").isEmpty())
    }

    @Test
    fun dailyDelayComputationRollsOverToTomorrowWhenTimePassed() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 29, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val laterToday = WorkflowScheduler.computeInitialDelayForDaily(15, 0, cal.timeInMillis)
        assertEquals(TimeUnit.MINUTES.toMillis(30), laterToday)

        val alreadyPassed = WorkflowScheduler.computeInitialDelayForDaily(9, 0, cal.timeInMillis)
        assertEquals(TimeUnit.MINUTES.toMillis(18 * 60 + 30), alreadyPassed)
    }

    @Test
    fun workflowSchedulerEnqueuesDailyIntervalAndCancelsDisabled() {
        val scheduler = WorkflowScheduler(ctx)
        val wm = WorkManager.getInstance(ctx)

        val daily = SavedWorkflowEntity(
            id = 42L,
            name = "Morning",
            goal = "Say good morning",
            scheduleType = SavedWorkflowEntity.SCHEDULE_DAILY,
            scheduleHour = 8,
            scheduleMinute = 0,
            isEnabled = true
        )
        scheduler.syncSchedule(daily)
        val dailyInfos = wm.getWorkInfosForUniqueWork(WorkflowScheduler.uniqueWorkName(42L)).get()
        assertEquals(1, dailyInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, dailyInfos.first().state)

        scheduler.syncSchedule(daily.copy(isEnabled = false))
        val cancelledInfos = wm.getWorkInfosForUniqueWork(WorkflowScheduler.uniqueWorkName(42L)).get()
        assertEquals(WorkInfo.State.CANCELLED, cancelledInfos.first().state)

        val interval = SavedWorkflowEntity(
            id = 77L,
            name = "Sync",
            goal = "Check notifications",
            scheduleType = SavedWorkflowEntity.SCHEDULE_INTERVAL,
            intervalHours = 6,
            isEnabled = true
        )
        scheduler.syncSchedule(interval)
        val intervalInfos = wm.getWorkInfosForUniqueWork(WorkflowScheduler.uniqueWorkName(77L)).get()
        assertEquals(1, intervalInfos.size)
        assertEquals(WorkInfo.State.ENQUEUED, intervalInfos.first().state)
    }

    @Test
    fun orchestratorReplaysMacroWithZeroLlmCallsAndIncrementsRunCount() = runBlocking {
        every { mockSystemActions.openApp("Telegram") } returns true
        every { mockAccessibility.scroll("DOWN") } returns true

        val llmCalls = mutableListOf<String>()
        val orchestrator = buildOrchestrator(llmCalls = llmCalls)

        val steps = listOf(
            AgentStepDecision(
                thought = "Open Telegram",
                action = "open_app",
                params = buildJsonObject { put("app", "Telegram") }
            ),
            AgentStepDecision(
                thought = "Scroll feed",
                action = "scroll",
                params = buildJsonObject { put("direction", "DOWN") }
            )
        )
        val id = fakeWorkflowDao.insert(
            SavedWorkflowEntity(
                name = "Telegram Scroll",
                goal = "Open Telegram and scroll",
                stepsJson = WorkflowCodec.encodeSteps(steps),
                useMacroReplay = true
            )
        )
        val workflow = fakeWorkflowDao.getById(id)!!

        val result = orchestrator.runWorkflowNow(workflow)
        assertTrue(result.contains("Telegram Scroll"))
        assertEquals(0, llmCalls.size)
        verify(exactly = 1) { mockSystemActions.openApp("Telegram") }
        verify(exactly = 1) { mockAccessibility.scroll("DOWN") }
        assertEquals(1, fakeWorkflowDao.getById(id)!!.runCount)
    }

    @Test
    fun orchestratorFallsBackToLlmWhenMacroStepFails() = runBlocking {
        every { mockSystemActions.openApp("MissingApp") } returns false
        val llmCalls = mutableListOf<String>()
        val orchestrator = buildOrchestrator(llmCalls = llmCalls)

        val steps = listOf(
            AgentStepDecision(
                thought = "Open MissingApp",
                action = "open_app",
                params = buildJsonObject { put("app", "MissingApp") }
            )
        )
        val id = fakeWorkflowDao.insert(
            SavedWorkflowEntity(
                name = "Fallback Test",
                goal = "Open alternative app",
                stepsJson = WorkflowCodec.encodeSteps(steps),
                useMacroReplay = true
            )
        )
        val result = orchestrator.runWorkflowNow(fakeWorkflowDao.getById(id)!!)
        assertEquals(1, llmCalls.size)
        assertEquals("LLM fallback done", result)
    }

    @Test
    fun sanitizeStepForMacroExcludesSensitiveOtpAndPasswordSteps() {
        val orchestrator = buildOrchestrator()
        val otpStep = AgentStepDecision(
            thought = "Enter code",
            action = "input_text",
            params = buildJsonObject {
                put("node_id", 1)
                put("text", "SMS OTP kod 482910")
            }
        )
        assertNull(orchestrator.sanitizeStepForMacro(otpStep))

        val cardStep = AgentStepDecision(
            thought = "Enter card",
            action = "input_text",
            params = buildJsonObject {
                put("node_id", 2)
                put("text", "8600 1234 5678 9012")
            }
        )
        assertNull(orchestrator.sanitizeStepForMacro(cardStep))

        val safeStep = AgentStepDecision(
            thought = "Open settings",
            action = "open_settings",
            params = buildJsonObject { put("panel", "WIFI") }
        )
        assertNotNull(orchestrator.sanitizeStepForMacro(safeStep))
    }

    @Test
    fun workflowsScreenAllowsCreatingDailyWorkflow() {
        val orchestrator = buildOrchestrator()
        val voiceManager = VoiceManager(
            ctx,
            settingsRepo,
            mockk<CloudSttProvider>(relaxed = true),
            mockk<com.phoneagent.app.voice.CloudTtsProvider>(relaxed = true)
        )
        val localProvider = mockk<LocalSlmProvider>(relaxed = true) {
            every { isModelLoaded } returns MutableStateFlow(false)
            every { loadedModelName } returns MutableStateFlow(null)
            every { activeBackend } returns MutableStateFlow("NONE")
            every { lastTokensPerSec } returns MutableStateFlow(0f)
        }
        val downloadManager = mockk<com.phoneagent.app.llm.LocalModelDownloadManager>(relaxed = true) {
            every { downloadState } returns MutableStateFlow(com.phoneagent.app.llm.ModelDownloadState.Idle)
            every { downloadedModels } returns MutableStateFlow(emptyList())
        }
        val vm = MainViewModel(
            orchestrator = orchestrator,
            settingsRepo = settingsRepo,
            actionLogDao = fakeLogDao,
            savedWorkflowDao = fakeWorkflowDao,
            workflowScheduler = WorkflowScheduler(ctx),
            voiceManager = voiceManager,
            safetyGuardrail = SafetyGuardrail(),
            cloudApiProvider = mockk<CloudApiProvider>(relaxed = true),
            localSlmProvider = localProvider,
            localModelDownloadManager = downloadManager
        )

        composeRule.setContent {
            PhoneAgentTheme {
                WorkflowsScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("import_workflows_button").assertIsDisplayed()
        composeRule.onNodeWithTag("export_workflows_button").assertIsDisplayed()
        composeRule.onNodeWithTag("add_workflow_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("workflow_name_input").performTextInput("Evening Alarm")
        composeRule.onNodeWithTag("workflow_goal_input").performTextInput("Set alarm for 07:00")
        composeRule.onNodeWithTag("schedule_daily_chip").performClick()
        composeRule.onNodeWithTag("workflow_save_confirm").performClick()

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Evening Alarm").assertIsDisplayed()
    }

    @Test
    fun workflowCodecExportsAndImportsBackupBundleSafely() {
        val original = listOf(
            SavedWorkflowEntity(
                id = 9L,
                name = "Morning Brief",
                goal = "Read latest Telegram notification",
                stepsJson = WorkflowCodec.encodeSteps(
                    listOf(
                        AgentStepDecision(
                            thought = "Read notifications",
                            action = "read_notifications",
                            params = buildJsonObject { put("app", "Telegram") }
                        )
                    )
                ),
                scheduleType = SavedWorkflowEntity.SCHEDULE_DAILY,
                scheduleHour = 8,
                scheduleMinute = 30,
                runCount = 12
            )
        )
        val json = WorkflowCodec.exportBackup(original)
        val imported = WorkflowCodec.importBackup(json).getOrThrow()
        assertEquals(1, imported.size)
        assertEquals("Morning Brief", imported.first().name)
        assertEquals(0L, imported.first().id)
        assertEquals(0, imported.first().runCount)
        assertEquals(8, imported.first().scheduleHour)
        assertEquals(30, imported.first().scheduleMinute)
        assertEquals(1, WorkflowCodec.decodeSteps(imported.first().stepsJson).size)

        assertTrue(WorkflowCodec.importBackup("not-json").isFailure)
        assertTrue(WorkflowCodec.importBackup("   ").isFailure)
    }
}

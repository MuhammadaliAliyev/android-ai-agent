package com.phoneagent.app

import android.Manifest
import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.FullBackupCodec
import com.phoneagent.app.data.ReminderPreset
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SmartTaskItem
import com.phoneagent.app.data.TaskReminderHelper
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.ChatHomeScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.CloudTtsProvider
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class TaskRemindersV62Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val utc = TimeZone.getTimeZone("UTC")

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        Calendar.getInstance(utc).apply {
            set(y, m, d, h, min, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun presets_computeExpectedDueTimes() {
        val morning = at(2026, Calendar.JUNE, 10, 8, 0)
        assertEquals(morning + 3_600_000L, TaskReminderHelper.computePresetDue(ReminderPreset.IN_1_HOUR, morning, utc))
        assertEquals(at(2026, Calendar.JUNE, 10, 20, 0), TaskReminderHelper.computePresetDue(ReminderPreset.TONIGHT_20, morning, utc))
        assertEquals(at(2026, Calendar.JUNE, 11, 9, 0), TaskReminderHelper.computePresetDue(ReminderPreset.TOMORROW_09, morning, utc))

        // After 20:00 the "tonight" preset rolls to tomorrow 20:00
        val late = at(2026, Calendar.JUNE, 10, 21, 30)
        assertEquals(at(2026, Calendar.JUNE, 11, 20, 0), TaskReminderHelper.computePresetDue(ReminderPreset.TONIGHT_20, late, utc))
    }

    @Test
    fun labelsAndOverdue_workInUzAndEn() {
        val now = at(2026, Calendar.JUNE, 10, 8, 0)
        assertEquals("Bugun 20:00", TaskReminderHelper.formatDueLabel(at(2026, Calendar.JUNE, 10, 20, 0), now, true, utc))
        assertEquals("Tomorrow 09:00", TaskReminderHelper.formatDueLabel(at(2026, Calendar.JUNE, 11, 9, 0), now, false, utc))
        assertEquals("Ertaga 09:00", TaskReminderHelper.formatDueLabel(at(2026, Calendar.JUNE, 11, 9, 0), now, true, utc))

        val task = SmartTaskItem(id = 1, title = "t", dueAt = now - 1000L)
        assertTrue(TaskReminderHelper.isOverdue(task, now))
        assertFalse(TaskReminderHelper.isOverdue(task.copy(isDone = true), now))
        assertFalse(TaskReminderHelper.isOverdue(task.copy(dueAt = 0L), now))
        assertEquals(0L, TaskReminderHelper.delayUntil(now - 5L, now))
        assertEquals(5_000L, TaskReminderHelper.delayUntil(now + 5_000L, now))
    }

    @Test
    fun repository_persistsDueAndMarkDoneAndOldJsonStillLoads() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "v62_prefs_${System.nanoTime()}"
        val prefs = ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        // Legacy (v6.1) JSON without dueAt must still load
        prefs.edit().putString(
            "smart_tasks",
            """[{"id":1,"title":"Eski vazifa","isDone":false,"createdAt":1,"sourceThreadId":1}]"""
        ).commit()
        val repo = SettingsRepository(prefs)
        assertEquals(0L, repo.smartTasks.value.single().dueAt)

        repo.setSmartTaskDue(1L, 123456789L)
        val reloaded = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertEquals(123456789L, reloaded.smartTasks.value.single().dueAt)

        reloaded.markSmartTaskDone(1L)
        assertTrue(reloaded.smartTasks.value.single().isDone)

        // Backup v2 round-trip keeps reminder time
        val json = FullBackupCodec.exportAll(
            settings = reloaded.settings.value,
            memories = emptyList(),
            workflows = emptyList(),
            smartTasks = listOf(SmartTaskItem(id = 5, title = "Backup", dueAt = 777L))
        )
        val restored = FullBackupCodec.importAll(json).getOrThrow()
        assertEquals(777L, restored.smartTasks.single().dueAt)
    }

    @Test
    fun composeUi_reminderMenuSetsAndClearsDueTime() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        shadowOf(ctx as android.app.Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val prefs = ctx.getSharedPreferences("v62_ui_${System.nanoTime()}", Context.MODE_PRIVATE)
        val settingsRepo = SettingsRepository(prefs)
        settingsRepo.update { it.copy(apiKey = "test-key-v62") }
        val task = settingsRepo.addSmartTask("Hisobot yuborish")!!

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
        val guardrail = SafetyGuardrail()
        val voiceManager = VoiceManager(
            ctx, settingsRepo,
            mockk<CloudSttProvider>(relaxed = true),
            mockk<CloudTtsProvider>(relaxed = true)
        )
        val cloudProvider = mockk<CloudApiProvider>(relaxed = true)
        val localProvider = mockk<LocalSlmProvider>(relaxed = true) {
            every { isModelLoaded } returns MutableStateFlow(false)
            every { loadedModelName } returns MutableStateFlow(null)
            every { activeBackend } returns MutableStateFlow("NONE")
            every { lastTokensPerSec } returns MutableStateFlow(0f)
            every { getMemorySummaryMb() } returns (2048L to 8192L)
        }
        val downloadManager = mockk<LocalModelDownloadManager>(relaxed = true) {
            every { downloadState } returns MutableStateFlow(ModelDownloadState.Idle)
            every { downloadedModels } returns MutableStateFlow(emptyList())
        }
        val router = HybridLlmRouter(localProvider, cloudProvider, settingsRepo)
        val workflowDao = mockk<com.phoneagent.app.data.SavedWorkflowDao>(relaxed = true) {
            every { observeAll() } returns MutableStateFlow(emptyList())
        }
        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk(relaxed = true),
            safetyGuardrail = guardrail,
            settingsRepo = settingsRepo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = workflowDao,
            voiceManager = voiceManager
        )
        val vm = MainViewModel(
            orchestrator = orchestrator,
            settingsRepo = settingsRepo,
            actionLogDao = logDao,
            savedWorkflowDao = workflowDao,
            workflowScheduler = mockk(relaxed = true),
            voiceManager = voiceManager,
            safetyGuardrail = guardrail,
            cloudApiProvider = cloudProvider,
            localSlmProvider = localProvider,
            localModelDownloadManager = downloadManager
        )

        composeRule.setContent { PhoneAgentTheme { ChatHomeScreen(vm = vm) } }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("smart_tasks_chip").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_tasks_sheet").assertIsDisplayed()

        composeRule.onNodeWithTag("task_reminder_button_${task.id}")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_IN_1_HOUR_${task.id}")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue(vm.smartTasks.value.single().dueAt > System.currentTimeMillis())
        composeRule.onNodeWithTag("task_due_label_${task.id}", useUnmergedTree = true).assertExists()

        composeRule.onNodeWithTag("task_reminder_button_${task.id}")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reminder_clear_${task.id}")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(0L, vm.smartTasks.value.single().dueAt)
    }
}

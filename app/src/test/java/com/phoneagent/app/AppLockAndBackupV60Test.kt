package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AssistantTone
import com.phoneagent.app.data.ChatFontScale
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.FullBackupCodec
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SmartTaskItem
import com.phoneagent.app.data.UserMemoryFact
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.AppLockGateOverlay
import com.phoneagent.app.ui.screens.AppLockPolicy
import com.phoneagent.app.ui.screens.SettingsScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.CloudTtsProvider
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AppLockAndBackupV60Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appLockPolicy_enforcesGracePeriodAndDisabledFlag() {
        val t0 = 1_000_000L
        assertFalse(AppLockPolicy.shouldRelock(appLockEnabled = false, backgroundedAtMs = t0, nowMs = t0 + 60_000L))
        assertFalse(AppLockPolicy.shouldRelock(appLockEnabled = true, backgroundedAtMs = 0L, nowMs = t0 + 60_000L))
        assertFalse(AppLockPolicy.shouldRelock(appLockEnabled = true, backgroundedAtMs = t0, nowMs = t0 + 5_000L))
        assertTrue(AppLockPolicy.shouldRelock(appLockEnabled = true, backgroundedAtMs = t0, nowMs = t0 + AppLockPolicy.DEFAULT_GRACE_MS))
        assertTrue(AppLockPolicy.shouldRelock(appLockEnabled = true, backgroundedAtMs = t0, nowMs = t0 + 30_000L))
    }

    @Test
    fun settingsRepository_persistsAppLockAndRestoresSmartTasksWithoutDuplicates() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "v60_prefs_${System.nanoTime()}"
        val repo = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertFalse(repo.settings.value.appLockEnabled)

        repo.update { it.copy(appLockEnabled = true) }
        repo.addSmartTask("Hujjat tayyorlash")

        val restoredCount = repo.restoreSmartTasks(
            listOf(
                SmartTaskItem(id = 10L, title = "hujjat tayyorlash", isDone = false),
                SmartTaskItem(id = 11L, title = "Kitob o'qish", isDone = true),
                SmartTaskItem(id = 12L, title = "Sport", isDone = false)
            )
        )
        assertEquals(2, restoredCount)
        assertEquals(3, repo.smartTasks.value.size)
        assertTrue(repo.smartTasks.value.any { it.title == "Kitob o'qish" && it.isDone })

        val reloaded = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertTrue(reloaded.settings.value.appLockEnabled)
        assertEquals(3, reloaded.smartTasks.value.size)
    }

    @Test
    fun fullBackupCodecV2_roundTripsSmartTasksAndNewSettingsWithoutLeakingApiKeys() {
        val originalSettings = AgentSettings(
            apiKey = "SECRET_SHOULD_NEVER_EXPORT",
            fallbackApiKey = "SECRET_FALLBACK_KEY",
            language = "en",
            assistantTone = AssistantTone.CONCISE,
            chatFontScale = ChatFontScale.LARGE,
            tokenBudgetLimit = 500_000L,
            smartClipboardEnabled = false,
            responseCacheEnabled = false,
            appLockEnabled = true
        )
        val memories = listOf(UserMemoryFact(id = 1L, fact = "Lives in Tashkent", category = "general"))
        val workflows = listOf(SavedWorkflowEntity(id = 1L, name = "Morning", goal = "Daily briefing"))
        val tasks = listOf(
            SmartTaskItem(id = 1L, title = "Finish v6.0 release", isDone = false),
            SmartTaskItem(id = 2L, title = "Buy groceries", isDone = true)
        )

        val exportedJson = FullBackupCodec.exportAll(originalSettings, memories, workflows, tasks)
        assertFalse(exportedJson.contains("SECRET_SHOULD_NEVER_EXPORT"))
        assertFalse(exportedJson.contains("SECRET_FALLBACK_KEY"))
        assertTrue(exportedJson.contains("\"formatVersion\": 2"))
        assertTrue(exportedJson.contains("Finish v6.0 release"))

        val imported = FullBackupCodec.importAll(exportedJson).getOrThrow()
        assertEquals(1, imported.memories.size)
        assertEquals(1, imported.workflows.size)
        assertEquals(2, imported.smartTasks.size)
        assertTrue(imported.smartTasks.any { it.title == "Buy groceries" && it.isDone })

        val applied = FullBackupCodec.applySnapshotToSettings(
            current = AgentSettings(apiKey = "KEEP_EXISTING_KEY"),
            snap = imported.settingsSnapshot
        )
        assertEquals("KEEP_EXISTING_KEY", applied.apiKey)
        assertEquals(AssistantTone.CONCISE, applied.assistantTone)
        assertEquals(ChatFontScale.LARGE, applied.chatFontScale)
        assertEquals(500_000L, applied.tokenBudgetLimit)
        assertFalse(applied.smartClipboardEnabled)
        assertFalse(applied.responseCacheEnabled)
        assertTrue(applied.appLockEnabled)
    }

    @Test
    fun fullBackupCodecV2_remainsBackwardsCompatibleWithV1BackupJson() {
        val legacyV1Json = """
            {
              "formatVersion": 1,
              "exportedAt": 1700000000000,
              "settings": {
                "language": "uz",
                "maxSteps": 12
              },
              "memories": [
                {"id": 1, "fact": "Legacy fact", "category": "general", "createdAt": 1700000000000}
              ],
              "workflows": []
            }
        """.trimIndent()

        val restored = FullBackupCodec.importAll(legacyV1Json).getOrThrow()
        assertEquals(1, restored.memories.size)
        assertTrue(restored.smartTasks.isEmpty())
        val applied = FullBackupCodec.applySnapshotToSettings(AgentSettings(), restored.settingsSnapshot)
        assertEquals(12, applied.maxSteps)
        assertTrue(applied.smartClipboardEnabled)
        assertTrue(applied.responseCacheEnabled)
        assertFalse(applied.appLockEnabled)
    }

    @Test
    fun composeUi_appLockGateOverlayDisplaysAndTriggersUnlockCallback() {
        var unlockRequests = 0
        composeRule.setContent {
            PhoneAgentTheme {
                AppLockGateOverlay(
                    isUz = true,
                    onUnlockRequest = { unlockRequests++ }
                )
            }
        }
        composeRule.onNodeWithTag("app_lock_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("app_lock_unlock_button").assertIsDisplayed().performClick()
        assertEquals(1, unlockRequests)
    }

    @Test
    fun settingsScreen_displaysAppLockAndResponseCacheToggles() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v60_ui_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        val settingsRepo = SettingsRepository(prefs)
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
            ctx,
            settingsRepo,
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
        val workflowDao = mockk<SavedWorkflowDao>(relaxed = true) {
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

        composeRule.setContent {
            PhoneAgentTheme {
                SettingsScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("settings_tab_privacy").performClick()
        composeRule.onNodeWithTag("app_lock_switch").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_tab_storage").performClick()
        composeRule.onNodeWithTag("response_cache_switch").performScrollTo().assertIsDisplayed()
    }
}

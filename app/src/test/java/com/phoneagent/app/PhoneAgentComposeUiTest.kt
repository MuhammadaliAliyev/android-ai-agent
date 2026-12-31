package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.ChatHomeScreen
import com.phoneagent.app.ui.screens.SettingsScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.VoiceManager
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhoneAgentComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createViewModel(): MainViewModel {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("ui_test_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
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
            mockk<com.phoneagent.app.voice.CloudTtsProvider>(relaxed = true)
        )
        val cloudProvider = mockk<CloudApiProvider>(relaxed = true)
        val localProvider = mockk<LocalSlmProvider>(relaxed = true) {
            io.mockk.every { isModelLoaded } returns MutableStateFlow(false)
            io.mockk.every { loadedModelName } returns MutableStateFlow(null)
            io.mockk.every { activeBackend } returns MutableStateFlow("NONE")
            io.mockk.every { lastTokensPerSec } returns MutableStateFlow(0f)
            io.mockk.every { getMemorySummaryMb() } returns (2048L to 8192L)
        }
        val downloadManager = mockk<com.phoneagent.app.llm.LocalModelDownloadManager>(relaxed = true) {
            io.mockk.every { downloadState } returns MutableStateFlow(com.phoneagent.app.llm.ModelDownloadState.Idle)
            io.mockk.every { downloadedModels } returns MutableStateFlow(emptyList())
        }
        val router = HybridLlmRouter(localProvider, cloudProvider, settingsRepo)
        val workflowDao = mockk<com.phoneagent.app.data.SavedWorkflowDao>(relaxed = true) {
            io.mockk.every { observeAll() } returns MutableStateFlow(emptyList())
        }
        val workflowScheduler = mockk<com.phoneagent.app.workflow.WorkflowScheduler>(relaxed = true)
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
        return MainViewModel(
            orchestrator = orchestrator,
            settingsRepo = settingsRepo,
            actionLogDao = logDao,
            savedWorkflowDao = workflowDao,
            workflowScheduler = workflowScheduler,
            voiceManager = voiceManager,
            safetyGuardrail = guardrail,
            cloudApiProvider = cloudProvider,
            localSlmProvider = localProvider,
            localModelDownloadManager = downloadManager
        )
    }

    @Test
    fun chatHomeScreenDisplaysVisionThemeQuickControlsAndAcceptsInput() {
        val vm = createViewModel()
        composeRule.setContent {
            PhoneAgentTheme {
                ChatHomeScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("theme_toggle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("vision_mode_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_tuning_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("quick_prompts_button").assertIsDisplayed()
        composeRule.onNodeWithTag("mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("live_mode_button").assertIsDisplayed()
        composeRule.onNodeWithTag("command_input").assertIsDisplayed()
        composeRule.onNodeWithTag("command_input").performTextInput("Salom, qalaysan?")
        composeRule.onNodeWithTag("send_button").assertIsDisplayed()
    }

    @Test
    fun settingsScreenAllowsChangingVisionThemeMaxStepsPrivacyAndSttEngine() {
        val vm = createViewModel()
        composeRule.setContent {
            PhoneAgentTheme {
                SettingsScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("vision_auto_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("vision_always_chip").performClick()

        composeRule.onNodeWithTag("max_steps_value").assertTextEquals("15")
        composeRule.onNodeWithTag("max_steps_plus").performClick()
        composeRule.onNodeWithTag("max_steps_value").assertTextEquals("16")
        composeRule.onNodeWithTag("max_steps_minus").performClick()
        composeRule.onNodeWithTag("max_steps_minus").performClick()
        composeRule.onNodeWithTag("max_steps_value").assertTextEquals("14")

        composeRule.onNodeWithTag("settings_tab_voice").performClick()
        composeRule.onNodeWithTag("theme_dark_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stt_android_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("stt_cloud_chip").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_tab_privacy").performClick()
        composeRule.onNodeWithTag("redact_sensitive_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("protect_banking_switch").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_tab_storage").performClick()
        composeRule.onNodeWithTag("clear_cache_button").performScrollTo().assertIsDisplayed()
    }
}

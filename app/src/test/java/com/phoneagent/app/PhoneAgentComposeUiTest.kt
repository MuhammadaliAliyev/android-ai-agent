package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.ChatHomeScreen
import com.phoneagent.app.ui.screens.SettingsScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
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
        val dao = object : ActionLogDao {
            override suspend fun insert(log: ActionLogEntity) {}
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun clearAll() {}
        }
        val guardrail = SafetyGuardrail()
        val voiceManager = VoiceManager(ctx)
        val cloudProvider = mockk<CloudApiProvider>(relaxed = true)
        val localProvider = mockk<LocalSlmProvider>(relaxed = true) {
            io.mockk.every { isModelLoaded } returns MutableStateFlow(false)
            io.mockk.every { lastTokensPerSec } returns MutableStateFlow(0f)
            io.mockk.every { getMemorySummaryMb() } returns (2048L to 8192L)
        }
        val router = HybridLlmRouter(localProvider, cloudProvider, settingsRepo)
        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk(relaxed = true),
            safetyGuardrail = guardrail,
            settingsRepo = settingsRepo,
            actionLogDao = dao,
            voiceManager = voiceManager
        )
        return MainViewModel(
            orchestrator = orchestrator,
            settingsRepo = settingsRepo,
            actionLogDao = dao,
            voiceManager = voiceManager,
            safetyGuardrail = guardrail,
            cloudApiProvider = cloudProvider,
            localSlmProvider = localProvider
        )
    }

    @Test
    fun chatHomeScreenDisplaysMicAndAcceptsCommandInput() {
        val vm = createViewModel()
        composeRule.setContent {
            PhoneAgentTheme {
                ChatHomeScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("mic_button").assertIsDisplayed()
        composeRule.onNodeWithTag("command_input").assertIsDisplayed()
        composeRule.onNodeWithTag("command_input").performTextInput("Telegramni och")
        composeRule.onNodeWithTag("send_button").assertIsDisplayed()
    }

    @Test
    fun settingsScreenAllowsChangingMaxSteps() {
        val vm = createViewModel()
        composeRule.setContent {
            PhoneAgentTheme {
                SettingsScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("max_steps_value").assertTextEquals("15")
        composeRule.onNodeWithTag("max_steps_plus").performClick()
        composeRule.onNodeWithTag("max_steps_value").assertTextEquals("16")
        composeRule.onNodeWithTag("max_steps_minus").performClick()
        composeRule.onNodeWithTag("max_steps_minus").performClick()
        composeRule.onNodeWithTag("max_steps_value").assertTextEquals("14")
    }
}

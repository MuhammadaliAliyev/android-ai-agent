package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SlashCommandCatalog
import com.phoneagent.app.data.SlashCommandId
import com.phoneagent.app.data.SlashResolution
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SlashCommandsAndTtsPlayerV57Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun slashCatalog_showsSuggestionsOnlyForActiveCommandPrefixAndMatchesAliases() {
        assertTrue(SlashCommandCatalog.shouldShowSuggestions("/"))
        assertTrue(SlashCommandCatalog.shouldShowSuggestions("/tar"))
        assertFalse(SlashCommandCatalog.shouldShowSuggestions("Salom"))
        assertFalse(SlashCommandCatalog.shouldShowSuggestions("/tarjima Hello"))
        assertFalse(SlashCommandCatalog.shouldShowSuggestions("/tar\nline2"))

        val allTop = SlashCommandCatalog.matching("/", isUz = true)
        assertEquals(6, allTop.size)

        val tarMatches = SlashCommandCatalog.matching("/tar", isUz = true)
        assertTrue(tarMatches.isNotEmpty())
        assertEquals(SlashCommandId.TRANSLATE, tarMatches.first().id)

        val aliasMatches = SlashCommandCatalog.matching("/calc", isUz = true)
        assertTrue(aliasMatches.any { it.id == SlashCommandId.CALCULATE })

        val noteMatches = SlashCommandCatalog.matching("/note", isUz = false)
        assertEquals(SlashCommandId.VOICE_NOTE, noteMatches.first().id)
    }

    @Test
    fun slashCatalog_resolvesInstantActionsAndExpandedPrompts() {
        val briefAction = SlashCommandCatalog.resolve("/kunlik", isUz = true)
        assertEquals(SlashResolution.Action(SlashCommandId.DAILY_BRIEF), briefAction)

        val noteAction = SlashCommandCatalog.resolve("/note", isUz = false)
        assertEquals(SlashResolution.Action(SlashCommandId.VOICE_NOTE), noteAction)

        val clearAction = SlashCommandCatalog.resolve("/tozala", isUz = true)
        assertEquals(SlashResolution.Action(SlashCommandId.CLEAR_CHAT), clearAction)

        // Parameterized command without arg returns null
        assertNull(SlashCommandCatalog.resolve("/tarjima", isUz = true))

        // Parameterized command with arg expands cleanly
        val tr = SlashCommandCatalog.resolve("/tarjima Good morning", isUz = true)
        assertTrue(tr is SlashResolution.Prompt)
        assertTrue((tr as SlashResolution.Prompt).promptText.contains("Good morning"))
        assertTrue(tr.promptText.contains("tarjima"))

        // /hisob passes raw math expression cleanly for OfflineCalculator
        val calc = SlashCommandCatalog.resolve("/hisob 15% of 240000", isUz = true)
        assertEquals(SlashResolution.Prompt("15% of 240000"), calc)

        // Non-slash or unknown command returns null
        assertNull(SlashCommandCatalog.resolve("oddly normal message", isUz = true))
        assertNull(SlashCommandCatalog.resolve("/unknown_xyz", isUz = true))
    }

    @Test
    fun slashCatalog_cyclesAndFormatsTtsSpeedsCleanly() {
        assertEquals(1.25f, SlashCommandCatalog.nextTtsSpeed(1.0f), 0.001f)
        assertEquals(1.5f, SlashCommandCatalog.nextTtsSpeed(1.25f), 0.001f)
        assertEquals(0.85f, SlashCommandCatalog.nextTtsSpeed(1.5f), 0.001f)
        assertEquals(1.0f, SlashCommandCatalog.nextTtsSpeed(0.85f), 0.001f)

        assertEquals("1.0x", SlashCommandCatalog.formatTtsSpeed(1.0f))
        assertEquals("1.25x", SlashCommandCatalog.formatTtsSpeed(1.25f))
        assertEquals("1.5x", SlashCommandCatalog.formatTtsSpeed(1.5f))
        assertEquals("0.85x", SlashCommandCatalog.formatTtsSpeed(0.85f))
    }

    @Test
    fun composeUi_slashMenuCompactAiChipAndTtsSpeedCycleWork() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v57_ui_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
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

        // Verify TTS speed cycling through ViewModel persists to SettingsRepository
        assertEquals(1.0f, vm.settings.value.ttsSpeed, 0.001f)
        val nextSpeed = vm.cycleTtsSpeed()
        assertEquals(1.25f, nextSpeed, 0.001f)
        assertEquals(1.25f, vm.settings.value.ttsSpeed, 0.001f)

        composeRule.setContent {
            PhoneAgentTheme {
                ChatHomeScreen(vm = vm)
            }
        }

        // Compact AI mode cycler chip is displayed and cycles mode on tap
        val initialMode = vm.settings.value.aiMode
        composeRule.onNodeWithTag("ai_mode_chip").assertIsDisplayed().performClick()
        val expectedNextMode = when (initialMode) {
            AiMode.HYBRID_AUTO -> AiMode.CLOUD_API
            AiMode.CLOUD_API -> AiMode.LOCAL
            AiMode.LOCAL -> AiMode.HYBRID_AUTO
        }
        assertEquals(expectedNextMode, vm.settings.value.aiMode)

        // Typing "/" opens the floating slash command menu
        composeRule.onNodeWithTag("command_input").performTextInput("/tar")
        composeRule.onNodeWithTag("slash_command_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("slash_cmd_translate").assertIsDisplayed().performClick()
    }
}

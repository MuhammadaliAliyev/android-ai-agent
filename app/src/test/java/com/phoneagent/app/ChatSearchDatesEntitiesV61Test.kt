package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatEnhancementsHelper
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.EntityActionKind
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ChatSearchDatesEntitiesV61Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dayDivider_formatsTodayYesterdaySameYearAndPriorYearInUzAndEn() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = Calendar.getInstance(utc).apply {
            set(2026, Calendar.DECEMBER, 31, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterday = now - 24L * 60L * 60L * 1000L
        val sameYear = Calendar.getInstance(utc).apply {
            set(2026, Calendar.MARCH, 15, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val priorYear = Calendar.getInstance(utc).apply {
            set(2025, Calendar.OCTOBER, 5, 18, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals("Bugun", ChatEnhancementsHelper.formatDayDividerLabel(now, now, isUz = true, timeZone = utc))
        assertEquals("Today", ChatEnhancementsHelper.formatDayDividerLabel(now, now, isUz = false, timeZone = utc))
        assertEquals("Kecha", ChatEnhancementsHelper.formatDayDividerLabel(yesterday, now, isUz = true, timeZone = utc))
        assertEquals("Yesterday", ChatEnhancementsHelper.formatDayDividerLabel(yesterday, now, isUz = false, timeZone = utc))
        assertEquals("15 Mart", ChatEnhancementsHelper.formatDayDividerLabel(sameYear, now, isUz = true, timeZone = utc))
        assertEquals("Mar 15", ChatEnhancementsHelper.formatDayDividerLabel(sameYear, now, isUz = false, timeZone = utc))
        assertEquals("5 Oktabr 2025", ChatEnhancementsHelper.formatDayDividerLabel(priorYear, now, isUz = true, timeZone = utc))
        assertEquals("Oct 5, 2025", ChatEnhancementsHelper.formatDayDividerLabel(priorYear, now, isUz = false, timeZone = utc))
        assertTrue(ChatEnhancementsHelper.dayKey(now, utc) != ChatEnhancementsHelper.dayKey(yesterday, utc))
    }

    @Test
    fun inChatSearch_findsCaseInsensitiveMatchesAcrossConversation() {
        val msgs = listOf(
            ChatMessage(id = 1L, isUser = true, text = "Salom, Kotlin haqida aytib ber"),
            ChatMessage(id = 2L, isUser = false, text = "KOTLIN zamonaviy til hisoblanadi."),
            ChatMessage(id = 3L, isUser = true, text = "Rahmat"),
            ChatMessage(id = 4L, isUser = false, text = "Kotlin Coroutines juda qulay.")
        )

        assertEquals(emptyList<Int>(), ChatEnhancementsHelper.findMatchingMessageIndices(msgs, "   "))
        assertEquals(listOf(0, 1, 3), ChatEnhancementsHelper.findMatchingMessageIndices(msgs, "kotlin"))
        assertEquals(listOf(3), ChatEnhancementsHelper.findMatchingMessageIndices(msgs, "coroutines"))
        assertEquals(emptyList<Int>(), ChatEnhancementsHelper.findMatchingMessageIndices(msgs, "python"))
    }

    @Test
    fun entityExtractor_detectsPhoneEmailCalendarUrlAndIgnoresCodeAndCards() {
        val reply = """
            Bog'lanish uchun +998 90 123 45 67 ga qo'ng'iroq qiling yoki support@phoneagent.uz ga yozing.
            Ertaga 14:30 da uchrashuv rejalashtirildi.
            Batafsil: https://developer.android.com/compose
        """.trimIndent()

        val actions = ChatEnhancementsHelper.extractEntityActions(reply, isUz = true, maxActions = 4)
        assertEquals(4, actions.size)
        assertEquals(EntityActionKind.CALL, actions[0].kind)
        assertEquals("+998901234567", actions[0].value)
        assertEquals(EntityActionKind.EMAIL, actions[1].kind)
        assertEquals("support@phoneagent.uz", actions[1].value)
        assertEquals(EntityActionKind.CALENDAR, actions[2].kind)
        assertTrue(actions[2].value.contains("14:30"))
        assertEquals(EntityActionKind.OPEN_URL, actions[3].kind)
        assertEquals("https://developer.android.com/compose", actions[3].value)

        // Default maxActions = 3 caps chips neatly
        assertEquals(3, ChatEnhancementsHelper.extractEntityActions(reply, isUz = true).size)

        // Code blocks and 16-digit card numbers must NOT spawn action chips
        val codeAndCard = """
            Karta raqami: 8600 1234 5678 9012
            ```kotlin
            val email = "test@example.com"
            val phone = "+998901234567"
            val url = "https://example.com"
            ```
        """.trimIndent()
        assertTrue(ChatEnhancementsHelper.extractEntityActions(codeAndCard, isUz = true).isEmpty())
    }

    @Test
    fun slashCatalog_matchesAndResolvesFindInChatCommand() {
        val matchesUz = SlashCommandCatalog.matching("/qid", isUz = true)
        assertTrue(matchesUz.any { it.id == SlashCommandId.FIND_IN_CHAT })

        val matchesEn = SlashCommandCatalog.matching("/find", isUz = false)
        assertTrue(matchesEn.any { it.id == SlashCommandId.FIND_IN_CHAT })

        assertEquals(
            SlashResolution.Action(SlashCommandId.FIND_IN_CHAT),
            SlashCommandCatalog.resolve("/qidir", isUz = true)
        )
        assertEquals(
            SlashResolution.Action(SlashCommandId.FIND_IN_CHAT),
            SlashCommandCatalog.resolve("/search", isUz = false)
        )
    }

    @Test
    fun composeUi_rendersDateDividersAndEntityChips() {
        val now = System.currentTimeMillis()
        val twoDaysAgo = now - 2L * 24L * 60L * 60L * 1000L
        val vm = buildTestViewModel(
            messages = listOf(
                ChatMessageEntity(
                    id = 1L,
                    isUser = true,
                    text = "Salom, yordam kerak",
                    timestamp = twoDaysAgo,
                    threadId = 1L
                ),
                ChatMessageEntity(
                    id = 2L,
                    isUser = false,
                    text = "Aloqa: +998 90 555 44 33 va info@uzapp.uz",
                    timestamp = now,
                    threadId = 1L
                )
            )
        )

        composeRule.setContent {
            PhoneAgentTheme {
                ChatHomeScreen(vm = vm)
            }
        }
        composeRule.waitForIdle()

        // Different calendar days -> both messages get their own date divider
        composeRule.onNodeWithTag("date_divider_1").assertIsDisplayed()
        composeRule.onNodeWithTag("date_divider_2").assertIsDisplayed()

        // Assistant message renders 0-token Call & Email entity action chips
        composeRule.onNodeWithTag("entity_action_2_0").assertIsDisplayed()
        composeRule.onNodeWithTag("entity_action_2_1").assertIsDisplayed()
    }

    @Test
    fun composeUi_inChatFindBarCountsNavigatesAndCloses() {
        val now = System.currentTimeMillis()
        val vm = buildTestViewModel(
            messages = listOf(
                ChatMessageEntity(
                    id = 10L,
                    isUser = true,
                    text = "Compose haqida qisqacha ma'lumot ber",
                    timestamp = now - 60_000L,
                    threadId = 1L
                ),
                ChatMessageEntity(
                    id = 11L,
                    isUser = false,
                    text = "Jetpack Compose Android uchun zamonaviy UI vositasi.",
                    timestamp = now,
                    threadId = 1L
                )
            )
        )

        composeRule.setContent {
            PhoneAgentTheme {
                ChatHomeScreen(vm = vm)
            }
        }
        composeRule.waitForIdle()

        // Same day -> only first message shows date divider
        composeRule.onNodeWithTag("date_divider_10").assertIsDisplayed()
        composeRule.onNodeWithTag("date_divider_11").assertDoesNotExist()

        // Tap search button -> opens compact In-Chat Find Bar
        composeRule.onNodeWithTag("chat_search_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("in_chat_search_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("in_chat_search_count").assertTextEquals("0/0")

        // Type query matching both messages -> defaults to newest match (2/2)
        composeRule.onNodeWithTag("in_chat_search_input").performTextInput("compose")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("in_chat_search_count").assertTextEquals("2/2")

        // Tap Previous (▲) -> jumps to 1/2, tap Next (▼) -> back to 2/2
        composeRule.onNodeWithTag("in_chat_search_prev")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("in_chat_search_count").assertTextEquals("1/2")

        composeRule.onNodeWithTag("in_chat_search_next")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("in_chat_search_count").assertTextEquals("2/2")

        // Close bar
        composeRule.onNodeWithTag("in_chat_search_close")
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("in_chat_search_bar").assertDoesNotExist()
    }

    private fun buildTestViewModel(messages: List<ChatMessageEntity>): MainViewModel {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v61_ui_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        val settingsRepo = SettingsRepository(prefs)
        settingsRepo.update { it.copy(apiKey = "test-key-v61") }

        val logDao = object : ActionLogDao {
            override suspend fun insert(log: ActionLogEntity) {}
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun clearAll() {}
        }
        val state = MutableStateFlow(messages)
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long = (state.value.maxOfOrNull { it.id } ?: 0L) + 1L
            override fun observeAll(): Flow<List<ChatMessageEntity>> = state
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = state.value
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
        return MainViewModel(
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
    }
}

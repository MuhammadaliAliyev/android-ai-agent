package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.ClipboardAction
import com.phoneagent.app.data.ClipboardContentKind
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SmartTasksHelper
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.ChatHomeScreen
import com.phoneagent.app.ui.screens.MarkdownBlock
import com.phoneagent.app.ui.screens.MarkdownParser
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SmartTasksQuoteClipboardV58Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun smartTasksHelper_extractsAndTogglesCheckboxesIgnoringCodeBlocks() {
        val md = """
            **Vazifalar:**
            - [ ] Slayd tayyorlash
            - [x] Jamoaga xabar yuborish
            ```markdown
            - [ ] Kod ichidagi namuna
            ```
            * [ ] Hisobotni tekshirish
        """.trimIndent()

        val items = SmartTasksHelper.extractChecklistItems(md)
        assertEquals(3, items.size)
        assertEquals(1, items[0].lineIndex)
        assertFalse(items[0].isChecked)
        assertEquals("Slayd tayyorlash", items[0].text)
        assertTrue(items[1].isChecked)
        assertEquals("Hisobotni tekshirish", items[2].text)

        val pending = SmartTasksHelper.extractPendingChecklistTitles(md)
        assertEquals(listOf("Slayd tayyorlash", "Hisobotni tekshirish"), pending)

        val toggledOnce = SmartTasksHelper.toggleCheckboxAtLine(md, 1)
        assertTrue(toggledOnce.lines()[1].contains("- [x] Slayd tayyorlash"))

        val toggledBack = SmartTasksHelper.toggleCheckboxAtLine(toggledOnce, 1)
        assertTrue(toggledBack.lines()[1].contains("- [ ] Slayd tayyorlash"))
    }

    @Test
    fun smartTasksHelper_buildsCleanQuotedPromptAndPreview() {
        val promptUz = SmartTasksHelper.buildQuotedPrompt(
            quotedText = "Kotlin coroutines yengil oqimlar hisoblanadi.",
            userQuestion = "Misol ko'rsat",
            isUz = true
        )
        assertTrue(promptUz.contains("> Kotlin coroutines yengil oqimlar hisoblanadi."))
        assertTrue(promptUz.contains("Savolim: Misol ko'rsat"))

        val promptEn = SmartTasksHelper.buildQuotedPrompt(
            quotedText = "Line 1\nLine 2",
            userQuestion = "Explain line 2",
            isUz = false
        )
        assertTrue(promptEn.contains("> Line 1\n> Line 2"))
        assertTrue(promptEn.contains("Question: Explain line 2"))

        val preview = SmartTasksHelper.quotePreview("  Salom   dunyo\nqalaysiz  ", maxChars = 20)
        assertEquals("Salom dunyo qalaysiz", preview)
    }

    @Test
    fun smartTasksHelper_detectsClipboardKindsAndFiltersSensitiveData() {
        // Privacy filters reject cards, tokens, passwords, OTPs, short or dismissed strings
        assertNull(SmartTasksHelper.detectClipboardSuggestion("123456", null))
        assertNull(SmartTasksHelper.detectClipboardSuggestion("8600 1234 5678 9012", null))
        assertNull(SmartTasksHelper.detectClipboardSuggestion("sk-proj-abc1234567890xyz", null))
        assertNull(SmartTasksHelper.detectClipboardSuggestion("password=mySecret123", null))
        assertNull(SmartTasksHelper.detectClipboardSuggestion("hi", null))
        assertNull(SmartTasksHelper.detectClipboardSuggestion("Hello world from app", "Hello world from app"))

        val urlSugg = SmartTasksHelper.detectClipboardSuggestion("https://developer.android.com/compose", null)
        assertNotNull(urlSugg)
        assertEquals(ClipboardContentKind.URL, urlSugg!!.kind)

        val codeSugg = SmartTasksHelper.detectClipboardSuggestion("fun greet(name: String) { println(name) }", null)
        assertNotNull(codeSugg)
        assertEquals(ClipboardContentKind.CODE, codeSugg!!.kind)

        val mathSugg = SmartTasksHelper.detectClipboardSuggestion("240000 * 15% + 12000", null)
        assertNotNull(mathSugg)
        assertEquals(ClipboardContentKind.MATH, mathSugg!!.kind)

        val textSugg = SmartTasksHelper.detectClipboardSuggestion("Artificial intelligence is transforming mobile apps.", null)
        assertNotNull(textSugg)
        assertEquals(ClipboardContentKind.TEXT, textSugg!!.kind)

        val trPrompt = SmartTasksHelper.buildClipboardPrompt(textSugg, ClipboardAction.TRANSLATE, isUz = true)
        assertTrue(trPrompt.contains("tarjima"))
        assertTrue(trPrompt.contains("Artificial intelligence"))
    }

    @Test
    fun settingsRepository_smartTasksPersistDeduplicateToggleAndClearCompleted() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefsName = "v58_tasks_prefs_${System.nanoTime()}"
        val repo = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))

        // Bulk add deduplicates case-insensitively
        val added = repo.addSmartTasksBulk(listOf("Slayd tayyorlash", "slayd tayyorlash", "Doktorga borish"))
        assertEquals(2, added)
        assertEquals(2, repo.smartTasks.value.size)

        // Toggle first task -> moves to done
        val firstId = repo.smartTasks.value.first().id
        repo.toggleSmartTask(firstId)
        assertTrue(repo.smartTasks.value.first { it.id == firstId }.isDone)

        // Persists across reload
        val reloaded = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertEquals(2, reloaded.smartTasks.value.size)
        assertTrue(reloaded.smartTasks.value.any { it.id == firstId && it.isDone })

        // Clear completed removes only done items
        reloaded.clearCompletedSmartTasks()
        assertEquals(1, reloaded.smartTasks.value.size)
        assertFalse(reloaded.smartTasks.value.first().isDone)

        // smartClipboardEnabled setting persists
        reloaded.update { it.copy(smartClipboardEnabled = false) }
        val reloaded2 = SettingsRepository(ctx.getSharedPreferences(prefsName, Context.MODE_PRIVATE))
        assertFalse(reloaded2.settings.value.smartClipboardEnabled)
    }

    @Test
    fun markdownParser_parsesChecklistBlocksWithOriginalLineIndices() {
        val md = "## Bugungi reja\n- [ ] Kitob o'qish\n- [x] Sport qilish\n- Oddiy punkt"
        val blocks = MarkdownParser.parseBlocks(md)
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(MarkdownBlock.ChecklistItem(1, false, "Kitob o'qish"), blocks[1])
        assertEquals(MarkdownBlock.ChecklistItem(2, true, "Sport qilish"), blocks[2])
        assertEquals(MarkdownBlock.BulletItem("Oddiy punkt"), blocks[3])
    }

    @Test
    fun composeUi_tasksSheetAndQuoteBannerWorkEndToEnd() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v58_ui_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        val settingsRepo = SettingsRepository(prefs)
        val logDao = object : ActionLogDao {
            override suspend fun insert(log: ActionLogEntity) {}
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun clearAll() {}
        }
        val initialMessages = MutableStateFlow(
            listOf(
                ChatMessageEntity(
                    id = 1L,
                    isUser = false,
                    text = "**Reja:**\n- [ ] Ingliz tili darsi\n- [x] Kofe ichish",
                    threadId = 1L
                )
            )
        )
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long = 2L
            override fun observeAll(): Flow<List<ChatMessageEntity>> = initialMessages
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = initialMessages.value
            override suspend fun clearAll() {}
            override suspend fun deleteByThread(threadId: Long) {}
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
            override suspend fun updateText(messageId: Long, newText: String) {
                initialMessages.value = initialMessages.value.map {
                    if (it.id == messageId) it.copy(text = newText) else it
                }
            }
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

        settingsRepo.update { it.copy(apiKey = "test-key-v58") }

        composeRule.setContent {
            PhoneAgentTheme {
                ChatHomeScreen(vm = vm)
            }
        }
        composeRule.waitForIdle()

        // 1. Bubble renders interactive checklist and 1-tap Save Tasks button
        composeRule.onNodeWithTag("md_checklist_1").assertIsDisplayed()
        composeRule.onNodeWithTag("save_bubble_tasks_1")
            .assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, vm.smartTasks.value.size)
        assertEquals("Ingliz tili darsi", vm.smartTasks.value.first().title)

        // 2. Clicking Quote button opens Quote Reply Banner, and clear closes it
        composeRule.onNodeWithTag("msg_quote_1")
            .assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quote_reply_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_quote_button")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()

        // 3. Clicking Smart Tasks chip opens My Tasks sheet and adds a task
        composeRule.onNodeWithTag("smart_tasks_chip")
            .performScrollTo()
            .assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_tasks_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("new_task_input").performTextInput("Kitob sotib olish")
        composeRule.onNodeWithTag("add_task_button")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(2, vm.smartTasks.value.size)
    }
}

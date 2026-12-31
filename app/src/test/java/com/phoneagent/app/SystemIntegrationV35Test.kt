package com.phoneagent.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.system.NotificationStore
import com.phoneagent.app.system.PhoneAgentVoiceInteractionService
import com.phoneagent.app.system.PhoneAgentWidgetProvider
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.PermissionsWizardScreen
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.VoiceManager
import com.phoneagent.app.workflow.WorkflowScheduler
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SystemIntegrationV35Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var ctx: Context
    private lateinit var settingsRepo: SettingsRepository

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        val prefs = ctx.getSharedPreferences("v35_test_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        settingsRepo = SettingsRepository(prefs)
        NotificationStore.clear()
        NotificationStore.setConnected(false)
        AgentAccessibilityService.instance = null
    }

    @After
    fun tearDown() {
        NotificationStore.clear()
        NotificationStore.setConnected(false)
        AgentAccessibilityService.instance = null
    }

    private fun buildOrchestrator(
        provider: LlmProvider,
        guardrail: SafetyGuardrail = SafetyGuardrail()
    ): AgentOrchestrator {
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), any()) } returns provider
        }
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
        return AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk(relaxed = true),
            safetyGuardrail = guardrail,
            settingsRepo = settingsRepo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            voiceManager = mockk(relaxed = true)
        )
    }

    @Test
    fun notificationStoreRedactsSensitiveTextFiltersAndBoundsSize() {
        NotificationStore.upsert(
            key = "tg_1",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            title = "Ali",
            text = "Tasdiqlash kodi 482910 va karta 8600 1234 5678 9012"
        )
        NotificationStore.upsert(
            key = "sms_1",
            packageName = "com.google.android.apps.messaging",
            appLabel = "Messages",
            title = "Bank",
            text = "Salom, hisobingiz faol"
        )

        val tgOnly = NotificationStore.query(appFilter = "telegram", limit = 5)
        assertEquals(1, tgOnly.size)
        assertTrue(tgOnly.first().text.contains("[OTP_REDACTED]"))
        assertTrue(tgOnly.first().text.contains("[CARD_REDACTED]"))
        assertFalse(tgOnly.first().text.contains("482910"))

        repeat(45) { idx ->
            NotificationStore.upsert(
                key = "bulk_$idx",
                packageName = "com.example.app",
                appLabel = "Bulk",
                title = "Msg $idx",
                text = "Body $idx"
            )
        }
        assertEquals(40, NotificationStore.recent.value.size)
    }

    @Test
    fun notificationStoreReplyHandlerWorksSafely() {
        var sentReply: String? = null
        NotificationStore.upsert(
            key = "tg_reply",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            title = "Sardor",
            text = "Qayerdasan?",
            replyHandler = { text ->
                sentReply = text
                true
            }
        )

        assertTrue(NotificationStore.query("telegram").first().canReply)
        assertFalse(NotificationStore.reply("missing", "Salom"))
        assertFalse(NotificationStore.reply("tg_reply", "   "))
        assertTrue(NotificationStore.reply("tg_reply", "Hozir bandman"))
        assertEquals("Hozir bandman", sentReply)
    }

    @Test
    fun orchestratorReadsRedactedNotificationsWithoutAccessibilityAndFeedsToLlm() = runBlocking {
        NotificationStore.setConnected(true)
        NotificationStore.upsert(
            key = "tg_2",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            title = "Dilshod",
            text = "Salom! OTP kod 774411"
        )

        var stepCount = 0
        var seenPromptOnStep2 = ""
        val fakeProvider = object : LlmProvider {
            override val name = "Fake"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                stepCount++
                return if (stepCount == 1) {
                    Result.success("""{"thought":"Check Telegram notifications","action":"read_notifications","params":{"app":"Telegram","limit":3}}""")
                } else {
                    seenPromptOnStep2 = userPrompt
                    Result.success("""{"thought":"Summarize","action":"done","params":{},"is_done":true,"message":"Dilshod sizga salom yuborgan."}""")
                }
            }
        }

        val orchestrator = buildOrchestrator(fakeProvider)
        val result = orchestrator.runTask("Oxirgi Telegram xabarini o'qib ber")
        assertEquals("Dilshod sizga salom yuborgan.", result)
        assertTrue(seenPromptOnStep2.contains("Recent Notifications (redacted):"))
        assertTrue(seenPromptOnStep2.contains("Dilshod"))
        assertTrue(seenPromptOnStep2.contains("[OTP_REDACTED]"))
        assertFalse(seenPromptOnStep2.contains("774411"))
    }

    @Test
    fun orchestratorRequiresConfirmationBeforeReplyingToNotification() = runBlocking {
        NotificationStore.setConnected(true)
        var deliveredReply: String? = null
        NotificationStore.upsert(
            key = "tg_3",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            title = "Aziz",
            text = "Bandmisan?",
            replyHandler = { text ->
                deliveredReply = text
                true
            }
        )

        val guardrail = SafetyGuardrail()
        val fakeProvider = object : LlmProvider {
            override val name = "Fake"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                return Result.success(
                    """{"thought":"Reply to Aziz","action":"reply_notification","params":{"key":"tg_3","text":"Hozir bandman"},"requires_confirmation":true,"message":"Javob yuborildi"}"""
                )
            }
        }

        val orchestrator = buildOrchestrator(fakeProvider, guardrail)
        val job = async { orchestrator.runTask("Azizga 'Hozir bandman' deb javob yoz") }
        delay(80L)
        assertNotNull(guardrail.pendingConfirmation.value)
        guardrail.resolve(true)
        val result = job.await()
        assertEquals("Javob yuborildi", result)
        assertEquals("Hozir bandman", deliveredReply)
    }

    @Test
    fun widgetAndAssistantHelpersWorkSafely() {
        val views = PhoneAgentWidgetProvider.buildRemoteViews(ctx)
        assertNotNull(views)
        assertFalse(PhoneAgentVoiceInteractionService.isDefaultAssistant(ctx))
    }

    @Test
    fun permissionsWizardDisplaysV35SystemIntegrationCards() {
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
        val wfDao = mockk<SavedWorkflowDao>(relaxed = true) {
            every { observeAll() } returns MutableStateFlow(emptyList())
        }
        val localProvider = mockk<LocalSlmProvider>(relaxed = true) {
            every { isModelLoaded } returns MutableStateFlow(false)
            every { loadedModelName } returns MutableStateFlow(null)
            every { activeBackend } returns MutableStateFlow("NONE")
            every { lastTokensPerSec } returns MutableStateFlow(0f)
        }
        val downloadManager = mockk<LocalModelDownloadManager>(relaxed = true) {
            every { downloadState } returns MutableStateFlow(ModelDownloadState.Idle)
            every { downloadedModels } returns MutableStateFlow(emptyList())
        }
        val voiceManager = VoiceManager(
            ctx,
            settingsRepo,
            mockk<CloudSttProvider>(relaxed = true),
            mockk<com.phoneagent.app.voice.CloudTtsProvider>(relaxed = true)
        )
        val router = HybridLlmRouter(localProvider, mockk<CloudApiProvider>(relaxed = true), settingsRepo)
        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            settingsRepo = settingsRepo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = wfDao,
            voiceManager = voiceManager
        )
        val vm = MainViewModel(
            orchestrator = orchestrator,
            settingsRepo = settingsRepo,
            actionLogDao = logDao,
            savedWorkflowDao = wfDao,
            workflowScheduler = mockk<WorkflowScheduler>(relaxed = true),
            voiceManager = voiceManager,
            safetyGuardrail = SafetyGuardrail(),
            cloudApiProvider = mockk<CloudApiProvider>(relaxed = true),
            localSlmProvider = localProvider,
            localModelDownloadManager = downloadManager
        )

        composeRule.setContent {
            PhoneAgentTheme {
                PermissionsWizardScreen(vm = vm)
            }
        }

        composeRule.onNodeWithTag("open_notification_listener_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("open_default_assistant_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick_access_tip_card").performScrollTo().assertIsDisplayed()
    }
}

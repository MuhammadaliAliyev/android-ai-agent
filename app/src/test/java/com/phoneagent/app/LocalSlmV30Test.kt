package com.phoneagent.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.LocalDelegate
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalModelCatalog
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.llm.RamFit
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.ui.screens.LocalSlmSection
import com.phoneagent.app.ui.theme.PhoneAgentTheme
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.VoiceManager
import com.phoneagent.app.workflow.WorkflowScheduler
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalSlmV30Test {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var ctx: Context
    private lateinit var settingsRepo: SettingsRepository

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        val prefs = ctx.getSharedPreferences("slm_v30_prefs_${System.nanoTime()}", Context.MODE_PRIVATE)
        settingsRepo = SettingsRepository(prefs)
    }

    @Test
    fun settingsPersistAndClampDelegateAndIdleUnloadMinutes() {
        settingsRepo.update {
            it.copy(localDelegate = LocalDelegate.GPU, localIdleUnloadMinutes = 99)
        }
        assertEquals(LocalDelegate.GPU, settingsRepo.settings.value.localDelegate)
        assertEquals(30, settingsRepo.settings.value.localIdleUnloadMinutes)

        settingsRepo.update { it.copy(localIdleUnloadMinutes = -5) }
        assertEquals(0, settingsRepo.settings.value.localIdleUnloadMinutes)
    }

    @Test
    fun modelCatalogEvaluatesRamFitAndSanitizesFileNames() {
        assertEquals(RamFit.OK, LocalModelCatalog.evaluateRamFit(8192L, 4096))
        assertEquals(RamFit.TIGHT, LocalModelCatalog.evaluateRamFit(5120L, 6144))
        assertEquals(RamFit.LOW, LocalModelCatalog.evaluateRamFit(2048L, 6144))

        assertTrue(LocalModelCatalog.isSupportedModelFileName("gemma3-1b-it-int4.task"))
        assertTrue(LocalModelCatalog.isSupportedModelFileName("model.BIN"))
        assertFalse(LocalModelCatalog.isSupportedModelFileName("model.txt"))

        assertEquals(
            "my_model.task",
            LocalModelCatalog.sanitizeFileName("https://example.com/files/my model.task?download=1")
        )
        assertEquals("2.0 MB", LocalModelCatalog.formatBytes(2L * 1024L * 1024L))
    }

    @Test
    fun downloadManagerStreamsListsAndDeletesModelFile() = runBlocking {
        val payload = ByteArray(4096) { 0x42 }
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(payload.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()

        val manager = LocalModelDownloadManager(ctx, fakeClient)
        val res = manager.downloadFileInternal(
            modelId = "test-model",
            url = "https://example.com/test-slm.task",
            fileName = "test-slm.task"
        )
        assertTrue(res.isSuccess)
        val saved = res.getOrThrow()
        assertTrue(saved.exists())
        assertEquals(4096L, saved.length())
        assertTrue(manager.downloadState.value is ModelDownloadState.Completed)
        assertTrue(manager.downloadedModels.value.any { it.fileName == "test-slm.task" })

        assertTrue(manager.deleteModel(saved.absolutePath))
        assertFalse(saved.exists())
    }

    @Test
    fun downloadManagerReportsHttpFailureCleanly() = runBlocking {
        val failingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
            .build()

        val manager = LocalModelDownloadManager(ctx, failingClient)
        val res = manager.downloadFileInternal(
            modelId = "missing",
            url = "https://example.com/missing.task",
            fileName = "missing.task"
        )
        assertTrue(res.isFailure)
        val state = manager.downloadState.value
        assertTrue(state is ModelDownloadState.Failed)
        assertTrue((state as ModelDownloadState.Failed).message.contains("404"))
    }

    @Test
    fun localSlmProviderAutoUnloadsAfterIdleTimeout() = runBlocking {
        val provider = LocalSlmProvider(ctx, settingsRepo)
        provider.idleTimeoutOverrideMs = 80L
        provider.markLoadedForTest("gemma3-1b-it-int4.task", "GPU")
        assertTrue(provider.isModelLoaded.value)
        assertEquals("GPU", provider.activeBackend.value)

        provider.scheduleIdleUnload(idleMinutes = 3)
        assertTrue(provider.isIdleTimerActive())

        delay(220L)
        assertFalse(provider.isModelLoaded.value)
        assertEquals("NONE", provider.activeBackend.value)
        assertTrue(provider.autoUnloadedAtMs.value > 0L)
    }

    @Test
    fun localSlmSectionDisplaysDelegateChipsAndCatalog() {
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
            val currentSettings by settingsRepo.settings.collectAsState()
            PhoneAgentTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    LocalSlmSection(
                        vm = vm,
                        settings = currentSettings,
                        isUz = false,
                        isLocalLoaded = false,
                        localTokPerSec = 0f,
                        usedRamMb = 2048L,
                        totalRamMb = 8192L,
                        isImportingModel = false,
                        modelImportFeedback = null,
                        onPickLocalFile = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("delegate_auto_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("delegate_gpu_chip").performClick()
        assertEquals(LocalDelegate.GPU, settingsRepo.settings.value.localDelegate)
        composeRule.onNodeWithTag("custom_model_url_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("catalog_model_gemma3-1b-it").performScrollTo().assertIsDisplayed()
    }
}

package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.SmartAssistantHelpers
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.llm.LocalModelCatalog
import com.phoneagent.app.llm.LocalModelDownloadManager
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.system.CapturedNotification
import com.phoneagent.app.system.LiveWebTools
import com.phoneagent.app.system.NotificationStore
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceBriefingAndLocalSlmV47Test {

    @After
    fun tearDown() {
        NotificationStore.clear()
        LiveWebTools.testFetcherOverride = null
    }

    @Test
    fun huggingFaceBlobUrlNormalizesToResolveAndCatalogHasUngatedOneTapModels() {
        val blobUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/blob/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
        val expected = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
        assertEquals(expected, LocalModelCatalog.normalizeHuggingFaceUrl(blobUrl))

        val oneTap = LocalModelCatalog.models.filter { !it.requiresManualUrl && it.downloadUrl.isNotBlank() }
        assertTrue("Expected ungated 1-tap catalog models", oneTap.size >= 2)
        assertTrue(oneTap.all { it.downloadUrl.contains("/resolve/main/") && it.fileName.endsWith(".task") })
    }

    @Test
    fun modelHeaderAndFileValidatorCatchesHtmlGgufTfliteLitertlmAndTinyFiles() {
        val htmlErr = LocalModelCatalog.detectInvalidModelHeader(
            "<!DOCTYPE html><html>Login</html>".toByteArray(),
            "gemma.task",
            isUz = true
        )
        assertNotNull(htmlErr)
        assertTrue(htmlErr!!.contains("HTML", ignoreCase = true))

        val ggufErr = LocalModelCatalog.detectInvalidModelHeader(
            byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(), 0, 0),
            "renamed.task",
            isUz = false
        )
        assertNotNull(ggufErr)
        assertTrue(ggufErr!!.contains("GGUF"))

        val tfliteErr = LocalModelCatalog.detectInvalidModelHeader(
            byteArrayOf(0x18, 0, 0, 0, 'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte()),
            "raw.task",
            isUz = false
        )
        assertNotNull(tfliteErr)
        assertTrue(tfliteErr!!.contains(".tflite"))

        val litertlmErr = LocalModelCatalog.detectInvalidModelHeader(
            "LITERTLM\u0000\u0001".toByteArray(),
            "model.litertlm",
            isUz = true
        )
        assertNotNull(litertlmErr)
        assertTrue(litertlmErr!!.contains(".litertlm"))

        // Small non-ZIP file caught by validateModelFile
        val tmp = File.createTempFile("bad_small", ".task")
        try {
            tmp.writeBytes(ByteArray(1024) { 0x11 })
            val err = LocalModelCatalog.validateModelFile(tmp, isUz = true)
            assertNotNull(err)
            assertTrue(err!!.contains("kichik", ignoreCase = true))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun downloadManagerRejectsHtmlResponseFromGatedOrBlobPage() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val htmlClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "text/html; charset=utf-8")
                    .body("<!DOCTYPE html><html><body>Sign in</body></html>".toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()

        val manager = LocalModelDownloadManager(ctx, htmlClient)
        val res = manager.downloadFileInternal(
            modelId = "gated",
            url = "https://huggingface.co/litert-community/Gemma3-1B-IT/blob/main/gemma3-1b-it-int4.task",
            fileName = "gated_test.task"
        )
        assertTrue(res.isFailure)
        val st = manager.downloadState.value
        assertTrue(st is ModelDownloadState.Failed)
        assertTrue((st as ModelDownloadState.Failed).message.contains("text/html"))
    }

    @Test
    fun dailyBriefingPromptAndOrchestratorCombineExchangeRateAndNotifications() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v47_brief_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)

        val prompt = SmartAssistantHelpers.buildDailyBriefingPrompt(
            exchangeRateLine = "1 USD = 12,850.00 UZS",
            notifications = listOf(
                CapturedNotification(
                    key = "n1",
                    packageName = "org.telegram.messenger",
                    appLabel = "Telegram",
                    title = "Aziz",
                    text = "Bugungi hisobot tayyor",
                    timestamp = 1_700_000_000_000L,
                    canReply = true
                )
            ),
            isUz = true
        )
        assertTrue(prompt.contains("1 USD = 12,850.00 UZS"))
        assertTrue(prompt.contains("Telegram"))
        assertTrue(prompt.contains("Aziz"))

        LiveWebTools.testFetcherOverride = { key ->
            if (key == "rate:USD:UZS") {
                Result.success("1 USD = 12,910.00 UZS")
            } else {
                Result.failure(IllegalStateException("unexpected: $key"))
            }
        }
        NotificationStore.upsert(
            key = "tg_brief",
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            title = "Jasur",
            text = "Soat 14:00 da yig'ilish"
        )

        val stored = mutableListOf<ChatMessageEntity>()
        val flow = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        val chatDao = object : ChatMessageDao {
            private var seq = 1L
            override suspend fun insert(message: ChatMessageEntity): Long {
                val id = seq++
                stored.add(message.copy(id = id))
                flow.value = stored.toList()
                return id
            }
            override fun observeAll(): Flow<List<ChatMessageEntity>> = flow
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = stored.takeLast(limit)
            override suspend fun clearAll() { stored.clear(); flow.value = emptyList() }
            override suspend fun deleteByThread(threadId: Long) { stored.removeAll { it.threadId == threadId }; flow.value = stored.toList() }
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {
                stored.removeAll { it.threadId == threadId && it.id >= fromMessageId }
                flow.value = stored.toList()
            }
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
        }

        val fakeProvider = mockk<LlmProvider>()
        var capturedUserPrompt = ""
        coEvery { fakeProvider.generateNextAction(any(), any(), any()) } answers {
            capturedUserPrompt = secondArg()
            Result.success("""{"thought":"briefing","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"Xayrli kun! 1 USD = 12,910 UZS. Jasur 14:00 da yig'ilish haqida yozgan."}""")
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = repo,
            actionLogDao = object : ActionLogDao {
                override suspend fun insert(log: ActionLogEntity) {}
                override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = flowOf(emptyList())
                override suspend fun clearAll() {}
            },
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        orchestrator.startDailyBriefing()
        repeat(80) {
            if (!orchestrator.isRunning.value && stored.size >= 2) return@repeat
            delay(25)
        }
        assertTrue(capturedUserPrompt.contains("12,910"))
        assertTrue(capturedUserPrompt.contains("Jasur"))
        assertEquals("☀️ Kunlik xulosa", stored.first().text)
        assertTrue(stored.last().text.contains("12,910"))
    }
}

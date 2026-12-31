package com.phoneagent.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.WorkflowCodec
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeepAutomationV40Test {

    @Test
    fun normalizesSafeHttpUrlsAndBlocksUnsafeSchemes() {
        assertEquals("https://example.com", SystemActionHandler.normalizeSafeHttpUrl("example.com"))
        assertEquals("http://test.uz/path", SystemActionHandler.normalizeSafeHttpUrl("http://test.uz/path"))
        assertNull(SystemActionHandler.normalizeSafeHttpUrl("javascript:alert(1)"))
        assertNull(SystemActionHandler.normalizeSafeHttpUrl("file:///etc/passwd"))
        assertNull(SystemActionHandler.normalizeSafeHttpUrl("   "))
    }

    @Test
    fun readsClipboardWithOptionalSensitiveRedaction() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("test", "Karta 8600 1234 5678 9012"))

        val handler = SystemActionHandler(ctx)
        val redacted = handler.readClipboard(redactSensitiveData = true)
        assertTrue(redacted.contains("[CARD_REDACTED]"))

        val raw = handler.readClipboard(redactSensitiveData = false)
        assertEquals("Karta 8600 1234 5678 9012", raw)
    }

    @Test
    fun buildsSelfVerifyHintWhenUiStuck() {
        assertEquals("", AgentOrchestrator.buildSelfVerifyHint(0, "tap"))
        val hint = AgentOrchestrator.buildSelfVerifyHint(2, "tap")
        assertTrue(hint.contains("SELF-VERIFY WARNING"))
        assertTrue(hint.contains("stuck x2"))
        assertTrue(hint.contains("'tap'"))
    }

    @Test
    fun extractsAndResolvesParameterizedMacroVariables() {
        val wf = SavedWorkflowEntity(
            name = "Tez xabar",
            goal = "Telegramda {ism} ga {xabar} deb yoz",
            stepsJson = """[{"thought":"type","action":"input_text","params":{"node_id":1,"text":"{xabar}"}}]"""
        )
        val vars = WorkflowCodec.extractTemplateVariables(wf.goal, wf.stepsJson)
        assertEquals(listOf("ism", "xabar"), vars)

        val resolved = WorkflowCodec.resolveWorkflowWithVariables(
            wf,
            mapOf("ism" to "Ali", "xabar" to "Salom!")
        )
        assertEquals("Telegramda Ali ga Salom! deb yoz", resolved.goal)
        assertTrue(resolved.stepsJson.contains("Salom!"))
    }

    @Test
    fun orchestratorFeedsClipboardToolOutputIntoNextStepAndRunsDirectTimer() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v40_orch_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        val systemActions = mockk<SystemActionHandler>(relaxed = true)
        every { systemActions.readClipboard(any()) } returns "Hello world"
        every { systemActions.setTimer(300, any()) } returns true

        var step2Prompt = ""
        var callIndex = 0
        val fakeProvider = object : LlmProvider {
            override val name: String = "FakeV40"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                callIndex++
                return if (callIndex == 1) {
                    Result.success("""{"thought":"read clip","action":"get_clipboard","params":{},"is_done":false}""")
                } else {
                    step2Prompt = userPrompt
                    Result.success("""{"thought":"set 5m timer","action":"set_timer","params":{"seconds":300,"message":"Choy"},"is_done":false,"message":"5 daqiqalik taymer qo'yildi"}""")
                }
            }
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = repo,
            actionLogDao = object : ActionLogDao {
                override suspend fun insert(log: ActionLogEntity) {}
                override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
                override suspend fun clearAll() {}
            },
            chatMessageDao = object : ChatMessageDao {
                override suspend fun insert(message: ChatMessageEntity): Long = 1L
                override fun observeAll(): Flow<List<ChatMessageEntity>> = MutableStateFlow(emptyList())
                override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = emptyList()
                override suspend fun clearAll() {}
                override suspend fun deleteByThread(threadId: Long) {}
                override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
                override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
            },
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            systemActions = systemActions,
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        val result = orchestrator.runTask("Clipboardni o'qi va 5 daqiqalik taymer qo'y")
        assertTrue(step2Prompt.contains("Clipboard: Hello world"))
        assertEquals("5 daqiqalik taymer qo'yildi", result)
        verify { systemActions.setTimer(300, "Choy") }
    }
}

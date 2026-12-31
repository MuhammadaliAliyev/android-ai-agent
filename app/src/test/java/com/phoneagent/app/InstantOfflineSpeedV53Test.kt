package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.FullBackupCodec
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.system.InstantCommand
import com.phoneagent.app.system.InstantCommandRouter
import com.phoneagent.app.system.OfflineCalculator
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InstantOfflineSpeedV53Test {

    @Test
    fun offlineCalculator_evaluatesArithmeticPercentagesAndUnitsWithoutHijackingNormalText() {
        val mul = OfflineCalculator.tryEvaluate("12500 * 36", isUz = true)
        assertNotNull(mul)
        assertTrue(mul!!.contains("450 000"))

        val paren = OfflineCalculator.tryEvaluate("(450 + 150) / 3", isUz = true)
        assertNotNull(paren)
        assertTrue(paren!!.contains("200"))

        val power = OfflineCalculator.tryEvaluate("2^10", isUz = false)
        assertNotNull(power)
        assertTrue(power!!.contains("1 024"))

        val pctUz = OfflineCalculator.tryEvaluate("480 000 ning 15%", isUz = true)
        assertNotNull(pctUz)
        assertTrue(pctUz!!.contains("72 000"))

        val pctEn = OfflineCalculator.tryEvaluate("15% of 480000", isUz = false)
        assertNotNull(pctEn)
        assertTrue(pctEn!!.contains("72 000"))

        val kmToMi = OfflineCalculator.tryEvaluate("100 km necha mil?", isUz = true)
        assertNotNull(kmToMi)
        assertTrue(kmToMi!!.contains("62.1371"))

        val cToF = OfflineCalculator.tryEvaluate("36.6 C necha F", isUz = true)
        assertNotNull(cToF)
        assertTrue(cToF!!.contains("97.88"))

        val gbToMb = OfflineCalculator.tryEvaluate("2.5 GB to MB", isUz = false)
        assertNotNull(gbToMb)
        assertTrue(gbToMb!!.contains("2 560"))

        // Dates, phone numbers, and prose must NOT trigger offline calculator
        assertNull(OfflineCalculator.tryEvaluate("2026-12-31", isUz = true))
        assertNull(OfflineCalculator.tryEvaluate("+998-90-123-45-67", isUz = true))
        assertNull(OfflineCalculator.tryEvaluate("Bugun havo qanday?", isUz = true))
    }

    @Test
    fun instantCommandRouter_matchesSingleStepCommandsAndSkipsMultiStepGoals() {
        assertEquals(InstantCommand.Flashlight(true), InstantCommandRouter.match("Chiroqni yoq", isUz = true))
        assertEquals(InstantCommand.Flashlight(false), InstantCommandRouter.match("Turn off flashlight", isUz = false))
        assertEquals(InstantCommand.Volume(true), InstantCommandRouter.match("Ovozni ko'tar", isUz = true))
        assertEquals(InstantCommand.Volume(false), InstantCommandRouter.match("Volume down", isUz = false))
        assertEquals(InstantCommand.OpenSettings("WIFI"), InstantCommandRouter.match("Wi-Fi sozlamalarini och", isUz = true))
        assertEquals(InstantCommand.OpenSettings("BLUETOOTH"), InstantCommandRouter.match("Open Bluetooth settings", isUz = false))

        val timer = InstantCommandRouter.match("5 daqiqaga taymer qo'y", isUz = true)
        assertTrue(timer is InstantCommand.SetTimer && timer.seconds == 300)

        val alarm = InstantCommandRouter.match("07:30 ga budilnik qo'y", isUz = true)
        assertTrue(alarm is InstantCommand.SetAlarm && alarm.hour == 7 && alarm.minute == 30)

        val app = InstantCommandRouter.match("Telegramni och", isUz = true)
        assertEquals(InstantCommand.OpenApp("telegram"), app)

        // Multi-step commands must NEVER be hijacked — they must go to LLM
        assertNull(InstantCommandRouter.match("Telegramni och va Sardorga xabar yoz", isUz = true))
        assertNull(InstantCommandRouter.match("Clipboardni o'qi va 5 daqiqalik taymer qo'y", isUz = true))
        assertNull(InstantCommandRouter.match("Open YouTube and search Flutter tutorials", isUz = false))
    }

    @Test
    fun orchestrator_executesInstantCommandsWithZeroLlmCallsAndRecordsLatency() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v53_fast_path_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update { it.copy(language = "uz", voiceOutputEnabled = false, instantLocalCommandsEnabled = true) }

        val stored = mutableListOf<ChatMessageEntity>()
        val flow = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long {
                val id = (stored.size + 1).toLong()
                stored.add(message.copy(id = id))
                flow.value = stored.toList()
                return id
            }
            override fun observeAll(): Flow<List<ChatMessageEntity>> = flow
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = stored.takeLast(limit)
            override suspend fun clearAll() { stored.clear(); flow.value = emptyList() }
            override suspend fun deleteByThread(threadId: Long) {}
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
        }

        val llmProvider = mockk<LlmProvider>()
        coEvery { llmProvider.generateNextAction(any(), any(), any()) } returns Result.success(
            """{"thought":"fallback","action":"chat","params":{},"requires_confirmation":false,"is_done":true,"message":"LLM javobi"}"""
        )
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns llmProvider

        val sysActions = mockk<SystemActionHandler>(relaxed = true)
        every { sysActions.toggleFlashlight(true) } returns true
        every { sysActions.openApp("noma'lum") } returns false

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
            systemActions = sysActions,
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        // 1. Offline Calculator via startTask -> 0 LLM calls, latencyMs recorded
        orchestrator.startTask("12500 * 36")
        repeat(60) {
            if (!orchestrator.isRunning.value && stored.size >= 2) return@repeat
            delay(20)
        }
        assertEquals(2, stored.size)
        assertTrue(stored.last().text.contains("450 000"))
        assertTrue("Assistant message must record positive latencyMs", stored.last().latencyMs > 0L)
        coVerify(exactly = 0) { llmProvider.generateNextAction(any(), any(), any()) }

        // 2. Instant Flashlight via runTask -> 0 LLM calls
        val flashReply = orchestrator.runTask("Chiroqni yoq")
        assertEquals("Chiroq yoqildi!", flashReply)
        verify(exactly = 1) { sysActions.toggleFlashlight(true) }
        coVerify(exactly = 0) { llmProvider.generateNextAction(any(), any(), any()) }

        // 3. Uninstalled app OpenApp returns false -> seamlessly falls back to LLM
        val fallbackReply = orchestrator.runTask("noma'lumni och")
        assertEquals("LLM javobi", fallbackReply)
        coVerify(exactly = 1) { llmProvider.generateNextAction(any(), any(), any()) }
    }

    @Test
    fun settingsAndFullBackup_persistInstantLocalCommandsFlag() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v53_settings_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        assertTrue(repo.settings.value.instantLocalCommandsEnabled)

        repo.update { it.copy(instantLocalCommandsEnabled = false) }
        val reloaded = SettingsRepository(prefs)
        assertFalse(reloaded.settings.value.instantLocalCommandsEnabled)

        val json = FullBackupCodec.exportAll(reloaded.settings.value, emptyList(), emptyList())
        val restored = FullBackupCodec.importAll(json).getOrThrow()
        assertFalse(restored.settingsSnapshot.instantLocalCommandsEnabled)
    }
}

package com.phoneagent.app

import android.content.Context
import android.view.View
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
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.system.HapticFeedbackHelper
import com.phoneagent.app.voice.SmartContextCompressor
import com.phoneagent.app.voice.StreamingSentenceExtractor
import com.phoneagent.app.voice.VoiceManager
import io.mockk.coEvery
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamingVoiceAndSpeedV50Test {

    @Test
    fun streamingSentenceExtractor_splitsIncrementallyAndPreservesNumbersAndAbbreviations() {
        val extractor = StreamingSentenceExtractor()

        // Partial text without sentence terminator yet
        val r1 = extractor.feed("Bugun Toshkentda havo ochiq, harorat 12.85")
        assertTrue(r1.isEmpty())

        // Still inside sentence with abbreviation "Dr." and decimal "12.85"
        val r2 = extractor.feed("Bugun Toshkentda havo ochiq, harorat 12.85 daraja va Dr. Ali maslahat berdi.")
        assertTrue("Wait for trailing whitespace after period", r2.isEmpty())

        // Trailing space completes sentence 1; sentence 2 begins
        val r3 = extractor.feed(
            "Bugun Toshkentda havo ochiq, harorat 12.85 daraja va Dr. Ali maslahat berdi. Ikkinchi gap ham tayyor! "
        )
        assertEquals(2, r3.size)
        assertEquals("Bugun Toshkentda havo ochiq, harorat 12.85 daraja va Dr. Ali maslahat berdi.", r3[0])
        assertEquals("Ikkinchi gap ham tayyor!", r3[1])

        // Remaining fragment flushed at end of stream
        val full = "Bugun Toshkentda havo ochiq, harorat 12.85 daraja va Dr. Ali maslahat berdi. " +
            "Ikkinchi gap ham tayyor! Xayrli kun tilayman"
        assertTrue(extractor.feed(full).isEmpty())
        val tail = extractor.flushRemaining(full)
        assertEquals("Xayrli kun tilayman", tail)
        assertNull(extractor.flushRemaining(full))
    }

    @Test
    fun streamingSentenceExtractor_skipsCodeFencesAndSourcesFooterAndSanitizesMarkdown() {
        val extractor = StreamingSentenceExtractor()
        val streamed = buildString {
            append("**Salom!** Quyidagi [qo'llanma](https://example.com/guide) foydali bo'ladi.\n")
            append("```kotlin\nval secretCode = 42\nprintln(secretCode)\n```\n")
            append("Batafsil ma'lumot tayyor bo'ldi.\n\n")
            append("### 🌐 Manbalar\n- [Example](https://example.com)\n")
        }

        val sentences = extractor.feed(streamed).toMutableList()
        extractor.flushRemaining(streamed)?.let { sentences.add(it) }

        val combined = sentences.joinToString(" ")
        assertTrue(combined.contains("Salom! Quyidagi qo'llanma foydali bo'ladi."))
        assertTrue(combined.contains("Batafsil ma'lumot tayyor bo'ldi."))
        assertFalse("Code fence must not be spoken", combined.contains("secretCode"))
        assertFalse("Raw URLs must not be spoken", combined.contains("https://"))
        assertFalse("Sources footer must not be spoken", combined.contains("Manbalar"))
    }

    @Test
    fun smartContextCompressor_prioritizesRecentTurnsAndRespectsCharBudget() {
        val messages = (1..12).map { idx ->
            ChatMessageEntity(
                id = idx.toLong(),
                isUser = idx % 2 == 1,
                text = "Turn #$idx " + "x".repeat(220) + "\n```kotlin\nval a = $idx\n```\n### 🌐 Manbalar\n- link",
                threadId = 1L
            )
        }

        val compact = SmartContextCompressor.buildCompactHistory(
            messages = messages,
            maxTotalChars = 1100,
            recentFullTurns = 4,
            maxOlderTurns = 4
        )

        assertTrue(compact.length <= 1100)
        assertTrue("Newest turn must always be included", compact.contains("Turn #12"))
        assertTrue("Recent turns must be preserved", compact.contains("Turn #11"))
        assertFalse("Very old turn #1 should be dropped", compact.contains("Turn #1 "))
        assertFalse("Source footer should be stripped from history", compact.contains("Manbalar"))
        assertFalse("Raw code block contents should be compacted", compact.contains("val a = 12"))
    }

    @Test
    fun settingsAndFullBackup_persistStreamingTtsAndHapticFeedbackFlags() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v50_settings_test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        assertTrue(repo.settings.value.streamingTtsEnabled)
        assertTrue(repo.settings.value.hapticFeedbackEnabled)

        repo.update { it.copy(streamingTtsEnabled = false, hapticFeedbackEnabled = false) }
        val reloaded = SettingsRepository(prefs)
        assertFalse(reloaded.settings.value.streamingTtsEnabled)
        assertFalse(reloaded.settings.value.hapticFeedbackEnabled)

        val exportedJson = FullBackupCodec.exportAll(
            settings = reloaded.settings.value,
            memories = emptyList(),
            workflows = emptyList()
        )
        val restored = FullBackupCodec.importAll(exportedJson).getOrThrow()
        assertFalse(restored.settingsSnapshot.streamingTtsEnabled)
        assertFalse(restored.settingsSnapshot.hapticFeedbackEnabled)

        val applied = FullBackupCodec.applySnapshotToSettings(
            current = SettingsRepository(ctx.getSharedPreferences("v50_fresh", Context.MODE_PRIVATE)).settings.value,
            snap = restored.settingsSnapshot
        )
        assertFalse(applied.streamingTtsEnabled)
        assertFalse(applied.hapticFeedbackEnabled)
    }

    @Test
    fun orchestrator_streamingChatEnqueuesSentencesAndNeverDoubleSpeaks() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v50_orch_stream_tts_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update {
            it.copy(
                language = "uz",
                streamingChatEnabled = true,
                voiceOutputEnabled = true,
                streamingTtsEnabled = true
            )
        }

        val storedMessages = mutableListOf<ChatMessageEntity>()
        val state = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long {
                val id = (storedMessages.size + 1).toLong()
                storedMessages.add(message.copy(id = id))
                state.value = storedMessages.toList()
                return id
            }
            override fun observeAll(): Flow<List<ChatMessageEntity>> = state
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = storedMessages.takeLast(limit)
            override suspend fun clearAll() { storedMessages.clear(); state.value = emptyList() }
            override suspend fun deleteByThread(threadId: Long) {
                storedMessages.removeAll { it.threadId == threadId }
                state.value = storedMessages.toList()
            }
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {
                storedMessages.removeAll { it.threadId == threadId && it.id >= fromMessageId }
                state.value = storedMessages.toList()
            }
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
        }

        val cloudProvider = mockk<CloudApiProvider>()
        coEvery { cloudProvider.streamChatReply(any(), any(), any()) } coAnswers {
            val onPartial = thirdArg<(String) -> Unit>()
            val first = "Assalomu alaykum! Bugun sizga yordam berishdan mamnunman. "
            onPartial(first)
            val full = first + "Qanday savolingiz bor?"
            onPartial(full)
            Result.success(full)
        }

        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns cloudProvider

        val voiceManager = mockk<VoiceManager>(relaxed = true)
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
            voiceManager = voiceManager
        )

        orchestrator.startTask("Salom, ahvoling qalay?")
        repeat(80) {
            if (!orchestrator.isRunning.value && storedMessages.size >= 2) return@repeat
            delay(25)
        }
        // Small grace delay for post-insert finishStreamingSpeech call
        delay(80)

        verify(exactly = 1) { voiceManager.beginStreamingSpeech("uz") }
        verify(atLeast = 2) { voiceManager.enqueueStreamingSentence(any()) }
        verify(exactly = 1) { voiceManager.finishStreamingSpeech(any()) }
        verify(exactly = 0) { voiceManager.speak(any(), any(), any()) }
    }

    @Test
    fun hapticFeedbackHelper_handlesDisabledAndNullViewsGracefully() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val view = View(ctx)
        // Must never throw when disabled, null, or enabled on a Robolectric View
        HapticFeedbackHelper.performTap(null, enabled = true)
        HapticFeedbackHelper.performTap(view, enabled = false)
        HapticFeedbackHelper.performTap(view, enabled = true)
        HapticFeedbackHelper.performConfirm(view, enabled = true)
        HapticFeedbackHelper.performWarning(view, enabled = true)
    }
}

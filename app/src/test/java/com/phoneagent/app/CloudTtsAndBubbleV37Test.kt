package com.phoneagent.app

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.TtsEngine
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.voice.CloudTtsProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudTtsAndBubbleV37Test {

    @Test
    fun settingsRepositoryPersistsCloudTtsAndBubbleOnlyDuringTasks() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v37_settings_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        // Default values
        assertEquals(TtsEngine.ANDROID_NATIVE, repo.settings.value.ttsEngine)
        assertTrue(repo.settings.value.bubbleOnlyDuringTasks)

        repo.update {
            it.copy(
                cloudProvider = CloudProviderType.OPENAI_COMPATIBLE,
                ttsEngine = TtsEngine.CLOUD_AI,
                ttsModelName = "gpt-4o-mini-tts",
                ttsVoiceName = "nova",
                bubbleOnlyDuringTasks = false
            )
        }

        val reloaded = SettingsRepository(prefs).settings.value
        assertEquals(TtsEngine.CLOUD_AI, reloaded.ttsEngine)
        assertEquals("gpt-4o-mini-tts", reloaded.ttsModelName)
        assertEquals("nova", reloaded.ttsVoiceName)
        assertFalse(reloaded.bubbleOnlyDuringTasks)
    }

    @Test
    fun settingsNormalizationFallsBackBlankTtsModelAndVoicePerProvider() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v37_norm_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        repo.update {
            it.copy(
                cloudProvider = CloudProviderType.GEMINI,
                ttsModelName = "   ",
                ttsVoiceName = ""
            )
        }
        assertEquals(CloudTtsProvider.DEFAULT_GEMINI_TTS_MODEL, repo.settings.value.ttsModelName)
        assertEquals(CloudTtsProvider.DEFAULT_GEMINI_VOICE, repo.settings.value.ttsVoiceName)

        repo.update {
            it.copy(
                cloudProvider = CloudProviderType.OPENAI_COMPATIBLE,
                ttsModelName = "",
                ttsVoiceName = "  "
            )
        }
        assertEquals(CloudTtsProvider.DEFAULT_OPENAI_TTS_MODEL, repo.settings.value.ttsModelName)
        assertEquals(CloudTtsProvider.DEFAULT_OPENAI_VOICE, repo.settings.value.ttsVoiceName)
    }

    @Test
    fun cloudTtsProviderBuildsValidGeminiAndOpenAiPayloads() {
        val geminiJson = CloudTtsProvider.buildGeminiTtsRequestJson(
            text = "Salom dunyo",
            voiceName = "Puck"
        )
        assertTrue(geminiJson.contains("\"AUDIO\""))
        assertTrue(geminiJson.contains("\"voiceName\":\"Puck\""))
        assertTrue(geminiJson.contains("Salom dunyo"))

        val openAiJson = CloudTtsProvider.buildOpenAiTtsRequestJson(
            model = "tts-1-hd",
            voiceName = "shimmer",
            text = "Hello world"
        )
        assertTrue(openAiJson.contains("\"model\":\"tts-1-hd\""))
        assertTrue(openAiJson.contains("\"voice\":\"shimmer\""))
        assertTrue(openAiJson.contains("\"response_format\":\"mp3\""))
    }

    @Test
    fun cloudTtsProviderWrapsGeminiPcmAudioIntoValidWavHeader() {
        val pcmSample = ByteArray(160) { (it % 127).toByte() }
        val encoded = Base64.encodeToString(pcmSample, Base64.NO_WRAP)
        val mockResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "inlineData": {
                          "mimeType": "audio/L16;codec=pcm;rate=24000",
                          "data": "$encoded"
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val audio = CloudTtsProvider.parseGeminiTtsAudio(mockResponse)
        assertEquals("wav", audio.extension)
        assertEquals(44 + pcmSample.size, audio.bytes.size)
        assertEquals('R'.code.toByte(), audio.bytes[0])
        assertEquals('I'.code.toByte(), audio.bytes[1])
        assertEquals('F'.code.toByte(), audio.bytes[2])
        assertEquals('F'.code.toByte(), audio.bytes[3])
        assertEquals(24_000, CloudTtsProvider.extractSampleRate("audio/L16;codec=pcm;rate=24000"))
    }

    @Test
    fun overlayVisibilityHidesBubbleWhenIdleInOtherAppsByDefault() {
        // After task finishes, user switches to another app -> bubble MUST NOT reappear
        val visibleWhenIdleInOtherApp = OverlayHudService.shouldKeepOverlayVisible(
            isAppInForeground = false,
            isPinnedByUser = false,
            bubbleOnlyDuringTasks = true,
            floatingBubbleEnabled = true,
            isRunning = false,
            isLiveMode = false,
            isListening = false,
            isTranscribing = false,
            isSpeaking = false,
            hasPendingConfirmation = false,
            isExpanded = false
        )
        assertFalse(visibleWhenIdleInOtherApp)

        // While task is actively running -> bubble MUST stay visible
        val visibleWhileRunning = OverlayHudService.shouldKeepOverlayVisible(
            isAppInForeground = false,
            isPinnedByUser = false,
            bubbleOnlyDuringTasks = true,
            floatingBubbleEnabled = true,
            isRunning = true,
            isLiveMode = false,
            isListening = false,
            isTranscribing = false,
            isSpeaking = false,
            hasPendingConfirmation = false,
            isExpanded = false
        )
        assertTrue(visibleWhileRunning)

        // Explicitly pinned by user -> stays visible
        val visibleWhenPinned = OverlayHudService.shouldKeepOverlayVisible(
            isAppInForeground = false,
            isPinnedByUser = true,
            bubbleOnlyDuringTasks = true,
            floatingBubbleEnabled = true,
            isRunning = false,
            isLiveMode = false,
            isListening = false,
            isTranscribing = false,
            isSpeaking = false,
            hasPendingConfirmation = false,
            isExpanded = false
        )
        assertTrue(visibleWhenPinned)

        // User explicitly disabled auto-hide -> stays visible in background
        val visibleWhenAlwaysOn = OverlayHudService.shouldKeepOverlayVisible(
            isAppInForeground = false,
            isPinnedByUser = false,
            bubbleOnlyDuringTasks = false,
            floatingBubbleEnabled = true,
            isRunning = false,
            isLiveMode = false,
            isListening = false,
            isTranscribing = false,
            isSpeaking = false,
            hasPendingConfirmation = false,
            isExpanded = false
        )
        assertTrue(visibleWhenAlwaysOn)
    }
}

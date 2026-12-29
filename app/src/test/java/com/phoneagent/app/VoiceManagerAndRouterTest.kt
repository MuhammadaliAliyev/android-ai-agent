package com.phoneagent.app

import android.content.Context
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LocalSlmProvider
import com.phoneagent.app.voice.CloudSttProvider
import com.phoneagent.app.voice.VoiceManager
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceManagerAndRouterTest {

    @Test
    fun hybridRouterSelectsExpectedProvider() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("router_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)

        val local = mockk<LocalSlmProvider>(relaxed = true)
        val cloud = mockk<CloudApiProvider>(relaxed = true)
        val router = HybridLlmRouter(local, cloud, repo)

        repo.update { it.copy(aiMode = AiMode.CLOUD_API) }
        assertSame(cloud, router.activeProvider(1))

        repo.update { it.copy(aiMode = AiMode.LOCAL) }
        assertSame(local, router.activeProvider(1))

        repo.update { it.copy(aiMode = AiMode.HYBRID_AUTO, localModelPath = "/data/model.task") }
        assertSame(local, router.activeProvider(1))
        assertSame(cloud, router.activeProvider(3))
    }

    @Test
    fun voiceManagerMapsErrorsAndCreatesLocalizedRecognizerIntent() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("voice_prefs", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)
        val cloudStt = mockk<CloudSttProvider>(relaxed = true)
        val cloudTts = mockk<com.phoneagent.app.voice.CloudTtsProvider>(relaxed = true)
        val voice = VoiceManager(ctx, repo, cloudStt, cloudTts)

        val uzErr = voice.mapSpeechError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, "uz")
        assertTrue(uzErr.contains("Mikrofon"))

        val enErr = voice.mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH, "en")
        assertTrue(enErr.contains("No speech"))

        val uzIntent = voice.createRecognizerActivityIntent("uz")
        assertEquals("uz-UZ", uzIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        val enIntent = voice.createRecognizerActivityIntent("en")
        assertEquals("en-US", enIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }
}

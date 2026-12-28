package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRepositoryTest {

    @Test
    fun persistsAndClampsUserConfigurableSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("test_agent_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        assertEquals(15, repo.settings.value.maxSteps)
        assertTrue(repo.settings.value.floatingBubbleEnabled)

        repo.update {
            it.copy(
                aiMode = AiMode.HYBRID_AUTO,
                cloudProvider = CloudProviderType.OPENAI_COMPATIBLE,
                maxSteps = 999, // should clamp to 50
                stepDelayMs = 100, // should clamp to 300
                loopThreshold = 9, // should clamp to 6
                temperature = 0.35f,
                language = "en",
                floatingBubbleEnabled = false,
                autoSendVoice = false,
                quickCommands = listOf("Open Telegram", "Turn on flashlight")
            )
        }

        val current = repo.settings.value
        assertEquals(50, current.maxSteps)
        assertEquals(300, current.stepDelayMs)
        assertEquals(6, current.loopThreshold)
        assertEquals(0.35f, current.temperature, 0.001f)
        assertEquals("en", current.language)
        assertFalse(current.floatingBubbleEnabled)
        assertFalse(current.autoSendVoice)
        assertEquals(2, current.quickCommands.size)

        // Reload from SharedPreferences to verify persistence
        val reloaded = SettingsRepository(prefs).settings.value
        assertEquals(50, reloaded.maxSteps)
        assertEquals(AiMode.HYBRID_AUTO, reloaded.aiMode)
        assertEquals(CloudProviderType.OPENAI_COMPATIBLE, reloaded.cloudProvider)
        assertEquals(listOf("Open Telegram", "Turn on flashlight"), reloaded.quickCommands)
    }
}

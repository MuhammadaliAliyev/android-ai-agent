package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.StorageHygieneManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceAndStorageHygieneV41Test {

    @Test
    fun settingsPersistsAndClampsTtsSpeedAndShakeToAsk() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v41_settings_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        assertEquals(1.0f, repo.settings.value.ttsSpeed, 0.001f)
        assertFalse(repo.settings.value.shakeToAskEnabled)

        repo.update { it.copy(ttsSpeed = 2.5f, shakeToAskEnabled = true) }
        val reloaded = SettingsRepository(prefs).settings.value
        assertEquals(1.50f, reloaded.ttsSpeed, 0.001f)
        assertTrue(reloaded.shakeToAskEnabled)

        repo.update { it.copy(ttsSpeed = 0.2f) }
        assertEquals(0.75f, repo.settings.value.ttsSpeed, 0.001f)
    }

    @Test
    fun ttsCacheKeyIsDeterministicAndParameterSensitive() {
        val k1 = StorageHygieneManager.buildTtsCacheKey("GEMINI", "gemini-2.5-flash-preview-tts", "Kore", 1.0f, "Salom")
        val k2 = StorageHygieneManager.buildTtsCacheKey("GEMINI", "gemini-2.5-flash-preview-tts", "Kore", 1.0f, "  Salom ")
        val k3 = StorageHygieneManager.buildTtsCacheKey("GEMINI", "gemini-2.5-flash-preview-tts", "Puck", 1.0f, "Salom")
        val k4 = StorageHygieneManager.buildTtsCacheKey("GEMINI", "gemini-2.5-flash-preview-tts", "Kore", 1.25f, "Salom")

        assertEquals(k1, k2)
        assertNotEquals(k1, k3)
        assertNotEquals(k1, k4)
    }

    @Test
    fun enforcesLruTtsCacheBudgetByFileCountAndBytes() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val testDir = File(ctx.cacheDir, "tts_budget_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val f1 = File(testDir, "old.wav").apply {
                writeBytes(ByteArray(100))
                setLastModified(1_000L)
            }
            val f2 = File(testDir, "mid.wav").apply {
                writeBytes(ByteArray(100))
                setLastModified(2_000L)
            }
            val f3 = File(testDir, "new.wav").apply {
                writeBytes(ByteArray(100))
                setLastModified(3_000L)
            }

            val deleted = StorageHygieneManager.enforceTtsCacheBudget(
                ttsCacheDir = testDir,
                maxFiles = 2,
                maxBytes = 10_000L
            )
            assertEquals(1, deleted)
            assertFalse(f1.exists())
            assertTrue(f2.exists())
            assertTrue(f3.exists())
        } finally {
            testDir.deleteRecursively()
        }
    }

    @Test
    fun clearAllCachesFreesTtsCacheAndFormatsBytesCleanly() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val ttsDir = StorageHygieneManager.getTtsCacheDir(ctx)
        File(ttsDir, "sample.wav").writeBytes(ByteArray(2048))

        val before = StorageHygieneManager.inspectStorage(ctx)
        assertTrue(before.ttsCacheBytes >= 2048L)

        val freed = StorageHygieneManager.clearAllCaches(ctx)
        assertTrue(freed >= 2048L)
        assertEquals(0L, StorageHygieneManager.inspectStorage(ctx).ttsCacheBytes)

        assertEquals("512 B", StorageHygieneManager.formatBytes(512L))
        assertEquals("2 KB", StorageHygieneManager.formatBytes(2048L))
        assertEquals("1.5 MB", StorageHygieneManager.formatBytes(1572864L))
    }
}

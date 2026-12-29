package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.FullBackupCodec
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.ThemeMode
import com.phoneagent.app.data.TtsEngine
import com.phoneagent.app.data.UserMemoryFact
import com.phoneagent.app.system.AppUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProductionSecurityBackupV42Test {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(AppUpdateChecker.compareSemanticVersions("4.3.0", "4.2.0") > 0)
        assertTrue(AppUpdateChecker.compareSemanticVersions("5.0", "4.9.9") > 0)
        assertEquals(0, AppUpdateChecker.compareSemanticVersions("v4.2.0", "4.2.0"))
        assertTrue(AppUpdateChecker.compareSemanticVersions("4.1.9", "4.2.0") < 0)
    }

    @Test
    fun parsesGitHubReleaseJsonAndPrefersApkAssetUrl() {
        val raw = """
            {
              "tag_name": "v4.3.0",
              "html_url": "https://github.com/MuhammadaliAliyev/android-ai-agent/releases/tag/v4.3.0",
              "body": "Performance improvements",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"},
                {"name": "PhoneAgent-AI-v4.3.0-release.apk", "browser_download_url": "https://example.com/app.apk"}
              ]
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseReleaseJson(raw, currentVersion = "4.2.0")
        assertTrue(result.isUpdateAvailable)
        assertEquals("4.3.0", result.latestVersion)
        assertEquals("https://example.com/app.apk", result.downloadUrl)

        val sameVersion = AppUpdateChecker.parseReleaseJson(raw, currentVersion = "4.3.0")
        assertFalse(sameVersion.isUpdateAvailable)
    }

    @Test
    fun fullBackupExcludesSecretsAndRoundTripsSettingsMemoriesAndWorkflows() {
        val original = AgentSettings(
            apiKey = "SUPER_SECRET_PRIMARY_KEY",
            fallbackApiKey = "SUPER_SECRET_FALLBACK_KEY",
            themeMode = ThemeMode.DARK,
            ttsEngine = TtsEngine.CLOUD_AI,
            ttsVoiceName = "Puck",
            ttsSpeed = 1.25f,
            biometricConfirmEnabled = true,
            maxSteps = 22
        )
        val memories = listOf(UserMemoryFact(id = 1L, fact = "Asosiy tilim o'zbek", category = "preferences"))
        val workflows = listOf(SavedWorkflowEntity(name = "Tonggi rejim", goal = "Chiroqni yoq"))

        val exported = FullBackupCodec.exportAll(original, memories, workflows)
        // Must NEVER leak API keys
        assertFalse(exported.contains("SUPER_SECRET_PRIMARY_KEY"))
        assertFalse(exported.contains("SUPER_SECRET_FALLBACK_KEY"))

        val restored = FullBackupCodec.importAll(exported).getOrThrow()
        assertEquals(1, restored.memories.size)
        assertEquals("Asosiy tilim o'zbek", restored.memories.first().fact)
        assertEquals(1, restored.workflows.size)
        assertEquals("Tonggi rejim", restored.workflows.first().name)

        // Applying snapshot keeps current device API key intact
        val targetDevice = AgentSettings(apiKey = "DEVICE_LOCAL_KEY")
        val merged = FullBackupCodec.applySnapshotToSettings(targetDevice, restored.settingsSnapshot)
        assertEquals("DEVICE_LOCAL_KEY", merged.apiKey)
        assertEquals(ThemeMode.DARK, merged.themeMode)
        assertEquals(TtsEngine.CLOUD_AI, merged.ttsEngine)
        assertEquals("Puck", merged.ttsVoiceName)
        assertEquals(1.25f, merged.ttsSpeed, 0.001f)
        assertTrue(merged.biometricConfirmEnabled)
        assertEquals(22, merged.maxSteps)
    }

    @Test
    fun settingsRepositoryPersistsBiometricConfirmEnabled() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v42_bio_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        assertFalse(repo.settings.value.biometricConfirmEnabled)
        repo.update { it.copy(biometricConfirmEnabled = true) }

        val reloaded = SettingsRepository(prefs)
        assertTrue(reloaded.settings.value.biometricConfirmEnabled)
    }
}

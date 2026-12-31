package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.ApiUsageStats
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.system.HealthFixTarget
import com.phoneagent.app.system.HealthStatus
import com.phoneagent.app.system.SystemHealthChecker
import com.phoneagent.app.system.SystemHealthInputs
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HealthSetupAndPerChatUsageV52Test {

    @Test
    fun perChatUsageStats_tracksGlobalAndPerThreadIndependentlyAndPersists() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v52_per_chat_usage_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val repo = SettingsRepository(prefs)
        val mainId = repo.activeThreadId.value
        val secondThread = repo.createThread("Ish bo'yicha chat")

        // Record usage on Thread 2 (currently active)
        repo.recordApiUsage(promptTokens = 400, completionTokens = 250, usedVision = true, usedFallback = false)
        repo.recordTtsCall()

        // Switch back to Thread 1 and record usage there
        repo.selectThread(mainId)
        repo.recordApiUsage(promptTokens = 120, completionTokens = 80, usedVision = false, usedFallback = true)
        repo.recordApiUsage(promptTokens = 100, completionTokens = 100)

        // Verify global totals equal sum of both threads
        assertEquals(3L, repo.usageStats.value.totalRequests)
        assertEquals(1050L, repo.usageStats.value.totalTokens)
        assertEquals(1L, repo.usageStats.value.visionCalls)
        assertEquals(1L, repo.usageStats.value.ttsCalls)
        assertEquals(1L, repo.usageStats.value.fallbackSaves)

        // Verify Thread 1 vs Thread 2 isolation
        val t1 = repo.usageForThread(mainId)
        val t2 = repo.usageForThread(secondThread.id)
        assertEquals(2L, t1.totalRequests)
        assertEquals(400L, t1.totalTokens)
        assertEquals(1L, t1.fallbackSaves)
        assertEquals(0L, t1.visionCalls)

        assertEquals(1L, t2.totalRequests)
        assertEquals(650L, t2.totalTokens)
        assertEquals(1L, t2.visionCalls)
        assertEquals(1L, t2.ttsCalls)

        // Reload from SharedPreferences to verify persistence
        val reloaded = SettingsRepository(prefs)
        assertEquals(650L, reloaded.usageForThread(secondThread.id).totalTokens)
        assertEquals(400L, reloaded.usageForThread(mainId).totalTokens)

        // Reset single thread leaves the other thread intact
        reloaded.resetThreadUsageStats(mainId)
        assertEquals(0L, reloaded.usageForThread(mainId).totalTokens)
        assertEquals(650L, reloaded.usageForThread(secondThread.id).totalTokens)

        // Deleting a thread cleans up its usage entry
        reloaded.deleteThread(secondThread.id)
        assertFalse(reloaded.threadUsageStats.value.containsKey(secondThread.id))

        // Global reset clears everything
        reloaded.resetUsageStats()
        assertEquals(0L, reloaded.usageStats.value.totalTokens)
        assertTrue(reloaded.threadUsageStats.value.isEmpty())
    }

    @Test
    fun apiUsageStats_formatCompactFormatsNumbersCleanly() {
        assertEquals("0", ApiUsageStats.formatCompact(0L))
        assertEquals("850", ApiUsageStats.formatCompact(850L))
        assertEquals("1.4K", ApiUsageStats.formatCompact(1420L))
        assertEquals("1.25M", ApiUsageStats.formatCompact(1_250_000L))
    }

    @Test
    fun systemHealthChecker_evaluatesAllSubsystemsAndProvidesActionableFixes() {
        val fullHealthy = SystemHealthChecker.evaluate(
            SystemHealthInputs(
                settings = AgentSettings(aiMode = AiMode.CLOUD_API, apiKey = "AIzaTestKey123"),
                accessibilityConnected = true,
                overlayGranted = true,
                micGranted = true,
                notificationListenerEnabled = true,
                batteryUnrestricted = true,
                storageCacheBytes = 2L * 1024L * 1024L,
                isUz = true
            )
        )
        assertEquals(100, fullHealthy.scorePercent)
        assertEquals(0, fullHealthy.issueCount)
        assertTrue(fullHealthy.summary.contains("100%"))

        val unconfigured = SystemHealthChecker.evaluate(
            SystemHealthInputs(
                settings = AgentSettings(aiMode = AiMode.CLOUD_API, apiKey = ""),
                accessibilityConnected = false,
                overlayGranted = false,
                micGranted = false,
                notificationListenerEnabled = false,
                batteryUnrestricted = false,
                storageCacheBytes = 20L * 1024L * 1024L,
                isUz = true
            )
        )
        assertTrue(unconfigured.scorePercent < 60)
        val aiItem = unconfigured.items.first { it.id == "ai_engine" }
        assertEquals(HealthStatus.ACTION_NEEDED, aiItem.status)
        assertEquals(HealthFixTarget.OPEN_SETTINGS_AI, aiItem.fixTarget)

        val storageItem = unconfigured.items.first { it.id == "storage" }
        assertEquals(HealthStatus.WARN, storageItem.status)
        assertEquals(HealthFixTarget.CLEAN_CACHE, storageItem.fixTarget)

        // Local mode with valid model should mark AI Engine as OK even without cloud API key
        val localReady = SystemHealthChecker.evaluate(
            SystemHealthInputs(
                settings = AgentSettings(aiMode = AiMode.LOCAL, apiKey = ""),
                accessibilityConnected = true,
                overlayGranted = true,
                micGranted = true,
                notificationListenerEnabled = true,
                batteryUnrestricted = true,
                storageCacheBytes = 0L,
                localModelReady = true,
                isUz = false
            )
        )
        assertEquals(100, localReady.scorePercent)
    }

    @Test
    fun onboardingCompleted_autoSkipsConfiguredUpgradesAndSupportsReopen() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()

        // 1. Fresh install with no API key -> wizard should appear
        val freshPrefs = ctx.getSharedPreferences("v52_fresh_onboarding", Context.MODE_PRIVATE)
        freshPrefs.edit().clear().commit()
        val freshRepo = SettingsRepository(freshPrefs)
        assertFalse(freshRepo.onboardingCompleted.value)

        freshRepo.markOnboardingCompleted()
        assertTrue(freshRepo.onboardingCompleted.value)
        assertTrue(SettingsRepository(freshPrefs).onboardingCompleted.value)

        freshRepo.reopenOnboardingWizard()
        assertFalse(freshRepo.onboardingCompleted.value)

        // 2. Existing user upgrading with saved API key -> wizard auto-skipped
        val existingPrefs = ctx.getSharedPreferences("v52_existing_onboarding", Context.MODE_PRIVATE)
        existingPrefs.edit().clear().putString("api_key", "AIzaExistingUserKey").commit()
        val existingRepo = SettingsRepository(existingPrefs)
        assertTrue(existingRepo.onboardingCompleted.value)
    }

    @Test
    fun cloudApiProvider_streamingWithoutUsageMetadataEstimatesPerChatTokens() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v52_stream_est_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update {
            it.copy(
                cloudProvider = CloudProviderType.OPENAI_COMPATIBLE,
                apiKey = "sk-test",
                baseUrl = "https://mock.local/v1",
                cloudModelName = "test-model"
            )
        }
        val thread = repo.createThread("Stream Test Chat")

        val fakeSseBody = "data: {\"choices\":[{\"delta\":{\"content\":\"Salom, bugun sizga yordam beraman!\"}}]}\n\ndata: [DONE]\n"
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(fakeSseBody.toResponseBody("text/event-stream".toMediaType()))
                    .build()
            }
            .build()

        val provider = CloudApiProvider(mockClient, repo)
        val result = provider.streamChatReply(
            systemPrompt = "You are a helpful assistant.",
            userPrompt = "Salom, qisqacha javob ber!",
            onPartialText = {}
        ).getOrThrow()

        assertEquals("Salom, bugun sizga yordam beraman!", result)
        val chatStats = repo.usageForThread(thread.id)
        assertEquals(1L, chatStats.totalRequests)
        assertTrue("Prompt tokens should be estimated > 0", chatStats.promptTokens > 0L)
        assertTrue("Completion tokens should be estimated > 0", chatStats.completionTokens > 0L)
        assertEquals(chatStats.totalTokens, repo.usageStats.value.totalTokens)
    }
}

package com.phoneagent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.ErrorRecoveryAction
import com.phoneagent.app.data.ErrorRecoveryHelper
import com.phoneagent.app.data.StorageHygieneManager
import com.phoneagent.app.system.ApkInstallState
import com.phoneagent.app.system.InAppApkInstaller
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ErrorRecoveryAndUpdaterV48Test {

    @After
    fun tearDown() {
        InAppApkInstaller.resetState()
        InAppApkInstaller.httpClient = OkHttpClient()
    }

    @Test
    fun errorRecoveryHelperClassifiesApiKeyQuotaNetworkPermissionsAndLocalModel() {
        val dKey = ErrorRecoveryHelper.diagnose("HTTP 401 Unauthorized: API_KEY_INVALID", isUz = true)
        assertEquals(ErrorRecoveryAction.OPEN_API_SETTINGS, dKey.primaryAction)
        assertTrue(dKey.summary.contains("API kalit"))

        val dQuotaWithBackup = ErrorRecoveryHelper.diagnose(
            "HTTP 429 RESOURCE_EXHAUSTED quota exceeded",
            isUz = true,
            hasBackupApi = true
        )
        assertEquals(ErrorRecoveryAction.SWITCH_TO_BACKUP, dQuotaWithBackup.primaryAction)
        assertEquals(ErrorRecoveryAction.RETRY_MESSAGE, dQuotaWithBackup.secondaryAction)

        val dNet = ErrorRecoveryHelper.diagnose(
            "java.net.UnknownHostException: Unable to resolve host",
            isUz = false,
            hasLocalModel = true
        )
        assertEquals(ErrorRecoveryAction.RETRY_MESSAGE, dNet.primaryAction)
        assertEquals(ErrorRecoveryAction.SWITCH_TO_BACKUP, dNet.secondaryAction)

        val dPerm = ErrorRecoveryHelper.diagnose("Accessibility service is not connected", isUz = true)
        assertEquals(ErrorRecoveryAction.OPEN_PERMISSIONS, dPerm.primaryAction)

        val dLocal = ErrorRecoveryHelper.diagnose("MediaPipe model is null for .litertlm", isUz = false)
        assertEquals(ErrorRecoveryAction.OPEN_API_SETTINGS, dLocal.primaryAction)
    }

    @Test
    fun apkInstallerValidatesUrlsAndRejectsNonHttpsOrLocalhostOrNonApk() {
        assertTrue(
            InAppApkInstaller.isAllowedApkDownloadUrl(
                "https://github.com/MuhammadaliAliyev/android-ai-agent/releases/download/v4.8.0/app-release.apk"
            )
        )
        assertFalse(InAppApkInstaller.isAllowedApkDownloadUrl("http://github.com/foo/app.apk"))
        assertFalse(InAppApkInstaller.isAllowedApkDownloadUrl("https://localhost/app.apk"))
        assertFalse(InAppApkInstaller.isAllowedApkDownloadUrl("https://127.0.0.1/app.apk"))
        assertFalse(InAppApkInstaller.isAllowedApkDownloadUrl("https://github.com/MuhammadaliAliyev/android-ai-agent/releases"))
    }

    @Test
    fun apkInstallerDownloadsValidZipApkAndRejectsHtmlPayload() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()

        // 1. Valid ZIP/APK header
        val validZipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
        InAppApkInstaller.httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", InAppApkInstaller.APK_MIME_TYPE)
                    .body(validZipBytes.toResponseBody(InAppApkInstaller.APK_MIME_TYPE.toMediaType()))
                    .build()
            }
            .build()

        val okRes = InAppApkInstaller.downloadApk(ctx, "https://example.com/releases/app-release.apk")
        assertTrue(okRes.isSuccess)
        assertTrue(InAppApkInstaller.state.value is ApkInstallState.Ready)
        val apkFile = okRes.getOrThrow()
        assertTrue(apkFile.exists())
        assertTrue(InAppApkInstaller.hasValidZipApkHeader(apkFile))

        // 2. HTML payload rejected cleanly
        InAppApkInstaller.httpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "text/html")
                    .body("<html>Login</html>".toResponseBody("text/html".toMediaType()))
                    .build()
            }
            .build()

        val badRes = InAppApkInstaller.downloadApk(ctx, "https://example.com/releases/fake.apk")
        assertTrue(badRes.isFailure)
        assertTrue(InAppApkInstaller.state.value is ApkInstallState.Failed)
    }

    @Test
    fun storageHygieneManagerCountsAndClearsStagedUpdateApks() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val updatesDir = InAppApkInstaller.updatesDir(ctx)
        val dummyApk = File(updatesDir, "old_update.apk").apply {
            writeBytes(ByteArray(2048) { 0x50 })
        }
        assertTrue(dummyApk.exists())

        val before = StorageHygieneManager.inspectStorage(ctx)
        assertTrue(before.tempCacheBytes >= 2048L)

        val freed = StorageHygieneManager.clearAllCaches(ctx)
        assertTrue(freed >= 2048L)
        assertFalse(dummyApk.exists())
    }
}

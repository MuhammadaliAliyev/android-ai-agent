package com.phoneagent.app.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

sealed interface ApkInstallState {
    data object Idle : ApkInstallState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : ApkInstallState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }
    data class Ready(val apkFile: File) : ApkInstallState
    data class Failed(val message: String) : ApkInstallState
}

/**
 * Safe in-app APK updater using Android's official [FileProvider] and system package installer (v4.8).
 * Supports both direct HTTPS `.apk` downloads (GitHub Releases) and user-picked local `.apk` files.
 */
object InAppApkInstaller {
    const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    @Volatile
    var httpClient: OkHttpClient = OkHttpClient()

    private val _state = MutableStateFlow<ApkInstallState>(ApkInstallState.Idle)
    val state: StateFlow<ApkInstallState> = _state

    fun updatesDir(context: Context): File = File(context.cacheDir, "updates").apply { mkdirs() }

    suspend fun downloadApk(context: Context, url: String): Result<File> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!isAllowedApkDownloadUrl(cleanUrl)) {
            val err = "Only HTTPS .apk download URLs are supported."
            _state.value = ApkInstallState.Failed(err)
            return@withContext Result.failure(IllegalArgumentException(err))
        }

        val dir = updatesDir(context)
        val target = File(dir, "PhoneAgent-AI-update.apk")
        val part = File(dir, "PhoneAgent-AI-update.apk.part")

        try {
            if (part.exists()) part.delete()
            val req = Request.Builder()
                .url(cleanUrl)
                .addHeader("User-Agent", "PhoneAgent-AI-Updater/4.8")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = "HTTP ${resp.code}: ${resp.message}"
                    _state.value = ApkInstallState.Failed(err)
                    return@withContext Result.failure(IllegalStateException(err))
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (contentType.startsWith("text/html")) {
                    val err = "URL points to a webpage, not a direct .apk file."
                    _state.value = ApkInstallState.Failed(err)
                    return@withContext Result.failure(IllegalArgumentException(err))
                }
                val body = resp.body ?: error("Empty response body")
                val total = body.contentLength()
                var downloaded = 0L
                var lastEmit = 0L
                _state.value = ApkInstallState.Downloading(0L, total)

                body.byteStream().use { input ->
                    FileOutputStream(part).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r == -1) break
                            out.write(buf, 0, r)
                            downloaded += r
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || (total > 0L && downloaded >= total)) {
                                lastEmit = now
                                _state.value = ApkInstallState.Downloading(downloaded, total)
                            }
                        }
                    }
                }
            }

            if (!hasValidZipApkHeader(part)) {
                part.delete()
                val err = "Downloaded file is not a valid APK archive."
                _state.value = ApkInstallState.Failed(err)
                return@withContext Result.failure(IllegalArgumentException(err))
            }

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            _state.value = ApkInstallState.Ready(target)
            Result.success(target)
        } catch (t: Throwable) {
            part.delete()
            val msg = t.message ?: "APK download failed"
            _state.value = ApkInstallState.Failed(msg)
            Result.failure(t)
        }
    }

    suspend fun stageLocalApkUri(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        val dir = updatesDir(context)
        val target = File(dir, "PhoneAgent-AI-local.apk")
        val part = File(dir, "PhoneAgent-AI-local.apk.part")
        try {
            if (part.exists()) part.delete()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(part).use { out ->
                    input.copyTo(out)
                }
            } ?: error("Cannot open selected APK file")

            if (!hasValidZipApkHeader(part)) {
                part.delete()
                val err = "Selected file is not a valid Android APK."
                _state.value = ApkInstallState.Failed(err)
                return@withContext Result.failure(IllegalArgumentException(err))
            }

            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            _state.value = ApkInstallState.Ready(target)
            Result.success(target)
        } catch (t: Throwable) {
            part.delete()
            val msg = t.message ?: "Could not prepare APK"
            _state.value = ApkInstallState.Failed(msg)
            Result.failure(t)
        }
    }

    fun launchSystemInstaller(activityContext: Context, apkFile: File): Result<Unit> {
        return runCatching {
            require(apkFile.exists() && hasValidZipApkHeader(apkFile)) {
                "APK file missing or invalid"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !activityContext.packageManager.canRequestPackageInstalls()
            ) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activityContext.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(permIntent)
                error("ALLOW_INSTALL_PERMISSION_REQUIRED")
            }

            val contentUri = FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(installIntent)
        }
    }

    fun resetState() {
        _state.value = ApkInstallState.Idle
    }

    fun isAllowedApkDownloadUrl(rawUrl: String): Boolean {
        val u = rawUrl.trim()
        if (!u.startsWith("https://", ignoreCase = true)) return false
        val validated = LiveWebTools.normalizeAndValidatePublicUrl(u) ?: return false
        val pathLower = Uri.parse(validated).path.orEmpty().lowercase(Locale.US)
        return pathLower.endsWith(".apk")
    }

    fun hasValidZipApkHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 4L) return false
        val header = ByteArray(4)
        val read = runCatching {
            FileInputStream(file).use { it.read(header) }
        }.getOrDefault(0)
        return read == 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }
}

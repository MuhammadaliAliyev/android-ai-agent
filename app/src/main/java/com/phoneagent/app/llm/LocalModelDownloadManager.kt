package com.phoneagent.app.llm

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class Downloading(
        val modelId: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : ModelDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
    }
    data class Completed(val modelId: String, val localPath: String, val sizeBytes: Long) : ModelDownloadState
    data class Failed(val modelId: String, val message: String) : ModelDownloadState
    data class Cancelled(val modelId: String) : ModelDownloadState
}

@Singleton
class LocalModelDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _downloadState = MutableStateFlow<ModelDownloadState>(ModelDownloadState.Idle)
    val downloadState: StateFlow<ModelDownloadState> = _downloadState

    private val _downloadedModels = MutableStateFlow<List<DownloadedLocalModel>>(emptyList())
    val downloadedModels: StateFlow<List<DownloadedLocalModel>> = _downloadedModels

    init {
        refreshDownloadedModels()
    }

    fun modelsDir(): File = File(context.filesDir, "models").apply {
        if (!exists()) mkdirs()
    }

    fun refreshDownloadedModels() {
        val dir = modelsDir()
        val items = dir.listFiles()
            ?.filter { it.isFile && LocalModelCatalog.isSupportedModelFileName(it.name) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { DownloadedLocalModel(it.name, it.absolutePath, it.length()) }
            .orEmpty()
        _downloadedModels.value = items
    }

    fun startDownload(modelId: String, url: String, preferredFileName: String? = null) {
        val cleanUrl = LocalModelCatalog.normalizeHuggingFaceUrl(url)
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            _downloadState.value = ModelDownloadState.Failed(
                modelId = modelId,
                message = "Invalid URL: must start with http:// or https://"
            )
            return
        }
        cancelDownload()
        val fileName = LocalModelCatalog.sanitizeFileName(preferredFileName ?: cleanUrl)
        activeJob = scope.launch {
            downloadFileInternal(modelId, cleanUrl, fileName)
        }
    }

    internal suspend fun downloadFileInternal(
        modelId: String,
        url: String,
        fileName: String
    ): Result<File> {
        val normalizedUrl = LocalModelCatalog.normalizeHuggingFaceUrl(url)
        val dir = modelsDir()
        val targetFile = File(dir, fileName)
        val partFile = File(dir, "$fileName.part")

        return try {
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val requestBuilder = Request.Builder().url(normalizedUrl)
            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            val call = httpClient.newCall(requestBuilder.build())
            val response = call.execute()
            response.use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    val err = if (resp.code == 401 || resp.code == 403) {
                        "HTTP ${resp.code}: Gated/protected repo (login required). Use browser or an ungated Qwen 2.5 .task model."
                    } else {
                        "HTTP ${resp.code}: ${resp.message}"
                    }
                    _downloadState.value = ModelDownloadState.Failed(modelId, err)
                    return Result.failure(IllegalStateException(err))
                }

                val contentType = resp.header("Content-Type").orEmpty().lowercase(java.util.Locale.US)
                if (contentType.startsWith("text/html") || contentType.startsWith("application/json")) {
                    partFile.delete()
                    val err = "Server returned $contentType instead of a .task model (check URL uses /resolve/main/ and is not gated)."
                    _downloadState.value = ModelDownloadState.Failed(modelId, err)
                    return Result.failure(IllegalStateException(err))
                }

                val isResume = resp.code == 206 && existingBytes > 0L
                val body = resp.body ?: error("Empty response body")
                val contentLength = body.contentLength()
                val totalBytes = if (contentLength > 0L) {
                    if (isResume) existingBytes + contentLength else contentLength
                } else {
                    -1L
                }

                var downloaded = if (isResume) existingBytes else 0L
                var lastEmit = 0L
                _downloadState.value = ModelDownloadState.Downloading(modelId, fileName, downloaded, totalBytes)

                body.byteStream().use { input ->
                    FileOutputStream(partFile, isResume).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (!kotlin.coroutines.coroutineContext.isActive) {
                                throw CancellationException("Download cancelled")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 150L || (totalBytes > 0L && downloaded >= totalBytes)) {
                                lastEmit = now
                                _downloadState.value = ModelDownloadState.Downloading(
                                    modelId = modelId,
                                    fileName = fileName,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes
                                )
                            }
                        }
                    }
                }

                // Validate header bytes so HTML/GGUF/TFLite/LiteRT-LM payloads are rejected immediately
                val headBuf = ByteArray(256)
                val headRead = runCatching {
                    java.io.FileInputStream(partFile).use { it.read(headBuf) }
                }.getOrDefault(0).coerceAtLeast(0)
                val headerError = LocalModelCatalog.detectInvalidModelHeader(
                    headerBytes = headBuf.copyOf(headRead),
                    fileName = fileName,
                    isUz = false
                )
                if (headerError != null) {
                    partFile.delete()
                    _downloadState.value = ModelDownloadState.Failed(modelId, headerError)
                    return Result.failure(IllegalArgumentException(headerError))
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                refreshDownloadedModels()
                _downloadState.value = ModelDownloadState.Completed(
                    modelId = modelId,
                    localPath = targetFile.absolutePath,
                    sizeBytes = targetFile.length()
                )
                Result.success(targetFile)
            }
        } catch (ce: CancellationException) {
            _downloadState.value = ModelDownloadState.Cancelled(modelId)
            Result.failure(ce)
        } catch (t: Throwable) {
            _downloadState.value = ModelDownloadState.Failed(modelId, t.message ?: "Download failed")
            Result.failure(t)
        }
    }

    fun cancelDownload() {
        val current = _downloadState.value
        activeJob?.cancel()
        activeJob = null
        if (current is ModelDownloadState.Downloading) {
            _downloadState.value = ModelDownloadState.Cancelled(current.modelId)
        }
    }

    fun clearDownloadStatus() {
        if (_downloadState.value !is ModelDownloadState.Downloading) {
            _downloadState.value = ModelDownloadState.Idle
        }
    }

    fun deleteModel(absolutePath: String): Boolean {
        val file = File(absolutePath)
        val ok = runCatching {
            val canonicalDir = modelsDir().canonicalPath
            val canonicalFile = file.canonicalPath
            if (canonicalFile.startsWith(canonicalDir) && file.exists()) {
                file.delete()
            } else {
                false
            }
        }.getOrDefault(false)
        refreshDownloadedModels()
        return ok
    }
}

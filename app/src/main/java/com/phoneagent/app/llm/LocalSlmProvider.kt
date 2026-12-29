package com.phoneagent.app.llm

import android.app.ActivityManager
import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.phoneagent.app.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalSlmProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository
) : LlmProvider {

    override val name: String = "Local SLM (MediaPipe)"
    private var llmInference: LlmInference? = null
    private var loadedPath: String? = null
    private var loadedMaxTokens: Int = -1

    private val _isModelLoaded = MutableStateFlow(false)
    val isModelLoaded: StateFlow<Boolean> = _isModelLoaded

    private val _lastTokensPerSec = MutableStateFlow(0f)
    val lastTokensPerSec: StateFlow<Float> = _lastTokensPerSec

    override suspend fun generateNextAction(
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?
    ): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val cfg = settingsRepo.settings.value
                val isUz = cfg.language == "uz"
                val modelPath = cfg.localModelPath
                require(modelPath.isNotBlank() && File(modelPath).exists()) {
                    if (isUz) "Lokal model fayli topilmadi. Sozlamalardan .task yoki .bin faylni tanlang."
                    else "Local model file not found. Select a .task or .bin model in Settings."
                }
                ensureLoaded(modelPath, cfg.localMaxTokens)
                val fullPrompt = "$systemPrompt\n\n$userPrompt\nJSON:"
                val t0 = System.nanoTime()
                val output = llmInference?.generateResponse(fullPrompt)
                    ?: error("Local SLM engine is not initialized")
                val elapsedSec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
                val approxTokens = (output.length / 4.0).coerceAtLeast(1.0)
                _lastTokensPerSec.value = (approxTokens / elapsedSec).toFloat()
                output
            }
        }

    private fun ensureLoaded(path: String, maxTokens: Int) {
        if (llmInference != null && loadedPath == path && loadedMaxTokens == maxTokens) return
        unload()
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(path)
            .setMaxTokens(maxTokens)
            .build()
        llmInference = LlmInference.createFromOptions(context, options)
        loadedPath = path
        loadedMaxTokens = maxTokens
        _isModelLoaded.value = true
    }

    fun unload() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedPath = null
        loadedMaxTokens = -1
        _isModelLoaded.value = false
    }

    fun getMemorySummaryMb(): Pair<Long, Long> {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val totalMb = info.totalMem / (1024 * 1024)
            val usedMb = (info.totalMem - info.availMem) / (1024 * 1024)
            usedMb to totalMb
        }.getOrDefault(0L to 0L)
    }
}
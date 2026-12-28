package com.phoneagent.app.llm

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.phoneagent.app.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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

    override suspend fun generateNextAction(systemPrompt: String, userPrompt: String): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val modelPath = settingsRepo.settings.value.localModelPath
                require(modelPath.isNotBlank() && File(modelPath).exists()) {
                    "Local model file not found. Select a .task or .bin model in Settings."
                }
                ensureLoaded(modelPath)
                val fullPrompt = "$systemPrompt\n\n$userPrompt\nJSON:"
                llmInference?.generateResponse(fullPrompt)
                    ?: error("Local SLM engine is not initialized")
            }
        }

    private fun ensureLoaded(path: String) {
        if (llmInference != null && loadedPath == path) return
        unload()
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(path)
            .setMaxTokens(1024)
            .build()
        llmInference = LlmInference.createFromOptions(context, options)
        loadedPath = path
    }

    fun unload() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedPath = null
    }
}
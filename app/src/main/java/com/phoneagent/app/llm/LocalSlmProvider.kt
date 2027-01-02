package com.phoneagent.app.llm

import android.app.ActivityManager
import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.phoneagent.app.data.LocalDelegate
import com.phoneagent.app.data.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalSlmProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository
) : LlmProvider {

    override val name: String = "Local SLM (MediaPipe 0.10.35)"
    private val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var idleUnloadJob: Job? = null

    private var llmInference: LlmInference? = null
    private var loadedPath: String? = null
    private var loadedMaxTokens: Int = -1
    private var loadedDelegate: LocalDelegate? = null

    private val _isModelLoaded = MutableStateFlow(false)
    val isModelLoaded: StateFlow<Boolean> = _isModelLoaded

    private val _loadedModelName = MutableStateFlow<String?>(null)
    val loadedModelName: StateFlow<String?> = _loadedModelName

    private val _activeBackend = MutableStateFlow("NONE")
    val activeBackend: StateFlow<String> = _activeBackend

    private val _lastTokensPerSec = MutableStateFlow(0f)
    val lastTokensPerSec: StateFlow<Float> = _lastTokensPerSec

    private val _autoUnloadedAtMs = MutableStateFlow(0L)
    val autoUnloadedAtMs: StateFlow<Long> = _autoUnloadedAtMs

    /** Test hook to verify idle auto-unload without waiting full minutes. */
    internal var idleTimeoutOverrideMs: Long? = null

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
                val modelFile = File(modelPath)
                val validationError = LocalModelCatalog.validateModelFile(modelFile, isUz)
                require(validationError == null) { validationError ?: "Invalid local model" }
                cancelIdleTimer()
                try {
                    ensureLoaded(modelPath, cfg.localMaxTokens, cfg.localDelegate)
                } catch (initErr: Throwable) {
                    val raw = initErr.message.orEmpty()
                    if (raw.contains("model is null", ignoreCase = true) ||
                        raw.contains("LiteRTResourceCalculator", ignoreCase = true) ||
                        raw.contains("LlmLiteRTXnnpackExecutor", ignoreCase = true)
                    ) {
                        val hint = if (isUz) {
                            "MediaPipe bu model faylini ocha olmadi (.task formati mos emas yoki buzilgan). " +
                                "Sozlamalar → Lokal SLM dan tayyor Qwen 2.5 (.task) modelini 1 bosishda yuklab, Delegate = CPU va Max Context = 1024 qilib sinang."
                        } else {
                            "MediaPipe could not initialize this model file (incompatible or corrupted bundle). " +
                                "Try the 1-tap Qwen 2.5 (.task) download in Settings → Local SLM with Delegate = CPU and Max Context = 1024."
                        }
                        throw IllegalStateException(hint, initErr)
                    }
                    throw initErr
                }
                val fullPrompt = "$systemPrompt\n\n$userPrompt\nJSON:"
                val t0 = System.nanoTime()
                val output = llmInference?.generateResponse(fullPrompt)
                    ?: error("Local SLM engine is not initialized")
                val elapsedSec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
                val approxTokens = (output.length / 4.0).coerceAtLeast(1.0)
                _lastTokensPerSec.value = (approxTokens / elapsedSec).toFloat()
                output
            }.also {
                if (_isModelLoaded.value) {
                    scheduleIdleUnload(settingsRepo.settings.value.localIdleUnloadMinutes)
                }
            }
        }

    /**
     * Streams a plain-text conversational reply token-by-token on-device using MediaPipe
     * `LlmInference.generateResponseAsync(prompt, ProgressListener)` (v7.0).
     */
    suspend fun streamChatReply(
        systemPrompt: String,
        userPrompt: String,
        onPartialText: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.Default) {
        runCatching {
            val cfg = settingsRepo.settings.value
            val isUz = cfg.language == "uz"
            val modelPath = cfg.localModelPath
            val modelFile = File(modelPath)
            val validationError = LocalModelCatalog.validateModelFile(modelFile, isUz)
            require(validationError == null) { validationError ?: "Invalid local model" }
            cancelIdleTimer()
            ensureLoaded(modelPath, cfg.localMaxTokens, cfg.localDelegate)
            val engine = llmInference ?: error("Local SLM engine is not initialized")

            val fullPrompt = "$systemPrompt\n\n$userPrompt\n"
            val t0 = System.nanoTime()
            val acc = StringBuilder()
            val future = engine.generateResponseAsync(fullPrompt) { partial, _ ->
                if (!partial.isNullOrEmpty()) {
                    acc.append(partial)
                    onPartialText(acc.toString())
                }
            }
            val finalOutput = runCatching { future.get() }.getOrNull().orEmpty()
            val resultText = if (acc.isNotEmpty()) acc.toString() else finalOutput
            val elapsedSec = ((System.nanoTime() - t0) / 1_000_000_000.0).coerceAtLeast(0.05)
            val approxTokens = (resultText.length / 4.0).coerceAtLeast(1.0)
            _lastTokensPerSec.value = (approxTokens / elapsedSec).toFloat()
            resultText.trim()
        }.also {
            if (_isModelLoaded.value) {
                scheduleIdleUnload(settingsRepo.settings.value.localIdleUnloadMinutes)
            }
        }
    }

    @Synchronized
    private fun ensureLoaded(path: String, maxTokens: Int, delegate: LocalDelegate) {
        if (llmInference != null &&
            loadedPath == path &&
            loadedMaxTokens == maxTokens &&
            loadedDelegate == delegate
        ) {
            return
        }
        unloadInternal(isAutoUnload = false)

        val resolved = createInferenceWithFallback(path, maxTokens, delegate)
        llmInference = resolved.first
        _activeBackend.value = resolved.second
        loadedPath = path
        loadedMaxTokens = maxTokens
        loadedDelegate = delegate
        _loadedModelName.value = File(path).name
        _isModelLoaded.value = true
    }

    private fun createInferenceWithFallback(
        path: String,
        maxTokens: Int,
        delegate: LocalDelegate
    ): Pair<LlmInference, String> {
        val preferred = when (delegate) {
            LocalDelegate.CPU -> LlmInference.Backend.CPU
            LocalDelegate.GPU -> LlmInference.Backend.GPU
            LocalDelegate.AUTO -> LlmInference.Backend.DEFAULT
        }
        return try {
            val opts = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(path)
                .setMaxTokens(maxTokens)
                .setPreferredBackend(preferred)
                .build()
            val engine = LlmInference.createFromOptions(context, opts)
            engine to preferred.name
        } catch (gpuError: Throwable) {
            if (preferred == LlmInference.Backend.CPU) throw gpuError
            val fallbackOpts = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(path)
                .setMaxTokens(maxTokens)
                .setPreferredBackend(LlmInference.Backend.CPU)
                .build()
            val cpuEngine = LlmInference.createFromOptions(context, fallbackOpts)
            cpuEngine to "CPU (fallback)"
        }
    }

    internal fun scheduleIdleUnload(idleMinutes: Int) {
        cancelIdleTimer()
        val timeoutMs = idleTimeoutOverrideMs ?: if (idleMinutes > 0) idleMinutes * 60_000L else return
        if (timeoutMs <= 0L) return
        idleUnloadJob = timerScope.launch {
            delay(timeoutMs)
            unloadInternal(isAutoUnload = true)
        }
    }

    internal fun cancelIdleTimer() {
        idleUnloadJob?.cancel()
        idleUnloadJob = null
    }

    internal fun isIdleTimerActive(): Boolean = idleUnloadJob?.isActive == true

    /** Used by unit tests to attach a mock loaded state and verify timer-triggered unload. */
    internal fun markLoadedForTest(modelName: String, backend: String = "CPU") {
        _loadedModelName.value = modelName
        _activeBackend.value = backend
        _isModelLoaded.value = true
    }

    fun unload() {
        unloadInternal(isAutoUnload = false)
    }

    @Synchronized
    private fun unloadInternal(isAutoUnload: Boolean) {
        cancelIdleTimer()
        runCatching { llmInference?.close() }
        llmInference = null
        loadedPath = null
        loadedMaxTokens = -1
        loadedDelegate = null
        _loadedModelName.value = null
        _activeBackend.value = "NONE"
        _isModelLoaded.value = false
        if (isAutoUnload) {
            _autoUnloadedAtMs.value = System.currentTimeMillis()
        }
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
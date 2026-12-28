package com.phoneagent.app.voice

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var latestPartialTranscript: String = ""

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking

    init {
        runOnMain {
            runCatching {
                tts = TextToSpeech(context) { status ->
                    ttsReady = (status == TextToSpeech.SUCCESS)
                    if (ttsReady) {
                        configureTtsLanguage("uz")
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {
                                _isSpeaking.value = true
                            }

                            override fun onDone(utteranceId: String?) {
                                _isSpeaking.value = false
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                _isSpeaking.value = false
                            }
                        })
                    }
                }
            }
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun clearError() {
        _voiceError.value = null
    }

    private fun configureTtsLanguage(langCode: String) {
        val engine = tts ?: return
        val preferred = if (langCode == "uz") Locale("uz", "UZ") else Locale.US
        val availability = engine.isLanguageAvailable(preferred)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = preferred
        } else if (langCode == "uz") {
            val fallbackTr = Locale("tr", "TR")
            if (engine.isLanguageAvailable(fallbackTr) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = fallbackTr
            } else {
                engine.language = Locale.getDefault()
            }
        } else {
            engine.language = Locale.US
        }
    }

    fun speak(text: String, langCode: String = "uz") {
        if (text.isBlank() || !ttsReady) return
        runOnMain {
            runCatching {
                configureTtsLanguage(langCode)
                _isSpeaking.value = true
                tts?.speak(text.take(600), TextToSpeech.QUEUE_FLUSH, null, "agent_tts_${System.currentTimeMillis()}")
            }.onFailure {
                _isSpeaking.value = false
            }
        }
    }

    fun stopSpeaking() {
        runOnMain {
            runCatching { tts?.stop() }
            _isSpeaking.value = false
        }
    }

    fun toggleListening(
        langCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit = {},
        onUseFallbackIntent: ((Intent) -> Unit)? = null
    ) {
        if (_isListening.value) {
            stopListening()
        } else {
            startListening(langCode, onResult, onError, onUseFallbackIntent)
        }
    }

    fun startListening(
        langCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit = {},
        onUseFallbackIntent: ((Intent) -> Unit)? = null
    ) {
        runOnMain {
            stopSpeaking()
            _voiceError.value = null
            _partialText.value = ""
            latestPartialTranscript = ""

            if (!hasMicPermission()) {
                val msg = localizedError(
                    langCode,
                    "Mikrofon ruxsati berilmagan. Ruxsat bering.",
                    "Microphone permission is required."
                )
                _voiceError.value = msg
                _isListening.value = false
                onError(msg)
                return@runOnMain
            }

            val recognizer = createBestSpeechRecognizer()
            if (recognizer == null) {
                val fallback = createRecognizerActivityIntent(langCode)
                if (onUseFallbackIntent != null && canResolveActivity(fallback)) {
                    onUseFallbackIntent(fallback)
                    return@runOnMain
                }
                val msg = localizedError(
                    langCode,
                    "Qurilmada ovozni aniqlash xizmati topilmadi (Google Speech Services o'rnating).",
                    "Speech recognition service not found on this device."
                )
                _voiceError.value = msg
                _isListening.value = false
                onError(msg)
                return@runOnMain
            }

            destroyRecognizerInternal()
            speechRecognizer = recognizer.apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _voiceError.value = null
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                        _audioLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _audioLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        // Recover partial speech if recognizer timed out right after transcribing words
                        val salvaged = latestPartialTranscript.trim()
                        if (salvaged.isNotEmpty() && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                            latestPartialTranscript = ""
                            _partialText.value = ""
                            onResult(salvaged)
                            return
                        }
                        if (error == SpeechRecognizer.ERROR_CLIENT && salvaged.isEmpty()) {
                            return
                        }
                        // If direct service binding fails on custom OEM ROM, fall back to system dialog
                        if ((error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS || error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED) &&
                            onUseFallbackIntent != null
                        ) {
                            val fallback = createRecognizerActivityIntent(langCode)
                            if (error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && canResolveActivity(fallback)) {
                                onUseFallbackIntent(fallback)
                                return
                            }
                        }
                        val msg = mapSpeechError(error, langCode)
                        _voiceError.value = msg
                        _partialText.value = ""
                        onError(msg)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        val recognized = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull { it.isNotBlank() }
                            ?.trim()
                            ?: latestPartialTranscript.trim()

                        latestPartialTranscript = ""
                        _partialText.value = ""
                        if (recognized.isNotBlank()) {
                            onResult(recognized)
                        } else {
                            val msg = mapSpeechError(SpeechRecognizer.ERROR_NO_MATCH, langCode)
                            _voiceError.value = msg
                            onError(msg)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull { it.isNotBlank() }
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            latestPartialTranscript = partial
                            _partialText.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = buildSpeechIntent(langCode)
            runCatching {
                _isListening.value = true
                speechRecognizer?.startListening(intent)
            }.onFailure { err ->
                _isListening.value = false
                val fallback = createRecognizerActivityIntent(langCode)
                if (onUseFallbackIntent != null && canResolveActivity(fallback)) {
                    onUseFallbackIntent(fallback)
                } else {
                    val msg = err.message ?: localizedError(
                        langCode,
                        "Mikrofonni ishga tushirib bo'lmadi.",
                        "Failed to start microphone."
                    )
                    _voiceError.value = msg
                    onError(msg)
                }
            }
        }
    }

    fun stopListening() {
        runOnMain {
            runCatching { speechRecognizer?.stopListening() }
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }

    fun cancelListening() {
        runOnMain {
            latestPartialTranscript = ""
            _partialText.value = ""
            _isListening.value = false
            _audioLevel.value = 0f
            destroyRecognizerInternal()
        }
    }

    fun createRecognizerActivityIntent(langCode: String): Intent {
        val localeTag = if (langCode == "uz") "uz-UZ" else "en-US"
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                if (langCode == "uz") "Buyruqni gapiring..." else "Speak your command..."
            )
        }
    }

    private fun buildSpeechIntent(langCode: String): Intent {
        val localeTag = if (langCode == "uz") "uz-UZ" else "en-US"
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
    }

    private fun createBestSpeechRecognizer(): SpeechRecognizer? {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            return runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        }
        val services = runCatching {
            context.packageManager.queryIntentServices(Intent("android.speech.RecognitionService"), 0)
        }.getOrDefault(emptyList())
        val firstService = services.firstOrNull()?.serviceInfo ?: return null
        val component = ComponentName(firstService.packageName, firstService.name)
        return runCatching { SpeechRecognizer.createSpeechRecognizer(context, component) }.getOrNull()
    }

    private fun canResolveActivity(intent: Intent): Boolean {
        return runCatching {
            intent.resolveActivity(context.packageManager) != null
        }.getOrDefault(false)
    }

    private fun destroyRecognizerInternal() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun localizedError(langCode: String, uz: String, en: String): String =
        if (langCode == "uz") uz else en

    fun mapSpeechError(error: Int, langCode: String): String {
        val isUz = langCode == "uz"
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO ->
                if (isUz) "Ovoz yozishda xatolik yuz berdi." else "Audio recording error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                if (isUz) "Mikrofon ruxsati berilmagan." else "Microphone permission not granted."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                if (isUz) "Ovozni aniqlash uchun internet aloqasini tekshiring." else "Network error during speech recognition."
            SpeechRecognizer.ERROR_NO_MATCH ->
                if (isUz) "Nutq aniqlanmadi. Qaytadan balandroq gapiring." else "No speech recognized. Please try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                if (isUz) "Mikrofon band. Biroz kutib qayta urinib ko'ring." else "Speech recognizer is busy. Try again."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                if (isUz) "Ovoz eshitilmadi (vaqt tugadi)." else "No speech input detected."
            else ->
                if (isUz) "Ovozni aniqlash xatosi (kod: $error)." else "Speech recognition error (code: $error)."
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

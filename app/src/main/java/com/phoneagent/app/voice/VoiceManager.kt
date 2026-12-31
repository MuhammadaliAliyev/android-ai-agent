package com.phoneagent.app.voice

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.StorageHygieneManager
import com.phoneagent.app.data.SttEngine
import com.phoneagent.app.data.TtsEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepo: SettingsRepository,
    private val cloudSttProvider: CloudSttProvider,
    private val cloudTtsProvider: CloudTtsProvider
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val voiceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var currentTtsOnDone: (() -> Unit)? = null
    private var cloudTtsJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeAudioFocusRequest: AudioFocusRequest? = null

    // v5.0: Sequential sentence queue for low-latency Streaming Sentence TTS
    private val streamingQueue = ArrayDeque<String>()
    private var streamingSessionActive = false
    private var streamingStreamFinished = false
    private var streamingPlayingChunk = false
    private var streamingLangCode = "uz"
    private var streamingOnAllDone: (() -> Unit)? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var latestPartialTranscript: String = ""

    private var cloudRecorder: WavAudioRecorder? = null
    private var cloudRecordingJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _isTranscribing = MutableStateFlow(false)
    val isTranscribing: StateFlow<Boolean> = _isTranscribing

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
                                abandonSpeechAudioFocus()
                                _isSpeaking.value = false
                                val cb = currentTtsOnDone
                                currentTtsOnDone = null
                                cb?.let { runOnMain(it) }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                abandonSpeechAudioFocus()
                                _isSpeaking.value = false
                                val cb = currentTtsOnDone
                                currentTtsOnDone = null
                                cb?.let { runOnMain(it) }
                            }
                        })
                    }
                }
            }
        }
    }

    private fun requestSpeechAudioFocus() {
        runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            abandonSpeechAudioFocus()
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .build()
            audioManager.requestAudioFocus(req)
            activeAudioFocusRequest = req
        }
    }

    private fun abandonSpeechAudioFocus() {
        runCatching {
            val req = activeAudioFocusRequest ?: return
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager.abandonAudioFocusRequest(req)
            activeAudioFocusRequest = null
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
        runCatching { engine.setSpeechRate(settingsRepo.settings.value.ttsSpeed) }
    }

    private fun resetStreamingQueueInternal() {
        streamingQueue.clear()
        streamingSessionActive = false
        streamingStreamFinished = false
        streamingPlayingChunk = false
        streamingOnAllDone = null
    }

    /**
     * Starts a low-latency Streaming Sentence TTS session (v5.0).
     * Sentences pushed via [enqueueStreamingSentence] begin speaking immediately while the LLM
     * continues streaming subsequent text. Works with both Android TTS and Cloud AI TTS.
     */
    fun beginStreamingSpeech(langCode: String = "uz") {
        runOnMain {
            resetStreamingQueueInternal()
            currentTtsOnDone = null
            stopCloudPlaybackInternal()
            runCatching { tts?.stop() }
            streamingSessionActive = true
            streamingStreamFinished = false
            streamingPlayingChunk = false
            streamingLangCode = langCode
            streamingOnAllDone = null
        }
    }

    fun enqueueStreamingSentence(sentence: String) {
        val cleanText = StreamingSentenceExtractor.sanitizeForSpeech(sentence)
            .take(CloudTtsProvider.MAX_TTS_CHARS)
            .trim()
        if (cleanText.isBlank()) return
        runOnMain {
            if (!streamingSessionActive) return@runOnMain
            streamingQueue.addLast(cleanText)
            if (!streamingPlayingChunk) {
                playNextStreamingChunk()
            }
        }
    }

    fun finishStreamingSpeech(onAllDone: (() -> Unit)? = null) {
        runOnMain {
            if (!streamingSessionActive) {
                onAllDone?.invoke()
                return@runOnMain
            }
            streamingStreamFinished = true
            streamingOnAllDone = onAllDone
            if (!streamingPlayingChunk && streamingQueue.isEmpty()) {
                streamingSessionActive = false
                streamingStreamFinished = false
                val cb = streamingOnAllDone
                streamingOnAllDone = null
                cb?.invoke()
            }
        }
    }

    private fun playNextStreamingChunk() {
        if (!streamingSessionActive) return
        val next = streamingQueue.removeFirstOrNull()
        if (next == null) {
            streamingPlayingChunk = false
            if (streamingStreamFinished) {
                streamingSessionActive = false
                streamingStreamFinished = false
                val cb = streamingOnAllDone
                streamingOnAllDone = null
                cb?.invoke()
            }
            return
        }
        streamingPlayingChunk = true
        speakSingleChunk(next, streamingLangCode) {
            playNextStreamingChunk()
        }
    }

    private fun speakSingleChunk(
        cleanText: String,
        langCode: String,
        onDone: (() -> Unit)?
    ) {
        val cfg = settingsRepo.settings.value
        val useCloudTts = cfg.ttsEngine == TtsEngine.CLOUD_AI && cfg.apiKey.isNotBlank()
        if (useCloudTts) {
            speakWithCloudTts(cleanText, langCode, onDone)
        } else {
            speakWithAndroidTts(cleanText, langCode, onDone)
        }
    }

    fun speak(
        text: String,
        langCode: String = "uz",
        onDone: (() -> Unit)? = null
    ) {
        runOnMain { resetStreamingQueueInternal() }
        val cleanText = StreamingSentenceExtractor.sanitizeForSpeech(text)
            .ifBlank { text.trim() }
            .take(CloudTtsProvider.MAX_TTS_CHARS)
        if (cleanText.isBlank()) {
            onDone?.let { runOnMain(it) }
            return
        }
        speakSingleChunk(cleanText, langCode, onDone)
    }

    private fun speakWithCloudTts(
        text: String,
        langCode: String,
        onDone: (() -> Unit)?
    ) {
        runOnMain {
            stopCloudPlaybackInternal()
            runCatching { tts?.stop() }
            currentTtsOnDone = onDone
            _isSpeaking.value = true

            cloudTtsJob = voiceScope.launch {
                val cfg = settingsRepo.settings.value
                val cacheKey = StorageHygieneManager.buildTtsCacheKey(
                    provider = cfg.cloudProvider.name,
                    model = cfg.ttsModelName,
                    voice = cfg.ttsVoiceName,
                    speed = cfg.ttsSpeed,
                    text = text
                )
                val cachedFile = withContext(Dispatchers.IO) {
                    val dir = StorageHygieneManager.getTtsCacheDir(context)
                    listOf("wav", "mp3", "ogg")
                        .map { ext -> File(dir, "$cacheKey.$ext") }
                        .firstOrNull { it.exists() && it.length() > 0L }
                        ?.also { it.setLastModified(System.currentTimeMillis()) }
                }

                if (cachedFile != null) {
                    playAudioFile(cachedFile, cfg.ttsSpeed, onDone)
                    return@launch
                }

                val res = cloudTtsProvider.synthesize(text, langCode)
                res.onSuccess { audio ->
                    val savedFile = withContext(Dispatchers.IO) {
                        runCatching {
                            val dir = StorageHygieneManager.getTtsCacheDir(context)
                            val file = File(dir, "$cacheKey.${audio.extension}")
                            file.writeBytes(audio.bytes)
                            StorageHygieneManager.enforceTtsCacheBudget(dir)
                            file
                        }.getOrNull()
                    }
                    if (savedFile != null) {
                        playAudioFile(savedFile, cfg.ttsSpeed, onDone)
                    } else {
                        _isSpeaking.value = false
                        val cb = currentTtsOnDone
                        currentTtsOnDone = null
                        speakWithAndroidTts(text, langCode, cb)
                    }
                }.onFailure { err ->
                    _voiceError.value = err.message
                    val cb = currentTtsOnDone
                    currentTtsOnDone = null
                    _isSpeaking.value = false
                    speakWithAndroidTts(text, langCode, cb)
                }
            }
        }
    }

    private fun playAudioFile(
        audioFile: File,
        speed: Float,
        onDone: (() -> Unit)?
    ) {
        runOnMain {
            runCatching {
                requestSpeechAudioFocus()
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(audioFile.absolutePath)
                    setOnCompletionListener { mp ->
                        runCatching { mp.release() }
                        if (mediaPlayer === mp) mediaPlayer = null
                        abandonSpeechAudioFocus()
                        _isSpeaking.value = false
                        val cb = currentTtsOnDone
                        currentTtsOnDone = null
                        cb?.let { runOnMain(it) }
                    }
                    setOnErrorListener { mp, _, _ ->
                        runCatching { mp.release() }
                        if (mediaPlayer === mp) mediaPlayer = null
                        abandonSpeechAudioFocus()
                        _isSpeaking.value = false
                        val cb = currentTtsOnDone
                        currentTtsOnDone = null
                        cb?.let { runOnMain(it) }
                        true
                    }
                    prepare()
                    if (speed != 1.0f) {
                        runCatching { playbackParams = playbackParams.setSpeed(speed) }
                    }
                    start()
                }
                mediaPlayer = player
            }.onFailure {
                abandonSpeechAudioFocus()
                _isSpeaking.value = false
                val cb = currentTtsOnDone ?: onDone
                currentTtsOnDone = null
                cb?.let { runOnMain(it) }
            }
        }
    }

    private fun speakWithAndroidTts(
        text: String,
        langCode: String,
        onDone: (() -> Unit)?
    ) {
        if (text.isBlank() || !ttsReady) {
            onDone?.let { runOnMain(it) }
            return
        }
        runOnMain {
            runCatching {
                stopCloudPlaybackInternal()
                requestSpeechAudioFocus()
                configureTtsLanguage(langCode)
                currentTtsOnDone = onDone
                _isSpeaking.value = true
                val res = tts?.speak(
                    text,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "agent_tts_${System.currentTimeMillis()}"
                )
                if (res != TextToSpeech.SUCCESS) {
                    abandonSpeechAudioFocus()
                    _isSpeaking.value = false
                    val cb = currentTtsOnDone
                    currentTtsOnDone = null
                    cb?.invoke()
                }
            }.onFailure {
                abandonSpeechAudioFocus()
                _isSpeaking.value = false
                val cb = currentTtsOnDone
                currentTtsOnDone = null
                cb?.invoke()
            }
        }
    }

    private fun stopCloudPlaybackInternal() {
        cloudTtsJob?.cancel()
        cloudTtsJob = null
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }

    fun stopSpeaking() {
        runOnMain {
            resetStreamingQueueInternal()
            currentTtsOnDone = null
            stopCloudPlaybackInternal()
            runCatching { tts?.stop() }
            abandonSpeechAudioFocus()
            _isSpeaking.value = false
        }
    }

    /**
     * Immediately updates playback speed for active Cloud MediaPlayer (if playing)
     * and Android native TextToSpeech engine for subsequent utterances (v5.7).
     */
    fun applyLiveTtsSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.50f)
        runOnMain {
            runCatching { tts?.setSpeechRate(clamped) }
            runCatching {
                val mp = mediaPlayer
                if (mp != null && mp.isPlaying) {
                    mp.playbackParams = mp.playbackParams.setSpeed(clamped)
                }
            }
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
        val cfg = settingsRepo.settings.value
        val useCloudAudio = cfg.sttEngine == SttEngine.CLOUD_AI_AUDIO && cfg.apiKey.isNotBlank()
        if (useCloudAudio) {
            startCloudAudioListening(langCode, onResult, onError)
        } else {
            startNativeListening(langCode, onResult, onError, onUseFallbackIntent)
        }
    }

    private fun startCloudAudioListening(
        langCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        runOnMain {
            stopSpeaking()
            cancelListeningInternal()
            _voiceError.value = null
            _partialText.value = ""

            if (!hasMicPermission()) {
                val msg = localizedError(
                    langCode,
                    "Mikrofon ruxsati berilmagan. Ruxsat bering.",
                    "Microphone permission is required."
                )
                _voiceError.value = msg
                onError(msg)
                return@runOnMain
            }

            val recorder = WavAudioRecorder()
            cloudRecorder = recorder
            _isListening.value = true
            _partialText.value = if (langCode == "uz") "Cloud AI audio yozilmoqda..." else "Recording for Cloud AI STT..."

            cloudRecordingJob = voiceScope.launch {
                val recResult = recorder.recordUntilSilence(
                    onAmplitudeLevel = { lvl -> _audioLevel.value = lvl }
                )
                _isListening.value = false
                _audioLevel.value = 0f

                val wavBytes = recResult.getOrElse { err ->
                    _partialText.value = ""
                    val msg = err.message ?: localizedError(
                        langCode,
                        "Ovoz yozib olinmadi.",
                        "Failed to capture audio."
                    )
                    _voiceError.value = msg
                    onError(msg)
                    return@launch
                }

                _isTranscribing.value = true
                _partialText.value = if (langCode == "uz") "AI matnga aylantirmoqda..." else "Transcribing with AI..."
                val sttRes = cloudSttProvider.transcribe(wavBytes, langCode)
                _isTranscribing.value = false
                _partialText.value = ""

                sttRes.fold(
                    onSuccess = { text -> onResult(text) },
                    onFailure = { err ->
                        val msg = err.message ?: localizedError(
                            langCode,
                            "Ovozni aniqlashda xatolik.",
                            "Cloud STT error."
                        )
                        _voiceError.value = msg
                        onError(msg)
                    }
                )
            }
        }
    }

    private fun startNativeListening(
        langCode: String,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
        onUseFallbackIntent: ((Intent) -> Unit)?
    ) {
        runOnMain {
            stopSpeaking()
            cancelListeningInternal()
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
                    "Qurilmada ovozni aniqlash xizmati topilmadi. Sozlamalardan 'Cloud AI Audio' STT ni yoqing.",
                    "Speech recognition service not found. Switch to 'Cloud AI Audio' STT in Settings."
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
                        if (error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED && onUseFallbackIntent != null) {
                            val fallback = createRecognizerActivityIntent(langCode)
                            if (canResolveActivity(fallback)) {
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
            cloudRecorder?.requestStop()
            runCatching { speechRecognizer?.stopListening() }
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }

    fun cancelListening() {
        runOnMain {
            cancelListeningInternal()
        }
    }

    private fun cancelListeningInternal() {
        cloudRecorder?.requestStop()
        cloudRecorder = null
        cloudRecordingJob?.cancel()
        cloudRecordingJob = null
        latestPartialTranscript = ""
        _partialText.value = ""
        _isListening.value = false
        _isTranscribing.value = false
        _audioLevel.value = 0f
        destroyRecognizerInternal()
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

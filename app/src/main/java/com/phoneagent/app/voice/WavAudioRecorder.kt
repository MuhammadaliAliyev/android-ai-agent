package com.phoneagent.app.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Records 16kHz 16-bit mono PCM audio with live RMS metering and simple voice-activity silence
 * detection, then wraps the bytes in a standard RIFF WAV header for Cloud AI Audio STT
 * (Google Gemini Audio & Groq/OpenAI Whisper).
 */
class WavAudioRecorder {

    @Volatile
    private var stopRequested = false

    fun requestStop() {
        stopRequested = true
    }

    @SuppressLint("MissingPermission")
    suspend fun recordUntilSilence(
        maxDurationMs: Long = 18_000L,
        silenceTimeoutMs: Long = 1_650L,
        initialWaitTimeoutMs: Long = 6_000L,
        onAmplitudeLevel: (Float) -> Unit = {}
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            stopRequested = false
            val sampleRate = SAMPLE_RATE
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
                .coerceAtLeast(3200)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                channelConfig,
                audioFormat,
                minBuf * 2
            )
            check(recorder.state == AudioRecord.STATE_INITIALIZED) {
                "Failed to initialize AudioRecord"
            }

            val pcmOut = ByteArrayOutputStream(sampleRate * 2 * 5)
            val buffer = ShortArray(1024)
            val startTime = System.currentTimeMillis()
            var speechDetected = false
            var lastVoiceTime = startTime

            try {
                recorder.startRecording()
                while (isActive && !stopRequested) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read <= 0) continue

                    val rms = computeRms(buffer, read)
                    val normalized = (rms / 6500.0).toFloat().coerceIn(0.05f, 1.0f)
                    onAmplitudeLevel(normalized)

                    val now = System.currentTimeMillis()
                    if (rms >= SPEECH_RMS_THRESHOLD) {
                        speechDetected = true
                        lastVoiceTime = now
                    }

                    // Write little-endian 16-bit PCM samples
                    val byteBuf = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until read) {
                        byteBuf.putShort(buffer[i])
                    }
                    pcmOut.write(byteBuf.array())

                    val elapsed = now - startTime
                    if (elapsed >= maxDurationMs) break
                    if (speechDetected && (now - lastVoiceTime) >= silenceTimeoutMs) break
                    if (!speechDetected && elapsed >= initialWaitTimeoutMs) break
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                onAmplitudeLevel(0f)
            }

            val pcmBytes = pcmOut.toByteArray()
            check(pcmBytes.size >= MIN_AUDIO_BYTES) {
                "No speech audio recorded"
            }
            encodePcmToWav(pcmBytes, sampleRate = sampleRate, channels = 1, bitsPerSample = 16)
        }
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val SPEECH_RMS_THRESHOLD = 900.0
        private const val MIN_AUDIO_BYTES = 3_200 // ~0.1s at 16kHz 16-bit mono

        fun computeRms(samples: ShortArray, length: Int): Double {
            if (length <= 0) return 0.0
            var sumSq = 0.0
            for (i in 0 until length) {
                val s = samples[i].toDouble()
                sumSq += s * s
            }
            return sqrt(sumSq / length)
        }

        fun encodePcmToWav(
            pcmData: ByteArray,
            sampleRate: Int = SAMPLE_RATE,
            channels: Int = 1,
            bitsPerSample: Int = 16
        ): ByteArray {
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = (channels * bitsPerSample / 8).toShort()
            val totalDataLen = pcmData.size + 36
            val out = ByteBuffer.allocate(44 + pcmData.size).order(ByteOrder.LITTLE_ENDIAN)

            // RIFF chunk descriptor
            out.put("RIFF".toByteArray(Charsets.US_ASCII))
            out.putInt(totalDataLen)
            out.put("WAVE".toByteArray(Charsets.US_ASCII))

            // fmt sub-chunk
            out.put("fmt ".toByteArray(Charsets.US_ASCII))
            out.putInt(16) // PCM chunk size
            out.putShort(1) // PCM format
            out.putShort(channels.toShort())
            out.putInt(sampleRate)
            out.putInt(byteRate)
            out.putShort(blockAlign)
            out.putShort(bitsPerSample.toShort())

            // data sub-chunk
            out.put("data".toByteArray(Charsets.US_ASCII))
            out.putInt(pcmData.size)
            out.put(pcmData)
            return out.array()
        }
    }
}

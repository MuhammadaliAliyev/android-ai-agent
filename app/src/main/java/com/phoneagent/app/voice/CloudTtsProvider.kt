package com.phoneagent.app.voice

import android.util.Base64
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

data class SynthesizedAudio(
    val bytes: ByteArray,
    val extension: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SynthesizedAudio) return false
        return extension == other.extension && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = 31 * bytes.contentHashCode() + extension.hashCode()
}

/**
 * Cloud AI Text-to-Speech provider (v3.7).
 *
 * - Google Gemini TTS (`gemini-2.5-flash-preview-tts`, `gemini-2.5-pro-preview-tts`, etc.):
 *   returns 24 kHz 16-bit mono PCM in `inlineData` which is wrapped into standard WAV for MediaPlayer.
 * - OpenAI-compatible TTS (`/audio/speech`, e.g. `gpt-4o-mini-tts`, `tts-1`, `tts-1-hd`, Groq PlayAI):
 *   returns MP3 audio bytes directly.
 */
@Singleton
class CloudTtsProvider @Inject constructor(
    private val client: OkHttpClient,
    private val settingsRepo: SettingsRepository
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun synthesize(text: String, langCode: String): Result<SynthesizedAudio> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanText = text.trim().take(MAX_TTS_CHARS)
                require(cleanText.isNotEmpty()) { "Empty TTS text" }

                val cfg = settingsRepo.settings.value
                val isUz = langCode == "uz"
                require(cfg.apiKey.isNotBlank()) {
                    if (isUz) "Cloud AI TTS uchun API Key kerak. Sozlamalardan kiriting."
                    else "API Key is required for Cloud AI TTS."
                }

                val audio = when (cfg.cloudProvider) {
                    CloudProviderType.GEMINI -> synthesizeWithGemini(
                        apiKey = cfg.apiKey,
                        model = cfg.ttsModelName.ifBlank { DEFAULT_GEMINI_TTS_MODEL },
                        voiceName = cfg.ttsVoiceName.ifBlank { DEFAULT_GEMINI_VOICE },
                        text = cleanText
                    )
                    CloudProviderType.OPENAI_COMPATIBLE -> synthesizeWithOpenAi(
                        baseUrl = cfg.baseUrl,
                        apiKey = cfg.apiKey,
                        model = cfg.ttsModelName.ifBlank { DEFAULT_OPENAI_TTS_MODEL },
                        voiceName = cfg.ttsVoiceName.ifBlank { DEFAULT_OPENAI_VOICE },
                        text = cleanText
                    )
                }
                settingsRepo.recordTtsCall()
                audio
            }
        }

    private fun synthesizeWithGemini(
        apiKey: String,
        model: String,
        voiceName: String,
        text: String
    ): SynthesizedAudio {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val bodyJson = buildGeminiTtsRequestJson(text = text, voiceName = voiceName)
        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Gemini TTS (${resp.code}): ${raw.take(220)}")
            }
            return parseGeminiTtsAudio(raw, json)
        }
    }

    private fun synthesizeWithOpenAi(
        baseUrl: String,
        apiKey: String,
        model: String,
        voiceName: String,
        text: String
    ): SynthesizedAudio {
        val cleanBase = baseUrl.trimEnd('/').ifBlank { "https://api.openai.com/v1" }
        val url = "$cleanBase/audio/speech"
        val bodyJson = buildOpenAiTtsRequestJson(model = model, voiceName = voiceName, text = text)
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                error("Cloud TTS (${resp.code}): ${errBody.take(220)}")
            }
            val bytes = resp.body?.bytes() ?: error("Empty Cloud TTS audio response")
            require(bytes.isNotEmpty()) { "Empty Cloud TTS audio response" }
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val ext = when {
                contentType.contains("wav") -> "wav"
                contentType.contains("ogg") || contentType.contains("opus") -> "ogg"
                else -> "mp3"
            }
            return SynthesizedAudio(bytes = bytes, extension = ext)
        }
    }

    companion object {
        const val MAX_TTS_CHARS = 650
        const val DEFAULT_GEMINI_TTS_MODEL = "gemini-2.5-flash-preview-tts"
        const val DEFAULT_OPENAI_TTS_MODEL = "gpt-4o-mini-tts"
        const val DEFAULT_GEMINI_VOICE = "Kore"
        const val DEFAULT_OPENAI_VOICE = "alloy"

        val GEMINI_TTS_MODELS = listOf(
            "gemini-2.5-flash-preview-tts",
            "gemini-2.5-pro-preview-tts"
        )

        val OPENAI_TTS_MODELS = listOf(
            "gpt-4o-mini-tts",
            "tts-1",
            "tts-1-hd"
        )

        val GEMINI_VOICES = listOf(
            "Kore",
            "Puck",
            "Charon",
            "Aoede",
            "Fenrir",
            "Zephyr"
        )

        val OPENAI_VOICES = listOf(
            "alloy",
            "nova",
            "shimmer",
            "echo",
            "onyx",
            "fable"
        )

        fun buildGeminiTtsRequestJson(text: String, voiceName: String): String {
            val safeVoice = voiceName.trim().ifBlank { DEFAULT_GEMINI_VOICE }
            return buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("parts", buildJsonArray {
                            add(buildJsonObject {
                                put("text", JsonPrimitive(text))
                            })
                        })
                    })
                })
                put("generationConfig", buildJsonObject {
                    put("responseModalities", buildJsonArray {
                        add(JsonPrimitive("AUDIO"))
                    })
                    put("speechConfig", buildJsonObject {
                        put("voiceConfig", buildJsonObject {
                            put("prebuiltVoiceConfig", buildJsonObject {
                                put("voiceName", JsonPrimitive(safeVoice))
                            })
                        })
                    })
                })
            }.toString()
        }

        fun buildOpenAiTtsRequestJson(model: String, voiceName: String, text: String): String {
            val safeModel = model.trim().ifBlank { DEFAULT_OPENAI_TTS_MODEL }
            val safeVoice = voiceName.trim().ifBlank { DEFAULT_OPENAI_VOICE }
            return buildJsonObject {
                put("model", JsonPrimitive(safeModel))
                put("voice", JsonPrimitive(safeVoice))
                put("input", JsonPrimitive(text))
                put("response_format", JsonPrimitive("mp3"))
            }.toString()
        }

        fun extractSampleRate(mimeType: String, defaultRate: Int = 24_000): Int {
            val match = Regex("rate=(\\d+)", RegexOption.IGNORE_CASE).find(mimeType)
            return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8_000, 96_000) ?: defaultRate
        }

        fun parseGeminiTtsAudio(
            rawJson: String,
            jsonParser: Json = Json { ignoreUnknownKeys = true },
            base64Decoder: (String) -> ByteArray = { Base64.decode(it, Base64.DEFAULT) }
        ): SynthesizedAudio {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val candidates = root["candidates"]?.jsonArray
                ?: error("Gemini TTS returned no candidates")
            val parts = candidates.firstOrNull()
                ?.jsonObject?.get("content")
                ?.jsonObject?.get("parts")
                ?.jsonArray
                ?: error("Gemini TTS returned no audio parts")

            for (part in parts) {
                val inlineData = part.jsonObject["inlineData"]?.jsonObject ?: continue
                val dataB64 = inlineData["data"]?.jsonPrimitive?.content.orEmpty()
                if (dataB64.isBlank()) continue
                val mime = inlineData["mimeType"]?.jsonPrimitive?.content.orEmpty().lowercase()
                val rawBytes = base64Decoder(dataB64)
                require(rawBytes.isNotEmpty()) { "Decoded Gemini TTS audio is empty" }

                return when {
                    mime.contains("l16") || mime.contains("pcm") -> {
                        val rate = extractSampleRate(mime, defaultRate = 24_000)
                        val wavBytes = WavAudioRecorder.encodePcmToWav(
                            pcmData = rawBytes,
                            sampleRate = rate,
                            channels = 1,
                            bitsPerSample = 16
                        )
                        SynthesizedAudio(bytes = wavBytes, extension = "wav")
                    }
                    mime.contains("wav") -> SynthesizedAudio(bytes = rawBytes, extension = "wav")
                    mime.contains("ogg") || mime.contains("opus") -> SynthesizedAudio(bytes = rawBytes, extension = "ogg")
                    else -> SynthesizedAudio(bytes = rawBytes, extension = "mp3")
                }
            }
            error("Gemini TTS response contained no inlineData audio")
        }
    }
}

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
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Cloud AI Audio Speech-to-Text engine (v2.2).
 *
 * Uses Google Gemini native multimodal audio input (excellent Uzbek accuracy) when GEMINI is selected,
 * or OpenAI/Groq Whisper (`/audio/transcriptions`) when OPENAI_COMPATIBLE is selected.
 */
@Singleton
class CloudSttProvider @Inject constructor(
    private val client: OkHttpClient,
    private val settingsRepo: SettingsRepository
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val wavMediaType = "audio/wav".toMediaType()

    suspend fun transcribe(wavBytes: ByteArray, langCode: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cfg = settingsRepo.settings.value
                val isUz = langCode == "uz"
                require(cfg.apiKey.isNotBlank()) {
                    if (isUz) "Cloud AI STT uchun API Key kerak. Sozlamalardan kiriting."
                    else "API Key is required for Cloud AI Audio STT."
                }

                val transcript = when (cfg.cloudProvider) {
                    CloudProviderType.GEMINI -> transcribeWithGemini(
                        apiKey = cfg.apiKey,
                        model = cfg.cloudModelName.ifBlank { "gemini-2.5-flash" },
                        wavBytes = wavBytes,
                        langCode = langCode
                    )
                    CloudProviderType.OPENAI_COMPATIBLE -> transcribeWithWhisper(
                        baseUrl = cfg.baseUrl,
                        apiKey = cfg.apiKey,
                        model = cfg.sttModelName.ifBlank { "whisper-large-v3-turbo" },
                        wavBytes = wavBytes,
                        langCode = langCode
                    )
                }.trim()

                require(transcript.isNotBlank()) {
                    if (isUz) "Nutq aniqlanmadi. Qaytadan gapiring."
                    else "No speech recognized. Please try again."
                }
                transcript
            }
        }

    private fun transcribeWithGemini(
        apiKey: String,
        model: String,
        wavBytes: ByteArray,
        langCode: String
    ): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val base64Audio = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
        val langHint = if (langCode == "uz") "Uzbek (O'zbek tili, Latin script)" else "English"
        val prompt = "Transcribe the user's speech accurately in $langHint. " +
            "Return ONLY the exact transcribed text with no quotes, no prefixes, and no extra commentary. " +
            "If the audio is silent or unintelligible, return an empty string."

        val bodyJson = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                        add(buildJsonObject {
                            put("inlineData", buildJsonObject {
                                put("mimeType", JsonPrimitive("audio/wav"))
                                put("data", JsonPrimitive(base64Audio))
                            })
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(0.0))
            })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini STT (${resp.code}): ${raw.take(200)}")
            val root = json.parseToJsonElement(raw).jsonObject
            val candidates = root["candidates"]?.jsonArray ?: return ""
            return candidates[0].jsonObject["content"]
                ?.jsonObject?.get("parts")
                ?.jsonArray?.get(0)
                ?.jsonObject?.get("text")
                ?.jsonPrimitive?.content.orEmpty()
        }
    }

    private fun transcribeWithWhisper(
        baseUrl: String,
        apiKey: String,
        model: String,
        wavBytes: ByteArray,
        langCode: String
    ): String {
        val cleanBase = baseUrl.trimEnd('/').ifBlank { "https://api.groq.com/openai/v1" }
        val url = "$cleanBase/audio/transcriptions"
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "speech.wav", wavBytes.toRequestBody(wavMediaType))
            .addFormDataPart("model", model)
            .addFormDataPart("language", if (langCode == "uz") "uz" else "en")
            .build()

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Whisper STT (${resp.code}): ${raw.take(200)}")
            val root = json.parseToJsonElement(raw).jsonObject
            return root["text"]?.jsonPrimitive?.content.orEmpty()
        }
    }
}

package com.phoneagent.app.llm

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

@Singleton
class CloudApiProvider @Inject constructor(
    private val client: OkHttpClient,
    private val settingsRepo: SettingsRepository
) : LlmProvider {

    override val name: String = "Cloud API"
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun generateNextAction(systemPrompt: String, userPrompt: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cfg = settingsRepo.settings.value
                val isUz = cfg.language == "uz"
                require(cfg.apiKey.isNotBlank()) {
                    if (isUz) "API kalit kiritilmagan. Sozlamalar bo'limidan API Key kiriting."
                    else "API key is empty. Please set it in Settings."
                }
                val model = cfg.cloudModelName.ifBlank { "gemini-2.5-flash" }

                when (cfg.cloudProvider) {
                    CloudProviderType.GEMINI -> callGemini(cfg.apiKey, model, cfg.temperature, systemPrompt, userPrompt)
                    CloudProviderType.OPENAI_COMPATIBLE -> callOpenAi(cfg.baseUrl, cfg.apiKey, model, cfg.temperature, systemPrompt, userPrompt)
                }
            }
        }

    suspend fun testConnection(): Result<String> {
        val pingSystem = "Return ONLY valid JSON: {\"thought\":\"ok\",\"action\":\"done\",\"params\":{},\"is_done\":true,\"message\":\"Connected!\"}"
        return generateNextAction(pingSystem, "Ping test")
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val bodyJson = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", JsonPrimitive(userPrompt)) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(temperature))
                put("responseMimeType", JsonPrimitive("application/json"))
            })
        }.toString()

        val req = Request.Builder().url(url).post(bodyJson.toRequestBody(mediaType)).build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Gemini API (${resp.code}): ${raw.take(240)}")
            val root = json.parseToJsonElement(raw).jsonObject
            val candidates = root["candidates"]?.jsonArray
                ?: error("Gemini response contained no candidates")
            return candidates[0].jsonObject["content"]!!
                .jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        }
    }

    private fun callOpenAi(
        baseUrl: String,
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val cleanBase = baseUrl.trimEnd('/').ifBlank { "https://openrouter.ai/api/v1" }
        val url = "$cleanBase/chat/completions"
        val bodyJson = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("temperature", JsonPrimitive(temperature))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("system"))
                    put("content", JsonPrimitive(systemPrompt))
                })
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", JsonPrimitive(userPrompt))
                })
            })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toRequestBody(mediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("API (${resp.code}): ${raw.take(240)}")
            val root = json.parseToJsonElement(raw).jsonObject
            val choices = root["choices"]?.jsonArray
                ?: error("API response contained no choices")
            return choices[0].jsonObject["message"]!!
                .jsonObject["content"]!!.jsonPrimitive.content
        }
    }
}

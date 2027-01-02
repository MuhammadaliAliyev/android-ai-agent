package com.phoneagent.app.llm

import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class AvailableModelsResult(
    val chatModels: List<String>,
    val ttsModels: List<String>,
    val sttModels: List<String>
)

@Singleton
class CloudApiProvider @Inject constructor(
    private val client: OkHttpClient,
    private val settingsRepo: SettingsRepository
) : LlmProvider {

    override val name: String = "Cloud API"
    private val mediaType = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun generateNextAction(
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?
    ): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cfg = settingsRepo.settings.value
                val isUz = cfg.language == "uz"
                require(cfg.apiKey.isNotBlank()) {
                    if (isUz) "API kalit kiritilmagan. Sozlamalar bo'limidan API Key kiriting."
                    else "API key is empty. Please set it in Settings."
                }
                val model = cfg.cloudModelName.ifBlank { "gemini-2.5-flash" }

                try {
                    executeProviderCall(
                        provider = cfg.cloudProvider,
                        apiKey = cfg.apiKey,
                        baseUrl = cfg.baseUrl,
                        model = model,
                        temperature = cfg.temperature,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        imageBase64Jpeg = imageBase64Jpeg,
                        usedFallback = false
                    )
                } catch (primaryErr: Throwable) {
                    if (cfg.fallbackEnabled &&
                        cfg.fallbackApiKey.isNotBlank() &&
                        isFallbackEligibleError(primaryErr)
                    ) {
                        executeProviderCall(
                            provider = cfg.fallbackProvider,
                            apiKey = cfg.fallbackApiKey,
                            baseUrl = cfg.fallbackBaseUrl,
                            model = cfg.fallbackModelName,
                            temperature = cfg.temperature,
                            systemPrompt = systemPrompt,
                            userPrompt = userPrompt,
                            imageBase64Jpeg = imageBase64Jpeg,
                            usedFallback = true
                        )
                    } else {
                        throw primaryErr
                    }
                }
            }
        }

    /**
     * Streams a plain-text conversational reply token-by-token using SSE (Gemini `:streamGenerateContent?alt=sse`
     * or OpenAI-compatible `stream: true`), with automatic fallback if primary fails before emitting tokens.
     */
    suspend fun streamChatReply(
        systemPrompt: String,
        userPrompt: String,
        onPartialText: (String) -> Unit
    ): Result<String> = streamMultimodalChatReply(
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        imageBase64Jpeg = null,
        onPartialText = onPartialText
    )

    /**
     * Multimodal SSE streaming (v7.0): streams replies token-by-token even when an image attachment is included.
     */
    suspend fun streamMultimodalChatReply(
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String? = null,
        onPartialText: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cfg = settingsRepo.settings.value
            val isUz = cfg.language == "uz"
            require(cfg.apiKey.isNotBlank()) {
                if (isUz) "API kalit kiritilmagan. Sozlamalar bo'limidan API Key kiriting."
                else "API key is empty. Please set it in Settings."
            }
            val model = cfg.cloudModelName.ifBlank { "gemini-2.5-flash" }

            try {
                executeStreamCall(
                    provider = cfg.cloudProvider,
                    apiKey = cfg.apiKey,
                    baseUrl = cfg.baseUrl,
                    model = model,
                    temperature = cfg.temperature,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    imageBase64Jpeg = imageBase64Jpeg,
                    usedFallback = false,
                    onPartialText = onPartialText
                )
            } catch (primaryErr: Throwable) {
                if (cfg.fallbackEnabled &&
                    cfg.fallbackApiKey.isNotBlank() &&
                    isFallbackEligibleError(primaryErr)
                ) {
                    executeStreamCall(
                        provider = cfg.fallbackProvider,
                        apiKey = cfg.fallbackApiKey,
                        baseUrl = cfg.fallbackBaseUrl,
                        model = cfg.fallbackModelName,
                        temperature = cfg.temperature,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        imageBase64Jpeg = imageBase64Jpeg,
                        usedFallback = true,
                        onPartialText = onPartialText
                    )
                } else {
                    throw primaryErr
                }
            }
        }
    }

    suspend fun fetchAvailableModels(): Result<AvailableModelsResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cfg = settingsRepo.settings.value
                val isUz = cfg.language == "uz"
                require(cfg.apiKey.isNotBlank()) {
                    if (isUz) "Modellarni yuklash uchun avval API Key kiriting."
                    else "Please enter an API Key before fetching models."
                }
                when (cfg.cloudProvider) {
                    CloudProviderType.GEMINI -> {
                        val url = "https://generativelanguage.googleapis.com/v1beta/models?key=${cfg.apiKey}"
                        val req = Request.Builder().url(url).get().build()
                        client.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) error("Gemini Models (${resp.code}): ${raw.take(200)}")
                            parseGeminiModelsJson(raw, json)
                        }
                    }
                    CloudProviderType.OPENAI_COMPATIBLE -> {
                        val cleanBase = cfg.baseUrl.trimEnd('/').ifBlank { "https://openrouter.ai/api/v1" }
                        val url = "$cleanBase/models"
                        val req = Request.Builder()
                            .url(url)
                            .addHeader("Authorization", "Bearer ${cfg.apiKey}")
                            .get()
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val raw = resp.body?.string().orEmpty()
                            if (!resp.isSuccessful) error("Models API (${resp.code}): ${raw.take(200)}")
                            parseOpenAiModelsJson(raw, json)
                        }
                    }
                }
            }
        }

    suspend fun testConnection(): Result<String> {
        val pingSystem = "Return ONLY valid JSON: {\"thought\":\"ok\",\"action\":\"done\",\"params\":{},\"is_done\":true,\"message\":\"Connected!\"}"
        return generateNextAction(pingSystem, "Ping test")
    }

    suspend fun checkLatestRelease(currentVersion: String): Result<com.phoneagent.app.system.UpdateCheckResult> =
        com.phoneagent.app.system.AppUpdateChecker(client).checkLatestRelease(currentVersion)

    private fun executeProviderCall(
        provider: CloudProviderType,
        apiKey: String,
        baseUrl: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean
    ): String {
        return when (provider) {
            CloudProviderType.GEMINI -> callGemini(
                apiKey = apiKey,
                model = model,
                temperature = temperature,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                imageBase64Jpeg = imageBase64Jpeg,
                usedFallback = usedFallback
            )
            CloudProviderType.OPENAI_COMPATIBLE -> callOpenAiWithVisionFallback(
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                temperature = temperature,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                imageBase64Jpeg = imageBase64Jpeg,
                usedFallback = usedFallback
            )
        }
    }

    private fun executeStreamCall(
        provider: CloudProviderType,
        apiKey: String,
        baseUrl: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean,
        onPartialText: (String) -> Unit
    ): String {
        return when (provider) {
            CloudProviderType.GEMINI -> streamGeminiChat(
                apiKey = apiKey,
                model = model,
                temperature = temperature,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                imageBase64Jpeg = imageBase64Jpeg,
                usedFallback = usedFallback,
                onPartialText = onPartialText
            )
            CloudProviderType.OPENAI_COMPATIBLE -> streamOpenAiChat(
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                temperature = temperature,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                imageBase64Jpeg = imageBase64Jpeg,
                usedFallback = usedFallback,
                onPartialText = onPartialText
            )
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean
    ): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val bodyJson = buildGeminiAgentBodyJson(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = temperature,
            imageBase64Jpeg = imageBase64Jpeg,
            includeResponseSchema = true
        )

        val req = Request.Builder().url(url).post(bodyJson.toRequestBody(mediaType)).build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 400) {
                    val plainBody = buildGeminiAgentBodyJson(
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        temperature = temperature,
                        imageBase64Jpeg = imageBase64Jpeg,
                        includeResponseSchema = false
                    )
                    val retryReq = Request.Builder().url(url).post(plainBody.toRequestBody(mediaType)).build()
                    client.newCall(retryReq).execute().use { retryResp ->
                        val retryRaw = retryResp.body?.string().orEmpty()
                        if (!retryResp.isSuccessful) error("Gemini API (${retryResp.code}): ${retryRaw.take(240)}")
                        return parseGeminiGenerateContent(retryRaw, imageBase64Jpeg, usedFallback)
                    }
                }
                error("Gemini API (${resp.code}): ${raw.take(240)}")
            }
            return parseGeminiGenerateContent(raw, imageBase64Jpeg, usedFallback)
        }
    }

    private fun parseGeminiGenerateContent(
        raw: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean
    ): String {
        val root = json.parseToJsonElement(raw).jsonObject
        val usage = root["usageMetadata"]?.jsonObject
        settingsRepo.recordApiUsage(
            promptTokens = usage?.get("promptTokenCount")?.jsonPrimitive?.longOrNull ?: 0L,
            completionTokens = usage?.get("candidatesTokenCount")?.jsonPrimitive?.longOrNull ?: 0L,
            usedVision = !imageBase64Jpeg.isNullOrBlank(),
            usedFallback = usedFallback
        )
        val candidates = root["candidates"]?.jsonArray
            ?: error("Gemini response contained no candidates")
        return candidates[0].jsonObject["content"]!!
            .jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
    }

    private fun streamGeminiChat(
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean,
        onPartialText: (String) -> Unit
    ): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse&key=$apiKey"
        val enableSearch = settingsRepo.settings.value.webSearchEnabled
        val bodyJson = buildGeminiStreamBodyJson(
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            temperature = temperature,
            enableWebSearch = enableSearch,
            imageBase64Jpeg = imageBase64Jpeg
        )

        val req = Request.Builder().url(url).post(bodyJson.toRequestBody(mediaType)).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                // Automatic retry without google_search tool if a preview/older model rejects Search Grounding
                if (enableSearch && resp.code == 400) {
                    val plainBody = buildGeminiStreamBodyJson(
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        temperature = temperature,
                        enableWebSearch = false,
                        imageBase64Jpeg = imageBase64Jpeg
                    )
                    val retryReq = Request.Builder().url(url).post(plainBody.toRequestBody(mediaType)).build()
                    client.newCall(retryReq).execute().use { retryResp ->
                        if (!retryResp.isSuccessful) {
                            error("Gemini Stream (${retryResp.code}): ${retryResp.body?.string().orEmpty().take(240)}")
                        }
                        return consumeGeminiSseStream(retryResp, systemPrompt, userPrompt, usedFallback, !imageBase64Jpeg.isNullOrBlank(), onPartialText)
                    }
                }
                error("Gemini Stream (${resp.code}): ${errBody.take(240)}")
            }
            return consumeGeminiSseStream(resp, systemPrompt, userPrompt, usedFallback, !imageBase64Jpeg.isNullOrBlank(), onPartialText)
        }
    }

    private fun consumeGeminiSseStream(
        resp: okhttp3.Response,
        systemPrompt: String,
        userPrompt: String,
        usedFallback: Boolean,
        usedVision: Boolean,
        onPartialText: (String) -> Unit
    ): String {
        val source = resp.body?.charStream()?.buffered() ?: error("Empty Gemini stream")
        val acc = StringBuilder()
        val groundingSources = LinkedHashSet<Pair<String, String>>()
        var promptTokens = 0L
        var completionTokens = 0L

        source.forEachLine { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return@forEachLine
            val payload = trimmed.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") return@forEachLine
            val parsed = parseGeminiSseChunk(payload, json)
            if (parsed.textDelta.isNotEmpty()) {
                acc.append(parsed.textDelta)
                onPartialText(acc.toString())
            }
            if (parsed.groundingSources.isNotEmpty()) {
                groundingSources.addAll(parsed.groundingSources)
            }
            if (parsed.promptTokens > 0L) promptTokens = parsed.promptTokens
            if (parsed.completionTokens > 0L) completionTokens = parsed.completionTokens
        }

        val mainText = acc.toString().trim()
        val effectivePromptTokens = if (promptTokens > 0L) promptTokens else estimateTokenCount(systemPrompt, userPrompt)
        val effectiveCompletionTokens = if (completionTokens > 0L) completionTokens else estimateTokenCount(mainText)
        settingsRepo.recordApiUsage(
            promptTokens = effectivePromptTokens,
            completionTokens = effectiveCompletionTokens,
            usedVision = usedVision,
            usedFallback = usedFallback
        )
        if (mainText.isBlank() || groundingSources.isEmpty()) return mainText
        val isUz = settingsRepo.settings.value.language == "uz"
        val header = if (isUz) "\n\n### 🌐 Manbalar" else "\n\n### 🌐 Sources"
        val sourcesBlock = groundingSources.take(4).joinToString("\n") { (title, uri) ->
            "- **${title.ifBlank { uri }}** — $uri"
        }
        return "$mainText$header\n$sourcesBlock"
    }

    private fun callOpenAiWithVisionFallback(
        baseUrl: String,
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean
    ): String {
        if (imageBase64Jpeg.isNullOrBlank()) {
            return callOpenAi(baseUrl, apiKey, model, temperature, systemPrompt, userPrompt, null, usedFallback)
        }
        return runCatching {
            callOpenAi(baseUrl, apiKey, model, temperature, systemPrompt, userPrompt, imageBase64Jpeg, usedFallback)
        }.getOrElse {
            callOpenAi(baseUrl, apiKey, model, temperature, systemPrompt, userPrompt, null, usedFallback)
        }
    }

    private fun callOpenAi(
        baseUrl: String,
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean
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
                    if (imageBase64Jpeg.isNullOrBlank()) {
                        put("content", JsonPrimitive(userPrompt))
                    } else {
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", JsonPrimitive("text"))
                                put("text", JsonPrimitive(userPrompt))
                            })
                            add(buildJsonObject {
                                put("type", JsonPrimitive("image_url"))
                                put("image_url", buildJsonObject {
                                    put("url", JsonPrimitive("data:image/jpeg;base64,$imageBase64Jpeg"))
                                })
                            })
                        })
                    }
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
            val usage = root["usage"]?.jsonObject
            settingsRepo.recordApiUsage(
                promptTokens = usage?.get("prompt_tokens")?.jsonPrimitive?.longOrNull ?: 0L,
                completionTokens = usage?.get("completion_tokens")?.jsonPrimitive?.longOrNull ?: 0L,
                usedVision = !imageBase64Jpeg.isNullOrBlank(),
                usedFallback = usedFallback
            )
            val choices = root["choices"]?.jsonArray
                ?: error("API response contained no choices")
            return choices[0].jsonObject["message"]!!
                .jsonObject["content"]!!.jsonPrimitive.content
        }
    }

    private fun streamOpenAiChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        temperature: Float,
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String?,
        usedFallback: Boolean,
        onPartialText: (String) -> Unit
    ): String {
        val cleanBase = baseUrl.trimEnd('/').ifBlank { "https://openrouter.ai/api/v1" }
        val url = "$cleanBase/chat/completions"
        val bodyJson = buildJsonObject {
            put("model", JsonPrimitive(model))
            put("temperature", JsonPrimitive(temperature))
            put("stream", JsonPrimitive(true))
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("system"))
                    put("content", JsonPrimitive(systemPrompt))
                })
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    if (imageBase64Jpeg.isNullOrBlank()) {
                        put("content", JsonPrimitive(userPrompt))
                    } else {
                        put("content", buildJsonArray {
                            add(buildJsonObject {
                                put("type", JsonPrimitive("text"))
                                put("text", JsonPrimitive(userPrompt))
                            })
                            add(buildJsonObject {
                                put("type", JsonPrimitive("image_url"))
                                put("image_url", buildJsonObject {
                                    put("url", JsonPrimitive("data:image/jpeg;base64,$imageBase64Jpeg"))
                                })
                            })
                        })
                    }
                })
            })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toRequestBody(mediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                val errBody = resp.body?.string().orEmpty()
                error("API Stream (${resp.code}): ${errBody.take(240)}")
            }
            val source = resp.body?.charStream()?.buffered() ?: error("Empty OpenAI stream")
            val acc = StringBuilder()
            var promptTokens = 0L
            var completionTokens = 0L

            source.forEachLine { line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("data:")) return@forEachLine
                val payload = trimmed.removePrefix("data:").trim()
                if (payload.isEmpty() || payload == "[DONE]") return@forEachLine
                val parsed = parseOpenAiSseChunk(payload, json)
                if (parsed.textDelta.isNotEmpty()) {
                    acc.append(parsed.textDelta)
                    onPartialText(acc.toString())
                }
                if (parsed.promptTokens > 0L) promptTokens = parsed.promptTokens
                if (parsed.completionTokens > 0L) completionTokens = parsed.completionTokens
            }

            val mainText = acc.toString().trim()
            val effectivePromptTokens = if (promptTokens > 0L) promptTokens else estimateTokenCount(systemPrompt, userPrompt)
            val effectiveCompletionTokens = if (completionTokens > 0L) completionTokens else estimateTokenCount(mainText)
            settingsRepo.recordApiUsage(
                promptTokens = effectivePromptTokens,
                completionTokens = effectiveCompletionTokens,
                usedVision = !imageBase64Jpeg.isNullOrBlank(),
                usedFallback = usedFallback
            )
            return mainText
        }
    }

    private fun estimateTokenCount(vararg texts: String): Long {
        val totalChars = texts.sumOf { it.length }
        if (totalChars <= 0) return 0L
        return ((totalChars + 3) / 4).toLong().coerceAtLeast(1L)
    }

    internal data class SseChunk(
        val textDelta: String,
        val promptTokens: Long = 0L,
        val completionTokens: Long = 0L,
        val groundingSources: List<Pair<String, String>> = emptyList()
    )

    companion object {
        /**
         * Builds the Gemini `generateContent` JSON request body for agent steps,
         * enforcing an explicit `responseSchema` matching [AgentStepDecision] (v7.0).
         */
        fun buildGeminiAgentBodyJson(
            systemPrompt: String,
            userPrompt: String,
            temperature: Float,
            imageBase64Jpeg: String? = null,
            includeResponseSchema: Boolean = true
        ): String = buildJsonObject {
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
                        if (!imageBase64Jpeg.isNullOrBlank()) {
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", JsonPrimitive("image/jpeg"))
                                    put("data", JsonPrimitive(imageBase64Jpeg))
                                })
                            })
                        }
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(temperature))
                put("responseMimeType", JsonPrimitive("application/json"))
                if (includeResponseSchema) {
                    put("responseSchema", buildJsonObject {
                        put("type", JsonPrimitive("OBJECT"))
                        put("properties", buildJsonObject {
                            put("thought", buildJsonObject { put("type", JsonPrimitive("STRING")) })
                            put("action", buildJsonObject { put("type", JsonPrimitive("STRING")) })
                            put("params", buildJsonObject { put("type", JsonPrimitive("OBJECT")) })
                            put("requires_confirmation", buildJsonObject { put("type", JsonPrimitive("BOOLEAN")) })
                            put("is_done", buildJsonObject { put("type", JsonPrimitive("BOOLEAN")) })
                            put("message", buildJsonObject { put("type", JsonPrimitive("STRING")) })
                        })
                        put("required", buildJsonArray {
                            add(JsonPrimitive("thought"))
                            add(JsonPrimitive("action"))
                            add(JsonPrimitive("is_done"))
                        })
                    })
                }
            })
        }.toString()

        fun buildGeminiStreamBodyJson(
            systemPrompt: String,
            userPrompt: String,
            temperature: Float,
            enableWebSearch: Boolean,
            imageBase64Jpeg: String? = null
        ): String = buildJsonObject {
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
                        if (!imageBase64Jpeg.isNullOrBlank()) {
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", JsonPrimitive("image/jpeg"))
                                    put("data", JsonPrimitive(imageBase64Jpeg))
                                })
                            })
                        }
                    })
                })
            })
            if (enableWebSearch) {
                put("tools", buildJsonArray {
                    add(buildJsonObject {
                        put("google_search", buildJsonObject {})
                    })
                })
            }
            put("generationConfig", buildJsonObject {
                put("temperature", JsonPrimitive(temperature))
            })
        }.toString()

        internal fun isFallbackEligibleError(err: Throwable): Boolean {
            if (err is IOException) return true
            val msg = err.message.orEmpty().lowercase()
            return msg.contains("(429)") ||
                msg.contains("(500)") ||
                msg.contains("(502)") ||
                msg.contains("(503)") ||
                msg.contains("(504)") ||
                msg.contains("rate limit") ||
                msg.contains("resource_exhausted") ||
                msg.contains("quota") ||
                msg.contains("overloaded") ||
                msg.contains("timeout")
        }

        internal fun parseGeminiSseChunk(
            payload: String,
            jsonParser: Json = Json { ignoreUnknownKeys = true }
        ): SseChunk {
            return runCatching {
                val root = jsonParser.parseToJsonElement(payload).jsonObject
                val firstCandidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                val text = firstCandidate
                    ?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                val groundingSources = firstCandidate
                    ?.get("groundingMetadata")?.jsonObject
                    ?.get("groundingChunks")?.jsonArray
                    ?.mapNotNull { chunkEl ->
                        val web = chunkEl.jsonObject["web"]?.jsonObject ?: return@mapNotNull null
                        val uri = web["uri"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        val title = web["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (uri.isNotBlank()) title to uri else null
                    }.orEmpty()
                val usage = root["usageMetadata"]?.jsonObject
                SseChunk(
                    textDelta = text,
                    promptTokens = usage?.get("promptTokenCount")?.jsonPrimitive?.longOrNull ?: 0L,
                    completionTokens = usage?.get("candidatesTokenCount")?.jsonPrimitive?.longOrNull ?: 0L,
                    groundingSources = groundingSources
                )
            }.getOrDefault(SseChunk(""))
        }

        internal fun parseOpenAiSseChunk(
            payload: String,
            jsonParser: Json = Json { ignoreUnknownKeys = true }
        ): SseChunk {
            return runCatching {
                val root = jsonParser.parseToJsonElement(payload).jsonObject
                val text = root["choices"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("delta")?.jsonObject
                    ?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
                val usage = root["usage"]?.jsonObject
                SseChunk(
                    textDelta = text,
                    promptTokens = usage?.get("prompt_tokens")?.jsonPrimitive?.longOrNull ?: 0L,
                    completionTokens = usage?.get("completion_tokens")?.jsonPrimitive?.longOrNull ?: 0L
                )
            }.getOrDefault(SseChunk(""))
        }

        fun parseGeminiModelsJson(
            rawJson: String,
            jsonParser: Json = Json { ignoreUnknownKeys = true }
        ): AvailableModelsResult {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val arr = root["models"]?.jsonArray ?: return AvailableModelsResult(emptyList(), emptyList(), emptyList())
            val chat = mutableListOf<String>()
            val tts = mutableListOf<String>()
            val stt = mutableListOf<String>()

            for (item in arr) {
                val obj = item.jsonObject
                val name = obj["name"]?.jsonPrimitive?.contentOrNull
                    ?.removePrefix("models/")?.trim().orEmpty()
                if (name.isBlank()) continue
                val methods = obj["supportedGenerationMethods"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                if (methods.isNotEmpty() && "generateContent" !in methods) continue

                val lower = name.lowercase()
                when {
                    lower.contains("tts") -> tts.add(name)
                    lower.contains("embedding") || lower.contains("imagen") || lower.contains("veo") -> Unit
                    else -> {
                        chat.add(name)
                        if (lower.contains("gemini-2") || lower.contains("flash")) {
                            stt.add(name)
                        }
                    }
                }
            }
            val prioritizedChat = chat.distinct().sortedWith(
                compareByDescending<String> { it.startsWith("gemini-2.5") }
                    .thenByDescending { it.startsWith("gemini-2.0") }
                    .thenBy { it }
            )
            return AvailableModelsResult(
                chatModels = prioritizedChat,
                ttsModels = tts.distinct().sorted(),
                sttModels = stt.distinct().sorted()
            )
        }

        fun parseOpenAiModelsJson(
            rawJson: String,
            jsonParser: Json = Json { ignoreUnknownKeys = true }
        ): AvailableModelsResult {
            val root = jsonParser.parseToJsonElement(rawJson).jsonObject
            val arr = root["data"]?.jsonArray ?: return AvailableModelsResult(emptyList(), emptyList(), emptyList())
            val chat = mutableListOf<String>()
            val tts = mutableListOf<String>()
            val stt = mutableListOf<String>()

            for (item in arr) {
                val id = item.jsonObject["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (id.isBlank()) continue
                val lower = id.lowercase()
                when {
                    lower.contains("tts") || lower.contains("speech") -> tts.add(id)
                    lower.contains("whisper") || lower.contains("transcribe") -> stt.add(id)
                    lower.contains("embedding") || lower.contains("moderation") || lower.contains("dall-e") -> Unit
                    else -> chat.add(id)
                }
            }
            return AvailableModelsResult(
                chatModels = chat.distinct().sorted(),
                ttsModels = tts.distinct().sorted(),
                sttModels = stt.distinct().sorted()
            )
        }
    }
}

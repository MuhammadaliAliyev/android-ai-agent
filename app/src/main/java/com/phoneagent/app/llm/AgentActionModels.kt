package com.phoneagent.app.llm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class AgentStepDecision(
    val thought: String = "",
    val action: String = "wait",
    val params: JsonObject = JsonObject(emptyMap()),
    @SerialName("requires_confirmation") val requiresConfirmation: Boolean = false,
    @SerialName("is_done") val isDone: Boolean = false,
    val message: String? = null
) {
    fun intParam(key: String): Int? = params[key]?.jsonPrimitive?.intOrNull
    fun stringParam(key: String): String? = params[key]?.jsonPrimitive?.content
    fun booleanParam(key: String): Boolean? =
        params[key]?.jsonPrimitive?.booleanOrNull
            ?: params[key]?.jsonPrimitive?.content?.lowercase()?.toBooleanStrictOrNull()
}

object StrictActionParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(rawOutput: String): Result<AgentStepDecision> {
        return runCatching {
            val cleaned = rawOutput
                .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
                .replace("```", "")
                .trim()
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            require(start >= 0 && end > start) { "No JSON object found in LLM output" }
            val jsonSlice = cleaned.substring(start, end + 1)
            json.decodeFromString<AgentStepDecision>(jsonSlice)
        }
    }
}

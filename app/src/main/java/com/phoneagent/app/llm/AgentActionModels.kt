package com.phoneagent.app.llm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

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
    fun longParam(key: String): Long? = params[key]?.jsonPrimitive?.longOrNull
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
            val cleaned = stripCodeFences(rawOutput)
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            require(start >= 0 && end > start) { "No JSON object found in LLM output" }
            val jsonSlice = cleaned.substring(start, end + 1)
            json.decodeFromString<AgentStepDecision>(jsonSlice)
        }
    }

    /**
     * Parses a strict JSON action decision if present, or gracefully falls back to a normal
     * conversational chat reply when the LLM answers in plain natural language.
     */
    fun parseOrChatFallback(rawOutput: String): Result<AgentStepDecision> {
        val strict = parse(rawOutput)
        if (strict.isSuccess) return strict

        val cleaned = stripCodeFences(rawOutput)
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Empty LLM response"))
        }

        // If the output looks like truncated/malformed JSON rather than conversational prose, fail so caller can retry
        val looksLikeBrokenJson = cleaned.startsWith("{") &&
            (cleaned.contains("\"action\"") || cleaned.contains("\"thought\"") || cleaned.contains("\"params\""))
        if (looksLikeBrokenJson) {
            return strict
        }

        return Result.success(
            AgentStepDecision(
                thought = "Conversational reply",
                action = "done",
                params = JsonObject(emptyMap()),
                requiresConfirmation = false,
                isDone = true,
                message = cleaned
            )
        )
    }

    private fun stripCodeFences(raw: String): String =
        raw.replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()
}

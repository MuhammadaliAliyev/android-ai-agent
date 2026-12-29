package com.phoneagent.app.llm

interface LlmProvider {
    val name: String
    suspend fun generateNextAction(
        systemPrompt: String,
        userPrompt: String,
        imageBase64Jpeg: String? = null
    ): Result<String>
}

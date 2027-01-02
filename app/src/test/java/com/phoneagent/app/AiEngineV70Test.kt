package com.phoneagent.app

import com.phoneagent.app.llm.CloudApiProvider
import com.phoneagent.app.llm.LocalModelCatalog
import com.phoneagent.app.llm.RamFit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEngineV70Test {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `Gemini agent body includes strict responseSchema and optional image`() {
        val raw = CloudApiProvider.buildGeminiAgentBodyJson(
            systemPrompt = "sys",
            userPrompt = "open telegram",
            temperature = 0.1f,
            imageBase64Jpeg = "BASE64IMG",
            includeResponseSchema = true
        )
        val root = json.parseToJsonElement(raw).jsonObject
        val genCfg = root["generationConfig"]!!.jsonObject
        assertEquals("application/json", genCfg["responseMimeType"]!!.jsonPrimitive.content)

        val schema = genCfg["responseSchema"]!!.jsonObject
        assertEquals("OBJECT", schema["type"]!!.jsonPrimitive.content)
        val props = schema["properties"]!!.jsonObject
        assertNotNull(props["thought"])
        assertNotNull(props["action"])
        assertNotNull(props["params"])
        assertNotNull(props["requires_confirmation"])
        assertNotNull(props["is_done"])
        assertNotNull(props["message"])

        val parts = root["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals(2, parts.size)
        assertEquals("BASE64IMG", parts[1].jsonObject["inlineData"]!!.jsonObject["data"]!!.jsonPrimitive.content)
    }

    @Test
    fun `Gemini agent body omits responseSchema on fallback`() {
        val raw = CloudApiProvider.buildGeminiAgentBodyJson(
            systemPrompt = "sys",
            userPrompt = "hi",
            temperature = 0.2f,
            includeResponseSchema = false
        )
        val root = json.parseToJsonElement(raw).jsonObject
        assertNull(root["generationConfig"]!!.jsonObject["responseSchema"])
    }

    @Test
    fun `Gemini stream body supports multimodal image attachment`() {
        val withImg = CloudApiProvider.buildGeminiStreamBodyJson(
            systemPrompt = "sys",
            userPrompt = "describe this",
            temperature = 0.2f,
            enableWebSearch = false,
            imageBase64Jpeg = "IMGDATA"
        )
        val partsWithImg = json.parseToJsonElement(withImg).jsonObject["contents"]!!
            .jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals(2, partsWithImg.size)
        assertEquals("IMGDATA", partsWithImg[1].jsonObject["inlineData"]!!.jsonObject["data"]!!.jsonPrimitive.content)

        val textOnly = CloudApiProvider.buildGeminiStreamBodyJson(
            systemPrompt = "sys",
            userPrompt = "salom",
            temperature = 0.2f,
            enableWebSearch = true
        )
        val partsTextOnly = json.parseToJsonElement(textOnly).jsonObject["contents"]!!
            .jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals(1, partsTextOnly.size)
        assertTrue(textOnly.contains("google_search"))
    }

    @Test
    fun `LocalModelCatalog includes Qwen 2_5 3B high-accuracy model for 8GB RAM`() {
        val model = LocalModelCatalog.models.firstOrNull { it.id == "qwen25-3b-it" }
        assertNotNull(model)
        assertFalse(model!!.requiresManualUrl)
        assertEquals(RamFit.OK, LocalModelCatalog.evaluateRamFit(8192L, model.minRamMb))
        assertEquals(RamFit.LOW, LocalModelCatalog.evaluateRamFit(4096L, model.minRamMb))
    }
}

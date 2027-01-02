package com.phoneagent.app

import com.phoneagent.app.agent.AgentPromptBuilder
import com.phoneagent.app.agent.DeviceActionExecutor
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AssistantTone
import com.phoneagent.app.data.UserMemoryFact
import com.phoneagent.app.llm.AgentStepDecision
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureModulesV65Test {

    @Test
    fun `AgentPromptBuilder includes memory, tone, persona, and vision block when enabled`() {
        val mem = AgentPromptBuilder.buildMemoryContextBlock(
            listOf(UserMemoryFact(1L, "Ismim Ali", "profile"))
        )
        assertTrue(mem.contains("Ismim Ali"))
        val tone = AgentPromptBuilder.buildToneContextBlock(
            AgentSettings(language = "uz", assistantTone = AssistantTone.CONCISE),
            "Senior Kotlin muhandis"
        )
        assertTrue(tone.contains("Senior Kotlin muhandis"))
        val prompt = AgentPromptBuilder.buildSystemPrompt(
            langCode = "uz",
            accessibilityAvailable = true,
            hasVisionImage = true,
            memoryNote = mem,
            toneNote = tone
        )
        assertTrue(prompt.contains("VISION (SET-OF-MARK)"))
        assertTrue(prompt.contains("Ismim Ali"))
        assertTrue(prompt.contains("Uzbek"))
    }

    @Test
    fun `AgentPromptBuilder classifies conversational vs device prompts and exit phrases`() {
        assertTrue(AgentPromptBuilder.isPureConversationalPrompt("Salom, qandaysan?"))
        assertFalse(AgentPromptBuilder.isPureConversationalPrompt("Telegramni ochib xabar yubor"))
        assertTrue(AgentPromptBuilder.isLiveExitPhrase("  To'xta "))
        assertFalse(AgentPromptBuilder.isLiveExitPhrase("davom et"))
        assertTrue(AgentPromptBuilder.requiresAccessibilityService("tap"))
        assertFalse(AgentPromptBuilder.requiresAccessibilityService("open_app"))
    }

    @Test
    fun `DeviceActionExecutor dispatches system actions without AccessibilityService`() = runTest {
        val sys = mockk<SystemActionHandler>(relaxed = true)
        every { sys.openApp("Telegram") } returns true
        every { sys.toggleFlashlight(true) } returns true

        val openDecision = AgentStepDecision(
            thought = "open telegram",
            action = "open_app",
            params = buildJsonObject { put("app", JsonPrimitive("Telegram")) }
        )
        val flashDecision = AgentStepDecision(
            thought = "torch on",
            action = "flashlight",
            params = buildJsonObject { put("enable", JsonPrimitive(true)) }
        )
        val tapWithoutService = AgentStepDecision(
            thought = "tap",
            action = "tap",
            params = buildJsonObject { put("node_id", JsonPrimitive(3)) }
        )

        assertTrue(DeviceActionExecutor.execute(null, sys, openDecision))
        assertTrue(DeviceActionExecutor.execute(null, sys, flashDecision))
        assertFalse(DeviceActionExecutor.execute(null, sys, tapWithoutService))
        verify(exactly = 1) { sys.openApp("Telegram") }
        verify(exactly = 1) { sys.toggleFlashlight(true) }
    }
}

package com.phoneagent.app

import com.phoneagent.app.llm.StrictActionParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictActionParserTest {

    @Test
    fun parseValidPlainJson() {
        val raw = """
            {"thought":"Tap send button","action":"tap","params":{"node_id":12},"requires_confirmation":true,"is_done":false}
        """.trimIndent()

        val result = StrictActionParser.parse(raw)
        assertTrue(result.isSuccess)
        val decision = result.getOrThrow()
        assertEquals("tap", decision.action)
        assertEquals(12, decision.intParam("node_id"))
        assertTrue(decision.requiresConfirmation)
        assertFalse(decision.isDone)
    }

    @Test
    fun parseJsonWrappedInMarkdownFences() {
        val raw = """
            Here is the next step:
            ```json
            {"thought":"Open Telegram","action":"open_app","params":{"app":"Telegram"},"requires_confirmation":false,"is_done":false}
            ```
        """.trimIndent()

        val result = StrictActionParser.parse(raw)
        assertTrue(result.isSuccess)
        val decision = result.getOrThrow()
        assertEquals("open_app", decision.action)
        assertEquals("Telegram", decision.stringParam("app"))
    }

    @Test
    fun parseMalformedOutputReturnsFailure() {
        val raw = "Sorry, I cannot help with that request."
        val result = StrictActionParser.parse(raw)
        assertTrue(result.isFailure)
    }
}

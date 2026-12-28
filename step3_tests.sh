#!/bin/bash
set -e

echo "🧪 PhoneAgent 3-bosqich (Avtomatik Unit testlar) yaratilmoqda..."

mkdir -p app/src/test/java/com/phoneagent/app

# 1. StrictActionParserTest.kt (JSON parser & markdown fence handling)
cat << 'EOF' > app/src/test/java/com/phoneagent/app/StrictActionParserTest.kt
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
EOF

# 2. SafetyGuardrailTest.kt (Sensitive action detection & user approval flow)
cat << 'EOF' > app/src/test/java/com/phoneagent/app/SafetyGuardrailTest.kt
package com.phoneagent.app

import com.phoneagent.app.safety.SafetyGuardrail
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyGuardrailTest {

    private val guardrail = SafetyGuardrail()

    @Test
    fun detectsSensitiveKeywordsInEnglishAndUzbek() {
        assertTrue(guardrail.isSensitiveAction("User wants to transfer money", null, false))
        assertTrue(guardrail.isSensitiveAction("Xabarni o'chirish kerak", null, false))
        assertTrue(guardrail.isSensitiveAction("Har qanday amal", "To'lash tugmasi", false))
        assertTrue(guardrail.isSensitiveAction("Normal click", null, true))
        assertFalse(guardrail.isSensitiveAction("Open settings menu", "Settings", false))
    }

    @Test
    fun approvalFlowResolvesCorrectly() = runBlocking {
        val approvalJob = async {
            guardrail.requestUserApproval("Delete photo")
        }
        delay(50)
        guardrail.resolve(true)
        assertTrue(approvalJob.await())

        val cancelJob = async {
            guardrail.requestUserApproval("Send payment")
        }
        delay(50)
        guardrail.resolve(false)
        assertFalse(cancelJob.await())
    }
}
EOF

echo "✅ Test fayllari tayyor!"
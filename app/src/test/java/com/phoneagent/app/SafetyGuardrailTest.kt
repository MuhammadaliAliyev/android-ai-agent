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
    fun detectsProtectedBankingAndPaymentApps() {
        assertTrue(guardrail.isProtectedPackage("uz.dida.payme"))
        assertTrue(guardrail.isProtectedPackage("air.com.ssdsoftwaresolutions.clickuz"))
        assertTrue(guardrail.isProtectedPackage("uz.uzum.bank"))
        assertFalse(guardrail.isProtectedPackage("org.telegram.messenger"))
        assertFalse(guardrail.isProtectedPackage("com.android.settings"))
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

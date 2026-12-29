package com.phoneagent.app

import com.phoneagent.app.safety.SensitiveDataRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveDataRedactorTest {

    @Test
    fun masksPasswordFieldsCompletely() {
        val redacted = SensitiveDataRedactor.redact("MySecret123!", isPasswordField = true, enabled = true)
        assertEquals("[PASSWORD]", redacted)
    }

    @Test
    fun masksSixteenDigitPaymentCardNumbers() {
        val uzcard = SensitiveDataRedactor.redact("Karta: 8600 1234 5678 9012", enabled = true)!!
        assertTrue(uzcard.contains("[CARD_REDACTED]"))
        assertFalse(uzcard.contains("8600"))

        val humo = SensitiveDataRedactor.redact("9860123456789012", enabled = true)!!
        assertEquals("[CARD_REDACTED]", humo)
    }

    @Test
    fun masksOtpCodesInUzbekAndEnglishWhileKeepingPhoneNumbers() {
        val uzSms = SensitiveDataRedactor.redact("Tasdiqlash kodi: 482910. Hech kimga bermang", enabled = true)!!
        assertTrue(uzSms.contains("[OTP_REDACTED]"))
        assertFalse(uzSms.contains("482910"))

        val reverseSms = SensitiveDataRedactor.redact("739104 — tasdiqlash kodi", enabled = true)!!
        assertTrue(reverseSms.contains("[OTP_REDACTED]"))
        assertFalse(reverseSms.contains("739104"))

        val enOtp = SensitiveDataRedactor.redact("Your verification code is 994218", enabled = true)!!
        assertTrue(enOtp.contains("[OTP_REDACTED]"))
        assertFalse(enOtp.contains("994218"))

        val phone = SensitiveDataRedactor.redact("Aloqa: +998 90 123 45 67", enabled = true)!!
        assertEquals("Aloqa: +998 90 123 45 67", phone)
    }

    @Test
    fun returnsOriginalTextWhenRedactionDisabled() {
        val raw = "Karta: 8600 1234 5678 9012"
        assertEquals(raw, SensitiveDataRedactor.redact(raw, isPasswordField = true, enabled = false))
    }
}

package com.phoneagent.app.safety

/**
 * Redacts sensitive personal/financial data (passwords, payment card numbers, OTP/SMS codes, CVV)
 * from observed UI text before anything is sent to Cloud LLM providers.
 */
object SensitiveDataRedactor {

    // 16-digit payment cards (Uzcard 8600, Humo 9860, Visa 4xxx, Mastercard 5xxx, etc.) with optional spaces/dashes
    private val cardNumberRegex = Regex("""\b(?:\d[ -]?){15,19}\b""")

    // Keywords indicating an adjacent 4-8 digit number is an OTP, PIN, CVV, or verification code
    private val otpContextRegex = Regex(
        """(?i)(otp|kod|code|tasdiqlash|verification|pin|cvv|cvc|parol|password|secret|sms|passcode)([^\d\n]{0,20})(\d{4,8})\b"""
    )

    // Reverse pattern: "482910 — tasdiqlash kodi" or "123456 is your code"
    private val otpReverseRegex = Regex(
        """(?i)\b(\d{4,8})([^\d\n]{0,24})(otp|kod|kodi|code|tasdiqlash|verification|pin|parol|passcode)\b"""
    )

    fun redact(text: String?, isPasswordField: Boolean = false, enabled: Boolean = true): String? {
        if (text == null) return null
        if (!enabled) return text
        if (isPasswordField) return "[PASSWORD]"

        var sanitized = text

        sanitized = cardNumberRegex.replace(sanitized) { match ->
            val digitsOnly = match.value.filter { it.isDigit() }
            // Avoid redacting standard phone numbers like +998 90 123 45 67 (12 digits)
            if (digitsOnly.length in 16..19) "[CARD_REDACTED]" else match.value
        }

        sanitized = otpContextRegex.replace(sanitized) { match ->
            "${match.groupValues[1]}${match.groupValues[2]}[OTP_REDACTED]"
        }

        sanitized = otpReverseRegex.replace(sanitized) { match ->
            "[OTP_REDACTED]${match.groupValues[2]}${match.groupValues[3]}"
        }

        return sanitized
    }
}

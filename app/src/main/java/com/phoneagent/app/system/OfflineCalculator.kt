package com.phoneagent.app.system

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/**
 * Pure 0-ms, 0-token offline arithmetic, percentage, and unit conversion evaluator (v5.3).
 * Uses a safe recursive-descent parser with zero dynamic evaluation or reflection.
 */
object OfflineCalculator {

    private val PERCENT_UZ_REGEX = Regex(
        """^\s*([0-9][0-9\s.,]*)\s*ning\s+([0-9][0-9.,]*)\s*(?:%|foiz(?:i|ini)?)\s*(?:qancha|necha)?\s*[?!=]?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val PERCENT_EN_REGEX = Regex(
        """^\s*(?:what\s+is\s+)?([0-9][0-9.,]*)\s*%\s*of\s+([0-9][0-9\s.,]*)\s*[?!=]?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val UNIT_CONV_REGEX = Regex(
        """^\s*(?:convert\s+)?(-?[0-9][0-9\s.,]*)\s*(°?[a-zA-Z']+)\s+(?:necha|to|in|->|=)\s+(°?[a-zA-Z']+)\s*[?!=]?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val PURE_MATH_PREFIX_REGEX = Regex(
        """^\s*(?:hisobla|calculate|calc)\s*[:\-]?\s*""",
        RegexOption.IGNORE_CASE
    )
    private val VALID_MATH_CHARS_REGEX = Regex("""^[0-9\s.,+\-*/×÷^()]+$""")
    private val HAS_OPERATOR_REGEX = Regex("""[+\-*/×÷^]""")

    fun tryEvaluate(rawInput: String, isUz: Boolean): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) return null

        // 1. Percentage phrases (UZ & EN)
        PERCENT_UZ_REGEX.matchEntire(trimmed)?.let { m ->
            val base = parseLocalizedNumber(m.groupValues[1]) ?: return null
            val pct = parseLocalizedNumber(m.groupValues[2]) ?: return null
            val res = base * pct / 100.0
            return "🧮 **${formatNumber(base)}** ning **${formatNumber(pct)}%** = **${formatNumber(res)}**"
        }
        PERCENT_EN_REGEX.matchEntire(trimmed)?.let { m ->
            val pct = parseLocalizedNumber(m.groupValues[1]) ?: return null
            val base = parseLocalizedNumber(m.groupValues[2]) ?: return null
            val res = base * pct / 100.0
            return "🧮 **${formatNumber(pct)}%** of **${formatNumber(base)}** = **${formatNumber(res)}**"
        }

        // 2. Unit conversions
        UNIT_CONV_REGEX.matchEntire(trimmed)?.let { m ->
            val value = parseLocalizedNumber(m.groupValues[1]) ?: return null
            val fromRaw = m.groupValues[2]
            val toRaw = m.groupValues[3]
            val converted = convertUnit(value, fromRaw, toRaw) ?: return null
            val (result, fromLabel, toLabel) = converted
            return "🧮 **${formatNumber(value)} $fromLabel** = **${formatNumber(result)} $toLabel**"
        }

        // 3. Pure arithmetic expression
        val stripped = PURE_MATH_PREFIX_REGEX.replace(trimmed, "")
            .trimEnd('?', '=', ' ')
            .trim()
        if (stripped.isEmpty() || !HAS_OPERATOR_REGEX.containsMatchIn(stripped)) return null
        if (!VALID_MATH_CHARS_REGEX.matches(stripped)) return null
        // Avoid interpreting phone numbers or dates like 2026-12-31 or +998-90-123-45-67 as math
        if (Regex("""^\+?\d{3,4}-\d{2}-\d{2}""").containsMatchIn(stripped)) return null

        val normalized = normalizeMathExpression(stripped) ?: return null
        val value = runCatching { MathParser(normalized).parse() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) {
            return if (isUz) "🧮 Nolga bo'lish mumkin emas." else "🧮 Cannot divide by zero."
        }
        return "🧮 `$stripped` = **${formatNumber(value)}**"
    }

    private fun normalizeMathExpression(expr: String): String? {
        // Collapse thousand-separator spaces between digits (e.g., "125 000 * 2" -> "125000 * 2")
        val noThousandSpaces = expr.replace(Regex("""(?<=\d)\s+(?=\d{3}(?:\D|$))"""), "")
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(" ", "")
        // Must have at least one digit and one binary operator (not just "-5")
        if (!noThousandSpaces.any { it.isDigit() }) return null
        if (noThousandSpaces.matches(Regex("""^[+-]?\d+(\.\d+)?$"""))) return null
        return noThousandSpaces
    }

    private fun parseLocalizedNumber(raw: String): Double? {
        val cleaned = raw.trim().replace(" ", "").replace(",", ".")
        return cleaned.toDoubleOrNull()
    }

    private fun formatNumber(value: Double): String {
        val safe = if (abs(value) < 1e-12) 0.0 else value
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ' '
            decimalSeparator = '.'
        }
        val df = if (abs(safe - safe.toLong().toDouble()) < 1e-9 && abs(safe) < 1e15) {
            DecimalFormat("#,##0", symbols)
        } else {
            DecimalFormat("#,##0.####", symbols)
        }
        return df.format(safe)
    }

    private data class UnitDef(val category: String, val label: String, val toBaseFactor: Double)

    private fun resolveLinearUnit(raw: String): UnitDef? {
        return when (raw.lowercase().trim()) {
            "km", "kilometr", "kilometers" -> UnitDef("len", "km", 1000.0)
            "m", "metr", "meter", "meters" -> UnitDef("len", "m", 1.0)
            "cm", "sm", "santimetr" -> UnitDef("len", "cm", 0.01)
            "mm", "millimetr" -> UnitDef("len", "mm", 0.001)
            "mi", "mil", "mile", "miles", "milya" -> UnitDef("len", "mi", 1609.344)
            "ft", "fut", "feet", "foot" -> UnitDef("len", "ft", 0.3048)
            "in", "inch", "inches", "dyuym" -> UnitDef("len", "in", 0.0254)
            "kg", "kilogram", "kilogramm" -> UnitDef("mass", "kg", 1000.0)
            "g", "gr", "gram", "gramm" -> UnitDef("mass", "g", 1.0)
            "lb", "lbs", "funt", "pound", "pounds" -> UnitDef("mass", "lb", 453.59237)
            "oz", "unsiya" -> UnitDef("mass", "oz", 28.349523125)
            "tb", "terabayt" -> UnitDef("data", "TB", 1024.0 * 1024.0 * 1024.0)
            "gb", "gigabayt" -> UnitDef("data", "GB", 1024.0 * 1024.0)
            "mb", "megabayt" -> UnitDef("data", "MB", 1024.0)
            "kb", "kilobayt" -> UnitDef("data", "KB", 1.0)
            else -> null
        }
    }

    private fun resolveTempUnit(raw: String): String? = when (raw.lowercase().trim().removePrefix("°")) {
        "c", "celsius", "selsiy" -> "C"
        "f", "fahrenheit", "farengeyt" -> "F"
        "k", "kelvin" -> "K"
        else -> null
    }

    private fun convertUnit(value: Double, fromRaw: String, toRaw: String): Triple<Double, String, String>? {
        val fromTemp = resolveTempUnit(fromRaw)
        val toTemp = resolveTempUnit(toRaw)
        if (fromTemp != null && toTemp != null) {
            val celsius = when (fromTemp) {
                "C" -> value
                "F" -> (value - 32.0) * 5.0 / 9.0
                "K" -> value - 273.15
                else -> return null
            }
            val out = when (toTemp) {
                "C" -> celsius
                "F" -> celsius * 9.0 / 5.0 + 32.0
                "K" -> celsius + 273.15
                else -> return null
            }
            return Triple(out, "°$fromTemp", "°$toTemp")
        }

        val fromUnit = resolveLinearUnit(fromRaw) ?: return null
        val toUnit = resolveLinearUnit(toRaw) ?: return null
        if (fromUnit.category != toUnit.category) return null
        val res = value * fromUnit.toBaseFactor / toUnit.toBaseFactor
        return Triple(res, fromUnit.label, toUnit.label)
    }

    private class MathParser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val result = parseExpr()
            if (pos != s.length) error("Unexpected character at $pos")
            return result
        }

        private fun parseExpr(): Double {
            var left = parseTerm()
            while (pos < s.length) {
                left = when (s[pos]) {
                    '+' -> { pos++; left + parseTerm() }
                    '-' -> { pos++; left - parseTerm() }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (pos < s.length) {
                left = when (s[pos]) {
                    '*' -> { pos++; left * parsePower() }
                    '/' -> {
                        pos++
                        val denom = parsePower()
                        if (denom == 0.0) Double.NaN else left / denom
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            if (pos < s.length && s[pos] == '^') {
                pos++
                val exp = parsePower()
                return base.pow(exp)
            }
            return base
        }

        private fun parseUnary(): Double {
            if (pos < s.length && s[pos] == '+') { pos++; return parseUnary() }
            if (pos < s.length && s[pos] == '-') { pos++; return -parseUnary() }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = parseExpr()
                if (pos >= s.length || s[pos] != ')') error("Missing closing parenthesis")
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) error("Expected number at $pos")
            return s.substring(start, pos).toDouble()
        }
    }
}

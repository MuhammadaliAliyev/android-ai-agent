package com.phoneagent.app.system

import com.phoneagent.app.control.SystemActionHandler

sealed class InstantCommand {
    data class Flashlight(val enable: Boolean) : InstantCommand()
    data class OpenSettings(val panel: String) : InstantCommand()
    data class Volume(val raise: Boolean) : InstantCommand()
    data class OpenApp(val appQuery: String) : InstantCommand()
    data class SetTimer(val seconds: Int, val label: String) : InstantCommand()
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : InstantCommand()
    data class InstantReply(val answer: String, val actionName: String) : InstantCommand()
}

data class InstantExecutionOutcome(
    val succeeded: Boolean,
    val message: String,
    val actionName: String
)

/**
 * Deterministic 0-ms, 0-token Local Fast-Path Intent Router (v5.3).
 * Executes unambiguous single-step Uzbek & English device commands and offline calculations
 * instantaneously without calling the LLM, while passing complex/multi-step prompts to the LLM.
 */
object InstantCommandRouter {

    private val MULTI_STEP_GUARD_TOKENS = listOf(
        " va ", " keyin ", " so'ng ", " hamda ",
        " and ", " then ", " after ",
        " yoz", " yubor", " jo'nat", " qidir", " top", " o'qi", " xabar", " clipboard",
        " send ", " search ", " message ", " write ", " type ", " read "
    )

    private val TIMER_REGEX = Regex(
        """(?:(\d+)\s*(soat|hour|hours|hr|h))?\s*(?:(\d+)\s*(daqiqa|minut|min|minute|minutes|m))?\s*(?:(\d+)\s*(soniya|sekund|sec|second|seconds|s))?""",
        RegexOption.IGNORE_CASE
    )
    private val ALARM_TIME_REGEX = Regex("""\b([01]?\d|2[0-3])[:.]([0-5]\d)\b""")
    private val OPEN_APP_UZ_REGEX = Regex(
        """^([a-zA-Z0-9\s'’\-]{2,28}?)(?:ni)?\s+och(?:ing|ib\s+ber)?[.!]?$""",
        RegexOption.IGNORE_CASE
    )
    private val OPEN_APP_EN_REGEX = Regex(
        """^(?:open|launch)\s+([a-zA-Z0-9\s\-]{2,28})[.!]?$""",
        RegexOption.IGNORE_CASE
    )

    fun match(rawInput: String, isUz: Boolean): InstantCommand? {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return null

        // 1. Offline Calculator / Percentage / Unit Converter
        OfflineCalculator.tryEvaluate(clean, isUz)?.let { answer ->
            return InstantCommand.InstantReply(answer = answer, actionName = "offline_calc")
        }

        // 2. Device command fast-path (strictly short, single-step prompts only)
        if (clean.length > 64) return null
        val lower = clean.lowercase()
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('`', '\'')
            .trimEnd('.', '!', '?')
            .trim()
        val padded = " $lower "
        if (MULTI_STEP_GUARD_TOKENS.any { padded.contains(it) }) return null

        // Flashlight ON / OFF
        val mentionsFlashlight = lower.contains("chiroq") || lower.contains("fonar") ||
            lower.contains("flashlight") || lower.contains("torch")
        if (mentionsFlashlight) {
            if (lower.contains("o'chir") || lower.contains("ochir") || lower.contains("off") || lower.contains("disable")) {
                return InstantCommand.Flashlight(enable = false)
            }
            if (lower.contains("yoq") || lower.contains("on") || lower.contains("enable")) {
                return InstantCommand.Flashlight(enable = true)
            }
        }

        // Volume UP / DOWN
        val mentionsVolume = lower.contains("ovoz") || lower.contains("volume") || lower.contains("tovush")
        if (mentionsVolume && !lower.contains("sozlama") && !lower.contains("setting")) {
            if (lower.contains("ko'tar") || lower.contains("kotar") || lower.contains("baland") ||
                lower.contains("oshir") || lower.contains("up") || lower.contains("louder")
            ) {
                return InstantCommand.Volume(raise = true)
            }
            if (lower.contains("pasayt") || lower.contains("kamayt") || lower.contains("past") ||
                lower.contains("down") || lower.contains("lower") || lower.contains("quieter")
            ) {
                return InstantCommand.Volume(raise = false)
            }
        }

        // Settings panels
        val mentionsSettings = lower.contains("sozlama") || lower.contains("setting")
        if (mentionsSettings || lower == "wi-fi och" || lower == "wifi och" || lower == "bluetooth och") {
            val panel = when {
                lower.contains("wi-fi") || lower.contains("wifi") -> "WIFI"
                lower.contains("bluetooth") || lower.contains("blyutuz") -> "BLUETOOTH"
                lower.contains("ekran") || lower.contains("display") || lower.contains("yorug") || lower.contains("brightness") -> "DISPLAY"
                lower.contains("ovoz") || lower.contains("sound") || lower.contains("audio") -> "SOUND"
                lower.contains("joylashuv") || lower.contains("location") || lower.contains("gps") -> "LOCATION"
                lower.contains("batareya") || lower.contains("battery") -> "BATTERY"
                else -> "SETTINGS"
            }
            if (lower.contains("och") || lower.contains("open") || lower.contains("kir")) {
                return InstantCommand.OpenSettings(panel)
            }
        }

        // Timer ("5 daqiqaga taymer qo'y", "set timer for 10 minutes")
        if (lower.contains("taymer") || lower.contains("timer")) {
            var totalSec = 0
            TIMER_REGEX.findAll(lower).forEach { m ->
                val h = m.groupValues[1].toIntOrNull() ?: 0
                val min = m.groupValues[3].toIntOrNull() ?: 0
                val sec = m.groupValues[5].toIntOrNull() ?: 0
                totalSec += h * 3600 + min * 60 + sec
            }
            if (totalSec in 1..86_400) {
                return InstantCommand.SetTimer(
                    seconds = totalSec,
                    label = if (isUz) "PhoneAgent taymer" else "PhoneAgent Timer"
                )
            }
        }

        // Alarm ("7:30 ga budilnik qo'y", "set alarm for 06:45")
        if (lower.contains("budilnik") || lower.contains("uyg'otkich") || lower.contains("alarm")) {
            ALARM_TIME_REGEX.find(lower)?.let { m ->
                val hour = m.groupValues[1].toIntOrNull()
                val minute = m.groupValues[2].toIntOrNull()
                if (hour != null && minute != null) {
                    return InstantCommand.SetAlarm(
                        hour = hour,
                        minute = minute,
                        label = if (isUz) "PhoneAgent budilnik" else "PhoneAgent Alarm"
                    )
                }
            }
        }

        // Simple single-app open ("Telegramni och", "Open YouTube")
        if (lower.length <= 36) {
            val appCandidate = OPEN_APP_UZ_REGEX.matchEntire(lower)?.groupValues?.get(1)?.trim()
                ?: OPEN_APP_EN_REGEX.matchEntire(lower)?.groupValues?.get(1)?.trim()
            if (!appCandidate.isNullOrBlank()) {
                val blockedWords = setOf("sayt", "link", "havola", "fayl", "rasm", "eshik", "url", "website", "file", "photo")
                if (appCandidate.split(" ").size <= 2 && appCandidate !in blockedWords && !appCandidate.contains("http")) {
                    return InstantCommand.OpenApp(appCandidate)
                }
            }
        }

        return null
    }

    fun execute(
        command: InstantCommand,
        systemActions: SystemActionHandler,
        isUz: Boolean
    ): InstantExecutionOutcome {
        return when (command) {
            is InstantCommand.InstantReply -> InstantExecutionOutcome(
                succeeded = true,
                message = command.answer,
                actionName = command.actionName
            )
            is InstantCommand.Flashlight -> {
                val ok = systemActions.toggleFlashlight(command.enable)
                val msg = if (command.enable) {
                    if (isUz) "Chiroq yoqildi!" else "Flashlight turned on!"
                } else {
                    if (isUz) "Chiroq o'chirildi!" else "Flashlight turned off!"
                }
                InstantExecutionOutcome(ok, msg, "flashlight")
            }
            is InstantCommand.OpenSettings -> {
                val ok = systemActions.openSettingsPanel(command.panel)
                val msg = if (isUz) "${command.panel} sozlamalari ochildi." else "Opened ${command.panel} settings."
                InstantExecutionOutcome(ok, msg, "open_settings")
            }
            is InstantCommand.Volume -> {
                val ok = systemActions.adjustVolume(command.raise)
                val msg = if (command.raise) {
                    if (isUz) "Ovoz balandligi oshirildi." else "Volume increased."
                } else {
                    if (isUz) "Ovoz balandligi pasaytirildi." else "Volume decreased."
                }
                InstantExecutionOutcome(ok, msg, "volume")
            }
            is InstantCommand.SetTimer -> {
                val ok = systemActions.setTimer(command.seconds, command.label)
                val formatted = formatDuration(command.seconds, isUz)
                val msg = if (isUz) "⏱ $formatted taymer o'rnatildi." else "⏱ Timer set for $formatted."
                InstantExecutionOutcome(ok, msg, "set_timer")
            }
            is InstantCommand.SetAlarm -> {
                val ok = systemActions.setAlarm(command.hour, command.minute, command.label)
                val timeText = "%02d:%02d".format(command.hour, command.minute)
                val msg = if (isUz) "⏰ $timeText ga budilnik o'rnatildi." else "⏰ Alarm set for $timeText."
                InstantExecutionOutcome(ok, msg, "set_alarm")
            }
            is InstantCommand.OpenApp -> {
                val ok = systemActions.openApp(command.appQuery)
                val display = command.appQuery.replaceFirstChar { it.uppercase() }
                val msg = if (isUz) "$display ochildi." else "Opened $display."
                InstantExecutionOutcome(ok, msg, "open_app")
            }
        }
    }

    private fun formatDuration(totalSec: Int, isUz: Boolean): String {
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        val parts = mutableListOf<String>()
        if (h > 0) parts += if (isUz) "$h soat" else "${h}h"
        if (m > 0) parts += if (isUz) "$m daqiqa" else "${m}m"
        if (s > 0 || parts.isEmpty()) parts += if (isUz) "$s soniya" else "${s}s"
        return parts.joinToString(" ")
    }
}

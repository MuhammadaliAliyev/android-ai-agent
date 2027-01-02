package com.phoneagent.app.agent

import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.llm.AgentStepDecision
import com.phoneagent.app.system.NotificationStore
import kotlinx.coroutines.delay

/**
 * Stateless dispatcher for executing atomic device & system actions from an [AgentStepDecision],
 * extracted from [AgentOrchestrator] for single-responsibility modularity and unit testability (v6.5).
 */
object DeviceActionExecutor {

    suspend fun execute(
        service: AgentAccessibilityService?,
        systemActions: SystemActionHandler,
        d: AgentStepDecision
    ): Boolean {
        return when (d.action.lowercase()) {
            "tap" -> {
                val s = service ?: return false
                d.intParam("node_id")?.let { s.tapNode(it) } ?: false
            }
            "tap_coordinates" -> {
                val s = service ?: return false
                val rawX = d.intParam("x") ?: return false
                val rawY = d.intParam("y") ?: return false
                val isNormalized = d.booleanParam("normalized") == true
                val (sw, sh) = s.getScreenSize()
                val finalX = if (isNormalized && sw > 0) (rawX / 1000f) * sw else rawX.toFloat()
                val finalY = if (isNormalized && sh > 0) (rawY / 1000f) * sh else rawY.toFloat()
                s.tapCoordinates(finalX, finalY)
            }
            "long_press" -> {
                val s = service ?: return false
                d.intParam("node_id")?.let { s.longPressNode(it) } ?: false
            }
            "input_text" -> {
                val s = service ?: return false
                val id = d.intParam("node_id") ?: return false
                val text = d.stringParam("text") ?: return false
                s.inputText(id, text)
            }
            "clear_text" -> {
                val s = service ?: return false
                val id = d.intParam("node_id") ?: return false
                s.clearText(id)
            }
            "paste_text" -> {
                val s = service ?: return false
                val id = d.intParam("node_id") ?: return false
                s.pasteText(id, d.stringParam("text"))
            }
            "press_enter" -> {
                val s = service ?: return false
                s.pressEnter(d.intParam("node_id"))
            }
            "scroll" -> service?.scroll(d.stringParam("direction") ?: "DOWN") ?: false
            "swipe" -> {
                val s = service ?: return false
                val x1 = d.intParam("x1")?.toFloat() ?: return false
                val y1 = d.intParam("y1")?.toFloat() ?: return false
                val x2 = d.intParam("x2")?.toFloat() ?: return false
                val y2 = d.intParam("y2")?.toFloat() ?: return false
                val duration = (d.intParam("duration_ms") ?: 320).toLong()
                s.swipeCoordinates(x1, y1, x2, y2, duration)
            }
            "set_clipboard" -> {
                val s = service ?: return false
                val text = d.stringParam("text") ?: return false
                s.setClipboard(text)
            }
            "global_action" -> service?.executeGlobalAction(d.stringParam("name") ?: "BACK") ?: false
            "open_app" -> systemActions.openApp(d.stringParam("app") ?: d.stringParam("package") ?: "")
            "open_settings" -> systemActions.openSettingsPanel(d.stringParam("panel") ?: "SETTINGS")
            "flashlight" -> systemActions.toggleFlashlight(d.booleanParam("enable") ?: true)
            "volume" -> {
                val dir = (d.stringParam("direction") ?: "UP").uppercase()
                systemActions.adjustVolume(raise = dir != "DOWN")
            }
            "set_alarm" -> {
                val hour = d.intParam("hour") ?: return false
                val minute = d.intParam("minute") ?: 0
                val msg = d.stringParam("message") ?: "PhoneAgent"
                systemActions.setAlarm(hour, minute, msg)
            }
            "set_timer" -> {
                val seconds = d.intParam("seconds") ?: ((d.intParam("minutes") ?: return false) * 60)
                val msg = d.stringParam("message") ?: "PhoneAgent Timer"
                systemActions.setTimer(seconds, msg)
            }
            "add_calendar_event" -> {
                val title = d.stringParam("title") ?: return false
                systemActions.addCalendarEvent(
                    title = title,
                    description = d.stringParam("description") ?: "",
                    location = d.stringParam("location") ?: "",
                    beginTimeMs = d.longParam("begin_time_ms"),
                    minutesFromNow = d.intParam("minutes_from_now"),
                    durationMinutes = d.intParam("duration_minutes") ?: 60
                )
            }
            "open_url" -> systemActions.openUrl(d.stringParam("url") ?: "")
            "share_text" -> systemActions.shareText(
                text = d.stringParam("text") ?: "",
                subject = d.stringParam("subject") ?: ""
            )
            "get_clipboard", "search_contacts" -> true
            "dial" -> systemActions.dialNumber(d.stringParam("phone") ?: "")
            "open_sms" -> systemActions.openSms(
                d.stringParam("phone") ?: "",
                d.stringParam("body") ?: d.stringParam("text") ?: ""
            )
            "read_notifications" -> true
            "reply_notification" -> {
                val key = d.stringParam("key") ?: return false
                val text = d.stringParam("text") ?: d.stringParam("message") ?: return false
                NotificationStore.reply(key, text)
            }
            "wait" -> {
                val ms = (d.intParam("ms") ?: 1000).toLong().coerceIn(100L, 10_000L)
                if (service != null) service.waitMs(ms) else delay(ms)
                true
            }
            else -> false
        }
    }
}

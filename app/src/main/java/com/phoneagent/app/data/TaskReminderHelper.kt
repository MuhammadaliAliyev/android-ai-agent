package com.phoneagent.app.data

import java.util.Calendar
import java.util.TimeZone

enum class ReminderPreset { IN_1_HOUR, TONIGHT_20, TOMORROW_09 }

/**
 * Pure v6.2 helpers for Task Due-Time Reminders (no UI / no Android services).
 */
object TaskReminderHelper {

    fun computePresetDue(
        preset: ReminderPreset,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        when (preset) {
            ReminderPreset.IN_1_HOUR -> return nowMs + 60L * 60L * 1000L
            ReminderPreset.TONIGHT_20 -> {
                cal.set(Calendar.HOUR_OF_DAY, 20)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                // If 20:00 already passed (or too close), use tomorrow 20:00
                if (cal.timeInMillis <= nowMs + 60_000L) cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            ReminderPreset.TOMORROW_09 -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 9)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
        }
        return cal.timeInMillis
    }

    const val SNOOZE_MINUTES = 15

    /** Due time for the notification "Snooze" action: now + [minutes]. */
    fun computeSnoozeDue(nowMs: Long = System.currentTimeMillis(), minutes: Int = SNOOZE_MINUTES): Long =
        nowMs + minutes.coerceAtLeast(1) * 60_000L

    /**
     * Builds a due time from an explicit picker selection. [month] is 0-based (Calendar style).
     * Returns a time at least one minute in the future; past selections roll to the next day
     * at the same clock time.
     */
    fun computeCustomDue(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month, day, hour.coerceIn(0, 23), minute.coerceIn(0, 59), 0)
        }
        if (cal.timeInMillis <= nowMs + 60_000L) cal.add(Calendar.DAY_OF_YEAR, 1)
        return cal.timeInMillis
    }

    fun isOverdue(task: SmartTaskItem, nowMs: Long = System.currentTimeMillis()): Boolean =
        !task.isDone && task.dueAt > 0L && task.dueAt < nowMs

    fun delayUntil(dueAt: Long, nowMs: Long = System.currentTimeMillis()): Long =
        (dueAt - nowMs).coerceAtLeast(0L)

    /** Short label such as "Bugun 20:00", "Ertaga 09:00" or "5 Yanvar 14:30". */
    fun formatDueLabel(
        dueAt: Long,
        nowMs: Long = System.currentTimeMillis(),
        isUz: Boolean = true,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = dueAt }
        val time = "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        val target = ChatEnhancementsHelper.dayKey(dueAt, timeZone)
        val today = ChatEnhancementsHelper.dayKey(nowMs, timeZone)
        val tomorrow = ChatEnhancementsHelper.dayKey(nowMs + 24L * 60L * 60L * 1000L, timeZone)
        val day = when (target) {
            today -> if (isUz) "Bugun" else "Today"
            tomorrow -> if (isUz) "Ertaga" else "Tomorrow"
            else -> ChatEnhancementsHelper.formatDayDividerLabel(dueAt, nowMs, isUz, timeZone)
        }
        return "$day $time"
    }
}

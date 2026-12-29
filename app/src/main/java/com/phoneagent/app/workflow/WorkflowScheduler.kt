package com.phoneagent.app.workflow

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.phoneagent.app.data.SavedWorkflowEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkflowScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun syncSchedule(workflow: SavedWorkflowEntity) {
        if (workflow.id <= 0L) return
        if (!workflow.isEnabled || workflow.scheduleType == SavedWorkflowEntity.SCHEDULE_NONE) {
            cancelSchedule(workflow.id)
            return
        }

        val input = Data.Builder()
            .putLong(WorkflowWorker.KEY_WORKFLOW_ID, workflow.id)
            .build()

        val wm = WorkManager.getInstance(context)
        when (workflow.scheduleType) {
            SavedWorkflowEntity.SCHEDULE_DAILY -> {
                val delayMs = computeInitialDelayForDaily(
                    hour = workflow.scheduleHour,
                    minute = workflow.scheduleMinute
                )
                val req = OneTimeWorkRequestBuilder<WorkflowWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(input)
                    .addTag(WORK_TAG_ALL)
                    .addTag(uniqueWorkName(workflow.id))
                    .build()
                wm.enqueueUniqueWork(
                    uniqueWorkName(workflow.id),
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            }
            SavedWorkflowEntity.SCHEDULE_INTERVAL -> {
                val hours = workflow.intervalHours.coerceIn(1, 168).toLong()
                val req = PeriodicWorkRequestBuilder<WorkflowWorker>(hours, TimeUnit.HOURS)
                    .setInitialDelay(hours, TimeUnit.HOURS)
                    .setInputData(input)
                    .addTag(WORK_TAG_ALL)
                    .addTag(uniqueWorkName(workflow.id))
                    .build()
                wm.enqueueUniquePeriodicWork(
                    uniqueWorkName(workflow.id),
                    ExistingPeriodicWorkPolicy.UPDATE,
                    req
                )
            }
            else -> cancelSchedule(workflow.id)
        }
    }

    fun cancelSchedule(workflowId: Long) {
        if (workflowId <= 0L) return
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(workflowId))
    }

    companion object {
        const val WORK_TAG_ALL = "phoneagent_workflows"

        fun uniqueWorkName(workflowId: Long): String = "phoneagent_workflow_$workflowId"

        /**
         * Returns milliseconds until the next occurrence of [hour]:[minute] in local time.
         * If that time already passed today (or is within the next 15 seconds), schedules for tomorrow.
         */
        fun computeInitialDelayForDaily(
            hour: Int,
            minute: Int,
            nowMillis: Long = System.currentTimeMillis()
        ): Long {
            val safeHour = hour.coerceIn(0, 23)
            val safeMinute = minute.coerceIn(0, 59)
            val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val next = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, safeHour)
                set(Calendar.MINUTE, safeMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (next.timeInMillis <= now.timeInMillis + 15_000L) {
                next.add(Calendar.DAY_OF_YEAR, 1)
            }
            return (next.timeInMillis - now.timeInMillis).coerceAtLeast(15_000L)
        }
    }
}

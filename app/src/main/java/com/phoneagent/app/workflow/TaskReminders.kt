package com.phoneagent.app.workflow

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.phoneagent.app.MainActivity
import com.phoneagent.app.R
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.TaskReminderHelper
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TaskReminderEntryPoint {
    fun settingsRepository(): SettingsRepository
}

/** Schedules / cancels one-shot task reminders (battery friendly WorkManager, no exact alarms). */
object TaskReminderScheduler {
    const val CHANNEL_ID = "phoneagent_task_reminders"
    const val KEY_TASK_ID = "task_id"
    const val ACTION_MARK_DONE = "com.phoneagent.app.task.ACTION_MARK_DONE"
    const val ACTION_SNOOZE = "com.phoneagent.app.task.ACTION_SNOOZE"

    fun uniqueName(taskId: Long) = "phoneagent_task_reminder_$taskId"

    fun schedule(context: Context, taskId: Long, dueAt: Long) {
        runCatching {
            if (dueAt <= 0L) {
                cancel(context, taskId)
                return
            }
            val req = OneTimeWorkRequestBuilder<TaskReminderWorker>()
                .setInitialDelay(TaskReminderHelper.delayUntil(dueAt), TimeUnit.MILLISECONDS)
                .setInputData(Data.Builder().putLong(KEY_TASK_ID, taskId).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(uniqueName(taskId), ExistingWorkPolicy.REPLACE, req)
        }
    }

    fun cancel(context: Context, taskId: Long) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(taskId))
            NotificationManagerCompat.from(context).cancel(notificationId(taskId))
        }
    }

    fun notificationId(taskId: Long): Int = (9_000_000L + (taskId % 1_000_000L)).toInt()
}

class TaskReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(TaskReminderScheduler.KEY_TASK_ID, -1L)
        if (taskId <= 0L) return Result.failure()
        val repo = EntryPointAccessors.fromApplication(
            applicationContext,
            TaskReminderEntryPoint::class.java
        ).settingsRepository()
        val task = repo.smartTasks.value.firstOrNull { it.id == taskId } ?: return Result.success()
        if (task.isDone || task.dueAt <= 0L) return Result.success()

        val ctx = applicationContext
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return Result.success()

        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        TaskReminderScheduler.CHANNEL_ID,
                        "Task reminders / Vazifa eslatmalari",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val openIntent = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java), flags
            )
            val doneIntent = PendingIntent.getBroadcast(
                ctx,
                taskId.toInt(),
                Intent(ctx, TaskReminderReceiver::class.java).apply {
                    action = TaskReminderScheduler.ACTION_MARK_DONE
                    putExtra(TaskReminderScheduler.KEY_TASK_ID, taskId)
                },
                flags
            )
            val snoozeIntent = PendingIntent.getBroadcast(
                ctx,
                taskId.toInt(),
                Intent(ctx, TaskReminderReceiver::class.java).apply {
                    action = TaskReminderScheduler.ACTION_SNOOZE
                    putExtra(TaskReminderScheduler.KEY_TASK_ID, taskId)
                },
                flags
            )
            val notification = NotificationCompat.Builder(ctx, TaskReminderScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_agent_logo)
                .setContentTitle("⏰ " + task.title.take(80))
                .setContentText("PhoneAgent AI • Vazifa vaqti keldi")
                .setStyle(NotificationCompat.BigTextStyle().bigText(task.title))
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .addAction(0, "✅ Bajarildi", doneIntent)
                .addAction(0, "⏰ +${TaskReminderHelper.SNOOZE_MINUTES} daq", snoozeIntent)
                .build()
            NotificationManagerCompat.from(ctx)
                .notify(TaskReminderScheduler.notificationId(taskId), notification)
        }
        return Result.success()
    }
}

/** Handles the "✅ Bajarildi" and "⏰ +15 daq" notification actions without opening the app. */
class TaskReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != TaskReminderScheduler.ACTION_MARK_DONE &&
            action != TaskReminderScheduler.ACTION_SNOOZE
        ) return
        val taskId = intent.getLongExtra(TaskReminderScheduler.KEY_TASK_ID, -1L)
        if (taskId <= 0L) return
        val repo = runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                TaskReminderEntryPoint::class.java
            ).settingsRepository()
        }.getOrNull()
        if (action == TaskReminderScheduler.ACTION_SNOOZE) {
            val newDue = TaskReminderHelper.computeSnoozeDue()
            runCatching { repo?.setSmartTaskDue(taskId, newDue) }
            TaskReminderScheduler.schedule(context, taskId, newDue)
            runCatching { NotificationManagerCompat.from(context).cancel(TaskReminderScheduler.notificationId(taskId)) }
            return
        }
        runCatching { repo?.markSmartTaskDone(taskId) }
        TaskReminderScheduler.cancel(context, taskId)
    }
}

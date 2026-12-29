package com.phoneagent.app.workflow

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SavedWorkflowEntity
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkflowWorkerEntryPoint {
    fun savedWorkflowDao(): SavedWorkflowDao
    fun agentOrchestrator(): AgentOrchestrator
    fun workflowScheduler(): WorkflowScheduler
}

class WorkflowWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val workflowId = inputData.getLong(KEY_WORKFLOW_ID, -1L)
        if (workflowId <= 0L) return Result.failure()

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WorkflowWorkerEntryPoint::class.java
        )
        val dao = entryPoint.savedWorkflowDao()
        val orchestrator = entryPoint.agentOrchestrator()
        val scheduler = entryPoint.workflowScheduler()

        val workflow = dao.getById(workflowId) ?: return Result.success()
        if (!workflow.isEnabled) return Result.success()

        return try {
            if (!orchestrator.isRunning.value) {
                orchestrator.runWorkflowNow(workflow)
            }
            if (workflow.scheduleType == SavedWorkflowEntity.SCHEDULE_DAILY) {
                scheduler.syncSchedule(workflow)
            }
            Result.success()
        } catch (_: Throwable) {
            if (workflow.scheduleType == SavedWorkflowEntity.SCHEDULE_DAILY) {
                scheduler.syncSchedule(workflow)
            }
            Result.failure()
        }
    }

    companion object {
        const val KEY_WORKFLOW_ID = "workflow_id"
    }
}

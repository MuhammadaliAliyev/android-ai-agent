package com.phoneagent.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Idempotently migrates structured app collections (threads, tasks, memories, offline queue)
 * from SharedPreferences into Room v7 tables and keeps Room continuously synced in the
 * background so Room becomes the durable relational backing store without disrupting
 * existing synchronous SettingsRepository APIs.
 */
object RoomDataMigrator {

    suspend fun syncSnapshotToRoom(repo: SettingsRepository, dao: AppDataDao) {
        runCatching {
            val threads = repo.chatThreads.value.map(ChatThreadEntity::fromModel)
            dao.clearThreads()
            if (threads.isNotEmpty()) dao.upsertThreads(threads)

            val tasks = repo.smartTasks.value.map(SmartTaskEntity::fromModel)
            dao.clearSmartTasks()
            if (tasks.isNotEmpty()) dao.upsertSmartTasks(tasks)

            val memories = repo.userMemories.value.map(UserMemoryEntity::fromModel)
            dao.clearUserMemories()
            if (memories.isNotEmpty()) dao.upsertUserMemories(memories)

            val queue = repo.offlinePromptQueue.value.map(PendingOfflinePromptEntity::fromModel)
            dao.clearOfflinePrompts()
            if (queue.isNotEmpty()) dao.upsertOfflinePrompts(queue)
        }
    }

    fun startContinuousSync(
        scope: CoroutineScope,
        repo: SettingsRepository,
        dao: AppDataDao
    ) {
        scope.launch {
            syncSnapshotToRoom(repo, dao)
        }
        scope.launch {
            repo.chatThreads.drop(1).collect { list ->
                runCatching {
                    dao.clearThreads()
                    if (list.isNotEmpty()) dao.upsertThreads(list.map(ChatThreadEntity::fromModel))
                }
            }
        }
        scope.launch {
            repo.smartTasks.drop(1).collect { list ->
                runCatching {
                    dao.clearSmartTasks()
                    if (list.isNotEmpty()) dao.upsertSmartTasks(list.map(SmartTaskEntity::fromModel))
                }
            }
        }
        scope.launch {
            repo.userMemories.drop(1).collect { list ->
                runCatching {
                    dao.clearUserMemories()
                    if (list.isNotEmpty()) dao.upsertUserMemories(list.map(UserMemoryEntity::fromModel))
                }
            }
        }
        scope.launch {
            repo.offlinePromptQueue.drop(1).collect { list ->
                runCatching {
                    dao.clearOfflinePrompts()
                    if (list.isNotEmpty()) dao.upsertOfflinePrompts(list.map(PendingOfflinePromptEntity::fromModel))
                }
            }
        }
    }
}

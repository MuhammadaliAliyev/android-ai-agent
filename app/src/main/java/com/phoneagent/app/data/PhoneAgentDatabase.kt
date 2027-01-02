package com.phoneagent.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ActionLogEntity::class,
        ChatMessageEntity::class,
        ChatMessageFtsEntity::class,
        SavedWorkflowEntity::class,
        ChatThreadEntity::class,
        SmartTaskEntity::class,
        UserMemoryEntity::class,
        PendingOfflinePromptEntity::class
    ],
    version = 7,
    exportSchema = true
)
abstract class PhoneAgentDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun savedWorkflowDao(): SavedWorkflowDao
    abstract fun appDataDao(): AppDataDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `isUser` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `isError` INTEGER NOT NULL,
                        `stepsExecuted` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_workflows` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `goal` TEXT NOT NULL,
                        `stepsJson` TEXT NOT NULL,
                        `useMacroReplay` INTEGER NOT NULL,
                        `scheduleType` TEXT NOT NULL,
                        `scheduleHour` INTEGER NOT NULL,
                        `scheduleMinute` INTEGER NOT NULL,
                        `intervalHours` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `runCount` INTEGER NOT NULL,
                        `lastRunAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `chat_messages` ADD COLUMN `threadId` INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `chat_messages` ADD COLUMN `isBookmarked` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `chat_messages` ADD COLUMN `latencyMs` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. SQL indexes on existing tables
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_threadId_id` ON `chat_messages` (`threadId`, `id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_isBookmarked` ON `chat_messages` (`isBookmarked`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_timestamp` ON `chat_messages` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_action_logs_timestamp` ON `action_logs` (`timestamp`)")

                // 2. FTS4 full-text search virtual table + Room content-sync triggers
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `chat_messages_fts` USING FTS4(`text` TEXT NOT NULL, content=`chat_messages`)"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_messages_fts_BEFORE_UPDATE " +
                        "BEFORE UPDATE ON `chat_messages` BEGIN " +
                        "DELETE FROM `chat_messages_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_messages_fts_BEFORE_DELETE " +
                        "BEFORE DELETE ON `chat_messages` BEGIN " +
                        "DELETE FROM `chat_messages_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_messages_fts_AFTER_UPDATE " +
                        "AFTER UPDATE ON `chat_messages` BEGIN " +
                        "INSERT INTO `chat_messages_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_chat_messages_fts_AFTER_INSERT " +
                        "AFTER INSERT ON `chat_messages` BEGIN " +
                        "INSERT INTO `chat_messages_fts`(`docid`, `text`) VALUES (NEW.`rowid`, NEW.`text`); END"
                )
                db.execSQL("INSERT INTO `chat_messages_fts`(`chat_messages_fts`) VALUES('rebuild')")

                // 3. Structured tables migrated from SharedPreferences
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_threads` (
                        `id` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `customPersona` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_threads_isPinned_updatedAt` ON `chat_threads` (`isPinned`, `updatedAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `smart_tasks` (
                        `id` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `isDone` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `sourceThreadId` INTEGER NOT NULL,
                        `dueAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_smart_tasks_isDone_dueAt` ON `smart_tasks` (`isDone`, `dueAt`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_memories` (
                        `id` INTEGER NOT NULL,
                        `fact` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_memories_category` ON `user_memories` (`category`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_offline_prompts` (
                        `id` INTEGER NOT NULL,
                        `threadId` INTEGER NOT NULL,
                        `text` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_offline_prompts_createdAt` ON `pending_offline_prompts` (`createdAt`)")
            }
        }
    }
}

package com.phoneagent.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ActionLogEntity::class, ChatMessageEntity::class, SavedWorkflowEntity::class],
    version = 6,
    exportSchema = false
)
abstract class PhoneAgentDatabase : RoomDatabase() {
    abstract fun actionLogDao(): ActionLogDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun savedWorkflowDao(): SavedWorkflowDao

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
    }
}

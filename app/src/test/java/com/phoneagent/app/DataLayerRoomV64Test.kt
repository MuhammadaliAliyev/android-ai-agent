package com.phoneagent.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.FtsQueryBuilder
import com.phoneagent.app.data.KeystoreSecretCipher
import com.phoneagent.app.data.PhoneAgentDatabase
import com.phoneagent.app.data.RoomDataMigrator
import com.phoneagent.app.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataLayerRoomV64Test {

    @Test
    fun `FtsQueryBuilder tokenizes and strips FTS syntax injection`() {
        assertEquals("salom* dunyo*", FtsQueryBuilder.buildPrefixQuery("salom, dunyo!"))
        assertEquals("gemma* 3*", FtsQueryBuilder.buildPrefixQuery(""""gemma": (3)*"""))
        assertEquals("", FtsQueryBuilder.buildPrefixQuery("   !!! --- "))
    }

    @Test
    fun `KeystoreSecretCipher encrypts and decrypts with AES-256-GCM`() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val secret = "AIzaSyTestSecretKey1234567890"
        val enc1 = KeystoreSecretCipher.encrypt(secret, key)
        val enc2 = KeystoreSecretCipher.encrypt(secret, key)

        assertTrue(KeystoreSecretCipher.isEncrypted(enc1))
        assertFalse(enc1.contains("AIzaSy"))
        assertTrue(enc1 != enc2) // fresh random IV
        assertEquals(secret, KeystoreSecretCipher.decrypt(enc1, key))
        assertEquals("", KeystoreSecretCipher.encrypt("", key))
        assertEquals("legacy-plain-key", KeystoreSecretCipher.decrypt("legacy-plain-key", key))
        assertEquals("", KeystoreSecretCipher.decrypt("KS1:invalid!!!", key))
    }

    @Test
    fun `Room v6 to v7 migration preserves data, validates schema, and enables FTS4 search`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_migration_v6_v7_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create an authentic v6 SQLite database directly
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL(
            """
            CREATE TABLE `action_logs` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `userGoal` TEXT NOT NULL,
                `stepNumber` INTEGER NOT NULL,
                `thought` TEXT NOT NULL,
                `action` TEXT NOT NULL,
                `status` TEXT NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE `chat_messages` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `isUser` INTEGER NOT NULL,
                `text` TEXT NOT NULL,
                `isError` INTEGER NOT NULL,
                `stepsExecuted` INTEGER NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `threadId` INTEGER NOT NULL DEFAULT 1,
                `isBookmarked` INTEGER NOT NULL DEFAULT 0,
                `latencyMs` INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE `saved_workflows` (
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
        rawDb.execSQL(
            "INSERT INTO `chat_messages` (`isUser`, `text`, `isError`, `stepsExecuted`, `timestamp`, `threadId`, `isBookmarked`, `latencyMs`) " +
                "VALUES (1, 'Toshkent ob-havo prognozi', 0, 0, 1000, 1, 1, 0)"
        )
        rawDb.execSQL(
            "INSERT INTO `chat_messages` (`isUser`, `text`, `isError`, `stepsExecuted`, `timestamp`, `threadId`, `isBookmarked`, `latencyMs`) " +
                "VALUES (0, 'Samarqand tarixiy obidalari', 0, 0, 2000, 2, 0, 120)"
        )
        rawDb.version = 6
        rawDb.close()

        // Open with Room v7 + MIGRATION_6_7 (Room strictly validates schema & triggers)
        val roomDb = Room.databaseBuilder(context, PhoneAgentDatabase::class.java, dbName)
            .addMigrations(PhoneAgentDatabase.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()

        try {
            val appDao = roomDb.appDataDao()
            val chatDao = roomDb.chatMessageDao()

            // Existing rows were indexed into FTS4 by MIGRATION_6_7 rebuild
            val ftsExisting = appDao.searchMessagesFts(FtsQueryBuilder.buildPrefixQuery("Toshkent"))
            assertEquals(1, ftsExisting.size)
            assertEquals("Toshkent ob-havo prognozi", ftsExisting.first().text)

            // Per-thread indexed query returns only thread 2
            val thread2 = appDao.getRecentMessagesByThread(2L, 10)
            assertEquals(1, thread2.size)
            assertEquals("Samarqand tarixiy obidalari", thread2.first().text)

            // Bookmarked query uses index
            val bookmarked = appDao.observeBookmarkedMessages().first()
            assertEquals(1, bookmarked.size)

            // Inserting a new message automatically updates FTS4 via triggers
            chatDao.insert(ChatMessageEntity(isUser = true, text = "Buxoro safari rejasi", threadId = 1L))
            val ftsNew = appDao.searchMessagesFts(FtsQueryBuilder.buildPrefixQuery("Buxor"))
            assertEquals(1, ftsNew.size)
            assertEquals("Buxoro safari rejasi", ftsNew.first().text)

            // RoomDataMigrator syncs SettingsRepository collections into Room v7 tables
            val prefs = context.getSharedPreferences("test_migrator_${System.nanoTime()}", Context.MODE_PRIVATE)
            val repo = SettingsRepository(prefs)
            repo.addSmartTask("Kitob o'qish")
            repo.addUserMemory("Ismim Ali", "profile")
            repo.enqueueOfflinePrompt(1L, "Internet yo'q paytda so'rov")

            RoomDataMigrator.syncSnapshotToRoom(repo, appDao)
            assertTrue(appDao.getAllThreads().isNotEmpty())
            assertEquals(1, appDao.getAllSmartTasks().size)
            assertEquals("Kitob o'qish", appDao.getAllSmartTasks().first().title)
            assertEquals(1, appDao.getAllUserMemories().size)
            assertEquals(1, appDao.getAllOfflinePrompts().size)
        } finally {
            roomDb.close()
            File(dbFile.path).delete()
        }
    }
}

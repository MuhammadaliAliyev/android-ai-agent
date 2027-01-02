package com.phoneagent.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Room v7 DAO for indexed per-thread chat queries, FTS4 full-text search,
 * and structured app data tables (threads, tasks, memories, offline queue).
 */
@Dao
interface AppDataDao {

    // --- Indexed Chat Queries & FTS4 Search ---

    @Query(
        "SELECT * FROM (SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY id DESC LIMIT :limit) " +
            "ORDER BY id ASC"
    )
    fun observeMessagesByThread(threadId: Long, limit: Int = 80): Flow<List<ChatMessageEntity>>

    @Query(
        "SELECT * FROM (SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY id DESC LIMIT :limit) " +
            "ORDER BY id ASC"
    )
    suspend fun getRecentMessagesByThread(threadId: Long, limit: Int = 12): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE isBookmarked = 1 ORDER BY id DESC")
    fun observeBookmarkedMessages(): Flow<List<ChatMessageEntity>>

    @Query(
        "SELECT chat_messages.* FROM chat_messages " +
            "JOIN chat_messages_fts ON chat_messages.id = chat_messages_fts.rowid " +
            "WHERE chat_messages_fts MATCH :ftsQuery " +
            "ORDER BY chat_messages.id DESC LIMIT :limit"
    )
    suspend fun searchMessagesFts(ftsQuery: String, limit: Int = 100): List<ChatMessageEntity>

    // --- Chat Threads ---

    @Query("SELECT * FROM chat_threads ORDER BY isPinned DESC, updatedAt DESC")
    fun observeThreads(): Flow<List<ChatThreadEntity>>

    @Query("SELECT * FROM chat_threads ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllThreads(): List<ChatThreadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThreads(threads: List<ChatThreadEntity>)

    @Query("DELETE FROM chat_threads")
    suspend fun clearThreads()

    // --- Smart Tasks ---

    @Query("SELECT * FROM smart_tasks ORDER BY isDone ASC, createdAt DESC")
    fun observeSmartTasks(): Flow<List<SmartTaskEntity>>

    @Query("SELECT * FROM smart_tasks ORDER BY isDone ASC, createdAt DESC")
    suspend fun getAllSmartTasks(): List<SmartTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSmartTasks(tasks: List<SmartTaskEntity>)

    @Query("DELETE FROM smart_tasks")
    suspend fun clearSmartTasks()

    // --- User Memories ---

    @Query("SELECT * FROM user_memories ORDER BY createdAt DESC")
    fun observeUserMemories(): Flow<List<UserMemoryEntity>>

    @Query("SELECT * FROM user_memories ORDER BY createdAt DESC")
    suspend fun getAllUserMemories(): List<UserMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserMemories(memories: List<UserMemoryEntity>)

    @Query("DELETE FROM user_memories")
    suspend fun clearUserMemories()

    // --- Pending Offline Prompts ---

    @Query("SELECT * FROM pending_offline_prompts ORDER BY createdAt ASC")
    fun observeOfflinePrompts(): Flow<List<PendingOfflinePromptEntity>>

    @Query("SELECT * FROM pending_offline_prompts ORDER BY createdAt ASC")
    suspend fun getAllOfflinePrompts(): List<PendingOfflinePromptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflinePrompts(prompts: List<PendingOfflinePromptEntity>)

    @Query("DELETE FROM pending_offline_prompts")
    suspend fun clearOfflinePrompts()
}

/**
 * Safely converts raw user search text into a SQLite FTS4 MATCH expression
 * using prefix tokens (`word1* word2*`), stripping FTS operators/punctuation
 * so arbitrary input can never throw a SQLite syntax exception.
 */
object FtsQueryBuilder {
    private val TOKEN_REGEX = Regex("[\\p{L}\\p{N}_]+")

    fun buildPrefixQuery(raw: String): String {
        val tokens = TOKEN_REGEX.findAll(raw)
            .map { it.value.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(8)
            .toList()
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { "$it*" }
    }
}

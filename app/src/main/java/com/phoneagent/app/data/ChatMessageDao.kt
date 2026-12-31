package com.phoneagent.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM (SELECT * FROM chat_messages ORDER BY id DESC LIMIT :limit) ORDER BY id ASC")
    suspend fun getRecent(limit: Int = 6): List<ChatMessageEntity>

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId")
    suspend fun deleteByThread(threadId: Long)

    @Query("DELETE FROM chat_messages WHERE threadId = :threadId AND id >= :fromMessageId")
    suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long)

    @Query("UPDATE chat_messages SET isBookmarked = :bookmarked WHERE id = :messageId")
    suspend fun setBookmarked(messageId: Long, bookmarked: Boolean)

    @Query("UPDATE chat_messages SET text = :newText WHERE id = :messageId")
    suspend fun updateText(messageId: Long, newText: String)
}

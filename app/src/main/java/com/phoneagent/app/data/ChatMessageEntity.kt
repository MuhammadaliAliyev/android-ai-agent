package com.phoneagent.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["threadId", "id"]),
        Index(value = ["isBookmarked"]),
        Index(value = ["timestamp"])
    ]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isUser: Boolean,
    val text: String,
    val isError: Boolean = false,
    val stepsExecuted: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val threadId: Long = 1L,
    val isBookmarked: Boolean = false,
    val latencyMs: Long = 0L
)

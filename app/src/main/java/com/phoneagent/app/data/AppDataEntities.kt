package com.phoneagent.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * SQLite FTS4 shadow table synced with `chat_messages` for instant full-text search (v6.4).
 */
@Fts4(contentEntity = ChatMessageEntity::class)
@Entity(tableName = "chat_messages_fts")
data class ChatMessageFtsEntity(
    @ColumnInfo(name = "text") val text: String
)

@Entity(
    tableName = "chat_threads",
    indices = [Index(value = ["isPinned", "updatedAt"])]
)
data class ChatThreadEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val updatedAt: Long,
    val isPinned: Boolean = false,
    val customPersona: String = ""
) {
    fun toModel(): ChatThread = ChatThread(
        id = id,
        title = title,
        updatedAt = updatedAt,
        isPinned = isPinned,
        customPersona = customPersona
    )

    companion object {
        fun fromModel(m: ChatThread): ChatThreadEntity = ChatThreadEntity(
            id = m.id,
            title = m.title,
            updatedAt = m.updatedAt,
            isPinned = m.isPinned,
            customPersona = m.customPersona
        )
    }
}

@Entity(
    tableName = "smart_tasks",
    indices = [Index(value = ["isDone", "dueAt"])]
)
data class SmartTaskEntity(
    @PrimaryKey val id: Long,
    val title: String,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val sourceThreadId: Long = 1L,
    val dueAt: Long = 0L
) {
    fun toModel(): SmartTaskItem = SmartTaskItem(
        id = id,
        title = title,
        isDone = isDone,
        createdAt = createdAt,
        sourceThreadId = sourceThreadId,
        dueAt = dueAt
    )

    companion object {
        fun fromModel(m: SmartTaskItem): SmartTaskEntity = SmartTaskEntity(
            id = m.id,
            title = m.title,
            isDone = m.isDone,
            createdAt = m.createdAt,
            sourceThreadId = m.sourceThreadId,
            dueAt = m.dueAt
        )
    }
}

@Entity(
    tableName = "user_memories",
    indices = [Index(value = ["category"])]
)
data class UserMemoryEntity(
    @PrimaryKey val id: Long,
    val fact: String,
    val category: String = "general",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toModel(): UserMemoryFact = UserMemoryFact(
        id = id,
        fact = fact,
        category = category,
        createdAt = createdAt
    )

    companion object {
        fun fromModel(m: UserMemoryFact): UserMemoryEntity = UserMemoryEntity(
            id = m.id,
            fact = m.fact,
            category = m.category,
            createdAt = m.createdAt
        )
    }
}

@Entity(
    tableName = "pending_offline_prompts",
    indices = [Index(value = ["createdAt"])]
)
data class PendingOfflinePromptEntity(
    @PrimaryKey val id: Long,
    val threadId: Long,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toModel(): PendingOfflinePrompt = PendingOfflinePrompt(
        id = id,
        threadId = threadId,
        text = text,
        createdAt = createdAt
    )

    companion object {
        fun fromModel(m: PendingOfflinePrompt): PendingOfflinePromptEntity = PendingOfflinePromptEntity(
            id = m.id,
            threadId = m.threadId,
            text = m.text,
            createdAt = m.createdAt
        )
    }
}

package com.phoneagent.app.data

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.Locale

data class StorageSummary(
    val ttsCacheBytes: Long = 0L,
    val ttsCacheFiles: Int = 0,
    val tempCacheBytes: Long = 0L,
    val dbBytes: Long = 0L,
    val localModelsBytes: Long = 0L
) {
    val totalCacheBytes: Long get() = ttsCacheBytes + tempCacheBytes
    val totalAppManagedBytes: Long get() = totalCacheBytes + dbBytes + localModelsBytes
}

/**
 * Keeps PhoneAgent AI's on-device footprint strictly bounded (v4.1):
 * - Enforces an LRU cap on Cloud TTS cached audio (max 25 files / 10 MB).
 * - Cleans up stale temporary audio/cache files.
 * - Prunes old Room `action_logs` (max 250) and `chat_messages` (max 300) so SQLite never grows unbounded.
 */
object StorageHygieneManager {
    const val DEFAULT_MAX_TTS_CACHE_FILES = 25
    const val DEFAULT_MAX_TTS_CACHE_BYTES = 10L * 1024L * 1024L // 10 MB
    const val DEFAULT_MAX_STORED_MESSAGES = 300
    const val DEFAULT_MAX_STORED_LOGS = 250

    fun getTtsCacheDir(context: Context): File =
        File(context.cacheDir, "tts_cache").apply { mkdirs() }

    fun buildTtsCacheKey(
        provider: String,
        model: String,
        voice: String,
        speed: Float,
        text: String
    ): String {
        val raw = "$provider|$model|$voice|${String.format(Locale.US, "%.2f", speed)}|${text.trim()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun enforceTtsCacheBudget(
        ttsCacheDir: File,
        maxFiles: Int = DEFAULT_MAX_TTS_CACHE_FILES,
        maxBytes: Long = DEFAULT_MAX_TTS_CACHE_BYTES
    ): Int {
        if (!ttsCacheDir.exists() || !ttsCacheDir.isDirectory) return 0
        val files = ttsCacheDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
            ?: return 0
        var keptCount = 0
        var keptBytes = 0L
        var deleted = 0
        for (file in files) {
            val size = file.length().coerceAtLeast(0L)
            if (keptCount < maxFiles && (keptBytes + size) <= maxBytes) {
                keptCount++
                keptBytes += size
            } else {
                if (file.delete()) deleted++
            }
        }
        return deleted
    }

    fun cleanStaleTempFiles(context: Context, olderThanMs: Long = 30 * 60 * 1000L): Int {
        val now = System.currentTimeMillis()
        var deleted = 0
        context.cacheDir.listFiles()?.forEach { file ->
            if (file.isFile &&
                file.name.startsWith("cloud_tts_") &&
                (now - file.lastModified()) > olderThanMs
            ) {
                if (file.delete()) deleted++
            }
        }
        val updatesDir = File(context.cacheDir, "updates")
        val apkRetentionMs = 24L * 60L * 60L * 1000L
        if (updatesDir.exists() && updatesDir.isDirectory) {
            updatesDir.listFiles()?.forEach { file ->
                if (file.isFile && (now - file.lastModified()) > apkRetentionMs) {
                    if (file.delete()) deleted++
                }
            }
        }
        val cameraDir = File(context.cacheDir, "camera")
        val cameraRetentionMs = 2L * 60L * 60L * 1000L
        if (cameraDir.exists() && cameraDir.isDirectory) {
            cameraDir.listFiles()?.forEach { file ->
                if (file.isFile && (now - file.lastModified()) > cameraRetentionMs) {
                    if (file.delete()) deleted++
                }
            }
        }
        deleted += enforceTtsCacheBudget(getTtsCacheDir(context))
        return deleted
    }

    fun clearAllCaches(context: Context): Long {
        var freed = 0L
        val ttsDir = getTtsCacheDir(context)
        ttsDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                val len = f.length()
                if (f.delete()) freed += len
            }
        }
        context.cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && f.name.startsWith("cloud_tts_")) {
                val len = f.length()
                if (f.delete()) freed += len
            }
        }
        listOf("updates", "camera").forEach { sub ->
            val dir = File(context.cacheDir, sub)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile) {
                        val len = f.length()
                        if (f.delete()) freed += len
                    }
                }
            }
        }
        return freed
    }

    fun pruneDatabaseIfNeeded(
        db: PhoneAgentDatabase,
        maxMessages: Int = DEFAULT_MAX_STORED_MESSAGES,
        maxLogs: Int = DEFAULT_MAX_STORED_LOGS
    ) {
        runCatching {
            val sqlite = db.openHelper.writableDatabase
            sqlite.execSQL(
                "DELETE FROM action_logs WHERE id NOT IN (SELECT id FROM action_logs ORDER BY id DESC LIMIT ?)",
                arrayOf(maxLogs.coerceAtLeast(50))
            )
            sqlite.execSQL(
                "DELETE FROM chat_messages WHERE isBookmarked = 0 AND id NOT IN (SELECT id FROM chat_messages WHERE isBookmarked = 0 ORDER BY id DESC LIMIT ?)",
                arrayOf(maxMessages.coerceAtLeast(50))
            )
        }
    }

    fun inspectStorage(context: Context): StorageSummary {
        val ttsDir = getTtsCacheDir(context)
        val ttsFiles = ttsDir.listFiles()?.filter { it.isFile }.orEmpty()
        val ttsBytes = ttsFiles.sumOf { it.length().coerceAtLeast(0L) }

        val tempRootBytes = context.cacheDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("cloud_tts_") }
            ?.sumOf { it.length().coerceAtLeast(0L) } ?: 0L
        val extraCacheBytes = listOf("updates", "camera").sumOf { sub ->
            val dir = File(context.cacheDir, sub)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.filter { it.isFile }?.sumOf { it.length().coerceAtLeast(0L) } ?: 0L
            } else 0L
        }
        val tempBytes = tempRootBytes + extraCacheBytes

        val dbFile = context.getDatabasePath("phone_agent.db")
        val dbDir = dbFile.parentFile
        val dbBytes = dbDir?.listFiles()
            ?.filter { it.isFile && it.name.startsWith("phone_agent.db") }
            ?.sumOf { it.length().coerceAtLeast(0L) } ?: 0L

        val modelsDir = File(context.filesDir, "models")
        val modelsBytes = if (modelsDir.exists()) {
            modelsDir.walkTopDown().filter { it.isFile }.sumOf { it.length().coerceAtLeast(0L) }
        } else 0L

        return StorageSummary(
            ttsCacheBytes = ttsBytes,
            ttsCacheFiles = ttsFiles.size,
            tempCacheBytes = tempBytes,
            dbBytes = dbBytes,
            localModelsBytes = modelsBytes
        )
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }
}

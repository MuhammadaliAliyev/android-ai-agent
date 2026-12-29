package com.phoneagent.app.llm

import java.util.Locale

enum class RamFit { OK, TIGHT, LOW }

data class LocalModelInfo(
    val id: String,
    val name: String,
    val family: String,
    val fileName: String,
    val sizeMb: Int,
    val minRamMb: Int,
    val descriptionUz: String,
    val descriptionEn: String,
    val downloadUrl: String = "",
    val infoUrl: String = "",
    val requiresManualUrl: Boolean = false,
    val recommended: Boolean = false
)

data class DownloadedLocalModel(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long
)

object LocalModelCatalog {
    val models: List<LocalModelInfo> = listOf(
        LocalModelInfo(
            id = "gemma3-1b-it",
            name = "Gemma 3 1B IT (int4)",
            family = "Gemma 3",
            fileName = "gemma3-1b-it-int4.task",
            sizeMb = 550,
            minRamMb = 4096,
            descriptionUz = "Eng yengil va tez model. O'zbekcha va inglizcha buyruqlar uchun qulay.",
            descriptionEn = "Fastest compact model for on-device chat and basic control.",
            infoUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT",
            requiresManualUrl = true,
            recommended = true
        ),
        LocalModelInfo(
            id = "qwen25-15b-it",
            name = "Qwen 2.5 1.5B Instruct (int8)",
            family = "Qwen 2.5",
            fileName = "qwen2.5-1.5b-instruct-int8.task",
            sizeMb = 1580,
            minRamMb = 6144,
            descriptionUz = "JSON buyruqlar va ko'p tilli matnlarni tushunishda ancha aniq.",
            descriptionEn = "Strong multilingual and structured JSON action reasoning.",
            infoUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct",
            requiresManualUrl = true
        ),
        LocalModelInfo(
            id = "gemma3-270m-or-2b",
            name = "Gemma 2 2B IT (cpu-int4)",
            family = "Gemma 2",
            fileName = "gemma2-2b-it-cpu-int4.bin",
            sizeMb = 1350,
            minRamMb = 6144,
            descriptionUz = "Barqaror oflayn muloqot. GPU/CPU rejimlarida ishlaydi.",
            descriptionEn = "Balanced offline assistant compatible with MediaPipe CPU/GPU.",
            infoUrl = "https://huggingface.co/google/gemma-2-2b-it",
            requiresManualUrl = true
        )
    )

    fun evaluateRamFit(totalRamMb: Long, minRamMb: Int): RamFit {
        if (totalRamMb <= 0L) return RamFit.OK
        return when {
            totalRamMb >= minRamMb -> RamFit.OK
            totalRamMb >= (minRamMb * 0.75).toLong() -> RamFit.TIGHT
            else -> RamFit.LOW
        }
    }

    fun isSupportedModelFileName(fileName: String): Boolean {
        val lower = fileName.trim().lowercase(Locale.US)
        return lower.endsWith(".task") || lower.endsWith(".bin")
    }

    fun sanitizeFileName(rawName: String, fallback: String = "local_model.task"): String {
        val base = rawName.substringAfterLast('/').substringBefore('?').trim()
        val cleaned = base.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        if (cleaned.isBlank()) return fallback
        return if (isSupportedModelFileName(cleaned)) cleaned else "$cleaned.task"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}

package com.phoneagent.app.llm

import java.io.File
import java.io.FileInputStream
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
            id = "qwen25-05b-it",
            name = "Qwen 2.5 0.5B Instruct (q8 • 1-tap)",
            family = "Qwen 2.5",
            fileName = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeMb = 547,
            minRamMb = 4096,
            descriptionUz = "Eng yengil, loginsiz 1 bosishda yuklanadigan tayyor .task model (CPU/Auto, 1024 token).",
            descriptionEn = "Fastest ungated 1-tap .task model for offline chat (CPU/Auto, 1024 tokens).",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            infoUrl = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct",
            requiresManualUrl = false,
            recommended = true
        ),
        LocalModelInfo(
            id = "qwen25-15b-it",
            name = "Qwen 2.5 1.5B Instruct (q8 • 1-tap)",
            family = "Qwen 2.5",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeMb = 1600,
            minRamMb = 6144,
            descriptionUz = "Ko'p tilli matn va JSON buyruqlarda aniqroq, loginsiz 1 bosishda yuklanadi (6+ GB RAM).",
            descriptionEn = "Stronger multilingual & JSON reasoning, ungated 1-tap download (6+ GB RAM).",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            infoUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct",
            requiresManualUrl = false
        ),
        LocalModelInfo(
            id = "gemma3-1b-it",
            name = "Gemma 3 1B IT (q4 • MediaPipe .task)",
            family = "Gemma 3",
            fileName = "Gemma3-1B-IT_multi-prefill-seq_q4_ekv2048.task",
            sizeMb = 555,
            minRamMb = 4096,
            descriptionUz = "Sifatli va ixcham model. Hugging Face'da login qilib brauzerdan .task faylini yuklab tanlang.",
            descriptionEn = "Compact high-quality model. Sign in on Hugging Face and download the .task file in browser.",
            infoUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT",
            requiresManualUrl = true
        ),
        LocalModelInfo(
            id = "qwen25-3b-it",
            name = "Qwen 2.5 3B Instruct (q8 • High Accuracy)",
            family = "Qwen 2.5",
            fileName = "Qwen2.5-3B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sizeMb = 3100,
            minRamMb = 8192,
            descriptionUz = "8+ GB RAM smartfonlar uchun eng aniq oflayn model (murakkab suhbat, kod va JSON buyruqlar).",
            descriptionEn = "Highest accuracy offline model for 8+ GB RAM phones (complex chat, coding & JSON).",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-3B-Instruct/resolve/main/Qwen2.5-3B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            infoUrl = "https://huggingface.co/litert-community/Qwen2.5-3B-Instruct",
            requiresManualUrl = false
        )
    )

    private val HF_BLOB_REGEX = Regex("""^(https?://huggingface\.co/[^/]+/[^/]+)/blob/(.+)$""", RegexOption.IGNORE_CASE)

    /**
     * Converts Hugging Face web viewer URLs (`/blob/main/...`) into direct binary download URLs (`/resolve/main/...`).
     */
    fun normalizeHuggingFaceUrl(url: String): String {
        val trimmed = url.trim()
        val match = HF_BLOB_REGEX.matchEntire(trimmed) ?: return trimmed
        return "${match.groupValues[1]}/resolve/${match.groupValues[2]}"
    }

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

    /**
     * Checks header magic bytes for obviously invalid formats (HTML login pages, JSON errors,
     * GGUF, raw TFLite, or LiteRT-LM containers) so users get a clear explanation instead of
     * MediaPipe's cryptic `LlmLiteRTXnnpackExecutor, model is null`.
     */
    fun detectInvalidModelHeader(headerBytes: ByteArray, fileName: String, isUz: Boolean): String? {
        if (headerBytes.isEmpty()) {
            return if (isUz) "Model fayli bo'sh (0 bayt)." else "Model file is empty (0 bytes)."
        }
        val lowerName = fileName.trim().lowercase(Locale.US)
        if (lowerName.endsWith(".litertlm")) {
            return if (isUz) {
                ".litertlm formati MediaPipe 0.10.35 da ishlamaydi. Aynan .task faylini yuklang (masalan Qwen 2.5 .task)."
            } else {
                ".litertlm files are not supported by MediaPipe 0.10.35. Please use a .task bundle (e.g. Qwen 2.5 .task)."
            }
        }
        if (lowerName.endsWith(".tflite") || lowerName.endsWith(".gguf")) {
            return if (isUz) {
                "Noto'g'ri format ($fileName). MediaPipe faqat .task (yoki eski .bin) model paketini ochadi."
            } else {
                "Unsupported format ($fileName). MediaPipe only supports .task (or legacy .bin) bundles."
            }
        }

        val asciiHead = headerBytes.copyOfRange(0, headerBytes.size.coerceAtMost(256))
            .toString(Charsets.UTF_8)
            .trimStart()
            .lowercase(Locale.US)

        if (asciiHead.startsWith("<!doctype") || asciiHead.startsWith("<html") || asciiHead.startsWith("<head")) {
            return if (isUz) {
                "Model o'rniga veb-sahifa (HTML/login) yuklangan! Hugging Face /resolve/main/ linkini yoki loginsiz Qwen 2.5 1-tap tugmasini ishlating."
            } else {
                "Downloaded an HTML webpage/login page instead of a model! Use a direct /resolve/main/ link or the 1-tap Qwen 2.5 download."
            }
        }
        if (asciiHead.startsWith("{\"error\"") || asciiHead.startsWith("{\"message\"")) {
            return if (isUz) {
                "Server xatolik (JSON) qaytargan — bu fayl model emas. Ochiq .task modelini yuklang."
            } else {
                "Server returned a JSON error instead of a model binary. Please download a valid .task model."
            }
        }
        if (headerBytes.size >= 4 && headerBytes[0] == 'G'.code.toByte() && headerBytes[1] == 'G'.code.toByte() &&
            headerBytes[2] == 'U'.code.toByte() && headerBytes[3] == 'F'.code.toByte()
        ) {
            return if (isUz) {
                "Bu GGUF (llama.cpp) modeli — MediaPipe faqat .task formatini ochadi."
            } else {
                "This is a GGUF (llama.cpp) model — MediaPipe only loads .task bundles."
            }
        }
        if (headerBytes.size >= 8 && headerBytes[4] == 'T'.code.toByte() && headerBytes[5] == 'F'.code.toByte() &&
            headerBytes[6] == 'L'.code.toByte() && headerBytes[7] == '3'.code.toByte()
        ) {
            return if (isUz) {
                "Bu oddiy .tflite fayli (MediaPipe .task paketi emas). Xuddi shu repodan .task faylini yuklang."
            } else {
                "This is a raw .tflite file, not a MediaPipe .task bundle. Download the .task file from the same repo."
            }
        }
        if (asciiHead.startsWith("litertlm")) {
            return if (isUz) {
                "Bu .litertlm konteyneri — MediaPipe 0.10.35 faqat .task faylini qo'llaydi."
            } else {
                "This is a LiteRT-LM (.litertlm) container — MediaPipe 0.10.35 requires a .task bundle."
            }
        }
        return null
    }

    /**
     * Full pre-load validation for a local model file before passing it to MediaPipe `LlmInference`.
     * Returns null when valid, or a localized human-readable reason when invalid.
     */
    fun validateModelFile(file: File, isUz: Boolean): String? {
        if (!file.exists() || !file.isFile) {
            return if (isUz) {
                "Lokal model fayli topilmadi. Sozlamalardan .task faylini yuklang yoki tanlang."
            } else {
                "Local model file not found. Download or select a .task model in Settings."
            }
        }
        val sizeBytes = file.length()
        val head = ByteArray(256)
        val read = runCatching {
            FileInputStream(file).use { it.read(head) }
        }.getOrDefault(0).coerceAtLeast(0)
        val slice = head.copyOf(read)

        detectInvalidModelHeader(slice, file.name, isUz)?.let { return it }

        val minSizeBytes = 10L * 1024L * 1024L // 10 MB minimum for any real on-device LLM
        if (sizeBytes < minSizeBytes) {
            return if (isUz) {
                "Fayl hajmi juda kichik (${formatBytes(sizeBytes)}). Model to'liq yuklanmagan yoki noto'g'ri link ishlatilgan (haqiqiy .task model 150 MB+ bo'ladi)."
            } else {
                "Model file is too small (${formatBytes(sizeBytes)}). Download is incomplete or invalid (real .task models are 150 MB+)."
            }
        }

        // MediaPipe .task bundles are standard ZIP archives starting with PK\x03\x04
        if (file.name.lowercase(Locale.US).endsWith(".task")) {
            val isZip = slice.size >= 4 &&
                slice[0] == 0x50.toByte() && slice[1] == 0x4B.toByte() &&
                slice[2] == 0x03.toByte() && slice[3] == 0x04.toByte()
            if (!isZip) {
                return if (isUz) {
                    "Bu fayl haqiqiy MediaPipe .task arxivi emas (ZIP sarlavhasi yo'q). Boshqa formatdagi faylning nomi .task ga o'zgartirilgan yoki fayl buzilgan."
                } else {
                    "File is not a valid MediaPipe .task archive (missing ZIP header). It may be corrupted or a renamed .litertlm/.tflite/.gguf file."
                }
            }
        }
        return null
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

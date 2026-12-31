package com.phoneagent.app.data

import java.util.Locale

enum class ErrorRecoveryAction {
    RETRY_MESSAGE,
    OPEN_API_SETTINGS,
    OPEN_PERMISSIONS,
    SWITCH_TO_BACKUP
}

data class ErrorDiagnosis(
    val summary: String,
    val primaryAction: ErrorRecoveryAction,
    val secondaryAction: ErrorRecoveryAction? = null
) {
    fun actionLabel(action: ErrorRecoveryAction, isUz: Boolean, preferLocalBackup: Boolean = false): String =
        when (action) {
            ErrorRecoveryAction.RETRY_MESSAGE -> if (isUz) "🔁 Qayta urinish" else "🔁 Retry"
            ErrorRecoveryAction.OPEN_API_SETTINGS -> if (isUz) "⚙️ API sozlamalari" else "⚙️ API Settings"
            ErrorRecoveryAction.OPEN_PERMISSIONS -> if (isUz) "🛡 Ruxsatni yoqish" else "🛡 Enable Access"
            ErrorRecoveryAction.SWITCH_TO_BACKUP -> if (preferLocalBackup) {
                if (isUz) "📱 Lokal rejimga o'tish" else "📱 Switch to Local"
            } else {
                if (isUz) "🔄 Zaxira provayderga o'tish" else "🔄 Use Backup API"
            }
        }
}

/**
 * Classifies raw AI/network/system error messages into clear, user-friendly
 * Uzbek/English explanations with 1-tap recovery actions (v4.8).
 */
object ErrorRecoveryHelper {

    fun diagnose(
        rawError: String,
        isUz: Boolean,
        hasBackupApi: Boolean = false,
        hasLocalModel: Boolean = false
    ): ErrorDiagnosis {
        val lower = rawError.lowercase(Locale.US)

        // 1. Missing or invalid API key / auth error
        if (lower.contains("401") || lower.contains("403") ||
            lower.contains("api_key_invalid") || lower.contains("invalid api key") ||
            lower.contains("unauthorized") || lower.contains("api kalit") ||
            lower.contains("api key is missing") || lower.contains("no api key")
        ) {
            return ErrorDiagnosis(
                summary = if (isUz) {
                    "API kalit kiritilmagan yoki noto'g'ri. Sozlamalardan kalitni tekshiring."
                } else {
                    "API key is missing or invalid. Please check your key in Settings."
                },
                primaryAction = ErrorRecoveryAction.OPEN_API_SETTINGS,
                secondaryAction = if (hasBackupApi || hasLocalModel) ErrorRecoveryAction.SWITCH_TO_BACKUP else null
            )
        }

        // 2. Rate limit / quota exceeded
        if (lower.contains("429") || lower.contains("quota") ||
            lower.contains("rate limit") || lower.contains("resource_exhausted") ||
            lower.contains("too many requests") || lower.contains("limit")
        ) {
            val primary = if (hasBackupApi || hasLocalModel) {
                ErrorRecoveryAction.SWITCH_TO_BACKUP
            } else {
                ErrorRecoveryAction.OPEN_API_SETTINGS
            }
            return ErrorDiagnosis(
                summary = if (isUz) {
                    "API so'rovlar limiti tugadi. Zaxira provayderga o'ting yoki birozdan so'ng qayta urining."
                } else {
                    "API rate limit or quota reached. Switch to backup provider or retry shortly."
                },
                primaryAction = primary,
                secondaryAction = ErrorRecoveryAction.RETRY_MESSAGE
            )
        }

        // 3. Network / DNS / Timeout
        if (lower.contains("unknownhost") || lower.contains("unable to resolve host") ||
            lower.contains("sockettimeout") || lower.contains("timeout") ||
            lower.contains("timed out") || lower.contains("connectexception") ||
            lower.contains("failed to connect") || lower.contains("network") ||
            lower.contains("internet")
        ) {
            return ErrorDiagnosis(
                summary = if (isUz) {
                    "Internet aloqasi uzildi yoki server javob bermadi. Qayta urinib ko'ring."
                } else {
                    "Network connection failed or timed out. Check internet and retry."
                },
                primaryAction = ErrorRecoveryAction.RETRY_MESSAGE,
                secondaryAction = if (hasLocalModel) ErrorRecoveryAction.SWITCH_TO_BACKUP else null
            )
        }

        // 4. Accessibility / Notification permission needed
        if (lower.contains("accessibility") || lower.contains("maxsus imkoniyat") ||
            lower.contains("notification access") || lower.contains("bildirishnomalarga kirish") ||
            lower.contains("ruxsat")
        ) {
            return ErrorDiagnosis(
                summary = if (isUz) {
                    "Bu amal uchun kerakli tizim ruxsati o'chiq. Ruxsatlar bo'limidan yoqing."
                } else {
                    "Required Android permission is turned off. Enable it in Setup."
                },
                primaryAction = ErrorRecoveryAction.OPEN_PERMISSIONS,
                secondaryAction = ErrorRecoveryAction.RETRY_MESSAGE
            )
        }

        // 5. Local SLM / MediaPipe error
        if (lower.contains("mediapipe") || lower.contains("model is null") ||
            lower.contains("lokal model") || lower.contains("local model") ||
            lower.contains(".task") || lower.contains(".litertlm") || lower.contains(".gguf")
        ) {
            return ErrorDiagnosis(
                summary = if (isUz) {
                    "Lokal model fayli mos emas yoki topilmadi. Sozlamalardan Qwen 2.5 (.task) modelini tanlang."
                } else {
                    "Local model file is missing or incompatible. Pick a valid .task model in Settings."
                },
                primaryAction = ErrorRecoveryAction.OPEN_API_SETTINGS,
                secondaryAction = if (hasBackupApi) ErrorRecoveryAction.SWITCH_TO_BACKUP else null
            )
        }

        // 6. Generic fallback
        return ErrorDiagnosis(
            summary = if (isUz) {
                "Vaqtinchalik xatolik yuz berdi. Qayta urining yoki sozlamalarni tekshiring."
            } else {
                "A temporary error occurred. Try again or check your provider settings."
            },
            primaryAction = ErrorRecoveryAction.RETRY_MESSAGE,
            secondaryAction = ErrorRecoveryAction.OPEN_API_SETTINGS
        )
    }
}

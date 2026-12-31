package com.phoneagent.app.system

import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.StorageHygieneManager

enum class HealthStatus { OK, WARN, ACTION_NEEDED }

enum class HealthFixTarget {
    NONE,
    OPEN_SETTINGS_AI,
    OPEN_ACCESSIBILITY,
    REQUEST_MIC,
    OPEN_OVERLAY,
    OPEN_NOTIF_LISTENER,
    CLEAN_CACHE
}

data class HealthCheckItem(
    val id: String,
    val title: String,
    val detail: String,
    val status: HealthStatus,
    val fixTarget: HealthFixTarget = HealthFixTarget.NONE,
    val fixLabel: String = ""
)

data class SystemHealthReport(
    val scorePercent: Int,
    val summary: String,
    val items: List<HealthCheckItem>
) {
    val okCount: Int get() = items.count { it.status == HealthStatus.OK }
    val issueCount: Int get() = items.count { it.status != HealthStatus.OK }
}

data class SystemHealthInputs(
    val settings: AgentSettings,
    val accessibilityConnected: Boolean,
    val overlayGranted: Boolean,
    val micGranted: Boolean,
    val notificationListenerEnabled: Boolean,
    val batteryUnrestricted: Boolean,
    val storageCacheBytes: Long,
    val localModelReady: Boolean = false,
    val isUz: Boolean = true
)

/**
 * On-demand 1-tap System Health Check engine (v5.2).
 * Evaluates AI credentials/local model, permissions, voice readiness, and cache hygiene
 * with zero background battery usage.
 */
object SystemHealthChecker {
    private const val CACHE_WARN_THRESHOLD_BYTES = 15L * 1024L * 1024L // 15 MB

    fun evaluate(input: SystemHealthInputs): SystemHealthReport {
        val isUz = input.isUz
        val s = input.settings
        val items = mutableListOf<HealthCheckItem>()

        // 1. AI Engine readiness
        val hasCloudKey = s.apiKey.isNotBlank()
        val aiReady = when (s.aiMode) {
            AiMode.CLOUD_API -> hasCloudKey
            AiMode.LOCAL -> input.localModelReady
            AiMode.HYBRID_AUTO -> hasCloudKey || input.localModelReady
        }
        items += if (aiReady) {
            val detail = when (s.aiMode) {
                AiMode.CLOUD_API -> if (isUz) "${s.cloudProvider.name} (${s.cloudModelName}) tayyor" else "${s.cloudProvider.name} (${s.cloudModelName}) ready"
                AiMode.LOCAL -> if (isUz) "Lokal oflayn model tayyor" else "Local offline model ready"
                AiMode.HYBRID_AUTO -> if (isUz) "Gibrid rejim (${s.cloudModelName}) tayyor" else "Hybrid mode (${s.cloudModelName}) ready"
            }
            HealthCheckItem(
                id = "ai_engine",
                title = if (isUz) "AI Dvigateli" else "AI Engine",
                detail = detail,
                status = HealthStatus.OK
            )
        } else {
            HealthCheckItem(
                id = "ai_engine",
                title = if (isUz) "AI Dvigateli" else "AI Engine",
                detail = if (isUz) "Cloud API kaliti yoki Lokal .task model hali sozlanmagan."
                else "Cloud API key or Local .task model is not configured yet.",
                status = HealthStatus.ACTION_NEEDED,
                fixTarget = HealthFixTarget.OPEN_SETTINGS_AI,
                fixLabel = if (isUz) "Sozlash" else "Configure"
            )
        }

        // 2. Accessibility & Vision
        items += if (input.accessibilityConnected) {
            HealthCheckItem(
                id = "accessibility",
                title = if (isUz) "Ekran boshqaruvi (Accessibility)" else "Screen Control (Accessibility)",
                detail = if (isUz) "Ulangan — ekranni ko'rish va boshqarish faol." else "Connected — screen reading and actions active.",
                status = HealthStatus.OK
            )
        } else {
            HealthCheckItem(
                id = "accessibility",
                title = if (isUz) "Ekran boshqaruvi (Accessibility)" else "Screen Control (Accessibility)",
                detail = if (isUz) "O'chiq — chat ishlaydi, lekin ilovalarni boshqarish uchun yoqish kerak."
                else "Off — chat works, enable for cross-app phone control.",
                status = HealthStatus.WARN,
                fixTarget = HealthFixTarget.OPEN_ACCESSIBILITY,
                fixLabel = if (isUz) "Yoqish" else "Enable"
            )
        }

        // 3. Microphone & Voice
        items += if (input.micGranted) {
            HealthCheckItem(
                id = "microphone",
                title = if (isUz) "Mikrofon va Ovozli suhbat" else "Microphone & Live Voice",
                detail = if (isUz) "Ruxsat berilgan (${s.sttEngine.name} / ${s.ttsEngine.name})."
                else "Permission granted (${s.sttEngine.name} / ${s.ttsEngine.name}).",
                status = HealthStatus.OK
            )
        } else {
            HealthCheckItem(
                id = "microphone",
                title = if (isUz) "Mikrofon va Ovozli suhbat" else "Microphone & Live Voice",
                detail = if (isUz) "Ovozli buyruq va Hands-Free rejim uchun mikrofon ruxsati kerak."
                else "Microphone permission needed for voice commands & Hands-Free mode.",
                status = HealthStatus.WARN,
                fixTarget = HealthFixTarget.REQUEST_MIC,
                fixLabel = if (isUz) "Ruxsat berish" else "Grant"
            )
        }

        // 4. Overlay Bubble
        val overlayOk = input.overlayGranted || !s.floatingBubbleEnabled
        items += if (overlayOk) {
            HealthCheckItem(
                id = "overlay",
                title = if (isUz) "Suzuvchi yordamchi (Overlay)" else "Floating Bubble (Overlay)",
                detail = if (input.overlayGranted) {
                    if (isUz) "Tayyor" else "Ready"
                } else {
                    if (isUz) "Foydalanuvchi tomonidan o'chirilgan" else "Disabled by preference"
                },
                status = HealthStatus.OK
            )
        } else {
            HealthCheckItem(
                id = "overlay",
                title = if (isUz) "Suzuvchi yordamchi (Overlay)" else "Floating Bubble (Overlay)",
                detail = if (isUz) "Boshqa ilovalar ustida holat ko'rsatish uchun ruxsat kerak."
                else "Overlay permission needed to show task status over other apps.",
                status = HealthStatus.WARN,
                fixTarget = HealthFixTarget.OPEN_OVERLAY,
                fixLabel = if (isUz) "Yoqish" else "Enable"
            )
        }

        // 5. Notifications Digest
        items += if (input.notificationListenerEnabled) {
            HealthCheckItem(
                id = "notifications",
                title = if (isUz) "Bildirishnomalar xulosasi" else "Notification Digest",
                detail = if (isUz) "Faol — 1-bosishda xabarlar xulosasi va Kunlik xulosa tayyor."
                else "Active — 1-tap notification digest and daily briefing ready.",
                status = HealthStatus.OK
            )
        } else {
            HealthCheckItem(
                id = "notifications",
                title = if (isUz) "Bildirishnomalar xulosasi" else "Notification Digest",
                detail = if (isUz) "Ixtiyoriy: 🔔 Xabarlar va ☀️ Kunlik xulosa uchun yoqish mumkin."
                else "Optional: enable for 🔔 Notification Digest & ☀️ Daily Briefing.",
                status = HealthStatus.WARN,
                fixTarget = HealthFixTarget.OPEN_NOTIF_LISTENER,
                fixLabel = if (isUz) "Ochish" else "Open"
            )
        }

        // 6. Storage & Cache Hygiene
        val cachePretty = StorageHygieneManager.formatBytes(input.storageCacheBytes)
        items += if (input.storageCacheBytes <= CACHE_WARN_THRESHOLD_BYTES) {
            HealthCheckItem(
                id = "storage",
                title = if (isUz) "Xotira va Kesh gigiyenasi" else "Storage & Cache Hygiene",
                detail = if (isUz) "Yaxshi holatda ($cachePretty vaqtinchalik kesh)." else "Healthy ($cachePretty temporary cache).",
                status = HealthStatus.OK
            )
        } else {
            HealthCheckItem(
                id = "storage",
                title = if (isUz) "Xotira va Kesh gigiyenasi" else "Storage & Cache Hygiene",
                detail = if (isUz) "Kesh hajmi $cachePretty — 1 bosishda tozalash tavsiya etiladi."
                else "Cache size is $cachePretty — 1-tap cleanup recommended.",
                status = HealthStatus.WARN,
                fixTarget = HealthFixTarget.CLEAN_CACHE,
                fixLabel = if (isUz) "Tozalash" else "Clean"
            )
        }

        val totalPoints: Int = items.sumOf { item ->
            val pts: Int = when (item.status) {
                HealthStatus.OK -> 100
                HealthStatus.WARN -> 60
                HealthStatus.ACTION_NEEDED -> 0
            }
            pts
        }
        val score = if (items.isEmpty()) 100 else (totalPoints / items.size).coerceIn(0, 100)
        val summary = when {
            items.any { it.status == HealthStatus.ACTION_NEEDED } -> if (isUz) {
                "Asosiy AI sozlamasini yakunlash kerak ($score%)"
            } else {
                "Core AI setup needs attention ($score%)"
            }
            score == 100 -> if (isUz) {
                "Barcha tizimlar mukammal ishlamoqda ($score%)"
            } else {
                "All systems healthy and ready ($score%)"
            }
            else -> if (isUz) {
                "Ilova ishlashga tayyor, ${items.count { it.status != HealthStatus.OK }} ta ixtiyoriy tavsiya bor ($score%)"
            } else {
                "Ready to use with ${items.count { it.status != HealthStatus.OK }} optional recommendations ($score%)"
            }
        }

        return SystemHealthReport(
            scorePercent = score,
            summary = summary,
            items = items
        )
    }
}

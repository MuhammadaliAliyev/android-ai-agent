package com.phoneagent.app.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.phoneagent.app.MainActivity
import java.io.File

/**
 * Central v4.9 entry-point helpers for:
 * - Android text-selection toolbar (`ACTION_PROCESS_TEXT`) & `ACTION_SEND`
 * - Static Launcher Shortcuts & Home Screen Widget 2.0 quick actions
 * - Safe temporary camera snap URI creation via [FileProvider]
 */
object QuickEntryActions {
    const val EXTRA_QUICK_ACTION = "com.phoneagent.app.EXTRA_QUICK_ACTION"

    const val ACTION_LIVE_VOICE = "live_voice"
    const val ACTION_DAILY_BRIEF = "daily_brief"
    const val ACTION_NOTIF_DIGEST = "notif_digest"
    const val ACTION_SCREEN_QA = "screen_qa"

    private val KNOWN_ACTIONS = setOf(
        ACTION_LIVE_VOICE,
        ACTION_DAILY_BRIEF,
        ACTION_NOTIF_DIGEST,
        ACTION_SCREEN_QA
    )

    fun extractIncomingText(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                    ?.toString()
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            }
            else -> null
        }
    }

    fun extractQuickAction(intent: Intent?): String? {
        val raw = intent?.getStringExtra(EXTRA_QUICK_ACTION)?.trim() ?: return null
        return raw.takeIf { it in KNOWN_ACTIONS }
    }

    fun buildQuickActionIntent(context: Context, quickAction: String): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_QUICK_ACTION, quickAction)
        }
    }

    fun cameraCacheDir(context: Context): File =
        File(context.cacheDir, "camera").apply { mkdirs() }

    fun createCameraCaptureUri(context: Context): Pair<File, Uri> {
        val dir = cameraCacheDir(context)
        val file = File(dir, "snap_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }
}

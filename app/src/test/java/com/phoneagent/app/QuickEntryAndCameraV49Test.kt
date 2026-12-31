package com.phoneagent.app

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.data.StorageHygieneManager
import com.phoneagent.app.system.PhoneAgentWidgetProvider
import com.phoneagent.app.system.QuickEntryActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuickEntryAndCameraV49Test {

    @Test
    fun extractIncomingTextHandlesProcessTextAndSendIntents() {
        val processTextIntent = Intent(Intent.ACTION_PROCESS_TEXT).apply {
            putExtra(Intent.EXTRA_PROCESS_TEXT, "  Quantum computing overview  ")
        }
        assertEquals("Quantum computing overview", QuickEntryActions.extractIncomingText(processTextIntent))

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, "  https://example.com/news  ")
        }
        assertEquals("https://example.com/news", QuickEntryActions.extractIncomingText(sendIntent))

        val blankIntent = Intent(Intent.ACTION_PROCESS_TEXT).apply {
            putExtra(Intent.EXTRA_PROCESS_TEXT, "   ")
        }
        assertNull(QuickEntryActions.extractIncomingText(blankIntent))
        assertNull(QuickEntryActions.extractIncomingText(Intent(Intent.ACTION_MAIN)))
    }

    @Test
    fun extractQuickActionValidatesKnownShortcutsAndWidgetActions() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val briefIntent = QuickEntryActions.buildQuickActionIntent(ctx, QuickEntryActions.ACTION_DAILY_BRIEF)
        assertEquals(QuickEntryActions.ACTION_DAILY_BRIEF, QuickEntryActions.extractQuickAction(briefIntent))

        val voiceIntent = QuickEntryActions.buildQuickActionIntent(ctx, QuickEntryActions.ACTION_LIVE_VOICE)
        assertEquals(QuickEntryActions.ACTION_LIVE_VOICE, QuickEntryActions.extractQuickAction(voiceIntent))

        val unknownIntent = Intent(Intent.ACTION_MAIN).apply {
            putExtra(QuickEntryActions.EXTRA_QUICK_ACTION, "malicious_action")
        }
        assertNull(QuickEntryActions.extractQuickAction(unknownIntent))
    }

    @Test
    fun widget20BuildsRemoteViewsAndCameraCacheIsCleanedByHygieneManager() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val views = PhoneAgentWidgetProvider.buildRemoteViews(ctx)
        assertNotNull(views)

        val camDir = QuickEntryActions.cameraCacheDir(ctx)
        val snap = File(camDir, "snap_test.jpg").apply {
            writeBytes(ByteArray(3072) { 0x22 })
        }
        assertTrue(snap.exists())

        val before = StorageHygieneManager.inspectStorage(ctx)
        assertTrue(before.tempCacheBytes >= 3072L)

        val freed = StorageHygieneManager.clearAllCaches(ctx)
        assertTrue(freed >= 3072L)
        assertFalse(snap.exists())
    }
}

package com.phoneagent.app.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.RemoteViews
import com.phoneagent.app.MainActivity
import com.phoneagent.app.R
import com.phoneagent.app.overlay.OverlayHudService

/**
 * Home Screen Widget for 1-tap access to PhoneAgent chat and floating voice assistant.
 */
class PhoneAgentWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            val views = buildRemoteViews(context)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_BUBBLE) {
            if (Settings.canDrawOverlays(context)) {
                val action = if (OverlayHudService.isRunningService.value) {
                    OverlayHudService.ACTION_DISMISS_OVERLAY
                } else {
                    OverlayHudService.ACTION_SHOW_EXPANDED
                }
                OverlayHudService.sendAction(context, action)
            } else {
                val open = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(OverlayHudService.EXTRA_REQUEST_MIC, true)
                }
                context.startActivity(open)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_BUBBLE = "com.phoneagent.app.widget.ACTION_TOGGLE_BUBBLE"

        internal fun buildRemoteViews(context: Context): RemoteViews {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                4401,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val bubbleIntent = Intent(context, PhoneAgentWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_BUBBLE
            }
            val bubblePi = PendingIntent.getBroadcast(
                context,
                4402,
                bubbleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return RemoteViews(context.packageName, R.layout.widget_phoneagent).apply {
                setOnClickPendingIntent(R.id.widget_root, openAppPi)
                setOnClickPendingIntent(R.id.widget_btn_bubble, bubblePi)
                setTextViewText(
                    R.id.widget_status,
                    if (OverlayHudService.isRunningService.value) {
                        context.getString(R.string.widget_status_active)
                    } else {
                        context.getString(R.string.widget_status_ready)
                    }
                )
            }
        }
    }
}

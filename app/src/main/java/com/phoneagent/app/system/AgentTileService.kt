package com.phoneagent.app.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.phoneagent.app.overlay.OverlayHudService

/**
 * Quick Settings Tile to toggle the PhoneAgent floating mini-assistant bubble in 1 tap.
 */
class AgentTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launchSettingsAndCollapse(intent)
            return
        }

        val isActive = OverlayHudService.isRunningService.value
        val nextAction = if (isActive) {
            OverlayHudService.ACTION_DISMISS_OVERLAY
        } else {
            OverlayHudService.ACTION_PIN_BUBBLE
        }
        OverlayHudService.sendAction(this, nextAction)
        qsTile?.apply {
            state = if (isActive) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = if (isActive) "Off" else "Active"
            }
            updateTile()
        }
    }

    private fun refreshTileState() {
        val tile = qsTile ?: return
        val active = OverlayHudService.isRunningService.value
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "PhoneAgent"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) "Active" else "Off"
        }
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchSettingsAndCollapse(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                4301,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            startActivityAndCollapse(intent)
        }
    }
}

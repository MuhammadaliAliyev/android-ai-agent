package com.phoneagent.app.system

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.phoneagent.app.MainActivity
import com.phoneagent.app.overlay.OverlayHudService

class PhoneAgentVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        PhoneAgentVoiceInteractionSession(this)
}

class PhoneAgentVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        if (Settings.canDrawOverlays(context)) {
            OverlayHudService.sendAction(context, OverlayHudService.ACTION_SHOW_EXPANDED)
        } else {
            val open = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(OverlayHudService.EXTRA_REQUEST_MIC, true)
            }
            context.startActivity(open)
        }
        hide()
    }
}

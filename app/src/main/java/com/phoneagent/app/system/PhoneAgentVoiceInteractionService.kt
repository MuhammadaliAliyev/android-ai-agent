package com.phoneagent.app.system

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.voice.VoiceInteractionService

/**
 * Allows PhoneAgent AI to be selected as the device's Default Digital Assistant
 * (triggered via power-button long press or corner swipe).
 */
class PhoneAgentVoiceInteractionService : VoiceInteractionService() {

    companion object {
        fun isDefaultAssistant(context: Context): Boolean {
            val current = Settings.Secure.getString(context.contentResolver, "assistant")
                ?: Settings.Secure.getString(context.contentResolver, "voice_interaction_service")
                ?: return false
            val full = ComponentName(context, PhoneAgentVoiceInteractionService::class.java)
                .flattenToString()
            val short = ComponentName(context, PhoneAgentVoiceInteractionService::class.java)
                .flattenToShortString()
            return current.equals(full, ignoreCase = true) ||
                current.equals(short, ignoreCase = true) ||
                current.startsWith(context.packageName, ignoreCase = true)
        }
    }
}

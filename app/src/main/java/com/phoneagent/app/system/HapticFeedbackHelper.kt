package com.phoneagent.app.system

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Permission-free tactile haptic feedback helper (v5.0).
 * Uses Android's built-in [View.performHapticFeedback] constants so it respects system touch
 * feedback preferences and requires zero extra manifest permissions.
 */
object HapticFeedbackHelper {

    fun performTap(view: View?, enabled: Boolean) {
        if (!enabled || view == null) return
        runCatching {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    fun performConfirm(view: View?, enabled: Boolean) {
        if (!enabled || view == null) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        runCatching {
            view.performHapticFeedback(constant)
        }
    }

    fun performWarning(view: View?, enabled: Boolean) {
        if (!enabled || view == null) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        runCatching {
            view.performHapticFeedback(constant)
        }
    }
}

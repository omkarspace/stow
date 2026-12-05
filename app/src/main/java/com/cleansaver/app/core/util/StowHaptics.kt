package com.cleansaver.app.core.util

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Tailored tactile hardware haptic feedback cues:
 * - [tick]: subtle mechanical click on paste, chip toggles, tab switches
 * - [snap]: crisp confirmation detent on download start / format pick
 * - [successPulse]: double celebratory pulse when a download completes
 * - [reject]: sharp feedback on invalid URL or blocked action
 */
object StowHaptics {
    fun tick(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun snap(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(code)
    }

    fun successPulse(view: View) {
        snap(view)
        view.postDelayed({ tick(view) }, 75L)
    }

    fun reject(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }
}

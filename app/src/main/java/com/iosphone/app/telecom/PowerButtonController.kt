package com.iosphone.app.telecom

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import com.iosphone.app.data.AppSettings

/**
 * iOS-style side button logic shared by the accessibility service and the screen-state fallback.
 *
 * Ringing:  single press -> silence ringer + vibration (call keeps ringing)
 *           double press (<= 350 ms) -> decline
 *           press after the ringer was already silenced -> nothing (same as iPhone)
 * Active:   single press -> hang up, unless AppSettings.preventLockToEndCall is true
 *
 * Everything runs on the main thread.
 */
object PowerButtonController {
    const val DOUBLE_PRESS_MS = 350L

    /** A real power key event (from the accessibility service) was seen: the fallback must stay quiet. */
    @Volatile
    var keyEventsDelivered = false
        private set

    @Volatile
    var lastKeyEventAt = 0L
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var waitingForSecond = false

    private val singlePress = Runnable {
        waitingForSecond = false
        val ringing = CallManager.calls.firstOrNull { it.state == Call.STATE_RINGING } ?: return@Runnable
        if (CallManager.silencedCall !== ringing) CallManager.service?.silenceByUser()
    }

    fun markKeyEvent() {
        keyEventsDelivered = true
        lastKeyEventAt = SystemClock.uptimeMillis()
    }

    /** One physical press of the power button. */
    fun onPress() {
        if (!AppSettings.powerButtonEnabled) return
        handler.post { handlePress() }
    }

    private fun handlePress() {
        val ringing = CallManager.calls.firstOrNull { it.state == Call.STATE_RINGING }
        if (ringing != null) {
            if (waitingForSecond) {
                // Second press inside the window: decline, and never run the delayed "single press" action.
                handler.removeCallbacks(singlePress)
                waitingForSecond = false
                CallManager.reject(ringing)
            } else {
                waitingForSecond = true
                handler.postDelayed(singlePress, DOUBLE_PRESS_MS)
            }
            return
        }
        cancelPending()
        if (AppSettings.preventLockToEndCall) return
        val active = CallManager.calls.firstOrNull { it.state == Call.STATE_ACTIVE } ?: return
        CallManager.hangup(active)
    }

    fun cancelPending() {
        handler.removeCallbacks(singlePress)
        waitingForSecond = false
    }
}

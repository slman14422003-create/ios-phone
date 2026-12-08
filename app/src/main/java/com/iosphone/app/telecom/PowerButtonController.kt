package com.iosphone.app.telecom

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import com.iosphone.app.data.AppSettings

/**
 * iOS-style side button logic shared by the accessibility service and the screen-state fallback.
 *
 * Ringing:  first press -> silence ringer + vibration immediately (call keeps ringing)
 *           second press within DOUBLE_PRESS_MS -> decline
 *           press after the window closed -> starts a new window
 * Active:   single press -> hang up, unless AppSettings.preventLockToEndCall is true
 *
 * The window is deliberately wider than the system's own double-press gesture (flashlight / camera,
 * roughly 300-500 ms), so a relaxed double press declines the call without triggering the system gesture.
 *
 * Everything runs on the main thread.
 */
object PowerButtonController {
    const val DOUBLE_PRESS_MS = 800L

    /** A real power key event (from the accessibility service) was seen: the fallback must stay quiet. */
    @Volatile
    var keyEventsDelivered = false
        private set

    @Volatile
    var lastKeyEventAt = 0L
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var waitingForSecond = false
    private var firstPressAt = 0L

    private val closeWindow = Runnable { waitingForSecond = false }

    fun markKeyEvent() {
        keyEventsDelivered = true
        lastKeyEventAt = SystemClock.uptimeMillis()
    }

    /** True while a ringing call is waiting for the second press of a decline double press. */
    fun isSecondPressExpected(): Boolean {
        if (!AppSettings.powerButtonEnabled || !waitingForSecond) return false
        if (CallManager.calls.none { it.state == Call.STATE_RINGING }) return false
        return SystemClock.uptimeMillis() - firstPressAt <= DOUBLE_PRESS_MS
    }

    /** One physical press of the power button. */
    fun onPress() {
        if (!AppSettings.powerButtonEnabled) return
        if (Looper.myLooper() === Looper.getMainLooper()) handlePress() else handler.post { handlePress() }
    }

    private fun handlePress() {
        val ringing = CallManager.calls.firstOrNull { it.state == Call.STATE_RINGING }
        if (ringing != null) {
            val now = SystemClock.uptimeMillis()
            handler.removeCallbacks(closeWindow)
            if (waitingForSecond && now - firstPressAt <= DOUBLE_PRESS_MS) {
                waitingForSecond = false
                CallManager.reject(ringing)
            } else {
                waitingForSecond = true
                firstPressAt = now
                handler.postDelayed(closeWindow, DOUBLE_PRESS_MS)
                if (CallManager.silencedCall !== ringing) CallManager.service?.silenceByUser()
            }
            return
        }
        cancelPending()
        if (AppSettings.preventLockToEndCall) return
        val active = CallManager.calls.firstOrNull { it.state == Call.STATE_ACTIVE } ?: return
        CallManager.hangup(active)
    }

    fun cancelPending() {
        handler.removeCallbacks(closeWindow)
        waitingForSecond = false
    }
}

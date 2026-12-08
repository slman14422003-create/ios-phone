package com.iosphone.app.telecom

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.iosphone.app.data.AppSettings

/**
 * Primary way to see the hardware power button. Presses are passed through to the system so the screen still
 * locks and the power menu / assistant long-press keep working. The only press that is consumed is the second
 * press of a decline double press while a call is ringing, so the system's own double-press gesture
 * (flashlight / camera) never fires.
 */
class PowerButtonAccessibilityService : AccessibilityService() {
    private var downAt = 0L
    private var consuming = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppSettings.init(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_POWER) return false
        PowerButtonController.markKeyEvent()
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) {
                downAt = event.eventTime
                consuming = PowerButtonController.isSecondPressExpected()
            }
            KeyEvent.ACTION_UP -> {
                // Long press = power menu / assistant, not a "press" for call handling.
                if (downAt != 0L && event.eventTime - downAt < LONG_PRESS_MS) PowerButtonController.onPress()
                downAt = 0L
                val consumed = consuming
                consuming = false
                return consumed
            }
        }
        return consuming
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        private const val LONG_PRESS_MS = 450L

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val component = ComponentName(context, PowerButtonAccessibilityService::class.java)
            return enabled.split(':').any {
                it.equals(component.flattenToString(), ignoreCase = true) || it.equals(component.flattenToShortString(), ignoreCase = true)
            }
        }
    }
}

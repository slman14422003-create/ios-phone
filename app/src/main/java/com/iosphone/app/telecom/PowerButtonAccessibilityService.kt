package com.iosphone.app.telecom

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.iosphone.app.data.AppSettings

/**
 * Primary way to see the hardware power button. The key is never consumed (we return false), so the screen
 * still locks and the power menu / assistant long-press keep working exactly like the system does.
 */
class PowerButtonAccessibilityService : AccessibilityService() {
    private var downAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppSettings.init(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_POWER) return false
        PowerButtonController.markKeyEvent()
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) downAt = event.eventTime
            KeyEvent.ACTION_UP -> {
                // Long press = power menu / assistant, not a "press" for call handling.
                if (downAt != 0L && event.eventTime - downAt < LONG_PRESS_MS) PowerButtonController.onPress()
                downAt = 0L
            }
        }
        return false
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

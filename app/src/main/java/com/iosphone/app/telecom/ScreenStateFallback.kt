package com.iosphone.app.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.telecom.Call

/**
 * Fallback for OEM firmware that never delivers KEYCODE_POWER to accessibility services.
 * Every ACTION_SCREEN_OFF / ACTION_SCREEN_ON is treated as one press and PowerButtonController measures the
 * delta (PowerButtonController.DOUBLE_PRESS_MS) between consecutive ones, so "off, on" quickly after each other is a double press.
 *
 * Screen changes that are not the button are filtered out:
 *  - proximity sensor (phone at the ear turns the screen off/on by itself)
 *  - screen on caused by the incoming call itself
 *  - screen-off timeout: for an active call only presses made while the in-call screen was showing count; that
 *    screen keeps the display awake (FLAG_KEEP_SCREEN_ON), so a "screen off" there is a button, not a timeout
 * It is registered dynamically (these broadcasts cannot be declared in the manifest) by CallService, which
 * only lives while a call exists. It switches itself off for good once the accessibility service delivers keys.
 */
class ScreenStateFallback(private val context: Context) {
    private var started = false
    private var near = false
    private var lastProximityAt = 0L
    private var sensorManager: SensorManager? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onScreen(on = false)
                Intent.ACTION_SCREEN_ON -> onScreen(on = true)
            }
        }
    }

    private val proximity = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val sensor = event.sensor
            val isNear = event.values.firstOrNull()?.let { it < sensor.maximumRange && it < FAR_CM } ?: false
            if (isNear != near) {
                near = isNear
                lastProximityAt = SystemClock.uptimeMillis()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        sensorManager = context.getSystemService(SensorManager::class.java)?.also { sm ->
            sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sm.registerListener(proximity, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { context.unregisterReceiver(receiver) }
        sensorManager?.unregisterListener(proximity)
        sensorManager = null
    }

    private fun onScreen(on: Boolean) {
        if (PowerButtonController.keyEventsDelivered) return
        val now = SystemClock.uptimeMillis()
        if (near || now - lastProximityAt < PROXIMITY_GUARD_MS) return
        val ringing = CallManager.calls.firstOrNull { it.state == Call.STATE_RINGING }
        if (ringing != null) {
            // The incoming call wakes the screen by itself: not a press.
            if (now - CallManager.ringStartedAt < RING_WAKE_GUARD_MS) return
            PowerButtonController.onPress()
            return
        }
        // Active call: only "screen off" counts, and not when it is just the screen timeout.
        if (on) return
        if (CallManager.calls.none { it.state == Call.STATE_ACTIVE }) return
        val uiWasShowing = CallManager.uiVisible || now - CallManager.uiHiddenAt < UI_HIDE_GRACE_MS
        if (!uiWasShowing) return
        PowerButtonController.onPress()
    }

    private companion object {
        const val FAR_CM = 3f
        const val PROXIMITY_GUARD_MS = 900L
        const val RING_WAKE_GUARD_MS = 1500L
        const val UI_HIDE_GRACE_MS = 1500L
    }
}

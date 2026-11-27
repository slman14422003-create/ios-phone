package com.iosphone.app.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.os.Bundle
import android.net.Uri
import android.provider.CallLog
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.iosphone.app.InCallActivity
import com.iosphone.app.R
import com.iosphone.app.data.AppSettings
import com.iosphone.app.util.KeyFeedback
import com.iosphone.app.util.PhoneFormat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Suppress("DEPRECATION")
class CallService : InCallService() {
    private val main = Handler(Looper.getMainLooper())
    private var io: ExecutorService? = null
    private var flashing = false
    private var torchOn = false
    private var torchId: String? = null
    private var autoAnswer: Runnable? = null
    private var notifiedCall: Call? = null
    private val silenceToken = Any()
    private val blink = object : Runnable {
        override fun run() {
            torchOn = !torchOn
            setTorch(torchOn)
            main.postDelayed(this, 450)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        CallManager.service = this
        io = Executors.newFixedThreadPool(2)
        io?.execute { runCatching { SimManager.list(this) } }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(silenceToken)
        getSystemService(NotificationManager::class.java)?.cancel(ONGOING_ID)
        stopRingExtras()
        io?.shutdownNow()
        io = null
        ProximityLock.release()
        if (CallManager.service === this) CallManager.service = null
        super.onDestroy()
    }

    fun refreshProximity() {
        val inCall = CallManager.calls.any { it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING }
        val nearEar = CallManager.route == CallAudioState.ROUTE_EARPIECE || CallManager.route == CallAudioState.ROUTE_WIRED_HEADSET
        ProximityLock.update(this, inCall && nearEar)
    }

    override fun onCallAdded(call: Call) {
        CallManager.add(call)
        if (call.state == Call.STATE_RINGING) {
            showIncoming(call)
            handleRinging(call)
        } else {
            openUi()
        }
        syncOngoing()
    }

    override fun onCallRemoved(call: Call) {
        CallManager.remove(call)
        if (CallManager.calls.isEmpty()) CallManager.openOnActive = false
        syncOngoing()
        if (notifiedCall === call) notifiedCall = null
        syncIncoming()
        refreshProximity()
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        if (audioState != null) {
            CallManager.muted = audioState.isMuted
            CallManager.route = audioState.route
        }
        refreshProximity()
    }

    fun onStateEvent(state: Int) {
        syncOngoing()
        if (state == Call.STATE_ACTIVE && CallManager.openOnActive) {
            CallManager.openOnActive = false
            if (!CallManager.uiVisible) openUi()
        }
        if (state == Call.STATE_ACTIVE && AppSettings.vibrateOnAnswer) KeyFeedback.pulse(this, 70)
        if (state == Call.STATE_ACTIVE && AppSettings.boostEarpiece) boostEarpiece()
        if (state == Call.STATE_DISCONNECTED && AppSettings.vibrateOnEnd) KeyFeedback.pulse(this, 110)
        if (CallManager.calls.none { it.state == Call.STATE_RINGING }) stopRingExtras()
    }

    fun syncIncoming() {
        val next = CallManager.calls.firstOrNull { it.state == Call.STATE_RINGING }
        if (next == null) {
            stopRingExtras()
            cancelIncoming()
        } else if (next !== notifiedCall) {
            showIncoming(next)
        }
    }

    private fun handleRinging(call: Call) {
        val number = CallManager.info(call).number
        val worker = io
        val eligible = AppSettings.silenceUnknown &&
            worker != null &&
            checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED &&
            !isEmergency(call, number)
        if (!eligible || worker == null) {
            startRingExtras(call)
            return
        }
        worker.execute {
            val unknown = runCatching { isUnknownCaller(number) }.getOrDefault(false)
            main.post {
                if (call.state != Call.STATE_RINGING) return@post
                if (unknown) silence(call) else startRingExtras(call)
            }
        }
    }

    private fun isEmergency(call: Call, number: String): Boolean {
        val d = call.details
        if (d != null && (d.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
                d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))
        ) return true
        if (number.isEmpty()) return false
        val platform = runCatching { getSystemService(TelephonyManager::class.java).isEmergencyNumber(number) }.getOrDefault(false)
        return platform || runCatching { android.telephony.PhoneNumberUtils.isEmergencyNumber(number) }.getOrDefault(false)
    }

    private fun isUnknownCaller(number: String): Boolean {
        if (number.isEmpty()) return true
        if (ContactLookup.find(this, number).name != null) return false
        return !calledBefore(number)
    }

    private fun calledBefore(number: String): Boolean {
        val key = PhoneFormat.key(number)
        if (key.isEmpty()) return false
        val args = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, CallLog.Calls.TYPE + "=?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(CallLog.Calls.OUTGOING_TYPE.toString()))
            putInt(ContentResolver.QUERY_ARG_LIMIT, 1000)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(CallLog.Calls.DATE))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        }
        contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER), args, null)?.use { c ->
            while (c.moveToNext()) {
                if (PhoneFormat.key(c.getString(0).orEmpty()) == key) return true
            }
        }
        return false
    }

    private fun silence(call: Call) {
        stopRingExtras()
        val tm = getSystemService(TelecomManager::class.java) ?: return
        val attempt = Runnable {
            if (call.state == Call.STATE_RINGING) runCatching { tm.silenceRinger() }
        }
        attempt.run()
        main.postDelayed(attempt, silenceToken, 350L)
        main.postDelayed(attempt, silenceToken, 1000L)
    }

    private fun setTorch(on: Boolean) {
        runCatching {
            val cm = getSystemService(CameraManager::class.java)
            val id = torchId ?: cm.cameraIdList.firstOrNull {
                val c = cm.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }.also { torchId = it }
            if (id != null) cm.setTorchMode(id, on)
        }
    }

    private fun headsetConnected(): Boolean {
        val am = getSystemService(AudioManager::class.java)
        val types = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types }
    }

    private fun startRingExtras(call: Call) {
        stopRingExtras()
        if (AppSettings.flashOnRing) {
            flashing = true
            main.post(blink)
        }
        val seconds = AppSettings.autoAnswerSeconds
        if (seconds > 0 && headsetConnected()) {
            val r = Runnable { if (call.state == Call.STATE_RINGING) CallManager.answer(call) }
            autoAnswer = r
            main.postDelayed(r, seconds * 1000L)
        }
    }

    private fun stopRingExtras() {
        main.removeCallbacks(blink)
        autoAnswer?.let { main.removeCallbacks(it) }
        autoAnswer = null
        if (flashing) {
            flashing = false
            torchOn = false
            setTorch(false)
        }
    }

    private val nameCache = HashMap<String, String?>()

    fun syncOngoing() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val call = CallManager.ongoing()
        if (call == null) {
            nm.cancel(ONGOING_ID)
            return
        }
        val number = CallManager.info(call).number
        if (nameCache.containsKey(number)) {
            postOngoing(call, nameCache[number])
            return
        }
        postOngoing(call, null)
        val worker = io ?: return
        worker.execute {
            val name = runCatching { ContactLookup.find(this, number).name }.getOrNull()
            main.post {
                nameCache[number] = name
                if (CallManager.ongoing() === call) postOngoing(call, name)
            }
        }
    }

    private fun postOngoing(call: Call, contactName: String?) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (!ongoingChannelReady) {
            com.iosuite.core.SuiteNotif.ensureGroup(this)
            val channel = com.iosuite.core.SuiteNotif.inGroup(NotificationChannel(ONGOING_CHANNEL, getString(R.string.ongoing_channel), NotificationManager.IMPORTANCE_LOW))
            channel.setSound(null, null)
            channel.enableVibration(false)
            channel.setShowBadge(false)
            nm.createNotificationChannel(channel)
            ongoingChannelReady = true
        }
        val info = CallManager.info(call)
        val title = contactName ?: info.displayName ?: PhoneFormat.format(info.number).ifEmpty { getString(R.string.unknown) }
        val status = when (call.state) {
            Call.STATE_ACTIVE -> getString(R.string.ongoing_active)
            Call.STATE_HOLDING -> getString(R.string.ongoing_hold)
            else -> getString(R.string.ongoing_dialing)
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            this, 20,
            Intent(this, InCallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            flags,
        )
        val hangUp = PendingIntent.getBroadcast(
            this, 21,
            Intent(this, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_HANGUP),
            flags,
        )
        val active = call.state == Call.STATE_ACTIVE
        val builder = Notification.Builder(this, ONGOING_CHANNEL)
            .setSmallIcon(com.iosuite.core.SuiteNotif.smallIcon).setColor(com.iosuite.core.SuiteNotif.ACCENT)
            .setContentTitle(title)
            .setContentText(status)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setUsesChronometer(active)
            .setShowWhen(active)
            .addAction(Notification.Action.Builder(null, getString(R.string.end), hangUp).build())
        if (active) {
            val connected = info.connectTime
            builder.setWhen(if (connected > 0L) connected else System.currentTimeMillis())
        }
        nm.notify(ONGOING_ID, builder.build())
    }

    fun cancelIncoming() {
        notifiedCall = null
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    private fun openUi() {
        val intent = Intent(this, InCallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { startActivity(intent) }
    }

    private fun showIncoming(call: Call) {
        val number = CallManager.info(call).number
        if (AppSettings.incomingDisplay == 1) openUi()
        val bannerShown = AppSettings.incomingDisplay == 0 && CallManager.uiVisible &&
            CallManager.calls.any { it !== call && it.state != Call.STATE_RINGING }
        if (bannerShown) return
        val fallback = PhoneFormat.format(number).ifEmpty { getString(R.string.unknown) }
        val cached = ContactLookup.peek(this, number)
        postIncoming(call, cached?.name ?: fallback)
        val worker = io ?: return
        worker.execute {
            val info = cached ?: runCatching { ContactLookup.find(this, number) }.getOrNull()
            val photoBmp = photoBitmap(info?.photo)
            main.post {
                val name = info?.name
                val changed = name != null && name != (cached?.name ?: fallback)
                if (call.state == Call.STATE_RINGING && notifiedCall === call && (changed || photoBmp != null)) {
                    postIncoming(call, name ?: fallback, photoBmp)
                }
            }
        }
    }

    private fun photoIcon(photo: String?): Icon? = photoBitmap(photo)?.let { Icon.createWithBitmap(it) }

    private fun photoBitmap(photo: String?): android.graphics.Bitmap? {
        if (photo.isNullOrEmpty()) return null
        return runCatching {
            val uri = Uri.parse(photo)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 256 && bounds.outHeight / (sample * 2) >= 256) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    /** Round avatar for the banner: the contact photo, or the initials on the same blue-grey gradient as the app. */
    private fun avatarBitmap(name: String, photo: android.graphics.Bitmap?): android.graphics.Bitmap {
        val size = 160
        val out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val clip = android.graphics.Path().apply { addCircle(size / 2f, size / 2f, size / 2f, android.graphics.Path.Direction.CW) }
        c.clipPath(clip)
        if (photo != null) {
            val side = minOf(photo.width, photo.height)
            val src = android.graphics.Rect((photo.width - side) / 2, (photo.height - side) / 2, (photo.width + side) / 2, (photo.height + side) / 2)
            c.drawBitmap(photo, src, android.graphics.Rect(0, 0, size, size), paint)
        } else {
            paint.shader = android.graphics.LinearGradient(
                0f, 0f, 0f, size.toFloat(), 0xFF9BA3B8.toInt(), 0xFF6B7391.toInt(), android.graphics.Shader.TileMode.CLAMP,
            )
            c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
            paint.shader = null
            paint.color = 0xFFFFFFFF.toInt()
            paint.textAlign = android.graphics.Paint.Align.CENTER
            paint.textSize = size * 0.42f
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val initials = name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().toString() }
                .ifEmpty { "?" }
            c.drawText(initials, size / 2f, size / 2f - (paint.descent() + paint.ascent()) / 2f, paint)
        }
        return out
    }

    /** Earpiece / wired route only: raises the call volume to the device maximum when a call becomes active. */
    private fun boostEarpiece() {
        if (CallManager.route != CallAudioState.ROUTE_EARPIECE && CallManager.route != CallAudioState.ROUTE_WIRED_HEADSET) return
        runCatching {
            val am = getSystemService(AudioManager::class.java)
            am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0)
        }
    }

    private fun surfaceColor(): Int = AppSettings.notifColor or 0xFF000000.toInt()

    private fun postIncoming(call: Call, name: String, photo: android.graphics.Bitmap? = null) {
        if (call.state != Call.STATE_RINGING) return
        notifiedCall = call
        val nm = getSystemService(NotificationManager::class.java)
        if (!channelReady) {
            com.iosuite.core.SuiteNotif.ensureGroup(this)
            val channel = com.iosuite.core.SuiteNotif.inGroup(NotificationChannel(CHANNEL_ID, getString(R.string.incoming_channel), NotificationManager.IMPORTANCE_HIGH))
            channel.setSound(null, null)
            channel.enableVibration(false)
            nm.createNotificationChannel(channel)
            channelReady = true
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val uiFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, InCallActivity::class.java).addFlags(uiFlags), flags,
        )
        val answer = PendingIntent.getBroadcast(
            this, 1,
            Intent(this, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_ANSWER),
            flags,
        )
        val decline = PendingIntent.getBroadcast(
            this, 2,
            Intent(this, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_DECLINE),
            flags,
        )
        // iPhone-style banner: large caller name, "mobile", round red / green buttons.
        // Background = the colour chosen in settings; text colour follows its brightness, so the banner is readable
        // whatever the system theme (the old layout had fixed white text and no background of its own).
        val bg = surfaceColor()
        val dark = androidx.core.graphics.ColorUtils.calculateLuminance(bg) < 0.5
        val fg = if (dark) 0xFFFFFFFF.toInt() else 0xFF111111.toInt()
        val fgSoft = if (dark) 0xB3FFFFFF.toInt() else 0xB3111111.toInt()
        val banner = android.widget.RemoteViews(packageName, R.layout.notif_incoming).apply {
            setInt(R.id.root, "setBackgroundColor", bg)
            setTextViewText(R.id.title, name)
            setTextColor(R.id.title, fg)
            setTextViewText(R.id.subtitle, getString(R.string.mobile))
            setTextColor(R.id.subtitle, fgSoft)
            setImageViewBitmap(R.id.avatar, avatarBitmap(name, photo))
            setOnClickPendingIntent(R.id.decline, decline)
            setOnClickPendingIntent(R.id.answer, answer)
        }
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.iosuite.core.SuiteNotif.smallIcon).setColor(bg)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentTitle(name)
            .setContentText(getString(R.string.mobile))
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(banner)
            .setCustomHeadsUpContentView(banner)
            .setCustomBigContentView(banner)
            .build()
        nm.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val CHANNEL_ID = "incoming_calls"
        const val NOTIFICATION_ID = 4101
        const val ONGOING_ID = 4103
        const val ONGOING_CHANNEL = "ongoing_calls"

        @Volatile
        private var ongoingChannelReady = false

        @Volatile
        private var channelReady = false
    }
}

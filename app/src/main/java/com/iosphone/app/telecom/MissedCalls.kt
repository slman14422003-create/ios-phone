package com.iosphone.app.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.Person
import android.graphics.drawable.Icon
import com.iosuite.core.ContactCache
import com.iosuite.core.PhoneKey
import com.iosuite.core.SuiteBridge
import com.iosuite.core.SuiteNotif
import android.net.Uri
import android.provider.CallLog
import android.telecom.TelecomManager
import com.iosphone.app.MainActivity
import com.iosphone.app.R
import com.iosphone.app.util.PhoneFormat

/**
 * Missed-call notification owned by this app. Telecom sends SHOW_MISSED_CALLS_NOTIFICATION to the default dialer;
 * if nobody handles it the system posts its own notification, which opens the system dialer. Handling it here
 * keeps the tap inside this app (straight to the Missed filter).
 */
object MissedCalls {
    private const val CHANNEL = "missed_calls"
    const val NOTIFICATION_ID = 4102
    const val EXTRA_FILTER = "calls_filter"

    private class Unread(val count: Int, val number: String, val cachedName: String?, val single: Boolean, val time: Long)

    private fun state(context: Context) = context.getSharedPreferences("missed_state", Context.MODE_PRIVATE)

    private fun query(context: Context): Unread? {
        if (context.checkSelfPermission(android.Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return null
        var count = 0
        var number = ""
        var name: String? = null
        var single = true
        var time = 0L
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE),
                CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.IS_READ + "=0",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
                CallLog.Calls.DATE + " DESC",
            )?.use { c ->
                count = c.count
                var firstKey: String? = null
                while (c.moveToNext()) {
                    val n = c.getString(0).orEmpty()
                    val k = PhoneKey.of(n)
                    if (firstKey == null) {
                        firstKey = k
                        number = n
                        name = c.getString(1)?.takeIf { it.isNotBlank() }
                        time = c.getLong(2)
                    } else if (k != firstKey) {
                        single = false
                    }
                }
            }
        }
        return if (count > 0) Unread(count, number, name, single, time) else null
    }

    /**
     * [alert] is true only for a call that was just missed. Every other refresh (some calls were read, a peer
     * changed state) updates the notification silently: no sound, no vibration, no heads-up.
     */
    fun refresh(context: Context, fallbackNumber: String? = null, fallbackCount: Int = 0, alert: Boolean = false) {
        val app = context.applicationContext
        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        val unread = query(app)
        val count = unread?.count ?: fallbackCount
        if (count <= 0) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        val number = unread?.number?.ifBlank { null } ?: fallbackNumber.orEmpty()
        val name = unread?.cachedName
            ?: runCatching { ContactLookup.find(app, number).name }.getOrNull()
            ?: PhoneFormat.format(number).ifEmpty { app.getString(R.string.unknown) }
        state(app).edit().putString("last_key", "").apply()
                nm.cancel(NOTIFICATION_ID)
                return
            }
        }
        state(app).edit().putString("last_key", if (unread?.single == true) PhoneKey.of(number) else "").apply()
        SuiteNotif.ensureGroup(app)
        val channel = SuiteNotif.inGroup(NotificationChannel(CHANNEL, app.getString(R.string.missed_channel), NotificationManager.IMPORTANCE_HIGH))
        channel.setShowBadge(true)
        nm.createNotificationChannel(channel)

        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(
            app, 10,
            Intent(app, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setType(MainActivity.CALLS_TYPE)
                .putExtra(EXTRA_FILTER, 1)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            flags,
        )
        val dismissed = PendingIntent.getBroadcast(
            app, 11,
            Intent(app, CallActionReceiver::class.java).setAction(CallActionReceiver.ACTION_MISSED_DISMISSED),
            flags,
        )
        val text = if (count == 1) app.getString(R.string.missed_one) else app.getString(R.string.missed_many, count)
        val avatar = runCatching {
            val cache = ContactCache.get(app)
            cache.find(number)?.let { e -> cache.bitmap(e, 128)?.let { Icon.createWithBitmap(it) } }
        }.getOrNull()
        val caller = Person.Builder().setName(name).setKey(PhoneKey.of(number).ifEmpty { "unknown" })
            .apply { if (avatar != null) setIcon(avatar) }.build()
        val style = SuiteNotif.messagingStyle(
            SuiteNotif.me(app), caller,
            listOf(SuiteNotif.Line(text, unread?.time?.takeIf { it > 0 } ?: System.currentTimeMillis()))
        )
        val builder = Notification.Builder(app, CHANNEL)
            .setSmallIcon(SuiteNotif.smallIcon)
            .setColor(SuiteNotif.ACCENT)
            .setContentTitle(name)
            .setContentText(text)
            .setStyle(style)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setContentIntent(open)
            .setDeleteIntent(dismissed)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setShowWhen(true)
            .setNumber(count)
            .setBadgeIconType(Notification.BADGE_ICON_SMALL)
            .setWhen(unread?.time?.takeIf { it > 0 } ?: System.currentTimeMillis())
        if (number.isNotBlank()) {
            val callBack = PendingIntent.getBroadcast(
                app, 12,
                Intent(app, CallActionReceiver::class.java)
                    .setAction(CallActionReceiver.ACTION_CALL_BACK)
                    .putExtra(CallActionReceiver.EXTRA_NUMBER, number),
                flags,
            )
            val sms = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Messaging.installed(app)) sms.setPackage(Messaging.PACKAGE)
            val message = PendingIntent.getActivity(app, 13, sms, flags)
            builder.addAction(Notification.Action.Builder(null, app.getString(R.string.call_action), callBack).build())
            builder.addAction(Notification.Action.Builder(null, app.getString(R.string.send_message), message).build())
        }
        builder.setOnlyAlertOnce(!alert)
        if (!alert) builder.setSilent(true)
        nm.notify(NOTIFICATION_ID, builder.build())

        // Merge afterwards: our notification is already on screen. If Messages (same suite, signature-checked) has a
        // conversation notification for this number it folds the call in and answers OK; only then ours is removed,
        // so there is never a gap and never two notifications for the same call.
        if (unread != null && unread.single && number.isNotBlank() && SuiteBridge.peerReady(app, SuiteBridge.PKG_MESSAGES)) {
            val merged = SuiteBridge.sendOrdered(app, SuiteBridge.PKG_MESSAGES, SuiteBridge.ACTION_MISSED_CALL) {
                putExtra(SuiteBridge.EXTRA_NUMBER, number)
                putExtra(SuiteBridge.EXTRA_COUNT, count)
                putExtra(SuiteBridge.EXTRA_TIME, unread.time)
                putExtra(SuiteBridge.EXTRA_NAME, name)
            }
            if (merged) {
                state(app).edit().putString("last_key", "").apply()
                nm.cancel(NOTIFICATION_ID)
            }
        }
    }

    /** Marks missed calls as seen (call log + system badge) and removes the notification. */
    fun clear(context: Context) {
        val app = context.applicationContext
        app.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        // Read-state sync: Messages drops the missed-call line from its merged notification.
        SuiteBridge.send(app, SuiteBridge.PKG_MESSAGES, SuiteBridge.ACTION_READ_STATE) {
            putExtra(SuiteBridge.EXTRA_KIND, SuiteBridge.KIND_MISSED_ALL_READ)
        }
        runCatching {
            if (app.checkSelfPermission(android.Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED) {
                val values = ContentValues().apply {
                    put(CallLog.Calls.IS_READ, 1)
                    put(CallLog.Calls.NEW, 0)
                }
                app.contentResolver.update(
                    CallLog.Calls.CONTENT_URI,
                    values,
                    CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.IS_READ + "=0",
                    arrayOf(CallLog.Calls.MISSED_TYPE.toString()),
                )
            }
        }
        runCatching { app.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
    }

    fun callBack(context: Context, number: String) {
        runCatching {
            context.getSystemService(TelecomManager::class.java)?.placeCall(Uri.fromParts("tel", number, null), null)
        }
    }

    /** Messages told us the conversation (with its merged missed call) was read or dismissed: mark that number's calls read. */
    fun markNumberRead(context: Context, number: String) {
        val app = context.applicationContext
        val key = PhoneKey.of(number)
        runCatching {
            if (app.checkSelfPermission(android.Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return@runCatching
            val ids = ArrayList<Long>()
            app.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER),
                CallLog.Calls.TYPE + "=? AND " + CallLog.Calls.IS_READ + "=0",
                arrayOf(CallLog.Calls.MISSED_TYPE.toString()), null
            )?.use { c -> while (c.moveToNext()) if (PhoneKey.of(c.getString(1).orEmpty()) == key) ids += c.getLong(0) }
            ids.chunked(200).forEach { chunk ->
                val values = ContentValues().apply {
                    put(CallLog.Calls.IS_READ, 1)
                    put(CallLog.Calls.NEW, 0)
                }
                app.contentResolver.update(
                    CallLog.Calls.CONTENT_URI, values,
                    CallLog.Calls._ID + " IN (" + chunk.joinToString(",") + ")", null
                )
            }
        }
        refresh(app)
        if (query(app) == null) runCatching { app.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
        com.iosphone.app.data.AppData.shared.invalidateCalls()
    }

    /** Messages merged this number's missed call into its own notification: drop ours if it shows that number. */
    fun onAbsorbed(context: Context, number: String) {
        val app = context.applicationContext
        if (state(app).getString("last_key", "") == PhoneKey.of(number)) {
            app.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }
}

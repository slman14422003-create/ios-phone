package com.iosphone.app.telecom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager

class SimInfo(
    val handle: PhoneAccountHandle,
    val slot: Int,
    val label: String,
    val number: String?,
    val subId: Int = -1,
) {
    /** Same per-slot colors as the Messages app, so a SIM looks identical in both apps. */
    val color: Long get() = PALETTE[slot.coerceAtLeast(0) % PALETTE.size]
    val id: String get() = handle.componentName.flattenToString() + "/" + handle.id
}

private val PALETTE = longArrayOf(0xFFFF9500, 0xFFAF52DE, 0xFF5AC8FA, 0xFFFF2D55, 0xFF5856D6, 0xFF8E8E93)

object SimManager {
    @Volatile private var cache: List<SimInfo>? = null
    @Volatile private var cachedAt = 0L
    private val refreshing = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var listening = false

    /**
     * Telephony lookups are several binder calls per SIM. The list is served from memory and refreshed in the
     * background (the system also tells us when a SIM is added or removed), so tapping call or opening the SIM
     * menu never waits for them. Only the very first call, or an empty list (permission or SIM may appear), is
     * read on the calling thread.
     */
    fun list(context: Context): List<SimInfo> {
        val now = android.os.SystemClock.elapsedRealtime()
        val held = cache
        if (held != null) {
            if (held.isEmpty()) {
                if (now - cachedAt > 3_000L) return load(context)
            } else if (now - cachedAt > STALE_MS) {
                refreshAsync(context)
            }
            return held
        }
        return load(context)
    }

    /** Called at start-up: reads the SIMs off the main thread and keeps them current. */
    fun warm(context: Context) {
        listen(context.applicationContext)
        refreshAsync(context.applicationContext)
    }

    /** The cached list is out of date (a SIM changed): the next [list] returns it and refreshes in the background. */
    fun invalidate() {
        cachedAt = 0L
    }

    private fun load(context: Context): List<SimInfo> {
        val fresh = query(context)
        cache = fresh
        cachedAt = android.os.SystemClock.elapsedRealtime()
        listen(context.applicationContext)
        return fresh
    }

    private fun refreshAsync(context: Context) {
        if (!refreshing.compareAndSet(false, true)) return
        val app = context.applicationContext
        Thread {
            try {
                load(app)
            } finally {
                refreshing.set(false)
            }
        }.start()
    }

    private fun listen(app: Context) {
        if (listening) return
        if (app.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        listening = true
        runCatching {
            val sm = app.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            sm.addOnSubscriptionsChangedListener(
                java.util.concurrent.Executors.newSingleThreadExecutor(),
                object : SubscriptionManager.OnSubscriptionsChangedListener() {
                    override fun onSubscriptionsChanged() {
                        refreshing.set(false)
                        refreshAsync(app)
                    }
                },
            )
        }.onFailure { listening = false }
    }

    private const val STALE_MS = 5 * 60_000L

    private fun query(context: Context): List<SimInfo> {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            val result = ArrayList<SimInfo>()
            tm.callCapablePhoneAccounts.forEachIndexed { index, handle ->
                val account = tm.getPhoneAccount(handle) ?: return@forEachIndexed
                if (!account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)) return@forEachIndexed
                val subId = runCatching { telephony.getSubscriptionId(handle) }.getOrDefault(-1)
                val sub = runCatching { sm.getActiveSubscriptionInfo(subId) }.getOrNull()
                val slot = sub?.simSlotIndex?.takeIf { it >= 0 } ?: index
                val label = sub?.displayName?.toString()?.takeIf { it.isNotBlank() }
                    ?: account.label?.toString()?.takeIf { it.isNotBlank() }
                    ?: "SIM ${slot + 1}"
                val number = account.address?.schemeSpecificPart?.takeIf { it.isNotBlank() }
                    ?: sub?.number?.takeIf { it.isNotBlank() }
                result.add(SimInfo(handle, slot, label, number, subId))
            }
            result.sortedBy { it.slot }
        }.getOrDefault(emptyList())
    }

    fun find(sims: List<SimInfo>, id: String): SimInfo? = if (id.isEmpty()) null else sims.firstOrNull { it.id == id }
}

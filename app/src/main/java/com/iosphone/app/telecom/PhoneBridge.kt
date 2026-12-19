package com.iosphone.app.telecom

import android.content.Context
import com.iosuite.core.SuiteBridge

/** Messages -> Phone: read-state changes and "the missed call now lives in a Messages notification". */
object PhoneBridge : SuiteBridge.Handler {
    override fun onReadState(context: Context, kind: String, number: String?) {
        if (kind == SuiteBridge.KIND_MISSED_READ && !number.isNullOrBlank()) MissedCalls.markNumberRead(context, number)
    }

    override fun onAbsorbed(context: Context, number: String) {
        MissedCalls.onAbsorbed(context, number)
    }

    override fun onContactsChanged(context: Context) {
        com.iosuite.core.ContactCache.get(context).syncNow()
    }
}

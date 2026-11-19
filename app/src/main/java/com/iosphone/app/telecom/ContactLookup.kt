package com.iosphone.app.telecom

import android.content.Context
import com.iosuite.core.ContactCache

class LookupInfo(val name: String?, val photo: String?, val fullPhoto: String? = null)

/** Number -> contact, served by the shared on-disk contact cache (core); the provider is only queried by its delta sync. */
object ContactLookup {
    fun find(context: Context, number: String): LookupInfo {
        if (number.isEmpty()) return LookupInfo(null, null)
        val e = runCatching { ContactCache.get(context).find(number) }.getOrNull() ?: return LookupInfo(null, null)
        return LookupInfo(e.name, e.thumb, e.photo)
    }

    /** Memory-only variant, safe on the main thread. */
    fun peek(context: Context, number: String): LookupInfo? =
        ContactCache.get(context).peek(number)?.let { LookupInfo(it.name, it.thumb, it.photo) }
}

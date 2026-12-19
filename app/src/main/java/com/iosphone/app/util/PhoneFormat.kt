package com.iosphone.app.util

import android.telephony.PhoneNumberUtils
import java.util.Locale

object PhoneFormat {
    // formatNumber (libphonenumber) is expensive and the call log asks for the same numbers on every scroll.
    private val formatCache = android.util.LruCache<String, String>(1024)
    private val keyCache = android.util.LruCache<String, String>(2048)

    fun format(raw: String): String {
        if (raw.isEmpty()) return raw
        if (raw.any { it == '*' || it == '#' } && raw.length < 4) return raw
        val country = Locale.getDefault().country
        val cacheKey = country + "|" + raw
        formatCache.get(cacheKey)?.let { return it }
        val formatted = PhoneNumberUtils.formatNumber(raw, country) ?: raw
        formatCache.put(cacheKey, formatted)
        return formatted
    }

    fun key(raw: String): String {
        if (raw.isEmpty()) return raw
        keyCache.get(raw)?.let { return it }
        val k = raw.filter { it.isDigit() }.takeLast(9)
        keyCache.put(raw, k)
        return k
    }

    fun digits(raw: String): String = raw.filter { it.isDigit() || it == '+' }
}

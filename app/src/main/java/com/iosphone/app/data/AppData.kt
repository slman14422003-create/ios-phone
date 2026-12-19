package com.iosphone.app.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.CallLog
import android.provider.ContactsContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iosphone.app.util.PhoneFormat
import com.iosuite.core.ContactCache

class AppData {
    private val lock = Mutex()

    var contacts by mutableStateOf<List<Contact>>(emptyList())
        private set
    var calls by mutableStateOf<List<CallEntry>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    val missedUnread: Int
        get() = calls.count { it.isUnreadMissed }
    var version by mutableIntStateOf(0)
        private set
    var callsVersion by mutableIntStateOf(0)
        private set
    /** Bumped when the address book changed: only the changed contacts are re-read (see [refreshContacts]). */
    var contactsVersion by mutableIntStateOf(0)
        private set
    var resumeCount by mutableIntStateOf(0)
        private set

    /** Filter requested from outside (e.g. the missed-call notification); CallsScreen consumes it. */
    var pendingFilter by mutableIntStateOf(-1)

    // State-backed so rows that call contactFor()/contactById() recompose when a contact is edited.
    private var index by mutableStateOf<Map<String, Contact>>(emptyMap())
    private var idIndex by mutableStateOf<Map<Long, Contact>>(emptyMap())
    private var lastContactsRefresh = 0L
    private var contactsStamp = 0L
    private var lastRefreshStart = 0L

    /**
     * Address-book changes waiting to be applied: ids reported by the shared ContactCache (one observer per process,
     * one debounce window) or by local edits. [refreshContacts] consumes them; a failed run puts them back.
     */
    private val pendingLock = Any()
    private val pendingTouched = HashSet<Long>()
    private val pendingDeleted = HashSet<Long>()
    private var pendingScan = false
    private var retries = 0
    private var suspectEmpty = false

    private class Pending(val touched: Set<Long>, val deleted: Set<Long>, val scan: Boolean)
    private var grantMask = -1
    @Volatile private var benchSeeded = false

    /** Macrobenchmark only: synthetic contacts and call log that no refresh overwrites. */
    fun seedBenchmark(n: Int) {
        benchSeeded = true
        val now = System.currentTimeMillis()
        val c = List(n) { i ->
            Contact(
                i + 1L, null, "Contact %04d".format(i), "Contact", "%04d".format(i), "", i % 11 == 0, null, null,
                listOf(ContactPhone("+96655%07d".format(i), "mobile")), emptyList(), "",
            )
        }
        val l = List(n) { i ->
            CallEntry(i + 1L, "+96655%07d".format(i), "Contact %04d".format(i), if (i % 5 == 0) CallLog.Calls.MISSED_TYPE else CallLog.Calls.INCOMING_TYPE, now - i * 60_000L, 30L, i % 10 != 0)
        }
        val map = HashMap<String, Contact>()
        for (ct in c) for (p in ct.phones) map.putIfAbsent(PhoneFormat.key(p.number), ct)
        index = map
        idIndex = c.associateBy { it.id }
        contacts = c
        calls = l
        loaded = true
    }

    /** Contacts and call log both changed (permissions, first load). */
    fun invalidate() {
        version++
    }

    /**
     * Address book changed: delta reload of the changed contacts only; the call log is not touched. With [ids] only
     * those contacts are re-read; without ids the address book is compared by timestamp (safety net).
     */
    fun invalidateContacts(vararg ids: Long) {
        synchronized(pendingLock) {
            if (ids.isEmpty()) pendingScan = true else pendingTouched += ids.toList()
        }
        contactsVersion++
    }

    /** Called on the main thread by [ContactCache] after it synced a real change (ids already known: no scan). */
    fun onCacheDelta(d: ContactCache.Delta) {
        if (d.full) {
            // The mirror was rebuilt from scratch: compare this app's own list with the provider.
            invalidateContacts()
            return
        }
        synchronized(pendingLock) {
            pendingTouched += d.touched
            pendingDeleted += d.deleted
        }
        contactsVersion++
    }

    /** Guard: compares the list with the provider (timestamps and names) without waking the UI when nothing differs. */
    suspend fun guardCheck(context: Context) {
        if (benchSeeded || !loaded) return
        synchronized(pendingLock) { pendingScan = true }
        refreshContacts(context)
    }

    private fun takePending(): Pending = synchronized(pendingLock) {
        Pending(HashSet(pendingTouched), HashSet(pendingDeleted), pendingScan).also {
            pendingTouched.clear()
            pendingDeleted.clear()
            pendingScan = false
        }
    }

    private fun requeue(p: Pending) = synchronized(pendingLock) {
        pendingTouched += p.touched
        pendingDeleted += p.deleted
        if (p.scan) pendingScan = true
    }

    /** Quiet retry after a temporary provider failure: 3 s, 6 s, 12 s, then the next resume / change takes over. */
    private fun scheduleRetry(full: Boolean) {
        if (retries >= 3) return
        val wait = 3_000L shl retries
        retries++
        scope.launch {
            delay(wait)
            if (full) version++ else contactsVersion++
        }
    }

    @Volatile private var contactsAuthoritative = false

    /** The call log keeps the name a number had when the call happened: once the address book is known, only it decides. */
    private fun fixNames(list: List<CallEntry>): List<CallEntry> {
        if (!contactsAuthoritative) return list
        return list.map { e -> if (e.name != null && index[PhoneFormat.key(e.number)] == null) e.copy(name = null) else e }
    }

    @Volatile private var callsStamp = 0L

    /** Call log guard: the log row is often written a moment after the call ends; re-read it as soon as it differs. */
    suspend fun guardCalls(context: Context) {
        if (benchSeeded || !loaded) return
        if (!granted(context, Manifest.permission.READ_CALL_LOG)) return
        val s = runCatching { CallLogRepository.stamp(context) }.getOrNull() ?: return
        if (s != callsStamp) {
            callsStamp = s
            refreshCalls(context)
        }
    }

    /** Only the call log changed: cheap reload, contacts untouched. */
    fun invalidateCalls() {
        callsVersion++
    }

    fun onResume(context: Context) {
        resumeCount++
        val mask = grantMask(context)
        if (grantMask == -1) {
            grantMask = mask
            return
        }
        // The call log is small and changes while the app is in the background; always re-read it.
        callsVersion++
        val staleContacts = SystemClock.elapsedRealtime() - lastContactsRefresh > 1_500L
        if (mask != grantMask) version++ else if (staleContacts) invalidateContacts()
    }

    /** Reloads the call log only. A request made while another refresh was already running is coalesced. */
    suspend fun refreshCalls(context: Context) {
        if (benchSeeded) return
        val requested = SystemClock.elapsedRealtime()
        lock.withLock {
            if (loaded && lastRefreshStart >= requested) return
            val l = if (granted(context, Manifest.permission.READ_CALL_LOG)) {
                runCatching { CallLogRepository.load(context) }.getOrDefault(calls)
            } else {
                emptyList()
            }
            val fixed = withContext(Dispatchers.Default) { fixNames(l) }
            if (fixed != calls) calls = fixed
        }
    }

    suspend fun refresh(context: Context) {
        if (benchSeeded) return
        val requested = SystemClock.elapsedRealtime()
        lock.withLock {
            // A refresh that started after this request was made already covers it.
            if (loaded && lastRefreshStart >= requested) return
            lastRefreshStart = SystemClock.elapsedRealtime()
            grantMask = grantMask(context)
            val canContacts = granted(context, Manifest.permission.READ_CONTACTS)
            val canCalls = granted(context, Manifest.permission.READ_CALL_LOG)
            val stampBefore = if (canContacts) ContactsRepository.newestStamp(context) else 0L
            var contactsFailed = false
            val (c, l) = coroutineScope {
                val cd = async {
                    if (canContacts) {
                        // A temporary failure keeps the list we already show (the repository throws instead of
                        // answering "empty" when the provider does not respond).
                        runCatching { ContactsRepository.load(context) }
                            .onFailure { contactsFailed = true }
                            .getOrDefault(contacts)
                    } else {
                        emptyList()
                    }
                }
                val ld = async {
                    if (canCalls) runCatching { CallLogRepository.load(context) }.getOrDefault(calls) else emptyList()
                }
                cd.await() to ld.await()
            }
            val contactsChanged = withContext(Dispatchers.Default) { c != contacts }
            contactsAuthoritative = canContacts && !contactsFailed
            if (contactsChanged) {
                val newIndex = withContext(Dispatchers.Default) {
                    val map = HashMap<String, Contact>()
                    for (ct in c) for (p in ct.phones) map.putIfAbsent(PhoneFormat.key(p.number), ct)
                    map
                }
                val newIdIndex = withContext(Dispatchers.Default) { c.associateBy { it.id } }
                index = newIndex
                idIndex = newIdIndex
                contacts = c
            }
            val callsFixed = withContext(Dispatchers.Default) { fixNames(l) }
            if (callsFixed != calls) calls = callsFixed
            if (contactsFailed) {
                scheduleRetry(full = true)
            } else {
                retries = 0
                contactsStamp = stampBefore
                lastContactsRefresh = SystemClock.elapsedRealtime()
            }
            loaded = true
        }
    }

    /**
     * Delta reload: re-reads only the contacts that changed, drops deleted ones, keeps the rest of the list (and the
     * whole call log) as is. The ids normally come from the shared ContactCache (no provider scan at all); a
     * timestamp scan is only the safety net (stale resume, local edits without ids). A temporary failure keeps the
     * current list, puts the pending ids back and retries quietly. Falls back to a full load when more than 300
     * contacts changed (first sync after a restore, account sync).
     */
    suspend fun refreshContacts(context: Context) {
        if (benchSeeded) return
        if (!loaded) { refresh(context); return }
        if (!granted(context, Manifest.permission.READ_CONTACTS)) return
        lock.withLock {
            val p = takePending()
            val current = contacts
            try {
                val touched = HashSet(p.touched)
                val gone = HashSet(p.deleted)
                var stamp = contactsStamp
                if (p.scan) {
                    val newest = ContactsRepository.newestStamp(context)
                    val (changed, live) = ContactsRepository.changes(
                        context, contactsStamp, current.associate { it.id to it.name }
                    )
                    // An empty answer for a non-empty address book is suspicious (sync in progress): ask once more.
                    if (live.isEmpty() && current.isNotEmpty() && !suspectEmpty) {
                        suspectEmpty = true
                        throw IllegalStateException("empty address book answer")
                    }
                    suspectEmpty = false
                    touched += changed
                    current.forEach { if (it.id !in live) gone += it.id }
                    stamp = maxOf(stamp, newest)
                }
                if (touched.isEmpty() && gone.isEmpty()) {
                    contactsStamp = maxOf(contactsStamp, stamp)
                    retries = 0
                    return
                }
                val next = withContext(Dispatchers.Default) {
                    if (touched.size > 300) null
                    else {
                        val fresh = ContactsRepository.load(context, touched)
                        ContactsRepository.sorted(current.filter { it.id !in gone && it.id !in touched } + fresh)
                    }
                } ?: ContactsRepository.load(context)
                if (next != current) {
                    val newIndex = withContext(Dispatchers.Default) {
                        val map = HashMap<String, Contact>()
                        for (ct in next) for (ph in ct.phones) map.putIfAbsent(PhoneFormat.key(ph.number), ct)
                        map
                    }
                    index = newIndex
                    idIndex = next.associateBy { it.id }
                    contacts = next
                    val renamed = fixNames(calls)
                    if (renamed != calls) calls = renamed
                }
                contactsStamp = maxOf(contactsStamp, stamp)
                lastContactsRefresh = SystemClock.elapsedRealtime()
                retries = 0
            } catch (e: Throwable) {
                requeue(p) // nothing was applied: keep the list, keep the ids
                if (e is CancellationException) throw e
                scheduleRetry(full = false)
            }
        }
    }

    companion object {
        val shared = AppData()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun warm(context: Context) {
            val app = context.applicationContext
            if (!shared.loaded) scope.launch { runCatching { shared.refresh(app) } }
        }
    }

    fun contactFor(number: String): Contact? = if (number.isEmpty()) null else index[PhoneFormat.key(number)]

    fun contactById(id: Long): Contact? = idIndex[id]

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun grantMask(context: Context): Int {
        var mask = 0
        arrayOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_PHONE_STATE,
        ).forEachIndexed { i, p -> if (granted(context, p)) mask = mask or (1 shl i) }
        return mask
    }
}

val LocalAppData = staticCompositionLocalOf<AppData> { error("AppData missing") }

@Composable
fun rememberAppData(): AppData {
    val context = LocalContext.current
    val data = AppData.shared
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) data.onResume(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        val pendingCalls = Runnable { data.invalidateCalls() }
        val callsObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.removeCallbacks(pendingCalls)
                handler.postDelayed(pendingCalls, 100)
            }
        }
        val resolver = context.contentResolver
        runCatching { resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, callsObserver) }
        onDispose {
            handler.removeCallbacks(pendingCalls)
            runCatching { resolver.unregisterContentObserver(callsObserver) }
        }
    }
    LaunchedEffect(data.version) { data.refresh(context) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                // ContactCache already watches the provider and reports changes; this scan is only a safety net.
                kotlinx.coroutines.delay(45_000L)
                runCatching { data.guardCheck(context) }
            }
        }
    }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                runCatching { data.guardCalls(context) }
                // The call-log observer reacts at once; this poll only catches a row written late after a call.
                kotlinx.coroutines.delay(3_000L)
            }
        }
    }
    LaunchedEffect(data.contactsVersion) { if (data.loaded && data.contactsVersion > 0) data.refreshContacts(context) }
    LaunchedEffect(data.callsVersion) { if (data.loaded) data.refreshCalls(context) }
    return data
}

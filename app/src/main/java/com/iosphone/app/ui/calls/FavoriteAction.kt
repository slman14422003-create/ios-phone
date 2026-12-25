package com.iosphone.app.ui.calls

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.data.Contact
import com.iosphone.app.telecom.Messaging
import com.iosphone.app.ui.common.IosIcons
import com.iosphone.app.ui.common.rememberCaller
import com.iosphone.app.util.PhoneFormat
import com.iosuite.core.ContactPrefs

class FavoriteTarget(val action: String, val value: String)

fun favoriteTarget(context: Context, c: Contact): FavoriteTarget {
    val saved = ContactPrefs.favorite(context, c.id)
    if (saved != null) {
        val valid = if (saved.action == ContactPrefs.MAIL) {
            c.emails.any { it.address == saved.value }
        } else {
            c.phones.any { PhoneFormat.key(it.number) == PhoneFormat.key(saved.value) }
        }
        if (valid) return FavoriteTarget(saved.action, saved.value)
    }
    return FavoriteTarget(ContactPrefs.CALL, c.phones.firstOrNull()?.number.orEmpty())
}

fun favoriteIcon(action: String): ImageVector = when (action) {
    ContactPrefs.MESSAGE -> IosIcons.Message
    ContactPrefs.VIDEO -> Icons.Filled.Videocam
    ContactPrefs.MAIL -> Icons.Filled.Mail
    else -> IosIcons.Phone
}

fun isFavorite(c: Contact): Boolean = c.starred && (c.phones.isNotEmpty() || c.emails.isNotEmpty())

suspend fun unstarContact(context: Context, id: Long): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val values = ContentValues().apply { put(ContactsContract.Contacts.STARRED, 0) }
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
        context.contentResolver.update(uri, values, null, null) > 0
    }.getOrDefault(false)
}

@Composable
fun rememberFavoriteRunner(): (Contact) -> Unit {
    val context = LocalContext.current
    val call = rememberCaller()
    val video = rememberCaller(video = true)
    return remember(context, call, video) {
        { c: Contact ->
            val t = favoriteTarget(context, c)
            if (t.value.isNotEmpty()) {
                when (t.action) {
                    ContactPrefs.MESSAGE -> Messaging.open(context, t.value)
                    ContactPrefs.VIDEO -> video(t.value)
                    ContactPrefs.MAIL -> runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", t.value, null)))
                    }
                    else -> call(t.value)
                }
            }
        }
    }
}

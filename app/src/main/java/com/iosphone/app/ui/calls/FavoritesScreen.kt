package com.iosphone.app.ui.calls

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.Hairline
import com.iosphone.app.ui.common.IosIcons
import com.iosphone.app.ui.common.labelText
import com.iosphone.app.ui.common.pressable
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.util.PhoneFormat
import com.iosuite.core.ContactPrefs
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.ui.theme.autoDir

/** Classic layout, Favorites tab: the starred contacts, one tap to call. */
@Composable
fun FavoritesScreen() {
    val colors = Ios.colors
    val data = LocalAppData.current
    val context = LocalContext.current
    val run = rememberFavoriteRunner()
    val favorites = remember(data.contacts) { data.contacts.filter { isFavorite(it) } }
    val prefs = ContactPrefs.version
    LazyColumn(
        Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item(key = "title") {
            BasicText(
                stringResource(R.string.favorites_title),
                style = IosType.largeTitle.copy(color = colors.label),
                modifier = Modifier.statusBarsPadding().padding(start = 16.dp, top = 64.dp, bottom = 10.dp),
            )
        }
        if (data.loaded && favorites.isEmpty()) {
            item(key = "empty") {
                BasicText(
                    stringResource(R.string.no_favorites),
                    style = IosType.body.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(48.dp),
                )
            }
        }
        items(favorites, key = { it.id }, contentType = { "favorite" }) { c ->
            val target = remember(c, prefs) { favoriteTarget(context, c) }
            val subtitle = if (target.action == ContactPrefs.MAIL) {
                c.emails.firstOrNull { it.address == target.value }?.let { labelText(it.label) }.orEmpty()
            } else {
                c.phones.firstOrNull { PhoneFormat.key(it.number) == PhoneFormat.key(target.value) }?.let { labelText(it.label) }.orEmpty()
            }
            Column(Modifier.fillMaxWidth().pressable(pressedScale = 0.99f) { run(c) }) {
                Row(
                    Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(c.name, c.thumbUri, 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            c.name,
                            style = IosType.body.copy(color = colors.label, fontWeight = FontWeight.Medium).autoDir(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(subtitle, style = IosType.callout.copy(color = colors.secondaryLabel), maxLines = 1)
                    }
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Image(favoriteIcon(target.action), null, Modifier.size(19.dp), colorFilter = ColorFilter.tint(colors.tint))
                    }
                }
                Hairline(76.dp)
            }
        }
    }
}

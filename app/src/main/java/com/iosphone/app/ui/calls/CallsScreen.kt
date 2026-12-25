package com.iosphone.app.ui.calls

import com.iosuite.core.heroAnchor as com_heroAnchor
import com.iosphone.app.ui.common.labelText
import com.iosphone.app.telecom.ContactsLink
import com.iosphone.app.ui.theme.ltr
import com.iosphone.app.ui.theme.autoDir
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat
import com.iosphone.app.ui.common.initialsOf
import com.iosuite.core.liquidRim
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Voicemail
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.CallEntry
import com.iosphone.app.data.CallLogRepository
import com.iosphone.app.data.Contact
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.ui.common.IosIcons
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.DefaultDialer
import com.iosphone.app.ui.common.GlassIconButton
import com.iosphone.app.ui.common.GlassMenu
import com.iosphone.app.ui.common.GlassTextButton
import com.iosphone.app.ui.common.Hairline
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.MenuItem
import com.iosphone.app.ui.common.PermissionGate
import com.iosphone.app.ui.common.Route
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.ui.common.rememberCaller
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.util.Formats
import com.iosphone.app.util.PhoneFormat
import kotlinx.coroutines.launch
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.Call
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import com.iosphone.app.domain.CallIntel
import com.iosphone.app.telecom.Messaging
import com.iosphone.app.ui.common.QuickMenu
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iosphone.app.data.AppData
import com.iosphone.app.telecom.SimInfo
import com.iosphone.app.telecom.MissedCalls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import com.iosphone.app.data.AppSettings
import com.iosphone.app.ui.common.LocalOpenSearch
import com.iosphone.app.ui.common.GlassCircleButton
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import com.iosuite.core.IosScroll

@Immutable
private class CallGroup(val first: CallEntry, val ids: List<Long>) {
    val count: Int get() = ids.size
}

private fun group(entries: List<CallEntry>): List<CallGroup> {
    val out = ArrayList<CallGroup>()
    var current: CallEntry? = null
    var ids = ArrayList<Long>()
    for (e in entries) {
        val c = current
        if (c != null && c.number == e.number && c.isMissed == e.isMissed && c.type == e.type) {
            ids.add(e.id)
        } else {
            if (c != null) out.add(CallGroup(c, ids))
            current = e
            ids = arrayListOf(e.id)
        }
    }
    current?.let { out.add(CallGroup(it, ids)) }
    return out
}

@Composable
fun CallsScreen() {
    PermissionGate(
        Manifest.permission.READ_CALL_LOG,
        stringResource(R.string.calllog_perm_title),
        stringResource(R.string.calllog_perm_body),
    ) { CallsContent() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallsContent() {
    val context = LocalContext.current
    val colors = Ios.colors
    val data = LocalAppData.current
    val nav = LocalNav.current
    val openSearch = LocalOpenSearch.current
    val call = rememberCaller()
    val scope = rememberCoroutineScope()
    val unified = AppSettings.recentsLayout == 1
    var filter by rememberSaveable { mutableIntStateOf(FILTER_CALLS) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var editingFavorites by rememberSaveable { mutableStateOf(false) }
    var allFavorites by rememberSaveable { mutableStateOf(false) }
    var editMenu by remember { mutableStateOf(false) }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(data.pendingFilter) {
        if (data.pendingFilter >= 0) {
            filter = if (data.pendingFilter == 1) FILTER_MISSED else FILTER_CALLS
            data.pendingFilter = -1
        }
    }
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val unreadMissed = data.missedUnread
    LaunchedEffect(filter, unreadMissed, data.resumeCount) {
        if (filter == FILTER_MISSED && unreadMissed > 0 && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            withContext(Dispatchers.IO) { MissedCalls.clear(context) }
            AppData.shared.invalidateCalls()
        }
    }
    val spamOn = AppSettings.spamDetection
    val intel by produceState(Pair(emptySet<Long>(), emptySet<String>()), data.calls, data.contacts, spamOn) {
        value = withContext(Dispatchers.Default) {
            CallIntel.unreturnedMissed(data.calls) to
                (if (spamOn) CallIntel.spamNumbers(data.calls) { data.contactFor(it) != null } else emptySet())
        }
    }
    val unreturned = intel.first
    val spamKeys = intel.second
    // Number formatting (libphonenumber) is slow the first time a number is seen: warm the caches off the main thread
    // so the rows never pay for it while the list is scrolling.
    LaunchedEffect(data.calls) {
        withContext(Dispatchers.Default) {
            for (e in data.calls) {
                PhoneFormat.format(e.number)
                PhoneFormat.key(e.number)
            }
        }
    }
    val groups = remember(data.calls, filter, spamKeys) {
        group(
            data.calls.filter {
                when (filter) {
                    FILTER_MISSED -> it.isMissed
                    FILTER_SPAM -> PhoneFormat.key(it.number) in spamKeys
                    else -> true
                }
            },
        )
    }
    val favorites = remember(data.contacts) { data.contacts.filter { isFavorite(it) } }
    val favoriteRun = rememberFavoriteRunner()
    val favoritePrefs = com.iosuite.core.ContactPrefs.version
    val view = LocalView.current
    val tileWidth = (LocalConfiguration.current.screenWidthDp.dp - 32.dp - TileGap * 3) / 4
    val editFavoritesLabel = stringResource(R.string.edit_favorites)
    val selectLabel = stringResource(R.string.select_items)
    val settingsLabel = stringResource(R.string.settings_title)
    val notReturnedLabel = stringResource(R.string.not_returned)
    val spamLabel = stringResource(R.string.possible_spam)
    val callActionLabel = stringResource(R.string.call_action)
    val messageActionLabel = stringResource(R.string.send_message)
    val unknownLabel = stringResource(R.string.unknown)
    val rowPlacement = remember {
        spring<IntOffset>(dampingRatio = 1f, stiffness = 700f, visibilityThreshold = IntOffset.VisibilityThreshold)
    }
    var isDefault by remember(data.resumeCount) { mutableStateOf(DefaultDialer.isDefault(context)) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = DefaultDialer.isDefault(context)
    }
    val recentsTitle = stringResource(R.string.tab_recents)
    val callsTitle = stringResource(R.string.calls_title)
    val sectionTitle = when (filter) {
        FILTER_MISSED -> stringResource(R.string.missed)
        FILTER_SPAM -> stringResource(R.string.filter_spam)
        else -> recentsTitle
    }

    // Built once for the whole list: a VectorPainter per row (two per row) was a visible cost while a fling brought in new rows.
    val rowIcons = rememberRowIcons()

    LazyColumn(
        Modifier.fillMaxSize().background(colors.background),
        state = listState,
        contentPadding = PaddingValues(bottom = 110.dp),
        // UIScrollView's deceleration (0.998 per ms): the glide and the catch of a new touch feel like iOS.
        flingBehavior = IosScroll.fling(),
    ) {
        item(key = "bar") {
            Box(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.align(Alignment.CenterStart)) {
                    val active = editing || editingFavorites
                    GlassTextButton(
                        stringResource(if (active) R.string.done else R.string.edit),
                        onClick = {
                            if (active) {
                                editing = false
                                editingFavorites = false
                            } else {
                                editMenu = true
                            }
                        },
                        bold = active,
                        accent = if (active) colors.tint else colors.label,
                    )
                    GlassMenu(
                        expanded = editMenu,
                        onDismiss = { editMenu = false },
                        items = listOfNotNull(
                            MenuItem(settingsLabel, icon = Icons.Outlined.Settings) { nav.push(Route.Settings) },
                            if (unified && favorites.isNotEmpty()) {
                                MenuItem(editFavoritesLabel, icon = Icons.Outlined.StarOutline) {
                                    filter = FILTER_CALLS
                                    editingFavorites = true
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                                        writeLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                                    }
                                }
                            } else null,
                            MenuItem(selectLabel, icon = Icons.Outlined.CheckCircle) { editing = true },
                        ),
                        alignment = Alignment.TopStart,
                        offsetY = 0.dp,
                        width = 256.dp,
                        leading = true,
                    )
                }
                if (unified) {
                    BasicText(
                        callsTitle,
                        style = IosType.headline.copy(color = colors.label),
                        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { nav.push(Route.Settings) }),
                    )
                }
                RecentsFilterButton(
                    filter = filter,
                    onFilter = { filter = it },
                    layout = AppSettings.recentsLayout,
                    onLayout = { AppSettings.changeRecentsLayout(it) },
                    onManage = { nav.push(Route.ManageFiltering) },
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
        if (unified) {
            if (favorites.isNotEmpty() && filter == FILTER_CALLS) {
                val expanded = allFavorites || editingFavorites
                val overflow = favorites.size > FavoriteSlots
                val shown = if (!overflow || expanded) favorites else favorites.take(FavoriteSlots - 1)
                val cells: List<Contact?> = if (overflow && !editingFavorites) shown + null else shown
                itemsIndexed(cells.chunked(4), key = { i, _ -> "favorites$i" }, contentType = { _, _ -> "favorites" }) { _, row ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(TileGap),
                    ) {
                        for (contact in row) {
                            if (contact != null) {
                                FavoriteTile(contact, favoritePrefs, tileWidth, editingFavorites) {
                                    if (editingFavorites) {
                                        scope.launch {
                                            if (unstarContact(context, contact.id)) {
                                                com.iosuite.core.ContactPrefs.removeFavorite(context, contact.id)
                                                data.invalidateContacts(contact.id)
                                            } else {
                                                writeLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                                            }
                                        }
                                    } else {
                                        favoriteRun(contact)
                                    }
                                }
                            } else {
                                MoreFavoritesTile(favorites.drop(FavoriteSlots - 1), expanded, tileWidth) { allFavorites = !allFavorites }
                            }
                        }
                    }
                }
            }
            item(key = "title", contentType = "section") {
                BasicText(
                    sectionTitle,
                    style = IosType.title1.copy(color = colors.label, fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                        .combinedClickable(onClick = {}, onLongClick = { nav.push(Route.Settings) }),
                )
            }
        } else {
            item(key = "title", contentType = "section") {
                BasicText(
                    sectionTitle,
                    style = IosType.largeTitle.copy(color = colors.label),
                    modifier = Modifier
                        .padding(start = 16.dp, top = 4.dp, bottom = 10.dp)
                        .combinedClickable(onClick = {}, onLongClick = { nav.push(Route.Settings) }),
                )
            }
            item(key = "search", contentType = "search") {
                Row(
                    Modifier
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.searchFill)
                        .clickable { openSearch() }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(Icons.Filled.Search, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.secondaryLabel))
                    Spacer(Modifier.width(8.dp))
                    BasicText(stringResource(R.string.search), style = IosType.body.copy(color = colors.secondaryLabel))
                }
            }
        }
        if (!isDefault) {
            item(key = "default") {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (colors.dark) colors.card else colors.grouped)
                        .clickable { roleLauncher.launch(DefaultDialer.requestIntent(context)) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(stringResource(R.string.default_title), style = IosType.headline.copy(color = colors.label))
                        BasicText(
                            stringResource(R.string.default_body),
                            style = IosType.footnote.copy(color = colors.secondaryLabel),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    BasicText(
                        stringResource(R.string.set_default),
                        style = IosType.body.copy(color = colors.tint, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
        if (data.loaded && groups.isEmpty()) {
            item(key = "empty") {
                BasicText(
                    stringResource(R.string.no_recents),
                    style = IosType.body.copy(color = colors.secondaryLabel, textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(48.dp),
                )
            }
        }
        items(groups, key = { it.first.id }, contentType = { "call" }) { g ->
            val contact = data.contactFor(g.first.number)
            var menu by remember { mutableStateOf(false) }
            val startCall: () -> Unit = { call(g.first.number) }
            val hint = when {
                g.first.id in unreturned -> notReturnedLabel
                spamOn && contact == null && g.first.name == null && PhoneFormat.key(g.first.number) in spamKeys -> spamLabel
                else -> null
            }
            // Only the placement is animated, and only while editing (a deleted row closing up). animateItem adds a layout
            // animation node to every row, which is pure overhead while the list is just being scrolled.
            Box(if (editing) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = rowPlacement) else Modifier) {
                CallRow(
                    g = g,
                    contact = contact,
                    unified = unified,
                    editing = editing,
                    hint = hint,
                    hintIsSpam = hint == spamLabel,
                    unknownLabel = unknownLabel,
                    icons = rowIcons,
                    onClick = if (unified) null else startCall,
                    onCall = startCall,
                    onLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        menu = true
                    },
                    onInfo = { hero ->
                        if (contact != null) ContactsLink.openContact(context, contact.id, hero)
                        else nav.push(Route.CallInfo(g.first.number))
                    },
                    onDelete = {
                        scope.launch {
                            CallLogRepository.delete(context, g.ids)
                            data.invalidate()
                        }
                    },
                )
                if (menu) {
                    QuickMenu(
                        expanded = true,
                        onDismiss = { menu = false },
                        contact = contact,
                        number = g.first.number,
                        extra = listOf(
                            MenuItem(callActionLabel, icon = Icons.Filled.Call) { call(g.first.number) },
                            MenuItem(messageActionLabel, icon = IosIcons.Message) { Messaging.open(context, g.first.number) },
                        ),
                    )
                }
            }
        }
    }
}

private val TileGap = 12.dp
private const val FavoriteSlots = 8

private fun tileFill(dark: Boolean): Color = if (dark) Color(0xFF262628) else Color(0xFFF0F0F3)

@Composable
private fun FavoriteTile(c: Contact, prefsVersion: Int, width: Dp, editing: Boolean, onClick: () -> Unit) {
    val colors = Ios.colors
    val context = LocalContext.current
    val action = remember(c, prefsVersion) { favoriteTarget(context, c).action }
    val height = width * 1.5f
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.width(width).pressable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width, height)) {
            Box(
                Modifier.fillMaxSize().clip(shape).background(tileFill(colors.dark)).liquidRim(shape, colors.dark, 0.5f),
                contentAlignment = Alignment.Center,
            ) {
                if (c.thumbUri != null) Avatar(c.name, c.photoUri ?: c.thumbUri, width * 0.62f)
                else InitialsBubble(c.name, width * 0.62f)
            }
            if (editing) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(5.dp).size(22.dp).clip(CircleShape).background(colors.red),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(Icons.Filled.Remove, null, Modifier.size(15.dp), colorFilter = ColorFilter.tint(Color.White))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(favoriteIcon(action), null, Modifier.size(11.dp), colorFilter = ColorFilter.tint(colors.secondaryLabel))
            Spacer(Modifier.width(4.dp))
            BasicText(
                c.name.trim().split(' ').firstOrNull().orEmpty(),
                style = IosType.footnote.copy(color = colors.secondaryLabel),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InitialsBubble(name: String, size: Dp) {
    val initials = remember(name) { initialsOf(name) }
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFF605A85), Color(0xFF332E50)))),
        contentAlignment = Alignment.Center,
    ) {
        if (initials.isEmpty()) {
            Image(Icons.Filled.Person, null, Modifier.size(size * 0.6f), colorFilter = ColorFilter.tint(Color.White))
        } else {
            BasicText(initials, style = TextStyle(color = Color.White, fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun MoreFavoritesTile(rest: List<Contact>, expanded: Boolean, width: Dp, onClick: () -> Unit) {
    val colors = Ios.colors
    val height = width * 1.5f
    val miniWidth = (width - 6.dp) / 2
    val miniHeight = (height - 6.dp) / 2
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.width(width).pressable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (line in 0..1) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (column in 0..1) {
                        val c = rest.getOrNull(line * 2 + column)
                        Box(
                            Modifier.size(miniWidth, miniHeight).clip(shape).background(tileFill(colors.dark)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (c != null) {
                                if (c.thumbUri != null) Avatar(c.name, c.thumbUri, miniWidth * 0.7f)
                                else InitialsBubble(c.name, miniWidth * 0.7f)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        BasicText(
            stringResource(if (expanded) R.string.show_less else R.string.show_all),
            style = IosType.footnote.copy(color = colors.secondaryLabel),
            maxLines = 1,
        )
    }
}

/** The vector painters every row needs, created once per list instead of once per row. */
@Immutable
private class RowIcons(
    val missed: Painter,
    val outgoing: Painter,
    val incoming: Painter,
    val phone: Painter,
    val info: Painter,
    val remove: Painter,
)

@Composable
private fun rememberRowIcons(): RowIcons {
    val missed = rememberVectorPainter(Icons.AutoMirrored.Filled.CallMissed)
    val outgoing = rememberVectorPainter(Icons.AutoMirrored.Filled.CallMade)
    val incoming = rememberVectorPainter(Icons.AutoMirrored.Filled.CallReceived)
    val phone = rememberVectorPainter(IosIcons.Phone)
    val info = rememberVectorPainter(Icons.Outlined.Info)
    val remove = rememberVectorPainter(Icons.Filled.Remove)
    return remember(missed, outgoing, incoming, phone, info, remove) {
        RowIcons(missed, outgoing, incoming, phone, info, remove)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallRow(
    g: CallGroup,
    contact: Contact?,
    unified: Boolean,
    editing: Boolean,
    hint: String?,
    hintIsSpam: Boolean,
    unknownLabel: String,
    icons: RowIcons,
    onClick: (() -> Unit)?,
    onCall: () -> Unit,
    onLongClick: () -> Unit,
    onInfo: (com.iosuite.core.Hero?) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = Ios.colors
    val e = g.first
    val heroAvatar = com.iosuite.core.rememberHeroAnchor()
    val heroName = com.iosuite.core.rememberHeroAnchor()
    val isNumberTitle = contact?.name == null && e.name == null
    val displayName = contact?.name ?: e.name ?: ""
    val contactName = contact?.name
    val title = remember(contactName, e.name, e.number, g.count, unknownLabel) {
        (contactName ?: e.name ?: PhoneFormat.format(e.number).ifEmpty { unknownLabel }) +
            if (g.count > 1) " (" + g.count + ")" else ""
    }
    // Not remembered on purpose: a data-class key would compare every field of the contact on each recomposition.
    val label = labelText(
        contact?.phones?.firstOrNull { PhoneFormat.key(it.number) == PhoneFormat.key(e.number) }?.label ?: "mobile"
    )
    val titleStyle = remember(colors, e.isMissed, isNumberTitle) {
        IosType.body.copy(color = if (e.isMissed) colors.red else colors.label, fontWeight = FontWeight.Medium)
            .let { if (isNumberTitle) it.ltr() else it.autoDir() }
    }
    val subStyle = remember(colors) { IosType.callout.copy(color = colors.secondaryLabel) }
    val spamStyle = remember(colors) { IosType.callout.copy(color = colors.red) }
    // The photo that travels with the hop is the display photo when the contact has one (the Contacts app shows it at 184 dp).
    val heroPhoto = contact?.photoUri ?: contact?.thumbUri
    val openInfo = { onInfo(com.iosuite.core.heroOf(displayName, heroPhoto, heroAvatar, heroName)) }
    val rowClick = onClick ?: openInfo
    Column(Modifier.fillMaxWidth().combinedClickable(enabled = !editing, onClick = rowClick, onLongClick = onLongClick)) {
        Row(
            Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (editing) {
                Box(
                    Modifier.size(24.dp).clip(CircleShape).background(colors.red).clickable(onClick = onDelete),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(icons.remove, null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(Color.White))
                }
                Spacer(Modifier.width(12.dp))
            }
            Avatar(displayName, contact?.thumbUri, 48.dp, Modifier.com_heroAnchor(heroAvatar))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(
                    title,
                    style = titleStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.com_heroAnchor(heroName),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val dirIcon = when {
                        e.isMissed -> icons.missed
                        e.isOutgoing -> icons.outgoing
                        else -> icons.incoming
                    }
                    Image(
                        dirIcon,
                        null,
                        Modifier.size(13.dp),
                        colorFilter = ColorFilter.tint(if (e.isMissed) colors.red else colors.secondaryLabel),
                    )
                    Spacer(Modifier.width(4.dp))
                    BasicText(label, style = subStyle, maxLines = 1)
                    if (hint != null) {
                        BasicText(
                            "  " + hint,
                            style = if (hintIsSpam) spamStyle else subStyle,
                            maxLines = 1,
                        )
                    }
                }
            }
            BasicText(Formats.callDate(e.date), style = subStyle, maxLines = 1)
            if (!editing) {
                Spacer(Modifier.width(10.dp))
                if (unified) {
                    // iOS 26 Unified: a round call button on every row.
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (colors.dark) Color(0xFF2C2C2E) else Color(0xFFF0F0F3))
                            .clickable(onClick = onCall),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(icons.phone, null, Modifier.size(19.dp), colorFilter = ColorFilter.tint(colors.tint))
                    }
                } else {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.tint.copy(alpha = 0.10f))
                            .clickable(onClick = { openInfo() }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(icons.info, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(colors.tint))
                    }
                }
            }
        }
        Hairline(if (editing) 112.dp else 76.dp)
    }
}

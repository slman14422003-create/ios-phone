package com.iosphone.app.ui.shell

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import android.view.HapticFeedbackConstants
import com.iosphone.app.ui.common.Motion
import com.iosphone.app.ui.common.ScreenBlur
import com.iosuite.core.Tier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.iosphone.app.ui.common.EdgeScrims
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.ViewModel
import com.iosphone.app.ui.common.GlassBox
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import com.iosphone.app.data.AppSettings
import com.iosphone.app.ui.calls.FavoritesScreen
import com.iosphone.app.ui.common.LocalOpenSearch
import com.iosphone.app.ui.common.liquidEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.rememberAppData
import com.iosphone.app.data.AppData
import java.text.NumberFormat
import com.iosphone.app.data.LocalAppData
import com.iosphone.app.ui.calls.CallsScreen
import com.iosphone.app.ui.common.GlassIconButton
import com.iosphone.app.ui.common.GlassSearchField
import com.iosphone.app.ui.common.LocalNav
import com.iosphone.app.ui.common.Nav
import com.iosphone.app.ui.common.RequestPermissionsOnce
import com.iosphone.app.ui.common.RouteLayer
import com.iosphone.app.ui.common.glass
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.telecom.ContactsLink
import androidx.compose.ui.platform.LocalContext
import com.iosphone.app.ui.keypad.KeypadScreen
import com.iosphone.app.ui.search.SearchScreen
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType

private class TabSpec(val id: Int, val label: Int, val icon: ImageVector, val external: Boolean = false)

private const val TAB_RECENTS = 0
private const val TAB_CONTACTS = 1
private const val TAB_KEYPAD = 2
private const val TAB_FAVORITES = 4

/** iOS 26 Unified layout: Calls (favourites row + recents on one page), Contacts, Keypad, plus the floating search button. */
private val unifiedTabs = listOf(
    TabSpec(TAB_RECENTS, R.string.calls_title, Icons.Filled.AccessTime),
    TabSpec(TAB_CONTACTS, R.string.tab_contacts, Icons.Filled.AccountCircle, external = true),
    TabSpec(TAB_KEYPAD, R.string.tab_keypad, Icons.Filled.Dialpad),
)

/** Classic layout: Favorites, Recents, Contacts, Keypad. */
private val classicTabs = listOf(
    TabSpec(TAB_FAVORITES, R.string.favorites_title, Icons.Filled.Star),
    TabSpec(TAB_RECENTS, R.string.tab_recents, Icons.Filled.AccessTime),
    TabSpec(TAB_CONTACTS, R.string.tab_contacts, Icons.Filled.AccountCircle, external = true),
    TabSpec(TAB_KEYPAD, R.string.tab_keypad, Icons.Filled.Dialpad),
)

/** Shell state lives in a ViewModel because the content and the glass bar are two separate views (see MainActivity). */
class ShellViewModel : ViewModel() {
    var tab by mutableIntStateOf(0)
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    val nav = Nav()
}

private val IosEase = Motion.MenuEase

/** Everything that scrolls. Lives inside the BlurTarget so the bar can blur it. */
@Composable
fun PhoneContent(vm: ShellViewModel, dialNumber: String?) {
    val colors = Ios.colors
    val data = rememberAppData()
    val nav = vm.nav
    val openSearch = remember(vm) { { vm.searching = true } }
    CompositionLocalProvider(LocalAppData provides data, LocalNav provides nav, LocalOpenSearch provides openSearch) {
        RequestPermissionsOnce()
        // The Favorites tab only exists in the Classic layout.
        LaunchedEffect(AppSettings.recentsLayout) {
            if (AppSettings.recentsLayout == 1 && vm.tab == TAB_FAVORITES) vm.tab = TAB_RECENTS
        }
        // Registered before RouteLayer's handler, so an open route still closes first.
        androidx.activity.compose.BackHandler(enabled = vm.searching || vm.tab != 0) {
            if (vm.searching) {
                vm.searching = false
                vm.query = ""
            } else {
                vm.tab = 0
            }
        }
        val menuOpen = ScreenBlur.count > 0
        val menuBlur = animateFloatAsState(if (menuOpen) Motion.MenuBlur else 0f, tween(Motion.MenuMs, easing = Motion.MenuEase), label = "menuBlur")
        val menuDim = animateFloatAsState(if (menuOpen) Motion.MenuDim else 0f, tween(Motion.MenuMs, easing = Motion.MenuEase), label = "menuDim")
        val pushed = animateFloatAsState(if (nav.stack.isEmpty()) 0f else 1f, Motion.pushF(), label = "pushed")
        val lowTier = Tier.low(LocalContext.current)
        val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        Box(Modifier.fillMaxSize().background(colors.background)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // Steps of 7: the full-screen blur is re-rendered only when a step changes, not every frame.
                        val r = if (lowTier) 0f else Math.round(menuBlur.value / 10f) * 10f
                        renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
                    },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        translationX = -minOf(pushed.value, 1f - nav.backProgress) * size.width * Motion.Parallax * sign
                    },
                ) {
                    AnimatedContent(
                        targetState = if (vm.searching) 3 else vm.tab,
                        transitionSpec = {
                            if (lowTier) EnterTransition.None togetherWith ExitTransition.None
                            else fadeIn(tween(120)) togetherWith fadeOut(tween(80))
                        },
                        label = "tabs",
                    ) { page ->
                        when (page) {
                            3 -> SearchScreen(vm.query)
                            TAB_KEYPAD -> KeypadScreen(dialNumber)
                            TAB_FAVORITES -> FavoritesScreen()
                            else -> CallsScreen()
                        }
                    }
                }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = minOf(pushed.value, 1f - nav.backProgress) * Motion.PushDim }.background(Color.Black))
                RouteLayer(nav)
            }
            EdgeScrims(if (nav.stack.isNotEmpty() && !colors.dark) colors.grouped else colors.background)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = menuDim.value }.background(Color.Black))
        }
    }
}

/** The floating glass tab bar / search field. Sits above the BlurTarget. */
@Composable
fun PhoneChrome(vm: ShellViewModel) {
    val context = LocalContext.current
    AnimatedVisibility(
        visible = vm.nav.stack.isEmpty(),
        enter = fadeIn(tween(180)) + slideInVertically(spring(dampingRatio = 1f, stiffness = Motion.PushStiffness, visibilityThreshold = IntOffset(1, 1))) { it / 2 },
        exit = fadeOut(tween(120)) + slideOutVertically(spring(dampingRatio = 1f, stiffness = Motion.PushStiffness, visibilityThreshold = IntOffset(1, 1))) { it / 2 },
    ) {
        BottomBar(
            tabs = if (AppSettings.recentsLayout == 1) unifiedTabs else classicTabs,
            showSearchButton = AppSettings.recentsLayout == 1,
            tab = vm.tab,
            searching = vm.searching,
            query = vm.query,
            onQuery = { vm.query = it },
            onTab = {
                vm.tab = it
                vm.searching = false
                vm.query = ""
            },
            onSearching = {
                vm.searching = it
                if (!it) vm.query = ""
            },
            onExternal = { ContactsLink.openList(context) },
        )
    }
}

@Composable
private fun BottomBar(
    tabs: List<TabSpec>,
    showSearchButton: Boolean,
    tab: Int,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onTab: (Int) -> Unit,
    onSearching: (Boolean) -> Unit,
    onExternal: (Int) -> Unit,
) {
    AnimatedContent(
        targetState = searching,
        transitionSpec = { (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.96f)) togetherWith fadeOut(tween(140)) },
        modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
        label = "bar",
    ) { isSearching ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSearching) {
                GlassSearchField(query, onQuery, Modifier.weight(1f), autoFocus = true)
                GlassIconButton(Icons.Filled.Close, onClick = { onSearching(false) }, size = 62.dp, iconSize = 24.dp)
            } else {
                TabPill(
                    tabs,
                    tabs.indexOfFirst { it.id == tab }.coerceAtLeast(0),
                    { onTab(tabs[it].id) },
                    onExternal,
                    Modifier.weight(1f),
                )
                if (showSearchButton) {
                    GlassIconButton(Icons.Filled.Search, onClick = { onSearching(true) }, size = 62.dp, iconSize = 26.dp)
                }
            }
        }
    }
}

@Composable
private fun TabPill(tabs: List<TabSpec>, selected: Int, onSelect: (Int) -> Unit, onExternal: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = Ios.colors
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var widthPx by remember { mutableFloatStateOf(0f) }
    val tabPx = widthPx / tabs.size
    // The pill is positioned in absolute pixels: in RTL index 0 sits on the right, so movement is mirrored.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dir = if (rtl) -1f else 1f
    val pillX = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnExternal by rememberUpdatedState(onExternal)
    val unread by remember { derivedStateOf { AppData.shared.missedUnread } }

    LaunchedEffect(selected, tabPx) {
        if (!dragging && tabPx > 0f) {
            pillX.animateTo(tabPx * selected, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    val hover by remember(tabPx) {
        derivedStateOf {
            if (tabPx <= 0f) 0 else ((pillX.value + tabPx / 2f) / tabPx).toInt().coerceIn(0, tabs.lastIndex)
        }
    }
    LaunchedEffect(hover) {
        if (dragging) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    val grow by animateFloatAsState(
        targetValue = if (dragging) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "pillGrow",
    )
    val shownIndex = if (dragging) hover else selected

    fun settle() {
        dragging = false
        if (tabPx <= 0f) return
        val target = (pillX.value / tabPx).roundToInt().coerceIn(0, tabs.lastIndex)
        if (tabs[target].external) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            currentOnExternal(target)
            scope.launch {
                pillX.animateTo(tabPx * currentSelected, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))
            }
            return
        }
        scope.launch {
            pillX.animateTo(tabPx * target, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium))
        }
        if (target != currentSelected) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            currentOnSelect(target)
        }
    }

    GlassBox(
        CircleShape,
        modifier
            .height(62.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(tabPx, rtl) {
                detectTapGestures { o ->
                    if (tabPx > 0f) {
                        val x = if (rtl) widthPx - o.x else o.x
                        val i = (x / tabPx).toInt().coerceIn(0, tabs.lastIndex)
                        if (tabs[i].external) currentOnExternal(i) else currentOnSelect(i)
                    }
                }
            }
            .pointerInput(tabPx, rtl) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = { settle() },
                    onDragCancel = { settle() },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        val maxX = tabPx * tabs.lastIndex
                        scope.launch { pillX.snapTo((pillX.value + dx * dir).coerceIn(0f, maxX)) }
                    },
                )
            },
    ) {
        if (tabPx > 0f) {
            val tabWidth = with(density) { tabPx.toDp() }
            Box(
                Modifier
                    // absoluteOffset never mirrors: in RTL the pill starts at the right edge and moves left (negative x).
                    .absoluteOffset { IntOffset((pillX.value * dir).roundToInt(), 0) }
                    .width(tabWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = grow
                        scaleY = grow
                    }
                    .padding(5.dp)
                    .clip(CircleShape)
                    // Transparent glass lens: only a faint tint + hairline, the blurred content shows through.
                    .background(if (colors.dark) Color.White.copy(alpha = if (dragging) 0.12f else 0.07f) else Color.Black.copy(alpha = if (dragging) 0.08f else 0.05f))
                    .liquidEdge(CircleShape, 0.7f),
            )
        }
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, spec ->
                val active = index == shownIndex
                val tint by animateColorAsState(
                    targetValue = if (active) colors.tint else colors.label,
                    animationSpec = tween(160),
                    label = "tabTint",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (active) 1.1f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
                    label = "tabIcon",
                )
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(24.dp)) {
                        Image(
                            spec.icon,
                            null,
                            Modifier.size(24.dp).graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                            colorFilter = ColorFilter.tint(tint),
                        )
                        if (spec.id == TAB_RECENTS && unread > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 12.dp, y = (-7).dp)
                                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                    .clip(CircleShape)
                                    .background(colors.red)
                                    .padding(horizontal = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                BasicText(
                                    if (unread > 99) "99+" else NumberFormat.getInstance().format(unread),
                                    style = IosType.tabLabel.copy(color = Color.White),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    BasicText(stringResource(spec.label), style = IosType.tabLabel.copy(color = tint))
                }
            }
        }
    }
}

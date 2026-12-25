package com.iosphone.app.ui.shell

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
                        translationX = -nav.progress.value * size.width * Motion.Parallax * sign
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
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = nav.progress.value * Motion.PushDim }.background(Color.Black))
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
        transitionSpec = { (fadeIn(tween(220)) + scaleIn(Motion.smooth(0.36f), initialScale = 0.96f)) togetherWith fadeOut(tween(140)) },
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
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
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
    val lift = animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
        label = "lensLift",
    )
    val shownIndex = if (dragging) hover else selected
    val effect = remember {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) TabLensEffect() else null
    }

    fun settle(position: Float) {
        dragging = false
        val target = ((position + tabPx / 2f) / tabPx).toInt().coerceIn(0, tabs.lastIndex)
        val external = tabs[target].external
        val rest = if (external) currentSelected else target
        scope.launch {
            pillX.animateTo(tabPx * rest, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
        if (external) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            currentOnExternal(target)
        } else if (target != currentSelected) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            currentOnSelect(target)
        }
    }

    val margin = 16.dp
    val barHeight = 62.dp
    val restHeight = with(density) { 52.dp.toPx() }
    val liftHeight = with(density) { 82.dp.toPx() }
    val inset = with(density) { 5.dp.toPx() }
    val bend = with(density) { 18.dp.toPx() }

    fun stretch(): Float = 1f + (kotlin.math.abs(pillX.velocity) / (tabPx.coerceAtLeast(1f) * 14f)).coerceAtMost(0.24f)
    fun lensWidth(l: Float): Float = (tabPx - inset * 2f + (tabPx * 0.16f + inset * 2f) * l) * stretch()
    fun lensHeight(l: Float): Float = (restHeight + (liftHeight - restHeight) * l) / kotlin.math.sqrt(stretch())
    fun lensCenter(width: Float): Float {
        val x = pillX.value + tabPx / 2f
        return if (rtl) width - x else x
    }

    Box(
        modifier
            .height(barHeight)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(tabPx, rtl) {
                if (tabPx <= 0f) return@pointerInput
                val maxX = tabPx * tabs.lastIndex
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun place(x: Float) = ((if (rtl) size.width - x else x) - tabPx / 2f).coerceIn(0f, maxX)
                    fun follow(x: Float) {
                        scope.launch { pillX.animateTo(x, spring(dampingRatio = 0.82f, stiffness = 650f)) }
                    }
                    var last = place(down.position.x)
                    var finished = false
                    dragging = true
                    down.consume()
                    follow(last)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (!change.pressed) {
                                change.consume()
                                finished = true
                                break
                            }
                            val next = place(change.position.x)
                            change.consume()
                            if (next != last) {
                                last = next
                                follow(last)
                            }
                        }
                    } finally {
                        if (finished) {
                            settle(last)
                        } else {
                            dragging = false
                            follow(tabPx * currentSelected)
                        }
                    }
                }
            },
    ) {
        GlassBox(CircleShape, Modifier.fillMaxSize()) {}
        if (tabPx > 0f) {
            Canvas(Modifier.fillMaxSize()) {
                val l = lift.value
                val fade = (1f - l).coerceIn(0f, 1f)
                if (fade > 0.01f) {
                    val w = lensWidth(l)
                    val h = lensHeight(l)
                    drawRoundRect(
                        if (colors.dark) Color.White.copy(alpha = 0.10f * fade) else Color.Black.copy(alpha = 0.06f * fade),
                        Offset(lensCenter(size.width) - w / 2f, size.height / 2f - h / 2f),
                        Size(w, h),
                        CornerRadius(h / 2f, h / 2f),
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .requiredHeight(barHeight + margin * 2)
                .graphicsLayer {
                    val l = lift.value
                    renderEffect = if (effect != null && l > 0.01f && tabPx > 0f &&
                        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                    ) {
                        effect.build(lensCenter(size.width), size.height / 2f, lensWidth(l) / 2f, lensHeight(l) / 2f, l.coerceIn(0f, 1f), bend)
                    } else {
                        null
                    }
                }
                .padding(vertical = margin),
        ) {
            tabs.forEachIndexed { index, spec ->
                val active = index == shownIndex
                val tint by animateColorAsState(
                    targetValue = if (active) colors.tint else colors.label,
                    animationSpec = tween(160),
                    label = "tabTint",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics(mergeDescendants = true) {
                            this.selected = active
                            onClick {
                                if (spec.external) currentOnExternal(index) else currentOnSelect(index)
                                true
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(24.dp)) {
                        Image(spec.icon, null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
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
        if (tabPx > 0f) {
            Canvas(Modifier.fillMaxSize()) {
                val l = lift.value
                drawTabLens(lensCenter(size.width), size.height / 2f, lensWidth(l), lensHeight(l), l, colors.dark)
            }
        }
    }
}

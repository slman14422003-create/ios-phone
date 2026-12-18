package com.iosphone.app.ui.calls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Call
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.iosphone.app.R
import com.iosphone.app.ui.common.GlassCircleButton
import com.iosphone.app.ui.common.ScreenBlur
import com.iosphone.app.ui.common.menuSurface
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.ui.theme.Ios
import com.iosphone.app.ui.theme.IosType

/** Recents filters, in menu order. */
const val FILTER_CALLS = 0
const val FILTER_MISSED = 1
const val FILTER_SPAM = 2

/** The round glass button in the top corner of Recents (three lines, shortening downwards) with its menu. */
@Composable
fun RecentsFilterButton(
    filter: Int,
    onFilter: (Int) -> Unit,
    layout: Int,
    onLayout: (Int) -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { androidx.compose.runtime.mutableStateOf(false) }
    val colors = Ios.colors
    Box(modifier.size(44.dp)) {
        GlassCircleButton(onClick = { open = true }, size = 44.dp) {
            FilterLinesIcon(colors.label)
        }
        RecentsFilterMenu(
            expanded = open,
            onDismiss = { open = false },
            filter = filter,
            onFilter = onFilter,
            layout = layout,
            onLayout = onLayout,
            onManage = onManage,
        )
    }
}

@Composable
private fun FilterLinesIcon(color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.2.dp.toPx()
        val cy = size.height / 2f
        val gap = 5.5.dp.toPx()
        val widths = floatArrayOf(size.width, size.width * 0.72f, size.width * 0.44f)
        for (i in 0..2) {
            val y = cy + (i - 1) * gap
            val w = widths[i]
            val x0 = (size.width - w) / 2f
            drawLine(color, Offset(x0, y), Offset(x0 + w, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun RecentsFilterMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    filter: Int,
    onFilter: (Int) -> Unit,
    layout: Int,
    onLayout: (Int) -> Unit,
    onManage: () -> Unit,
) {
    // Same as every other menu: the screen behind blurs and dims while it is open.
    DisposableEffect(expanded) {
        if (expanded) ScreenBlur.count++
        onDispose { if (expanded) ScreenBlur.count-- }
    }
    if (!expanded) return
    val colors = Ios.colors
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    val dismissNow by rememberUpdatedState(onDismiss)
    LaunchedEffect(visible.currentState, visible.targetState) {
        if (!visible.targetState && !visible.currentState) dismissNow()
    }
    val close: () -> Unit = { visible.targetState = false }
    val origin = TransformOrigin(if (rtl) 0f else 1f, 0f)
    val offset = with(density) { IntOffset(0, 52.dp.roundToPx()) }
    val shape = RoundedCornerShape(34.dp)

    Popup(
        alignment = Alignment.TopEnd,
        offset = offset,
        onDismissRequest = close,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visible,
            enter = fadeIn(tween(110)) + scaleIn(
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 430f),
                initialScale = 0.35f,
                transformOrigin = origin,
            ),
            exit = fadeOut(tween(130)) + scaleOut(
                animationSpec = tween(170, easing = FastOutSlowInEasing),
                targetScale = 0.55f,
                transformOrigin = origin,
            ),
        ) {
            Column(Modifier.width(236.dp).menuSurface(shape).padding(top = 16.dp, bottom = 8.dp)) {
                // Layout picker: Classic / Unified.
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    LayoutChoice(
                        label = stringResource(R.string.layout_classic),
                        unified = false,
                        selected = layout == 0,
                        modifier = Modifier.weight(1f),
                    ) {
                        onLayout(0)
                        close()
                    }
                    LayoutChoice(
                        label = stringResource(R.string.layout_unified),
                        unified = true,
                        selected = layout == 1,
                        modifier = Modifier.weight(1f),
                    ) {
                        onLayout(1)
                        close()
                    }
                }
                MenuDivider(top = 14.dp)
                FilterRow(stringResource(R.string.filter_calls), filter == FILTER_CALLS, FilterIcon.Calls) {
                    onFilter(FILTER_CALLS)
                    close()
                }
                FilterRow(stringResource(R.string.missed), filter == FILTER_MISSED, FilterIcon.Missed) {
                    onFilter(FILTER_MISSED)
                    close()
                }
                FilterRow(stringResource(R.string.filter_spam), filter == FILTER_SPAM, FilterIcon.Spam) {
                    onFilter(FILTER_SPAM)
                    close()
                }
                MenuDivider(top = 4.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .pressable(pressedScale = 0.98f) {
                            onManage()
                            close()
                        }
                        .padding(start = 44.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(stringResource(R.string.manage_filtering), style = IosType.body.copy(color = colors.label))
                }
            }
        }
    }
}

@Composable
private fun MenuDivider(top: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = top, bottom = 4.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(Ios.colors.separator),
    )
}

private enum class FilterIcon { Calls, Missed, Spam }

@Composable
private fun FilterRow(label: String, checked: Boolean, icon: FilterIcon, onClick: () -> Unit) {
    val colors = Ios.colors
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .pressable(pressedScale = 0.98f, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (checked) Image(Icons.Filled.Check, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(colors.label))
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (icon) {
                FilterIcon.Calls -> Image(Icons.Outlined.Call, null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(colors.label))
                FilterIcon.Missed -> Canvas(Modifier.size(22.dp)) { drawMissedGlyph(colors.label) }
                FilterIcon.Spam -> Canvas(Modifier.size(22.dp)) { drawSpamGlyph(colors.label) }
            }
        }
        Spacer(Modifier.width(12.dp))
        BasicText(label, style = IosType.body.copy(color = colors.label))
    }
}

/** A rounded square with a notification dot cut into its corner. */
private fun DrawScope.drawMissedGlyph(color: Color) {
    val s = size.width
    val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
    val inset = 2.dp.toPx()
    val side = s - inset * 2
    // Square outline drawn as an arc-free path so the top-right corner can stay open around the dot.
    val r = 5.dp.toPx()
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(inset + side * 0.58f, inset)
        lineTo(inset + r, inset)
        arcTo(androidx.compose.ui.geometry.Rect(inset, inset, inset + 2 * r, inset + 2 * r), 270f, -90f, false)
        lineTo(inset, inset + side - r)
        arcTo(androidx.compose.ui.geometry.Rect(inset, inset + side - 2 * r, inset + 2 * r, inset + side), 180f, -90f, false)
        lineTo(inset + side - r, inset + side)
        arcTo(androidx.compose.ui.geometry.Rect(inset + side - 2 * r, inset + side - 2 * r, inset + side, inset + side), 90f, -90f, false)
        lineTo(inset + side, inset + side * 0.42f)
    }
    drawPath(path, color, style = stroke)
    drawCircle(color, radius = 2.8.dp.toPx(), center = Offset(s - 4.dp.toPx(), 4.dp.toPx()))
}

/** A tray with a cross: the "spam" bin. */
private fun DrawScope.drawSpamGlyph(color: Color) {
    val s = size.width
    val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round)
    val inset = 2.dp.toPx()
    // lid
    drawRoundRect(color, Offset(inset, inset), Size(s - inset * 2, 5.dp.toPx()), CornerRadius(2.dp.toPx()), style = stroke)
    // body
    drawRoundRect(
        color,
        Offset(inset + 1.5.dp.toPx(), inset + 5.dp.toPx()),
        Size(s - inset * 2 - 3.dp.toPx(), s - inset * 2 - 5.dp.toPx()),
        CornerRadius(3.dp.toPx()),
        style = stroke,
    )
    // cross
    val c = Offset(s / 2f, s * 0.64f)
    val d = 3.2.dp.toPx()
    drawLine(color, Offset(c.x - d, c.y - d), Offset(c.x + d, c.y + d), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    drawLine(color, Offset(c.x + d, c.y - d), Offset(c.x - d, c.y + d), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
}

@Composable
private fun LayoutChoice(label: String, unified: Boolean, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Ios.colors
    Column(
        modifier.pressable(pressedScale = 0.96f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PhoneIllustration(unified = unified, selected = selected)
        Spacer(Modifier.height(8.dp))
        BasicText(label, style = IosType.callout.copy(color = colors.label))
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .size(24.dp)
                .then(
                    if (selected) Modifier.background(colors.tint, CircleShape)
                    else Modifier.border(1.5.dp, if (colors.dark) Color(0x66EBEBF5) else Color(0x663C3C43), CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Image(Icons.Filled.Check, null, Modifier.size(15.dp), colorFilter = ColorFilter.tint(Color.White))
        }
        Spacer(Modifier.height(2.dp))
    }
}

/** Small phone sketch: Classic = list + four tabs, Unified = favourites grid + list + three tabs and a search dot. */
@Composable
private fun PhoneIllustration(unified: Boolean, selected: Boolean) {
    val colors = Ios.colors
    val line = if (selected) colors.tint else (if (colors.dark) Color(0xFF8E8E93) else Color(0xFF8A8A8E))
    val fill = if (selected) colors.tint.copy(alpha = 0.12f) else line.copy(alpha = 0.10f)
    val soft = line.copy(alpha = 0.55f)
    Canvas(Modifier.size(width = 40.dp, height = 78.dp)) {
        val stroke = 2.2.dp.toPx()
        val w = size.width
        val h = size.height
        val body = CornerRadius(9.dp.toPx())
        drawRoundRect(fill, Offset(stroke / 2, stroke / 2), Size(w - stroke, h - stroke), body)
        drawRoundRect(line, Offset(stroke / 2, stroke / 2), Size(w - stroke, h - stroke), body, style = Stroke(stroke))
        // island
        drawRoundRect(line, Offset(w * 0.36f, 6.dp.toPx()), Size(w * 0.28f, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
        val pad = 7.dp.toPx()
        var y = 16.dp.toPx()
        if (unified) {
            // favourites grid, 2 rows of 3 tiles
            val tile = (w - pad * 2 - 2 * 2.dp.toPx()) / 3f
            for (row in 0..1) {
                for (col in 0..2) {
                    drawRoundRect(
                        soft,
                        Offset(pad + col * (tile + 2.dp.toPx()), y + row * (tile + 2.dp.toPx())),
                        Size(tile, tile),
                        CornerRadius(1.6.dp.toPx()),
                    )
                }
            }
            y += 2 * tile + 2.dp.toPx() + 6.dp.toPx()
        }
        val rows = if (unified) 3 else 6
        for (i in 0 until rows) {
            drawLine(soft, Offset(pad, y), Offset(w - pad, y), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            y += 6.5.dp.toPx()
        }
        // tab bar dots
        val by = h - 8.dp.toPx()
        val dots = if (unified) 3 else 4
        val span = w - pad * 2 - (if (unified) 6.dp.toPx() else 0f)
        for (i in 0 until dots) {
            val cx = pad + span * (i + 0.5f) / dots
            drawCircle(if (i == (if (unified) 0 else 1)) line else soft, radius = 1.5.dp.toPx(), center = Offset(cx, by))
        }
        if (unified) drawCircle(soft, radius = 2.dp.toPx(), center = Offset(w - pad, by))
    }
}

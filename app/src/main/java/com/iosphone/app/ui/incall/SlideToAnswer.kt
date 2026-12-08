package com.iosphone.app.ui.incall

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.iosphone.app.data.AppSettings
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.util.KeyFeedback
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Which controls the ringing screen shows:
 *  0 = round Decline / Accept buttons (unlocked iPhone)
 *  1 = single "slide to answer" slider (locked iPhone, iOS 16+)
 *  2 = "slide to decline" + "slide to answer" (older locked iPhone)
 * Settings "Incoming call style": Automatic picks 1 while the keyguard is showing and 0 otherwise.
 */
@Composable
fun rememberIncomingSlide(): Int {
    val context = LocalContext.current
    val keyguard = remember { context.getSystemService(KeyguardManager::class.java) }
    var locked by remember { mutableStateOf(keyguard?.isKeyguardLocked == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                locked = keyguard?.isKeyguardLocked == true
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return when (AppSettings.incomingStyle) {
        1 -> 0
        2 -> 2
        else -> if (locked) 1 else 0
    }
}

@Composable
fun SlideToAnswer(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    trackColor: Color,
    labelColor: Color,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    var x by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    val pulse by rememberInfiniteTransition(label = "slidePulse").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "slidePulseAlpha",
    )
    val thumb = 64.dp
    val pad = 4.dp
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(thumb + pad * 2)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .semantics { onClick(label = label) { if (!done) { done = true; onComplete() }; true } },
    ) {
        val maxPx = with(density) { (maxWidth - thumb - pad * 2).toPx() }
        val progress = if (maxPx > 0f) (x / maxPx).coerceIn(0f, 1f) else 0f
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = thumb + pad * 2, end = 20.dp)
                .graphicsLayer { alpha = (pulse * (1f - progress * 1.6f)).coerceIn(0f, 1f) },
            contentAlignment = Alignment.Center,
        ) {
            BasicText(label, style = IosType.headline.copy(color = labelColor, textAlign = TextAlign.Center), maxLines = 1)
        }
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(pad)
                .offset { IntOffset(if (rtl) -x.roundToInt() else x.roundToInt(), 0) }
                .size(thumb)
                .background(Color.White, CircleShape)
                .pointerInput(maxPx, rtl) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (done) return@detectHorizontalDragGestures
                            scope.launch {
                                if (x >= maxPx * 0.8f) {
                                    done = true
                                    animate(x, maxPx, animationSpec = tween(120)) { v, _ -> x = v }
                                    KeyFeedback.pulse(context, 40)
                                    onComplete()
                                } else {
                                    animate(
                                        x,
                                        0f,
                                        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                                    ) { v, _ -> x = v }
                                }
                            }
                        },
                        onDragCancel = {
                            if (!done) scope.launch {
                                animate(x, 0f, animationSpec = spring(dampingRatio = 0.6f)) { v, _ -> x = v }
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        if (!done) x = (x + if (rtl) -dragAmount else dragAmount).coerceIn(0f, maxPx)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(icon, null, Modifier.size(30.dp), colorFilter = ColorFilter.tint(iconTint))
        }
    }
}

package com.iosphone.app.ui.incall

import com.iosphone.app.ui.common.Motion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iosphone.app.R
import com.iosphone.app.data.CallLook
import com.iosphone.app.ui.common.Avatar
import com.iosphone.app.ui.common.backdropColors
import com.iosphone.app.ui.common.IosIcons
import com.iosphone.app.ui.common.pressable
import com.iosphone.app.ui.theme.IosType
import com.iosphone.app.ui.theme.ltr
import com.iosphone.app.util.PhoneFormat

@Composable
fun IncomingBanner(
    visible: Boolean,
    look: CallLook,
    palette: CallPalette,
    name: String,
    number: String,
    photo: String?,
    onExpand: () -> Unit,
    onDecline: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().statusBarsPadding()) {
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(Motion.snappy(0.42f)) { -it * 2 } + fadeIn(tween(220)),
            exit = slideOutVertically(Motion.smooth(0.34f)) { -it * 2 } + fadeOut(tween(160)),
        ) {
            val shape = RoundedCornerShape(28.dp)
            val stops = backdropColors(look).stops
            val dark = Color.Black.copy(alpha = 0.28f + look.dim * 0.5f)
            val brush = Brush.linearGradient(stops.map { it.copy(alpha = 0.97f) })
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .shadow(20.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.5f))
                    .background(brush, shape)
                    .background(dark, shape)
                    .border(0.5.dp, palette.fg.copy(alpha = 0.18f), shape)
                    .pressable(pressedScale = 0.985f) { onExpand() },
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(name, photo, 52.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        BasicText(
                            name,
                            style = IosType.headline.copy(color = palette.fg, fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = PhoneFormat.format(number)
                        BasicText(
                            if (sub.isNotBlank() && sub != name) sub else stringResource(R.string.mobile),
                            style = IosType.footnote.copy(color = palette.fgSoft).ltr(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BannerButton(IosIcons.CallEnd, palette.decline, onDecline)
                    Spacer(Modifier.width(14.dp))
                    BannerButton(IosIcons.Phone, palette.accept, onAccept)
                }
            }
        }
    }
}

@Composable
private fun BannerButton(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(50.dp)
            .pressable(pressedScale = 0.9f, onClick = onClick)
            .background(color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(icon, null, Modifier.size(23.dp), colorFilter = ColorFilter.tint(Color.White))
    }
}

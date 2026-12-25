package com.iosphone.app.ui.shell

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

private const val LENS_SHADER = """
uniform shader content;
uniform float2 center;
uniform float2 halfSize;
uniform float lift;
uniform float bend;
float capsule(float2 p, float2 h) {
    float r = min(h.x, h.y);
    float2 q = abs(p) - h + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
half4 main(float2 coord) {
    float2 p = coord - center;
    float d = capsule(p, halfSize);
    if (d > 0.0) {
        return content.eval(coord);
    }
    float r = min(halfSize.x, halfSize.y);
    float2 axis = float2(clamp(p.x, r - halfSize.x, halfSize.x - r), 0.0);
    float2 n = p - axis;
    float len = length(n);
    n = len > 0.001 ? n / len : float2(0.0);
    float edge = clamp(1.0 + d / bend, 0.0, 1.0);
    edge = edge * edge;
    float2 s = center + p / (1.0 + 0.22 * lift) + n * edge * bend * 0.85 * lift;
    float2 f = n * edge * bend * 0.2 * lift;
    half4 a = content.eval(s - f);
    half4 g = content.eval(s);
    half4 b = content.eval(s + f);
    return half4(a.r, g.g, b.b, max(g.a, max(a.a, b.a)));
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class TabLensEffect {
    private val shader = RuntimeShader(LENS_SHADER)

    fun build(cx: Float, cy: Float, halfW: Float, halfH: Float, lift: Float, bend: Float): RenderEffect {
        shader.setFloatUniform("center", cx, cy)
        shader.setFloatUniform("halfSize", halfW, halfH)
        shader.setFloatUniform("lift", lift)
        shader.setFloatUniform("bend", bend)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

fun DrawScope.drawTabLens(cx: Float, cy: Float, width: Float, height: Float, lift: Float, dark: Boolean) {
    if (lift <= 0.01f) return
    val a = lift.coerceIn(0f, 1f)
    val origin = Offset(cx - width / 2f, cy - height / 2f)
    val size = Size(width, height)
    val radius = CornerRadius(height / 2f, height / 2f)
    drawRoundRect(Color.Black.copy(alpha = (if (dark) 0.35f else 0.12f) * a), origin + Offset(0f, 3.dp.toPx()), size, radius, style = Stroke(5.dp.toPx()))
    drawRoundRect(Color.White.copy(alpha = (if (dark) 0.05f else 0.18f) * a), origin, size, radius)
    drawRoundRect(Color.White.copy(alpha = (if (dark) 0.07f else 0.30f) * a), origin, size, radius, style = Stroke(6.dp.toPx()))
    val rim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.85f * a),
        0.28f to Color.White.copy(alpha = 0.14f * a),
        0.72f to Color.White.copy(alpha = 0.10f * a),
        1f to Color.White.copy(alpha = 0.60f * a),
        startY = origin.y,
        endY = origin.y + height,
    )
    drawRoundRect(rim, origin, size, radius, style = Stroke(1.4.dp.toPx()))
    if (!dark) drawRoundRect(Color.Black.copy(alpha = 0.10f * a), origin, size, radius, style = Stroke(0.6.dp.toPx()))
}

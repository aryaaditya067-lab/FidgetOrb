package com.adityaarya.fidgetorb.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit

/** Each mode has its own colour world. */
object Tones {
    val SpinnerAccent = Color(0xFFFF7A2F)
    val SpinnerSurface = Color(0xFF1A2338)
    val BubbleAccent = Color(0xFF6FE6FF)
    val BubbleSurface = Color(0xFF0B3440)
    val StringAccent = Color(0xFFFFC857)
    val StringSurface = Color(0xFF2A1240)
    val DialAccent = Color(0xFFFFB020)
    val DialSurface = Color(0xFF26272C)
    val BallAccent = Color(0xFF7C8CFF)
    val BallSurface = Color(0xFF141A3A)
    val SwitchAccent = Color(0xFF3DFF9A)
    val SwitchSurface = Color(0xFF10261C)
    val LeverAccent = Color(0xFFFF3B5C)
    val LeverSurface = Color(0xFF2A0F16)
    val SpringAccent = Color(0xFFFF9F5A)
    val SpringSurface = Color(0xFF2B1A10)
    val Steel = Color(0xFFA7B0BF)
}

fun Color.shade(f: Float): Color = lerp(this, Color.Black, f.coerceIn(0f, 1f))
fun Color.tint(f: Float): Color = lerp(this, Color.White, f.coerceIn(0f, 1f))

/** Full-screen dish: lit from the top, falling off to black at the edge. */
fun DrawScope.surface(base: Color) {
    val r = size.minDimension / 2f
    drawRect(
        Brush.radialGradient(
            0f to base.tint(0.06f),
            0.55f to base.shade(0.35f),
            1f to Color.Black,
            center = center - Offset(0f, r * 0.35f),
            radius = r * 1.45f,
        )
    )
    // faint inner rim so the dish has an edge
    drawCircle(Color.White.copy(alpha = 0.05f), r - 4f, center, style = Stroke(3f))
}

/** Blurry contact shadow under an object, light comes from the top-left. */
fun DrawScope.softShadow(c: Offset, r: Float, strength: Float = 0.55f, lift: Float = 0.16f) {
    val at = c + Offset(r * lift * 0.6f, r * lift)
    val rr = r * 1.3f
    drawCircle(
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = strength),
            0.55f to Color.Black.copy(alpha = strength * 0.5f),
            1f to Color.Transparent,
            center = at, radius = rr,
        ),
        rr, at,
    )
}

/** Glossy ball. */
fun DrawScope.sphere(c: Offset, r: Float, color: Color, gloss: Float = 1f) {
    val hl = c + Offset(-0.34f * r, -0.4f * r)
    drawCircle(
        Brush.radialGradient(
            0f to color.tint(0.55f),
            0.3f to color,
            0.8f to color.shade(0.45f),
            1f to color.shade(0.72f),
            center = hl, radius = r * 1.65f,
        ),
        r, c,
    )
    // bounce light on the lower-right edge
    drawArc(
        color.tint(0.35f).copy(alpha = 0.45f), 15f, 80f, false,
        c - Offset(r * 0.86f, r * 0.86f), Size(r * 1.72f, r * 1.72f),
        style = Stroke(r * 0.09f, cap = StrokeCap.Round),
    )
    val hr = r * 0.5f
    drawCircle(
        Brush.radialGradient(0f to Color.White.copy(alpha = 0.5f * gloss), 1f to Color.Transparent, center = hl, radius = hr),
        hr, hl,
    )
    drawOval(
        Color.White.copy(alpha = 0.85f * gloss),
        topLeft = hl - Offset(r * 0.15f, r * 0.1f), size = Size(r * 0.3f, r * 0.2f),
    )
}

/** Bevelled ring: bright top-left edge, dark bottom-right edge. */
fun DrawScope.bevel(c: Offset, r: Float, width: Float, strength: Float = 1f) {
    drawCircle(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.55f * strength), Color.Transparent, Color.Black.copy(alpha = 0.6f * strength)),
            start = c - Offset(r, r), end = c + Offset(r, r),
        ),
        r - width / 2f, c, style = Stroke(width),
    )
}

/** Brushed/turned metal disc; the sheen stays put while the object turns, like real reflections. */
fun DrawScope.metalDisc(c: Offset, r: Float, tint: Color = Tones.Steel) {
    val a = tint.shade(0.45f)
    val b = tint
    val d = tint.tint(0.55f)
    drawCircle(Brush.sweepGradient(listOf(a, d, b, a, b, d, a, b, a), center = c), r, c)
    drawCircle(
        Brush.radialGradient(0f to Color.Transparent, 0.75f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f), center = c, radius = r),
        r, c,
    )
    bevel(c, r, r * 0.07f)
}

/** Glossy plastic slab. */
fun DrawScope.plastic(topLeft: Offset, rectSize: Size, corner: Float, color: Color) {
    val cr = CornerRadius(corner, corner)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(color.tint(0.25f), color, color.shade(0.45f)),
            startY = topLeft.y, endY = topLeft.y + rectSize.height,
        ),
        topLeft, rectSize, cr,
    )
    // top gloss strip
    val inset = rectSize.height * 0.12f
    drawRoundRect(
        Color.White.copy(alpha = 0.22f),
        topLeft + Offset(inset * 1.5f, inset * 0.6f),
        Size(rectSize.width - inset * 3f, rectSize.height * 0.28f),
        CornerRadius(corner * 0.6f, corner * 0.6f),
    )
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.5f)),
            startY = topLeft.y, endY = topLeft.y + rectSize.height,
        ),
        topLeft, rectSize, cr, style = Stroke(2.5f),
    )
}

/** Recessed groove (track) cut into the surface. */
fun DrawScope.groove(topLeft: Offset, rectSize: Size, corner: Float) {
    val cr = CornerRadius(corner, corner)
    drawRoundRect(Color.Black.copy(alpha = 0.55f), topLeft, rectSize, cr)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.7f), Color.White.copy(alpha = 0.12f)),
            startY = topLeft.y, endY = topLeft.y + rectSize.height,
        ),
        topLeft, rectSize, cr, style = Stroke(3f),
    )
}

/** Text that bounces every time [key] changes. */
@Composable
fun BumpText(
    text: String, key: Any, color: Color, size: TextUnit,
    modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Bold, bump: Float = 1.35f,
) {
    val s = remember { Animatable(1f) }
    LaunchedEffect(key) {
        s.snapTo(bump)
        s.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 650f))
    }
    BasicText(
        text,
        modifier.graphicsLayer { scaleX = s.value; scaleY = s.value },
        style = TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = TextAlign.Center),
    )
}

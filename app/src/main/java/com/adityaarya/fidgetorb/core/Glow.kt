package com.adityaarya.fidgetorb.core

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** Flat, soft white-lavender on pure black. */
object Palette {
    val Core = Color(0xFFF3F1FA)   // main white (slightly lavender)
    val Glow = Color(0xFFCAC5EC)   // lavender fill
    val Soft = Color(0xFFB4B0CF)   // secondary detail
    val Dim = Color(0xFF55535F)    // inactive outlines
    val Hot = Color(0xFFFFFFFF)    // pure white accent
    val Shade = Color(0xFF8C889E)  // bearing grey
}

val PIf: Float = Math.PI.toFloat()
val TAU: Float = (2.0 * Math.PI).toFloat()

fun wrapAngle(d: Float): Float {
    var x = d
    while (x > PIf) x -= TAU
    while (x < -PIf) x += TAU
    return x
}

fun Float.deg(): Float = this * 180f / PIf

// Neon bloom: wide faint strokes added on top of each other (additive = real light),
// then a thin bright core.
// Flat style: no bloom layers (crisp, and very cheap to draw).
private val GLOW_W = floatArrayOf()
private val GLOW_A = floatArrayOf()
private val ADD = BlendMode.Plus

private fun coreAlpha(k: Float) = 0.35f + 0.65f * k

fun DrawScope.glowLine(
    a: Offset, b: Offset, width: Float, intensity: Float = 1f,
    core: Color = Palette.Core, glow: Color = Palette.Glow,
) {
    val k = intensity.coerceIn(0f, 1f)
    for (i in GLOW_W.indices) {
        drawLine(glow.copy(alpha = GLOW_A[i] * k), a, b, strokeWidth = width * GLOW_W[i], cap = StrokeCap.Round, blendMode = ADD)
    }
    drawLine(core.copy(alpha = coreAlpha(k)), a, b, strokeWidth = width, cap = StrokeCap.Round)
}

fun DrawScope.glowPath(
    path: Path, width: Float, intensity: Float = 1f,
    core: Color = Palette.Core, glow: Color = Palette.Glow,
) {
    val k = intensity.coerceIn(0f, 1f)
    for (i in GLOW_W.indices) {
        drawPath(
            path, glow.copy(alpha = GLOW_A[i] * k),
            style = Stroke(width = width * GLOW_W[i], cap = StrokeCap.Round, join = StrokeJoin.Round),
            blendMode = ADD,
        )
    }
    drawPath(
        path, core.copy(alpha = coreAlpha(k)),
        style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

fun DrawScope.glowRing(
    c: Offset, radius: Float, width: Float, intensity: Float = 1f,
    core: Color = Palette.Core, glow: Color = Palette.Glow,
) {
    val k = intensity.coerceIn(0f, 1f)
    for (i in GLOW_W.indices) {
        drawCircle(glow.copy(alpha = GLOW_A[i] * k), radius, c, style = Stroke(width * GLOW_W[i]), blendMode = ADD)
    }
    drawCircle(core.copy(alpha = coreAlpha(k)), radius, c, style = Stroke(width))
}

fun DrawScope.glowDot(
    c: Offset, radius: Float, intensity: Float = 1f,
    core: Color = Palette.Core, glow: Color = Palette.Glow,
) {
    val k = intensity.coerceIn(0f, 1f)
    drawCircle(core.copy(alpha = coreAlpha(k)), radius, c)
}

fun DrawScope.glowRoundRect(
    topLeft: Offset, rectSize: Size, corner: Float, width: Float, intensity: Float = 1f,
    core: Color = Palette.Core, glow: Color = Palette.Glow,
) {
    val k = intensity.coerceIn(0f, 1f)
    val cr = CornerRadius(corner, corner)
    for (i in GLOW_W.indices) {
        drawRoundRect(glow.copy(alpha = GLOW_A[i] * k), topLeft, rectSize, cr, style = Stroke(width * GLOW_W[i]), blendMode = ADD)
    }
    drawRoundRect(core.copy(alpha = coreAlpha(k)), topLeft, rectSize, cr, style = Stroke(width))
}

/** Faint outline of the round display. */
fun DrawScope.rim(alpha: Float = 0.35f) {
    drawCircle(Palette.Dim.copy(alpha = alpha), size.minDimension / 2f - 3f, center, style = Stroke(2f))
}

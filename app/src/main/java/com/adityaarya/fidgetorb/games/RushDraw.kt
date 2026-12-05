package com.adityaarya.fidgetorb.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max

internal val TAIL = Color(0xFFFF2D3D)
internal val TAIL_DIM = Color(0xFFC21F2E)
internal val AMBER = Color(0xFFFFB020)
internal val SODIUM = Color(0xFFFFB347)
internal val TUN_FOG = Color(0xFF110E20)
internal val TUN_WALL_A = Color(0xFF2A2547)
internal val TUN_WALL_B = Color(0xFF221E3B)
internal val TUN_CEIL = Color(0xFF181530)
private val GLASS = Color(0xFF1A2030)
private val TYRE = Color(0xFF0B0B10)
private val FROND_X = floatArrayOf(-1f, -0.7f, -0.3f, 0.3f, 0.7f, 1f)

/** Trapezoid centred on x1/x2 with half widths w1/w2 (one road slice). */
internal fun DrawScope.rQuad(p: Path, x1: Float, y1: Float, w1: Float, x2: Float, y2: Float, w2: Float, c: Color) {
    p.reset()
    p.moveTo(x1 - w1, y1)
    p.lineTo(x2 - w2, y2)
    p.lineTo(x2 + w2, y2)
    p.lineTo(x1 + w1, y1)
    p.close()
    drawPath(p, c)
}

internal fun DrawScope.rQuad4(p: Path, ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float, c: Color) {
    p.reset()
    p.moveTo(ax, ay)
    p.lineTo(bx, by)
    p.lineTo(cx, cy)
    p.lineTo(dx, dy)
    p.close()
    drawPath(p, c)
}

/** Two parallax silhouette layers that morph between stage styles. */
internal fun DrawScope.rushMountains(p: Path, a: Int, b: Int, t: Float, layer: Int, shift: Float, hy: Float, r: Float, hMax: Float, c: Color) {
    p.reset()
    val x0 = -size.width * 0.12f
    val x1 = size.width * 1.12f
    val step = r * 0.025f
    p.moveTo(x0, hy + 2f)
    var x = x0
    while (x <= x1 + step) {
        val u = (x - shift) / r
        var hv = rMountain(a, u, layer)
        if (b != a && t > 0f) hv += (rMountain(b, u, layer) - hv) * t
        p.lineTo(x, hy - hv * hMax)
        x += step
    }
    p.lineTo(x1 + step, hy + 2f)
    p.close()
    drawPath(p, c)
}

/**
 * A car seen from behind. (x, y) = middle of where the tyres touch the road, w = body width in px.
 * style: 0 coupe, 1 sport (spoiler), 2 muscle (stripes), 3 hyper (wing + light bar), 4 truck, 5 bike, 6 sedan, 7 SUV.
 */
internal fun DrawScope.rushCar(
    p: Path, x: Float, y: Float, w: Float, style: Int, body: Color, accent: Color,
    fog: Float, fogC: Color, brake: Float, flame: Float, flameC: Color, blink: Int, glow: Color,
) {
    val a = 1f - fog
    val b = lerp(body, fogC, fog)
    val tail = lerp(if (brake > 0.5f) TAIL else TAIL_DIM, fogC, fog * 0.5f)
    if (w < 9f) {
        drawRect(b, Offset(x - w / 2f, y - w * 0.5f), Size(w, w * 0.43f))
        drawRect(tail, Offset(x - w / 2f, y - w * 0.4f), Size(w, max(1f, w * 0.1f)))
        return
    }
    val dark = lerp(TYRE, fogC, fog)
    if (glow.alpha > 0f) drawOval(glow.copy(alpha = 0.5f * a), Offset(x - w * 0.64f, y - w * 0.1f), Size(w * 1.28f, w * 0.22f))
    drawOval(Color.Black.copy(alpha = 0.42f * a), Offset(x - w * 0.56f, y - w * 0.065f), Size(w * 1.12f, w * 0.13f))

    if (style == 4) { // box truck
        val tw = w * 0.24f
        drawRoundRect(dark, Offset(x - w * 0.48f, y - w * 0.15f), Size(tw, w * 0.15f), CornerRadius(tw * 0.15f))
        drawRoundRect(dark, Offset(x + w * 0.48f - tw, y - w * 0.15f), Size(tw, w * 0.15f), CornerRadius(tw * 0.15f))
        val top = y - w * 1.1f
        val bot = y - w * 0.17f
        drawRoundRect(b, Offset(x - w / 2f, top), Size(w, bot - top), CornerRadius(w * 0.04f))
        drawRect(lerp(b, Color.Black, 0.2f), Offset(x - w / 2f, bot - (bot - top) * 0.16f), Size(w, (bot - top) * 0.16f))
        val seam = lerp(b, Color.Black, 0.35f)
        val lw = max(1f, w * 0.014f)
        drawLine(seam, Offset(x, top + w * 0.04f), Offset(x, bot - w * 0.02f), lw)
        for (k in 1..3) {
            val yy = top + (bot - top) * k / 4f
            drawLine(seam.copy(alpha = 0.45f * a), Offset(x - w * 0.47f, yy), Offset(x + w * 0.47f, yy), lw * 0.7f)
        }
        drawLine(seam, Offset(x - w * 0.06f, top + (bot - top) * 0.55f), Offset(x - w * 0.06f, top + (bot - top) * 0.7f), lw * 1.8f, StrokeCap.Round)
        drawLine(seam, Offset(x + w * 0.06f, top + (bot - top) * 0.55f), Offset(x + w * 0.06f, top + (bot - top) * 0.7f), lw * 1.8f, StrokeCap.Round)
        drawRect(dark, Offset(x - w * 0.5f, bot), Size(w, w * 0.06f))
        drawRect(tail, Offset(x - w * 0.46f, bot - w * 0.1f), Size(w * 0.09f, w * 0.07f))
        drawRect(tail, Offset(x + w * 0.37f, bot - w * 0.1f), Size(w * 0.09f, w * 0.07f))
        if (blink != 0) drawCircle(lerp(AMBER, fogC, fog), w * 0.05f, Offset(x + blink * w * 0.41f, bot - w * 0.16f))
        return
    }
    if (style == 5) { // motorbike + rider
        drawRoundRect(dark, Offset(x - w * 0.13f, y - w * 0.55f), Size(w * 0.26f, w * 0.55f), CornerRadius(w * 0.12f))
        drawRoundRect(lerp(Color(0xFF2B2D36), fogC, fog), Offset(x - w * 0.3f, y - w * 0.82f), Size(w * 0.6f, w * 0.32f), CornerRadius(w * 0.12f))
        drawRoundRect(b, Offset(x - w * 0.34f, y - w * 1.45f), Size(w * 0.68f, w * 0.72f), CornerRadius(w * 0.26f))
        drawCircle(lerp(Color(0xFFF2F2F7), fogC, fog), w * 0.25f, Offset(x, y - w * 1.6f))
        drawRoundRect(tail, Offset(x - w * 0.16f, y - w * 0.62f), Size(w * 0.32f, w * 0.09f), CornerRadius(w * 0.04f))
        return
    }

    val tall = style == 7
    val tW = w * 0.17f
    val tH = w * 0.15f
    drawRoundRect(dark, Offset(x - w * 0.47f, y - tH), Size(tW, tH), CornerRadius(tW * 0.25f))
    drawRoundRect(dark, Offset(x + w * 0.47f - tW, y - tH), Size(tW, tH), CornerRadius(tW * 0.25f))
    val bodyTop = y - w * when (style) { 7 -> 0.48f; 3 -> 0.33f; 6 -> 0.39f; else -> 0.37f }
    val bodyBot = y - w * 0.07f
    val roofY = y - w * when (style) { 3 -> 0.5f; 2 -> 0.58f; 6 -> 0.63f; 7 -> 0.8f; else -> 0.56f }
    val roofHalf = w * when (style) { 2 -> 0.3f; 3 -> 0.24f; 7 -> 0.38f; 6 -> 0.31f; else -> 0.27f }
    val shoulder = w * (if (tall) 0.47f else 0.43f)

    // cabin shell and rear glass
    p.reset()
    p.moveTo(x - shoulder, bodyTop + 1f)
    p.lineTo(x - roofHalf, roofY)
    p.lineTo(x + roofHalf, roofY)
    p.lineTo(x + shoulder, bodyTop + 1f)
    p.close()
    drawPath(p, b)
    val gi = w * 0.035f
    p.reset()
    p.moveTo(x - shoulder + gi * 2f, bodyTop + 1f)
    p.lineTo(x - roofHalf + gi, roofY + gi)
    p.lineTo(x + roofHalf - gi, roofY + gi)
    p.lineTo(x + shoulder - gi * 2f, bodyTop + 1f)
    p.close()
    drawPath(p, lerp(GLASS, fogC, fog))
    if (w > 18f) {
        drawLine(Color.White.copy(alpha = 0.2f * a), Offset(x - roofHalf * 0.45f, roofY + gi * 2f), Offset(x - shoulder * 0.5f, bodyTop - gi * 0.5f), max(1f, w * 0.03f), StrokeCap.Round)
        drawLine(lerp(b, Color.White, 0.4f), Offset(x - roofHalf, roofY + 0.5f), Offset(x + roofHalf, roofY + 0.5f), max(1f, w * 0.016f))
    }

    // body, lower shade, crease highlight, diffuser
    val bh = bodyBot - bodyTop
    drawRoundRect(b, Offset(x - w / 2f, bodyTop), Size(w, bh), CornerRadius(w * 0.1f))
    drawRoundRect(lerp(b, Color.Black, 0.25f), Offset(x - w / 2f, bodyTop + bh * 0.58f), Size(w, bh * 0.42f), CornerRadius(w * 0.1f))
    if (w > 14f) drawLine(lerp(b, Color.White, 0.45f), Offset(x - w * 0.42f, bodyTop + 1.5f), Offset(x + w * 0.42f, bodyTop + 1.5f), max(1f, w * 0.016f), StrokeCap.Round)
    drawRoundRect(dark, Offset(x - w * 0.42f, bodyBot - w * 0.065f), Size(w * 0.84f, w * 0.065f), CornerRadius(w * 0.03f))

    if (style == 2) { // twin racing stripes
        val st = lerp(accent, fogC, fog)
        drawRect(st, Offset(x - w * 0.085f, bodyTop), Size(w * 0.05f, bh * 0.8f))
        drawRect(st, Offset(x + w * 0.035f, bodyTop), Size(w * 0.05f, bh * 0.8f))
        drawRect(st, Offset(x - w * 0.085f, roofY), Size(w * 0.05f, gi))
        drawRect(st, Offset(x + w * 0.035f, roofY), Size(w * 0.05f, gi))
    }

    // tail lights with a soft red glow
    val ly = bodyTop + w * 0.06f
    val lh = w * 0.075f
    if (w > 14f) {
        val ga = (0.2f + 0.4f * brake) * a
        drawRoundRect(TAIL.copy(alpha = ga), Offset(x - w * 0.53f, ly - lh * 0.8f), Size(w * 0.38f, lh * 2.6f), CornerRadius(lh))
        drawRoundRect(TAIL.copy(alpha = ga), Offset(x + w * 0.15f, ly - lh * 0.8f), Size(w * 0.38f, lh * 2.6f), CornerRadius(lh))
    }
    drawRoundRect(tail, Offset(x - w * 0.46f, ly), Size(w * 0.27f, lh), CornerRadius(lh / 2f))
    drawRoundRect(tail, Offset(x + w * 0.19f, ly), Size(w * 0.27f, lh), CornerRadius(lh / 2f))
    if (style == 3) {
        drawLine(tail, Offset(x - w * 0.19f, ly + lh / 2f), Offset(x + w * 0.19f, ly + lh / 2f), max(1f, lh * 0.35f))
    } else if (w > 14f) {
        drawRoundRect(lerp(Color(0xFFEDEDF2), fogC, fog), Offset(x - w * 0.085f, bodyTop + w * 0.17f), Size(w * 0.17f, w * 0.055f), CornerRadius(w * 0.012f))
    }

    // exhausts, with a flame pointing at the camera on nitro / boost
    var side = -1f
    repeat(2) {
        val ex = Offset(x + side * w * 0.3f, bodyBot - w * 0.02f)
        drawCircle(dark, w * 0.035f, ex)
        if (flame > 0f) {
            drawCircle(flameC.copy(alpha = 0.5f), w * 0.11f * flame, ex)
            drawCircle(Color.White, w * 0.045f * flame, ex)
        }
        side = 1f
    }

    if (style == 1) { // ducktail spoiler
        drawRoundRect(lerp(accent, fogC, fog), Offset(x - w * 0.48f, bodyTop - w * 0.05f), Size(w * 0.96f, w * 0.05f), CornerRadius(w * 0.02f))
    } else if (style == 3) { // big wing on posts
        val wc = lerp(accent, fogC, fog)
        val wy = roofY - w * 0.06f
        val pw = max(1f, w * 0.03f)
        drawLine(wc, Offset(x - w * 0.24f, bodyTop + 1f), Offset(x - w * 0.24f, wy), pw)
        drawLine(wc, Offset(x + w * 0.24f, bodyTop + 1f), Offset(x + w * 0.24f, wy), pw)
        drawRoundRect(wc, Offset(x - w * 0.54f, wy - w * 0.05f), Size(w * 1.08f, w * 0.05f), CornerRadius(w * 0.02f))
    }
    if (blink != 0) drawCircle(lerp(AMBER, fogC, fog), w * 0.05f, Offset(x + blink * w * 0.47f, ly + lh / 2f))
}

// ---------------------------------------------------------------- roadside props

internal fun DrawScope.rushPalm(p: Path, x: Float, y: Float, u: Float, fog: Float, fogC: Color, lean: Float) {
    val c = lerp(Color(0xFF2A1638), fogC, fog)
    val h = u * 2.3f
    val tx = x + lean * u * 0.45f
    val ty = y - h
    p.reset()
    p.moveTo(x, y)
    p.quadraticBezierTo(x + lean * u * 0.05f, y - h * 0.55f, tx, ty)
    drawPath(p, c, style = Stroke(max(1f, u * 0.11f), cap = StrokeCap.Round))
    val sw = Stroke(max(1f, u * 0.085f), cap = StrokeCap.Round)
    for (k in 0 until 6) {
        val dx = FROND_X[k]
        val len = u * (0.95f + 0.12f * (k % 2))
        p.reset()
        p.moveTo(tx, ty)
        p.quadraticBezierTo(tx + dx * len * 0.55f, ty - len * 0.32f, tx + dx * len, ty + len * (0.12f + 0.4f * abs(dx)))
        drawPath(p, c, style = sw)
    }
    drawCircle(c, u * 0.1f, Offset(tx, ty + u * 0.06f))
}

internal fun DrawScope.rushLamp(x: Float, y: Float, u: Float, dir: Float, fog: Float, fogC: Color, light: Color) {
    val a = 1f - fog
    val hgt = u * 1.75f
    val lw = max(1f, u * 0.04f)
    val pole = lerp(Color(0xFF3A3D55), fogC, fog)
    drawLine(pole, Offset(x, y), Offset(x, y - hgt), lw)
    val ax = x + dir * u * 0.36f
    drawLine(pole, Offset(x, y - hgt), Offset(ax, y - hgt), lw)
    drawCircle(light.copy(alpha = 0.22f * a), u * 0.32f, Offset(ax, y - hgt + lw))
    drawCircle(lerp(Color.White, light, 0.4f).copy(alpha = a), max(1f, u * 0.06f), Offset(ax, y - hgt + lw))
}

internal fun DrawScope.rushBuilding(x: Float, y: Float, u: Float, side: Float, seed: Int, fog: Float, fogC: Color) {
    val h1 = rHash(seed)
    val h2 = rHash(seed + 31)
    val h3 = rHash(seed + 77)
    val bw = u * (1.3f + h1 * 1.3f)
    val bh = u * (2.6f + h2 * 4.2f)
    val left = if (side < 0f) x - bw else x
    val base = lerp(Color(0xFF181B36), Color(0xFF2A1E48), h3)
    val col = lerp(base, fogC, fog)
    drawRect(col, Offset(left, y - bh), Size(bw, bh))
    if (u < 5f) return
    val a = 1f - fog
    val win = if (h3 > 0.5f) Color(0xFFFFD36B) else Color(0xFF7FE9FF)
    val rows = (bh / (u * 0.5f)).toInt().coerceAtMost(7)
    for (rw in 0 until rows) {
        if (rHash(seed + rw * 13) < 0.3f) continue
        drawRect(win.copy(alpha = 0.75f * a), Offset(left + bw * 0.1f, y - bh + u * 0.3f + rw * u * 0.5f), Size(bw * 0.8f, u * 0.16f))
    }
    val lw = max(1f, u * 0.08f)
    drawLine(col, Offset(left + bw * 0.37f, y - bh), Offset(left + bw * 0.37f, y), lw)
    drawLine(col, Offset(left + bw * 0.63f, y - bh), Offset(left + bw * 0.63f, y), lw)
    if (h1 > 0.55f) drawLine((if (h2 > 0.5f) Color(0xFFFF2BD6) else Color(0xFF19E3FF)).copy(alpha = a), Offset(left, y - bh), Offset(left + bw, y - bh), max(1f, u * 0.06f))
}

internal fun DrawScope.rushCactus(x: Float, y: Float, u: Float, fog: Float, fogC: Color, seed: Float) {
    val c = lerp(Color(0xFF2E8B57), fogC, fog)
    val th = u * (1.1f + seed * 0.5f)
    val tw = u * 0.18f
    drawRoundRect(c, Offset(x - tw / 2f, y - th), Size(tw, th), CornerRadius(tw / 2f))
    val aw = max(1f, u * 0.13f)
    drawLine(c, Offset(x, y - th * 0.5f), Offset(x - u * 0.28f, y - th * 0.5f), aw, StrokeCap.Round)
    drawLine(c, Offset(x - u * 0.28f, y - th * 0.5f), Offset(x - u * 0.28f, y - th * 0.8f), aw, StrokeCap.Round)
    drawLine(c, Offset(x, y - th * 0.62f), Offset(x + u * 0.26f, y - th * 0.62f), aw, StrokeCap.Round)
    drawLine(c, Offset(x + u * 0.26f, y - th * 0.62f), Offset(x + u * 0.26f, y - th * 0.92f), aw, StrokeCap.Round)
}

internal fun DrawScope.rushRock(p: Path, x: Float, y: Float, u: Float, fog: Float, fogC: Color, seed: Float) {
    val c = lerp(Color(0xFFA0603A), fogC, fog)
    val w = u * (0.5f + seed * 0.5f)
    val h = u * (0.35f + seed * 0.3f)
    p.reset()
    p.moveTo(x - w, y)
    p.lineTo(x - w * 0.7f, y - h * 0.7f)
    p.lineTo(x - w * 0.2f, y - h)
    p.lineTo(x + w * 0.5f, y - h * 0.8f)
    p.lineTo(x + w, y)
    p.close()
    drawPath(p, c)
    drawLine(lerp(c, Color.Black, 0.25f), Offset(x - w * 0.2f, y - h), Offset(x + w * 0.1f, y), max(1f, u * 0.03f))
}

internal fun DrawScope.rushPole(x: Float, y: Float, u: Float, fog: Float, fogC: Color) {
    val c = lerp(Color(0xFF5A3E2E), fogC, fog)
    val lw = max(1f, u * 0.06f)
    drawLine(c, Offset(x, y), Offset(x, y - u * 2f), lw)
    drawLine(c, Offset(x - u * 0.3f, y - u * 1.85f), Offset(x + u * 0.3f, y - u * 1.85f), lw)
}

internal fun DrawScope.rushPine(p: Path, x: Float, y: Float, u: Float, fog: Float, fogC: Color, seed: Float) {
    val g = lerp(lerp(Color(0xFF1E5A46), Color(0xFF2C6B52), seed), fogC, fog)
    val s = 0.8f + seed * 0.5f
    drawRect(lerp(Color(0xFF4A3426), fogC, fog), Offset(x - u * 0.05f * s, y - u * 0.3f * s), Size(u * 0.1f * s, u * 0.3f * s))
    for (k in 0 until 3) {
        val base = y - u * s * (0.25f + k * 0.42f)
        val hw = u * s * (0.55f - k * 0.13f)
        val top = base - u * s * 0.62f
        p.reset()
        p.moveTo(x - hw, base)
        p.lineTo(x, top)
        p.lineTo(x + hw, base)
        p.close()
        drawPath(p, g)
        if (k == 2) {
            p.reset()
            p.moveTo(x - hw * 0.38f, top + u * s * 0.22f)
            p.lineTo(x, top)
            p.lineTo(x + hw * 0.38f, top + u * s * 0.22f)
            p.close()
            drawPath(p, lerp(Color(0xFFF7FBFF), fogC, fog))
        }
    }
}

/** Yellow bend-warning board on the outside of a curve; arrows point the way the road goes. */
internal fun DrawScope.rushChevron(p: Path, x: Float, y: Float, u: Float, dir: Float, fog: Float, fogC: Color) {
    val board = lerp(Color(0xFFFFC43D), fogC, fog)
    val ink = lerp(Color(0xFF15161C), fogC, fog)
    drawLine(lerp(Color(0xFF5B5E6E), fogC, fog), Offset(x, y), Offset(x, y - u * 0.7f), max(1f, u * 0.04f))
    val bw = u * 0.62f
    val bh = u * 0.38f
    val top = y - u * 1.08f
    drawRect(board, Offset(x - bw / 2f, top), Size(bw, bh))
    if (u < 6f) return
    val sw = Stroke(max(1f, u * 0.07f), cap = StrokeCap.Square, join = StrokeJoin.Miter)
    for (k in 0 until 2) {
        val cxk = x + (k - 0.5f) * bw * 0.36f
        p.reset()
        p.moveTo(cxk - dir * bw * 0.1f, top + bh * 0.2f)
        p.lineTo(cxk + dir * bw * 0.1f, top + bh * 0.5f)
        p.lineTo(cxk - dir * bw * 0.1f, top + bh * 0.8f)
        drawPath(p, ink, style = sw)
    }
}

internal fun DrawScope.rushBillboard(x: Float, y: Float, u: Float, stage: Int, fog: Float, fogC: Color, tp: android.graphics.Paint) {
    val post = lerp(Color(0xFF3A3D4A), fogC, fog)
    val lw = max(1f, u * 0.06f)
    val bw = u * 1.5f
    val bh = u * 0.62f
    val top = y - u * 1.9f
    drawLine(post, Offset(x - bw * 0.3f, y), Offset(x - bw * 0.3f, top + bh), lw)
    drawLine(post, Offset(x + bw * 0.3f, y), Offset(x + bw * 0.3f, top + bh), lw)
    val bg = when (stage) { 1 -> Color(0xFF14102A); 2 -> Color(0xFF0FB5AE); 3 -> Color(0xFF1E3A8A); else -> Color(0xFFFF5C7A) }
    drawRect(lerp(bg, fogC, fog), Offset(x - bw / 2f, top), Size(bw, bh))
    if (stage == 1) drawRect(lerp(Color(0xFFFF2BD6), fogC, fog), Offset(x - bw / 2f, top), Size(bw, bh), style = Stroke(max(1f, u * 0.05f)))
    if (u > 9f) {
        tp.textSize = bh * 0.4f
        tp.color = lerp(Color.White, fogC, fog).toArgb()
        drawIntoCanvas { it.nativeCanvas.drawText("FIDGET ORB", x, top + bh * 0.64f, tp) }
    }
}

/** Gantry across the road. kind: 0 start, 1 checkpoint, 2 finish. */
internal fun DrawScope.rushGate(x: Float, y: Float, u: Float, kind: Int, fog: Float, fogC: Color, tp: android.graphics.Paint) {
    val half = u * 1.6f
    val top = y - u * 2.05f
    val pw = max(1.5f, u * 0.14f)
    val pillar = lerp(Color(0xFF2B2E3D), fogC, fog)
    drawRect(pillar, Offset(x - half - pw / 2f, top), Size(pw, y - top))
    drawRect(pillar, Offset(x + half - pw / 2f, top), Size(pw, y - top))
    val bh = u * 0.42f
    val bannerC = when (kind) { 0 -> Color(0xFFE63946); 1 -> Color(0xFF0FB5AE); else -> Color(0xFF111216) }
    drawRect(lerp(bannerC, fogC, fog), Offset(x - half - pw / 2f, top), Size(half * 2f + pw, bh))
    if (kind == 2 && u > 5f) {
        val n = 12
        val sq = half * 2f / n
        val white = lerp(Color.White, fogC, fog)
        for (k in 0 until n) {
            val yy = if (k % 2 == 0) top else top + bh * 0.78f
            drawRect(white, Offset(x - half + k * sq, yy), Size(sq, bh * 0.22f))
        }
    }
    if (u > 8f) {
        tp.textSize = bh * 0.5f
        tp.color = lerp(Color.White, fogC, fog).toArgb()
        val label = when (kind) { 0 -> "START"; 1 -> "CHECKPOINT"; else -> "FINISH" }
        drawIntoCanvas { it.nativeCanvas.drawText(label, x, top + bh * 0.68f, tp) }
    }
    val lc = lerp(if (kind == 1) Color(0xFF7FFFD4) else Color(0xFFFFE08A), fogC, fog)
    drawCircle(lc, max(1f, u * 0.06f), Offset(x - half, top + bh + u * 0.15f))
    drawCircle(lc, max(1f, u * 0.06f), Offset(x + half, top + bh + u * 0.15f))
}

/** Everything outside the tunnel mouth at one depth: walls left/right, ceiling above. */
internal fun DrawScope.rushTunnelRing(ceil: Float, floor: Float, wl: Float, wr: Float, wallC: Color, ceilC: Color) {
    val left = -size.width * 0.12f
    val right = size.width * 1.12f
    val top = -size.height * 0.12f
    if (ceil > top) drawRect(ceilC, Offset(left, top), Size(right - left, ceil - top))
    if (floor > ceil) {
        if (wl > left) drawRect(wallC, Offset(left, ceil), Size(wl - left, floor - ceil))
        if (wr < right) drawRect(wallC, Offset(wr, ceil), Size(right - wr, floor - ceil))
    }
}

/** Neon-trimmed block the city tunnel dives into, seen from outside. */
internal fun DrawScope.rushTunnelFacade(x: Float, y: Float, u: Float, fog: Float, fogC: Color) {
    val fw = 7f * u
    val fh = 4.2f * u
    val ceil = y - RTUN_H * u
    val wl = x - RTUN_W * u
    val wr = x + RTUN_W * u
    val c = lerp(Color(0xFF26233F), fogC, fog)
    drawRect(c, Offset(x - fw, y - fh), Size(fw * 2f, fh - RTUN_H * u))
    drawRect(c, Offset(x - fw, ceil), Size(wl - (x - fw), RTUN_H * u))
    drawRect(c, Offset(wr, ceil), Size(x + fw - wr, RTUN_H * u))
    val a = 1f - fog
    drawRect(Color(0xFF19E3FF).copy(alpha = a), Offset(wl, ceil), Size(wr - wl, y - ceil), style = Stroke(max(1f, u * 0.06f)))
    drawRect(Color(0xFFFF2BD6).copy(alpha = a), Offset(x - u * 0.9f, ceil - u * 0.55f), Size(u * 1.8f, u * 0.26f))
    if (u > 6f) {
        for (k in 0 until 6) {
            val wx = x - fw * 0.9f + k * fw * 0.33f
            if (wx > wl - u * 0.6f && wx < wr) continue
            drawRect(Color(0xFFFFD36B).copy(alpha = 0.55f * a), Offset(wx, y - fh * 0.8f), Size(fw * 0.16f, u * 0.14f))
            drawRect(Color(0xFF7FE9FF).copy(alpha = 0.45f * a), Offset(wx, y - fh * 0.62f), Size(fw * 0.16f, u * 0.14f))
        }
    }
}

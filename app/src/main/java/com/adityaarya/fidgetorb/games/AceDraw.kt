package com.adityaarya.fidgetorb.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.adityaarya.fidgetorb.core.TAU
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Brushes and paths that only change with the stage, kept between frames. */
internal class AceCache {
    var sky: Brush? = null
    var ground: Brush? = null
    var sunGlow: Brush? = null
    var key = -1
    var keyHy = 0f
    var vignette: Brush? = null
    var hurt: Brush? = null
    var vigR = 0f
    val path = Path()
    val path2 = Path()
}

private val CANYON_L = arrayOf(Color(0xFF6E331E), Color(0xFF8E4428), Color(0xFF7A3A22))
private val CANYON_R = arrayOf(Color(0xFFA34B28), Color(0xFFC86A3A), Color(0xFFB8582F))
private val CANYON_H = floatArrayOf(0f, 3.2f, 6.8f, 11f)
private val CLOUD_P = floatArrayOf(
    0f, 0f, 1f, -0.95f, -0.18f, 0.72f, 0.98f, -0.12f, 0.76f,
    -0.45f, 0.36f, 0.66f, 0.52f, 0.4f, 0.6f, 0.05f, -0.3f, 0.85f,
)

/** Sky gradient, stars, sun or moon with glow, distant silhouettes and the ground/sea base. */
internal fun DrawScope.aceBackdrop(R: AceRender, c: AceCache, th: AceTheme, themeIdx: Int, time: Float, skyShift: Float) {
    val wv = size.width
    val hv = size.height
    val r = R.r
    val hy = R.hy
    if (c.key != themeIdx || c.keyHy != hy) {
        c.sky = Brush.verticalGradient(0f to th.skyTop, 0.6f to th.skyMid, 1f to th.skyLow, startY = -hv * 0.2f, endY = hy)
        c.ground = Brush.verticalGradient(0f to th.haze, 0.18f to th.groundB, 1f to th.groundNear, startY = hy, endY = hv * 1.1f)
        c.sunGlow = Brush.radialGradient(listOf(th.sunGlow.copy(alpha = 0.55f), th.sunGlow.copy(alpha = 0f)), Offset(R.cx + th.sunAx * r, hy - th.sunAy * r), r * (th.sunR * 5f + 0.05f))
        c.key = themeIdx
        c.keyHy = hy
    }
    drawRect(c.sky!!, Offset(-wv * 0.6f, -hv * 0.6f), Size(wv * 2.2f, hy + hv * 0.6f + 1f))
    if (th.kind == 2) {
        for (k in 0 until 26) {
            val sx = (rHash(k) * 1.6f - 0.3f) * wv
            val sy = -hv * 0.2f + (hy + hv * 0.2f) * 0.85f * rHash(k + 40)
            val tw = 0.5f + 0.5f * sin(time * (1.2f + rHash(k + 9) * 2f) + k)
            drawCircle(Color.White.copy(alpha = 0.25f + 0.45f * tw * rHash(k + 3)), 0.8f + rHash(k + 5) * 1.2f, Offset(sx, sy))
        }
    }
    val sun = Offset(R.cx + th.sunAx * r, hy - th.sunAy * r)
    drawCircle(c.sunGlow!!, r * (th.sunR * 5f + 0.05f), sun)
    drawCircle(th.sun.copy(alpha = 0.35f), r * th.sunR * 1.5f, sun)
    drawCircle(th.sun, r * th.sunR, sun)

    // distant silhouettes, scrolling gently with your sideways movement
    if (th.mtnStyle >= 0) {
        val p = c.path
        p.reset()
        val x0 = -wv * 0.6f
        val x1 = wv * 1.6f
        val step = r * 0.03f
        p.moveTo(x0, hy + 2f)
        var x = x0
        while (x <= x1 + step) {
            val u = (x - skyShift) / r
            var hgt = rMountain(th.mtnStyle, u, 0)
            if (th.kind == 0) hgt = ((hgt - 0.62f) * 3f).coerceIn(0f, 1f) * 0.35f
            p.lineTo(x, hy - hgt * r * 0.13f)
            x += step
        }
        p.lineTo(x1 + step, hy + 2f)
        p.close()
        drawPath(p, th.mtn)
    }
    drawRect(c.ground!!, Offset(-wv * 0.6f, hy), Size(wv * 2.2f, hv * 1.6f))
}

/** Bands of sea / sand / cloud floor rushing towards you, plus sun glitter on the ocean. */
internal fun DrawScope.aceGround(R: AceRender, th: AceTheme, time: Float) {
    val wv = size.width
    val hv = size.height
    val r = R.r
    val hy = R.hy
    val len = 5f
    val n0 = floor((R.camZ + 1.2f) / len).toInt()
    for (n in n0 + 26 downTo n0) {
        var dz0 = n * len - R.camZ
        if (dz0 < 1.2f) dz0 = 1.2f
        val dz1 = dz0 + len
        val y0 = hy + R.camY * R.f / dz0 * r
        val y1 = hy + R.camY * R.f / dz1 * r
        if (y0 - y1 < 0.6f) continue
        val fog = (dz0 / ACE_VIEW).coerceIn(0f, 1f)
        if (n % 2 == 0) {
            drawRect(th.groundA.copy(alpha = 0.5f * (1f - fog)), Offset(-wv * 0.6f, y1), Size(wv * 2.2f, y0 - y1))
        }
        if (th.kind == 0 && n % 3 == 0) {
            drawLine(Color.White.copy(alpha = 0.14f * (1f - fog)), Offset(-wv * 0.6f, y1), Offset(wv * 1.6f, y1), max(1f, (y0 - y1) * 0.12f))
        }
        if (th.kind == 1 && n % 4 == 1) {
            drawLine(Color(0xFF7A3E1E).copy(alpha = 0.25f * (1f - fog)), Offset(-wv * 0.6f, y1), Offset(wv * 1.6f, y1), max(1f, (y0 - y1) * 0.2f))
        }
    }
    if (th.kind == 0) {
        val sunX = R.cx + th.sunAx * r
        for (k in 0 until 32) {
            val u = (rHash(k * 3) + R.camZ * 0.004f * (0.6f + rHash(k))) % 1f
            val yy = hy + (hv * 1.1f - hy) * u * u
            val spread = (yy - hy) * 0.9f + r * 0.02f
            val xx = sunX + (rHash(k * 7 + 1) - 0.5f) * spread
            val l = (2f + 7f * u) * (0.5f + rHash(k + 11))
            val a = (0.3f + 0.7f * (0.5f + 0.5f * sin(time * (3f + rHash(k) * 5f) + k))) * (1f - u * 0.5f)
            drawLine(Color.White.copy(alpha = a * 0.8f), Offset(xx - l, yy), Offset(xx + l, yy), 1.4f + u * 2.2f, StrokeCap.Round)
        }
    }
}

/** Winding canyon: each depth slice paints everything outside the canyon at that depth (far to near). */
internal fun DrawScope.aceCanyon(R: AceRender, th: AceTheme) {
    val wv = size.width
    val r = R.r
    val hy = R.hy
    val len = 5f
    val n0 = floor((R.camZ + 0.9f) / len).toInt()
    val left = -wv * 0.6f
    val right = wv * 1.6f
    for (n in n0 + 22 downTo n0) {
        val z = n * len
        var dz = z - R.camZ
        if (dz < 0.9f) dz = 0.9f
        val k = R.f / dz * r
        val c = aceCanyonC(z)
        val sxl = R.cx + (c - 7f - R.camX) * k
        val sxr = R.cx + (c + 7f - R.camX) * k
        val fog = (dz / 120f).coerceIn(0f, 1f).let { it * it * 0.9f + it * 0.1f }
        val shade = if (n % 2 == 0) 1f else 0.9f
        for (j in 0 until 3) {
            val yTop = hy - (CANYON_H[j + 1] - R.camY) * k
            val yBot = hy - (CANYON_H[j] - R.camY) * k
            if (yBot <= yTop) continue
            val cl = CANYON_L[j]
            val cr = CANYON_R[j]
            if (sxl > left) drawRect(lerp(Color(cl.red * shade, cl.green * shade, cl.blue * shade), th.haze, fog), Offset(left, yTop), Size(sxl - left, yBot - yTop))
            if (sxr < right) drawRect(lerp(Color(cr.red * shade, cr.green * shade, cr.blue * shade), th.haze, fog), Offset(sxr, yTop), Size(right - sxr, yBot - yTop))
        }
        val yRim = hy - (CANYON_H[3] - R.camY) * k
        val rimH = max(1.5f, 0.3f * k)
        val rim = lerp(Color(0xFFF2B070), th.haze, fog)
        if (sxl > left) drawRect(rim, Offset(left, yRim - rimH * 0.5f), Size(sxl - left, rimH))
        if (sxr < right) drawRect(rim, Offset(sxr, yRim - rimH * 0.5f), Size(right - sxr, rimH))
    }
}

internal fun DrawScope.aceCloud(R: AceRender, c: AceCloud, th: AceTheme) {
    if (!R.project(c.x, c.y, c.z)) return
    val sz = c.size * R.ok
    if (sz < 2f) return
    val fog = (R.odz / ACE_VIEW).coerceIn(0f, 1f)
    val a = (R.odz / 7f).coerceIn(0f, 1f) * (1f - fog * fog) * 0.92f
    if (a <= 0.01f) return
    for (pass in 0 until 2) {
        for (i in 0 until 6) {
            val oy = CLOUD_P[i * 3 + 1]
            if ((pass == 0) != (oy < 0f)) continue
            val col = lerp(if (oy < 0f) th.cloudShade else th.cloud, th.haze, fog * 0.8f)
            val rad = CLOUD_P[i * 3 + 2] * sz * (0.9f + 0.2f * rHash(c.seed + i))
            drawCircle(col.copy(alpha = a), rad, Offset(R.ox + CLOUD_P[i * 3] * sz, R.oy - oy * sz))
        }
    }
    drawCircle(Color.White.copy(alpha = a * 0.35f), sz * 0.4f, Offset(R.ox - sz * 0.25f, R.oy - sz * 0.35f))
}

internal fun DrawScope.aceIsland(R: AceRender, isl: AceIsland, th: AceTheme) {
    if (!R.project(isl.x, 0f, isl.z)) return
    val w = isl.size * R.ok
    if (w < 3f) return
    val fog = (R.odz / ACE_VIEW).coerceIn(0f, 1f).let { it * it }
    val x = R.ox
    val y = R.oy
    drawOval(lerp(Color(0xFF39B3C6), th.haze, fog).copy(alpha = 0.8f), Offset(x - w * 1.3f, y - w * 0.17f), Size(w * 2.6f, w * 0.34f))
    drawOval(lerp(Color(0xFFEAD9A6), th.haze, fog), Offset(x - w, y - w * 0.12f), Size(w * 2f, w * 0.24f))
    val hill = lerp(Color(0xFF2E8B57), th.haze, fog)
    drawArc(hill, 180f, 180f, true, Offset(x - w * 0.8f, y - w * 0.5f), Size(w * 1.6f, w * 0.9f))
    drawArc(lerp(Color(0xFF1E5E3B), th.haze, fog), 180f, 90f, true, Offset(x - w * 0.8f, y - w * 0.5f), Size(w * 1.6f, w * 0.9f))
    if (w > 18f) {
        val trunk = lerp(Color(0xFF3B2A20), th.haze, fog)
        for (k in 0 until 2) {
            val px = x + (k - 0.5f) * w * 0.7f
            val top = y - w * (0.62f + 0.12f * k)
            drawLine(trunk, Offset(px, y - w * 0.2f), Offset(px + w * 0.05f, top), max(1f, w * 0.03f))
            for (f in 0 until 4) {
                val dx = (f - 1.5f) * 0.11f * w
                drawLine(hill, Offset(px + w * 0.05f, top), Offset(px + w * 0.05f + dx, top + abs(dx) * 0.6f + w * 0.02f), max(1f, w * 0.025f), StrokeCap.Round)
            }
        }
    }
}

/** Helicopter seen head-on (no mesh: rotor blur reads better as a sprite). */
internal fun DrawScope.aceHeli(R: AceRender, e: AceEnemy, th: AceTheme, time: Float) {
    if (!R.project(e.x, e.y, e.z)) return
    val s = R.ok * 0.9f
    if (s < 3f) {
        drawCircle(th.mtn, max(1.5f, s * 0.4f), Offset(R.ox, R.oy))
        return
    }
    val fog = (R.odz / ACE_VIEW).coerceIn(0f, 1f).let { it * it }
    val x = R.ox
    val y = R.oy
    val body = lerp(Color(0xFF4F5E3C), th.haze, fog)
    val dark = lerp(Color(0xFF2C3522), th.haze, fog)
    drawLine(dark, Offset(x - s * 0.5f, y + s * 0.42f), Offset(x + s * 0.5f, y + s * 0.42f), max(1f, s * 0.05f))
    drawLine(dark, Offset(x - s * 0.3f, y + s * 0.2f), Offset(x - s * 0.36f, y + s * 0.42f), max(1f, s * 0.04f))
    drawLine(dark, Offset(x + s * 0.3f, y + s * 0.2f), Offset(x + s * 0.36f, y + s * 0.42f), max(1f, s * 0.04f))
    drawRect(dark, Offset(x - s * 0.62f, y - s * 0.02f), Size(s * 0.2f, s * 0.14f))
    drawRect(dark, Offset(x + s * 0.42f, y - s * 0.02f), Size(s * 0.2f, s * 0.14f))
    drawOval(body, Offset(x - s * 0.42f, y - s * 0.32f), Size(s * 0.84f, s * 0.6f))
    drawOval(lerp(Color(0xFF9CC3D8), th.haze, fog), Offset(x - s * 0.27f, y - s * 0.26f), Size(s * 0.54f, s * 0.28f))
    drawLine(dark, Offset(x, y - s * 0.32f), Offset(x, y - s * 0.46f), max(1f, s * 0.05f))
    drawOval(Color(0xFFD0D4D8).copy(alpha = 0.22f * (1f - fog)), Offset(x - s * 1.25f, y - s * 0.55f), Size(s * 2.5f, s * 0.18f))
    val a = time * 38f + e.ph
    drawLine(dark.copy(alpha = 0.8f), Offset(x + cos(a) * s * 1.2f, y - s * 0.46f + sin(a) * s * 0.08f), Offset(x - cos(a) * s * 1.2f, y - s * 0.46f - sin(a) * s * 0.08f), max(1f, s * 0.05f))
    if (e.flash > 0f) drawCircle(Color.White.copy(alpha = e.flash * 0.6f), s * 0.5f, Offset(x, y))
}

internal fun DrawScope.acePuff(R: AceRender, p: AcePuff) {
    if (!R.project(p.x, p.y, p.z)) return
    val rad = p.size * R.ok
    if (rad < 0.6f) return
    val near = (R.odz / 2.5f).coerceIn(0f, 1f)
    val a = (p.life / p.maxLife) * 0.6f * near * (1f - (R.odz / ACE_VIEW).coerceIn(0f, 1f))
    if (a <= 0.01f) return
    drawCircle(p.color.copy(alpha = a), rad, Offset(R.ox, R.oy))
}

internal fun DrawScope.aceBoomDraw(R: AceRender, b: AceBoom) {
    if (!R.project(b.x, b.y, b.z)) return
    val s = b.size * R.ok
    val c = Offset(R.ox, R.oy)
    val t = b.t
    if (t < 0.12f) drawCircle(Color.White.copy(alpha = 1f - t / 0.12f), s * (0.6f + t * 6f), c)
    val g = (1f - t / 0.75f).coerceIn(0f, 1f)
    if (g > 0f) {
        drawCircle(Color(0xFFE2421B).copy(alpha = 0.7f * g), s * (0.75f + t * 1.9f), c)
        drawCircle(Color(0xFFFF9A2E).copy(alpha = 0.85f * g), s * (0.5f + t * 1.3f), c)
        drawCircle(Color(0xFFFFF1C2).copy(alpha = g), s * (0.28f + t * 0.6f), c)
    }
    if (t < 0.45f) drawCircle(Color.White.copy(alpha = 0.55f * (1f - t / 0.45f)), s * (0.8f + t * 5f), c, style = Stroke(1.5f + s * 0.06f))
}

internal fun DrawScope.aceTracer(R: AceRender, sh: AceShot) {
    if (!R.project(sh.x, sh.y, sh.z)) return
    val ax = R.ox
    val ay = R.oy
    val k = R.ok
    if (!R.project(sh.x - sh.vx * 0.022f, sh.y - sh.vy * 0.022f, sh.z - (sh.vz - ACE_SPEED) * 0.022f)) return
    drawLine(Color(0xFFFFD36B).copy(alpha = 0.35f), Offset(ax, ay), Offset(R.ox, R.oy), max(2.5f, 0.16f * k), StrokeCap.Round)
    drawLine(Color(0xFFFFFBE8), Offset(ax, ay), Offset(R.ox, R.oy), max(1.1f, 0.06f * k), StrokeCap.Round)
}

internal fun DrawScope.aceOrb(R: AceRender, sh: AceShot) {
    if (!R.project(sh.x, sh.y, sh.z)) return
    val rad = max(2f, 0.15f * R.ok)
    val c = Offset(R.ox, R.oy)
    if (sh.fuse >= 0f) {
        drawCircle(Color(0xFF2A2A2A), rad * 0.9f, c)
        drawCircle(Color(0xFFFF7A2E).copy(alpha = 0.7f), rad * 0.45f, c)
        return
    }
    drawCircle(Color(0xFFFF4D2E).copy(alpha = 0.3f), rad * 2.4f, c)
    drawCircle(Color(0xFFFF7A5C), rad, c)
    drawCircle(Color.White, rad * 0.45f, c)
}

internal fun DrawScope.aceMissileDraw(R: AceRender, m: AceMissile) {
    if (!R.project(m.x, m.y, m.z)) return
    val hx = R.ox
    val hy = R.oy
    val k = R.ok
    if (!R.project(m.x - m.vx * 0.012f, m.y - m.vy * 0.012f, m.z - m.vz * 0.012f)) return
    val tx = R.ox
    val ty = R.oy
    drawLine(if (m.enemy) Color(0xFFE8E2DA) else Color.White, Offset(hx, hy), Offset(tx, ty), max(1.5f, 0.09f * k), StrokeCap.Round)
    if (m.enemy) drawCircle(Color(0xFFE53935), max(1.5f, 0.07f * k), Offset(hx, hy))
    drawCircle(Color(0xFFFFB13B).copy(alpha = 0.6f), max(2.5f, 0.2f * k), Offset(tx, ty))
    drawCircle(Color(0xFFFFF4D0), max(1.2f, 0.08f * k), Offset(tx, ty))
}

internal fun DrawScope.acePickupDraw(R: AceRender, p: AcePickup, time: Float) {
    if (!R.project(p.x, p.y, p.z)) return
    val rad = max(4f, 0.5f * R.ok) * (1f + 0.1f * sin(time * 6f))
    val c = Offset(R.ox, R.oy)
    val col = if (p.kind == 0) Color(0xFF4ADE80) else Color(0xFF4FC3F7)
    drawCircle(col.copy(alpha = 0.25f), rad * 1.5f, c)
    drawCircle(col, rad, c, style = Stroke(max(1.5f, rad * 0.16f)))
    val w = max(1.5f, rad * 0.22f)
    if (p.kind == 0) {
        drawLine(Color.White, Offset(c.x - rad * 0.45f, c.y), Offset(c.x + rad * 0.45f, c.y), w)
        drawLine(Color.White, Offset(c.x, c.y - rad * 0.45f), Offset(c.x, c.y + rad * 0.45f), w)
    } else {
        drawLine(Color.White, Offset(c.x - rad * 0.4f, c.y + rad * 0.3f), Offset(c.x, c.y - rad * 0.2f), w, StrokeCap.Round)
        drawLine(Color.White, Offset(c.x, c.y - rad * 0.2f), Offset(c.x + rad * 0.4f, c.y + rad * 0.3f), w, StrokeCap.Round)
    }
}

/** Afterburner glow for one nozzle, drawn after the jet mesh. */
internal fun DrawScope.aceNozzle(x: Float, y: Float, k: Float, power: Float, time: Float, hot: Color) {
    val flick = 0.85f + 0.15f * sin(time * 47f) + 0.08f * sin(time * 91f)
    val rad = k * 0.1f * flick * (0.7f + 0.5f * power)
    val c = Offset(x, y)
    drawCircle(hot.copy(alpha = 0.35f), rad * 2.4f, c)
    drawCircle(Color(0xFFFFB347).copy(alpha = 0.8f), rad * 1.4f, c)
    drawCircle(Color(0xFFFFF6DA), rad * 0.75f, c)
}

internal fun DrawScope.aceRain(time: Float) {
    val wv = size.width
    val hv = size.height
    for (k in 0 until 40) {
        val x = (rHash(k) * 1.6f - 0.3f) * wv
        val y = ((rHash(k + 50) + time * (1.4f + rHash(k + 7) * 0.8f)) % 1f) * hv * 1.4f - hv * 0.2f
        drawLine(Color(0xFFB8C6E8).copy(alpha = 0.22f), Offset(x, y), Offset(x - hv * 0.02f, y + hv * 0.07f), 1.3f)
    }
}

internal fun DrawScope.aceBolt(p: Path, x0: Float, y0: Float, y1: Float, seed: Int, alpha: Float) {
    p.reset()
    p.moveTo(x0, y0)
    var x = x0
    val steps = 9
    for (i in 1..steps) {
        x += (rHash(seed * 13 + i) - 0.5f) * size.width * 0.12f
        p.lineTo(x, y0 + (y1 - y0) * i / steps)
    }
    drawPath(p, Color(0xFFB9C8FF).copy(alpha = 0.35f * alpha), style = Stroke(7f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, Color.White.copy(alpha = alpha), style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

internal fun DrawScope.aceReticle(x: Float, y: Float, r: Float, hot: Boolean) {
    val rad = r * 0.075f
    val col = if (hot) Color(0xFFFF4D4D) else Color.White.copy(alpha = 0.85f)
    val c = Offset(x, y)
    drawCircle(Color.Black.copy(alpha = 0.25f), rad, c, style = Stroke(3.5f))
    drawCircle(col, rad, c, style = Stroke(1.6f))
    drawLine(col, Offset(x - rad * 1.45f, y), Offset(x - rad * 0.6f, y), 1.6f)
    drawLine(col, Offset(x + rad * 0.6f, y), Offset(x + rad * 1.45f, y), 1.6f)
    drawLine(col, Offset(x, y - rad * 1.45f), Offset(x, y - rad * 0.6f), 1.6f)
    drawLine(col, Offset(x, y + rad * 0.6f), Offset(x, y + rad * 1.45f), 1.6f)
    drawCircle(col, 1.6f, c)
}

/** Amber diamond closing in while locking; solid red when locked. */
internal fun DrawScope.aceLock(p: Path, x: Float, y: Float, base: Float, locked: Boolean, prog: Float, time: Float) {
    val s = if (locked) base else base * (2.2f - 1.2f * prog)
    val a = if (locked) TAU / 8f else time * 4f
    val col = if (locked) Color(0xFFFF3B3B) else Color(0xFFFFC34D)
    p.reset()
    for (i in 0 until 4) {
        val ang = a + i * TAU / 4f
        val px = x + cos(ang) * s
        val py = y + sin(ang) * s
        if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
    }
    p.close()
    drawPath(p, col, style = Stroke(if (locked) 2.2f else 1.5f))
    if (locked) drawCircle(col, 2f, Offset(x, y))
}

internal fun DrawScope.aceVignette(c: AceCache, r: Float, hurt: Float) {
    if (c.vignette == null || c.vigR != r) {
        c.vignette = Brush.radialGradient(0.62f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f), center = center, radius = r)
        c.hurt = Brush.radialGradient(0.45f to Color.Transparent, 1f to Color(0xFFFF1E1E).copy(alpha = 0.75f), center = center, radius = r)
        c.vigR = r
    }
    drawCircle(c.vignette!!, r, center)
    if (hurt > 0f) drawCircle(c.hurt!!, r, center, alpha = min(1f, hurt))
}

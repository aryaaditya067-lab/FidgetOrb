package com.adityaarya.fidgetorb.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.PIf
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.deg
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val CUE = 0
private const val SOLID = 1
private const val RING = 2
private const val EIGHT = 3

private val FELT = Color(0xFF16151D)
private val CUSHION = Color(0xFF2C2A36)
private val EIGHT_COL = Color(0xFF2E2C38)

private class PoolState {
    var r = 0f
    var table = 0f
    var br = 0f
    var pr = 0f
    val n = 7
    val x = FloatArray(n); val y = FloatArray(n)
    val vx = FloatArray(n); val vy = FloatArray(n)
    val kind = IntArray(n)
    val alive = BooleanArray(n)
    val sinkT = FloatArray(n)          // 0..1 while dropping into a pocket
    val sinkP = IntArray(n)
    val px = FloatArray(6); val py = FloatArray(6)   // pocket centres
    var aim = -PIf / 2f
    var power = 0f
    var dragging = false
    var downX = 0f; var downY = 0f
    var rolling = false
    var cueSunk = false
    var eightSunk = false
    var phase = 0                     // 0 play, 1 won, 2 lost
    val shots = mutableIntStateOf(0)
    val result = mutableIntStateOf(0)
    val left = mutableIntStateOf(5)

    fun rack() {
        val cueY = table * 0.5f
        kind[0] = CUE; alive[0] = true; x[0] = 0f; y[0] = cueY
        // triangle of 6 pointing at the cue: 5 balls + the 8 in the back middle
        val kinds = intArrayOf(SOLID, RING, SOLID, RING, EIGHT, SOLID)
        var k = 1
        val dy = br * 2f * 0.9f
        val y0 = -table * 0.12f
        for (row in 0..2) {
            for (j in 0..row) {
                x[k] = (j - row / 2f) * br * 2.04f
                y[k] = y0 - row * dy
                kind[k] = kinds[k - 1]
                alive[k] = true
                k++
            }
        }
        for (i in 0 until n) { vx[i] = 0f; vy[i] = 0f; sinkT[i] = 0f }
        aim = -PIf / 2f
        power = 0f
        rolling = false
        phase = 0
        shots.intValue = 0
        result.intValue = 0
        left.intValue = 5
    }

    fun objectsLeft(): Int = (1 until n).count { alive[it] && kind[it] != EIGHT }

    fun moving(): Boolean = (0 until n).any { (alive[it] && (vx[it] != 0f || vy[it] != 0f)) || (sinkT[it] in 0.001f..0.999f) }
}

/** Round 8-ball pool. Drag back from anywhere to aim and set power, let go to shoot (or aim with the bezel and tap). Sink the 5, then the 8. */
@Composable
fun PoolGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { PoolState() }

    fun shoot(pw: Float) {
        if (s.rolling || s.phase != 0 || pw < 0.04f) return
        val sp = pw * s.r * 3.4f
        s.vx[0] = cos(s.aim) * sp
        s.vy[0] = sin(s.aim) * sp
        s.rolling = true
        s.cueSunk = false
        s.eightSunk = false
        s.shots.intValue++
        h.click(0.4f + 0.6f * pw)
        sfx.play(Snd.Click, 0.5f + 0.5f * pw, rate = 0.8f + 0.4f * pw)
        s.power = 0f
    }

    fun endOfShot() {
        if (s.cueSunk) {
            // put the cue ball back on its spot (nudged until it's clear)
            s.alive[0] = true; s.sinkT[0] = 0f
            s.x[0] = 0f; s.y[0] = s.table * 0.5f
            var tries = 0
            while (tries < 20 && (1 until s.n).any { s.alive[it] && hypot(s.x[it] - s.x[0], s.y[it] - s.y[0]) < s.br * 2.2f }) {
                s.x[0] += s.br * 2.3f * (if (tries % 2 == 0) 1f else -1f) * (tries / 2 + 1)
                tries++
            }
            s.shots.intValue++   // penalty
            h.tick(0.5f)
        }
        if (s.eightSunk) {
            if (s.objectsLeft() == 0 && !s.cueSunk) {
                s.phase = 1
                s.result.intValue = 1
                val shots = s.shots.intValue
                if (stats.bestPoolShots.intValue == 0 || shots < stats.bestPoolShots.intValue) stats.bestPoolShots.intValue = shots
                sfx.play(Snd.Chime, 0.9f)
                fx.ripple(Offset.Zero, 1f, 1f)
                fx.burst(Offset.Zero, 30, s.r * 2f, life = 0.7f)
                h.thud(0.8f)
            } else {
                s.phase = 2
                s.result.intValue = -1
                sfx.play(Snd.Thud, 0.8f)
                h.thud(1f)
            }
        }
    }

    OnBezel { dir ->
        if (!s.rolling && s.phase == 0) {
            s.aim += dir * 0.035f
            h.tick(0.15f, 10L)
        }
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        val br = s.br
        val steps = 6
        val sdt = dt / steps
        repeat(steps) {
            // move
            for (i in 0 until s.n) {
                if (!s.alive[i]) continue
                s.x[i] += s.vx[i] * sdt
                s.y[i] += s.vy[i] * sdt
            }
            // ball-ball
            for (i in 0 until s.n) {
                if (!s.alive[i]) continue
                for (j in i + 1 until s.n) {
                    if (!s.alive[j]) continue
                    val dx = s.x[j] - s.x[i]
                    val dy = s.y[j] - s.y[i]
                    val d = hypot(dx, dy)
                    if (d < br * 2f && d > 0.001f) {
                        val nx = dx / d; val ny = dy / d
                        val rv = (s.vx[i] - s.vx[j]) * nx + (s.vy[i] - s.vy[j]) * ny
                        if (rv > 0f) {
                            val jImp = rv * 0.975f
                            s.vx[i] -= jImp * nx; s.vy[i] -= jImp * ny
                            s.vx[j] += jImp * nx; s.vy[j] += jImp * ny
                            val k = (rv / (s.r * 2.5f)).coerceIn(0f, 1f)
                            if (k > 0.03f) {
                                sfx.play(Snd.Marble, 0.25f + 0.75f * k, rate = 1.25f + 0.3f * k, minGapMs = 25L)
                                h.tick(0.2f + 0.6f * k, 25L)
                            }
                        }
                        val push = (br * 2f - d) / 2f
                        s.x[i] -= nx * push; s.y[i] -= ny * push
                        s.x[j] += nx * push; s.y[j] += ny * push
                    }
                }
            }
            // pockets and cushion
            for (i in 0 until s.n) {
                if (!s.alive[i]) continue
                var sunk = -1
                for (p in 0 until 6) {
                    if (hypot(s.x[i] - s.px[p], s.y[i] - s.py[p]) < s.pr * 0.95f) { sunk = p; break }
                }
                if (sunk >= 0) {
                    s.alive[i] = false
                    s.sinkT[i] = 0.001f
                    s.sinkP[i] = sunk
                    s.vx[i] *= 0.3f; s.vy[i] *= 0.3f
                    when (s.kind[i]) {
                        CUE -> { s.cueSunk = true; sfx.play(Snd.Thud, 0.6f, rate = 1.2f); h.thud(0.6f) }
                        EIGHT -> { s.eightSunk = true; sfx.play(Snd.Thud, 0.8f, rate = 1f); h.thud(0.9f) }
                        else -> {
                            sfx.play(Snd.Thud, 0.6f, rate = 1.4f)
                            sfx.play(Snd.Blip, 0.5f, rate = 1.2f)
                            h.pop()
                            fx.burst(Offset(s.px[sunk], s.py[sunk]), 12, s.r * 0.9f, life = 0.45f)
                            fx.ripple(Offset(s.px[sunk], s.py[sunk]), 0.2f, 0.9f)
                        }
                    }
                    s.left.intValue = s.objectsLeft()
                    continue
                }
                val d = hypot(s.x[i], s.y[i])
                val wall = s.table - br
                if (d > wall) {
                    var nearPocket = false
                    for (p in 0 until 6) if (hypot(s.x[i] - s.px[p], s.y[i] - s.py[p]) < s.pr + br * 0.7f) nearPocket = true
                    if (!nearPocket) {
                        val nx = s.x[i] / d; val ny = s.y[i] / d
                        val vn = s.vx[i] * nx + s.vy[i] * ny
                        if (vn > 0f) {
                            s.vx[i] -= 1.8f * vn * nx; s.vy[i] -= 1.8f * vn * ny
                            val k = (vn / (s.r * 2.5f)).coerceIn(0f, 1f)
                            if (k > 0.04f) {
                                sfx.play(Snd.Knock, 0.15f + 0.4f * k, rate = 1.5f, minGapMs = 30L)
                                h.tick(0.15f + 0.4f * k, 25L)
                            }
                        }
                        s.x[i] = nx * wall; s.y[i] = ny * wall
                    }
                }
            }
        }
        // rolling friction
        val drag = exp(-0.7f * dt)
        val decel = s.r * 0.28f * dt
        for (i in 0 until s.n) {
            if (!s.alive[i]) {
                if (s.sinkT[i] > 0f && s.sinkT[i] < 1f) s.sinkT[i] = min(1f, s.sinkT[i] + dt * 4f)
                continue
            }
            var sp = hypot(s.vx[i], s.vy[i])
            if (sp > 0f) {
                val ns = max(0f, sp * drag - decel)
                if (ns < 3f) { s.vx[i] = 0f; s.vy[i] = 0f } else { s.vx[i] *= ns / sp; s.vy[i] *= ns / sp }
                sp = ns
            }
        }
        if (s.rolling && !s.moving()) {
            s.rolling = false
            endOfShot()
        }
        true
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    trackTouches(
                        onDown = { p, _ ->
                            if (s.phase != 0) { s.rack(); h.click(0.6f); return@trackTouches }
                            s.dragging = true
                            s.downX = p.x; s.downY = p.y
                            s.power = 0f
                        },
                        onMove = { p, _ ->
                            if (!s.dragging || s.rolling) return@trackTouches
                            val dx = p.x - s.downX
                            val dy = p.y - s.downY
                            val d = hypot(dx, dy)
                            if (d > 12f) {
                                s.aim = atan2(-dy, -dx)
                                val np = (d / (s.r * 0.6f)).coerceIn(0f, 1f)
                                if ((np * 10).toInt() != (s.power * 10).toInt()) h.tick(0.12f + 0.3f * np, 20L)
                                s.power = np
                            }
                        },
                        onUp = { p, _ ->
                            if (!s.dragging) return@trackTouches
                            s.dragging = false
                            val moved = hypot(p.x - s.downX, p.y - s.downY) > 12f
                            if (moved) shoot(s.power) else shoot(0.55f)
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.table = r * 0.84f
                s.br = r * 0.055f
                s.pr = s.br * 1.9f
                for (p in 0 until 6) {
                    val a = -PIf / 2f + p * TAU / 6f
                    s.px[p] = cos(a) * (s.table + s.br * 0.4f)
                    s.py[p] = sin(a) * (s.table + s.br * 0.4f)
                }
                s.rack()
            }
            val c = center
            // table
            drawCircle(CUSHION, s.table + s.br * 1.5f, c)
            drawCircle(FELT, s.table + s.br * 0.15f, c)
            for (k in 0 until 6) {
                val a = -PIf / 2f + PIf / 6f + k * TAU / 6f
                drawCircle(Palette.Dim, 2.5f, c + Offset(cos(a), sin(a)) * (s.table + s.br * 0.85f))
            }
            for (p in 0 until 6) {
                val pc = c + Offset(s.px[p], s.py[p])
                drawCircle(Color.Black, s.pr, pc)
                drawCircle(Palette.Dim, s.pr, pc, style = Stroke(2f))
            }

            // aim guide + cue stick
            if (!s.rolling && s.phase == 0 && s.alive[0]) {
                drawAimGuide(s, c)
            }

            // balls
            for (i in 0 until s.n) {
                val sinking = !s.alive[i] && s.sinkT[i] > 0f && s.sinkT[i] < 1f
                if (!s.alive[i] && !sinking) continue
                var bc = c + Offset(s.x[i], s.y[i])
                var rr = s.br
                if (sinking) {
                    val t = s.sinkT[i]
                    val pc = c + Offset(s.px[s.sinkP[i]], s.py[s.sinkP[i]])
                    bc = bc + (pc - bc) * t
                    rr *= 1f - t
                }
                drawBall(s.kind[i], bc, rr)
            }
        }

        BasicText(
            text = "shots ${s.shots.intValue} · ${s.left.intValue} left",
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-18).dp),
            style = TextStyle(color = Palette.Soft, fontSize = 10.sp, textAlign = TextAlign.Center),
        )
        val res = s.result.intValue
        if (res != 0) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(
                    if (res > 0) "CLEARED!" else "8-BALL TOO EARLY",
                    style = TextStyle(color = Palette.Core, fontSize = if (res > 0) 20.sp else 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                )
                if (res > 0) {
                    BasicText(
                        "${s.shots.intValue} shots · best ${stats.bestPoolShots.intValue}",
                        style = TextStyle(color = Palette.Soft, fontSize = 11.sp, textAlign = TextAlign.Center),
                    )
                }
                BasicText("tap to rack again", style = TextStyle(color = Palette.Soft, fontSize = 10.sp, textAlign = TextAlign.Center))
            }
        }
    }
}

private fun DrawScope.drawBall(kind: Int, c: Offset, r: Float) {
    if (r <= 0.5f) return
    when (kind) {
        CUE -> drawCircle(Palette.Core, r, c)
        SOLID -> drawCircle(Palette.Glow, r, c)
        RING -> {
            drawCircle(Palette.Core, r, c)
            drawCircle(Palette.Glow, r * 0.62f, c, style = Stroke(r * 0.42f))
        }
        else -> {
            drawCircle(EIGHT_COL, r, c)
            drawCircle(Palette.Core, r * 0.42f, c)
            drawCircle(EIGHT_COL, r * 0.16f, c + Offset(0f, -r * 0.09f))
            drawCircle(EIGHT_COL, r * 0.18f, c + Offset(0f, r * 0.12f))
        }
    }
    drawCircle(Color.White.copy(alpha = 0.55f), r * 0.18f, c + Offset(-r * 0.35f, -r * 0.38f))
}

/** Dotted line to the first thing the cue ball will hit, a ghost ball there, and the object ball's path. */
private fun DrawScope.drawAimGuide(s: PoolState, c: Offset) {
    val br = s.br
    val ox = s.x[0]; val oy = s.y[0]
    val dx = cos(s.aim); val dy = sin(s.aim)
    var tHit = Float.MAX_VALUE
    var hitBall = -1
    for (i in 1 until s.n) {
        if (!s.alive[i]) continue
        val fx = ox - s.x[i]; val fy = oy - s.y[i]
        val b = fx * dx + fy * dy
        val cc = fx * fx + fy * fy - 4f * br * br
        val disc = b * b - cc
        if (disc > 0f) {
            val t = -b - sqrt(disc)
            if (t > 0f && t < tHit) { tHit = t; hitBall = i }
        }
    }
    val wall = s.table - br
    val bw = ox * dx + oy * dy
    val tw = -bw + sqrt(max(0f, bw * bw - (ox * ox + oy * oy - wall * wall)))
    if (tw < tHit) { tHit = tw; hitBall = -1 }
    val start = c + Offset(ox, oy)
    val end = c + Offset(ox + dx * tHit, oy + dy * tHit)
    drawLine(
        Palette.Core.copy(alpha = 0.55f), start, end, 2f, StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
    )
    drawCircle(Palette.Core.copy(alpha = 0.6f), br, end, style = Stroke(1.5f))
    if (hitBall > 0) {
        val tx = s.x[hitBall] - (ox + dx * tHit)
        val ty = s.y[hitBall] - (oy + dy * tHit)
        val tl = hypot(tx, ty).coerceAtLeast(0.001f)
        val bc = c + Offset(s.x[hitBall], s.y[hitBall])
        drawLine(Palette.Glow.copy(alpha = 0.7f), bc, bc + Offset(tx / tl, ty / tl) * (s.r * 0.25f), 2f, StrokeCap.Round)
    }
    // cue stick, pulled back with power
    val back = br * 1.6f + s.power * s.r * 0.22f
    val stickStart = start - Offset(dx, dy) * back
    val stickEnd = stickStart - Offset(dx, dy) * (s.r * 0.55f)
    drawLine(Palette.Soft, stickStart, stickEnd, br * 0.55f, StrokeCap.Round)
    drawLine(Palette.Core, stickStart, stickStart - Offset(dx, dy) * (br * 0.8f), br * 0.55f, StrokeCap.Round)
    if (s.power > 0f) {
        val pr = br * 2.2f
        drawArc(
            Palette.Core, (s.aim + PIf).deg() - 60f * s.power, 120f * s.power, false,
            start - Offset(pr, pr), androidx.compose.ui.geometry.Size(pr * 2f, pr * 2f),
            style = Stroke(3f, cap = StrokeCap.Round),
        )
    }
}

package com.adityaarya.fidgetorb.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.BumpText
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.PIf
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** A hole; all coordinates are in units of the screen radius, y pointing down. */
private class Hole(
    val par: Int,
    val start: Offset,
    val cup: Offset,
    val walls: List<Pair<Offset, Offset>> = emptyList(),
    val bumpers: List<Triple<Float, Float, Float>> = emptyList(),
    val spinner: Float = 0f,             // length of a rotating bar at the centre (0 = none)
)

private val COURSE = listOf(
    Hole(2, Offset(0f, 0.6f), Offset(0f, -0.55f)),
    Hole(2, Offset(0f, 0.6f), Offset(0f, -0.55f), walls = listOf(Offset(-0.9f, 0f) to Offset(0.28f, 0f))),
    Hole(
        3, Offset(-0.45f, 0.55f), Offset(0.4f, -0.55f),
        walls = listOf(Offset(-0.9f, 0.22f) to Offset(0.3f, 0.22f), Offset(-0.3f, -0.2f) to Offset(0.9f, -0.2f)),
    ),
    Hole(2, Offset(0f, 0.65f), Offset(0f, -0.6f), bumpers = listOf(Triple(0f, 0f, 0.17f), Triple(-0.38f, -0.18f, 0.1f), Triple(0.38f, -0.18f, 0.1f))),
    Hole(
        3, Offset(-0.5f, 0.45f), Offset(0.5f, 0.45f),
        walls = listOf(Offset(0f, 0.9f) to Offset(0f, -0.3f)),
        bumpers = listOf(Triple(0f, -0.62f, 0.08f)),
    ),
    Hole(2, Offset(0f, 0.66f), Offset(0f, -0.6f), spinner = 0.75f),
)

private class GolfState {
    var r = 0f
    var arena = 0f
    var br = 0f
    var holeIdx = 0
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    var aim = -PIf / 2f
    var power = 0f
    var dragging = false
    var downX = 0f; var downY = 0f
    var rolling = false
    var sinking = 0f              // >0 while dropping in
    var doneT = 0f
    var spin = 0f
    var finished = false
    var totalPar = 0
    val strokes = mutableIntStateOf(0)
    val total = mutableIntStateOf(0)
    val holeNo = mutableIntStateOf(1)
    val message = mutableStateOf("")
    val endShown = mutableIntStateOf(0)

    fun hole() = COURSE[holeIdx]

    fun loadHole(i: Int) {
        holeIdx = i
        holeNo.intValue = i + 1
        val hl = hole()
        x = hl.start.x * r; y = hl.start.y * r
        vx = 0f; vy = 0f
        aim = atan2(hl.cup.y - hl.start.y, hl.cup.x - hl.start.x)
        strokes.intValue = 0
        rolling = false
        sinking = 0f
        doneT = 0f
        message.value = ""
    }

    fun newRound() {
        total.intValue = 0
        totalPar = 0
        finished = false
        endShown.intValue = 0
        loadHole(0)
    }
}

private fun verdict(strokes: Int, par: Int): String = when {
    strokes == 1 -> "HOLE IN ONE!"
    strokes - par <= -2 -> "EAGLE"
    strokes - par == -1 -> "BIRDIE"
    strokes == par -> "PAR"
    strokes - par == 1 -> "BOGEY"
    else -> "+${strokes - par}"
}

/** Mini golf, 6 holes. Drag back to aim and set power, let go to putt. Bezel fine-tunes the aim. */
@Composable
fun GolfGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { GolfState() }

    fun putt(pw: Float) {
        if (s.rolling || s.sinking > 0f || s.finished || pw < 0.04f) return
        val sp = pw * s.r * 3.0f
        s.vx = cos(s.aim) * sp
        s.vy = sin(s.aim) * sp
        s.rolling = true
        s.strokes.intValue++
        h.click(0.4f + 0.6f * pw)
        sfx.play(Snd.Click, 0.5f + 0.5f * pw, rate = 0.75f + 0.3f * pw)
        s.power = 0f
    }

    OnBezel { dir ->
        if (!s.rolling && s.sinking == 0f) { s.aim += dir * 0.035f; h.tick(0.15f, 10L) }
    }

    fun bounceSegment(a: Offset, b: Offset, barVx: Float = 0f, barVy: Float = 0f) {
        val abx = b.x - a.x; val aby = b.y - a.y
        val len2 = abx * abx + aby * aby
        val t = (((s.x - a.x) * abx + (s.y - a.y) * aby) / len2).coerceIn(0f, 1f)
        val qx = a.x + abx * t; val qy = a.y + aby * t
        val dx = s.x - qx; val dy = s.y - qy
        val d = hypot(dx, dy)
        if (d < s.br && d > 0.0001f) {
            val nx = dx / d; val ny = dy / d
            val rvx = s.vx - barVx; val rvy = s.vy - barVy
            val vn = rvx * nx + rvy * ny
            if (vn < 0f) {
                s.vx = rvx - 1.8f * vn * nx + barVx
                s.vy = rvy - 1.8f * vn * ny + barVy
                val k = (-vn / (s.r * 2.5f)).coerceIn(0f, 1f)
                if (k > 0.04f) { sfx.play(Snd.Knock, 0.2f + 0.5f * k, rate = 1.3f, minGapMs = 30L); h.tick(0.2f + 0.4f * k, 25L) }
            }
            s.x = qx + nx * s.br; s.y = qy + ny * s.br
        }
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        val hl = s.hole()
        s.spin += dt * 1.3f
        if (s.sinking > 0f) {
            s.sinking += dt * 4f
            if (s.sinking >= 1f) {
                s.doneT += dt
                if (s.doneT > 1.4f) {
                    if (s.holeIdx + 1 < COURSE.size) s.loadHole(s.holeIdx + 1)
                    else if (!s.finished) {
                        s.finished = true
                        s.endShown.intValue = 1
                        if (stats.bestGolf.intValue == 0 || s.total.intValue < stats.bestGolf.intValue) stats.bestGolf.intValue = s.total.intValue
                        sfx.play(Snd.Chime, 0.8f)
                    }
                }
            }
            return@rememberFrameLoop true
        }
        if (!s.rolling) return@rememberFrameLoop true

        val steps = 6
        val sdt = dt / steps
        repeat(steps) {
            s.x += s.vx * sdt
            s.y += s.vy * sdt
            for ((a, b) in hl.walls) bounceSegment(Offset(a.x * s.r, a.y * s.r), Offset(b.x * s.r, b.y * s.r))
            for ((bx, by, rr) in hl.bumpers) {
                val cx = bx * s.r; val cy = by * s.r
                val dx = s.x - cx; val dy = s.y - cy
                val d = hypot(dx, dy)
                val minD = rr * s.r + s.br
                if (d < minD && d > 0.0001f) {
                    val nx = dx / d; val ny = dy / d
                    val vn = s.vx * nx + s.vy * ny
                    if (vn < 0f) {
                        s.vx -= 2.15f * vn * nx; s.vy -= 2.15f * vn * ny   // bumpers are bouncy
                        sfx.play(Snd.Boing, 0.35f, rate = 1.9f, minGapMs = 60L)
                        h.click(0.5f, 40L)
                        fx.ripple(Offset(cx, cy), rr * 1.4f, 0.7f)
                    }
                    s.x = cx + nx * minD; s.y = cy + ny * minD
                }
            }
            if (hl.spinner > 0f) {
                val half = hl.spinner * s.r / 2f
                val ca = cos(s.spin); val sa = sin(s.spin)
                val a = Offset(-ca * half, -sa * half)
                val b = Offset(ca * half, sa * half)
                // bar velocity at the ball's projection (ω × r)
                val bvx = -s.y * 1.3f; val bvy = s.x * 1.3f
                bounceSegment(a, b, bvx, bvy)
            }
            val d = hypot(s.x, s.y)
            val lim = s.arena - s.br
            if (d > lim) {
                val nx = s.x / d; val ny = s.y / d
                val vn = s.vx * nx + s.vy * ny
                if (vn > 0f) { s.vx -= 1.75f * vn * nx; s.vy -= 1.75f * vn * ny; h.tick(0.2f, 25L) }
                s.x = nx * lim; s.y = ny * lim
            }
            // the cup
            val cx = hl.cup.x * s.r; val cy = hl.cup.y * s.r
            val dc = hypot(s.x - cx, s.y - cy)
            val sp = hypot(s.vx, s.vy)
            if (dc < s.br * 1.5f && sp < s.r * 1.7f && s.sinking == 0f) {
                s.sinking = 0.001f
                s.rolling = false
                s.vx = 0f; s.vy = 0f
                val st = s.strokes.intValue
                s.total.intValue += st
                s.totalPar += hl.par
                s.message.value = verdict(st, hl.par)
                h.thud(0.8f)
                sfx.play(Snd.Thud, 0.6f, rate = 1.4f)
                sfx.play(if (st <= hl.par) Snd.Chime else Snd.Blip, 0.7f)
                fx.burst(Offset(cx, cy), 20, s.r * 1.2f, life = 0.55f)
                fx.ripple(Offset(cx, cy), 0.4f, 1f)
                return@repeat
            }
        }
        if (s.rolling) {
            val sp = hypot(s.vx, s.vy)
            val ns = max(0f, sp * exp(-1.0f * dt) - s.r * 0.42f * dt)
            if (ns < 3f) { s.vx = 0f; s.vy = 0f; s.rolling = false } else { s.vx *= ns / sp; s.vy *= ns / sp }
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
                            if (s.finished) { s.newRound(); h.click(0.6f); return@trackTouches }
                            s.dragging = true
                            s.downX = p.x; s.downY = p.y
                            s.power = 0f
                        },
                        onMove = { p, _ ->
                            if (!s.dragging || s.rolling || s.sinking > 0f) return@trackTouches
                            val dx = p.x - s.downX; val dy = p.y - s.downY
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
                            if (hypot(p.x - s.downX, p.y - s.downY) > 12f) putt(s.power) else putt(0.45f)
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.arena = r * 0.9f
                s.br = r * 0.045f
                s.newRound()
            }
            val c = center
            val hl = s.hole()
            drawCircle(Color(0xFF16151D), s.arena, c)
            drawCircle(Palette.Dim, s.arena, c, style = Stroke(4f))
            for ((a, b) in hl.walls) {
                drawLine(Palette.Soft, c + a * r, c + b * r, r * 0.04f, StrokeCap.Round)
            }
            for ((bx, by, rr) in hl.bumpers) {
                drawCircle(Palette.Glow, rr * r, c + Offset(bx * r, by * r))
                drawCircle(Palette.Core, rr * r * 0.45f, c + Offset(bx * r, by * r), style = Stroke(2f))
            }
            if (hl.spinner > 0f) {
                val half = hl.spinner * r / 2f
                val d = Offset(cos(s.spin), sin(s.spin)) * half
                drawLine(Palette.Soft, c - d, c + d, r * 0.045f, StrokeCap.Round)
                drawCircle(Palette.Core, r * 0.03f, c)
            }
            // cup + flag
            val cup = c + hl.cup * r
            drawCircle(Color.Black, s.br * 1.6f, cup)
            drawCircle(Palette.Dim, s.br * 1.6f, cup, style = Stroke(2f))
            if (s.sinking == 0f) {
                val pole = cup + Offset(0f, -r * 0.16f)
                drawLine(Palette.Core, cup, pole, 2.5f)
                val flag = Path().apply { moveTo(pole.x, pole.y); lineTo(pole.x + r * 0.08f, pole.y + r * 0.03f); lineTo(pole.x, pole.y + r * 0.06f); close() }
                drawPath(flag, Palette.Glow)
            }

            // aim guide
            val ball = c + Offset(s.x, s.y)
            if (!s.rolling && s.sinking == 0f && !s.finished) {
                val len = r * (0.18f + 0.5f * s.power)
                val dir = Offset(cos(s.aim), sin(s.aim))
                drawLine(
                    Palette.Core.copy(alpha = 0.6f), ball + dir * (s.br * 1.6f), ball + dir * (s.br * 1.6f + len), 2.5f, StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                )
                if (s.power > 0f) drawCircle(Palette.Core.copy(alpha = 0.5f), s.br * (1.6f + 1.2f * s.power), ball, style = Stroke(2f))
            }
            // ball
            if (s.sinking > 0f) {
                val t = s.sinking.coerceAtMost(1f)
                drawCircle(Palette.Core, s.br * (1f - t), ball + (cup - ball) * t)
            } else {
                drawCircle(Palette.Core, s.br, ball)
                drawCircle(Color.White, s.br * 0.25f, ball + Offset(-s.br * 0.3f, -s.br * 0.35f))
            }
        }

        BasicText(
            "hole ${s.holeNo.intValue}/${COURSE.size} · par ${COURSE[s.holeNo.intValue - 1].par} · strokes ${s.strokes.intValue}",
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-16).dp),
            style = TextStyle(color = Palette.Soft, fontSize = 9.sp, textAlign = TextAlign.Center),
        )
        BumpText(
            text = s.message.value, key = s.message.value, color = Palette.Core, size = 16.sp,
            modifier = Modifier.align(Alignment.Center).offset(y = (-30).dp), bump = 1.6f,
        )
        if (s.endShown.intValue != 0) {
            val diff = s.total.intValue - s.totalPar
            val vs = if (diff == 0) "even par" else if (diff > 0) "+$diff" else "$diff"
            ResultCard("ROUND DONE", "${s.total.intValue} strokes ($vs) · best ${stats.bestGolf.intValue}")
        }
    }
}

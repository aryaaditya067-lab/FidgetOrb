package com.adityaarya.fidgetorb.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import com.adityaarya.fidgetorb.core.wrapAngle
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private class SnakeState {
    var r = 0f
    var arena = 0f
    var w = 0f
    var hx = 0f; var hy = 0f
    var heading = -PIf / 2f
    var headingTarget = -PIf / 2f
    var speed = 0f
    var length = 0f
    val trail = ArrayList<Offset>()
    var fx = 0f; var fy = 0f
    var t = 0f
    var turnDir = 0
    var phase = 0            // 0 get-ready, 1 playing, 2 dead
    var phaseT = 0f
    val score = mutableIntStateOf(0)
    val over = mutableIntStateOf(0)

    fun placeFood() {
        repeat(40) {
            val a = Random.nextFloat() * TAU
            val d = sqrt(Random.nextFloat()) * arena * 0.72f
            val x = cos(a) * d
            val y = sin(a) * d
            if (trail.none { hypot(it.x - x, it.y - y) < w * 2.5f }) { fx = x; fy = y; return }
        }
        fx = 0f; fy = 0f
    }

    fun reset() {
        hx = 0f; hy = r * 0.35f
        heading = -PIf / 2f; headingTarget = heading
        speed = r * 0.5f
        length = r * 0.45f
        trail.clear()
        trail.add(Offset(hx, hy))
        score.intValue = 0
        over.intValue = 0
        phase = 0; phaseT = 0f
        turnDir = 0
        placeFood()
    }
}

/** Snake in a round arena. Turn the bezel to steer, or hold the left / right half of the screen. */
@Composable
fun SnakeGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { SnakeState() }

    OnBezel { dir ->
        if (s.phase == 2) return@OnBezel
        s.headingTarget += dir * 0.32f
        h.tick(0.2f, 15L)
    }

    fun die() {
        s.phase = 2
        s.over.intValue = 1
        h.thud(1f)
        sfx.play(Snd.Thud, 0.9f)
        fx.shake(5f)
        fx.burst(Offset(s.hx, s.hy), 24, s.r * 1.2f, life = 0.6f, color = Palette.Core)
        if (s.score.intValue > stats.bestSnake.intValue) {
            stats.bestSnake.intValue = s.score.intValue
            sfx.play(Snd.Chime, 0.6f)
        }
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        s.t += dt
        s.phaseT += dt
        when (s.phase) {
            0 -> if (s.phaseT > 0.9f) { s.phase = 1; s.phaseT = 0f }
            1 -> {
                if (s.turnDir != 0) s.headingTarget += s.turnDir * 3.4f * dt
                val diff = wrapAngle(s.headingTarget - s.heading)
                val maxTurn = 5f * dt
                s.heading += diff.coerceIn(-maxTurn, maxTurn)
                s.hx += cos(s.heading) * s.speed * dt
                s.hy += sin(s.heading) * s.speed * dt
                val last = s.trail.last()
                if (hypot(s.hx - last.x, s.hy - last.y) > 3f) s.trail.add(Offset(s.hx, s.hy))

                // trim the tail to the current length
                var acc = 0f
                var cut = -1
                for (i in s.trail.size - 1 downTo 1) {
                    acc += hypot(s.trail[i].x - s.trail[i - 1].x, s.trail[i].y - s.trail[i - 1].y)
                    if (acc > s.length) { cut = i - 1; break }
                }
                if (cut > 0) repeat(cut) { s.trail.removeAt(0) }

                // food
                if (hypot(s.hx - s.fx, s.hy - s.fy) < s.w * 1.3f) {
                    s.score.intValue++
                    s.length += s.r * 0.11f
                    s.speed = (s.speed * 1.035f).coerceAtMost(s.r * 1.15f)
                    h.pop()
                    sfx.pop(0.9f, rate = (0.9f + s.score.intValue * 0.03f).coerceAtMost(1.7f))
                    fx.burst(Offset(s.fx, s.fy), 12, s.r * 0.9f, life = 0.45f)
                    fx.ripple(Offset(s.fx, s.fy), 0.18f, 0.9f)
                    s.placeFood()
                }

                // walls
                if (hypot(s.hx, s.hy) > s.arena - s.w * 0.5f) die()
                else {
                    // self: skip the neck
                    var skip = 0f
                    for (i in s.trail.size - 1 downTo 1) {
                        val p = s.trail[i]
                        skip += hypot(p.x - s.trail[i - 1].x, p.y - s.trail[i - 1].y)
                        if (skip < s.w * 2.4f) continue
                        if (hypot(s.hx - p.x, s.hy - p.y) < s.w * 0.75f) { die(); break }
                    }
                }
            }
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
                            if (s.phase == 2) { s.reset(); h.click(0.6f); return@trackTouches }
                            s.turnDir = if (p.x < 0f) -1 else 1
                            h.tick(0.2f)
                        },
                        onMove = { p, _ -> if (s.phase != 2) s.turnDir = if (p.x < 0f) -1 else 1 },
                        onUp = { _, _ -> s.turnDir = 0 },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.arena = r * 0.88f
                s.w = r * 0.07f
                s.reset()
            }
            val c = center
            drawCircle(Palette.Dim.copy(alpha = 0.5f), s.arena, c, style = Stroke(2f))

            // food
            val pulse = 1f + 0.18f * sin(s.t * 7f)
            drawCircle(Palette.Glow, s.w * 0.5f * pulse, c + Offset(s.fx, s.fy))
            drawCircle(Palette.Glow.copy(alpha = 0.35f), s.w * 0.9f * pulse, c + Offset(s.fx, s.fy), style = Stroke(2f))

            // body
            if (s.trail.size > 1) {
                val path = Path()
                path.moveTo(c.x + s.trail[0].x, c.y + s.trail[0].y)
                for (i in 1 until s.trail.size) path.lineTo(c.x + s.trail[i].x, c.y + s.trail[i].y)
                path.lineTo(c.x + s.hx, c.y + s.hy)
                val visible = s.phase != 0 || ((s.phaseT * 6f).toInt() % 2 == 0)
                if (visible) drawPath(path, Palette.Core, style = Stroke(s.w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // head + eyes
            val hc = c + Offset(s.hx, s.hy)
            drawCircle(Palette.Core, s.w * 0.62f, hc)
            val px = -sin(s.heading); val py = cos(s.heading)
            val fwd = Offset(cos(s.heading), sin(s.heading)) * (s.w * 0.18f)
            drawCircle(Color.Black, s.w * 0.12f, hc + fwd + Offset(px, py) * (s.w * 0.25f))
            drawCircle(Color.Black, s.w * 0.12f, hc + fwd - Offset(px, py) * (s.w * 0.25f))
        }

        BumpText(
            text = "${s.score.intValue}", key = s.score.intValue, color = Palette.Core, size = 16.sp,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = 40.dp), bump = 1.4f,
        )
        if (s.over.intValue != 0) ResultCard("GAME OVER", "score ${s.score.intValue} · best ${stats.bestSnake.intValue}")
    }
}

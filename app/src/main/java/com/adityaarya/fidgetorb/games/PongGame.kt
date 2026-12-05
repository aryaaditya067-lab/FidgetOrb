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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
import com.adityaarya.fidgetorb.core.Springy
import com.adityaarya.fidgetorb.core.deg
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import com.adityaarya.fidgetorb.core.wrapAngle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val WIN_SCORE = 5
private const val PLAYER_HW = 0.34f   // paddle half-width (radians)
private const val AI_HW = 0.30f

private class PongState {
    var r = 0f
    var arena = 0f
    var ballR = 0f
    var x = 0f; var y = 0f
    var vx = 0f; var vy = 0f
    var speed = 0f
    val player = Springy(PIf / 2f, 900f, 40f)       // bottom
    var ai = -PIf / 2f                                // top
    var aiTarget = -PIf / 2f
    var aiError = 0f
    var phase = 0          // 0 = serving, 1 = rally, 2 = game over
    var phaseT = 0f
    var serveDown = true
    var hits = 0
    val playerBump = Springy(0f, 500f, 18f)
    val aiBump = Springy(0f, 500f, 18f)
    val trailX = FloatArray(6)
    val trailY = FloatArray(6)
    var head = 0
    val you = mutableIntStateOf(0)
    val cpu = mutableIntStateOf(0)
    val result = mutableIntStateOf(0)   // 0 playing, 1 won, -1 lost
}

private fun clampPlayer(a: Float) = a.coerceIn(PLAYER_HW, PIf - PLAYER_HW)
private fun clampAi(a: Float) = a.coerceIn(-PIf + AI_HW, -AI_HW)

/** Round Pong vs the watch. Your paddle hugs the bottom rim: turn the bezel or slide your finger. First to 5. */
@Composable
fun PongGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { PongState() }

    fun serve() {
        s.x = 0f; s.y = 0f
        s.speed = s.r * 0.95f
        val base = if (s.serveDown) PIf / 2f else -PIf / 2f
        val a = base + (Random.nextFloat() - 0.5f) * 1.0f
        s.vx = cos(a) * s.speed
        s.vy = sin(a) * s.speed
        s.phase = 0
        s.phaseT = 0f
        s.hits = 0
        s.aiError = (Random.nextFloat() - 0.5f) * 0.3f
    }

    fun restart() {
        s.you.intValue = 0
        s.cpu.intValue = 0
        s.result.intValue = 0
        s.serveDown = Random.nextBoolean()
        serve()
    }

    OnBezel { dir ->
        s.player.target = clampPlayer(s.player.target + dir * 0.17f)
        h.tick(0.2f, 15L)
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        s.player.step(dt); s.playerBump.step(dt); s.aiBump.step(dt)
        s.phaseT += dt

        // AI: aim at where the ball will cross the rim, with a little human error
        if (s.vy < 0f && s.phase == 1) {
            val reach = s.arena - s.ballR
            val bx = s.x; val by = s.y
            val vv = s.vx * s.vx + s.vy * s.vy
            val bv = bx * s.vx + by * s.vy
            val cc = bx * bx + by * by - reach * reach
            val disc = bv * bv - vv * cc
            if (disc > 0f && vv > 0f) {
                val t = (-bv + sqrt(disc)) / vv
                val px = bx + s.vx * t
                val py = by + s.vy * t
                s.aiTarget = clampAi(atan2(py, px) + s.aiError)
            }
        } else {
            s.aiTarget = -PIf / 2f
        }
        val aiSpeed = 2.0f + s.hits * 0.08f + s.you.intValue * 0.15f
        val da = wrapAngle(s.aiTarget - s.ai)
        s.ai = clampAi(s.ai + da.coerceIn(-aiSpeed * dt, aiSpeed * dt))

        when (s.phase) {
            0 -> if (s.phaseT > 0.9f) { s.phase = 1; s.phaseT = 0f }
            1 -> {
                val steps = 2
                val sdt = dt / steps
                repeat(steps) {
                    if (s.phase != 1) return@repeat
                    s.x += s.vx * sdt
                    s.y += s.vy * sdt
                    val d = hypot(s.x, s.y)
                    val limit = s.arena - s.ballR - s.r * 0.025f
                    if (d >= limit) {
                        val th = atan2(s.y, s.x)
                        val bottom = th > 0f
                        val pad = if (bottom) s.player.value else s.ai
                        val hw = if (bottom) PLAYER_HW else AI_HW
                        val diff = wrapAngle(th - pad)
                        val slack = s.ballR / s.arena
                        if (abs(diff) <= hw + slack) {
                            // hit: bounce back inward, steered by where it struck the paddle
                            val off = (diff / hw).coerceIn(-1f, 1f)
                            val out = atan2(-sin(th), -cos(th)) + off * 0.85f
                            s.speed = (s.speed * 1.06f).coerceAtMost(s.r * 2.5f)
                            s.vx = cos(out) * s.speed
                            s.vy = sin(out) * s.speed
                            s.x = cos(th) * (limit - 1f)
                            s.y = sin(th) * (limit - 1f)
                            s.hits++
                            s.aiError = (Random.nextFloat() - 0.5f) * (0.25f + s.hits * 0.01f)
                            val k = (s.speed / (s.r * 2.5f)).coerceIn(0.3f, 1f)
                            if (bottom) { s.playerBump.value = 1f; h.click(0.5f + 0.5f * k) } else { s.aiBump.value = 1f; h.tick(0.4f) }
                            sfx.play(Snd.Click, 0.8f, rate = 0.85f + 0.6f * k, minGapMs = 30L)
                            val at = Offset(cos(th) * s.arena, sin(th) * s.arena)
                            fx.ripple(at, 0.14f, 0.7f)
                            fx.burst(at, 5, s.r * 0.9f, dirX = -cos(th), dirY = -sin(th), spread = 1.6f, life = 0.35f, size = 2f)
                        } else {
                            // point!
                            if (bottom) {
                                s.cpu.intValue++
                                h.thud(0.8f)
                                sfx.play(Snd.Thud, 0.8f)
                                fx.shake(4f)
                                s.serveDown = true
                            } else {
                                s.you.intValue++
                                h.click(1f)
                                sfx.play(Snd.Blip, 0.8f, rate = 1.3f)
                                fx.burst(Offset(cos(th) * s.arena, sin(th) * s.arena), 16, s.r * 1.4f, life = 0.5f)
                                s.serveDown = false
                            }
                            when {
                                s.you.intValue >= WIN_SCORE -> {
                                    s.phase = 2; s.result.intValue = 1
                                    stats.pongWins.intValue += 1
                                    sfx.play(Snd.Chime, 0.9f)
                                    fx.ripple(Offset.Zero, 1f, 1f)
                                    fx.burst(Offset.Zero, 30, s.r * 2f, life = 0.7f)
                                }
                                s.cpu.intValue >= WIN_SCORE -> {
                                    s.phase = 2; s.result.intValue = -1
                                }
                                else -> serve()
                            }
                        }
                    }
                }
            }
        }
        s.head = (s.head + 1) % s.trailX.size
        s.trailX[s.head] = s.x
        s.trailY[s.head] = s.y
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
                            if (s.phase == 2) { restart(); h.click(0.6f); return@trackTouches }
                            if (p.getDistance() > 20f) s.player.target = clampPlayer(atan2(p.y, p.x))
                        },
                        onMove = { p, _ -> if (p.getDistance() > 20f) s.player.target = clampPlayer(atan2(p.y, p.x)) },
                        onUp = { _, _ -> },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.arena = r * 0.86f
                s.ballR = r * 0.045f
                s.serveDown = Random.nextBoolean()
                serve()
            }
            val c = center
            val a = s.arena
            // arena
            drawCircle(Palette.Dim.copy(alpha = 0.45f), a + r * 0.04f, c, style = Stroke(2f))
            var dx = -a * 0.85f
            while (dx < a * 0.85f) {
                drawLine(Palette.Dim.copy(alpha = 0.6f), c + Offset(dx, 0f), c + Offset(dx + r * 0.05f, 0f), 2.5f, StrokeCap.Round)
                dx += r * 0.1f
            }

            // paddles
            val pt = r * 0.05f
            val tl = c - Offset(a, a)
            val sz = Size(a * 2f, a * 2f)
            drawArc(
                Palette.Core, (s.player.value - PLAYER_HW).deg(), (2f * PLAYER_HW).deg(), false, tl, sz,
                style = Stroke(pt * (1f + 0.5f * s.playerBump.value), cap = StrokeCap.Round),
            )
            drawArc(
                Palette.Soft, (s.ai - AI_HW).deg(), (2f * AI_HW).deg(), false, tl, sz,
                style = Stroke(pt * (1f + 0.5f * s.aiBump.value), cap = StrokeCap.Round),
            )

            // ball + trail
            if (s.phase != 2) {
                val blink = if (s.phase == 0) ((s.phaseT * 6f).toInt() % 2 == 0) else true
                if (blink) {
                    val n = s.trailX.size
                    if (s.phase == 1) {
                        for (j in 1 until n) {
                            val idx = ((s.head - j) % n + n) % n
                            drawCircle(Palette.Glow.copy(alpha = 0.25f * (1f - j / n.toFloat())), s.ballR * (1f - j * 0.1f), c + Offset(s.trailX[idx], s.trailY[idx]))
                        }
                    }
                    drawCircle(Palette.Core, s.ballR, c + Offset(s.x, s.y))
                }
            }
        }

        // scores: CPU on top, you at the bottom
        BumpText(
            text = "${s.cpu.intValue}", key = s.cpu.intValue, color = Palette.Soft.copy(alpha = 0.55f), size = 26.sp,
            modifier = Modifier.align(Alignment.Center).offset(y = (-42).dp), bump = 1.5f,
        )
        BumpText(
            text = "${s.you.intValue}", key = s.you.intValue, color = Palette.Core.copy(alpha = 0.7f), size = 26.sp,
            modifier = Modifier.align(Alignment.Center).offset(y = 42.dp), bump = 1.5f,
        )
        val res = s.result.intValue
        if (res != 0) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(
                    if (res > 0) "YOU WIN" else "CPU WINS",
                    style = TextStyle(color = Palette.Core, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                )
                BasicText(
                    "tap to play again",
                    style = TextStyle(color = Palette.Soft, fontSize = 10.sp, textAlign = TextAlign.Center),
                )
            }
        }
    }
}

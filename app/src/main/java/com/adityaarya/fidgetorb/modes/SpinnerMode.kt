package com.adityaarya.fidgetorb.modes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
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
import com.adityaarya.fidgetorb.core.Springy
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import com.adityaarya.fidgetorb.core.wrapAngle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

private class SpinnerState {
    var angle = 0f
    var omega = 0f
    var held = false
    var lastSector = 0
    var lastTouchAngle = 0f
    var lastMoveT = 0L
    var whir = 0
    var recordThisSpin = false
    var newBestT = 0f
    val press = Springy(1f, 900f, 16f)
    val newBest = mutableStateOf(false)
}

private val BODY = Color(0xFFECE9F8)       // soft lavender-white
private val BODY_EDGE = Color(0xFFCFCBE6)
private val BEARING = Color(0xFF8C889E)

/** Flat lavender-white spinner, like a real one. Drag around to spin, touch to catch, bezel to kick. */
@Composable
fun SpinnerMode() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { SpinnerState() }

    DisposableEffect(Unit) {
        val stream = sfx.startLoop(Snd.Whir)
        s.whir = stream
        onDispose { sfx.stop(stream) }
    }

    OnBezel { dir ->
        s.omega += dir * 2.8f
        s.press.kick(-0.6f)
        h.tick(0.45f, 10L)
        sfx.play(Snd.Tick, 0.5f, rate = 1.2f)
    }

    val frame = rememberFrameLoop { dt ->
        if (!s.held) {
            s.omega *= exp(-0.2f * dt)
            val friction = 0.11f * dt
            s.omega = if (abs(s.omega) <= friction) 0f else s.omega - sign(s.omega) * friction
            s.angle += s.omega * dt
        }
        s.omega = s.omega.coerceIn(-80f, 80f)
        val speed = abs(s.omega)
        val rpmNow = (speed * 60f / TAU).roundToInt()

        sfx.setLoop(s.whir, (speed / 40f).pow(0.8f).coerceAtMost(1f) * 0.5f, 0.55f + speed / 45f)

        val sector = floor(s.angle / (TAU / 3f)).toInt()
        if (sector != s.lastSector) {
            s.lastSector = sector
            h.tick((0.25f + speed / 25f).coerceAtMost(1f), 26L)
            if (speed < 14f) sfx.play(Snd.Tick, 0.55f, rate = 0.9f + speed / 30f)
        }

        if (speed < 0.5f) s.recordThisSpin = false
        if (!s.recordThisSpin && rpmNow > 60 && stats.recordRpm(rpmNow)) {
            s.recordThisSpin = true
            s.newBest.value = true
            s.newBestT = 0f
            sfx.play(Snd.Chime, 0.7f)
        } else if (s.recordThisSpin) {
            stats.recordRpm(rpmNow)
        }
        if (s.newBest.value) {
            s.newBestT += dt
            if (s.newBestT > 1.8f) s.newBest.value = false
        }
        val pressMoving = s.press.step(dt)
        s.omega != 0f || s.held || pressMoving
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    trackTouches(
                        onDown = { p, t ->
                            val speed = abs(s.omega)
                            if (speed > 8f) {
                                h.thud((speed / 30f).coerceIn(0.5f, 1f))
                                sfx.play(Snd.Thud, (speed / 30f).coerceIn(0.4f, 1f))
                                fx.ripple(p, 0.3f, 0.8f)
                            } else {
                                h.tick(0.3f)
                            }
                            s.press.target = 0.95f
                            s.held = true
                            s.omega = 0f
                            s.lastTouchAngle = atan2(p.y, p.x)
                            s.lastMoveT = t
                        },
                        onMove = { p, t ->
                            if (p.getDistance() > 14f) {
                                val a = atan2(p.y, p.x)
                                val d = wrapAngle(a - s.lastTouchAngle)
                                s.angle += d
                                val dts = (t - s.lastMoveT).coerceAtLeast(1L) / 1000f
                                s.omega = 0.55f * s.omega + 0.45f * (d / dts)
                                s.lastTouchAngle = a
                                s.lastMoveT = t
                            }
                        },
                        onUp = { _, t ->
                            s.held = false
                            if (t - s.lastMoveT > 70L) s.omega = 0f
                            s.press.target = 1f
                            s.press.kick(1.5f + abs(s.omega) * 0.04f)
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            val armR = r * 0.40f
            val lobeR = r * 0.17f
            val c = center
            val sc = s.press.value
            val speed = abs(s.omega)

            withTransform({ scale(sc, sc, c) }) {
                // persistence-of-vision ghosts, exactly how a fast real spinner smears
                val ghosts = (speed / 4f).toInt().coerceIn(0, 6)
                if (ghosts > 0) {
                    val spread = (s.omega * 0.022f).coerceIn(-0.7f, 0.7f)
                    for (g in ghosts downTo 1) {
                        drawSpinner(c, s.angle - spread * g / ghosts, armR, lobeR, 0.22f * (1f - g / (ghosts + 1f)))
                    }
                }
                drawSpinner(c, s.angle, armR, lobeR, if (ghosts > 0) 0.85f else 1f)
            }
        }

        BumpText(
            text = if (s.newBest.value) "new best · ${stats.bestRpm.intValue} rpm" else "",
            key = s.newBest.value,
            color = Palette.Core,
            size = 11.sp,
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-26).dp),
        )
    }
}

private fun DrawScope.drawSpinner(c: Offset, angle: Float, armR: Float, lobeR: Float, alpha: Float) {
    val body = BODY.copy(alpha = alpha)
    // arms
    for (i in 0 until 3) {
        val a = angle + i * TAU / 3f - PIf / 2f
        val p = c + Offset(cos(a), sin(a)) * armR
        drawLine(body, c, p, strokeWidth = lobeR * 0.62f, cap = StrokeCap.Round)
    }
    // lobes with bearings
    for (i in 0 until 3) {
        val a = angle + i * TAU / 3f - PIf / 2f
        val p = c + Offset(cos(a), sin(a)) * armR
        drawCircle(body, lobeR, p)
        if (alpha > 0.5f) {
            drawCircle(BODY_EDGE.copy(alpha = alpha), lobeR, p, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            drawCircle(BEARING.copy(alpha = alpha), lobeR * 0.56f, p)
            drawCircle(body, lobeR * 0.36f, p)
        }
    }
    // hub
    drawCircle(body, lobeR * 0.95f, c)
    if (alpha > 0.5f) {
        drawCircle(BODY_EDGE.copy(alpha = alpha), lobeR * 0.95f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
        drawCircle(BEARING.copy(alpha = alpha), lobeR * 0.5f, c)
        drawCircle(body, lobeR * 0.3f, c)
    }
}

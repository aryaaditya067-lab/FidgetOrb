package com.adityaarya.fidgetorb.modes

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.BumpText
import com.adityaarya.fidgetorb.core.KeepScreenOn
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.deg
import com.adityaarya.fidgetorb.core.glowDot
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import com.adityaarya.fidgetorb.core.wrapAngle
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

private class Impact(val angle: Float, val strength: Float) {
    var life = 1f
}

private class BallState {
    var x = 0f; var y = 0f
    var vx = 0f; var vy = 0f
    var ax = 0f; var ay = 0f
    var held = false
    var bound = 0f
    var ballR = 0f
    var lastT = 0L
    var lastPx = 0f; var lastPy = 0f
    var rollAcc = 0f
    var squash = 0f
    var squashV = 0f
    var squashAngle = 0f
    var sinceHit = 9f
    var bounces = 0
    val shownBounces = mutableIntStateOf(0)
    val impacts = ArrayList<Impact>()
    val trailX = FloatArray(14)
    val trailY = FloatArray(14)
    var head = 0
}

/** Neon marble in a bowl. Tilt to roll, flick with a finger, chain bounces for a record. */
@Composable
fun BallMode() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val context = LocalContext.current
    val s = remember { BallState() }

    KeepScreenOn()

    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                s.ax = s.ax * 0.8f + (-e.values[0]) * 0.2f
                s.ay = s.ay * 0.8f + (e.values[1]) * 0.2f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }

    OnBezel { dir ->
        val d = hypot(s.x, s.y).coerceAtLeast(1f)
        s.vx += -s.y / d * dir * s.bound * 0.9f
        s.vy += s.x / d * dir * s.bound * 0.9f
        h.tick(0.3f)
    }

    val frame = rememberFrameLoop { dt ->
        if (s.bound <= 0f || dt == 0f) return@rememberFrameLoop true
        s.sinceHit += dt
        if (s.sinceHit > 1.3f && s.bounces != 0) {
            s.bounces = 0
            s.shownBounces.intValue = 0
        }
        if (!s.held) {
            val k = s.bound * 0.5f
            s.vx += s.ax * k * dt
            s.vy += s.ay * k * dt
            val damp = exp(-0.45f * dt)
            s.vx *= damp; s.vy *= damp
            s.x += s.vx * dt
            s.y += s.vy * dt
        }
        val d = hypot(s.x, s.y)
        if (d > s.bound && d > 0f) {
            val nx = s.x / d
            val ny = s.y / d
            s.x = nx * s.bound
            s.y = ny * s.bound
            val vn = s.vx * nx + s.vy * ny
            if (vn > 0f) {
                s.vx -= 1.5f * vn * nx
                s.vy -= 1.5f * vn * ny
                if (vn > 70f) {
                    val st = (vn / (s.bound * 4f)).coerceIn(0.15f, 1f)
                    h.click(st, 35L)
                    sfx.play(Snd.Marble, 0.3f + 0.7f * st, rate = 0.85f + 0.4f * st, minGapMs = 30L)
                    s.impacts.add(Impact(atan2(ny, nx), st))
                    s.squash = max(s.squash, 0.25f + 0.55f * st)
                    s.squashV = 0f
                    s.squashAngle = atan2(ny, nx)
                    if (st > 0.3f) {
                        s.bounces = if (s.sinceHit < 1.3f) s.bounces + 1 else 1
                        if (s.bounces >= 2) s.shownBounces.intValue = s.bounces
                        if (s.bounces >= 3 && stats.recordBounces(s.bounces) && s.bounces % 5 == 0) sfx.play(Snd.Chime, 0.6f)
                    }
                    s.sinceHit = 0f
                    val contact = Offset(nx * (s.bound + s.ballR), ny * (s.bound + s.ballR))
                    fx.ripple(contact, 0.1f + 0.22f * st, st)
                    fx.burst(contact, (4 + st * 12).toInt(), vn * 0.55f, dirX = -nx, dirY = -ny, spread = 2.4f, life = 0.5f, size = 2.2f)
                }
            }
        }
        s.squashV += (-700f * s.squash - 16f * s.squashV) * dt
        s.squash += s.squashV * dt

        val speed = hypot(s.vx, s.vy)
        if (!s.held && speed > 90f) {
            s.rollAcc += speed * dt
            if (s.rollAcc > s.ballR * 1.6f) {
                s.rollAcc = 0f
                h.tick((0.08f + speed / (s.bound * 18f)).coerceAtMost(0.35f), 30L)
                sfx.play(Snd.Roll, (speed / (s.bound * 6f)).coerceIn(0.05f, 0.3f), rate = 0.8f + speed / (s.bound * 6f), minGapMs = 25L)
            }
        }
        for (imp in s.impacts) imp.life -= dt * 1.8f
        s.impacts.removeAll { it.life <= 0f }
        s.head = (s.head + 1) % s.trailX.size
        s.trailX[s.head] = s.x
        s.trailY[s.head] = s.y
        s.held || hypot(s.vx, s.vy) > 3f || s.impacts.isNotEmpty() || kotlin.math.abs(s.squash) > 0.002f || kotlin.math.abs(s.squashV) > 0.02f
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    trackTouches(
                        onDown = { p, t ->
                            if (hypot(p.x - s.x, p.y - s.y) < s.ballR * 2.6f) {
                                s.held = true
                                s.vx = 0f; s.vy = 0f
                                s.lastPx = p.x; s.lastPy = p.y; s.lastT = t
                                s.squash = 0.35f; s.squashV = 0f; s.squashAngle = -1.5708f
                                h.tick(0.35f)
                            }
                        },
                        onMove = { p, t ->
                            if (s.held) {
                                val dts = (t - s.lastT).coerceAtLeast(1L) / 1000f
                                s.vx = 0.5f * s.vx + 0.5f * (p.x - s.lastPx) / dts
                                s.vy = 0.5f * s.vy + 0.5f * (p.y - s.lastPy) / dts
                                s.x = p.x; s.y = p.y
                                s.lastPx = p.x; s.lastPy = p.y; s.lastT = t
                            }
                        },
                        onUp = { _, t ->
                            if (s.held) {
                                s.held = false
                                if (t - s.lastT > 60L) { s.vx = 0f; s.vy = 0f }
                            }
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            s.ballR = r * 0.085f
            s.bound = r * 0.9f - s.ballR
            val ballAngle = atan2(s.y, s.x)
            val nearRim = (hypot(s.x, s.y) / s.bound).coerceIn(0f, 1f)

            for (i in 0 until 60) {
                val a = i * TAU / 60f
                val dir = Offset(cos(a), sin(a))
                val prox = (1f - abs(wrapAngle(a - ballAngle)) / 0.6f).coerceIn(0f, 1f) * nearRim
                drawLine(
                    lerp(Palette.Dim, Palette.Soft, prox).copy(alpha = 0.5f + 0.5f * prox),
                    center + dir * (r * 0.9f), center + dir * (r * (0.94f + 0.02f * prox)),
                    strokeWidth = 1.5f + prox * 1.5f,
                )
            }
            val arcTl = center - Offset(r * 0.92f, r * 0.92f)
            val arcSize = Size(r * 1.84f, r * 1.84f)
            for (imp in s.impacts) {
                val a = imp.life.coerceIn(0f, 1f) * imp.strength
                drawArc(
                    Palette.Glow.copy(alpha = 0.4f * a), imp.angle.deg() - 22f, 44f, false,
                    arcTl, arcSize, style = Stroke(16f, cap = StrokeCap.Round), blendMode = BlendMode.Plus,
                )
                drawArc(
                    Palette.Core.copy(alpha = a), imp.angle.deg() - 14f, 28f, false,
                    arcTl, arcSize, style = Stroke(4f, cap = StrokeCap.Round),
                )
            }
            val speed = hypot(s.vx, s.vy)
            val trailK = (speed / (s.bound * 3f)).coerceIn(0f, 1f)
            val n = s.trailX.size
            for (j in 1 until n) {
                val idx = ((s.head - j) % n + n) % n
                drawCircle(
                    lerp(Palette.Glow, Palette.Hot, trailK).copy(alpha = 0.22f * trailK * (1f - j / n.toFloat())),
                    s.ballR * (1f - j * 0.05f),
                    center + Offset(s.trailX[idx], s.trailY[idx]),
                    blendMode = BlendMode.Plus,
                )
            }

            val bp = center + Offset(s.x, s.y)
            val sv = (speed / (s.bound * 5f)).coerceIn(0f, 0.35f)
            val velDeg = atan2(s.vy, s.vx).deg()
            val sq = s.squash.coerceIn(-0.6f, 0.8f)
            val sqDeg = s.squashAngle.deg()
            withTransform({
                rotate(velDeg, bp)
                scale(1f + sv, 1f - sv * 0.45f, bp)
                rotate(sqDeg - velDeg, bp)
                scale(1f - sq * 0.4f, 1f + sq * 0.3f, bp)
            }) {
                glowDot(bp, s.ballR, 1f, glow = lerp(Palette.Glow, Palette.Hot, trailK))
            }
        }

        val b = s.shownBounces.intValue
        BumpText(
            text = if (b >= 2) "$b bounces" else "",
            key = b,
            color = Palette.Core,
            size = 14.sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 40.dp)
                .graphicsLayer { alpha = if (b >= 2) 1f else 0f },
            bump = 1.5f,
        )
    }
}

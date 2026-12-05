package com.adityaarya.fidgetorb.modes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.adityaarya.fidgetorb.core.Fx
import com.adityaarya.fidgetorb.core.Haptics
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.PIf
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Sfx
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.glowPath
import com.adityaarya.fidgetorb.core.glowRing
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

private const val N_STRINGS = 7
private const val DAMP = 2.0f
private const val SEGMENTS = 22
private val NOTES = arrayOf(Snd.Note1, Snd.Note2, Snd.Note3, Snd.Note4, Snd.Note5, Snd.Note6, Snd.Note7)

private class StringsState {
    val xs = FloatArray(N_STRINGS)
    val top = FloatArray(N_STRINGS)
    val bot = FloatArray(N_STRINGS)
    val omega = FloatArray(N_STRINGS)
    val amp = FloatArray(N_STRINGS)
    val time = FloatArray(N_STRINGS)
    val contactY = FloatArray(N_STRINGS)
    val caught = BooleanArray(N_STRINGS)
    val bend = FloatArray(N_STRINGS)
    var maxBend = 30f
    var rin = 0f
    var layoutR = -1f
    var lastX = 0f
    var bezelIdx = 0

    fun layout(r: Float) {
        if (r == layoutR) return
        layoutR = r
        rin = r * 0.84f
        maxBend = r * 0.16f
        val spacing = r * 0.2f
        for (i in 0 until N_STRINGS) {
            val x = (i - (N_STRINGS - 1) / 2f) * spacing
            val half = sqrt(rin * rin - x * x)
            xs[i] = x
            top[i] = -half
            bot[i] = half
            omega[i] = TAU * 6f * (rin / half).pow(1.5f)
        }
    }

    fun release(i: Int, a: Float, h: Haptics, fx: Fx, sfx: Sfx, stats: Stats) {
        caught[i] = false
        amp[i] = a.coerceIn(-maxBend, maxBend)
        time[i] = 0f
        val k = (abs(a) / maxBend).coerceIn(0.3f, 1f)
        h.click(k * 0.8f, 12L)
        sfx.play(NOTES[i], 0.35f + 0.65f * k, jitter = 0f, minGapMs = 30L)
        stats.notes.intValue += 1
        val at = Offset(xs[i] + amp[i], contactY[i])
        fx.burst(at, (3 + 6 * k).toInt(), layoutR * 1.1f * k, dirX = -sign(a), dirY = 0f, spread = 1.4f, life = 0.5f, size = 2f, color = Palette.Soft)
        fx.ripple(at, 0.1f * k + 0.04f, k * 0.8f)
    }
}

/** Fraction along a string → displacement shape. Starts as a triangle, relaxes into a sine. */
private fun shapeAt(t: Float, c: Float, morph: Float): Float {
    val tri = if (t < c) t / c else (1f - t) / (1f - c)
    return tri + (sin(PIf * t) - tri) * morph
}

/** Seven neon strings, each a real note (C pentatonic), so any strum sounds good. */
@Composable
fun StringsMode() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { StringsState() }

    OnBezel { dir ->
        if (s.layoutR <= 0f) return@OnBezel
        s.bezelIdx = (s.bezelIdx + dir).mod(N_STRINGS)
        val i = s.bezelIdx
        s.contactY[i] = 0f
        s.release(i, s.maxBend * 0.7f * dir, h, fx, sfx, stats)
    }

    val frame = rememberFrameLoop { dt ->
        var active = false
        for (i in 0 until N_STRINGS) {
            if (s.caught[i]) { active = true; continue }
            if (s.amp[i] == 0f) continue
            active = true
            s.time[i] += dt
            if (abs(s.amp[i]) * exp(-DAMP * s.time[i]) < 0.3f) s.amp[i] = 0f
        }
        active
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer()
            .pointerInput(Unit) {
                trackTouches(
                    onDown = { p, _ -> s.lastX = p.x },
                    onMove = { p, _ ->
                        for (i in 0 until N_STRINGS) {
                            val x = s.xs[i]
                            if (s.caught[i]) {
                                s.bend[i] = p.x - x
                                s.contactY[i] = p.y.coerceIn(s.top[i] + 8f, s.bot[i] - 8f)
                                if (abs(s.bend[i]) > s.maxBend) s.release(i, s.bend[i], h, fx, sfx, stats)
                            } else {
                                val crossed = (s.lastX - x) * (p.x - x) < 0f
                                if (crossed && p.y > s.top[i] && p.y < s.bot[i]) {
                                    s.caught[i] = true
                                    s.amp[i] = 0f
                                    s.bend[i] = p.x - x
                                    s.contactY[i] = p.y.coerceIn(s.top[i] + 8f, s.bot[i] - 8f)
                                    h.tick(0.2f, 8L)
                                    if (abs(s.bend[i]) > s.maxBend) s.release(i, s.bend[i], h, fx, sfx, stats)
                                }
                            }
                        }
                        s.lastX = p.x
                    },
                    onUp = { _, _ ->
                        for (i in 0 until N_STRINGS) if (s.caught[i]) s.release(i, s.bend[i], h, fx, sfx, stats)
                    },
                )
            },
    ) {
        frame.value
        val r = size.minDimension / 2f
        s.layout(r)

        var total = 0f
        for (i in 0 until N_STRINGS) if (s.amp[i] != 0f) total += abs(s.amp[i]) * exp(-DAMP * s.time[i])
        val ringK = (total / (s.maxBend * 2f)).coerceIn(0f, 1f)
        glowRing(center, s.rin + 8f, 2f + 2f * ringK, 0.35f + 0.5f * ringK, glow = lerp(Palette.Glow, Palette.Hot, ringK))

        for (i in 0 until N_STRINGS) {
            val x0 = center.x + s.xs[i]
            val yTop = center.y + s.top[i]
            val len = s.bot[i] - s.top[i]
            val c = ((s.contactY[i] - s.top[i]) / len).coerceIn(0.06f, 0.94f)

            val main: Float
            val morph: Float
            val harmonic: Float
            val env: Float
            if (s.caught[i]) {
                main = s.bend[i]; morph = 0f; harmonic = 0f; env = abs(s.bend[i])
            } else if (s.amp[i] == 0f) {
                main = 0f; morph = 1f; harmonic = 0f; env = 0f
            } else {
                val t = s.time[i]
                env = abs(s.amp[i]) * exp(-DAMP * t)
                main = s.amp[i] * exp(-DAMP * t) * cos(s.omega[i] * t)
                morph = 1f - exp(-7f * t)
                harmonic = 0.18f * env * exp(-DAMP * t) * cos(2.1f * s.omega[i] * t)
            }
            val k = min(1f, env / s.maxBend)
            val glow = lerp(Palette.Glow, Palette.Hot, k)

            // faint vibration blur, the lens shape a real ringing string shows
            if (!s.caught[i] && env > 1f) {
                val lens = Path()
                for (seg in 0..SEGMENTS) {
                    val tt = seg / SEGMENTS.toFloat()
                    val px = x0 + env * shapeAt(tt, c, morph)
                    if (seg == 0) lens.moveTo(px, yTop + tt * len) else lens.lineTo(px, yTop + tt * len)
                }
                for (seg in SEGMENTS downTo 0) {
                    val tt = seg / SEGMENTS.toFloat()
                    lens.lineTo(x0 - env * shapeAt(tt, c, morph), yTop + tt * len)
                }
                lens.close()
                drawPath(lens, glow.copy(alpha = 0.08f + 0.12f * k), blendMode = BlendMode.Plus)
            }

            val path = Path()
            for (seg in 0..SEGMENTS) {
                val tt = seg / SEGMENTS.toFloat()
                val dx = main * shapeAt(tt, c, morph) + harmonic * sin(TAU * tt)
                if (seg == 0) path.moveTo(x0 + dx, yTop + tt * len) else path.lineTo(x0 + dx, yTop + tt * len)
            }
            glowPath(path, 3f + 1.5f * k, 0.55f + 0.45f * k, glow = glow)
            drawCircle(Palette.Soft.copy(alpha = 0.7f), 3f, Offset(x0, yTop))
            drawCircle(Palette.Soft.copy(alpha = 0.7f), 3f, Offset(x0, yTop + len))
        }
    }
}

package com.adityaarya.fidgetorb.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class Particle(
    var x: Float, var y: Float,
    var vx: Float, var vy: Float,
    val decay: Float, val gravity: Float, val size: Float, val color: Color,
) {
    var life = 1f
}

class Ripple(val x: Float, val y: Float, val maxR: Float, val strength: Float, val color: Color) {
    var t = 0f
}

/**
 * Shared juice: additive sparks and pulse rings, an edge glow that charges with
 * every haptic hit, and a small screen shake on strong hits. Positions are
 * relative to the screen centre.
 */
class Fx {
    var energy = 0f
    var radius = 200f
    val shakeX = mutableFloatStateOf(0f)
    val shakeY = mutableFloatStateOf(0f)
    private var shakeAmp = 0f
    private var shakeT = 0f
    val particles = ArrayList<Particle>()
    val ripples = ArrayList<Ripple>()

    fun kick(strength: Float) {
        energy = min(1.2f, energy + strength * 0.25f)
        if (strength > 0.65f) shakeAmp = max(shakeAmp, (strength - 0.5f) * 7f)
    }

    fun shake(px: Float) { shakeAmp = max(shakeAmp, px) }

    fun ripple(at: Offset, size: Float = 0.28f, strength: Float = 1f, color: Color = Palette.Glow) {
        if (ripples.size < 12) ripples.add(Ripple(at.x, at.y, radius * size, strength.coerceIn(0f, 1f), color))
    }

    fun burst(
        at: Offset, count: Int, speed: Float,
        dirX: Float = 0f, dirY: Float = 0f, spread: Float = TAU,
        life: Float = 0.5f, gravity: Float = 0f, size: Float = 2.4f, color: Color = Palette.Hot,
    ) {
        val base = atan2(dirY, dirX)
        repeat(count) {
            if (particles.size >= 140) return
            val a = if (spread >= TAU) Random.nextFloat() * TAU else base + (Random.nextFloat() - 0.5f) * spread
            val sp = speed * (0.5f + Random.nextFloat() * 0.7f)
            particles.add(
                Particle(
                    at.x, at.y, cos(a) * sp, sin(a) * sp,
                    decay = 1f / (life * (0.6f + Random.nextFloat() * 0.6f)),
                    gravity = gravity, size = size * (0.7f + Random.nextFloat() * 0.6f), color = color,
                )
            )
        }
    }

    /** Returns true while anything is visible, so the overlay only redraws when needed. */
    fun step(dt: Float): Boolean {
        energy *= exp(-2.6f * dt)
        if (energy < 0.004f) energy = 0f
        shakeT += dt
        shakeAmp *= exp(-16f * dt)
        if (shakeAmp < 0.05f) shakeAmp = 0f
        shakeX.floatValue = shakeAmp * sin(shakeT * 83f)
        shakeY.floatValue = shakeAmp * cos(shakeT * 71f)

        if (particles.isNotEmpty()) {
            val drag = exp(-1.8f * dt)
            for (p in particles) {
                p.vx *= drag
                p.vy = p.vy * drag + p.gravity * dt
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.life -= p.decay * dt
            }
            particles.removeAll { it.life <= 0f }
        }
        if (ripples.isNotEmpty()) {
            for (r in ripples) r.t += dt * 2.4f
            ripples.removeAll { it.t >= 1f }
        }
        return particles.isNotEmpty() || ripples.isNotEmpty() || energy > 0f
    }
}

val LocalFx = staticCompositionLocalOf { Fx() }

/** Static backdrop: drawn once into its own layer, never redrawn. */
@Composable
fun FxBackground() {
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        val r = size.minDimension / 2f
        drawCircle(Palette.Dim.copy(alpha = 0.35f), r - 3f, center, style = Stroke(2f))
    }
}

/** Sparks, pulse rings and the energy edge glow, in their own layer, additive. */
@Composable
fun FxForeground(fx: Fx, frame: State<Long>) {
    Canvas(Modifier.fillMaxSize().graphicsLayer()) {
        frame.value
        val r = size.minDimension / 2f
        fx.radius = r
        for (rp in fx.ripples) {
            val t = rp.t
            val ease = 1f - (1f - t) * (1f - t) * (1f - t)
            val k = (1f - t) * rp.strength
            val c = center + Offset(rp.x, rp.y)
            drawCircle(Palette.Core.copy(alpha = 0.5f * k), rp.maxR * ease, c, style = Stroke(2f + 2f * (1f - t)))
        }
        for (p in fx.particles) {
            val k = p.life.coerceIn(0f, 1f)
            val pos = center + Offset(p.x, p.y)
            val tail = pos - Offset(p.vx, p.vy) * 0.028f
            drawLine(p.color.copy(alpha = k), pos, tail, strokeWidth = p.size * 1.3f * k + 0.8f, cap = StrokeCap.Round)
        }
    }
}

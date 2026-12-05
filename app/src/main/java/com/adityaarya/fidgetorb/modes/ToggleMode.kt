package com.adityaarya.fidgetorb.modes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.glowLine
import com.adityaarya.fidgetorb.core.glowRing
import com.adityaarya.fidgetorb.core.glowRoundRect
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.rim
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.sin

private class ToggleState {
    var p = 0f
    var v = 0f
    var target = 0f
    var held = false
    var downX = 0f
    var startP = 0f
    var moved = false
    var vel = 0f
    var lastT = 0L
    var travel = 1f
    var th = 1f
    var time = 0f
    var flash = 0f
}

/** Big neon switch. Drag, flick or tap it. Bezel flips it too. */
@Composable
fun ToggleMode() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val s = remember { ToggleState() }

    fun knobRel() = Offset(-s.travel / 2f + s.p.coerceIn(0f, 1f) * s.travel, 0f)

    OnBezel { dir ->
        if (!s.held) {
            s.target = if (dir > 0) 1f else 0f
            h.tick(0.3f)
        }
    }

    val frame = rememberFrameLoop { dt ->
        s.time += dt
        s.flash = (s.flash - dt * 2.2f).coerceAtLeast(0f)
        if (s.held) return@rememberFrameLoop true
        if (dt == 0f) return@rememberFrameLoop false
        s.v += (260f * (s.target - s.p) - 20f * s.v) * dt
        s.p += s.v * dt
        if (s.p > 1f || s.p < 0f) {
            val on = s.p > 1f
            s.p = if (on) 1f else 0f
            val st = (abs(s.v) / 6f).coerceIn(0f, 1f)
            if (st > 0.07f) {
                h.click(st.coerceAtLeast(0.4f), 40L)
                sfx.play(Snd.Clack, 0.3f + 0.7f * st, rate = if (on) 1.05f else 0.9f, minGapMs = 40L)
                if (st > 0.35f) {
                    val k = knobRel()
                    if (on) {
                        s.flash = 1f
                        fx.burst(k, (8 + 14 * st).toInt(), s.th * 6f * st, life = 0.55f, size = 2.6f)
                        fx.ripple(k, 0.4f * st, st)
                    } else {
                        fx.burst(k, (4 + 6 * st).toInt(), s.th * 4f * st, life = 0.4f, size = 2f, color = Palette.Soft)
                    }
                }
            }
            s.v = -s.v * 0.3f
        }
        val moving = abs(s.v) > 0.002f || abs(s.target - s.p) > 0.0005f
        if (!moving) { s.p = s.target; s.v = 0f }
        moving || s.flash > 0f
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer()
            .pointerInput(Unit) {
                trackTouches(
                    onDown = { p, t ->
                        s.held = true
                        s.downX = p.x
                        s.startP = s.p
                        s.moved = false
                        s.vel = 0f
                        s.v = 0f
                        s.lastT = t
                    },
                    onMove = { p, t ->
                        val dx = p.x - s.downX
                        if (abs(dx) > 8f) s.moved = true
                        if (s.moved) {
                            val np = (s.startP + dx / s.travel).coerceIn(0f, 1f)
                            val dts = (t - s.lastT).coerceAtLeast(1L) / 1000f
                            s.vel = 0.5f * s.vel + 0.5f * (np - s.p) / dts
                            if ((s.p < 0.5f) != (np < 0.5f)) {
                                h.tick(0.5f)
                                sfx.play(Snd.Tick, 0.6f)
                            }
                            s.p = np
                            s.lastT = t
                        }
                    },
                    onUp = { _, t ->
                        s.held = false
                        if (!s.moved) {
                            s.target = if (s.target > 0.5f) 0f else 1f
                        } else {
                            if (t - s.lastT > 60L) s.vel = 0f
                            s.target = when {
                                s.vel > 1.5f -> 1f
                                s.vel < -1.5f -> 0f
                                s.p > 0.5f -> 1f
                                else -> 0f
                            }
                            s.v = s.vel.coerceIn(-8f, 8f)
                        }
                    },
                )
            },
    ) {
        frame.value
        rim()
        val r = size.minDimension / 2f
        val tw = r * 1.15f
        val th = r * 0.46f
        s.th = th
        val tl = Offset(center.x - tw / 2f, center.y - th / 2f)
        s.travel = tw - th
        val on = s.p.coerceIn(0f, 1f)
        val pulse = 0.5f

        drawRoundRect(Palette.Glow.copy(alpha = 0.06f + 0.10f * on), tl, Size(tw, th), CornerRadius(th / 2f, th / 2f))
        val leftX = tl.x + th / 2f
        val kx = leftX + on * s.travel
        val fillW = (kx - tl.x) + th / 2f
        val fillAlpha = (0.18f + 0.3f * on + 0.08f * on * pulse + 0.4f * s.flash).coerceAtMost(1f)
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(Palette.Glow.copy(alpha = fillAlpha * 0.3f), lerp(Palette.Glow, Palette.Hot, s.flash).copy(alpha = fillAlpha)),
                startX = tl.x, endX = tl.x + fillW,
            ),
            tl, Size(fillW, th), CornerRadius(th / 2f, th / 2f), blendMode = BlendMode.Plus,
        )
        glowRoundRect(tl, Size(tw, th), th / 2f, 3.5f, 0.45f + 0.55f * on)

        val rightX = tl.x + tw - th / 2f
        glowLine(Offset(leftX, center.y - th * 0.14f), Offset(leftX, center.y + th * 0.14f), 3f, 0.3f + 0.5f * on)
        glowRing(Offset(rightX, center.y), th * 0.13f, 2.5f, 0.35f)

        val moveV = if (s.held) s.vel else s.v
        val stretch = (abs(moveV) * 0.07f).coerceIn(0f, 0.55f)
        val kd = th * 0.72f
        val kw = kd * (1f + stretch)
        val kh = kd * (1f - stretch * 0.25f)
        val kc = Offset(kx, center.y)
        val halo = kd * (1.5f + 0.4f * s.flash)
        drawCircle(
            Brush.radialGradient(
                0f to lerp(Palette.Glow, Palette.Hot, s.flash).copy(alpha = 0.6f),
                1f to Color.Transparent,
                center = kc, radius = halo,
            ),
            halo, kc, blendMode = BlendMode.Plus,
        )
        drawRoundRect(Palette.Core, Offset(kx - kw / 2f, center.y - kh / 2f), Size(kw, kh), CornerRadius(kh / 2f, kh / 2f))
    }
}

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
import androidx.compose.ui.graphics.Path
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
import com.adityaarya.fidgetorb.core.glowPath
import com.adityaarya.fidgetorb.core.glowRoundRect
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.rim
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sign

private const val COILS = 9

private class SpringState {
    var dx = 0f; var dy = 0f
    var vx = 0f; var vy = 0f
    var held = false
    var grabX = 0f; var grabY = 0f
    var lastCoil = 0
    var lastT = 0L
    var lastDx = 0f; var lastDy = 0f
    var r = 0f
    var capFlash = 0f
    val l0 get() = r * 0.9f
    val dyMin get() = -l0 * 0.5f
    val dyMax get() = r * 0.42f
    val dxMax get() = r * 0.35f
    val anchorY get() = -r * 0.62f
    val handleY get() = anchorY + l0 + dy
}

/** Neon coil spring. Pull or squash the handle and let it boing. */
@Composable
fun SpringMode() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val s = remember { SpringState() }

    OnBezel { dir ->
        if (!s.held && s.r > 0f) {
            s.vy += dir * s.r * 1.4f
            h.tick(0.35f)
            sfx.play(Snd.Boing, 0.25f, rate = 1.6f)
        }
    }

    val frame = rememberFrameLoop { dt ->
        s.capFlash = (s.capFlash - dt * 3f).coerceAtLeast(0f)
        if (s.held || s.r == 0f) return@rememberFrameLoop true
        if (dt == 0f) return@rememberFrameLoop false
        val prevDy = s.dy
        s.vy += (-150f * s.dy - 4.5f * s.vy) * dt
        s.dy += s.vy * dt
        s.vx += (-110f * s.dx - 4f * s.vx) * dt
        s.dx += s.vx * dt
        if (s.dy < s.dyMin) {
            s.dy = s.dyMin
            if (s.vy < -s.r * 0.5f) {
                val st = (-s.vy / (s.r * 6f)).coerceIn(0.3f, 1f)
                h.thud(st)
                sfx.play(Snd.Clack, 0.4f + 0.6f * st, rate = 0.8f, minGapMs = 40L)
                s.capFlash = 1f
                fx.burst(Offset(s.dx, s.handleY), (5 + 10 * st).toInt(), s.r * 1.3f * st, dirX = 0f, dirY = 1f, spread = 2.6f, life = 0.45f, size = 2.2f)
            }
            s.vy = -s.vy * 0.4f
        } else if (s.dy > s.dyMax) {
            s.dy = s.dyMax
            s.vy = -s.vy * 0.4f
        }
        if ((prevDy > 0f && s.dy <= 0f) || (prevDy < 0f && s.dy >= 0f)) {
            val sp = abs(s.vy)
            if (sp > s.r * 0.4f) h.tick((sp / (s.r * 8f)).coerceIn(0.15f, 0.8f), 20L)
        }
        val moving = abs(s.dy) > 0.3f || abs(s.dx) > 0.3f || abs(s.vy) > 0.5f || abs(s.vx) > 0.5f
        if (!moving) { s.dx = 0f; s.dy = 0f; s.vx = 0f; s.vy = 0f }
        moving || s.capFlash > 0f
    }

    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer()
            .pointerInput(Unit) {
                trackTouches(
                    onDown = { p, t ->
                        s.held = true
                        s.grabX = s.dx - p.x
                        s.grabY = s.dy - p.y
                        s.vx = 0f; s.vy = 0f
                        s.lastDx = s.dx; s.lastDy = s.dy; s.lastT = t
                        s.lastCoil = floor(s.dy / (s.l0 / COILS)).toInt()
                        h.tick(0.35f)
                    },
                    onMove = { p, t ->
                        val ndx = (p.x + s.grabX).coerceIn(-s.dxMax, s.dxMax)
                        val ndy = (p.y + s.grabY).coerceIn(s.dyMin, s.dyMax)
                        val coil = floor(ndy / (s.l0 / COILS)).toInt()
                        if (coil != s.lastCoil) {
                            s.lastCoil = coil
                            val k = (0.25f + abs(ndy) / s.r * 0.6f).coerceAtMost(0.85f)
                            h.tick(k, 12L)
                            sfx.play(Snd.Tick, 0.4f + 0.4f * k, rate = 0.7f + abs(ndy) / s.r)
                        }
                        val dts = (t - s.lastT).coerceAtLeast(1L) / 1000f
                        s.vx = 0.5f * s.vx + 0.5f * (ndx - s.lastDx) / dts
                        s.vy = 0.5f * s.vy + 0.5f * (ndy - s.lastDy) / dts
                        s.dx = ndx; s.dy = ndy
                        s.lastDx = ndx; s.lastDy = ndy; s.lastT = t
                    },
                    onUp = { _, t ->
                        s.held = false
                        if (t - s.lastT > 60L) { s.vx = 0f; s.vy = 0f }
                        val k = (abs(s.dy) / s.dyMax).coerceIn(0f, 1f)
                        if (k > 0.15f) {
                            h.thud(0.3f + 0.7f * k)
                            sfx.play(Snd.Boing, 0.3f + 0.7f * k, rate = 1.25f - 0.35f * k)
                            val at = Offset(s.dx, s.handleY)
                            fx.burst(at, (4 + 12 * k).toInt(), s.r * 1.2f * k, dirX = 0f, dirY = -sign(s.dy), spread = 1.8f, life = 0.5f, size = 2.2f)
                            fx.ripple(at, 0.15f + 0.25f * k, k)
                        }
                    },
                )
            },
    ) {
        frame.value
        rim()
        val r = size.minDimension / 2f
        s.r = r
        val tension = (abs(s.dy) / s.dyMax).coerceIn(0f, 1f)
        val glow = lerp(Palette.Glow, Palette.Hot, tension)

        val capW = r * 0.34f
        val capH = r * 0.14f
        val anchor = Offset(center.x, center.y + s.anchorY)
        val capTl = Offset(anchor.x - capW / 2f, anchor.y - capH)
        drawRoundRect(Palette.Glow.copy(alpha = 0.18f + 0.3f * s.capFlash), capTl, Size(capW, capH), CornerRadius(capH * 0.3f, capH * 0.3f))
        glowRoundRect(capTl, Size(capW, capH), capH * 0.3f, 3f, 0.8f)

        val speedK = (abs(s.vy) / (s.r * 6f)).coerceIn(0f, 0.3f)
        val hw = r * 0.3f * (1f + speedK)
        val hh = r * 0.13f * (1f - speedK * 0.6f)
        val handleC = Offset(center.x + s.dx, center.y + s.handleY)
        val handleTop = Offset(handleC.x, handleC.y - hh / 2f)

        val dirX = handleTop.x - anchor.x
        val dirY = handleTop.y - anchor.y
        val len = hypot(dirX, dirY).coerceAtLeast(1f)
        val nX = -dirY / len
        val nY = dirX / len
        val w = r * 0.17f
        val segs = COILS * 2
        val path = Path()
        for (k in 0..segs) {
            val t = k / segs.toFloat()
            val side = when {
                k == 0 || k == segs -> 0f
                k % 2 == 1 -> 1f
                else -> -1f
            }
            val px = anchor.x + dirX * t + nX * w * side
            val py = anchor.y + dirY * t + nY * w * side
            if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        glowPath(path, r * 0.028f * (1f + 0.3f * tension), 0.7f + 0.3f * tension, glow = glow)

        val hTl = Offset(handleC.x - hw / 2f, handleC.y - hh / 2f)
        val halo = hw * 0.9f
        drawCircle(
            Brush.radialGradient(0f to glow.copy(alpha = 0.25f + 0.3f * tension), 1f to Color.Transparent, center = handleC, radius = halo),
            halo, handleC, blendMode = BlendMode.Plus,
        )
        drawRoundRect(Palette.Glow.copy(alpha = 0.22f + 0.3f * tension), hTl, Size(hw, hh), CornerRadius(hh / 2f, hh / 2f))
        glowRoundRect(hTl, Size(hw, hh), hh / 2f, 3f, 1f, glow = glow)
        glowLine(Offset(handleC.x - hw * 0.22f, handleC.y), Offset(handleC.x + hw * 0.22f, handleC.y), 2.5f, 0.6f)
    }
}

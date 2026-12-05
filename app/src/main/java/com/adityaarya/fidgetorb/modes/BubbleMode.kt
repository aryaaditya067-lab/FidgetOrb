package com.adityaarya.fidgetorb.modes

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.BumpText
import com.adityaarya.fidgetorb.core.Fx
import com.adityaarya.fidgetorb.core.Haptics
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Sfx
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.glowRing
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private class Bubble(val x: Float, val y: Float) {
    var popped = false
    var popT = 9f
    var inflate = 1f
    var wob = 0f
    var wobT = 9f
}

private class BubbleState {
    var bubbles: List<Bubble> = emptyList()
    var order: List<Int> = emptyList()
    var br = 0f
    var layoutR = -1f
    var allPoppedT = -1f
    var combo = 0
    var comboT = 9f
    val comboShown = mutableIntStateOf(0)

    fun layout(r: Float) {
        if (r == layoutR) return
        layoutR = r
        br = r * 0.165f
        val step = br * 2f * 1.06f
        val dy = step * sqrt(3f) / 2f
        val list = ArrayList<Bubble>()
        for (row in -4..4) {
            val y = row * dy
            val off = if (row % 2 != 0) step / 2f else 0f
            for (col in -5..5) {
                val x = col * step + off
                if (hypot(x, y) + br <= r * 0.93f) list.add(Bubble(x, y))
            }
        }
        bubbles = list
        order = list.indices.sortedBy { atan2(list[it].x, -list[it].y).let { a -> if (a < 0f) a + TAU else a } }
    }

    fun hit(p: Offset): Bubble? =
        bubbles.firstOrNull { !it.popped && it.inflate > 0.6f && hypot(p.x - it.x, p.y - it.y) < br * 0.98f }

    /** Pop happens on the very first frame of contact: sound, haptic and flash all land together. */
    fun pop(b: Bubble, h: Haptics, fx: Fx, sfx: Sfx, stats: Stats) {
        b.popped = true
        b.popT = 0f
        combo = if (comboT < 0.45f) combo + 1 else 1
        comboT = 0f
        if (combo >= 2) comboShown.intValue = combo
        if (combo >= 3 && stats.recordCombo(combo) && combo % 5 == 0) sfx.play(Snd.Chime, 0.6f)
        h.pop()
        sfx.pop(1f, rate = (0.95f + 0.035f * (combo - 1)).coerceAtMost(1.6f))
        val boost = 1f + (combo.coerceAtMost(8) - 1) * 0.08f
        val at = Offset(b.x, b.y)
        fx.burst(at, (8 * boost).toInt(), br * 6.5f * boost, life = 0.45f, gravity = br * 14f, size = 2.4f)
        fx.ripple(at, 0.38f * boost, 1f)
        if (combo >= 5) fx.shake(1.5f + combo * 0.25f)
        for (o in bubbles) {
            if (o === b || o.popped) continue
            val d = hypot(o.x - b.x, o.y - b.y)
            val reach = br * 2.8f
            if (d < reach) {
                o.wob = max(o.wob * 0.5f, 0.05f + 0.13f * (1f - d / reach))
                o.wobT = 0f
            }
        }
    }
}

/** Endless neon bubble wrap. Touch pops instantly, drag rips a row, chain pops for combos. */
@Composable
fun BubbleMode() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { BubbleState() }

    OnBezel { dir ->
        val seq = if (dir > 0) s.order else s.order.asReversed()
        val next = seq.firstOrNull { !s.bubbles[it].popped && s.bubbles[it].inflate > 0.6f }
        if (next != null) s.pop(s.bubbles[next], h, fx, sfx, stats)
    }

    val frame = rememberFrameLoop { dt ->
        if (s.bubbles.isEmpty()) return@rememberFrameLoop true
        s.comboT += dt
        if (s.comboT > 1.2f && s.comboShown.intValue != 0) s.comboShown.intValue = 0
        var active = false
        for ((rank, idx) in s.order.withIndex()) {
            val b = s.bubbles[idx]
            if (b.popT < 0.4f) { b.popT += dt; active = true }
            if (b.wobT < 1.2f) { b.wobT += dt; active = true } else b.wob = 0f
            if (b.inflate < 1f) {
                val before = b.inflate
                b.inflate = (b.inflate + dt * 2.6f).coerceAtMost(1f)
                active = true
                if (before < 0f && b.inflate >= 0f) {
                    sfx.play(Snd.Blip, 0.35f, rate = 0.8f + rank * 0.04f, jitter = 0f, minGapMs = 0L)
                    h.tick(0.15f, 0L)
                }
            }
        }
        if (s.bubbles.all { it.popped }) {
            active = true
            s.allPoppedT = if (s.allPoppedT < 0f) 0f else s.allPoppedT + dt
            if (s.allPoppedT > 0.8f) {
                s.allPoppedT = -1f
                stats.sheetsCleared.intValue += 1
                s.order.forEachIndexed { rank, idx ->
                    val b = s.bubbles[idx]
                    b.popped = false
                    b.inflate = -rank * 0.035f
                }
                sfx.play(Snd.Chime, 0.7f)
                fx.ripple(Offset.Zero, 1f, 1f)
                fx.burst(Offset.Zero, 30, s.layoutR * 1.8f, life = 0.6f, color = Palette.Soft)
                h.thud(0.6f)
            }
        }
        active
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    trackTouches(
                        onDown = { p, _ -> s.hit(p)?.let { s.pop(it, h, fx, sfx, stats) } },
                        onMove = { p, _ -> s.hit(p)?.let { s.pop(it, h, fx, sfx, stats) } },
                        onUp = { _, _ -> },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            s.layout(r)
            val br = s.br

            for (b in s.bubbles) {
                val c = center + Offset(b.x, b.y)
                if (b.popped) {
                    // quick squish-flat, then a crinkled crater
                    val pt = b.popT
                    if (pt < 0.12f) {
                        val k = 1f - pt / 0.12f
                        val rr = br * (0.8f + 0.2f * k)
                        drawCircle(Palette.Core.copy(alpha = 0.55f * k), rr, c)
                        glowRing(c, br * (1f + 0.5f * (1f - k)), 1f + 3f * k, k)
                    } else {
                        drawCircle(
                            Palette.Dim.copy(alpha = 0.7f), br * 0.84f, c,
                            style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(br * 0.16f, br * 0.2f))),
                        )
                        drawCircle(Palette.Dim.copy(alpha = 0.35f), br * 0.18f, c)
                    }
                } else {
                    val t = b.inflate.coerceIn(0f, 1f)
                    val tm = t - 1f
                    var sc = 1f + 2.2f * tm * tm * tm + 1.2f * tm * tm
                    if (b.wob > 0f) sc *= 1f + b.wob * exp(-5f * b.wobT) * sin(30f * b.wobT)
                    val rr = br * sc
                    if (rr <= 1f) continue
                    drawCircle(
                        Brush.radialGradient(
                            0f to Palette.Soft.copy(alpha = 0.16f),
                            1f to Palette.Glow.copy(alpha = 0.03f),
                            center = c - Offset(rr * 0.3f, rr * 0.3f), radius = rr * 1.3f,
                        ),
                        rr, c,
                    )
                    glowRing(c, rr, 3f, 0.85f)
                    drawArc(
                        Palette.Core.copy(alpha = 0.6f), 200f, 50f, false,
                        c - Offset(rr * 0.62f, rr * 0.62f), Size(rr * 1.24f, rr * 1.24f),
                        style = Stroke(rr * 0.09f, cap = StrokeCap.Round),
                    )
                }
            }
        }

        val combo = s.comboShown.intValue
        BumpText(
            text = if (combo >= 2) "x$combo" else "",
            key = combo,
            color = Palette.Core,
            size = (16 + combo.coerceAtMost(12)).sp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = 40.dp)
                .graphicsLayer { alpha = if (combo >= 2) 1f else 0f },
            bump = 1.6f,
        )
    }
}

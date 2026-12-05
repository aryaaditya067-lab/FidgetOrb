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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private class Slab(val x: Float, val w: Float)
private class Chunk(var x: Float, var y: Float, val w: Float, val level: Int, var vy: Float, var rot: Float, val spin: Float)

private class StackState {
    var r = 0f
    var bh = 0f
    var baseW = 0f
    val slabs = ArrayList<Slab>()
    val chunks = ArrayList<Chunk>()
    var curW = 0f
    var phase = 0f
    var amp = 0f
    var streak = 0
    var dead = false
    var perfectFlash = 0f
    val cam = Springy(0f, 120f, 18f)
    val score = mutableIntStateOf(0)
    val perfect = mutableIntStateOf(0)
    val over = mutableIntStateOf(0)

    fun curX(): Float = amp * sin(phase)
    fun speed(): Float = (2.0f + slabs.size * 0.06f).coerceAtMost(4.6f)

    fun reset() {
        slabs.clear(); chunks.clear()
        slabs.add(Slab(0f, baseW))
        curW = baseW
        phase = -PIf / 2f
        streak = 0
        dead = false
        cam.value = 0f; cam.target = 0f
        score.intValue = 0
        perfect.intValue = 0
        over.intValue = 0
    }
}

private fun shade(i: Int): Color = lerp(Palette.Glow, Palette.Core, ((i * 0.23f) % 1f))

/** Stack: a slab swings side to side, tap (or click the bezel) to drop it. Land it perfectly to keep it wide. */
@Composable
fun StackGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { StackState() }

    // screen y of slab [level] relative to centre
    fun slabY(level: Int): Float = s.r * 0.5f - level * s.bh + s.cam.value

    fun drop() {
        if (s.dead) return
        val prev = s.slabs.last()
        val x = s.curX()
        val level = s.slabs.size
        val diff = x - prev.x
        if (abs(diff) < s.r * 0.014f) {
            // perfect
            s.streak++
            if (s.streak >= 3) s.curW = min(s.baseW, s.curW + s.r * 0.025f)
            s.slabs.add(Slab(prev.x, s.curW))
            s.perfect.intValue = s.streak
            s.perfectFlash = 1f
            h.thud(0.6f)
            sfx.play(Snd.Chime, 0.45f, rate = (0.8f + s.streak * 0.06f).coerceAtMost(1.6f), minGapMs = 0L)
            fx.ripple(Offset(prev.x, slabY(level)), 0.35f, 1f)
            fx.burst(Offset(prev.x, slabY(level)), 10, s.r * 0.9f, life = 0.4f)
        } else {
            val l = max(x - s.curW / 2f, prev.x - prev.w / 2f)
            val rr = min(x + s.curW / 2f, prev.x + prev.w / 2f)
            val ov = rr - l
            s.streak = 0
            s.perfect.intValue = 0
            if (ov <= 0f) {
                s.chunks.add(Chunk(x, slabY(level), s.curW, level, 0f, 0f, if (diff > 0) 2f else -2f))
                s.dead = true
                s.over.intValue = 1
                h.thud(1f)
                sfx.play(Snd.Thud, 0.9f)
                fx.shake(5f)
                if (s.score.intValue > stats.bestStack.intValue) {
                    stats.bestStack.intValue = s.score.intValue
                    sfx.play(Snd.Chime, 0.6f)
                }
                return
            }
            val cutW = s.curW - ov
            val cutX = if (diff > 0) rr + cutW / 2f else l - cutW / 2f
            s.chunks.add(Chunk(cutX, slabY(level), cutW, level, 0f, 0f, if (diff > 0) 2.5f else -2.5f))
            s.curW = ov
            s.slabs.add(Slab((l + rr) / 2f, ov))
            h.click(0.7f)
            sfx.play(Snd.Clack, 0.7f, rate = (0.8f + level * 0.02f).coerceAtMost(1.5f))
        }
        s.score.intValue = s.slabs.size - 1
        // next slab comes in from alternating sides
        s.phase = if (s.slabs.size % 2 == 0) -PIf / 2f else PIf / 2f
        s.cam.target = max(0f, (s.slabs.size - 4) * s.bh)
    }

    OnBezel { _ -> drop() }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        s.cam.step(dt)
        if (!s.dead) s.phase += s.speed() * dt
        s.perfectFlash = (s.perfectFlash - dt * 2f).coerceAtLeast(0f)
        for (ch in s.chunks) {
            ch.vy += s.r * 3f * dt
            ch.y += ch.vy * dt
            ch.rot += ch.spin * dt
        }
        s.chunks.removeAll { it.y > s.r * 2f }
        true
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    trackTouches(
                        onDown = { _, _ ->
                            if (s.dead && s.chunks.isEmpty()) { s.reset(); h.click(0.6f) } else drop()
                        },
                        onMove = { _, _ -> },
                        onUp = { _, _ -> },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.bh = r * 0.095f
                s.baseW = r * 0.62f
                s.amp = r * 0.62f
                s.reset()
            }
            val c = center
            val first = max(0, s.slabs.size - 14)
            for (i in first until s.slabs.size) {
                val sl = s.slabs[i]
                val y = slabY(i)
                if (y > r * 1.1f) continue
                drawSlab(c + Offset(sl.x, y), sl.w, s.bh, shade(i), if (i == s.slabs.size - 1) s.perfectFlash else 0f)
            }
            if (!s.dead) {
                val lvl = s.slabs.size
                drawSlab(c + Offset(s.curX(), slabY(lvl)), s.curW, s.bh, shade(lvl), 0f)
            }
            for (ch in s.chunks) {
                val cc = c + Offset(ch.x, ch.y)
                withTransform({ rotate(ch.rot * 57.3f, cc) }) {
                    drawSlab(cc, ch.w, s.bh, shade(ch.level).copy(alpha = 0.8f), 0f)
                }
            }
        }

        BumpText(
            text = "${s.score.intValue}", key = s.score.intValue, color = Palette.Core, size = 22.sp,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = 42.dp), bump = 1.3f,
        )
        BumpText(
            text = if (s.perfect.intValue > 0) (if (s.perfect.intValue > 1) "PERFECT x${s.perfect.intValue}" else "PERFECT") else "",
            key = s.perfect.intValue, color = Palette.Core, size = 11.sp,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = 72.dp), bump = 1.6f,
        )
        if (s.over.intValue != 0) ResultCard("TOWER FELL", "height ${s.score.intValue} · best ${stats.bestStack.intValue}")
    }
}

private fun DrawScope.drawSlab(c: Offset, w: Float, h: Float, col: Color, flash: Float) {
    val tl = Offset(c.x - w / 2f, c.y - h / 2f)
    drawRoundRect(col, tl, Size(w, h * 0.94f), CornerRadius(h * 0.18f, h * 0.18f))
    drawRoundRect(Color.White.copy(alpha = 0.35f), tl, Size(w, h * 0.18f), CornerRadius(h * 0.18f, h * 0.18f))
    if (flash > 0f) drawRoundRect(Color.White.copy(alpha = 0.6f * flash), tl, Size(w, h * 0.94f), CornerRadius(h * 0.18f, h * 0.18f))
}

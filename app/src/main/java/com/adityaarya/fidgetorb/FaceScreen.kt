package com.adityaarya.fidgetorb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.PIf
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Springy
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private class FaceState {
    val lookX = Springy(0f, 140f, 15f)
    val lookY = Springy(0f, 140f, 15f)
    val happy = Springy(0f, 220f, 20f)
    val squish = Springy(1f, 700f, 14f)
    var blinkT = -1f
    var nextBlink = 2f
    var wanderT = 1f
    var touching = false
    var moved = false
    var holdT = 0f
    var purrT = 0f
    var tx = 0f; var ty = 0f
    var downX = 0f; var downY = 0f
    var r = 200f
    val hint = mutableFloatStateOf(1f)
}

/** Home face: eyes follow your finger, it blinks, hold it and it gets happy. Tap to open the menu. */
@Composable
fun FaceScreen(onTap: () -> Unit) {
    val h = LocalHaptics.current
    val sfx = LocalSfx.current
    val s = remember { FaceState() }
    val tap by rememberUpdatedState(onTap)

    OnBezel { dir ->
        s.lookX.target = (s.lookX.target + dir * 0.35f).coerceIn(-1f, 1f)
        s.wanderT = 2f
        h.tick(0.3f)
    }

    val frame = rememberFrameLoop { dt ->
        if (s.touching) {
            s.holdT += dt
            val d = s.r * 0.6f
            s.lookX.target = (s.tx / d).coerceIn(-1f, 1f)
            s.lookY.target = (s.ty / d).coerceIn(-1f, 1f)
            if (s.holdT > 0.35f && !s.moved) {
                s.happy.target = 1f
                s.purrT -= dt
                if (s.purrT <= 0f) {
                    s.purrT = 0.11f
                    h.tick(0.3f, 0L)
                }
            }
        } else {
            s.wanderT -= dt
            if (s.wanderT <= 0f) {
                s.wanderT = 1.2f + Random.nextFloat() * 2.2f
                if (Random.nextFloat() < 0.35f) {
                    s.lookX.target = 0f; s.lookY.target = 0f
                } else {
                    s.lookX.target = (Random.nextFloat() - 0.5f) * 1.5f
                    s.lookY.target = (Random.nextFloat() - 0.5f) * 1.0f
                }
            }
        }
        if (s.blinkT >= 0f) {
            s.blinkT += dt
            if (s.blinkT > 0.16f) {
                s.blinkT = -1f
                s.nextBlink = if (Random.nextFloat() < 0.2f) 0.18f else 2f + Random.nextFloat() * 3f
            }
        } else {
            s.nextBlink -= dt
            if (s.nextBlink <= 0f) s.blinkT = 0f
        }
        if (s.hint.floatValue > 0f) s.hint.floatValue = (s.hint.floatValue - dt / 4f).coerceAtLeast(0f)
        s.lookX.step(dt); s.lookY.step(dt); s.happy.step(dt); s.squish.step(dt)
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
                            s.touching = true
                            s.moved = false
                            s.holdT = 0f
                            s.purrT = 0f
                            s.tx = p.x; s.ty = p.y
                            s.downX = p.x; s.downY = p.y
                            s.squish.target = 0.92f
                            h.tick(0.35f)
                        },
                        onMove = { p, _ ->
                            s.tx = p.x; s.ty = p.y
                            if (hypot(p.x - s.downX, p.y - s.downY) > 14f) s.moved = true
                        },
                        onUp = { _, _ ->
                            s.touching = false
                            s.squish.target = 1f
                            s.squish.kick(2.5f)
                            val wasHappy = s.happy.target > 0.5f
                            s.happy.target = 0f
                            if (wasHappy) {
                                h.thud(0.5f)
                                sfx.play(Snd.Boing, 0.35f, rate = 1.8f)
                            } else if (!s.moved && s.holdT < 0.35f) {
                                sfx.play(Snd.Blip, 0.6f, rate = 1.1f)
                                h.click(0.6f)
                                tap()
                            }
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            s.r = r
            val c = center
            val hap = s.happy.value.coerceIn(0f, 1f)
            val sq = s.squish.value
            val lx = s.lookX.value
            val ly = s.lookY.value

            val blink = if (s.blinkT >= 0f) sin(PIf * (s.blinkT / 0.16f).coerceIn(0f, 1f)) else 0f
            val open = (1f - 0.92f * blink) * (1f - 0.78f * hap)

            withTransform({ scale(2f - sq, sq, c) }) {
                val ew = r * 0.21f
                val eh = r * 0.33f
                for (sx in listOf(-1f, 1f)) {
                    val ec = c + Offset(sx * r * 0.22f + lx * r * 0.03f, -r * 0.1f + ly * r * 0.03f)
                    val h2 = eh * open
                    drawOval(Palette.Core, ec - Offset(ew / 2f, h2 / 2f), Size(ew, h2))
                    if (open > 0.35f) {
                        val pw = ew * 0.5f
                        val ph = h2 * 0.5f
                        val pc = ec + Offset(lx * ew * 0.22f, ly * h2 * 0.22f)
                        drawOval(Color.Black, pc - Offset(pw / 2f, ph / 2f), Size(pw, ph))
                        drawCircle(Palette.Core, pw * 0.16f, pc + Offset(-pw * 0.18f, -ph * 0.22f))
                    }
                }
                // smile: a half-moon that grows when happy
                val mw = r * (0.3f + 0.12f * hap)
                val mh = r * (0.13f + 0.08f * hap)
                val my = c.y + r * 0.24f
                drawArc(Palette.Core, 0f, 180f, true, Offset(c.x - mw / 2f + lx * r * 0.02f, my - mh), Size(mw, mh * 2f))
            }
        }
        BasicText(
            text = "tap · hold",
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-22).dp).graphicsLayer { alpha = 0.5f * s.hint.floatValue },
            style = TextStyle(color = Palette.Soft, fontSize = 10.sp, textAlign = TextAlign.Center),
        )
    }
}

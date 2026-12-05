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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.adityaarya.fidgetorb.core.deg
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import com.adityaarya.fidgetorb.core.wrapAngle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Thing(val angle: Float, val lane: Int, val half: Float, val gem: Boolean) {
    var taken = false
}

private class OrbitState {
    var r = 0f
    var theta = 0f
    var start = 0f
    var omega = 1.3f
    var lane = 0                 // 0 outer, 1 inner
    val laneR = Springy(0f, 600f, 34f)
    val things = ArrayList<Thing>()
    var spawnAt = 0f
    var gems = 0
    var dead = false
    var t = 0f
    val score = mutableIntStateOf(0)
    val over = mutableIntStateOf(0)

    fun radius(l: Int): Float = if (l == 0) r * 0.78f else r * 0.56f

    fun reset() {
        theta = -PIf / 2f
        start = theta
        omega = 1.3f
        lane = 0
        laneR.value = radius(0); laneR.target = radius(0); laneR.velocity = 0f
        things.clear()
        spawnAt = theta + 1.2f
        gems = 0
        dead = false
        score.intValue = 0
        over.intValue = 0
    }

    fun spawn() {
        while (spawnAt < theta + TAU * 0.72f) {
            val l = Random.nextInt(2)
            val roll = Random.nextFloat()
            when {
                roll < 0.62f -> {
                    things.add(Thing(spawnAt, l, 0.1f + Random.nextFloat() * 0.07f, false))
                    if (Random.nextFloat() < 0.6f) things.add(Thing(spawnAt, 1 - l, 0.03f, true))
                }
                roll < 0.82f -> {
                    // staggered pair: forces a quick double switch
                    things.add(Thing(spawnAt, l, 0.09f, false))
                    things.add(Thing(spawnAt + 0.42f, 1 - l, 0.09f, false))
                    spawnAt += 0.42f
                }
                else -> {
                    for (k in 0 until 3) things.add(Thing(spawnAt + k * 0.12f, l, 0.03f, true))
                }
            }
            spawnAt += 0.62f + Random.nextFloat() * 0.35f
        }
    }
}

/** Orbit Dash: you race around the rim. Tap (or turn the bezel) to hop between the two lanes and dodge the blocks. */
@Composable
fun OrbitDashGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { OrbitState() }

    fun switchTo(l: Int) {
        if (s.dead || l == s.lane) return
        s.lane = l
        s.laneR.target = s.radius(l)
        h.tick(0.45f)
        sfx.play(Snd.Tick, 0.6f, rate = if (l == 0) 1.3f else 1f)
    }

    OnBezel { dir -> switchTo(if (dir > 0) 0 else 1) }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        s.t += dt
        s.laneR.step(dt)
        if (s.dead) return@rememberFrameLoop true
        s.omega = (s.omega + dt * 0.012f).coerceAtMost(3.2f)
        s.theta += s.omega * dt
        s.spawn()
        s.things.removeAll { it.angle < s.theta - 1.0f }

        val pr = s.r * 0.04f
        for (th in s.things) {
            if (th.taken) continue
            val tr = s.radius(th.lane)
            if (abs(s.laneR.value - tr) > s.r * 0.06f) continue
            val angR = pr / tr
            if (abs(wrapAngle(s.theta - th.angle)) < th.half + angR) {
                val at = Offset(cos(th.angle) * tr, sin(th.angle) * tr)
                if (th.gem) {
                    th.taken = true
                    s.gems++
                    h.tick(0.6f, 0L)
                    sfx.play(Snd.Blip, 0.6f, rate = (1f + (s.gems % 8) * 0.05f), minGapMs = 0L)
                    fx.burst(at, 6, s.r * 0.6f, life = 0.35f, color = Palette.Glow)
                } else {
                    s.dead = true
                    s.over.intValue = 1
                    h.thud(1f)
                    sfx.play(Snd.Thud, 0.9f)
                    fx.shake(6f)
                    fx.burst(at, 26, s.r * 1.4f, life = 0.6f, color = Palette.Core)
                    fx.ripple(at, 0.4f, 1f)
                    if (s.score.intValue > stats.bestOrbit.intValue) {
                        stats.bestOrbit.intValue = s.score.intValue
                        sfx.play(Snd.Chime, 0.6f)
                    }
                    break
                }
            }
        }
        val sc = ((s.theta - s.start) / TAU * 10f).toInt() + s.gems * 5
        if (sc != s.score.intValue && !s.dead) s.score.intValue = sc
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
                            if (s.dead) { s.reset(); h.click(0.6f) } else switchTo(1 - s.lane)
                        },
                        onMove = { _, _ -> },
                        onUp = { _, _ -> },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) { s.r = r; s.reset() }
            val c = center
            val thick = r * 0.075f
            for (l in 0..1) drawCircle(Palette.Dim.copy(alpha = 0.55f), s.radius(l), c, style = Stroke(2f))

            for (th in s.things) {
                if (th.taken) continue
                val ahead = th.angle - s.theta
                val alpha = (1f - (ahead - TAU * 0.5f) / (TAU * 0.22f)).coerceIn(0.15f, 1f)
                val tr = s.radius(th.lane)
                if (th.gem) {
                    val pulse = 1f + 0.2f * sin(s.t * 8f + th.angle * 3f)
                    drawCircle(Palette.Glow.copy(alpha = alpha), r * 0.022f * pulse, c + Offset(cos(th.angle), sin(th.angle)) * tr)
                } else {
                    drawArc(
                        Palette.Soft.copy(alpha = alpha), (th.angle - th.half).deg(), (2f * th.half).deg(), false,
                        c - Offset(tr, tr), Size(tr * 2f, tr * 2f), style = Stroke(thick, cap = StrokeCap.Round),
                    )
                }
            }

            // player + speed trail
            val pr = s.laneR.value
            if (!s.dead) {
                val trail = (0.25f + s.omega * 0.12f)
                drawArc(
                    Palette.Glow.copy(alpha = 0.45f), (s.theta - trail).deg(), trail.deg(), false,
                    c - Offset(pr, pr), Size(pr * 2f, pr * 2f), style = Stroke(r * 0.04f, cap = StrokeCap.Round),
                )
                drawCircle(Palette.Core, r * 0.04f, c + Offset(cos(s.theta), sin(s.theta)) * pr)
            }
        }

        BumpText(
            text = "${s.score.intValue}", key = s.score.intValue / 10, color = Palette.Core, size = 22.sp,
            modifier = Modifier.align(Alignment.Center), bump = 1.2f,
        )
        if (s.over.intValue != 0) ResultCard("CRASHED", "score ${s.score.intValue} · best ${stats.bestOrbit.intValue}")
        else BumpText(
            text = "tap to switch lanes", key = 0, color = Palette.Soft.copy(alpha = 0.5f), size = 9.sp,
            modifier = Modifier.align(Alignment.Center).offset(y = 22.dp),
        )
    }
}

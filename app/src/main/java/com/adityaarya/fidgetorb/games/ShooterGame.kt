package com.adityaarya.fidgetorb.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.BumpText
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

private const val E_DRONE = 0
private const val E_DIVER = 1
private const val E_GUNNER = 2
private const val E_BOSS = 3

private class Enemy(val type: Int, var x: Float, var y: Float, var hp: Int) {
    val maxHp = hp
    var t = Random.nextFloat() * 6f
    var baseX = x
    var vx = 0f
    var vy = 0f
    var fireT = 1f + Random.nextFloat()
    var hitFlash = 0f
    var stopY = 0f
}

private class Bullet(var x: Float, var y: Float, var vx: Float, var vy: Float, val enemy: Boolean)
private class PowerUp(var x: Float, var y: Float, val kind: Int) // 0 weapon, 1 shield, 2 life
private class Star(var x: Float, var y: Float, val layer: Int)

private class ShooterState {
    var r = 0f
    var sx = 0f
    var sy = 0f
    var lean = 0f
    var weapon = 1
    var shield = 0f
    var invuln = 0f
    var fireT = 0f
    var wave = 0
    var toSpawn = 0
    var spawnT = 0f
    var waveBanner = 0f
    var time = 0f
    var phase = 0       // 0 ready, 1 playing, 2 over
    var phaseT = 0f
    var boss: Enemy? = null
    val enemies = ArrayList<Enemy>()
    val bullets = ArrayList<Bullet>()
    val powerUps = ArrayList<PowerUp>()
    val stars = ArrayList<Star>()
    val score = mutableIntStateOf(0)
    val lives = mutableIntStateOf(3)
    val waveShown = mutableIntStateOf(0)
    val screen = mutableIntStateOf(0)

    fun isBossWave() = wave % 5 == 0

    fun reset() {
        enemies.clear(); bullets.clear(); powerUps.clear()
        sx = 0f; sy = r * 0.55f
        weapon = 1; shield = 0f; invuln = 0f
        wave = 0; toSpawn = 0; boss = null
        time = 0f
        score.intValue = 0
        lives.intValue = 3
        phase = 1; phaseT = 0f
        screen.intValue = 1
        nextWave()
    }

    fun nextWave() {
        wave++
        waveShown.intValue = wave
        waveBanner = 1.6f
        spawnT = 1.4f
        toSpawn = if (isBossWave()) 0 else 5 + wave * 2
        if (isBossWave()) {
            val b = Enemy(E_BOSS, 0f, -r * 1.35f, 40 + wave * 8)
            b.stopY = -r * 0.45f
            b.fireT = 2f
            boss = b
            enemies.add(b)
        }
    }
}

/** Space Shooter: drag to fly, auto-fire, survive waves, beat a boss every fifth wave. */
@Composable
fun ShooterGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val s = remember { ShooterState() }

    fun clampShip() {
        val lim = s.r * 0.78f
        val d = hypot(s.sx, s.sy)
        if (d > lim) { s.sx *= lim / d; s.sy *= lim / d }
    }

    fun gameOver() {
        s.phase = 2; s.phaseT = 0f
        s.screen.intValue = 2
        h.thud(1f)
        sfx.play(Snd.Thud, 1f, rate = 0.7f)
        fx.shake(10f)
        fx.burst(Offset(s.sx, s.sy), 50, s.r * 1.8f, life = 0.9f, color = Palette.Core)
        if (s.score.intValue > stats.bestShooter.intValue) stats.bestShooter.intValue = s.score.intValue
        if (s.wave > stats.bestWave.intValue) stats.bestWave.intValue = s.wave
    }

    fun hurt() {
        if (s.invuln > 0f || s.phase != 1) return
        if (s.shield > 0f) {
            s.shield = 0f
            s.invuln = 0.8f
            h.click(0.9f)
            sfx.play(Snd.Knock, 0.9f)
            fx.ripple(Offset(s.sx, s.sy), 0.3f, 1f)
            return
        }
        s.lives.intValue--
        s.weapon = (s.weapon - 1).coerceAtLeast(1)
        s.invuln = 1.6f
        h.thud(0.9f)
        sfx.play(Snd.Thud, 0.9f)
        fx.shake(7f)
        fx.burst(Offset(s.sx, s.sy), 24, s.r * 1.3f, life = 0.5f)
        if (s.lives.intValue <= 0) gameOver()
    }

    fun kill(e: Enemy) {
        val pts = when (e.type) { E_DRONE -> 10; E_DIVER -> 20; E_GUNNER -> 30; else -> 500 }
        s.score.intValue += pts * (1 + s.wave / 4)
        val big = e.type == E_BOSS
        fx.burst(Offset(e.x, e.y), if (big) 70 else 16, s.r * if (big) 2f else 1.1f, life = if (big) 1f else 0.45f, color = if (big) Palette.Core else Palette.Hot)
        fx.ripple(Offset(e.x, e.y), if (big) 0.7f else 0.18f, if (big) 1f else 0.6f)
        if (big) {
            fx.shake(9f); h.thud(1f)
            sfx.play(Snd.Thud, 1f, rate = 0.6f)
            sfx.play(Snd.Chime, 0.9f)
            s.boss = null
            s.powerUps.add(PowerUp(e.x, e.y, 0))
            s.powerUps.add(PowerUp(e.x + s.r * 0.15f, e.y, 2))
        } else {
            h.tick(0.45f, 35L)
            sfx.play(Snd.Pop2, 0.6f, rate = 0.8f + Random.nextFloat() * 0.3f, minGapMs = 30L)
            val roll = Random.nextFloat()
            if (roll < 0.12f) s.powerUps.add(PowerUp(e.x, e.y, if (Random.nextFloat() < 0.55f) 0 else 1))
            else if (roll < 0.14f) s.powerUps.add(PowerUp(e.x, e.y, 2))
        }
    }

    OnBezel { dir ->
        if (s.phase == 1) {
            s.sx += dir * s.r * 0.09f
            clampShip()
            h.tick(0.2f)
        }
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        val r = s.r
        s.phaseT += dt
        // starfield always drifts
        val warp = if (s.waveBanner > 1.2f) 3f else 1f
        for (st in s.stars) {
            st.y += r * (0.06f + st.layer * 0.12f) * warp * dt
            if (st.y > r) { st.y -= r * 2f; st.x = (Random.nextFloat() * 2f - 1f) * r }
        }
        if (s.phase != 1) return@rememberFrameLoop true

        s.time += dt
        s.invuln = (s.invuln - dt).coerceAtLeast(0f)
        s.waveBanner = (s.waveBanner - dt).coerceAtLeast(0f)
        s.lean *= (1f - 8f * dt).coerceAtLeast(0f)

        // auto-fire
        s.fireT -= dt
        if (s.fireT <= 0f) {
            s.fireT = 0.16f
            val bv = -r * 2.4f
            val nose = s.sy - r * 0.08f
            when (s.weapon) {
                1 -> s.bullets.add(Bullet(s.sx, nose, 0f, bv, false))
                2 -> { s.bullets.add(Bullet(s.sx - r * 0.035f, nose, 0f, bv, false)); s.bullets.add(Bullet(s.sx + r * 0.035f, nose, 0f, bv, false)) }
                else -> {
                    s.bullets.add(Bullet(s.sx, nose, 0f, bv, false))
                    s.bullets.add(Bullet(s.sx - r * 0.03f, nose, -r * 0.45f, bv, false))
                    s.bullets.add(Bullet(s.sx + r * 0.03f, nose, r * 0.45f, bv, false))
                }
            }
            sfx.play(Snd.Tick, 0.18f, rate = 1.8f, minGapMs = 60L)
        }

        // spawn
        if (s.toSpawn > 0) {
            s.spawnT -= dt
            if (s.spawnT <= 0f) {
                s.spawnT = (0.75f - s.wave * 0.03f).coerceAtLeast(0.3f)
                s.toSpawn--
                val roll = Random.nextFloat()
                val type = when {
                    s.wave >= 3 && roll < 0.2f + s.wave * 0.01f -> E_GUNNER
                    s.wave >= 2 && roll < 0.5f -> E_DIVER
                    else -> E_DRONE
                }
                val x = (Random.nextFloat() * 2f - 1f) * r * 0.55f
                val e = Enemy(type, x, -r * 1.1f, when (type) { E_DRONE -> 1; E_DIVER -> 2; else -> 3 })
                e.stopY = -r * (0.25f + Random.nextFloat() * 0.3f)
                s.enemies.add(e)
            }
        } else if (s.enemies.isEmpty() && s.boss == null) {
            s.score.intValue += 50 * s.wave
            h.click(0.6f)
            sfx.play(Snd.Chime, 0.6f, rate = 1.2f)
            s.nextWave()
        }

        // enemies
        val diff = 1f + s.wave * 0.06f
        for (e in s.enemies) {
            e.t += dt
            e.hitFlash = (e.hitFlash - dt * 6f).coerceAtLeast(0f)
            when (e.type) {
                E_DRONE -> {
                    e.y += r * 0.28f * diff * dt
                    e.x = e.baseX + sin(e.t * 2.2f) * r * 0.22f
                }
                E_DIVER -> {
                    val dx = s.sx - e.x; val dy = s.sy - e.y
                    val d = hypot(dx, dy).coerceAtLeast(1f)
                    val sp = r * 0.5f * diff
                    e.vx += (dx / d * sp - e.vx) * 1.6f * dt
                    e.vy += (dy / d * sp - e.vy) * 1.6f * dt
                    if (e.y > s.sy) e.vy = e.vy.coerceAtLeast(r * 0.3f)  // once past, keep falling
                    e.x += e.vx * dt; e.y += e.vy * dt
                }
                E_GUNNER -> {
                    if (e.y < e.stopY) e.y += r * 0.35f * dt
                    else {
                        e.x = e.baseX + sin(e.t * 0.9f) * r * 0.3f
                        e.fireT -= dt
                        if (e.fireT <= 0f) {
                            e.fireT = (1.7f - s.wave * 0.04f).coerceAtLeast(0.8f)
                            val a = atan2(s.sy - e.y, s.sx - e.x)
                            val v = r * 0.7f
                            s.bullets.add(Bullet(e.x, e.y, cos(a) * v, sin(a) * v, true))
                            sfx.play(Snd.Blip, 0.35f, rate = 0.8f, minGapMs = 40L)
                        }
                        if (e.t > 14f) e.y += r * 0.3f * dt  // leaves eventually
                    }
                }
                E_BOSS -> {
                    if (e.y < e.stopY) e.y += r * 0.3f * dt
                    else {
                        e.x = sin(e.t * 0.6f) * r * 0.35f
                        e.fireT -= dt
                        if (e.fireT <= 0f) {
                            val enraged = e.hp < e.maxHp / 2
                            e.fireT = if (enraged) 0.9f else 1.3f
                            val v = r * 0.55f
                            if ((e.t * 10f).toInt() % 2 == 0) {
                                val n = if (enraged) 9 else 7
                                for (k in 0 until n) {
                                    val a = Math.PI.toFloat() / 2f + (k - (n - 1) / 2f) * 0.22f
                                    s.bullets.add(Bullet(e.x, e.y + r * 0.1f, cos(a) * v, sin(a) * v, true))
                                }
                            } else {
                                val a = atan2(s.sy - e.y, s.sx - e.x)
                                for (k in -1..1) s.bullets.add(Bullet(e.x, e.y + r * 0.1f, cos(a + k * 0.12f) * v * 1.3f, sin(a + k * 0.12f) * v * 1.3f, true))
                            }
                            sfx.play(Snd.Knock, 0.5f, rate = 0.7f)
                        }
                    }
                }
            }
            // ramming the ship
            val er = enemyRadius(e, r)
            if (e.type != E_BOSS && hypot(e.x - s.sx, e.y - s.sy) < er + r * 0.06f) {
                e.hp = 0
                kill(e)
                hurt()
            }
        }

        // bullets
        for (b in s.bullets) {
            b.x += b.vx * dt; b.y += b.vy * dt
            if (b.enemy) {
                if (hypot(b.x - s.sx, b.y - s.sy) < r * 0.05f) { b.y = r * 9f; hurt() }
            } else {
                for (e in s.enemies) {
                    if (e.hp <= 0) continue
                    val er = enemyRadius(e, r)
                    if (hypot(b.x - e.x, b.y - e.y) < er) {
                        b.y = -r * 9f
                        e.hp--
                        e.hitFlash = 1f
                        if (e.hp <= 0) kill(e)
                        else if (e.type == E_BOSS) { h.tick(0.2f, 50L); sfx.play(Snd.Tick, 0.3f, rate = 0.7f, minGapMs = 50L) }
                        break
                    }
                }
            }
        }
        if (s.phase != 1) return@rememberFrameLoop true
        s.enemies.removeAll { it.hp <= 0 || it.y > r * 1.2f || it.x < -r * 1.4f || it.x > r * 1.4f }
        s.bullets.removeAll { it.y < -r * 1.1f || it.y > r * 1.1f || it.x < -r * 1.1f || it.x > r * 1.1f }

        // power-ups
        for (p in s.powerUps) {
            p.y += r * 0.25f * dt
            if (hypot(p.x - s.sx, p.y - s.sy) < r * 0.1f) {
                p.y = r * 9f
                when (p.kind) {
                    0 -> s.weapon = (s.weapon + 1).coerceAtMost(3)
                    1 -> s.shield = 1f
                    else -> s.lives.intValue = (s.lives.intValue + 1).coerceAtMost(5)
                }
                s.score.intValue += 25
                h.click(0.7f)
                sfx.play(Snd.Chime, 0.7f, rate = 1.3f)
                fx.ripple(Offset(s.sx, s.sy), 0.25f, 0.8f)
            }
        }
        s.powerUps.removeAll { it.y > r * 1.1f }
        true
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    var last = Offset.Zero
                    trackTouches(
                        onDown = { p, _ ->
                            last = p
                            when (s.phase) {
                                0 -> { s.reset(); h.click(0.7f); sfx.play(Snd.UiOpen, 0.7f) }
                                2 -> if (s.phaseT > 0.8f) { s.reset(); h.click(0.7f) }
                            }
                        },
                        onMove = { p, _ ->
                            if (s.phase == 1) {
                                val d = p - last
                                s.sx += d.x * 1.3f
                                s.sy += d.y * 1.3f
                                s.lean = (s.lean + d.x * 0.02f).coerceIn(-0.5f, 0.5f)
                                clampShip()
                            }
                            last = p
                        },
                        onUp = { _, _ -> },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.sy = r * 0.55f
                repeat(60) { s.stars.add(Star((Random.nextFloat() * 2f - 1f) * r, (Random.nextFloat() * 2f - 1f) * r, it % 3)) }
            }
            val c = center
            drawRect(Color(0xFF09080D), Offset.Zero, size)
            val warp = if (s.waveBanner > 1.2f) 3f else 1f
            for (st in s.stars) {
                val a = 0.25f + st.layer * 0.25f
                val p = c + Offset(st.x, st.y)
                if (warp > 1f) drawLine(Palette.Core.copy(alpha = a), p, p + Offset(0f, r * 0.05f * (st.layer + 1)), 1.5f)
                else drawCircle(Palette.Core.copy(alpha = a), 0.8f + st.layer * 0.6f, p)
            }

            // power-ups
            for (p in s.powerUps) {
                val pc = c + Offset(p.x, p.y)
                val pulse = 1f + 0.12f * sin(s.time * 8f)
                drawCircle(Palette.Glow, r * 0.055f * pulse, pc, style = Stroke(2.5f))
                when (p.kind) {
                    0 -> { // three little bars = more guns
                        for (k in -1..1) drawLine(Palette.Core, pc + Offset(k * r * 0.018f, r * 0.02f), pc + Offset(k * r * 0.018f, -r * 0.022f), 3f, StrokeCap.Round)
                    }
                    1 -> drawCircle(Palette.Core, r * 0.026f, pc, style = Stroke(2.5f))
                    else -> drawHeart(pc, r * 0.03f, Palette.Core)
                }
            }

            // enemies
            for (e in s.enemies) {
                val ec = c + Offset(e.x, e.y)
                val er = enemyRadius(e, r)
                val col = if (e.hitFlash > 0.5f) Palette.Hot else when (e.type) { E_DRONE -> Palette.Soft; E_DIVER -> Palette.Glow; E_GUNNER -> Color(0xFF8C889E); else -> Palette.Glow }
                when (e.type) {
                    E_DRONE -> {
                        drawCircle(col, er * 0.6f, ec)
                        drawLine(col, ec - Offset(er, 0f), ec + Offset(er, 0f), 3f, StrokeCap.Round)
                        drawCircle(Color(0xFF09080D), er * 0.22f, ec)
                    }
                    E_DIVER -> {
                        val a = atan2(e.vy, e.vx)
                        val path = Path().apply {
                            moveTo(ec.x + cos(a) * er, ec.y + sin(a) * er)
                            lineTo(ec.x + cos(a + 2.5f) * er, ec.y + sin(a + 2.5f) * er)
                            lineTo(ec.x - cos(a) * er * 0.3f, ec.y - sin(a) * er * 0.3f)
                            lineTo(ec.x + cos(a - 2.5f) * er, ec.y + sin(a - 2.5f) * er)
                            close()
                        }
                        drawPath(path, col)
                    }
                    E_GUNNER -> {
                        val path = Path().apply {
                            for (k in 0 until 6) {
                                val a = k * TAU / 6f + Math.PI.toFloat() / 6f
                                val px = ec.x + cos(a) * er; val py = ec.y + sin(a) * er
                                if (k == 0) moveTo(px, py) else lineTo(px, py)
                            }
                            close()
                        }
                        drawPath(path, col)
                        drawLine(Color(0xFF09080D), ec, ec + Offset(0f, er * 0.9f), er * 0.28f, StrokeCap.Round)
                        drawCircle(Color(0xFF09080D), er * 0.3f, ec)
                    }
                    else -> drawBoss(ec, er, col, e, s.time)
                }
                if (e.type != E_BOSS && e.maxHp > 1 && e.hp < e.maxHp) {
                    drawLine(Palette.Dim, ec + Offset(-er, -er * 1.3f), ec + Offset(er, -er * 1.3f), 2f)
                    drawLine(Palette.Core, ec + Offset(-er, -er * 1.3f), ec + Offset(-er + 2f * er * e.hp / e.maxHp, -er * 1.3f), 2f)
                }
            }

            // bullets
            for (b in s.bullets) {
                val bp = c + Offset(b.x, b.y)
                if (b.enemy) {
                    drawCircle(Palette.Glow, r * 0.022f, bp)
                    drawCircle(Color(0xFF09080D), r * 0.009f, bp)
                } else {
                    drawLine(Palette.Core, bp, bp + Offset(b.vx * 0.02f, r * 0.05f), 3.5f, StrokeCap.Round)
                }
            }

            // ship
            if (s.phase == 1 || s.phase == 0) {
                val blink = s.invuln > 0f && (s.invuln * 12f).toInt() % 2 == 0
                if (!blink) drawShip(c + Offset(s.sx, s.sy), r * 0.07f, s.lean, s.time)
                if (s.shield > 0f) drawCircle(Palette.Glow.copy(alpha = 0.6f + 0.2f * sin(s.time * 6f)), r * 0.1f, c + Offset(s.sx, s.sy), style = Stroke(2.5f))
            }

            // boss hp arc on the rim
            val boss = s.boss
            if (boss != null && s.phase == 1) {
                val gr = r * 0.94f
                drawArc(Palette.Dim, 210f, 120f, false, c - Offset(gr, gr), Size(gr * 2f, gr * 2f), style = Stroke(6f, cap = StrokeCap.Round))
                drawArc(Palette.Core, 210f, 120f * boss.hp / boss.maxHp, false, c - Offset(gr, gr), Size(gr * 2f, gr * 2f), style = Stroke(6f, cap = StrokeCap.Round))
            }
        }

        // HUD
        val scr = s.screen.intValue
        if (scr == 0) {
            BumpText("SPACE", key = 0, color = Palette.Core, size = 20.sp, modifier = Modifier.align(Alignment.Center).offset(y = (-34).dp))
            BasicText(
                "drag to fly · auto-fire\nboss every 5th wave\n\ntap to launch",
                modifier = Modifier.align(Alignment.Center).offset(y = 22.dp),
                style = TextStyle(color = Palette.Soft, fontSize = 10.sp, textAlign = TextAlign.Center),
            )
            BasicText(
                "best ${stats.bestShooter.intValue} · wave ${stats.bestWave.intValue}",
                modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-26).dp),
                style = TextStyle(color = Palette.Soft.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center),
            )
        } else {
            BumpText(
                text = "${s.score.intValue}", key = s.score.intValue, color = Palette.Core, size = 15.sp,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = 36.dp), bump = 1.12f,
            )
            BasicText(
                "♥".repeat(s.lives.intValue.coerceAtLeast(0)) + "  W${s.waveShown.intValue}",
                modifier = Modifier.align(Alignment.TopCenter).offset(y = 56.dp),
                style = TextStyle(color = Palette.Glow, fontSize = 10.sp, textAlign = TextAlign.Center),
            )
            if (scr == 1 && s.waveBanner > 0f) {
                BumpText(
                    text = if (s.isBossWave()) "BOSS" else "WAVE ${s.waveShown.intValue}", key = s.waveShown.intValue,
                    color = Palette.Core, size = 20.sp, modifier = Modifier.align(Alignment.Center), bump = 1.6f,
                )
            }
            if (scr == 2) ResultCard("GAME OVER", "${s.score.intValue} · wave ${s.waveShown.intValue} · best ${stats.bestShooter.intValue}")
        }
    }
}

private fun enemyRadius(e: Enemy, r: Float) = when (e.type) {
    E_DRONE -> r * 0.055f
    E_DIVER -> r * 0.06f
    E_GUNNER -> r * 0.07f
    else -> r * 0.2f
}

private fun DrawScope.drawShip(c: Offset, s: Float, lean: Float, time: Float) {
    val squash = 1f - kotlin.math.abs(lean) * 0.4f
    // engine flame
    val fl = s * (0.7f + 0.25f * sin(time * 40f))
    drawLine(Palette.Glow, c + Offset(0f, s * 0.7f), c + Offset(0f, s * 0.7f + fl), s * 0.35f, StrokeCap.Round)
    val path = Path().apply {
        moveTo(c.x, c.y - s * 1.2f)
        lineTo(c.x + s * squash, c.y + s * 0.8f)
        lineTo(c.x, c.y + s * 0.45f)
        lineTo(c.x - s * squash, c.y + s * 0.8f)
        close()
    }
    drawPath(path, Palette.Core)
    drawCircle(Color(0xFF2E2C38), s * 0.22f, c + Offset(0f, -s * 0.15f))
}

private fun DrawScope.drawBoss(c: Offset, er: Float, col: Color, e: Enemy, time: Float) {
    drawCircle(col, er * 0.75f, c)
    drawCircle(Color(0xFF09080D), er * 0.45f, c)
    val eye = c + Offset(sin(time * 1.5f) * er * 0.12f, er * 0.08f)
    drawCircle(Palette.Hot, er * 0.18f, eye)
    for (k in 0 until 8) {
        val a = k * TAU / 8f + time * 0.6f
        val p1 = c + Offset(cos(a) * er * 0.8f, sin(a) * er * 0.8f)
        val p2 = c + Offset(cos(a) * er * 1.05f, sin(a) * er * 1.05f)
        drawLine(col, p1, p2, er * 0.12f, StrokeCap.Round)
    }
    if (e.hp < e.maxHp / 2) drawCircle(Palette.Hot.copy(alpha = 0.3f + 0.2f * sin(time * 10f)), er * 1.1f, c, style = Stroke(2f))
}

private fun DrawScope.drawHeart(c: Offset, s: Float, col: Color) {
    val path = Path().apply {
        moveTo(c.x, c.y + s * 0.9f)
        cubicTo(c.x - s * 1.6f, c.y - s * 0.1f, c.x - s * 0.6f, c.y - s * 1.2f, c.x, c.y - s * 0.4f)
        cubicTo(c.x + s * 0.6f, c.y - s * 1.2f, c.x + s * 1.6f, c.y - s * 0.1f, c.x, c.y + s * 0.9f)
        close()
    }
    drawPath(path, col)
}


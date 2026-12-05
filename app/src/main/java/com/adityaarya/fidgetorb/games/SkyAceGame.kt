package com.adityaarya.fidgetorb.games

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.KeepScreenOn
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val DEG = 0.017453292f
private const val GUN_RATE = 0.075f
private const val LOCK_TIME = 0.45f
private const val ROLL_TIME = 0.55f
private val ACE_SHADOW = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1.5f), 4f)
private val ACE_GOLD = Color(0xFFFFD166)
private val ACE_RED = Color(0xFFFF4D4D)
private val ACE_CYAN = Color(0xFF4FC3F7)
private val SPLASH = arrayOf("SPLASH ONE!", "KILL!", "TARGET DOWN!")
private val SUN_DIR = arrayOf(
    floatArrayOf(0.35f, 0.78f, -0.52f),
    floatArrayOf(-0.55f, 0.5f, -0.67f),
    floatArrayOf(0.2f, 0.9f, -0.39f),
)

private class AceState {
    var r = 0f
    var cxs = 0f
    var cys = 0f
    // you
    var px = 0f
    var py = 3.4f
    var pz = 0f
    var tx = 0f
    var ty = 3.4f
    var vx = 0f
    var vy = 0f
    var bank = 0f
    var pitch = 0f
    var rollT = 0f
    var rollDir = 1f
    var rollCd = 0f
    var spin = 0f
    var armor = 100f
    var hurtT = 0f
    var invuln = 0f
    var missiles = 8
    var regen = 0f
    var gunT = 0f
    var gunSide = 1f
    var hot = false
    var muzzle = 0f
    var deadT = 0f
    // camera
    var camX = 0f
    var camY = 4f
    var roll = 0f
    var horizon = 0f
    var shake = 0f
    var jx = 0f
    var jy = 0f
    // flow
    var phase = 0            // 0 hangar, 1 intro, 2 waves, 3 boss, 4 mission complete, 5 shot down
    var phaseT = 0f
    var time = 0f
    var timeScale = 1f
    var mission = 0
    var waveIdx = 0
    var waveT = 0f
    var waveGap = 0f
    var score = 0
    var kills = 0
    var combo = 0
    var comboT = 0f
    var whiteout = 0f
    var lightT = 4f
    var boltT = 0f
    var boltX = 0f
    var boltSeed = 0
    var flash = 0f
    var alarmT = 0f
    var touching = false
    var touchT = 0f
    var tiltX = 0f
    var tiltY = 0f
    var zeroX = 0f
    var zeroY = 0f
    var jet = 0
    var cloudT = 0f
    var islandT = 0f
    var wakeT = 0f
    var newBest = false
    var resultTitle = ""
    var resultLine = ""
    var won = false
    var boss: AceBoss? = null
    val enemies = ArrayList<AceEnemy>()
    val shots = ArrayList<AceShot>()
    val rockets = ArrayList<AceMissile>()
    val puffs = ArrayList<AcePuff>()
    val booms = ArrayList<AceBoom>()
    val clouds = ArrayList<AceCloud>()
    val islands = ArrayList<AceIsland>()
    val pickups = ArrayList<AcePickup>()
    val R = AceRender()
    val cache = AceCache()
    val dKind = IntArray(420)
    val dIdx = IntArray(420)
    val dDz = FloatArray(420)
    var dN = 0
    // HUD state
    val screen = mutableIntStateOf(0)        // 0 hangar, 1 flight, 2 result
    val pick = mutableIntStateOf(0)
    val scoreShown = mutableIntStateOf(0)
    val popup = mutableStateOf("")
    val popupKey = mutableIntStateOf(0)
    val popupKind = mutableIntStateOf(0)
    var popupT = 0f
    val banner = mutableStateOf("")
    val bannerKey = mutableIntStateOf(0)
    var bannerT = 0f
    val warn = mutableIntStateOf(0)
}

private fun AceState.coreOpen(b: AceBoss): Boolean {
    for (p in b.parts) if (p.kind != 2 && !p.dead) return false
    return true
}

private fun AceState.bossHp(): Float {
    val b = boss ?: return 0f
    var hp = 0
    var mx = 0
    for (p in b.parts) {
        hp += max(0, p.hp)
        mx += p.maxHp
    }
    return if (mx == 0) 0f else hp.toFloat() / mx
}

/**
 * Sky Ace: chase-cam jet combat. Drag (or tilt) to fly, guns fire on their own at whatever is in
 * your sight, tap to launch lock-on missiles, turn the bezel to barrel-roll out of trouble.
 * Three missions, each ending in a boss.
 */
@Composable
fun SkyAceGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val context = LocalContext.current
    val s = remember { AceState().also { it.pick.intValue = (stats.aceUnlocked.intValue - 1).coerceIn(0, ACE_MISSIONS - 1) } }

    KeepScreenOn()

    DisposableEffect(Unit) {
        s.jet = sfx.startLoop(Snd.Jet)
        onDispose { sfx.stop(s.jet) }
    }

    val steer = stats.aceSteer.intValue
    DisposableEffect(steer) {
        if (steer != 1) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                s.tiltX = s.tiltX * 0.8f + (-e.values[0]) * 0.2f
                s.tiltY = s.tiltY * 0.8f + e.values[1] * 0.2f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }

    fun popup(text: String, kind: Int) {
        s.popup.value = text
        s.popupKind.intValue = kind
        s.popupKey.intValue++
        s.popupT = 1.3f
    }

    fun banner(text: String) {
        s.banner.value = text
        s.bannerKey.intValue++
        s.bannerT = 2.6f
    }

    fun puff(x: Float, y: Float, z: Float, size: Float, grow: Float, life: Float, c: Color, vy: Float = 0f) {
        if (s.puffs.size >= 150) return
        s.puffs.add(AcePuff(x, y, z, size, grow, life, life, c, vy))
    }

    /** Where a world point lands on screen (offset from the centre), camera roll included. For fx bursts. */
    fun screenOf(x: Float, y: Float, z: Float): Offset? {
        val R = s.R
        if (!R.project(x, y, z)) return null
        val dx = R.ox + s.jx - s.cxs
        val dy = R.oy + s.jy + s.horizon - s.cys
        val a = s.roll * DEG
        val c = cos(a)
        val sn = sin(a)
        return Offset(dx * c - dy * sn, dx * sn + dy * c)
    }

    fun boom(x: Float, y: Float, z: Float, size: Float, loud: Float) {
        s.booms.add(AceBoom(x, y, z, size))
        for (k in 0 until 6) {
            puff(
                x + (Random.nextFloat() - 0.5f) * size, y + (Random.nextFloat() - 0.3f) * size, z + (Random.nextFloat() - 0.5f) * size,
                size * 0.45f, size * 0.9f, 1.4f, Color(0xFF3A3A3E), 0.8f,
            )
        }
        screenOf(x, y, z)?.let { fx.burst(it, (10 + size * 6).toInt().coerceAtMost(40), s.r * (0.8f + size * 0.25f), life = 0.6f, color = Color(0xFFFFC46B)) }
        val near = (1f - (z - s.pz) / 80f).coerceIn(0.15f, 1f)
        sfx.play(Snd.Boom, ((0.45f + 0.5f * near) * loud).coerceAtMost(1f), rate = 0.9f + Random.nextFloat() * 0.25f, minGapMs = 40L)
        if (near > 0.5f) h.thud((0.5f * near * loud).coerceAtMost(1f))
        s.shake = max(s.shake, 3f * near * size * loud)
    }

    fun xBounds(): Float = if (ACE_THEMES[s.mission].kind == 1) 4.3f else ACE_XMAX
    fun xCentre(z: Float): Float = if (ACE_THEMES[s.mission].kind == 1) aceCanyonC(z) else 0f

    fun spawnCloud(z: Float) {
        val th = ACE_THEMES[if (s.phase == 0) s.pick.intValue else s.mission]
        val rr = Random.nextFloat()
        val y = when (th.kind) {
            1 -> 13f + Random.nextFloat() * 6f
            2 -> if (rr < 0.55f) -0.6f + Random.nextFloat() * 1.6f else 2.5f + Random.nextFloat() * 7f
            else -> if (rr < 0.25f) 1.5f + Random.nextFloat() * 4f else 7f + Random.nextFloat() * 9f
        }
        val x = (Random.nextFloat() * 2f - 1f) * (if (th.kind == 2) 22f else 30f)
        val size = if (th.kind == 2 && y < 1.5f) 4f + Random.nextFloat() * 3f else 2.5f + Random.nextFloat() * 4f
        s.clouds.add(AceCloud(x, y, z, size, Random.nextInt(1000)))
    }

    fun clearWorld() {
        s.enemies.clear()
        s.shots.clear()
        s.rockets.clear()
        s.puffs.clear()
        s.booms.clear()
        s.clouds.clear()
        s.islands.clear()
        s.pickups.clear()
        s.boss = null
    }

    fun startMission(m: Int) {
        s.mission = m
        clearWorld()
        s.pz = 0f
        s.px = 0f
        s.py = 2.2f
        s.tx = 0f
        s.ty = 3.4f
        s.vx = 0f
        s.vy = 0f
        s.bank = 0f
        s.pitch = 0f
        s.armor = 100f
        s.missiles = 8
        s.regen = 0f
        s.rollT = 0f
        s.rollCd = 0f
        s.invuln = 0f
        s.hurtT = 0f
        s.deadT = 0f
        s.score = 0
        s.kills = 0
        s.combo = 0
        s.comboT = 0f
        s.scoreShown.intValue = 0
        s.waveIdx = 0
        s.waveT = 0f
        s.waveGap = 2.6f
        s.timeScale = 1f
        s.newBest = false
        s.won = false
        s.warn.intValue = 0
        s.zeroX = s.tiltX
        s.zeroY = s.tiltY
        s.phase = 1
        s.phaseT = 0f
        s.screen.intValue = 1
        for (i in 0 until 12) spawnCloud(s.pz + 8f + i * 9f)
        banner("MISSION ${m + 1}\n${ACE_THEMES[m].name}")
        sfx.play(Snd.Missile, 0.7f, rate = 0.7f)
        h.click(0.8f)
    }

    fun toHangar() {
        clearWorld()
        s.phase = 0
        s.phaseT = 0f
        s.timeScale = 1f
        s.px = 0f
        s.py = 3.4f
        s.tx = 0f
        s.ty = 3.4f
        s.warn.intValue = 0
        s.popup.value = ""
        s.banner.value = ""
        s.screen.intValue = 0
        for (i in 0 until 12) spawnCloud(s.pz + 8f + i * 9f)
        h.click(0.5f)
        sfx.play(Snd.UiTick, 0.6f)
    }

    fun enemy(type: Int, x: Float, y: Float, z: Float, approach: Float, hp: Int): AceEnemy {
        val e = AceEnemy(type, x, y, z, hp)
        e.vz = ACE_SPEED - approach
        e.wave = s.waveIdx
        e.fireT = 1.2f + Random.nextFloat() * 1.4f
        e.ph = Random.nextFloat() * TAU
        s.enemies.add(e)
        return e
    }

    fun spawnWave(type: Int) {
        val z0 = s.pz + 92f
        val m = s.mission
        val c = xCentre(z0)
        when (type) {
            0 -> {
                val bx = c + (s.px - c) * 0.5f
                for (k in 0 until 5) {
                    val side = if (k == 0) 0f else if (k % 2 == 1) -1f else 1f
                    val row = (k + 1) / 2
                    val e = enemy(0, bx + side * row * 1.7f, 3.6f + row * 0.35f, z0 + row * 2.5f, 13f, 3 + m)
                    e.ampX = 0.6f
                    e.ampY = 0.3f
                    e.freq = 0.9f
                    e.ph = 0f
                }
            }
            1 -> for (k in 0 until 3) {
                val e = enemy(0, c + (k - 1) * 3f, 3.0f + k * 0.3f, z0 + k * 1.5f, 13f, 3 + m)
                e.ampX = 1.0f
                e.ampY = 0.5f
                e.freq = 1.1f
            }
            2 -> {
                val bx = c + (Random.nextFloat() - 0.5f) * 3f
                for (k in 0 until 4) {
                    val e = enemy(0, bx, 3.5f, z0 + k * 5f, 12f, 3 + m)
                    e.ampX = 2.6f
                    e.ampY = 0.8f
                    e.freq = 1.1f
                    e.ph = k * 0.7f
                }
            }
            3 -> for (k in 0 until 2) {
                val e = enemy(0, s.px + (if (k == 0) -2.3f else 2.3f), (s.py + (if (k == 0) 0.5f else -0.5f)).coerceIn(2f, 5.5f), z0 - 15f + k * 6f, 44f, 3 + m)
                e.headOn = true
                e.fireT = 0.6f + k * 0.3f
            }
            4 -> for (k in 0 until 2) {
                val e = enemy(1, c + (if (k == 0) -2.6f else 2.6f), 4f, z0 + k * 3f, 11f, 5 + m)
                e.ampX = 1.4f
                e.ampY = 0.6f
                e.freq = 1.6f
            }
            5 -> {
                val b = enemy(3, c, 4.8f, z0 + 6f, 7f, 22 + m * 4)
                b.ampX = 0.8f
                b.ampY = 0.3f
                b.freq = 0.5f
                for (k in 0 until 2) {
                    val e = enemy(0, c + (if (k == 0) -3.2f else 3.2f), 3.8f, z0, 12f, 3 + m)
                    e.ampX = 0.7f
                    e.ampY = 0.4f
                    e.freq = 1.2f
                }
            }
            6 -> for (k in 0 until 4) {
                val e = enemy(2, c - 3.3f + k * 2.2f, 2.4f + rHash(k + s.waveIdx * 7) * 1.8f, z0 + k * 2f, 6f, 4 + m)
                e.ampX = 0.5f
                e.ampY = 0.35f
                e.freq = 1.4f
            }
            else -> for (k in 0 until 3) {
                val e = enemy(1, c + (k - 1) * 2.8f, 3.4f + (k % 2) * 1.2f, z0 + k * 4f, 11f, 5 + m)
                e.ampX = 1.6f
                e.ampY = 0.7f
                e.freq = 1.5f
            }
        }
    }

    fun spawnBoss() {
        val b = AceBoss(s.mission)
        when (s.mission) {
            0 -> {
                b.parts.add(AceBossPart(0f, 2.9f, -14f, 1.3f, 14, 1))
                b.parts.add(AceBossPart(0f, 2.9f, -7f, 1.3f, 14, 0))
                b.parts.add(AceBossPart(0f, 3.1f, 15f, 1.3f, 14, 0))
                b.parts.add(AceBossPart(0f, 6.6f, 6f, 1.8f, 30, 2))
            }
            1 -> {
                for (lx in floatArrayOf(-4.4f, -2.2f, 2.2f, 4.4f)) b.parts.add(AceBossPart(lx, -0.45f, -0.8f, 0.9f, 10, 0))
                b.parts.add(AceBossPart(0f, 0.6f, 2.2f, 1.2f, 34, 2))
            }
            else -> {
                b.parts.add(AceBossPart(-4.2f, -0.8f, -3.5f, 1.1f, 14, 0))
                b.parts.add(AceBossPart(4.2f, -0.8f, -3.5f, 1.1f, 14, 0))
                b.parts.add(AceBossPart(0f, -4.2f, 1.6f, 1.3f, 16, 1))
                b.parts.add(AceBossPart(0f, 0f, 2f, 3.0f, 40, 2))
            }
        }
        b.z = s.pz + 110f
        b.x = xCentre(b.z)
        b.y = if (s.mission == 1) 6.6f else if (s.mission == 2) 9f else 0f
        s.boss = b
        s.phase = 3
        s.phaseT = 0f
        banner("WARNING\n${ACE_THEMES[s.mission].boss}")
        sfx.play(Snd.Alarm, 0.8f)
        h.thud(0.7f)
    }

    fun hurt(amount: Float) {
        if (s.invuln > 0f || s.rollT > 0f || s.phase >= 4 || s.phase == 0) return
        s.armor -= amount
        s.hurtT = 1f
        s.invuln = 0.35f
        sfx.play(Snd.Hurt, 0.9f)
        h.thud(0.9f)
        s.shake = max(s.shake, 9f)
        if (s.armor <= 0f) {
            s.armor = 0f
            s.phase = 5
            s.phaseT = 0f
            s.warn.intValue = 0
            popup("YOU'RE HIT!", 2)
            sfx.play(Snd.Boom, 1f, rate = 0.8f)
        }
    }

    fun finishResult(won: Boolean) {
        s.won = won
        if (won) {
            val bonus = (s.armor * 20f).toInt()
            s.score += bonus
            s.scoreShown.intValue = s.score
            if (s.mission + 2 > stats.aceUnlocked.intValue) stats.aceUnlocked.intValue = min(ACE_MISSIONS, s.mission + 2)
            s.resultTitle = if (s.mission == ACE_MISSIONS - 1) "ACE! ALL CLEAR" else "MISSION COMPLETE"
            s.resultLine = "${s.score} pts · ${s.kills} kills · armor +$bonus"
        } else {
            s.resultTitle = "SHOT DOWN"
            s.resultLine = "${s.score} pts · ${s.kills} kills"
        }
        if (s.score > stats.aceBest.intValue) {
            stats.aceBest.intValue = s.score
            s.newBest = true
        }
        s.screen.intValue = 2
    }

    fun aimedShot(x: Float, y: Float, z: Float, speed: Float, spread: Float) {
        val tx = s.px + s.vx * 0.3f + spread * 6f
        val ty = s.py + s.vy * 0.3f
        var dx = tx - x
        var dy = ty - y
        var dz = s.pz - z
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        dx /= len
        dy /= len
        dz /= len
        if (s.shots.size < 90) s.shots.add(AceShot(x, y, z, dx * speed, dy * speed, ACE_SPEED + dz * speed, true, 3.2f))
    }

    fun flakShell(x: Float, y: Float, z: Float) {
        val tx = s.px + (Random.nextFloat() - 0.5f) * 2.4f
        val ty = s.py + (Random.nextFloat() - 0.5f) * 1.6f
        var dx = tx - x
        var dy = ty - y
        var dz = s.pz - z
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        val sp = 30f
        dx /= len
        dy /= len
        dz /= len
        val sh = AceShot(x, y, z, dx * sp, dy * sp, ACE_SPEED + dz * sp, true, 4f)
        sh.fuse = len / sp
        if (s.shots.size < 90) s.shots.add(sh)
        sfx.play(Snd.Flak, 0.35f, rate = 1.3f, minGapMs = 80L)
    }

    fun enemyMissile(x: Float, y: Float, z: Float) {
        s.rockets.add(AceMissile(x, y, z, 0f, 0f, ACE_SPEED - 30f, true))
        sfx.play(Snd.Missile, 0.55f, rate = 0.85f)
        popup("MISSILE INBOUND", 2)
    }

    fun enemyFire(e: AceEnemy) {
        val m = s.mission
        val dzp = e.z - s.pz
        when (e.type) {
            1 -> {
                if (!e.shotMissile && dzp > 24f && dzp < 60f) {
                    enemyMissile(e.x, e.y, e.z - 1f)
                    e.shotMissile = true
                    e.fireT = 1.6f
                } else {
                    aimedShot(e.x, e.y - 0.1f, e.z - 0.8f, 36f + m * 3f, 0f)
                    e.fireT = 1.5f + Random.nextFloat() * 0.6f
                }
            }
            2 -> {
                aimedShot(e.x - 0.5f, e.y, e.z - 0.5f, 30f + m * 3f, -0.04f)
                aimedShot(e.x + 0.5f, e.y, e.z - 0.5f, 30f + m * 3f, 0.04f)
                e.fireT = 2.2f - m * 0.2f + Random.nextFloat() * 0.6f
            }
            3 -> {
                for (k in -1..1) aimedShot(e.x + k * 1.2f, e.y - 0.3f, e.z - 1f, 32f + m * 3f, k * 0.05f)
                e.fireT = 1.5f + Random.nextFloat() * 0.5f
            }
            else -> {
                aimedShot(e.x, e.y - 0.1f, e.z - 0.8f, 34f + m * 3f, 0f)
                e.fireT = (2.2f - m * 0.25f) * (0.75f + Random.nextFloat() * 0.5f)
            }
        }
    }

    fun kill(e: AceEnemy) {
        e.dying = 0.01f
        e.breakDir = if (Random.nextBoolean()) 1f else -1f
        e.locked = false
        e.lockT = 0f
        val base = when (e.type) { 3 -> 500; 1 -> 200; 2 -> 150; else -> 100 }
        s.combo = if (s.comboT > 0f) s.combo + 1 else 1
        s.comboT = 2.5f
        val mult = min(s.combo, 5)
        s.score += base * mult
        s.kills++
        boom(e.x, e.y, e.z, if (e.type == 3) 2.6f else 1.4f, 1f)
        popup(
            when {
                mult > 1 -> "x$mult CHAIN!"
                e.type == 3 -> "BOMBER DOWN!"
                else -> SPLASH[Random.nextInt(SPLASH.size)]
            },
            1,
        )
        val roll = Random.nextFloat()
        when {
            e.type == 3 -> s.pickups.add(AcePickup(e.x, e.y, e.z, 0))
            e.type == 1 && roll < 0.6f -> s.pickups.add(AcePickup(e.x, e.y, e.z, 1))
            roll < 0.08f -> s.pickups.add(AcePickup(e.x, e.y, e.z, 0))
            roll < 0.18f -> s.pickups.add(AcePickup(e.x, e.y, e.z, 1))
        }
        h.click(0.7f)
    }

    fun hitPart(b: AceBoss, p: AceBossPart, dmg: Int) {
        if (p.dead || b.dying > 0f) return
        if (p.kind == 2 && !s.coreOpen(b)) {
            p.flash = 0.4f
            return
        }
        p.hp -= dmg
        p.flash = 1f
        if (p.hp > 0) return
        p.dead = true
        p.locked = false
        boom(p.wx, p.wy, p.wz, if (p.kind == 2) 4f else 2.2f, 1f)
        if (p.kind == 2) {
            b.dying = 0.01f
            s.score += 3000
            s.timeScale = 0.35f
            popup("${ACE_THEMES[s.mission].boss} DESTROYED!", 1)
            s.warn.intValue = 0
        } else {
            s.score += 400
            if (Random.nextFloat() < 0.5f) s.pickups.add(AcePickup(p.wx, p.wy, p.wz, 0))
            if (s.coreOpen(b)) popup("CORE EXPOSED!", 1) else popup("TARGET DESTROYED", 1)
        }
        h.thud(0.7f)
    }

    fun fireMissiles() {
        if (s.missiles <= 0) {
            popup("NO MISSILES", 2)
            sfx.play(Snd.BeepLo, 0.4f)
            return
        }
        var fired = 0
        var side = if (s.gunSide > 0f) 1f else -1f
        fun launch(te: AceEnemy?, tp: AceBossPart?) {
            val m = AceMissile(s.px + side * 0.55f, s.py - 0.2f, s.pz + 0.3f, side * 3f, -1.5f, ACE_SPEED + 10f, false)
            m.te = te
            m.tp = tp
            s.rockets.add(m)
            side = -side
            fired++
            s.missiles--
        }
        for (e in s.enemies) {
            if (s.missiles <= 0) break
            if (e.locked && e.dying <= 0f && !e.dead) {
                launch(e, null)
                e.locked = false
                e.lockT = 0f
            }
        }
        val b = s.boss
        if (b != null) {
            for (p in b.parts) {
                if (s.missiles <= 0) break
                if (p.locked && !p.dead) {
                    launch(null, p)
                    p.locked = false
                    p.lockT = 0f
                }
            }
        }
        if (fired == 0) launch(null, null)
        sfx.play(Snd.Missile, 0.85f)
        h.thud(0.45f)
    }

    fun updatePlayer(dt: Float) {
        val th = ACE_THEMES[s.mission]
        val c = xCentre(s.pz)
        val xb = xBounds()
        if (stats.aceSteer.intValue == 1 && s.phase in 1..3) {
            var ax = (s.tiltX - s.zeroX) / 3.2f
            var ay = (s.tiltY - s.zeroY) / 3.2f
            if (abs(ax) < 0.05f) ax = 0f
            if (abs(ay) < 0.05f) ay = 0f
            s.tx = c + ax.coerceIn(-1f, 1f) * xb
            s.ty = 3.7f + ay.coerceIn(-1f, 1f) * 2.4f
        }
        s.tx = s.tx.coerceIn(c - xb, c + xb)
        s.ty = s.ty.coerceIn(ACE_YMIN, ACE_YMAX)
        s.vx += ((s.tx - s.px) * 5.5f - s.vx) * min(1f, dt * 8f)
        s.vy += ((s.ty - s.py) * 5.5f - s.vy) * min(1f, dt * 8f)
        s.px += s.vx * dt
        s.py += s.vy * dt
        s.bank += ((s.vx * 9f).coerceIn(-60f, 60f) - s.bank) * min(1f, dt * 6f)
        s.pitch += ((s.vy * 5f).coerceIn(-22f, 22f) - s.pitch) * min(1f, dt * 6f)
        if (s.rollCd > 0f) s.rollCd -= dt
        if (s.rollT > 0f) {
            s.rollT -= dt
            s.spin = (1f - (s.rollT / ROLL_TIME).coerceIn(0f, 1f)) * 360f * s.rollDir
        } else {
            s.spin = 0f
        }
        if (s.invuln > 0f) s.invuln -= dt
        if (s.hurtT > 0f) s.hurtT -= dt * 1.6f
        if (th.kind == 1 && abs(s.px - c) > 5.4f) hurt(10f)
        // missile regen
        if (s.missiles < 8) {
            s.regen += dt
            if (s.regen > 2.5f) {
                s.regen = 0f
                s.missiles++
            }
        }
        // wingtip vapour and damage smoke
        if (s.armor < 40f && Random.nextFloat() < dt * 12f) puff(s.px, s.py + 0.1f, s.pz - 0.8f, 0.25f, 1.2f, 0.9f, Color(0xFF3A3A3E), 0.5f)
    }

    /** Your cannon: fires only when something sits in the sight, with a little aim assist. */
    fun updateGuns(dt: Float) {
        val R = s.R
        s.hot = false
        if (s.phase != 2 && s.phase != 3) return
        if (!R.project(s.px, s.py, s.pz + 40f)) return
        val rx = R.ox
        val ry = R.oy
        var best = Float.MAX_VALUE
        var tx = 0f
        var ty = 0f
        var tz = 0f
        var tvz = ACE_SPEED
        for (e in s.enemies) {
            if (e.dying > 0f || e.dead) continue
            if (!R.project(e.x, e.y, e.z)) continue
            if (R.odz < 6f || R.odz > 75f) continue
            val d = hypot(R.ox - rx, R.oy - ry)
            if (d < s.r * 0.3f && d < best) {
                best = d
                tx = e.x
                ty = e.y
                tz = e.z
                tvz = e.vz
            }
        }
        val b = s.boss
        if (b != null && b.dying <= 0f && b.intro <= 0f) {
            val open = s.coreOpen(b)
            for (p in b.parts) {
                if (p.dead || (p.kind == 2 && !open)) continue
                if (!R.project(p.wx, p.wy, p.wz)) continue
                val d = hypot(R.ox - rx, R.oy - ry)
                if (d < s.r * 0.34f && d < best) {
                    best = d
                    tx = p.wx
                    ty = p.wy
                    tz = p.wz
                    tvz = ACE_SPEED
                }
            }
        }
        if (best == Float.MAX_VALUE) return
        s.hot = true
        s.gunT -= dt
        if (s.gunT > 0f) return
        s.gunT = GUN_RATE
        s.gunSide = -s.gunSide
        val gx = s.px + s.gunSide * 0.42f
        val gy = s.py - 0.05f
        val gz = s.pz + 0.6f
        val sp = 95f
        val tt = (tz - gz) / sp
        var dx = tx - gx
        var dy = ty - gy
        var dz = (tz + (tvz - ACE_SPEED) * tt) - gz
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        dx /= len
        dy /= len
        dz /= len
        if (s.shots.size < 90) s.shots.add(AceShot(gx, gy, gz, dx * sp, dy * sp, ACE_SPEED + dz * sp, false, 0.75f))
        s.muzzle = 0.06f
        sfx.play(Snd.Gun, 0.3f, rate = 0.95f + Random.nextFloat() * 0.1f, minGapMs = 55L)
        h.tick(0.12f, 90L)
    }

    /** Hold a target inside the sight to lock it (up to four). */
    fun updateLocks(dt: Float) {
        val R = s.R
        if (s.phase != 2 && s.phase != 3) return
        if (!R.project(s.px, s.py, s.pz + 40f)) return
        val rx = R.ox
        val ry = R.oy
        var locks = 0
        for (e in s.enemies) if (e.locked) locks++
        val b = s.boss
        if (b != null) for (p in b.parts) if (p.locked) locks++
        for (e in s.enemies) {
            if (e.dying > 0f || e.dead) {
                e.locked = false
                continue
            }
            val inCone = R.project(e.x, e.y, e.z) && R.odz in 8f..85f && hypot(R.ox - rx, R.oy - ry) < s.r * 0.34f
            if (inCone) {
                e.lockLost = 0f
                if (!e.locked) {
                    e.lockT += dt
                    if (e.lockT >= LOCK_TIME && locks < 4) {
                        e.locked = true
                        locks++
                        sfx.play(Snd.Locked, 0.55f)
                        h.tick(0.4f)
                    } else {
                        sfx.play(Snd.Lock, 0.25f, minGapMs = 140L)
                    }
                }
            } else {
                e.lockLost += dt
                if (e.lockLost > 0.35f) {
                    e.locked = false
                    e.lockT = 0f
                } else if (!e.locked) {
                    e.lockT = max(0f, e.lockT - dt)
                }
            }
        }
        if (b != null && b.dying <= 0f && b.intro <= 0f) {
            val open = s.coreOpen(b)
            for (p in b.parts) {
                if (p.dead || (p.kind == 2 && !open)) {
                    p.locked = false
                    continue
                }
                val inCone = R.project(p.wx, p.wy, p.wz) && hypot(R.ox - rx, R.oy - ry) < s.r * 0.38f
                if (inCone) {
                    p.lockLost = 0f
                    if (!p.locked) {
                        p.lockT += dt
                        if (p.lockT >= LOCK_TIME && locks < 4) {
                            p.locked = true
                            locks++
                            sfx.play(Snd.Locked, 0.55f)
                            h.tick(0.4f)
                        } else {
                            sfx.play(Snd.Lock, 0.25f, minGapMs = 140L)
                        }
                    }
                } else {
                    p.lockLost += dt
                    if (p.lockLost > 0.35f) {
                        p.locked = false
                        p.lockT = 0f
                    }
                }
            }
        }
    }

    fun updateEnemies(dt: Float) {
        val th = ACE_THEMES[s.mission]
        for (e in s.enemies) {
            if (e.dead) continue
            e.t += dt
            e.flash = max(0f, e.flash - dt * 5f)
            if (e.dying > 0f) {
                e.dying += dt
                e.y -= (2f + e.dying * 6f) * dt
                e.x += e.breakDir * 3f * dt
                e.roll += e.breakDir * 6f * dt
                e.z += (ACE_SPEED - 6f) * dt
                e.smokeT -= dt
                if (e.smokeT <= 0f) {
                    e.smokeT = 0.04f
                    puff(e.x, e.y, e.z, 0.35f, 1.4f, 1.1f, Color(0xFF2E2E33), 0.4f)
                    puff(e.x, e.y, e.z, 0.22f, 0.6f, 0.25f, Color(0xFFFF8A2E))
                }
                if (e.y < 0.2f || e.dying > 2.2f) {
                    e.dead = true
                    boom(e.x, max(e.y, 0.3f), e.z, 1.2f, 0.6f)
                    if (th.kind == 0 && e.y < 0.5f) {
                        for (k in 0 until 5) puff(e.x + (Random.nextFloat() - 0.5f) * 1.2f, 0.3f, e.z, 0.5f, 1.6f, 1.2f, Color(0xFFE8F4FF), 2.5f)
                    }
                }
                continue
            }
            val dzp = e.z - s.pz
            when (e.type) {
                2 -> if (dzp < 13f) {
                    e.stayT += dt
                    e.vz = if (e.stayT > 7f) ACE_SPEED + 8f else ACE_SPEED + 0.5f
                    if (e.stayT > 7f) e.baseY += 3f * dt
                }
                3 -> if (dzp < 17f && e.stayT < 13f) {
                    e.vz = ACE_SPEED
                    e.stayT += dt
                } else if (e.stayT >= 13f) {
                    e.vz = ACE_SPEED + 6f
                    e.baseY += 2.5f * dt
                }
            }
            e.z += e.vz * dt
            if (!e.headOn) {
                e.baseX += (s.px - e.baseX) * 0.12f * dt
                e.baseY += (s.py - e.baseY) * 0.08f * dt
            }
            if (e.type <= 1 && !e.headOn && dzp < 9f && !e.breaking) {
                e.breaking = true
                e.breakDir = if (e.x >= s.px) 1f else -1f
            }
            if (e.breaking) {
                e.breakT += dt
                e.baseX += e.breakDir * (5f + e.breakT * 14f) * dt
                e.baseY += 2.5f * dt
            }
            e.x = e.baseX + e.ampX * sin(e.freq * e.t + e.ph)
            e.y = (e.baseY + e.ampY * sin(e.freq * 1.3f * e.t + e.ph * 1.7f)).coerceIn(0.8f, 12f)
            if (th.kind == 1 && !e.breaking) {
                val c = aceCanyonC(e.z)
                e.x = e.x.coerceIn(c - 5.5f, c + 5.5f)
            }
            val lateral = e.ampX * e.freq * cos(e.freq * e.t + e.ph) + (if (e.breaking) e.breakDir * 8f else 0f)
            e.roll += ((-lateral * 0.18f).coerceIn(-1.2f, 1.2f) - e.roll) * min(1f, dt * 4f)
            e.fireT -= dt
            if (e.fireT <= 0f && dzp > 10f && dzp < 62f && s.phase in 2..3) enemyFire(e)
            if (e.hp < e.maxHp / 2) {
                e.smokeT -= dt
                if (e.smokeT <= 0f) {
                    e.smokeT = 0.07f
                    puff(e.x, e.y, e.z - 0.6f, 0.3f, 1f, 0.8f, Color(0xFF55555C), 0.3f)
                }
            }
            // ramming
            if (abs(dzp) < 1.2f && hypot(e.x - s.px, e.y - s.py) < (if (e.type == 3) 2.2f else 1.1f) && s.phase in 2..3) {
                if (s.rollT <= 0f) hurt(30f)
                kill(e)
                continue
            }
            if (!e.passed && dzp < 0f) {
                e.passed = true
                if (abs(e.x - s.px) < 3.5f && abs(e.y - s.py) < 2.5f) {
                    sfx.play(Snd.Whoosh, 0.7f, rate = 0.8f)
                    h.tick(0.35f)
                }
            }
            if (dzp < -ACE_PDZ - 2f || abs(e.x - s.px) > 34f || e.y > 13f) e.dead = true
        }
        s.enemies.removeAll { it.dead }
    }

    fun updateBoss(dt: Float) {
        val b = s.boss ?: return
        b.t += dt
        val targetDz = when (b.type) { 0 -> 36f; 1 -> 19f; else -> 27f }
        val desired = s.pz + targetDz + sin(b.t * 0.4f) * 2f
        if (b.intro > 0f) {
            b.intro -= dt
            b.z += (desired - b.z) * min(1f, dt * 1.1f)
        } else {
            b.z = desired
        }
        when (b.type) {
            0 -> {
                b.x = 2.4f * sin(b.t * 0.33f)
                b.y = -b.sink
                s.wakeT -= dt
                if (s.wakeT <= 0f) {
                    s.wakeT = 0.08f
                    puff(b.x + (Random.nextFloat() - 0.5f) * 3.5f, 0.15f, b.z - 20.5f, 0.8f, 2.2f, 1.6f, Color(0xFFEAF6FF))
                }
            }
            1 -> {
                b.x = aceCanyonC(b.z) + 2.2f * sin(b.t * 0.5f)
                b.y = 6.6f + 0.7f * sin(b.t * 0.8f) - b.sink
            }
            else -> {
                b.x = 2f * sin(b.t * 0.28f)
                b.y = 9f + 0.5f * sin(b.t * 0.5f) - b.sink
            }
        }
        val open = s.coreOpen(b)
        for (p in b.parts) {
            p.wx = b.x + p.lx
            p.wy = b.y + p.ly
            p.wz = b.z + p.lz
            p.flash = max(0f, p.flash - dt * 5f)
            if (p.dead) {
                p.smokeT -= dt
                if (p.smokeT <= 0f) {
                    p.smokeT = 0.08f
                    puff(p.wx, p.wy + 0.4f, p.wz, 0.5f, 1.8f, 1.4f, Color(0xFF2E2E33), 1.2f)
                    puff(p.wx, p.wy + 0.2f, p.wz, 0.3f, 0.6f, 0.3f, Color(0xFFFF8A2E), 0.8f)
                }
                continue
            }
            if (b.dying > 0f || b.intro > 0f || s.phase != 3) continue
            if (p.kind == 2 && !open) continue
            p.fireT -= dt
            if (p.fireT <= 0f) {
                when (p.kind) {
                    0 -> {
                        for (k in -1..1) aimedShot(p.wx, p.wy, p.wz - 1f, 34f + s.mission * 3f, k * 0.06f)
                        p.fireT = 1.5f + Random.nextFloat() * 0.7f
                    }
                    1 -> {
                        flakShell(p.wx, p.wy, p.wz - 1f)
                        p.fireT = 1.7f + Random.nextFloat() * 0.6f
                    }
                    else -> {
                        enemyMissile(p.wx - 1.2f, p.wy, p.wz - 1f)
                        enemyMissile(p.wx + 1.2f, p.wy, p.wz - 1f)
                        p.fireT = 4.8f
                    }
                }
            }
        }
        if (b.dying > 0f) {
            b.dying += dt
            if (b.type != 1) b.sink += dt * 1.1f
            if ((b.dying * 8f).toInt() != ((b.dying - dt) * 8f).toInt()) {
                val ox = (Random.nextFloat() - 0.5f) * (if (b.type == 0) 5f else 9f)
                val oz = (Random.nextFloat() - 0.5f) * (if (b.type == 0) 30f else 8f)
                boom(b.x + ox, b.y + 2f + Random.nextFloat() * 2f, b.z + oz, 1.8f + Random.nextFloat() * 1.5f, 0.7f)
            }
            if (b.dying > 3.2f && s.phase == 3) {
                boom(b.x, b.y + 2f, b.z, 6f, 1f)
                s.phase = 4
                s.phaseT = 0f
                s.timeScale = 1f
                s.boss = null
                sfx.play(Snd.Fanfare, 0.9f)
                banner(if (s.mission == ACE_MISSIONS - 1) "ACE!\nALL CLEAR" else "MISSION\nCOMPLETE")
            }
        }
    }

    fun updateProjectiles(dt: Float) {
        val b = s.boss
        for (sh in s.shots) {
            if (sh.dead) continue
            sh.px = sh.x
            sh.py = sh.y
            sh.pz = sh.z
            sh.x += sh.vx * dt
            sh.y += sh.vy * dt
            sh.z += sh.vz * dt
            sh.life -= dt
            if (sh.life <= 0f) {
                sh.dead = true
                continue
            }
            if (sh.enemy) {
                if (sh.fuse >= 0f) {
                    sh.fuse -= dt
                    if (sh.fuse <= 0f) {
                        sh.dead = true
                        s.booms.add(AceBoom(sh.x, sh.y, sh.z, 0.8f))
                        for (k in 0 until 3) puff(sh.x + (Random.nextFloat() - 0.5f), sh.y + (Random.nextFloat() - 0.5f), sh.z, 0.6f, 1.6f, 1.3f, Color(0xFF1E1E22))
                        sfx.play(Snd.Flak, 0.6f, minGapMs = 60L)
                        if (hypot(sh.x - s.px, sh.y - s.py) < 2.4f && abs(sh.z - s.pz) < 2.4f) hurt(9f)
                    }
                    continue
                }
                if (abs(sh.z - s.pz) < 0.8f && hypot(sh.x - s.px, sh.y - s.py) < 0.65f) {
                    sh.dead = true
                    hurt(7f)
                }
                if (sh.z < s.pz - ACE_PDZ) sh.dead = true
                continue
            }
            // your rounds: swept test against everything in front
            for (e in s.enemies) {
                if (e.dying > 0f || e.dead) continue
                val rad = when (e.type) { 3 -> 2.3f; 2 -> 1.0f; else -> 0.9f }
                if (!sweptHit(sh, e.x, e.y, e.z, rad)) continue
                sh.dead = true
                e.hp--
                e.flash = 1f
                sfx.play(Snd.Hit, 0.35f, minGapMs = 60L)
                puff(e.x, e.y, e.z - 0.4f, 0.18f, 0.8f, 0.25f, Color(0xFFFFC46B))
                if (e.hp <= 0) kill(e)
                break
            }
            if (sh.dead || b == null || b.dying > 0f) continue
            for (p in b.parts) {
                if (p.dead) continue
                if (!sweptHit(sh, p.wx, p.wy, p.wz, p.radius)) continue
                sh.dead = true
                sfx.play(Snd.Hit, 0.35f, minGapMs = 60L)
                puff(p.wx, p.wy, p.wz - 0.6f, 0.25f, 0.9f, 0.25f, Color(0xFFFFC46B))
                hitPart(b, p, 1)
                break
            }
        }
        s.shots.removeAll { it.dead }

        var incoming = false
        for (m in s.rockets) {
            if (m.dead) continue
            m.life -= dt
            if (m.enemy) {
                if (!m.lost) {
                    incoming = true
                    val rvz = m.vz - ACE_SPEED
                    val dz = s.pz - m.z
                    val tImpact = (dz / rvz).coerceAtLeast(0.25f)
                    val acc = 10f + s.mission * 2f
                    val wantX = (s.px - m.x) / tImpact
                    val wantY = (s.py - m.y) / tImpact
                    m.vx += (wantX - m.vx).coerceIn(-acc * dt, acc * dt)
                    m.vy += (wantY - m.vy).coerceIn(-acc * dt, acc * dt)
                    if (s.rollT > 0f && -dz < 12f) {
                        m.lost = true
                        popup("EVADED!", 1)
                    }
                }
                m.x += m.vx * dt
                m.y += m.vy * dt
                m.z += m.vz * dt
                if (!m.lost && abs(m.z - s.pz) < 0.9f && hypot(m.x - s.px, m.y - s.py) < 0.85f) {
                    m.dead = true
                    boom(m.x, m.y, m.z, 1.2f, 0.8f)
                    hurt(22f)
                }
                if (m.z < s.pz - ACE_PDZ - 1f || m.life <= 0f) m.dead = true
            } else {
                var gx = 0f
                var gy = 0f
                var gz = 0f
                var has = false
                val te = m.te
                val tp = m.tp
                if (te != null && te.dying <= 0f && !te.dead) {
                    gx = te.x
                    gy = te.y
                    gz = te.z
                    has = true
                } else if (tp != null && !tp.dead) {
                    gx = tp.wx
                    gy = tp.wy
                    gz = tp.wz
                    has = true
                }
                val sp = (sqrt(m.vx * m.vx + m.vy * m.vy + m.vz * m.vz) + 70f * dt).coerceAtMost(105f)
                if (has) {
                    var dx = gx - m.x
                    var dy = gy - m.y
                    var dz = gz - m.z
                    val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
                    dx /= len
                    dy /= len
                    dz /= len
                    m.vx += (dx * sp - m.vx) * min(1f, 5f * dt)
                    m.vy += (dy * sp - m.vy) * min(1f, 5f * dt)
                    m.vz += (dz * sp + ACE_SPEED * 0.2f - m.vz) * min(1f, 5f * dt)
                    if (len < 1.3f) {
                        m.dead = true
                        if (te != null) {
                            te.hp -= 8
                            te.flash = 1f
                            if (te.hp <= 0) kill(te) else boom(m.x, m.y, m.z, 1f, 0.6f)
                        } else if (tp != null && b != null) {
                            hitPart(b, tp, 6)
                            boom(m.x, m.y, m.z, 1.3f, 0.7f)
                        }
                    }
                } else {
                    m.vz += (sp + ACE_SPEED - m.vz) * min(1f, 3f * dt)
                    m.vx -= m.vx * min(1f, 3f * dt)
                    m.vy -= m.vy * min(1f, 3f * dt)
                }
                m.x += m.vx * dt
                m.y += m.vy * dt
                m.z += m.vz * dt
                if (m.life <= 0f || m.z > s.pz + ACE_VIEW + 20f) m.dead = true
            }
            m.smokeT -= dt
            if (m.smokeT <= 0f && !m.dead) {
                m.smokeT = 0.025f
                puff(m.x, m.y, m.z, 0.16f, 0.9f, 0.8f, if (m.enemy) Color(0xFFD6D2CC) else Color.White)
            }
        }
        s.rockets.removeAll { it.dead }
        val w = if (incoming) 1 else 0
        if (w != s.warn.intValue) s.warn.intValue = w
        if (incoming) {
            s.alarmT -= dt
            if (s.alarmT <= 0f) {
                s.alarmT = 0.55f
                sfx.play(Snd.Alarm, 0.5f)
                h.tick(0.3f)
            }
        } else {
            s.alarmT = 0f
        }
    }

    fun updateWorld(dt: Float) {
        val th = ACE_THEMES[if (s.phase == 0) s.pick.intValue else s.mission]
        val camZ = s.pz - ACE_PDZ
        // clouds and islands stream past
        s.cloudT -= dt
        if (s.cloudT <= 0f) {
            s.cloudT = if (th.kind == 2) 0.28f else 0.55f
            spawnCloud(s.pz + 100f + Random.nextFloat() * 20f)
        }
        for (c in s.clouds) {
            if (c.z < s.pz && c.z > s.pz - 1.5f && abs(c.x - s.px) < c.size * 0.8f && abs(c.y - s.py) < c.size * 0.5f) {
                s.whiteout = max(s.whiteout, if (th.kind == 2) 0.45f else 0.7f)
            }
        }
        s.clouds.removeAll { it.z < camZ - 2f }
        if (th.kind == 0) {
            s.islandT -= dt
            if (s.islandT <= 0f) {
                s.islandT = 1.3f + Random.nextFloat() * 1.5f
                val side = if (Random.nextBoolean()) 1f else -1f
                s.islands.add(AceIsland(side * (14f + Random.nextFloat() * 30f), s.pz + 115f, 5f + Random.nextFloat() * 8f, Random.nextInt(999)))
            }
        } else {
            s.islands.clear()
        }
        s.islands.removeAll { it.z < camZ }
        for (p in s.puffs) {
            p.life -= dt
            p.size += p.grow * dt
            p.y += p.vy * dt
        }
        s.puffs.removeAll { it.life <= 0f || it.z < camZ }
        for (bm in s.booms) bm.t += dt
        s.booms.removeAll { it.t > 0.8f }
        for (p in s.pickups) {
            p.z += (ACE_SPEED - 6f) * dt
            p.x += (s.px - p.x) * 0.6f * dt
            p.y += (s.py - p.y) * 0.6f * dt
            if (s.phase in 2..3 && abs(p.z - s.pz) < 1.2f && hypot(p.x - s.px, p.y - s.py) < 1.6f) {
                p.dead = true
                if (p.kind == 0) {
                    s.armor = min(100f, s.armor + 30f)
                    popup("ARMOR +30", 1)
                } else {
                    s.missiles = 8
                    popup("MISSILES FULL", 1)
                }
                sfx.play(Snd.Chime, 0.8f, rate = 1.3f)
                h.click(0.6f)
            }
            if (p.z < camZ) p.dead = true
        }
        s.pickups.removeAll { it.dead }
        if (s.whiteout > 0f) s.whiteout -= dt * 1.8f
        // storm lightning
        if (th.kind == 2) {
            s.lightT -= dt
            if (s.lightT <= 0f) {
                s.lightT = 3f + Random.nextFloat() * 4f
                s.flash = 1f
                s.boltT = 0.2f
                s.boltX = (0.15f + Random.nextFloat() * 0.7f)
                s.boltSeed++
                sfx.play(Snd.Thunder, 0.8f, rate = 0.85f + Random.nextFloat() * 0.3f)
                h.thud(0.3f)
            }
        }
        if (s.flash > 0f) s.flash = max(0f, s.flash - dt * 3f)
        if (s.boltT > 0f) s.boltT -= dt
    }

    fun step(dt: Float) {
        s.phaseT += dt
        when (s.phase) {
            0 -> {
                s.pz += 12f * dt
                s.px = sin(s.time * 0.5f) * 0.3f
                s.py = 3.4f + sin(s.time * 0.8f) * 0.15f
                updateWorld(dt)
                return
            }
            1 -> {
                s.ty = 3.4f
                if (s.phaseT > 2.2f) {
                    s.phase = 2
                    s.phaseT = 0f
                    popup(if (stats.aceSteer.intValue == 1) "TILT TO FLY · TAP = MISSILES" else "DRAG TO FLY · TAP = MISSILES", 0)
                }
            }
            2 -> {
                s.waveT += dt
                val waves = ACE_WAVES[s.mission]
                var alive = 0
                for (e in s.enemies) if (e.dying <= 0f && e.wave == s.waveIdx - 1) alive++
                if (s.waveGap > 0f) {
                    s.waveGap -= dt
                    if (s.waveGap <= 0f) {
                        if (s.waveIdx < waves.size) {
                            spawnWave(waves[s.waveIdx])
                            s.waveIdx++
                            s.waveT = 0f
                            if (s.waveIdx == 2) popup("BEZEL = BARREL ROLL", 0)
                        } else {
                            spawnBoss()
                        }
                    }
                } else if (alive == 0 || s.waveT > 14f) {
                    s.waveGap = if (s.waveIdx >= waves.size) 2.5f else 1.0f
                }
            }
            4 -> {
                s.ty = 4.2f
                if (s.phaseT > 2.6f && s.screen.intValue != 2) finishResult(true)
            }
            5 -> {
                s.deadT += dt
                s.ty = 0f
                s.tx += s.rollDir * 2f * dt
                s.spin += 400f * dt
                if (Random.nextFloat() < dt * 30f) puff(s.px, s.py, s.pz - 0.5f, 0.35f, 1.6f, 1.2f, Color(0xFF2A2A2E), 0.6f)
                if (s.py < 0.6f && s.deadT < 10f) {
                    boom(s.px, 0.8f, s.pz, 3f, 1f)
                    s.deadT = 10f
                }
                if (s.deadT > 11.2f && s.screen.intValue != 2) finishResult(false)
            }
        }
        s.pz += ACE_SPEED * dt
        if (s.phase != 5) updatePlayer(dt) else {
            s.vy += (-6f - s.vy) * min(1f, dt * 2f)
            s.vx += ((s.tx - s.px) * 2f - s.vx) * min(1f, dt * 3f)
            s.px += s.vx * dt
            s.py += s.vy * dt
            s.bank += (70f - s.bank) * min(1f, dt * 2f)
        }
        updateGuns(dt)
        updateLocks(dt)
        updateEnemies(dt)
        updateBoss(dt)
        updateProjectiles(dt)
        updateWorld(dt)
        if (s.comboT > 0f) s.comboT -= dt
        if (s.score != s.scoreShown.intValue) s.scoreShown.intValue = s.score
        if (s.muzzle > 0f) s.muzzle -= dt
    }

    OnBezel { dir ->
        when (s.phase) {
            0 -> {
                s.pick.intValue = (s.pick.intValue + dir).mod(ACE_MISSIONS)
                h.tick(0.45f)
                sfx.play(Snd.UiTick, 0.7f)
            }
            1, 2, 3 -> {
                if (s.rollCd <= 0f) {
                    s.rollT = ROLL_TIME
                    s.rollDir = dir.toFloat()
                    s.rollCd = 1.1f
                    s.tx += dir * 2.2f
                    sfx.play(Snd.Whoosh, 0.8f, rate = 1.15f)
                    h.click(0.6f)
                } else {
                    s.tx += dir * 0.5f
                    h.tick(0.15f, 60L)
                }
            }
            else -> {
                if (s.screen.intValue == 2) toHangar()
            }
        }
    }

    val frame = rememberFrameLoop { dtRaw ->
        if (s.r == 0f) return@rememberFrameLoop true
        s.time += dtRaw
        if (s.timeScale < 1f) s.timeScale = min(1f, s.timeScale + dtRaw * 0.45f)
        val dt = dtRaw * s.timeScale
        step(dt)
        // camera follows, rolls with your bank, tips the horizon when you climb
        s.camX = s.px * 0.72f
        s.camY = s.py * 0.7f + 1.75f
        val rollSpinCam = if (s.phase == 5) s.spin * 0.15f else 0f
        s.roll = -s.bank * 0.42f + rollSpinCam
        s.horizon = s.pitch * s.r * 0.006f
        s.shake *= (1f - min(1f, dtRaw * 7f))
        s.jx = (Random.nextFloat() - 0.5f) * s.shake
        s.jy = (Random.nextFloat() - 0.5f) * s.shake
        val vol = when (s.phase) { 0 -> 0.14f; 5 -> 0.25f; else -> 0.34f }
        sfx.setLoop(s.jet, vol, 0.85f + abs(s.vx) * 0.015f + (if (s.rollT > 0f) 0.15f else 0f))
        if (s.popupT > 0f) {
            s.popupT -= dtRaw
            if (s.popupT <= 0f) s.popup.value = ""
        }
        if (s.bannerT > 0f) {
            s.bannerT -= dtRaw
            if (s.bannerT <= 0f) s.banner.value = ""
        }
        true
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    var downX = 0f
                    var downY = 0f
                    var lastX = 0f
                    var lastY = 0f
                    var dragged = false
                    trackTouches(
                        onDown = { p, _ ->
                            downX = p.x
                            downY = p.y
                            lastX = p.x
                            lastY = p.y
                            dragged = false
                            s.touching = true
                            s.touchT = s.time
                        },
                        onMove = { p, _ ->
                            val dx = p.x - lastX
                            val dy = p.y - lastY
                            lastX = p.x
                            lastY = p.y
                            if (abs(p.x - downX) + abs(p.y - downY) > 12f) dragged = true
                            if ((s.phase == 2 || s.phase == 3 || s.phase == 1) && stats.aceSteer.intValue == 0) {
                                s.tx += dx / s.r * 5.5f
                                s.ty -= dy / s.r * 3.6f
                            } else if (s.phase == 0 && dragged && abs(p.x - downX) > s.r * 0.35f) {
                                s.pick.intValue = (s.pick.intValue + (if (p.x < downX) 1 else -1)).mod(ACE_MISSIONS)
                                downX = p.x
                                h.tick(0.45f)
                                sfx.play(Snd.UiTick, 0.7f)
                            }
                        },
                        onUp = { _, _ ->
                            val held = s.time - s.touchT
                            when (s.phase) {
                                2, 3 -> {
                                    if (!dragged && held < 0.25f) fireMissiles()
                                }
                                4, 5 -> {
                                    if (s.screen.intValue == 2 && !dragged) {
                                        val next = if (s.won && s.mission < ACE_MISSIONS - 1) s.mission + 1 else s.mission
                                        startMission(next)
                                    }
                                }
                                else -> {}
                            }
                            s.touching = false
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                for (i in 0 until 12) spawnCloud(s.pz + 8f + i * 9f)
            }
            s.cxs = center.x
            s.cys = center.y
            val ti = if (s.phase == 0) s.pick.intValue else s.mission
            val th = ACE_THEMES[ti]
            val R = s.R
            R.r = r
            R.cx = center.x
            R.hy = center.y - r * 0.06f
            R.f = 1f
            R.ambient = th.ambient * (1f + s.flash * 0.8f)
            R.sunX = SUN_DIR[ti][0]
            R.sunY = SUN_DIR[ti][1]
            R.sunZ = SUN_DIR[ti][2]
            if (s.phase == 0) {
                R.camX = 0f
                R.camY = s.py + 0.35f
                R.camZ = s.pz - 2.3f
            } else {
                R.camX = s.camX
                R.camY = s.camY
                R.camZ = s.pz - ACE_PDZ
            }
            withTransform({
                rotate(s.roll, center)
                translate(s.jx, s.jy + s.horizon)
            }) {
                drawAceScene(s, th, ti)
            }
            drawAceOverlay(s, th)
        }
        AceHud(
            s, stats,
            onFly = {
                val m = s.pick.intValue
                if (m < stats.aceUnlocked.intValue) {
                    startMission(m)
                } else {
                    h.tick(0.5f)
                    sfx.play(Snd.BeepLo, 0.5f)
                }
            },
            onSteer = {
                stats.aceSteer.intValue = 1 - stats.aceSteer.intValue
                h.click(0.5f)
                sfx.play(Snd.UiTick, 0.7f)
            },
        )
    }
}

/** Swept segment test of a bullet's last step against a sphere. */
private fun sweptHit(sh: AceShot, x: Float, y: Float, z: Float, rad: Float): Boolean {
    val z0 = sh.pz
    val z1 = sh.z
    if (max(z0, z1) < z - rad || min(z0, z1) > z + rad) return false
    val t = if (abs(z1 - z0) < 1e-4f) 0f else ((z - z0) / (z1 - z0)).coerceIn(0f, 1f)
    val ix = sh.px + (sh.x - sh.px) * t
    val iy = sh.py + (sh.y - sh.py) * t
    return hypot(ix - x, iy - y) < rad
}

private fun DrawScope.drawAceScene(s: AceState, th: AceTheme, ti: Int) {
    val R = s.R
    aceBackdrop(R, s.cache, th, ti, s.time, -s.camX * s.r * 0.05f)
    aceGround(R, th, s.time)
    if (th.kind == 1) aceCanyon(R, th)
    if (th.kind == 2 && s.boltT > 0f) {
        aceBolt(s.cache.path2, size.width * s.boltX, -size.height * 0.1f, R.hy + s.r * 0.05f, s.boltSeed, (s.boltT / 0.2f).coerceIn(0f, 1f))
    }

    // gather everything in the world and paint it far to near
    val camZ = R.camZ
    var n = 0
    fun add(kind: Int, idx: Int, dz: Float) {
        if (n >= s.dKind.size || dz < 0.3f || dz > ACE_VIEW + 25f) return
        s.dKind[n] = kind
        s.dIdx[n] = idx
        s.dDz[n] = dz
        n++
    }
    for (i in s.clouds.indices) add(0, i, s.clouds[i].z - camZ)
    for (i in s.islands.indices) add(9, i, s.islands[i].z - camZ)
    for (i in s.enemies.indices) add(1, i, s.enemies[i].z - camZ)
    val b = s.boss
    if (b != null) add(2, 0, b.z - camZ)
    for (i in s.puffs.indices) add(3, i, s.puffs[i].z - camZ)
    for (i in s.booms.indices) add(4, i, s.booms[i].z - camZ)
    for (i in s.rockets.indices) add(5, i, s.rockets[i].z - camZ)
    for (i in s.shots.indices) add(6, i, s.shots[i].z - camZ)
    for (i in s.pickups.indices) add(7, i, s.pickups[i].z - camZ)
    if (s.phase != 4 || s.phaseT < 2.2f) add(8, 0, s.pz - camZ)
    for (i in 1 until n) {
        val k = s.dKind[i]
        val ix = s.dIdx[i]
        val d = s.dDz[i]
        var j = i - 1
        while (j >= 0 && s.dDz[j] < d) {
            s.dKind[j + 1] = s.dKind[j]
            s.dIdx[j + 1] = s.dIdx[j]
            s.dDz[j + 1] = s.dDz[j]
            j--
        }
        s.dKind[j + 1] = k
        s.dIdx[j + 1] = ix
        s.dDz[j + 1] = d
    }
    s.dN = n
    for (i in 0 until n) {
        val ix = s.dIdx[i]
        when (s.dKind[i]) {
            0 -> aceCloud(R, s.clouds[ix], th)
            9 -> aceIsland(R, s.islands[ix], th)
            1 -> drawAceEnemy(s, s.enemies[ix], th)
            2 -> if (b != null) drawAceBoss(s, b, th)
            3 -> acePuff(R, s.puffs[ix])
            4 -> aceBoomDraw(R, s.booms[ix])
            5 -> aceMissileDraw(R, s.rockets[ix])
            6 -> {
                val sh = s.shots[ix]
                if (sh.enemy) aceOrb(R, sh) else aceTracer(R, sh)
            }
            7 -> acePickupDraw(R, s.pickups[ix], s.time)
            8 -> drawAcePlayer(s)
        }
    }
    if (th.kind == 2) aceRain(s.time)
    drawAceMarkers(s)
}

private fun DrawScope.drawAcePlayer(s: AceState) {
    val R = s.R
    val yaw = (s.vx * 0.035f).coerceIn(-0.3f, 0.3f)
    val pitch = s.pitch * DEG
    val roll = -(s.bank + s.spin) * DEG
    val scale = if (s.phase == 0) 1.15f else 1f
    val yawShow = if (s.phase == 0) sin(s.time * 0.6f) * 0.55f else yaw
    val rollShow = if (s.phase == 0) sin(s.time * 0.9f) * 0.12f else roll
    if (!drawAceMesh(R, AceMeshes.player, s.px, s.py, s.pz, yawShow, pitch, rollShow, scale, 0f, Color.Black, if (s.hurtT > 0.75f) 0.55f else 0f)) return
    // twin afterburners (nozzles follow the roll)
    val cr = cos(rollShow)
    val sr = sin(rollShow)
    val power = if (s.rollT > 0f) 1f else 0.6f + 0.2f * sin(s.time * 3f)
    for (side in -1..1 step 2) {
        val lx = side * 0.1f * scale
        val nx = s.px + lx * cr + sin(yawShow) * (-0.95f * scale)
        val ny = s.py + lx * sr
        if (R.project(nx, ny, s.pz - 0.95f * scale)) aceNozzle(R.ox, R.oy, R.ok, power, s.time, Color(0xFFFF7A1A))
    }
    // nav lights and wingtip vapour when pulling hard
    for (side in -1..1 step 2) {
        val lx = side * 0.8f * scale
        val wx = s.px + lx * cr
        val wy = s.py + lx * sr - 0.04f
        if (!R.project(wx, wy, s.pz - 0.52f * scale)) continue
        val col = if (side < 0) Color(0xFFFF3B3B) else Color(0xFF3BFF6A)
        val strobe = if ((s.time * 1.4f) % 1f < 0.08f) Color.White else col
        drawCircle(strobe.copy(alpha = 0.35f), R.ok * 0.06f, Offset(R.ox, R.oy))
        drawCircle(strobe, max(1.2f, R.ok * 0.022f), Offset(R.ox, R.oy))
        val g = ((abs(s.bank) - 30f) / 30f).coerceIn(0f, 1f) + if (s.rollT > 0f) 0.8f else 0f
        if (g > 0f && s.phase != 0) {
            val dx = R.ox - R.cx
            val dy = R.oy - R.hy
            val len = hypot(dx, dy).coerceAtLeast(1f)
            drawLine(Color.White.copy(alpha = 0.32f * g.coerceAtMost(1f)), Offset(R.ox, R.oy), Offset(R.ox + dx / len * s.r * 0.22f, R.oy + dy / len * s.r * 0.22f), max(1f, R.ok * 0.03f), StrokeCap.Round)
        }
    }
    if (s.muzzle > 0f) {
        for (side in -1..1 step 2) {
            if (R.project(s.px + side * 0.42f * cr, s.py + side * 0.42f * sr, s.pz + 0.65f)) {
                drawCircle(Color(0xFFFFE08A).copy(alpha = 0.8f), max(2f, R.ok * 0.07f), Offset(R.ox, R.oy))
            }
        }
    }
}

private fun DrawScope.drawAceEnemy(s: AceState, e: AceEnemy, th: AceTheme) {
    val R = s.R
    if (e.type == 2) {
        aceHeli(R, e, th, s.time)
        return
    }
    if (!R.project(e.x, e.y, e.z)) return
    val scale = if (e.type == 3) 1.7f else 1.05f
    val fog = (R.odz / ACE_VIEW).coerceIn(0f, 1f).let { it * it }
    val size = R.ok * scale
    if (size < 14f) {
        val c = lerp(Color(0xFF2B2E36), th.haze, fog)
        drawLine(c, Offset(R.ox - size * 0.7f, R.oy + size * 0.04f), Offset(R.ox + size * 0.7f, R.oy + size * 0.04f), max(1.2f, size * 0.09f), StrokeCap.Round)
        drawCircle(c, max(1.2f, size * 0.14f), Offset(R.ox, R.oy))
        if (!e.headOn && e.dying <= 0f) drawCircle(Color(0xFFFF9A3C).copy(alpha = 0.8f * (1f - fog)), max(1f, size * 0.07f), Offset(R.ox, R.oy + size * 0.02f))
        return
    }
    val mesh = when (e.type) { 1 -> AceMeshes.raptor; 3 -> AceMeshes.bomber; else -> AceMeshes.viper }
    val yaw = if (e.headOn) PI.toFloat() else (e.x - e.baseX) * 0.04f
    val pitch = if (e.dying > 0f) -0.5f else 0f
    drawAceMesh(R, mesh, e.x, e.y, e.z, yaw, pitch, e.roll, scale, fog, th.haze, e.flash)
    if (!e.headOn && e.dying <= 0f && R.project(e.x, e.y, e.z - 0.9f * scale)) {
        aceNozzle(R.ox, R.oy, R.ok * 0.8f, 0.5f, s.time + e.ph, Color(0xFFFF5A1A))
    }
}

private fun DrawScope.drawAceBoss(s: AceState, b: AceBoss, th: AceTheme) {
    val R = s.R
    if (!R.project(b.x, b.y, b.z)) return
    val fog = (R.odz / (ACE_VIEW + 20f)).coerceIn(0f, 1f).let { it * it }
    val core = b.parts.lastOrNull()
    val coreFlash = core?.flash ?: 0f
    when (b.type) {
        0 -> {
            // the far turret first, the ship, then the near turrets on its deck
            for (p in b.parts) if (p.kind != 2 && p.lz > 0f) drawTurret(s, p, fog, th)
            drawAceMesh(R, AceMeshes.ship, b.x, b.y, b.z, 0f, 0f, sin(b.t * 0.6f) * 0.03f, 1f, fog, th.haze, coreFlash * 0.4f)
            for (p in b.parts) if (p.kind != 2 && p.lz <= 0f) drawTurret(s, p, fog, th)
        }
        1 -> {
            drawAceMesh(R, AceMeshes.gunship, b.x, b.y, b.z, 0f, 0f, sin(b.t * 0.5f) * 0.08f, 3f, fog, th.haze, coreFlash * 0.5f)
            for (p in b.parts) if (p.kind == 0) drawPod(s, p, fog, th, false)
        }
        else -> {
            drawAceMesh(R, AceMeshes.airship, b.x, b.y, b.z, 0f, 0f, sin(b.t * 0.4f) * 0.05f, 1.6f, fog, th.haze, coreFlash * 0.4f)
            for (p in b.parts) if (p.kind == 0) drawPod(s, p, fog, th, true)
        }
    }
    // the core glows once it can be hit
    if (core != null && !core.dead && s.coreOpen(b) && R.project(core.wx, core.wy, core.wz)) {
        val pulse = 0.5f + 0.5f * sin(s.time * 8f)
        drawCircle(ACE_RED.copy(alpha = 0.25f + 0.25f * pulse), R.ok * core.radius * 0.7f, Offset(R.ox, R.oy))
        drawCircle(Color(0xFFFFD0C0).copy(alpha = 0.8f), max(2f, R.ok * 0.18f), Offset(R.ox, R.oy))
    }
}

private fun DrawScope.drawTurret(s: AceState, p: AceBossPart, fog: Float, th: AceTheme) {
    val R = s.R
    val dark = p.dead
    drawAceMesh(R, AceMeshes.turret, p.wx, p.wy - 0.65f, p.wz, 0f, 0f, 0f, 1f, if (dark) min(1f, fog + 0.35f) else fog, if (dark) Color(0xFF202024) else th.haze, p.flash)
    if (dark) return
    // twin barrels swing towards you
    val dx = s.px - p.wx
    val dy = s.py - p.wy
    val dz = s.pz - p.wz
    val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.1f)
    for (side in -1..1 step 2) {
        val bx = p.wx + side * 0.3f
        if (!R.project(bx, p.wy - 0.2f, p.wz - 0.6f)) continue
        val ax = R.ox
        val ay = R.oy
        val k = R.ok
        if (!R.project(bx + dx / len * 2.2f, p.wy - 0.2f + dy / len * 2.2f, p.wz - 0.6f + dz / len * 2.2f)) continue
        drawLine(lerp(Color(0xFF3A3F47), th.haze, fog), Offset(ax, ay), Offset(R.ox, R.oy), max(1.5f, k * 0.16f), StrokeCap.Round)
    }
}

private fun DrawScope.drawPod(s: AceState, p: AceBossPart, fog: Float, th: AceTheme, prop: Boolean) {
    val R = s.R
    drawAceMesh(R, AceMeshes.pod, p.wx, p.wy, p.wz, 0f, 0f, 0f, 1.2f, if (p.dead) min(1f, fog + 0.35f) else fog, if (p.dead) Color(0xFF1C1C20) else th.haze, p.flash)
    if (p.dead) return
    if (!R.project(p.wx, p.wy, p.wz - 1.3f)) return
    if (prop) {
        val c = Offset(R.ox, R.oy)
        drawCircle(Color(0xFFCFD6E0).copy(alpha = 0.18f), R.ok * 1.1f, c)
        val a = s.time * 30f + p.lx
        drawLine(Color(0xFF2A2E36).copy(alpha = 0.7f), Offset(c.x + cos(a) * R.ok * 1.1f, c.y + sin(a) * R.ok * 1.1f), Offset(c.x - cos(a) * R.ok * 1.1f, c.y - sin(a) * R.ok * 1.1f), max(1f, R.ok * 0.08f))
    } else {
        aceNozzle(R.ox, R.oy, R.ok * 1.4f, 0.8f, s.time + p.lx, Color(0xFFFF5A1A))
    }
}

/** Sight, lock diamonds, and a pointer to the boss core. Drawn in the rolled world space. */
private fun DrawScope.drawAceMarkers(s: AceState) {
    if (s.phase != 2 && s.phase != 3) return
    val R = s.R
    if (R.project(s.px, s.py, s.pz + 40f)) aceReticle(R.ox, R.oy, s.r, s.hot)
    val base = s.r * 0.06f
    for (e in s.enemies) {
        if (e.dying > 0f || (e.lockT <= 0f && !e.locked)) continue
        if (!R.project(e.x, e.y, e.z)) continue
        aceLock(s.cache.path, R.ox, R.oy, base, e.locked, (e.lockT / LOCK_TIME).coerceIn(0f, 1f), s.time)
    }
    val b = s.boss ?: return
    for (p in b.parts) {
        if (p.dead || (p.lockT <= 0f && !p.locked)) continue
        if (!R.project(p.wx, p.wy, p.wz)) continue
        aceLock(s.cache.path, R.ox, R.oy, base * 1.2f, p.locked, (p.lockT / LOCK_TIME).coerceIn(0f, 1f), s.time)
    }
}

/** Screen-space: lens flare, whiteouts, lightning flash, vignette, rim gauges, missile warnings. */
private fun DrawScope.drawAceOverlay(s: AceState, th: AceTheme) {
    val r = s.r
    val c = center
    // lens flare from the sun (rotated with the camera roll)
    if (th.kind != 2) {
        val a = s.roll * DEG
        val sx0 = th.sunAx * r
        val sy0 = s.R.hy - th.sunAy * r - c.y + s.horizon
        val sx = sx0 * cos(a) - sy0 * sin(a)
        val sy = sx0 * sin(a) + sy0 * cos(a)
        if (hypot(sx, sy) < r * 0.95f) {
            for (k in 1..4) {
                val t = 0.35f * k
                val fp = Offset(c.x + sx * (1f - t * 2f), c.y + sy * (1f - t * 2f))
                drawCircle(th.sunGlow.copy(alpha = 0.07f + 0.03f * (k % 2)), r * (0.05f + 0.035f * k), fp)
            }
        }
    }
    if (s.whiteout > 0f) drawRect(Color.White.copy(alpha = s.whiteout.coerceIn(0f, 0.85f)), Offset.Zero, size)
    if (s.flash > 0f) drawRect(Color(0xFFDDE4FF).copy(alpha = s.flash * 0.5f), Offset.Zero, size)
    aceVignette(s.cache, r, if (s.phase in 2..5) s.hurtT.coerceIn(0f, 1f) else 0f)
    if (s.phase !in 1..5) return

    val gr = r * 0.95f
    val tl = c - Offset(gr, gr)
    val sz = Size(gr * 2f, gr * 2f)
    val stroke = Stroke(5f, cap = StrokeCap.Round)
    // armor up the left rim
    val ar = (s.armor / 100f).coerceIn(0f, 1f)
    drawArc(Color.White.copy(alpha = 0.2f), 120f, 120f, false, tl, sz, style = stroke)
    drawArc(lerp(ACE_RED, Color(0xFF4ADE80), ar), 120f, 120f * ar, false, tl, sz, style = stroke)
    // missiles as segments up the right rim
    for (k in 0 until 8) {
        val start = 60f - k * 15f
        drawArc(if (k < s.missiles) ACE_CYAN else Color.White.copy(alpha = 0.2f), start, -11f, false, tl, sz, style = Stroke(5f, cap = StrokeCap.Butt))
    }
    // boss health across the top, mission progress along the bottom
    val b = s.boss
    if (b != null) {
        val hp = s.bossHp()
        drawArc(Color.White.copy(alpha = 0.2f), 232f, 76f, false, tl, sz, style = stroke)
        drawArc(ACE_RED, 232f, 76f * hp, false, tl, sz, style = stroke)
    } else if (s.phase == 2) {
        val total = ACE_WAVES[s.mission].size
        val pr = (s.waveIdx.toFloat() / total).coerceIn(0f, 1f)
        drawArc(Color.White.copy(alpha = 0.18f), 62f, 56f, false, tl, sz, style = Stroke(3f, cap = StrokeCap.Round))
        drawArc(ACE_GOLD, 118f, -56f * pr, false, tl, sz, style = Stroke(3f, cap = StrokeCap.Round))
    }
    // red arrows on the rim pointing at incoming missiles
    val R = s.R
    for (m in s.rockets) {
        if (!m.enemy || m.lost) continue
        val dx = m.x - R.camX
        val dy = -(m.y - R.camY)
        val len = hypot(dx, dy)
        if (len < 0.01f) continue
        val ux = dx / len
        val uy = dy / len
        val p0 = c + Offset(ux * r * 0.86f, uy * r * 0.86f)
        val pulse = 0.6f + 0.4f * sin(s.time * 14f)
        val path = s.cache.path
        path.reset()
        path.moveTo(p0.x + ux * r * 0.07f, p0.y + uy * r * 0.07f)
        path.lineTo(p0.x - uy * r * 0.045f, p0.y + ux * r * 0.045f)
        path.lineTo(p0.x + uy * r * 0.045f, p0.y - ux * r * 0.045f)
        path.close()
        drawPath(path, ACE_RED.copy(alpha = pulse))
    }
}

@Composable
private fun AceBump(text: String, key: Any, color: Color, size: TextUnit, modifier: Modifier = Modifier, bump: Float = 1.3f) {
    val sc = remember { Animatable(1f) }
    LaunchedEffect(key) {
        sc.snapTo(bump)
        sc.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f))
    }
    BasicText(
        text,
        modifier.graphicsLayer {
            scaleX = sc.value
            scaleY = sc.value
        },
        style = TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = ACE_SHADOW),
    )
}

@Composable
private fun AceWarn(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "warn")
    val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(220), RepeatMode.Reverse), label = "blink")
    BasicText(
        "MISSILE!",
        modifier.graphicsLayer { alpha = a },
        style = TextStyle(color = ACE_RED, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = ACE_SHADOW),
    )
}

@Composable
private fun BoxScope.AceHud(s: AceState, stats: Stats, onFly: () -> Unit, onSteer: () -> Unit) {
    when (s.screen.intValue) {
        0 -> {
            val m = s.pick.intValue
            val th = ACE_THEMES[m]
            val open = m < stats.aceUnlocked.intValue
            Column(Modifier.align(Alignment.TopCenter).padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("SKY ACE", style = TextStyle(color = ACE_GOLD, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = ACE_SHADOW))
                BasicText(
                    if (stats.aceBest.intValue > 0) "best ${stats.aceBest.intValue}" else "3 missions · 3 bosses",
                    style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp, textAlign = TextAlign.Center, shadow = ACE_SHADOW),
                )
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("‹  MISSION ${m + 1}  ›", style = TextStyle(color = Color.White.copy(alpha = 0.85f), fontSize = 9.sp, textAlign = TextAlign.Center, shadow = ACE_SHADOW))
                AceBump(th.name, m, Color.White, 14.sp, bump = 1.15f)
                BasicText(
                    if (open) "vs ${th.boss}" else "LOCKED · clear mission $m",
                    style = TextStyle(color = if (open) Color(0xFFFFB4A8) else ACE_RED, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, shadow = ACE_SHADOW),
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .pointerInput(Unit) { detectTapGestures { onSteer() } }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        BasicText(
                            if (stats.aceSteer.intValue == 1) "FLY: TILT" else "FLY: TOUCH",
                            style = TextStyle(color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Box(
                        Modifier
                            .background(if (open) ACE_GOLD else Color.White.copy(alpha = 0.25f), RoundedCornerShape(50))
                            .pointerInput(Unit) { detectTapGestures { onFly() } }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        BasicText("LAUNCH", style = TextStyle(color = Color(0xFF15161C), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
        1 -> {
            AceBump("${s.scoreShown.intValue}", s.scoreShown.intValue / 500, Color.White, 15.sp, Modifier.align(Alignment.TopCenter).padding(top = 24.dp), bump = 1.15f)
            if (s.warn.intValue == 1) AceWarn(Modifier.align(Alignment.TopCenter).padding(top = 46.dp))
            val pop = s.popup.value
            if (pop.isNotEmpty()) {
                val col = when (s.popupKind.intValue) { 1 -> ACE_GOLD; 2 -> ACE_RED; else -> Color.White }
                AceBump(pop, s.popupKey.intValue, col, 11.sp, Modifier.align(Alignment.Center).offset(y = (-38).dp), bump = 1.35f)
            }
            val ban = s.banner.value
            if (ban.isNotEmpty()) {
                AceBump(ban, s.bannerKey.intValue, if (ban.startsWith("WARNING")) ACE_RED else Color.White, 17.sp, Modifier.align(Alignment.Center).offset(y = (-6).dp), bump = 1.5f)
            }
        }
        else -> {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(s.resultTitle, style = TextStyle(color = if (s.won) ACE_GOLD else ACE_RED, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                BasicText(s.resultLine, style = TextStyle(color = Palette.Soft, fontSize = 10.sp, textAlign = TextAlign.Center))
                BasicText(
                    if (s.newBest) "NEW BEST!" else "best ${stats.aceBest.intValue}",
                    style = TextStyle(color = if (s.newBest) ACE_GOLD else Palette.Soft, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                )
                BasicText(
                    if (s.won && s.mission < ACE_MISSIONS - 1) "tap: next mission · bezel: hangar" else "tap: fly again · bezel: hangar",
                    style = TextStyle(color = Palette.Soft.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center),
                )
            }
        }
    }
}

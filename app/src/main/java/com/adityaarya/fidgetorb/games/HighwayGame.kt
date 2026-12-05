package com.adityaarya.fidgetorb.games

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
import com.adityaarya.fidgetorb.core.Springy
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PLAYER_DZ = 0.86f
private val DRAW_N = intArrayOf(38, 46, 54)
private val GEAR_B = floatArrayOf(0f, 0.15f, 0.3f, 0.46f, 0.62f, 0.8f, 1.6f)
private const val RIVALS = 5
private val GRID_Z = floatArrayOf(12f, 9.6f, 7.2f, 4.8f, 2.4f)
private val GRID_LANE = intArrayOf(1, 0, 2, 0, 2)
private val RIVAL_SKILL = floatArrayOf(0.975f, 0.96f, 0.945f, 0.925f, 0.905f)
private val RIVAL_STYLE = intArrayOf(3, 1, 2, 0, 1)
private val SPAWN_GAP = floatArrayOf(1.7f, 1.45f, 1.55f, 1.3f)
private val MAX_TRAFFIC = intArrayOf(5, 6, 6, 7)
private val GOLD = Color(0xFFFFD166)
private val WARN = Color(0xFFFF5A6E)
private val NITRO_BLUE = Color(0xFF6FD3FF)
private val SHADOW = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1.5f), 4f)

private class RushPuff(
    var x: Float, var y: Float, val vx: Float, val vy: Float,
    var rad: Float, val grow: Float, var life: Float, val maxLife: Float, val color: Color,
)

private class RushState {
    var r = 0f
    var cxs = 0f
    var cys = 0f
    var car = 0
    var pz = RSTART * RSEG - 0.35f
    var px = 0f
    var pvx = 0f
    var v = 0f
    var camY = RCAM_H
    var focal = 1f
    var bank = 0f
    var jx = 0f
    var jy = 0f
    var sunShift = 0f
    var skyX = 0f
    var gear = 1
    var rpm = 0.15f
    var phase = 0              // 0 garage, 1 countdown, 2 racing, 3 time up, 4 finished
    var phaseT = 0f
    var time = 0f
    var raceT = 0f
    var timeLeft = 40f
    var checkBonus = 30
    var nextGate = 1
    var nitro = 0f
    var nitroT = 0f
    var boostT = 0f
    var nitroFullShown = false
    var touching = false
    var touchT = 0f
    var drifting = false
    var driftT = 0f
    var driftDir = 0f
    var driftTier = 0
    var driftAngle = 0f
    var spinT = 0f
    var spinDir = 1f
    var combo = 0
    var comboT = 0f
    var pos = RIVALS + 1
    var lane = 1
    var hintBend = false
    var finishPos = 0
    var newBest = false
    var spawnT = 2f
    var tilt = 0f
    var tiltZero = 0f
    var smokeT = 0f
    var scrVol = 0f
    var rumVol = 0f
    var engine = 0
    var screech = 0
    var rumble = 0
    var pScrX = 0f
    var pScrY = 0f
    var pScrW = 0f
    var dtAvg = 1f / 60f
    var slowT = 0f
    var quality = 2
    var popupT = 0f

    var skyBrush: Brush? = null
    var skyA = Color.Unspecified
    var skyB = Color.Unspecified
    var skyC = Color.Unspecified
    var sunBrush: Brush? = null
    var sunA = Color.Unspecified
    var sunB = Color.Unspecified
    var sunKeyY = 0f
    var hazeBrush: Brush? = null
    var hazeC = Color.Unspecified

    val cars = ArrayList<RushCar>()
    val rivals = ArrayList<RushCar>()
    val puffs = ArrayList<RushPuff>()
    val pal = RushPal()
    val offs = FloatArray(RMAXDRAW + 2)
    val ys = FloatArray(RMAXDRAW + 2)
    val xs = FloatArray(RMAXDRAW + 2)
    val hws = FloatArray(RMAXDRAW + 2)
    val dzs = FloatArray(RMAXDRAW + 2)
    val path = Path()
    val mPath = Path()
    val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val slide = Springy(0f, 220f, 24f)

    // HUD state (the only things Compose recomposes on)
    val screen = mutableIntStateOf(0)        // 0 garage, 1 race HUD, 2 result
    val garageCar = mutableIntStateOf(0)
    val timeShown = mutableIntStateOf(40)
    val posShown = mutableIntStateOf(RIVALS + 1)
    val kmh = mutableIntStateOf(0)
    val count = mutableIntStateOf(-1)
    val popup = mutableStateOf("")
    val popupKey = mutableIntStateOf(0)
    val popupKind = mutableIntStateOf(0)
}

/**
 * Highway Rush: an arcade race against 7 rivals across four stages (coast, neon city with a tunnel,
 * desert, snow). Beat the clock to each checkpoint, weave through traffic, drift for boosts, fire nitro.
 */
@Composable
fun HighwayGame() {
    val h = LocalHaptics.current
    val fx = LocalFx.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val context = LocalContext.current
    val s = remember {
        RushState().also {
            it.car = stats.selectedCar.intValue.coerceIn(0, RUSH_CARS.size - 1)
            it.garageCar.intValue = it.car
        }
    }

    KeepScreenOn()

    DisposableEffect(Unit) {
        s.engine = sfx.startLoop(Snd.Engine)
        s.screech = sfx.startLoop(Snd.Screech)
        s.rumble = sfx.startLoop(Snd.Rumble)
        onDispose {
            sfx.stop(s.engine)
            sfx.stop(s.screech)
            sfx.stop(s.rumble)
        }
    }

    val steerMode = stats.rushSteer.intValue
    DisposableEffect(steerMode) {
        if (steerMode != 1) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                s.tilt = s.tilt * 0.8f + (-e.values[0]) * 0.2f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }

    fun spec() = RUSH_CARS[s.car]

    fun popup(text: String, kind: Int) {
        s.popup.value = text
        s.popupKind.intValue = kind
        s.popupKey.intValue++
        s.popupT = 1.4f
    }

    fun puff(x: Float, y: Float, c: Color, size: Float) {
        if (s.puffs.size >= 44) return
        s.puffs.add(RushPuff(x, y, (Random.nextFloat() - 0.5f) * s.r * 0.35f, s.r * (0.25f + Random.nextFloat() * 0.2f), size, size * 2.4f, 0.55f, 0.55f, c))
    }

    fun paintIdx(car: Int) = ((stats.carPaint.intValue shr (car * 4)) and 0xF) % PAINTS.size

    fun switchCar(dir: Int) {
        s.garageCar.intValue = (s.garageCar.intValue + dir).mod(RUSH_CARS.size)
        s.slide.value = dir * s.r * 1.2f
        s.slide.target = 0f
        h.tick(0.45f)
        sfx.play(Snd.UiTick, 0.7f)
        sfx.play(Snd.Shift, 0.35f, rate = 1.3f)
    }

    fun repaint() {
        val car = s.garageCar.intValue
        val next = (paintIdx(car) + 1) % PAINTS.size
        val packed = stats.carPaint.intValue and (0xF shl (car * 4)).inv()
        stats.carPaint.intValue = packed or (next shl (car * 4))
        h.click(0.5f)
        sfx.pop(0.8f)
        fx.burst(Offset(0f, s.r * 0.15f), 26, s.r * 1.3f, life = 0.5f, color = PAINTS[next])
    }

    fun toggleSteer() {
        stats.rushSteer.intValue = 1 - stats.rushSteer.intValue
        h.click(0.5f)
        sfx.play(Snd.UiTick, 0.7f)
    }

    fun startRace() {
        val spec = spec()
        s.cars.clear()
        s.rivals.clear()
        s.puffs.clear()
        s.pz = RSTART * RSEG - 0.35f
        s.px = 0f
        s.pvx = 0f
        s.v = 0f
        s.camY = RushTrack.heightAtZ(s.pz) + RCAM_H
        s.gear = 1
        s.rpm = 0.2f
        s.raceT = 0f
        s.timeLeft = ceil(272f / (spec.top * 0.75f)) + 5f
        s.checkBonus = ceil(280f / (spec.top * 0.82f)).toInt()
        s.nextGate = 1
        s.nitro = 0f
        s.nitroT = 0f
        s.boostT = 0f
        s.nitroFullShown = false
        s.touching = false
        s.drifting = false
        s.driftT = 0f
        s.driftAngle = 0f
        s.spinT = 0f
        s.combo = 0
        s.comboT = 0f
        s.pos = RIVALS + 1
        s.posShown.intValue = RIVALS + 1
        s.lane = 1
        s.hintBend = false
        s.timeShown.intValue = ceil(s.timeLeft).toInt()
        s.spawnT = 3.5f
        s.newBest = false
        val mine = PAINTS[paintIdx(s.car)]
        var ci = 0
        for (k in 0 until RIVALS) {
            var col = RIVAL_COLORS[ci % RIVAL_COLORS.size]
            ci++
            if (col == mine) {
                col = RIVAL_COLORS[ci % RIVAL_COLORS.size]
                ci++
            }
            val style = RIVAL_STYLE[k]
            val rv = RushCar(1, style, RUSH_CARS[style].width, 0.62f, rLaneX(GRID_LANE[k]), s.pz + GRID_Z[k], 0f, col)
            rv.top = spec.top * RIVAL_SKILL[k]
            rv.glow = col
            rv.react = 0.05f + Random.nextFloat() * 0.35f
            s.rivals.add(rv)
            s.cars.add(rv)
        }
        s.phase = 1
        s.phaseT = 0f
        s.count.intValue = 3
        sfx.play(Snd.BeepLo, 0.8f)
        h.tick(0.6f)
        s.popup.value = ""
        s.screen.intValue = 1
    }

    fun driveFromGarage() {
        s.car = s.garageCar.intValue
        stats.selectedCar.intValue = s.car
        h.click(0.7f)
        sfx.play(Snd.UiOpen, 0.7f)
        startRace()
    }

    fun toGarage() {
        s.cars.clear()
        s.rivals.clear()
        s.puffs.clear()
        s.phase = 0
        s.phaseT = 0f
        s.drifting = false
        s.spinT = 0f
        s.nitroT = 0f
        s.boostT = 0f
        s.count.intValue = -1
        s.popup.value = ""
        s.screen.intValue = 0
        h.click(0.5f)
        sfx.play(Snd.UiTick, 0.6f)
    }

    fun endDrift(release: Boolean) {
        if (!s.drifting) return
        s.drifting = false
        if (release && s.driftTier > 0 && s.spinT <= 0f && s.phase == 2) {
            s.boostT = if (s.driftTier == 2) 1.3f else 0.7f
            s.v += 1.2f
            sfx.play(Snd.Boost, 0.85f)
            h.thud(0.55f)
            popup(if (s.driftTier == 2) "SUPER BOOST!" else "BOOST!", 1)
        }
        s.driftT = 0f
        s.driftTier = 0
    }

    fun fireNitro() {
        if (s.phase != 2 || s.nitro < 1f || s.nitroT > 0f || s.spinT > 0f) return
        s.nitro = 0f
        s.nitroT = 3f
        s.nitroFullShown = false
        sfx.play(Snd.Nitro, 1f)
        h.thud(0.9f)
        fx.shake(4f)
        popup("NITRO!", 1)
    }

    fun updateGear(dt: Float, top: Float) {
        val f = (s.v / top).coerceIn(0f, 1.6f)
        var g = 1
        while (g < 6 && f > GEAR_B[g]) g++
        val lo = GEAR_B[g - 1]
        val hi = GEAR_B[g]
        val target = 0.28f + 0.72f * ((f - lo) / (hi - lo)).coerceIn(0f, 1f)
        if (g > s.gear && s.phase == 2) {
            sfx.play(Snd.Shift, 0.5f)
            h.tick(0.35f)
        }
        s.gear = g
        s.rpm += (target - s.rpm) * min(1f, 10f * dt)
    }

    fun laneFree(lane: Int, me: RushCar, playerBehind: Float = 1.4f): Boolean {
        if (lane < 0 || lane > 2) return false
        val lx = rLaneX(lane)
        for (o in s.cars) {
            if (o === me || o.smashed) continue
            val d = o.z - me.z
            if (d > -1.4f && d < 5f && abs(o.x - lx) < 0.5f) return false
        }
        val pd = s.pz - me.z
        return !(pd > -playerBehind && pd < 4f && abs(s.px - lx) < 0.5f)
    }

    fun rivalAI(c: RushCar, dt: Float) {
        if (c.react > 0f) {
            c.react -= dt
            return
        }
        val ahead = c.z - s.pz
        var target = c.top
        if (s.phase == 2) {
            if (ahead > 25f) target *= 0.94f else if (ahead < -25f) target *= 1.06f
        }
        target *= 1f - ((abs(RushTrack.curveAt((c.z / RSEG).toInt())) - 0.0025f) * 50f).coerceIn(0f, 0.08f)
        c.cool -= dt
        var blockSpeed = 99f
        for (o in s.cars) {
            if (o === c || o.smashed) continue
            val d = o.z - c.z
            if (d > 0f && d < 4.5f && abs(o.x - c.x) < 0.5f && o.speed < c.speed + 0.3f) blockSpeed = min(blockSpeed, o.speed)
        }
        val pd = s.pz - c.z
        if (pd > 0f && pd < 4f && abs(s.px - c.x) < 0.5f && s.v < c.speed + 0.3f) blockSpeed = min(blockSpeed, s.v)
        if (blockSpeed < 99f) {
            var moved = false
            if (c.cool <= 0f) {
                val my = rLaneOf(c.x)
                val first = if (Random.nextBoolean()) my - 1 else my + 1
                val second = 2 * my - first
                val lane = if (laneFree(first, c)) first else if (laneFree(second, c)) second else -1
                if (lane >= 0) {
                    c.targetX = rLaneX(lane)
                    c.cool = 1.2f
                    moved = true
                }
            }
            if (!moved) {
                target = min(target, blockSpeed)
                c.brake = 1f
            }
        }
        val rate = if (target < c.speed) 2.5f else 0.55f
        c.speed += (target - c.speed) * min(1f, rate * dt)
        val d = c.targetX - c.x
        val st = 1.0f * dt
        c.x += if (abs(d) < st) d else if (d > 0f) st else -st
    }

    fun updateCars(dt: Float) {
        for (c in s.cars) {
            if (c.smashed) {
                c.x += c.vx * dt
                c.z += c.speed * dt
                c.lift += c.liftV * dt
                c.liftV -= 7f * dt
                if (c.lift < 0f) {
                    c.lift = 0f
                    c.liftV = 0f
                    c.vx *= 0.6f
                }
                c.spin += c.vx * dt * 2f
                c.speed = (c.speed - 3f * dt).coerceAtLeast(0f)
                continue
            }
            if (c.bumpT > 0f) c.bumpT -= dt
            if (c.vx != 0f) {
                c.x += c.vx * dt
                c.vx -= c.vx * min(1f, 3f * dt)
                if (abs(c.vx) < 0.05f) {
                    c.vx = 0f
                    c.targetX = rLaneX(rLaneOf(c.x))
                }
            }
            if (c.kind == 1) {
                if (s.phase >= 2) rivalAI(c, dt)
            } else if (c.targetX != c.x) {
                val ahead = c.z - s.pz
                if (ahead < 9f) c.changing = true
                if (ahead < 5f && !c.moving) {
                    if (laneFree(rLaneOf(c.targetX), c, 3.5f)) {
                        c.moving = true
                    } else {
                        c.targetX = c.x
                        c.changing = false
                    }
                }
                if (c.moving) {
                    val d = c.targetX - c.x
                    val st = 0.5f * dt
                    c.x += if (abs(d) < st) d else if (d > 0f) st else -st
                    if (c.x == c.targetX) {
                        c.changing = false
                        c.moving = false
                    }
                }
            }
            c.z += c.speed * dt
            c.brake = max(0f, c.brake - dt * 2f)
        }
        // nobody drives through anybody: the one behind backs off
        val n = s.cars.size
        for (i in 0 until n) {
            val a = s.cars[i]
            if (a.smashed) continue
            for (j in i + 1 until n) {
                val b = s.cars[j]
                if (b.smashed) continue
                val dz = b.z - a.z
                val minL = (a.len + b.len) / 2f
                if (abs(dz) < minL && abs(b.x - a.x) < (a.w + b.w) / 2f * 0.9f) {
                    if (dz > 0f) {
                        a.z = b.z - minL
                        a.speed = min(a.speed, b.speed)
                        a.brake = 1f
                    } else {
                        b.z = a.z - minL
                        b.speed = min(b.speed, a.speed)
                        b.brake = 1f
                    }
                }
            }
        }
        val behind = s.pz - PLAYER_DZ - 1f
        s.cars.removeAll { it.kind == 0 && (it.z < behind || abs(it.x) > 4f) }
    }

    fun crash(c: RushCar, dx: Float) {
        s.spinT = 0.9f
        s.spinDir = if (dx > 0f) -1f else 1f
        s.v *= 0.5f
        s.pvx = s.spinDir * 1.0f
        s.nitroT = 0f
        s.boostT = 0f
        endDrift(false)
        s.combo = 0
        c.hit = true
        c.bumpT = 1.2f
        c.vx = -s.spinDir * 0.9f
        c.speed += 1.2f
        sfx.play(Snd.Crash, 1f)
        h.thud(1f)
        fx.shake(9f)
        fx.burst(Offset(s.pScrX - s.cxs, s.pScrY - s.pScrW * 0.3f - s.cys), 26, s.r * 1.5f, life = 0.6f, color = GOLD)
        popup("SPIN OUT", 2)
    }

    fun bump(c: RushCar, dx: Float, dzz: Float) {
        val sg = if (dx > 0f) -1f else 1f
        s.pvx += sg * 1.4f
        c.vx = -sg * 0.5f
        if (dzz > 0f) s.v *= 0.82f else c.speed *= 0.85f
        c.bumpT = 0.6f
        c.hit = true
        sfx.play(Snd.Bump, 0.9f)
        h.click(0.8f)
        fx.shake(3f)
        fx.burst(Offset(s.pScrX - s.cxs - sg * s.pScrW * 0.45f, s.pScrY - s.pScrW * 0.25f - s.cys), 10, s.r * 1.1f, life = 0.3f, color = GOLD)
    }

    fun smash(c: RushCar, dx: Float) {
        c.smashed = true
        c.hit = true
        c.vx = if (dx >= 0f) 2.6f else -2.6f
        c.liftV = 2.4f
        c.speed = s.v * 0.6f
        s.timeLeft += 1f
        popup("SMASH +1s", 1)
        sfx.play(Snd.Crash, 0.7f, rate = 1.25f)
        h.thud(0.8f)
        fx.shake(5f)
        fx.burst(Offset(s.pScrX - s.cxs, s.pScrY - s.pScrW * 0.5f - s.cys), 22, s.r * 1.4f, life = 0.5f)
    }

    fun nearMiss(c: RushCar) {
        s.combo++
        s.comboT = 0f
        if (s.nitroT <= 0f) s.nitro = (s.nitro + 0.18f * spec().nitro).coerceAtMost(1f)
        popup(if (s.combo > 1) "NEAR MISS x${s.combo}" else "NEAR MISS", 0)
        sfx.play(Snd.Whoosh, 0.85f, rate = 1f + 0.05f * min(s.combo, 6))
        h.click(0.55f + 0.05f * min(s.combo, 8), 40L)
        val side = if (c.x > s.px) 1f else -1f
        fx.burst(Offset(s.pScrX - s.cxs + side * s.pScrW * 0.6f, s.pScrY - s.pScrW * 0.3f - s.cys), 10, s.r * 0.9f, life = 0.35f, color = Color.White)
    }

    fun collide() {
        val pw = spec().width
        for (c in s.cars) {
            if (c.smashed) continue
            val dzz = c.z - s.pz
            val lenSum = (c.len + 0.62f) / 2f
            if (dzz > lenSum + 0.2f) {
                if (c.kind == 1 && c.passed) {
                    c.passed = false
                    c.minGap = 9f
                    c.hit = false
                }
                continue
            }
            if (abs(dzz) < lenSum) {
                val half = (c.w + pw) / 2f
                val dx = c.x - s.px
                val gap = abs(dx) - half
                if (gap < c.minGap) c.minGap = gap
                if (c.bumpT <= 0f && s.spinT <= 0f && abs(dx) < half * 0.72f) {
                    when {
                        c.kind == 1 -> bump(c, dx, dzz)
                        s.nitroT > 0f -> smash(c, dx)
                        else -> crash(c, dx)
                    }
                    return
                }
            } else if (!c.passed && dzz < -lenSum) {
                c.passed = true
                if (!c.hit && c.minGap < 0.12f && c.minGap > -0.3f && s.v > 6f && s.spinT <= 0f) {
                    nearMiss(c)
                } else if (abs(c.x - s.px) < 1.3f && s.v - c.speed > 3f) {
                    sfx.play(Snd.Whoosh, 0.3f, rate = 1.15f, minGapMs = 120L)
                }
            }
        }
    }

    fun spawnTraffic(dt: Float) {
        s.spawnT -= dt
        if (s.spawnT > 0f) return
        val st = RushTrack.stageAt((s.pz / RSEG).toInt())
        s.spawnT = SPAWN_GAP[st] * (0.75f + Random.nextFloat() * 0.5f)
        val zs = s.pz - PLAYER_DZ + DRAW_N[s.quality] * RSEG - 0.4f
        if (zs > RushTrack.gates[4] * RSEG - 2f) return
        var traffic = 0
        var b0 = false
        var b1 = false
        var b2 = false
        for (c in s.cars) {
            if (c.kind == 0) traffic++
            if (c.z > zs - 4.5f && c.z < zs + 1f) {
                when (rLaneOf(c.x)) {
                    0 -> b0 = true
                    1 -> b1 = true
                    else -> b2 = true
                }
            }
        }
        if (traffic >= MAX_TRAFFIC[st]) return
        val free = (if (b0) 0 else 1) + (if (b1) 0 else 1) + (if (b2) 0 else 1)
        if (free < 2) return
        if (free == 2 && Random.nextFloat() > 0.3f) return
        var pick = Random.nextInt(free)
        var lane = 0
        for (l in 0..2) {
            val isFree = when (l) { 0 -> !b0; 1 -> !b1; else -> !b2 }
            if (isFree) {
                if (pick == 0) {
                    lane = l
                    break
                }
                pick--
            }
        }
        val roll = Random.nextFloat()
        val style = when {
            roll < 0.16f -> 4
            roll < 0.27f -> 5
            roll < 0.5f -> 7
            roll < 0.75f -> 6
            else -> 0
        }
        val w = when (style) { 4 -> 0.6f; 5 -> 0.2f; 7 -> 0.54f; else -> 0.5f }
        val len = when (style) { 4 -> 1.0f; 5 -> 0.45f; else -> 0.62f }
        val sp = when (style) { 4 -> 5f + Random.nextFloat(); 5 -> 8f + Random.nextFloat() * 1.5f; else -> 6f + Random.nextFloat() * 2.5f }
        var col = TRAFFIC_COLORS[Random.nextInt(TRAFFIC_COLORS.size)]
        if (st == 1 && style == 6 && Random.nextFloat() < 0.45f) col = Color(0xFFF2C230)
        val c = RushCar(0, style, w, len, rLaneX(lane) + (Random.nextFloat() - 0.5f) * 0.06f, zs, sp, col)
        c.top = sp
        if (style != 4 && Random.nextFloat() < 0.12f) {
            val to = (lane + if (Random.nextBoolean()) 1 else -1).coerceIn(0, 2)
            if (to != lane) c.targetX = rLaneX(to)
        }
        s.cars.add(c)
    }

    fun checkpoint() {
        s.timeLeft += s.checkBonus
        popup("CHECKPOINT +${s.checkBonus}s\n${RUSH_THEMES[s.nextGate].name}", 1)
        sfx.play(Snd.Checkpoint, 0.9f)
        h.click(0.9f)
        fx.ripple(Offset(0f, -s.r * 0.2f), 0.7f, 1f, Color(0xFF7FFFD4))
        s.nextGate++
    }

    fun finish() {
        s.phase = 4
        s.phaseT = 0f
        s.finishPos = s.pos
        val tenths = (s.raceT * 10f).toInt()
        if (stats.rushBestTime.intValue == 0 || tenths < stats.rushBestTime.intValue) {
            stats.rushBestTime.intValue = tenths
            s.newBest = true
        }
        if (stats.rushBestPos.intValue == 0 || s.pos < stats.rushBestPos.intValue) stats.rushBestPos.intValue = s.pos
        if (s.pos == 1) stats.rushWins.intValue++
        endDrift(false)
        s.touching = false
        sfx.play(Snd.Fanfare, 0.9f)
        h.thud(0.8f)
        fx.burst(Offset(0f, -s.r * 0.3f), 18, s.r * 1.8f, life = 0.9f, gravity = s.r * 1.2f, color = GOLD)
        fx.burst(Offset(0f, -s.r * 0.3f), 18, s.r * 1.8f, life = 0.9f, gravity = s.r * 1.2f, color = NITRO_BLUE)
        fx.burst(Offset(0f, -s.r * 0.3f), 18, s.r * 1.8f, life = 0.9f, gravity = s.r * 1.2f, color = Color(0xFFFF4FA3))
        fx.burst(Offset(0f, -s.r * 0.3f), 18, s.r * 1.8f, life = 0.9f, gravity = s.r * 1.2f, color = Color.White)
        popup(if (s.pos == 1) "1st PLACE!" else "FINISH · P${s.pos}", 1)
    }

    fun timeUp() {
        s.phase = 3
        s.phaseT = 0f
        endDrift(false)
        s.touching = false
        s.nitroT = 0f
        s.boostT = 0f
        sfx.play(Snd.BeepHi, 0.8f, rate = 0.6f)
        h.thud(0.7f)
        popup("TIME UP", 2)
    }

    fun garageStep(dt: Float) {
        s.v += (2.6f - s.v) * min(1f, dt)
        s.pz += s.v * dt
        if (s.pz > (RSTAGE - 120) * RSEG) s.pz = RSTART * RSEG
        s.px -= s.px * min(1f, dt * 3f)
        s.pvx = 0f
        s.slide.step(dt)
        s.rpm += (0.16f + 0.03f * sin(s.time * 7f) - s.rpm) * min(1f, dt * 6f)
    }

    fun countdownStep(dt: Float) {
        val n = 3 - (s.phaseT / 0.8f).toInt()
        if (n >= 1 && n != s.count.intValue) {
            s.count.intValue = n
            sfx.play(Snd.BeepLo, 0.8f)
            h.tick(0.6f)
        }
        s.rpm += (0.3f + 0.35f * (0.5f + 0.5f * sin(s.time * 11f)) - s.rpm) * min(1f, dt * 8f)
        s.tiltZero += (s.tilt - s.tiltZero) * min(1f, dt * 4f)
        if (s.phaseT >= 2.4f) {
            s.phase = 2
            s.phaseT = 0f
            s.count.intValue = 0
            sfx.play(Snd.BeepHi, 0.9f)
            h.click(0.9f)
            popup(if (stats.rushSteer.intValue == 1) "TILT WRIST TO STEER" else "TURN BEZEL TO STEER", 0)
        }
    }

    fun raceStep(dt: Float) {
        val spec = spec()
        s.raceT += dt
        s.timeLeft -= dt
        if (s.count.intValue == 0 && s.phaseT > 0.9f) s.count.intValue = -1
        val sec = ceil(s.timeLeft).toInt().coerceAtLeast(0)
        if (sec != s.timeShown.intValue) {
            s.timeShown.intValue = sec
            if (sec in 1..9) {
                sfx.play(Snd.BeepLo, 0.45f, rate = 1.25f)
                h.tick(0.4f)
            }
        }
        if (s.timeLeft <= 0f) {
            timeUp()
            return
        }

        val seg = (s.pz / RSEG).toInt()
        val cv = RushTrack.curveAt(seg)
        val spinning = s.spinT > 0f
        if (spinning) {
            s.spinT -= dt
            if (s.spinT <= 0f) s.lane = rLaneOf(s.px)
        }
        if (!s.hintBend && abs(cv) > 0.003f && s.raceT > 4f) {
            s.hintBend = true
            popup("HOLD SCREEN = DRIFT", 0)
        }

        // drift: keep a finger on the screen through a bend; the boost fires as you come out
        val inBend = abs(cv) > 0.0015f
        val wantDrift = s.touching && s.time - s.touchT > 0.16f && s.v > 6f && !spinning && inBend
        if (wantDrift && !s.drifting) {
            s.drifting = true
            s.driftT = 0f
            s.driftTier = 0
            s.driftDir = sign(cv)
            h.tick(0.5f)
        } else if (!wantDrift && s.drifting) {
            endDrift(!spinning)
        }
        if (s.drifting) {
            s.driftT += dt
            val tier = if (s.driftT > 1.8f) 2 else if (s.driftT > 0.8f) 1 else 0
            if (tier > s.driftTier) {
                s.driftTier = tier
                h.click(0.6f)
                sfx.play(Snd.Blip, 0.6f, rate = 1.2f + tier * 0.3f)
            }
            if (s.nitroT <= 0f) s.nitro = (s.nitro + 0.12f * dt * spec.nitro).coerceAtMost(1f)
            h.tick(0.18f, 130L)
        }
        s.driftAngle += ((if (s.drifting) s.driftDir * 14f else 0f) - s.driftAngle) * min(1f, dt * 8f)

        // speed
        val boosting = s.nitroT > 0f
        if (boosting) {
            s.nitroT -= dt
            h.tick(0.16f, 110L)
        }
        if (s.boostT > 0f) s.boostT -= dt
        val offroad = abs(s.px) > 1.08f
        var target = spec.top
        if (boosting) target *= 1.4f else if (s.boostT > 0f) target *= 1.22f
        if (!s.drifting) target *= 1f - ((abs(cv) - 0.0025f) * 100f).coerceIn(0f, 0.15f)
        if (offroad) target *= 0.55f
        if (spinning) target *= 0.25f
        val rate = if (target < s.v) 1.4f else spec.accel * (if (boosting || s.boostT > 0f) 2.6f else 1f)
        s.v += (target - s.v) * min(1f, rate * dt)

        // steering: one bezel notch = one lane (see OnBezel); tilt places the car directly
        val targetX = if (stats.rushSteer.intValue == 1) {
            var tl = (s.tilt - s.tiltZero) / 3f
            if (abs(tl) < 0.06f) tl = 0f
            tl.coerceIn(-1f, 1f) * 0.75f
        } else {
            rLaneX(s.lane)
        }
        if (!spinning) {
            val k = 150f * spec.grip
            s.pvx += (k * (targetX - s.px) - 2f * sqrt(k) * s.pvx) * dt
        } else {
            s.pvx -= s.pvx * min(1f, 2.5f * dt)
        }
        s.px += s.pvx * dt
        if (s.px > 1.35f) {
            s.px = 1.35f
            if (s.pvx > 0f) s.pvx = 0f
        }
        if (s.px < -1.35f) {
            s.px = -1.35f
            if (s.pvx < 0f) s.pvx = 0f
        }
        if (abs(s.px) > 0.98f && s.v > 3f) h.tick(if (offroad) 0.3f else 0.22f, 70L)

        updateGear(dt, spec.top)
        s.pz += s.v * dt

        if (!boosting) s.nitro = (s.nitro + 0.015f * dt * spec.nitro).coerceAtMost(1f)
        if (s.nitro >= 1f && !s.nitroFullShown && !boosting) {
            s.nitroFullShown = true
            popup("NITRO READY · TAP", 1)
            sfx.play(Snd.Chime, 0.6f, rate = 1.4f)
            h.click(0.6f)
        }

        updateCars(dt)
        collide()
        spawnTraffic(dt)

        var p = 1
        for (rv in s.rivals) if (rv.z > s.pz) p++
        if (p != s.pos) {
            if (p < s.pos) {
                popup("▲ P$p", 1)
                sfx.play(Snd.Chime, 0.7f, rate = 1.25f)
                h.click(0.6f)
            }
            s.pos = p
            s.posShown.intValue = p
        }

        s.comboT += dt
        if (s.comboT > 3f) s.combo = 0

        // tyre smoke, drift sparks, off-road dust
        s.smokeT -= dt
        if (s.smokeT <= 0f && (s.drifting || s.spinT > 0f || (offroad && s.v > 4f))) {
            s.smokeT = 0.045f
            val wx = s.pScrW * 0.38f
            val col = if (offroad) s.pal.groundA else Color(0xFFEDEDF5)
            puff(s.pScrX - wx, s.pScrY - s.pScrW * 0.04f, col, s.pScrW * 0.08f)
            puff(s.pScrX + wx, s.pScrY - s.pScrW * 0.04f, col, s.pScrW * 0.08f)
            if (s.drifting && s.driftTier > 0) {
                val sc = if (s.driftTier == 2) Color(0xFFFF9A3C) else Color(0xFF4FD6FF)
                fx.burst(Offset(s.pScrX - wx - s.cxs, s.pScrY - s.cys), 3, s.r * 0.9f, dirX = -0.6f, dirY = 1f, spread = 1.4f, life = 0.25f, color = sc)
                fx.burst(Offset(s.pScrX + wx - s.cxs, s.pScrY - s.cys), 3, s.r * 0.9f, dirX = 0.6f, dirY = 1f, spread = 1.4f, life = 0.25f, color = sc)
            }
        }

        if (s.nextGate <= 4 && s.pz >= RushTrack.gates[s.nextGate] * RSEG) {
            if (s.nextGate == 4) finish() else checkpoint()
        }
    }

    fun endStep(dt: Float) {
        val spec = spec()
        val target = if (s.phase == 4) spec.top * 0.6f else 0f
        s.v += (target - s.v) * min(1f, 1.1f * dt)
        val lx = rLaneX(rLaneOf(s.px))
        s.px += (lx - s.px) * min(1f, 2f * dt)
        s.pvx = 0f
        s.spinT = max(0f, s.spinT - dt)
        s.driftAngle -= s.driftAngle * min(1f, dt * 6f)
        s.pz += s.v * dt
        updateGear(dt, spec.top)
        updateCars(dt)
        if (s.phaseT > 1.7f && s.screen.intValue != 2) s.screen.intValue = 2
    }

    OnBezel { dir ->
        when (s.phase) {
            0 -> switchCar(dir)
            2 -> {
                if (s.spinT <= 0f && stats.rushSteer.intValue == 0) {
                    val nl = (s.lane + dir).coerceIn(0, 2)
                    if (nl != s.lane) {
                        s.lane = nl
                        h.tick(0.35f, 25L)
                        sfx.play(Snd.Whoosh, 0.18f, rate = 1.7f, minGapMs = 60L)
                    } else {
                        h.tick(0.15f, 80L)
                    }
                }
            }
            3, 4 -> {
                if (s.screen.intValue == 2) toGarage()
            }
            else -> {}
        }
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        s.time += dt
        s.phaseT += dt
        // drop detail if the watch can't keep up
        s.dtAvg += (dt - s.dtAvg) * 0.05f
        if (s.dtAvg > 0.021f) {
            s.slowT += dt
            if (s.slowT > 1f && s.quality > 0) {
                s.quality--
                s.slowT = 0f
            }
        } else {
            s.slowT = 0f
        }

        when (s.phase) {
            0 -> garageStep(dt)
            1 -> countdownStep(dt)
            2 -> raceStep(dt)
            else -> endStep(dt)
        }

        // camera rides the road, banks into bends, pulls back at speed
        s.camY += (RushTrack.heightAtZ(s.pz) + RCAM_H - s.camY) * min(1f, dt * 9f)
        val cv = RushTrack.curveAt((s.pz / RSEG).toInt())
        val speedF = (s.v / 13f).coerceIn(0f, 1.3f)
        val focalT = 1f - 0.07f * min(speedF, 1f) - (if (s.nitroT > 0f || s.boostT > 0f) 0.06f else 0f)
        s.focal += (focalT - s.focal) * min(1f, dt * 3f)
        val bankT = (cv * (s.v / RSEG) * 9f + s.pvx * 1.4f + s.driftAngle * 0.12f).coerceIn(-6f, 6f)
        s.bank += (bankT - s.bank) * min(1f, dt * 4f)
        s.skyX -= cv * (s.v / RSEG) * dt * s.r * 2.2f
        val sunT = (-cv * (s.v / RSEG) * s.r * 1.1f).coerceIn(-s.r * 0.6f, s.r * 0.6f)
        s.sunShift += (sunT - s.sunShift) * min(1f, dt * 1.5f)
        val jig = (speedF - 0.75f).coerceAtLeast(0f) * 2.5f + (if (s.nitroT > 0f) 1.4f else 0f)
        s.jx = (Random.nextFloat() - 0.5f) * jig
        s.jy = (Random.nextFloat() - 0.5f) * jig

        val kmh = (s.v * 18f).toInt()
        if (abs(kmh - s.kmh.intValue) >= 2) s.kmh.intValue = kmh

        // engine, tyres, kerbs
        val engVol = when (s.phase) {
            0 -> 0.16f
            1 -> 0.38f
            2 -> 0.42f + if (s.nitroT > 0f) 0.1f else 0f
            else -> 0.42f * (s.v / 6f).coerceIn(0.15f, 1f)
        }
        sfx.setLoop(s.engine, engVol, 0.62f + s.rpm * 1.25f + if (s.nitroT > 0f) 0.08f else 0f)
        val scrT = if (s.phase == 2 && s.spinT > 0f) 0.6f else if (s.phase == 2 && s.drifting) 0.42f else 0f
        s.scrVol += (scrT - s.scrVol) * min(1f, dt * 12f)
        sfx.setLoop(s.screech, s.scrVol, 0.92f + 0.12f * sin(s.time * 3f))
        val rumT = if (s.phase == 2 && abs(s.px) > 0.98f && s.v > 3f) (if (abs(s.px) > 1.08f) 0.3f else 0.55f) else 0f
        s.rumVol += (rumT - s.rumVol) * min(1f, dt * 15f)
        sfx.setLoop(s.rumble, s.rumVol, 0.75f + s.v / 16f)

        var i = s.puffs.size - 1
        while (i >= 0) {
            val p = s.puffs[i]
            p.life -= dt
            if (p.life <= 0f) {
                s.puffs.removeAt(i)
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.rad += p.grow * dt
            }
            i--
        }
        if (s.popupT > 0f) {
            s.popupT -= dt
            if (s.popupT <= 0f) s.popup.value = ""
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
                    var dragged = false
                    trackTouches(
                        onDown = { p, _ ->
                            downX = p.x
                            downY = p.y
                            dragged = false
                            s.touching = true
                            s.touchT = s.time
                        },
                        onMove = { p, _ ->
                            if (abs(p.x - downX) > 14f || abs(p.y - downY) > 14f) dragged = true
                            if (s.phase == 0 && dragged && abs(p.x - downX) > s.r * 0.35f) {
                                switchCar(if (p.x < downX) 1 else -1)
                                downX = p.x
                            }
                        },
                        onUp = { p, _ ->
                            val held = s.time - s.touchT
                            when (s.phase) {
                                0 -> {
                                    if (!dragged && held < 0.4f && abs(p.y) < s.r * 0.45f) repaint()
                                }
                                2 -> {
                                    if (s.drifting) endDrift(true) else if (held < 0.22f) fireNitro()
                                }
                                3, 4 -> {
                                    if (s.screen.intValue == 2 && !dragged) startRace()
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
            if (s.r == 0f) s.r = r
            s.cxs = center.x
            s.cys = center.y
            val paint = PAINTS[paintIdx(s.car)]
            val accent = if (RUSH_CARS[s.car].style == 2 && paint != PAINTS[3] && paint != PAINTS[2]) PAINTS[3] else CARBON
            withTransform({
                rotate(s.bank, center)
                translate(s.jx, s.jy)
            }) {
                drawRushScene(s, paint, accent)
            }
            drawRushOverlay(s)
            if (s.phase == 0) {
                val gi = s.garageCar.intValue
                val g = RUSH_CARS[gi]
                val gp = PAINTS[paintIdx(gi)]
                val ga = if (g.style == 2 && gp != PAINTS[3] && gp != PAINTS[2]) PAINTS[3] else CARBON
                val gw = r * 0.9f * (g.width / 0.5f).coerceAtMost(1.1f)
                val gx = center.x + s.slide.value
                val gy = center.y + r * 0.3f
                drawOval(gp.copy(alpha = 0.18f), Offset(gx - gw * 0.8f, gy - gw * 0.12f), Size(gw * 1.6f, gw * 0.26f))
                rushCar(s.path, gx, gy, gw, g.style, gp, ga, 0f, Color.Black, 0.4f, 0f, Color.White, 0, Color.Transparent)
            }
        }
        RushHud(s, stats, onRace = { driveFromGarage() }, onSteer = { toggleSteer() })
    }
}

/** Sky, road, props, cars and smoke, in painter's order (far to near). */
private fun DrawScope.drawRushScene(s: RushState, paint: Color, accent: Color) {
    val r = s.r
    val wv = size.width
    val hv = size.height
    val cx = center.x
    val hy = center.y - r * 0.12f
    val segP = (s.pz / RSEG).toInt()

    // palette: crossfade two stage themes around each border
    val st = RushTrack.stageAt(segP)
    val inSt = segP - st * RSTAGE
    var ta = st
    var tb = st
    var tt = 0f
    if (inSt > RSTAGE - 60 && st < RSTAGES - 1) {
        tb = st + 1
        tt = (inSt - (RSTAGE - 60)) / 120f
    } else if (inSt < 60 && st > 0) {
        ta = st - 1
        tt = 0.5f + inSt / 120f
    }
    tt = tt * tt * (3f - 2f * tt)
    val pal = s.pal
    pal.set(RUSH_THEMES[ta], RUSH_THEMES[tb], tt)
    pal.stage = if (tt > 0.5f) tb else ta

    // ---- sky ----
    if (s.skyBrush == null || s.skyA != pal.skyTop || s.skyB != pal.skyMid || s.skyC != pal.skyLow) {
        s.skyBrush = Brush.verticalGradient(0f to pal.skyTop, 0.55f to pal.skyMid, 1f to pal.skyLow, startY = -hv * 0.1f, endY = hy)
        s.skyA = pal.skyTop
        s.skyB = pal.skyMid
        s.skyC = pal.skyLow
    }
    drawRect(s.skyBrush!!, Offset(-wv * 0.12f, -hv * 0.12f), Size(wv * 1.24f, hy + hv * 0.12f + 1f))
    if (pal.stars > 0.02f) {
        val span = wv * 1.3f
        for (k in 0 until 24) {
            val sx = ((rHash(k) * span + s.skyX * 0.08f) % span + span) % span - wv * 0.15f
            val sy = -hv * 0.05f + (hy + hv * 0.05f) * (0.05f + 0.75f * rHash(k + 99))
            val tw = 0.6f + 0.4f * sin(s.time * (1.5f + rHash(k + 7) * 3f) + k)
            val al = (pal.stars * tw * (0.35f + 0.5f * rHash(k + 50))).coerceIn(0f, 1f)
            drawCircle(Color.White.copy(alpha = al), 0.8f + 1.3f * rHash(k + 3), Offset(sx, sy))
        }
    }
    val sunR = r * pal.sunR
    val sun = Offset(cx + s.sunShift, hy - r * pal.sunY)
    if (sunR > 1f) {
        if (s.sunBrush == null || s.sunA != pal.sunTop || s.sunB != pal.sunLow || s.sunKeyY != sun.y + sunR) {
            s.sunBrush = Brush.verticalGradient(listOf(pal.sunTop, pal.sunLow), sun.y - sunR, sun.y + sunR)
            s.sunA = pal.sunTop
            s.sunB = pal.sunLow
            s.sunKeyY = sun.y + sunR
        }
        drawCircle(pal.sunTop.copy(alpha = 0.08f), sunR * 2.6f, sun)
        drawCircle(pal.sunLow.copy(alpha = 0.16f), sunR * 1.7f, sun)
        drawCircle(s.sunBrush!!, sunR, sun)
        if (pal.stripes > 0.02f) {
            for (k in 0 until 4) {
                val by = sun.y + sunR * (0.12f + k * 0.21f)
                val th = sunR * (0.045f + k * 0.035f)
                val dy = by - sun.y
                val half = sqrt((sunR * sunR - dy * dy).coerceAtLeast(0f))
                drawRect(pal.skyLow.copy(alpha = pal.stripes), Offset(sun.x - half, by), Size(half * 2f, th))
            }
        }
    }
    rushMountains(s.mPath, pal.styleA, pal.styleB, pal.styleT, 0, s.skyX * 0.45f, hy, r, r * 0.17f, pal.mtnFar)
    rushMountains(s.mPath, pal.styleA, pal.styleB, pal.styleT, 1, s.skyX * 0.9f, hy, r, r * 0.1f, pal.mtnNear)
    if (s.hazeBrush == null || s.hazeC != pal.fog) {
        s.hazeBrush = Brush.verticalGradient(listOf(pal.fog.copy(alpha = 0f), pal.fog), hy - r * 0.12f, hy)
        s.hazeC = pal.fog
    }
    drawRect(s.hazeBrush!!, Offset(-wv * 0.12f, hy - r * 0.12f), Size(wv * 1.24f, r * 0.12f))
    drawRect(pal.fog, Offset(-wv * 0.12f, hy), Size(wv * 1.24f, hv - hy + hv * 0.12f))

    // ---- project every segment edge ----
    val drawN = DRAW_N[s.quality]
    val focal = s.focal
    val camZ = s.pz - PLAYER_DZ
    val camX = if (s.phase == 0) 0f else s.px * 0.75f
    val camY = s.camY
    val baseIdx = floor(camZ / RSEG).toInt()
    val basePct = camZ / RSEG - baseIdx
    var off = 0f
    var dx = -RushTrack.curveAt(baseIdx) * basePct
    for (e in 0..drawN) {
        val dz = ((e - basePct) * RSEG).coerceAtLeast(0.06f)
        val sc = focal / dz
        val gi = baseIdx + e
        s.dzs[e] = dz
        s.offs[e] = off
        s.hws[e] = sc * r
        s.ys[e] = hy - (RushTrack.heightAt(gi) - camY) * sc * r
        s.xs[e] = cx + (off - camX) * sc * r
        off += dx
        dx += RushTrack.curveAt(gi)
    }

    // cars sorted far to near and bucketed per segment
    val cars = s.cars
    for (c in cars) {
        c.dz = c.z - camZ
        val f = c.dz / RSEG + basePct
        c.seg = if (c.dz < 0.3f) -1 else if (f >= drawN) drawN + 1 else f.toInt()
    }
    for (i in 1 until cars.size) {
        val c = cars[i]
        var j = i - 1
        while (j >= 0 && cars[j].dz < c.dz) {
            cars[j + 1] = cars[j]
            j--
        }
        cars[j + 1] = c
    }
    val pSeg = (PLAYER_DZ / RSEG + basePct).toInt()

    // tunnel mouth, when the camera is still outside it
    val eIn = RushTrack.TUNNEL_FROM - baseIdx
    val outside = eIn >= 1
    val clipMouth = outside && eIn <= drawN
    var oL = 0f
    var oT = 0f
    var oR = 0f
    var oB = 0f
    if (clipMouth) {
        oL = s.xs[eIn] - RTUN_W * s.hws[eIn]
        oR = s.xs[eIn] + RTUN_W * s.hws[eIn]
        oT = s.ys[eIn] - RTUN_H * s.hws[eIn]
        oB = s.ys[eIn]
    }

    var ci = 0
    while (ci < cars.size && cars[ci].seg >= drawN) ci++
    var playerDrawn = s.phase == 0
    for (e in drawN - 1 downTo 0) {
        val gi = baseIdx + e
        val y1 = s.ys[e]
        val y2 = s.ys[e + 1]
        val x1 = s.xs[e]
        val x2 = s.xs[e + 1]
        val w1 = s.hws[e]
        val w2 = s.hws[e + 1]
        val fogT = (e.toFloat() / drawN).let { it * it }
        val tun = RushTrack.inTunnel(gi)
        val fogC = if (tun) TUN_FOG else pal.fog
        val alt = (gi / 3) % 2 == 0
        if (y2 < y1 && y2 < hv && s.dzs[e + 1] > 0.08f) {
            drawRect(lerp(if (alt) pal.groundA else pal.groundB, pal.fog, fogT), Offset(-wv * 0.12f, y2), Size(wv * 1.24f, y1 - y2 + 1f))
            if (tun) rQuad(s.path, x1, y1, w1 * RTUN_W, x2, y2, w2 * RTUN_W, lerp(Color(0xFF1C1930), fogC, fogT))
            rQuad(s.path, x1, y1, w1 * 1.12f, x2, y2, w2 * 1.12f, lerp(if (alt) pal.rumbleA else pal.rumbleB, fogC, fogT))
            val lit = (gi / 5) % 2 == 0
            val road = if (tun) lerp(if (lit) pal.roadA else pal.roadB, Color.Black, if (lit) 0.12f else 0.4f) else if (alt) pal.roadA else pal.roadB
            rQuad(s.path, x1, y1, w1, x2, y2, w2, lerp(road, fogC, fogT))
            if ((gi / 2) % 2 == 0 && w1 > 4f) {
                val lc = lerp(pal.lane, fogC, fogT)
                rQuad(s.path, x1 - w1 / 3f, y1, w1 * 0.022f, x2 - w2 / 3f, y2, w2 * 0.022f, lc)
                rQuad(s.path, x1 + w1 / 3f, y1, w1 * 0.022f, x2 + w2 / 3f, y2, w2 * 0.022f, lc)
            }
            val gk = RushTrack.gateKind(gi)
            if (gk == 0 || gk == 2) {
                val xm = (x1 + x2) / 2f
                val ym = (y1 + y2) / 2f
                val wm = (w1 + w2) / 2f
                val wc = lerp(Color.White, fogC, fogT)
                for (k in 0 until 8) {
                    val a0 = -1f + k * 0.25f
                    val a1 = a0 + 0.25f
                    if (k % 2 == 0) rQuad4(s.path, xm + a0 * wm, ym, xm + a1 * wm, ym, x1 + a1 * w1, y1, x1 + a0 * w1, y1, wc)
                    else rQuad4(s.path, x2 + a0 * w2, y2, x2 + a1 * w2, y2, xm + a1 * wm, ym, xm + a0 * wm, ym, wc)
                }
            } else if (gk == 1) {
                val ym = y1 - (y1 - y2) * 0.45f
                val wm = w1 - (w1 - w2) * 0.45f
                val xm = x1 - (x1 - x2) * 0.45f
                rQuad(s.path, x1, y1, w1, xm, ym, wm, lerp(Color.White, fogC, fogT))
            }
            if (tun) {
                val c1 = y1 - RTUN_H * w1
                val c2 = y2 - RTUN_H * w2
                if (gi % 5 == 0) {
                    rQuad4(s.path, x2 - 0.22f * w2, c2, x2 + 0.22f * w2, c2, x1 + 0.22f * w1, c1, x1 - 0.22f * w1, c1, lerp(Color(0xFFFFC46B), fogC, fogT * 0.7f))
                }
                val m1 = y1 - 0.55f * w1
                val m2 = y2 - 0.55f * w2
                val lw = max(1f, 0.035f * w1)
                drawLine(lerp(Color(0xFF19E3FF), fogC, fogT), Offset(x2 - RTUN_W * w2, m2), Offset(x1 - RTUN_W * w1, m1), lw)
                drawLine(lerp(Color(0xFFFF2BD6), fogC, fogT), Offset(x2 + RTUN_W * w2, m2), Offset(x1 + RTUN_W * w1, m1), lw)
            }
        }

        // cars on this slice (and you, slotted in by depth)
        while (ci < cars.size) {
            val c = cars[ci]
            if (c.seg != e) break
            if (!playerDrawn && e == pSeg && c.dz < PLAYER_DZ) {
                drawRushPlayer(s, paint, accent, basePct, camX, camY, hy)
                playerDrawn = true
            }
            drawRushTraffic(s, c, basePct, camX, camY, hy, drawN)
            ci++
        }
        if (!playerDrawn && e == pSeg) {
            drawRushPlayer(s, paint, accent, basePct, camX, camY, hy)
            playerDrawn = true
        }

        if (s.dzs[e] > 0.25f) drawRushProps(s, gi, x1, y1, w1, fogT)

        if (RushTrack.tunnelEdge(gi) && e >= 1) {
            if (outside && e == eIn) {
                rushTunnelFacade(x1, y1, w1, fogT, pal.fog)
            } else if (!outside || e > eIn) {
                val wallC = lerp(if ((gi / 2) % 2 == 0) TUN_WALL_A else TUN_WALL_B, TUN_FOG, fogT)
                val ceilC = lerp(TUN_CEIL, TUN_FOG, fogT)
                val ceil = y1 - RTUN_H * w1
                val wl = x1 - RTUN_W * w1
                val wr = x1 + RTUN_W * w1
                if (clipMouth) {
                    clipRect(oL, oT, oR, oB) { rushTunnelRing(ceil, y1, wl, wr, wallC, ceilC) }
                } else {
                    rushTunnelRing(ceil, y1, wl, wr, wallC, ceilC)
                }
            }
        }
    }
    if (!playerDrawn) drawRushPlayer(s, paint, accent, basePct, camX, camY, hy)

    for (p in s.puffs) {
        val k = p.life / p.maxLife
        drawCircle(p.color.copy(alpha = 0.45f * k), p.rad, Offset(p.x, p.y))
    }
}

private fun DrawScope.drawRushProps(s: RushState, gi: Int, x: Float, y: Float, u: Float, fog: Float) {
    if (u < 2f) return
    if (gi >= RushTrack.TUNNEL_FROM - 6 && gi <= RushTrack.TUNNEL_TO + 2) return
    val fogC = s.pal.fog
    val gk = RushTrack.gateKind(gi)
    if (gk >= 0) rushGate(x, y, u, gk, fog, fogC, s.tp)
    val cv = RushTrack.curveAt(gi)
    if (abs(cv) > 0.0026f && gi % 8 == 0) {
        val dir = if (cv > 0f) 1f else -1f
        rushChevron(s.path, x - dir * 1.38f * u, y, u, dir, fog, fogC)
    }
    val thin = s.quality == 0 && (gi / 4) % 2 == 1
    when (RushTrack.stageAt(gi)) {
        0 -> {
            if (gi % 9 == 0) rushPalm(s.path, x - (1.75f + rHash(gi) * 0.7f) * u, y, u, fog, fogC, -0.4f - rHash(gi + 1) * 0.3f)
            if (gi % 9 == 4 && !thin) rushPalm(s.path, x + (1.75f + rHash(gi) * 0.7f) * u, y, u, fog, fogC, 0.4f + rHash(gi + 1) * 0.3f)
            if (gi % 150 == 75) rushBillboard(x + 2.3f * u, y, u, 0, fog, fogC, s.tp)
        }
        1 -> {
            if (gi % 10 == 0) {
                rushLamp(x - 1.32f * u, y, u, 1f, fog, fogC, SODIUM)
                rushLamp(x + 1.32f * u, y, u, -1f, fog, fogC, SODIUM)
            }
            if (gi % 6 == 3 && !thin) rushBuilding(x - (2.4f + rHash(gi) * 1.6f) * u, y, u, -1f, gi, fog, fogC)
            if (gi % 6 == 0) rushBuilding(x + (2.4f + rHash(gi + 5) * 1.6f) * u, y, u, 1f, gi + 7, fog, fogC)
            if (gi % 130 == 65) rushBillboard(x - 2.2f * u, y, u, 1, fog, fogC, s.tp)
        }
        2 -> {
            if (gi % 13 == 0) rushCactus(x + (if (rHash(gi) > 0.5f) 1f else -1f) * (1.7f + rHash(gi + 3) * 1.4f) * u, y, u, fog, fogC, rHash(gi + 9))
            if (gi % 19 == 7 && !thin) rushRock(s.path, x + (if (rHash(gi + 1) > 0.5f) 1f else -1f) * (1.8f + rHash(gi + 4) * 1.6f) * u, y, u, fog, fogC, rHash(gi + 2))
            if (gi % 16 == 5) rushPole(x + 1.65f * u, y, u, fog, fogC)
            if (gi % 170 == 85) rushBillboard(x - 2.3f * u, y, u, 2, fog, fogC, s.tp)
        }
        else -> {
            if (gi % 6 == 0) rushPine(s.path, x - (1.6f + rHash(gi) * 1.2f) * u, y, u, fog, fogC, rHash(gi + 1))
            if (gi % 6 == 3 && !thin) rushPine(s.path, x + (1.6f + rHash(gi) * 1.2f) * u, y, u, fog, fogC, rHash(gi + 2))
            if (gi % 11 == 5 && s.quality > 0) rushPine(s.path, x - (3.2f + rHash(gi) * 1.5f) * u, y, u, fog, fogC, rHash(gi + 3))
            if (gi % 160 == 80) rushBillboard(x + 2.3f * u, y, u, 3, fog, fogC, s.tp)
        }
    }
}

private fun DrawScope.drawRushPlayer(s: RushState, paint: Color, accent: Color, basePct: Float, camX: Float, camY: Float, hy: Float) {
    val spec = RUSH_CARS[s.car]
    val r = s.r
    val sc = s.focal / PLAYER_DZ
    val f = PLAYER_DZ / RSEG + basePct
    val e = f.toInt().coerceIn(0, RMAXDRAW - 1)
    val off = s.offs[e] + (s.offs[e + 1] - s.offs[e]) * (f - e)
    val x = center.x + (s.px + off - camX) * sc * r
    val y = hy - (RushTrack.heightAtZ(s.pz) - camY) * sc * r + sin(s.pz * 7f) * r * 0.002f * (s.v / 13f)
    val w = spec.width * sc * r
    s.pScrX = x
    s.pScrY = y
    s.pScrW = w
    var rot = s.driftAngle * 0.5f + (s.pvx * 3f).coerceIn(-6f, 6f)
    var sx = 1f
    if (s.spinT > 0f) {
        val ang = (1.1f - s.spinT) / 1.1f * TAU * s.spinDir
        sx = 0.55f + 0.45f * abs(cos(ang))
        rot = sin(ang) * 10f
    }
    val flame = if (s.nitroT > 0f || s.boostT > 0f) 0.8f + 0.2f * sin(s.time * 50f) else 0f
    val flameC = if (s.nitroT > 0f) NITRO_BLUE else Color(0xFFFF9A3C)
    val brake = if (s.drifting || s.spinT > 0f || s.phase == 3) 1f else 0f
    withTransform({
        rotate(rot, Offset(x, y - w * 0.25f))
        scale(sx, 1f, Offset(x, y))
    }) {
        rushCar(s.path, x, y, w, spec.style, paint, accent, 0f, Color.Black, brake, flame, flameC, 0, Color.Transparent)
    }
}

private fun DrawScope.drawRushTraffic(s: RushState, c: RushCar, basePct: Float, camX: Float, camY: Float, hy: Float, drawN: Int) {
    val r = s.r
    val dz = c.dz
    val sc = s.focal / dz
    val f = dz / RSEG + basePct
    val e = f.toInt().coerceIn(0, drawN - 1)
    val off = s.offs[e] + (s.offs[e + 1] - s.offs[e]) * (f - e)
    val x = center.x + (c.x + off - camX) * sc * r
    val y = hy - (RushTrack.heightAtZ(c.z) + c.lift - camY) * sc * r
    val w = c.w * sc * r
    val fog = (dz / (drawN * RSEG)).coerceIn(0f, 1f).let { it * it }
    val fogC = if (RushTrack.inTunnel((c.z / RSEG).toInt())) TUN_FOG else s.pal.fog
    val blink = if (c.changing && !c.smashed && (s.time * 4f).toInt() % 2 == 0) (if (c.targetX > c.x) 1 else -1) else 0
    val glow = if (c.kind == 1) c.glow else Color.Transparent
    if (c.spin != 0f) {
        withTransform({ rotate(c.spin * 57.3f, Offset(x, y - w * 0.3f)) }) {
            rushCar(s.path, x, y, w, c.style, c.body, CARBON, fog, fogC, 1f, 0f, Color.White, 0, glow)
        }
    } else {
        rushCar(s.path, x, y, w, c.style, c.body, CARBON, fog, fogC, c.brake, 0f, Color.White, blink, glow)
    }
}

/** Screen-space bits that don't bank with the world: speed streaks and the two rim gauges. */
private fun DrawScope.drawRushOverlay(s: RushState) {
    val r = s.r
    val hy = center.y - r * 0.12f
    if (s.phase == 2 && (s.nitroT > 0f || s.boostT > 0f)) {
        val vp = Offset(center.x, hy)
        for (k in 0 until 16) {
            val a = k * TAU / 16f + 0.2f
            val ph = (s.time * 3.2f + rHash(k)) % 1f
            val r1 = r * (0.4f + ph * 0.65f)
            val r2 = r1 + r * 0.2f
            drawLine(Color.White.copy(alpha = 0.32f * (1f - ph)), vp + Offset(cos(a) * r1, sin(a) * r1), vp + Offset(cos(a) * r2, sin(a) * r2), 2f, StrokeCap.Round)
        }
    }
    if (s.phase != 1 && s.phase != 2) return
    val gr = r * 0.95f
    val tl = center - Offset(gr, gr)
    val sz = Size(gr * 2f, gr * 2f)
    val stroke = Stroke(5f, cap = StrokeCap.Round)
    // race progress up the left rim, with checkpoint marks and the rivals
    val startZ = RSTART * RSEG
    val total = (RSTAGE * 4 - RSTART) * RSEG
    val prog = ((s.pz - startZ) / total).coerceIn(0f, 1f)
    drawArc(Color.White.copy(alpha = 0.22f), 120f, 120f, false, tl, sz, style = stroke)
    drawArc(Color.White, 120f, 120f * prog, false, tl, sz, style = stroke)
    for (k in 1..3) {
        val a = (120f + 120f * ((k * RSTAGE - RSTART) * RSEG) / total) * (TAU / 360f)
        drawCircle(Color(0xFF7FFFD4), 3.5f, center + Offset(cos(a) * gr, sin(a) * gr))
    }
    for (rv in s.rivals) {
        val pr = ((rv.z - startZ) / total).coerceIn(0f, 1f)
        val a = (120f + 120f * pr) * (TAU / 360f)
        drawCircle(rv.body, 3f, center + Offset(cos(a) * (gr - 9f), sin(a) * (gr - 9f)))
    }
    // nitro up the right rim
    val k = if (s.nitroT > 0f) s.nitroT / 3f else s.nitro
    val full = s.nitro >= 1f && s.nitroT <= 0f
    val nc = if (s.nitroT > 0f) NITRO_BLUE else if (full) lerp(NITRO_BLUE, Color.White, 0.5f + 0.5f * sin(s.time * 8f)) else Color(0xFF3FA9F5)
    drawArc(Color.White.copy(alpha = 0.22f), 60f, -120f, false, tl, sz, style = stroke)
    drawArc(nc, 60f, -120f * k, false, tl, sz, style = stroke)
}

@Composable
private fun RushBump(text: String, key: Any, color: Color, size: TextUnit, modifier: Modifier = Modifier, bump: Float = 1.3f) {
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
        style = TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = SHADOW),
    )
}

@Composable
private fun RushStat(label: String, v: Int) {
    Row(Modifier.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.width(30.dp), style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp, fontWeight = FontWeight.SemiBold, shadow = SHADOW))
        for (k in 0 until 5) {
            Box(
                Modifier
                    .padding(horizontal = 1.dp)
                    .size(width = 10.dp, height = 4.dp)
                    .background(if (k < v) GOLD else Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun BoxScope.RushHud(s: RushState, stats: Stats, onRace: () -> Unit, onSteer: () -> Unit) {
    when (s.screen.intValue) {
        0 -> {
            val gi = s.garageCar.intValue
            val g = RUSH_CARS[gi]
            val paint = ((stats.carPaint.intValue shr (gi * 4)) and 0xF) % PAINTS.size
            Column(Modifier.align(Alignment.TopCenter).padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("GARAGE", style = TextStyle(color = Color.White.copy(alpha = 0.75f), fontSize = 9.sp, textAlign = TextAlign.Center, shadow = SHADOW))
                RushBump(g.name, gi, Color.White, 17.sp)
                BasicText("${PAINT_NAMES[paint]} · tap car to paint", style = TextStyle(color = Color.White.copy(alpha = 0.8f), fontSize = 8.sp, textAlign = TextAlign.Center, shadow = SHADOW))
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                RushStat("SPD", g.sSpeed)
                RushStat("ACC", g.sAccel)
                RushStat("GRIP", g.sGrip)
                RushStat("NOS", g.sNitro)
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .pointerInput(Unit) { detectTapGestures { onSteer() } }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        BasicText(
                            if (stats.rushSteer.intValue == 1) "STEER: TILT" else "STEER: BEZEL",
                            style = TextStyle(color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Box(
                        Modifier
                            .background(GOLD, RoundedCornerShape(50))
                            .pointerInput(Unit) { detectTapGestures { onRace() } }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        BasicText("RACE", style = TextStyle(color = Color(0xFF15161C), fontSize = 11.sp, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
        1 -> {
            val sec = s.timeShown.intValue
            val warn = sec <= 10
            RushBump("$sec", if (warn) sec else -1, if (warn) WARN else Color.White, 20.sp, Modifier.align(Alignment.TopCenter).padding(top = 24.dp), bump = 1.25f)
            BasicText(
                "P${s.posShown.intValue} / ${RIVALS + 1}",
                Modifier.align(Alignment.TopCenter).padding(top = 50.dp),
                style = TextStyle(color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = SHADOW),
            )
            val pop = s.popup.value
            if (pop.isNotEmpty()) {
                val col = when (s.popupKind.intValue) { 1 -> GOLD; 2 -> WARN; else -> Color.White }
                RushBump(pop, s.popupKey.intValue, col, 12.sp, Modifier.align(Alignment.Center).offset(y = (-30).dp), bump = 1.4f)
            }
            val n = s.count.intValue
            if (n >= 0) {
                RushBump(if (n == 0) "GO!" else "$n", n, if (n == 0) Color(0xFF7CFF8A) else Color.White, 32.sp, Modifier.align(Alignment.Center).offset(y = (-18).dp), bump = 1.8f)
            }
            BasicText(
                "${s.kmh.intValue} km/h",
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                style = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, shadow = SHADOW),
            )
        }
        else -> {
            val finished = s.phase == 4
            Column(
                Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val title = if (!finished) "TIME UP" else when (s.finishPos) {
                    1 -> "1st PLACE!"
                    2 -> "2nd PLACE"
                    3 -> "3rd PLACE"
                    else -> "${s.finishPos}th PLACE"
                }
                BasicText(title, style = TextStyle(color = if (finished && s.finishPos == 1) GOLD else Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                val line = if (finished) {
                    "time ${rushTime((s.raceT * 10f).toInt())}" + if (s.newBest) " · NEW BEST" else " · best ${rushTime(stats.rushBestTime.intValue)}"
                } else {
                    "stage ${s.nextGate} of 4 · P${s.pos}"
                }
                BasicText(line, style = TextStyle(color = Palette.Soft, fontSize = 11.sp, textAlign = TextAlign.Center))
                BasicText("tap: race again · bezel: garage", style = TextStyle(color = Palette.Soft.copy(alpha = 0.7f), fontSize = 10.sp, textAlign = TextAlign.Center))
            }
        }
    }
}

package com.adityaarya.fidgetorb.games

import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.Haptics
import com.adityaarya.fidgetorb.core.KeepScreenOn
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Sfx
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val DEG = 0.017453292f
private const val TWO_PI = 6.2831853f
private val NV_SHADOW = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 5f)
private val NV_RED = Color(0xFFE53935)
private val NV_BLOOD = Color(0xFF8E0E0E)
private val NV_GOLD = Color(0xFFFFD166)
private val NV_BONE = Color(0xFFE8E2D0)
private val NV_RANKS = arrayOf("-", "C", "B", "A", "S")

/** All of Night Village's state and rules. The composable below only feeds it input and frames. */
private class NightGame(val w: NvWorld) {
    lateinit var h: Haptics
    lateinit var sfx: Sfx
    lateinit var stats: Stats

    val R = NvRender(w)
    val cache = NvCache()
    val paint = Paint().apply {
        color = android.graphics.Color.WHITE
        isAntiAlias = false
    }
    val addPaint = Paint().apply {
        color = android.graphics.Color.WHITE
        isAntiAlias = false
        blendMode = BlendMode.PLUS
    }
    val textPaint = Paint().apply {
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    val path = Path()
    var r = 0f

    // flow: 0 title, 1 walking, 2 encounter, 3 dead, 4 dawn
    var phase = 0
    var phaseT = 0f
    var time = 0f
    var hitStop = 0f

    // walking and camera
    var walked = 0f
    var zone = 0
    var px = 0f
    var pz = 0.6f
    var heading = 0f
    var yaw = 0f
    var yawT = 0f
    var lastTurn = -9f
    var bob = 0f
    var bobAmp = 0f
    var camRoll = 0f
    var eyeDrop = 0f
    var pitch = NV.PITCH
    var trauma = 0f
    var jx = 0f
    var jy = 0f

    // you
    var hp = NV.HP
    var iframes = 0f
    var hurtT = 0f
    var weapon = 0
    var hasShotgun = false
    var mag = NV.PISTOL_MAG
    var shellsMag = 0
    var shells = 0
    var reloadT = 0f
    var reloadDur = 1f
    var reloadQueued = -1f
    var cd = 0f
    var kick = 0f
    var slide = 0f
    var pumpT = 0f
    var switchT = 0f
    var aimX = 0f
    var aimY = 0f
    var aimHold = 0f
    var gunYaw = 0f
    var gunPitch = 0f
    var muzzleT = 0f
    var muzzleSx = 0f
    var muzzleSy = 0f
    var tracerT = 0f
    var tracerX = 0f
    var tracerY = 0f
    var markT = 0f
    var markX = 0f
    var markY = 0f
    var markHead = false

    // zone script
    var evIdx = 0
    var segT = 0f
    var clearT = -1f
    var zoneHurt = false
    var cpScore = 0
    var cpHp = NV.HP
    var cpShells = 0
    var cpShotgun = false
    var cpKills = 0
    var cpShots = 0
    var cpHits = 0
    var cpHeads = 0
    var boss: NvZombie? = null
    var bossDead = false
    var bossDeadT = 0f
    var minionT = 0f
    var seedN = 0

    val zombies = ArrayList<NvZombie>()
    val particles = ArrayList<NvParticle>()
    val decals = ArrayList<NvDecal>()
    val crates = ArrayList<NvCrate>()
    val floats = ArrayList<NvFloat>()
    val wisps = ArrayList<NvWisp>()
    val casings = ArrayList<FloatArray>()     // x, y, vx, vy, rot, life (screen space)
    val splats = ArrayList<FloatArray>()      // angle, dist, size, life, seed

    // score
    var score = 0
    var combo = 0
    var comboT = 0f
    var shots = 0
    var hits = 0
    var kills = 0
    var heads = 0

    // atmosphere
    var lightT = 9f
    var nextStrike = 14f
    var thunderT = -1f
    var thunderLoud = 1f
    var boltSeed = 0
    var rain = false
    var dawn = 0f
    var beatT = 0f
    var beat2 = -1f
    var drone = 0
    var stepPhase = 0f
    var threat = 99f

    // tips
    var tipShot = false
    var tipHead = false
    var tipReload = false
    var tipTurn = false
    var tipCrate = false

    // UI
    val screen = mutableIntStateOf(0)
    val scoreShown = mutableIntStateOf(0)
    val comboShown = mutableIntStateOf(0)
    val banner = mutableStateOf("")
    val bannerSub = mutableStateOf("")
    val bannerKey = mutableIntStateOf(0)
    var bannerT = 0f
    val popup = mutableStateOf("")
    val popupKind = mutableIntStateOf(0)
    val popupKey = mutableIntStateOf(0)
    var popupT = 0f
    var resultTitle = ""
    var resultLine = ""
    var resultRank = 0
    var newBest = false

    fun rnd() = Random.nextFloat()

    // ------------------------------------------------------------------ messages and juice

    fun popupMsg(text: String, kind: Int = 0, dur: Float = 1.7f) {
        popup.value = text
        popupKind.intValue = kind
        popupKey.intValue++
        popupT = dur
    }

    fun bannerMsg(title: String, sub: String) {
        banner.value = title
        bannerSub.value = sub
        bannerKey.intValue++
        bannerT = 2.6f
    }

    fun addTrauma(x: Float) {
        trauma = min(1f, trauma + x)
    }

    fun particle(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float,
                 cr: Float, cg: Float, cb: Float, grav: Float = 9f, glow: Boolean = false) {
        if (particles.size >= 170) return
        particles.add(NvParticle(x, y, z, vx, vy, vz, life, life, size, cr, cg, cb, grav, glow))
    }

    fun blood(x: Float, y: Float, z: Float, dx: Float, dz: Float, n: Int, power: Float) {
        for (k in 0 until n) {
            val sp = power * (0.4f + rnd() * 0.9f)
            particle(
                x, y, z,
                dx * sp + (rnd() - 0.5f) * 1.6f, 0.6f + rnd() * 2.2f * power, dz * sp + (rnd() - 0.5f) * 1.6f,
                0.5f + rnd() * 0.5f, 0.03f + rnd() * 0.04f, 0.42f + rnd() * 0.1f, 0.02f, 0.02f,
            )
        }
    }

    fun dust(x: Float, y: Float, z: Float, n: Int, dark: Boolean = false) {
        for (k in 0 until n) {
            val c = if (dark) 0.10f else 0.22f
            particle(
                x, y, z, (rnd() - 0.5f) * 1.6f, 0.4f + rnd() * 1.4f, (rnd() - 0.5f) * 1.6f,
                0.5f + rnd() * 0.5f, 0.04f + rnd() * 0.05f, c * 1.1f, c * 0.95f, c * 0.8f, 4f,
            )
        }
    }

    fun sparks(x: Float, y: Float, z: Float, n: Int) {
        for (k in 0 until n) {
            particle(
                x, y, z, (rnd() - 0.5f) * 4f, rnd() * 3f, (rnd() - 0.5f) * 4f,
                0.18f + rnd() * 0.15f, 0.02f, 1f, 0.75f, 0.35f, 6f, glow = true,
            )
        }
    }

    fun spawnWisp(near: Boolean) {
        val a = yaw + (rnd() - 0.5f) * (if (near) 2.2f else 1.4f)
        val d = if (near) 3f + rnd() * 12f else 9f + rnd() * 8f
        val wp = NvWisp(px + sin(a) * d, 0.35f + rnd() * 0.5f, pz + cos(a) * d, 1.0f + rnd() * 1.2f, rnd() * 10f)
        wp.vx = (rnd() - 0.5f) * 0.35f
        wp.vz = (rnd() - 0.5f) * 0.35f
        wisps.add(wp)
    }

    fun aliveCount(): Int {
        var n = 0
        for (z in zombies) if (z.alive) n++
        return n
    }

    // ------------------------------------------------------------------ spawning

    fun spawnZombie(type: Int, x: Float, z: Float): NvZombie {
        val zb = NvZombie(type, x, z, seedN++)
        zb.yaw = atan2(px - x, pz - z)
        zb.ph = rnd() * TWO_PI
        if (type == ZW) zb.speed *= 0.85f + rnd() * 0.3f
        if (type == ZC) {
            zb.state = ST_RISE
            zb.y = -0.85f
        }
        zb.groanT = 0.5f + rnd() * 2.5f
        if (w.inside(x, z, 0.05f) >= 0) zb.ghost = true
        zombies.add(zb)
        val d = hypot(x - px, z - pz)
        val vol = (1.1f - d / 18f).coerceIn(0.25f, 1f)
        when (type) {
            ZR -> sfx.play(Snd.Scream, vol, rate = 0.95f + rnd() * 0.15f)
            ZB -> {
                sfx.play(Snd.Roar, 0.95f, rate = 0.9f)
                sfx.play(Snd.Sting, 0.7f)
                addTrauma(0.25f)
                h.thud(0.7f)
            }
            ZX -> {
                sfx.play(Snd.Roar, 1f, rate = 0.7f)
                addTrauma(0.5f)
                h.thud(1f)
                boss = zb
                minionT = 5f
                bannerMsg("THE BUTCHER", "shoot the glowing heart")
            }
            ZC -> sfx.play(Snd.Groan2, vol * 0.8f, rate = 0.8f)
            else -> sfx.play(if (rnd() < 0.5f) Snd.Groan1 else Snd.Groan2, vol * 0.85f, rate = 0.9f + rnd() * 0.2f)
        }
        // teach turning the first time something comes from behind
        val rel = abs(nvAngleDiff(atan2(x - px, z - pz), yaw))
        if (!tipTurn && rel > 100f * DEG && phase == 2) {
            tipTurn = true
            popupMsg("BEHIND YOU!\nturn the bezel", 2, 2.4f)
        }
        return zb
    }

    fun spawnCrate(kind: Int, x: Float, z: Float) {
        crates.add(NvCrate(kind, x, z))
        if (!tipCrate) {
            tipCrate = true
            popupMsg(if (kind == EV_HEALTH) "SHOOT THE CRATE\nfor health" else "SHOOT THE CRATE", 1, 2.2f)
        }
    }

    fun strike(loud: Float) {
        lightT = 0f
        boltSeed = Random.nextInt(100000)
        thunderT = 0.35f + rnd() * 0.8f
        thunderLoud = loud
        h.tick(0.4f)
    }

    fun fireEvent(type: Int, a: Float, b: Float) {
        when {
            type >= EV_ABS -> spawnZombie(type - EV_ABS, a, b)
            type in ZW..ZX -> {
                val wa = heading + a * DEG
                spawnZombie(type, px + sin(wa) * b, pz + cos(wa) * b)
            }
            type == EV_HEALTH || type == EV_SHELLS -> {
                val wa = heading + a * DEG
                spawnCrate(type, px + sin(wa) * b, pz + cos(wa) * b)
            }
            type == EV_LIGHTNING -> strike(1f)
            type == EV_BELL -> {
                sfx.play(Snd.Bell, 1f)
                addTrauma(0.12f)
                h.click(0.5f)
            }
            type == EV_RAIN -> rain = true
            type == EV_STING -> {
                sfx.play(Snd.Sting, 0.8f)
                h.click(0.6f)
            }
            else -> {}
        }
    }

    // ------------------------------------------------------------------ you get hurt

    fun hurtPlayer(dmg: Float, from: NvZombie) {
        if (iframes > 0f || phase != 2) return
        hp -= dmg
        iframes = NV.IFRAMES
        hurtT = 1f
        zoneHurt = true
        combo = 0
        comboT = 0f
        addTrauma(0.6f)
        h.thud(1f)
        sfx.play(Snd.Hurt, 1f, rate = 0.9f + rnd() * 0.15f)
        val rel = nvAngleDiff(atan2(from.x - px, from.z - pz), yaw)
        for (k in 0 until 3 + Random.nextInt(3)) {
            splats.add(floatArrayOf(rel - 1.5708f + (rnd() - 0.5f) * 1.6f, 0.55f + rnd() * 0.35f, 0.12f + rnd() * 0.16f, 1f, rnd() * 100f))
        }
        while (splats.size > 14) splats.removeAt(0)
        if (hp <= 0f) die()
    }

    fun die() {
        hp = 0f
        phase = 3
        phaseT = 0f
        sfx.play(Snd.Sting, 1f, rate = 0.7f)
        h.thud(1f)
        popup.value = ""
        banner.value = ""
    }

    // ------------------------------------------------------------------ shooting

    fun victory() {
        phase = 4
        phaseT = 0f
        val acc = if (shots > 0) hits.toFloat() / shots else 0f
        resultRank = when {
            score >= 22000 && acc >= 0.7f -> 4
            score >= 15000 -> 3
            score >= 9000 -> 2
            else -> 1
        }
        newBest = score > stats.nightBest.intValue
        if (newBest) stats.nightBest.intValue = score
        if (resultRank > stats.nightRank.intValue) stats.nightRank.intValue = resultRank
        stats.save()
        resultTitle = "YOU SURVIVED"
        resultLine = "$score pts · ${(acc * 100).toInt()}% acc · $heads headshots"
        for (z in zombies) {
            if (z.alive) {
                z.state = ST_DYING
                z.fallV = 0.5f
            }
        }
        banner.value = ""
        popup.value = ""
        rain = false
    }

    fun kill(z: NvZombie, head: Boolean, shotgun: Boolean) {
        z.state = ST_DYING
        z.st = 0f
        z.fall = 0f
        z.fallV = if (shotgun) 2.4f else 0.8f + rnd() * 0.6f
        z.fallDir = if (z.type == ZC) 0f else 1f
        z.arm = 0f
        if (head) {
            z.headless = true
            z.neckBleed = 0.8f
            blood(z.hwx, z.hwy, z.hwz, sin(yaw), cos(yaw), 16, 1.6f)
        }
        val dx = z.x - px
        val dz = z.z - pz
        val d = max(0.3f, hypot(dx, dz))
        z.kbx = dx / d * (if (shotgun) 3.2f else 1.0f)
        z.kbz = dz / d * (if (shotgun) 3.2f else 1.0f)
        kills++
        if (head) heads++
        combo = if (comboT > 0f) combo + 1 else 1
        comboT = NV.COMBO_WINDOW
        val mult = min(5, combo)
        val pts = (NV.Z_POINTS[z.type] * mult * (if (head) 1.5f else 1f)).toInt()
        score += pts
        floats.add(NvFloat("+$pts", z.hwx, z.hwy + 0.3f, z.hwz, if (head) 0xFFFFD166.toInt() else 0xFFFFFFFF.toInt()))
        hitStop = NV.HITSTOP * (if (head || z.type >= ZB) 1.6f else 1f)
        if (head) {
            popupMsg(if (combo >= 3) "HEADSHOT x$mult" else "HEADSHOT!", 1, 0.9f)
        } else if (combo >= 3) {
            popupMsg("COMBO x$mult", 1, 0.8f)
        }
        h.click(0.85f)
        if (z.type == ZB) {
            sfx.play(Snd.Roar, 0.7f, rate = 0.6f)
            addTrauma(0.35f)
            h.thud(0.9f)
        }
        if (z.type == ZX) {
            boss = null
            bossDead = true
            bossDeadT = 0f
            addTrauma(0.9f)
            h.thud(1f)
            sfx.play(Snd.Roar, 1f, rate = 0.55f)
            sfx.play(Snd.Bell, 1f, rate = 0.9f)
            strike(1f)
            for (k in 0 until 3) blood(z.cwx, z.cwy, z.cwz, sin(yaw), cos(yaw), 20, 2f)
        }
    }

    fun damage(z: NvZombie, base: Float, head: Boolean, heart: Boolean, shotgun: Boolean) {
        hits++
        val dmg = when {
            heart -> base * 3f
            head -> if (NV.Z_HEAD_DMG[z.type] >= 99f) 99f else NV.Z_HEAD_DMG[z.type] * base / NV.PISTOL_DMG
            else -> base
        }
        z.hp -= dmg
        z.flash = 0.09f
        val bx = if (head) z.hwx else z.cwx
        val by = if (head) z.hwy else z.cwy
        val bz = if (head) z.hwz else z.cwz
        blood(bx, by, bz, sin(yaw), cos(yaw), if (shotgun) 14 else 8, if (shotgun) 1.6f else 1f)
        sfx.play(if (head || heart) Snd.Headshot else Snd.Splat, 0.9f, rate = 0.9f + rnd() * 0.2f, minGapMs = 25L)
        h.tick(0.6f)
        if (!tipHead && !head && z.type <= ZC) {
            tipHead = true
            popupMsg("AIM FOR THE HEAD", 1, 1.8f)
        }
        if (z.hp <= 0f) {
            kill(z, head, shotgun)
            return
        }
        val dx = z.x - px
        val dz = z.z - pz
        val d = max(0.3f, hypot(dx, dz))
        val push = when {
            z.type == ZX -> 0.3f
            z.type == ZB -> if (shotgun) 1.6f else 0.4f
            shotgun -> 3.0f
            else -> 1.2f
        }
        z.kbx += dx / d * push
        z.kbz += dz / d * push
        val canStagger = z.type <= ZC || (z.type == ZB && (head || shotgun))
        if (canStagger && z.state != ST_RISE) {
            z.state = ST_STAGGER
            z.st = 0f
        }
        if (z.type == ZX) {
            if (heart && (z.state == ST_CHARGE || z.state == ST_TELL)) {
                z.chargeHits += dmg
                if (z.chargeHits >= 8f) {
                    z.state = ST_STAGGER
                    z.st = -1.4f
                    z.chargeT = NV.BOSS_CHARGE_EVERY
                    z.chargeHits = 0f
                    sfx.play(Snd.Roar, 0.9f, rate = 1.25f)
                    popupMsg("STAGGERED!", 1, 1.2f)
                    addTrauma(0.3f)
                }
            }
            if (!z.enraged && z.hp < z.maxHp * 0.5f) {
                z.enraged = true
                z.speed *= 1.35f
                strike(1f)
                sfx.play(Snd.Roar, 1f, rate = 0.8f)
                popupMsg("HE'S ENRAGED!", 2, 1.6f)
                addTrauma(0.4f)
            }
        }
    }

    fun openCrate(c: NvCrate) {
        crates.remove(c)
        sfx.play(Snd.Crate, 1f)
        h.click(0.7f)
        for (k in 0 until 14) {
            particle(c.x, 0.35f, c.z, (rnd() - 0.5f) * 3.5f, 1f + rnd() * 2.5f, (rnd() - 0.5f) * 3.5f,
                0.7f + rnd() * 0.4f, 0.04f + rnd() * 0.05f, 0.42f, 0.30f, 0.16f, 9f)
        }
        if (c.kind == EV_HEALTH) {
            hp = min(NV.HP, hp + NV.HEAL)
            popupMsg("+${NV.HEAL.toInt()} HEALTH", 1, 1.4f)
            sfx.play(Snd.Chime, 0.7f)
        } else {
            shells += NV.SHELLS_PER_CRATE
            if (!hasShotgun) {
                hasShotgun = true
                weapon = 1
                shellsMag = 0
                switchT = 0.35f
                reloadQueued = 0.4f
                popupMsg("SHOTGUN!\nswipe up to switch", 1, 2.6f)
            } else {
                popupMsg("+${NV.SHELLS_PER_CRATE} SHELLS", 1, 1.4f)
            }
        }
    }

    /** Bullet that hit no zombie: kick up dirt where it lands, or sparks off a wall. */
    fun miss(tx: Float, ty: Float) {
        R.rayDir(tx, ty)
        val dx = R.qx
        val dy = R.qy
        val dz = R.qz
        val ey = R.ey
        var best = 40f
        var wall = false
        if (dy < -0.01f) best = min(best, -ey / dy)
        for (i in 0 until w.ncol) {
            var t0 = 0f
            var t1 = best
            var ok = true
            for (axis in 0 until 3) {
                val o: Float
                val d: Float
                val lo: Float
                val hi: Float
                when (axis) {
                    0 -> { o = R.ex; d = dx; lo = w.colX0[i]; hi = w.colX1[i] }
                    1 -> { o = ey; d = dy; lo = 0f; hi = w.colH[i] }
                    else -> { o = R.ez; d = dz; lo = w.colZ0[i]; hi = w.colZ1[i] }
                }
                if (abs(d) < 1e-6f) {
                    if (o < lo || o > hi) ok = false
                } else {
                    var a = (lo - o) / d
                    var b = (hi - o) / d
                    if (a > b) {
                        val t = a
                        a = b
                        b = t
                    }
                    t0 = max(t0, a)
                    t1 = min(t1, b)
                }
                if (!ok || t0 > t1) {
                    ok = false
                    break
                }
            }
            if (ok && t0 < best) {
                best = t0
                wall = true
            }
        }
        if (best < 35f) {
            val hx = R.ex + dx * best
            val hy = ey + dy * best
            val hz = R.ez + dz * best
            if (wall) sparks(hx, hy, hz, 6) else dust(hx, hy + 0.05f, hz, 6)
            if (wall) dust(hx, hy, hz, 3, dark = true)
        }
    }

    fun startReload() {
        if (reloadT > 0f || switchT > 0f) return
        if (weapon == 0) {
            if (mag >= NV.PISTOL_MAG) return
            reloadDur = NV.PISTOL_RELOAD
        } else {
            if (shellsMag >= NV.SHOT_MAG || shells <= 0) return
            reloadDur = NV.SHOT_RELOAD
        }
        reloadT = reloadDur
        sfx.play(Snd.Reload, 0.9f)
        h.tick(0.4f)
        tipReload = true
    }

    fun switchWeapon() {
        if (!hasShotgun) {
            popupMsg("NO SHOTGUN YET", 0, 1.1f)
            h.tick(0.3f)
            return
        }
        if (weapon == 0 && shellsMag <= 0 && shells <= 0) {
            popupMsg("NO SHELLS", 2, 1.1f)
            h.tick(0.3f)
            return
        }
        weapon = 1 - weapon
        switchT = 0.35f
        reloadT = 0f
        sfx.play(if (weapon == 1) Snd.Pump else Snd.Reload, 0.8f)
        h.click(0.45f)
        if (weapon == 1 && shellsMag == 0) reloadQueued = 0.4f
    }

    private fun segDist(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 < 1e-4f) 0f else (((x - ax) * dx + (y - ay) * dy) / l2).coerceIn(0f, 1f)
        return hypot(x - (ax + dx * t), y - (ay + dy * t))
    }

    fun fire(tx: Float, ty: Float) {
        if (phase != 1 && phase != 2) return
        if (reloadT > 0f || cd > 0f || switchT > 0f) return
        val sg = weapon == 1
        if ((sg && shellsMag <= 0) || (!sg && mag <= 0)) {
            sfx.play(Snd.DryFire, 0.9f)
            h.tick(0.35f)
            cd = 0.2f
            if (sg && shells <= 0) {
                weapon = 0
                switchT = 0.35f
                popupMsg("OUT OF SHELLS", 2, 1.1f)
            } else {
                startReload()
            }
            return
        }
        if (sg) shellsMag-- else mag--
        cd = if (sg) NV.SHOT_CD else NV.PISTOL_CD
        shots++
        aimX = tx
        aimY = ty
        aimHold = 1.3f
        kick = 1f
        slide = 1f
        muzzleT = 0.06f
        tracerT = 0.06f
        tracerX = tx
        tracerY = ty
        if (sg) {
            sfx.play(Snd.Shotgun, 1f, rate = 0.95f + rnd() * 0.1f, minGapMs = 0L)
            pumpT = 0.55f
            addTrauma(0.32f)
            h.thud(0.85f)
        } else {
            sfx.play(Snd.Pistol, 0.95f, rate = 0.95f + rnd() * 0.1f, minGapMs = 0L)
            addTrauma(0.1f)
            h.click(0.65f)
            casings.add(floatArrayOf(r * 0.38f, r * 0.42f, r * (0.9f + rnd() * 0.5f), -r * (1.6f + rnd() * 0.6f), rnd() * 6f, 0.7f))
        }
        tipShot = true
        // what did it hit?
        if (!sg) {
            var best: NvZombie? = null
            var bestHead = false
            var bestHeart = false
            var bestDepth = 1e9f
            for (z in zombies) {
                if (!z.alive || !z.vis) continue
                var hitHead = false
                var hitHeart = false
                var hit = false
                if (z.type == ZX && z.heartR > 0f && hypot(tx - z.heartX, ty - z.heartY) < z.heartR * 1.6f + 8f) {
                    hit = true
                    hitHeart = true
                } else if (!z.headless && hypot(tx - z.hsx, ty - z.hsy) < z.hsr * 1.35f + 9f) {
                    hit = true
                    hitHead = true
                } else if (segDist(tx, ty, z.b1x, z.b1y, z.b2x, z.b2y) < z.bsr * 1.3f + 8f) {
                    hit = true
                }
                if (hit && z.depth < bestDepth) {
                    best = z
                    bestDepth = z.depth
                    bestHead = hitHead
                    bestHeart = hitHeart
                }
            }
            var crate: NvCrate? = null
            for (c in crates) {
                if (c.vis && hypot(tx - c.sx, ty - c.sy) < c.sr * 1.4f + 8f) crate = c
            }
            if (best == null && crate == null) {
                // a fingertip covers a lot of a watch screen: a near miss still lands on the closest body
                var gap = 0.17f * r
                for (z in zombies) {
                    if (!z.alive || !z.vis) continue
                    val d = segDist(tx, ty, z.b1x, z.b1y, z.b2x, z.b2y) - z.bsr
                    if (d < gap) {
                        gap = d
                        best = z
                        bestDepth = z.depth
                    }
                }
            }
            val b = best
            if (crate != null && (b == null || crate.depth < bestDepth)) {
                openCrate(crate)
            } else if (b != null) {
                markT = 0.2f
                markX = tx
                markY = ty
                markHead = bestHead || bestHeart
                damage(b, NV.PISTOL_DMG, bestHead, bestHeart, false)
            } else {
                miss(tx, ty)
            }
        } else {
            val r0 = NV.SHOT_SPREAD * r
            var any = false
            for (i in zombies.indices.reversed()) {
                val z = zombies[i]
                if (!z.alive || !z.vis) continue
                val dh = if (z.headless) 1e9f else hypot(tx - z.hsx, ty - z.hsy)
                val db = segDist(tx, ty, z.b1x, z.b1y, z.b2x, z.b2y)
                val heart = z.type == ZX && z.heartR > 0f && hypot(tx - z.heartX, ty - z.heartY) < r0 * 0.6f + z.heartR
                if (dh < r0 + z.hsr || db < r0 + z.bsr || heart) {
                    any = true
                    val fall = (1.4f - z.depth / 9f).coerceIn(0.35f, 1.2f)
                    val head = !heart && dh < r0 * 0.5f + z.hsr
                    damage(z, NV.SHOT_DMG * fall, head, heart, true)
                }
            }
            for (i in crates.indices.reversed()) {
                val c = crates[i]
                if (c.vis && hypot(tx - c.sx, ty - c.sy) < r0 + c.sr) {
                    openCrate(c)
                    any = true
                }
            }
            if (any) {
                markT = 0.2f
                markX = tx
                markY = ty
                markHead = false
            } else {
                miss(tx, ty)
                miss(tx + r0 * 0.5f, ty + r0 * 0.3f)
            }
        }
        if (!sg && mag == 2 && !tipReload) {
            tipReload = true
            popupMsg("SWIPE DOWN\nto reload", 0, 1.8f)
        }
        if (!sg && mag == 0) reloadQueued = 0.18f
        if (sg && shellsMag == 0 && shells > 0) reloadQueued = 0.5f
    }

    // ------------------------------------------------------------------ flow

    fun startZone() {
        phase = 2
        phaseT = 0f
        evIdx = 0
        segT = 0f
        clearT = -1f
        zoneHurt = false
        NvPath.at(NV_ZONES[zone].s)
        heading = NvPath.heading
        cpScore = score
        cpHp = hp
        cpShells = shells
        cpShotgun = hasShotgun
        cpKills = kills
        cpShots = shots
        cpHits = hits
        cpHeads = heads
        bannerMsg(NV_ZONES[zone].name, "${zone + 1} / ${NV_ZONES.size}")
        sfx.play(Snd.Sting, 0.55f, rate = 1.1f)
        if (zone == 0) popupMsg("TAP A ZOMBIE\nto shoot", 0, 3f)
    }

    fun zoneClear() {
        clearT = 0f
        var bonus = NV.ZONE_BONUS
        var line = "ZONE CLEAR +${NV.ZONE_BONUS}"
        if (!zoneHurt) {
            bonus += NV.CLEAN_BONUS
            line = "UNTOUCHED +${NV.ZONE_BONUS + NV.CLEAN_BONUS}"
        }
        score += bonus
        popupMsg(line, 1, 1.8f)
        sfx.play(Snd.Chime, 0.8f)
        h.click(0.5f)
        crates.clear()
    }

    fun clearWorld() {
        zombies.clear()
        particles.clear()
        crates.clear()
        floats.clear()
        casings.clear()
        splats.clear()
        boss = null
        bossDead = false
        bossDeadT = 0f
    }

    fun resetRun() {
        clearWorld()
        decals.clear()
        hp = NV.HP
        weapon = 0
        hasShotgun = false
        mag = NV.PISTOL_MAG
        shellsMag = 0
        shells = 0
        reloadT = 0f
        reloadQueued = -1f
        score = 0
        combo = 0
        comboT = 0f
        shots = 0
        hits = 0
        kills = 0
        heads = 0
        dawn = 0f
        rain = false
        tipShot = false
        tipHead = false
        tipReload = false
        tipTurn = false
        tipCrate = false
    }

    fun startGame() {
        resetRun()
        zone = 0
        walked = 0f
        phase = 1
        phaseT = 0f
        camRoll = 0f
        eyeDrop = 0f
        screen.intValue = 1
        sfx.play(Snd.UiOpen, 0.6f)
        h.click(0.6f)
        nextStrike = 6f
    }

    fun retryZone() {
        clearWorld()
        score = cpScore
        hp = max(cpHp, 60f)
        shells = cpShells
        hasShotgun = cpShotgun
        kills = cpKills
        shots = cpShots
        hits = cpHits
        heads = cpHeads
        weapon = 0
        mag = NV.PISTOL_MAG
        shellsMag = 0
        reloadT = 0f
        reloadQueued = -1f
        combo = 0
        comboT = 0f
        camRoll = 0f
        eyeDrop = 0f
        iframes = 1f
        NvPath.at(NV_ZONES[zone].s)
        walked = NV_ZONES[zone].s
        px = NvPath.x
        pz = NvPath.z
        yaw = NvPath.heading
        yawT = yaw
        screen.intValue = 1
        h.click(0.6f)
        startZone()
    }

    fun toTitle() {
        resetRun()
        phase = 0
        phaseT = 0f
        px = 0f
        pz = 0.6f
        yaw = 0f
        yawT = 0f
        camRoll = 0f
        eyeDrop = 0f
        screen.intValue = 0
        popup.value = ""
        banner.value = ""
        h.click(0.5f)
        sfx.play(Snd.UiTick, 0.6f)
    }

    // ------------------------------------------------------------------ simulation

    fun updateScript(dt: Float) {
        val zn = NV_ZONES[zone]
        val ev = zn.ev
        if (clearT >= 0f) {
            clearT += dt
            if (clearT > 1.9f) {
                if (zone < NV_ZONES.size - 1) {
                    zone++
                    phase = 1
                    phaseT = 0f
                } else {
                    victory()
                }
            }
            return
        }
        segT += dt
        while (evIdx * 4 < ev.size) {
            val o = evIdx * 4
            val type = ev[o + 1].toInt()
            if (type == EV_WAIT) {
                if (aliveCount() > 0) break
                evIdx++
                segT = -0.9f
                continue
            }
            if (segT < ev[o]) break
            fireEvent(type, ev[o + 2], ev[o + 3])
            evIdx++
        }
        // the butcher keeps calling for help
        val b = boss
        if (b != null && b.alive) {
            minionT -= dt
            if (minionT <= 0f) {
                minionT = if (b.enraged) NV.BOSS_MINION_EVERY * 0.7f else NV.BOSS_MINION_EVERY
                if (aliveCount() < 4) {
                    val angs = floatArrayOf(-62f, 64f, 150f, -150f, 178f)
                    val a = heading + angs[Random.nextInt(angs.size)] * DEG
                    spawnZombie(if (rnd() < 0.3f && b.enraged) ZR else ZW, px + sin(a) * 10f, pz + cos(a) * 10f)
                }
            }
        }
        if (bossDead) {
            bossDeadT += dt
            if (bossDeadT > 2.4f) victory()
            return
        }
        if (evIdx * 4 >= ev.size && aliveCount() == 0 && zone < NV_ZONES.size - 1) zoneClear()
    }

    fun updateZombies(dt: Float) {
        threat = 99f
        for (i in zombies.indices) {
            val z = zombies[i]
            if (z.flash > 0f) z.flash -= dt
            // knockback slide
            if (z.kbx != 0f || z.kbz != 0f) {
                z.x += z.kbx * dt
                z.z += z.kbz * dt
                val k = max(0f, 1f - dt * 7f)
                z.kbx *= k
                z.kbz *= k
                if (abs(z.kbx) + abs(z.kbz) < 0.02f) {
                    z.kbx = 0f
                    z.kbz = 0f
                }
            }
            if (z.state == ST_DEAD) {
                z.deadT += dt
                continue
            }
            if (z.state == ST_DYING) {
                if (z.neckBleed > 0f) {
                    z.neckBleed -= dt
                    if (rnd() < 0.7f) {
                        particle(z.hwx, z.hwy, z.hwz, (rnd() - 0.5f) * 0.6f, 1.6f + rnd() * 1.4f, (rnd() - 0.5f) * 0.6f,
                            0.6f, 0.035f, 0.45f, 0.02f, 0.02f)
                    }
                }
                z.fallV += dt * 7f
                z.fall += z.fallV * dt
                if (z.fall >= 1.5708f) {
                    z.fall = 1.5708f
                    z.state = ST_DEAD
                    sfx.play(Snd.Thud, 0.5f, rate = 0.7f)
                    dust(z.x, 0.1f, z.z, 4, dark = true)
                    if (!z.pooled) {
                        z.pooled = true
                        val back = if (z.type == ZC) 0.4f else 1.0f * z.scale
                        val bx = z.x - sin(z.yaw) * back * 0.8f
                        val bz = z.z - cos(z.yaw) * back * 0.8f
                        decals.add(NvDecal(bx, bz, 0.55f + 0.35f * z.scale, seedN++))
                        while (decals.size > 12) decals.removeAt(0)
                    }
                }
                continue
            }
            val dx = px - z.x
            val dz = pz - z.z
            val dist = max(0.01f, hypot(dx, dz))
            z.dist = dist
            if (dist < threat) threat = dist
            val want = atan2(dx, dz)
            z.yaw += nvAngleDiff(want, z.yaw) * min(1f, dt * (if (z.state == ST_CHARGE) 2f else 5f))
            val reach = NV.Z_REACH[z.type]
            z.st += dt
            when (z.state) {
                ST_RISE -> {
                    z.y += dt * 0.6f
                    if (rnd() < 0.5f) dust(z.x + (rnd() - 0.5f) * 0.8f, 0.05f, z.z + (rnd() - 0.5f) * 0.8f, 1, dark = true)
                    if (z.y >= 0f) {
                        z.y = 0f
                        z.state = ST_WALK
                        z.st = 0f
                    }
                }
                ST_WALK -> {
                    val sp = z.speed
                    if (dist > reach) {
                        val stepLen = min(sp * dt, dist - reach * 0.9f)
                        z.x += dx / dist * stepLen
                        z.z += dz / dist * stepLen
                        z.ph += dt * sp * (if (z.type == ZR) 4.2f else 3.4f) / z.scale
                    } else {
                        z.state = ST_WINDUP
                        z.st = 0f
                        sfx.play(if (rnd() < 0.5f) Snd.Groan1 else Snd.Groan2, 0.9f, rate = 1.1f)
                    }
                    if (z.type == ZX) {
                        z.chargeT -= dt
                        if (z.chargeT <= 0f && dist > 4.5f) {
                            z.state = ST_TELL
                            z.st = 0f
                            z.chargeHits = 0f
                            sfx.play(Snd.Roar, 1f, rate = 1.1f)
                            popupMsg("HE'S CHARGING!\nshoot the heart", 2, 1.4f)
                            h.click(0.8f)
                        }
                    }
                    z.arm = max(0f, z.arm - dt * 3f)
                }
                ST_WINDUP -> {
                    val wind = if (z.type == ZX) NV.WINDUP * 1.6f else NV.WINDUP
                    z.arm = min(1f, z.st / (wind * 0.6f))
                    z.jaw = 0.5f
                    if (z.st >= wind) {
                        if (dist < reach + 0.5f) {
                            sfx.play(Snd.Swipe, 0.9f)
                            hurtPlayer(NV.Z_DMG[z.type], z)
                        }
                        z.state = ST_COOL
                        z.st = 0f
                    }
                }
                ST_COOL -> {
                    z.arm = max(0f, z.arm - dt * 3f)
                    z.jaw = 0.2f
                    if (z.st >= NV.ATTACK_CD) {
                        z.state = ST_WALK
                        z.st = 0f
                    }
                }
                ST_STAGGER -> {
                    z.arm = max(0f, z.arm - dt * 5f)
                    if (z.st >= NV.STAGGER) {
                        z.state = ST_WALK
                        z.st = 0f
                    }
                }
                ST_TELL -> {
                    z.jaw = 0.7f
                    z.arm = 0.6f
                    if (z.st >= 0.95f) {
                        z.state = ST_CHARGE
                        z.st = 0f
                        h.click(0.7f)
                    }
                }
                ST_CHARGE -> {
                    val stepLen = min(NV.BOSS_CHARGE_SPEED * dt, dist - reach * 0.9f)
                    z.x += dx / dist * stepLen
                    z.z += dz / dist * stepLen
                    z.ph += dt * 9f
                    if (rnd() < 0.4f) dust(z.x, 0.05f, z.z, 1)
                    if (dist <= reach + 0.1f || z.st > 3f) {
                        if (dist <= reach + 0.4f) {
                            sfx.play(Snd.Swipe, 1f, rate = 0.8f)
                            hurtPlayer(NV.Z_DMG[z.type] * 1.2f, z)
                        }
                        z.state = ST_COOL
                        z.st = -0.5f
                        z.chargeT = NV.BOSS_CHARGE_EVERY * (if (z.enraged) 0.7f else 1f)
                    }
                }
                else -> {}
            }
            // groans
            z.groanT -= dt
            if (z.groanT <= 0f) {
                z.groanT = 3f + rnd() * 4.5f
                val vol = (1.1f - dist / 16f).coerceIn(0.15f, 0.9f)
                val snd = if (z.type == ZR) Snd.Scream else if (rnd() < 0.5f) Snd.Groan1 else Snd.Groan2
                sfx.play(snd, vol * (if (z.type == ZR) 0.5f else 1f), rate = if (z.type >= ZB) 0.7f else 0.9f + rnd() * 0.25f)
                z.jaw = 0.55f
            } else if (z.state == ST_WALK) {
                z.jaw = 0.2f + 0.3f * max(0f, sin(time * 6f + z.seed))
            }
        }
        // keep them apart and out of buildings
        for (i in zombies.indices) {
            val a = zombies[i]
            if (!a.alive || a.state == ST_RISE) continue
            for (j in i + 1 until zombies.size) {
                val b = zombies[j]
                if (!b.alive || b.state == ST_RISE) continue
                val dx = b.x - a.x
                val dz = b.z - a.z
                val minD = 0.32f * (a.scale + b.scale) + 0.15f
                val d2 = dx * dx + dz * dz
                if (d2 < minD * minD && d2 > 1e-6f) {
                    val d = sqrt(d2)
                    val push = (minD - d) * 0.5f
                    a.x -= dx / d * push
                    a.z -= dz / d * push
                    b.x += dx / d * push
                    b.z += dz / d * push
                }
            }
            if (a.ghost) {
                if (w.inside(a.x, a.z, 0.15f) < 0) a.ghost = false
            } else {
                val ci = w.inside(a.x, a.z, 0.3f)
                if (ci >= 0) {
                    val l = a.x - (w.colX0[ci] - 0.3f)
                    val rr = (w.colX1[ci] + 0.3f) - a.x
                    val bt = a.z - (w.colZ0[ci] - 0.3f)
                    val tp = (w.colZ1[ci] + 0.3f) - a.z
                    val m = min(min(l, rr), min(bt, tp))
                    when (m) {
                        l -> a.x -= l
                        rr -> a.x += rr
                        bt -> a.z -= bt
                        else -> a.z += tp
                    }
                }
            }
            // never step into the camera
            val dx = a.x - px
            val dz = a.z - pz
            val d = hypot(dx, dz)
            val minP = NV.Z_REACH[a.type] * 0.82f
            if (d < minP && d > 1e-3f) {
                a.x = px + dx / d * minP
                a.z = pz + dz / d * minP
            }
        }
        // corpses fade away after a while to keep things light
        for (i in zombies.indices.reversed()) {
            val z = zombies[i]
            if (z.state == ST_DEAD && (z.deadT > 14f || hypot(z.x - px, z.z - pz) > 26f)) zombies.removeAt(i)
        }
    }

    fun updateParticles(dt: Float) {
        for (i in particles.indices.reversed()) {
            val p = particles[i]
            p.life -= dt
            if (p.life <= 0f) {
                particles.removeAt(i)
                continue
            }
            p.vy -= p.grav * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            if (p.y < 0.02f) {
                p.y = 0.02f
                p.vy *= -0.15f
                p.vx *= 0.4f
                p.vz *= 0.4f
                if (!p.glow && p.grav > 5f) p.life = min(p.life, 0.25f)
            }
        }
        for (d in decals) if (d.rad < d.maxR) d.rad = min(d.maxR, d.rad + dt * 0.5f)
        for (i in floats.indices.reversed()) {
            val f = floats[i]
            f.t += dt
            if (f.t > 1.1f) floats.removeAt(i)
        }
        // fog drifts and gets recycled around you
        for (i in wisps.indices.reversed()) {
            val wp = wisps[i]
            wp.x += wp.vx * dt
            wp.z += wp.vz * dt
            val dx = wp.x - px
            val dz = wp.z - pz
            val fwd = dx * sin(yaw) + dz * cos(yaw)
            if (dx * dx + dz * dz > 22f * 22f || fwd < -2f) {
                wisps.removeAt(i)
                spawnWisp(false)
            }
        }
        while (wisps.size < 9) spawnWisp(true)
    }

    fun step(dtRaw: Float) {
        time += dtRaw
        var dt = dtRaw
        if (hitStop > 0f) {
            hitStop -= dtRaw
            dt = 0f
        }
        phaseT += dtRaw

        // lamp flicker (lamp 4 is the broken one)
        for (l in 0 until w.nl) {
            var f = 0.93f + 0.07f * sin(time * (5f + l) + l * 1.7f) * sin(time * 13.7f + l)
            if (l == 4) {
                val s = sin(time * 2.3f) + sin(time * 7.1f) * 0.5f
                if (s > 0.9f) f = 0.12f + 0.2f * rnd()
            }
            R.flick[l] = f
        }
        // lightning and thunder
        lightT += dtRaw
        if (phase == 0 || phase == 1 || phase == 2) {
            nextStrike -= dtRaw
            if (nextStrike <= 0f) {
                nextStrike = 22f + rnd() * 20f
                if (phase == 0 || zone >= 1) strike(0.7f)
            }
        }
        if (thunderT > 0f) {
            thunderT -= dtRaw
            if (thunderT <= 0f) {
                sfx.play(Snd.Thunder, 0.75f * thunderLoud, rate = 0.85f + rnd() * 0.2f)
                addTrauma(0.15f * thunderLoud)
                h.thud(0.35f * thunderLoud)
            }
        }

        when (phase) {
            0 -> {
                px = 0f
                pz = 0.6f
                yaw = sin(time * 0.17f) * 0.12f
                bobAmp = 0f
            }
            1 -> {
                val stop = NV_ZONES[zone].s
                val remain = stop - walked
                val sp = NV.WALK * min(1f, 0.3f + remain / 2.2f)
                walked = min(stop, walked + sp * dt)
                NvPath.at(walked)
                px = NvPath.x
                pz = NvPath.z
                NvPath.at(min(NvPath.length - 0.01f, walked + 3.5f))
                val look = atan2(NvPath.x - px, NvPath.z - pz)
                if (time - lastTurn > 1.2f) yawT += nvAngleDiff(look, yawT) * min(1f, dt * 2.5f)
                bobAmp += (1f - bobAmp) * min(1f, dt * 4f)
                val before = sin(stepPhase)
                stepPhase += dt * 8.2f * (sp / NV.WALK)
                if (before < 0f && sin(stepPhase) >= 0f || before > 0f && sin(stepPhase) <= 0f) {
                    sfx.play(Snd.Step, 0.45f, rate = 0.9f + rnd() * 0.2f)
                }
                if (walked >= stop - 0.001f) startZone()
            }
            2 -> {
                bobAmp += (0f - bobAmp) * min(1f, dt * 4f)
                updateScript(dt)
            }
            3 -> {
                eyeDrop += (1.25f - eyeDrop) * min(1f, dtRaw * 2.2f)
                camRoll += (72f - camRoll) * min(1f, dtRaw * 2f)
                if (phaseT > 1.6f && screen.intValue != 2) {
                    screen.intValue = 2
                }
            }
            4 -> {
                dawn = min(1f, dawn + dtRaw * 0.16f)
                yawT += nvAngleDiff(1.2f, yawT) * min(1f, dtRaw * 0.6f)
                if (phaseT > 2.5f && screen.intValue != 3) {
                    screen.intValue = 3
                    sfx.play(Snd.Dawn, 1f)
                }
            }
        }
        yaw += nvAngleDiff(yawT, yaw) * min(1f, dtRaw * 11f)
        updateZombies(dt)
        updateParticles(dt)

        // weapon
        if (cd > 0f) cd -= dtRaw
        if (iframes > 0f) iframes -= dtRaw
        if (hurtT > 0f) hurtT -= dtRaw * 1.2f
        if (muzzleT > 0f) muzzleT -= dtRaw
        if (tracerT > 0f) tracerT -= dtRaw
        if (markT > 0f) markT -= dtRaw
        kick = max(0f, kick - dtRaw * 7f)
        slide = max(0f, slide - dtRaw * 14f)
        if (switchT > 0f) switchT -= dtRaw
        if (pumpT > 0f) {
            val before = pumpT
            pumpT -= dtRaw
            if (before > 0.3f && pumpT <= 0.3f) {
                sfx.play(Snd.Pump, 0.85f)
                h.tick(0.4f)
            }
        }
        if (reloadQueued > 0f) {
            reloadQueued -= dtRaw
            if (reloadQueued <= 0f) {
                reloadQueued = -1f
                startReload()
            }
        }
        if (reloadT > 0f) {
            reloadT -= dtRaw
            if (reloadT <= 0f) {
                reloadT = 0f
                if (weapon == 0) {
                    mag = NV.PISTOL_MAG
                    sfx.play(Snd.Click, 0.8f, rate = 0.8f)
                } else {
                    val take = min(NV.SHOT_MAG - shellsMag, shells)
                    shellsMag += take
                    shells -= take
                    sfx.play(Snd.Pump, 0.85f)
                }
                h.tick(0.45f)
            }
        }
        if (aimHold > 0f) aimHold -= dtRaw
        else {
            aimX *= max(0f, 1f - dtRaw * 2.5f)
            aimY *= max(0f, 1f - dtRaw * 2.5f)
        }
        for (i in casings.indices.reversed()) {
            val c = casings[i]
            c[3] += r * 4.2f * dtRaw
            c[0] += c[2] * dtRaw
            c[1] += c[3] * dtRaw
            c[4] += dtRaw * 18f
            c[5] -= dtRaw
            if (c[5] <= 0f) casings.removeAt(i)
        }
        for (i in splats.indices.reversed()) {
            val sp = splats[i]
            sp[3] -= dtRaw * 0.45f
            if (sp[3] <= 0f) splats.removeAt(i)
        }
        if (comboT > 0f) {
            comboT -= dt
            if (comboT <= 0f) combo = 0
        }

        // heartbeat on your wrist when something is close (or you're nearly dead)
        val near = threat < 4.5f && phase == 2
        if (near || (hp < 35f && phase == 2)) {
            val k = if (near) (1f - (threat - 1f) / 3.5f).coerceIn(0f, 1f) else 0.2f
            val bpm = 72f + 80f * max(k, if (hp < 35f) 0.45f else 0f)
            beatT -= dtRaw
            if (beatT <= 0f) {
                beatT = 60f / bpm
                h.click(0.45f + 0.4f * k, 0L)
                sfx.play(Snd.Heart, 0.35f + 0.45f * k, minGapMs = 0L)
                beat2 = 0.17f
            }
        }
        if (beat2 > 0f) {
            beat2 -= dtRaw
            if (beat2 <= 0f) h.tick(0.5f, 0L)
        }

        // camera shake
        trauma = max(0f, trauma - dtRaw * NV.TRAUMA_DECAY)
        val sh = NV.SHAKE_PX * trauma * trauma * (r / 200f)
        jx = (rnd() * 2f - 1f) * sh
        jy = (rnd() * 2f - 1f) * sh

        // ambience
        val droneVol = when (phase) {
            0 -> 0.22f
            4 -> 0.12f * (1f - dawn)
            else -> if (boss != null) 0.5f else if (phase == 2) 0.4f else 0.3f
        }
        sfx.setLoop(drone, droneVol, if (boss != null) 0.85f else 1f)

        // UI timers
        if (score != scoreShown.intValue) scoreShown.intValue = score
        val cs = if (comboT > 0f) combo else 0
        if (cs != comboShown.intValue) comboShown.intValue = cs
        if (popupT > 0f) {
            popupT -= dtRaw
            if (popupT <= 0f) popup.value = ""
        }
        if (bannerT > 0f) {
            bannerT -= dtRaw
            if (bannerT <= 0f) {
                banner.value = ""
                bannerSub.value = ""
            }
        }
    }

    // ------------------------------------------------------------------ drawing

    fun DrawScope.drawNight() {
        if (r != size.minDimension / 2f) {
            r = size.minDimension / 2f
            R.setScreen(size.width, size.height)
        }
        // camera
        val bobY = sin(stepPhase) * 0.035f * bobAmp
        val bobX = cos(stepPhase * 0.5f) * 0.03f * bobAmp
        val eyeY = NV.EYE + bobY - eyeDrop
        val pt = pitch - kick * 0.025f + (if (phase == 3) eyeDrop * 0.15f else 0f)
        R.setCamera(px + cos(yaw) * bobX, eyeY, pz - sin(yaw) * bobX, yaw, pt)
        // torch follows the aim
        R.rayDir(aimX * 0.85f, aimY * 0.85f)
        R.tdx = R.qx
        R.tdy = R.qy
        R.tdz = R.qz
        R.tpx = R.ex + R.rtX * 0.17f - R.upX * 0.2f + R.fwX * 0.25f
        R.tpy = R.ey - R.upY * 0.2f + R.fwY * 0.25f
        R.tpz = R.ez + R.rtZ * 0.17f - R.upZ * 0.2f + R.fwZ * 0.25f
        R.torchI = NV.TORCH * (if (phase == 3) 0.6f else 1f) * (0.97f + 0.03f * sin(time * 31f))
        R.mfI = if (muzzleT > 0f) (muzzleT / 0.06f) * (if (weapon == 1) 3.2f else 2.2f) else 0f
        R.mfx = R.ex + R.fwX * 0.6f + R.rtX * 0.1f
        R.mfy = R.ey + R.fwY * 0.6f - 0.12f
        R.mfz = R.ez + R.fwZ * 0.6f + R.rtZ * 0.1f
        var lit = 0f
        if (lightT < 0.11f) lit = 1f - lightT / 0.11f
        else if (lightT in 0.16f..0.32f) lit = 0.8f * (1f - (lightT - 0.16f) / 0.16f)
        else if (lightT < 1.2f) lit = 0.08f * (1f - lightT / 1.2f)
        R.lightning = lit
        R.dawn = dawn
        R.fogK = NV.FOG * (1f - 0.45f * dawn)
        R.fogR = 0.020f + 0.25f * dawn
        R.fogG = 0.025f + 0.17f * dawn
        R.fogB = 0.042f + 0.16f * dawn

        // build the frame
        R.begin()
        R.groundPass()
        for (d in decals) R.decal(d)
        for (z in zombies) {
            if (z.state == ST_RISE && z.y < -0.3f) continue
            val a = if (z.state == ST_DEAD) 0.35f else 0.5f
            R.blob(z.x, z.z, 0.42f * z.scale * (if (z.type == ZC || z.state == ST_DEAD) 1.5f else 1f), a)
        }
        R.staticPass()
        for (z in zombies) R.zombie(z, time)
        for (c in crates) R.crate(c)
        for (p in particles) R.particle(p)
        for (wp in wisps) R.wisp(wp, time)
        R.objs.finish()
        R.staticGlows(time)
        for (z in zombies) {
            if (!z.alive || z.headless || !z.vis) continue
            val eyeC = if (z.type == ZW || z.type == ZC) 1f else 0f
            val boost = if (z.type == ZX && z.state == ST_TELL) 2f else 1f
            R.glowAt(z.hwx + sin(z.yaw) * 0.14f * z.scale, z.hwy + 0.02f, z.hwz + cos(z.yaw) * 0.14f * z.scale,
                0.2f * z.scale * boost, 0.35f * boost, (0.08f + 0.22f * eyeC) * boost, 0.04f, true)
            if (z.type == ZX && z.heartR > 0f) {
                val pulse = 0.7f + 0.3f * sin(time * 9f)
                R.glowScreen(R.cx + z.heartX, R.cy + z.heartY, z.heartR * 4f, 0.55f * pulse, 0.05f, 0.03f)
            }
        }
        for (c in crates) {
            if (c.vis) {
                val pulse = 0.6f + 0.4f * sin(time * 5f)
                if (c.kind == EV_HEALTH) R.glowAt(c.x, 0.85f + 0.06f * sin(time * 3f), c.z, 0.55f, 0.1f * pulse, 0.42f * pulse, 0.18f * pulse, false)
                else R.glowAt(c.x, 0.85f + 0.06f * sin(time * 3f), c.z, 0.55f, 0.45f * pulse, 0.32f * pulse, 0.08f * pulse, false)
            }
        }

        val bolt = if (lightT < 0.2f) (1f - lightT / 0.2f).coerceIn(0f, 1f) else 0f
        withTransform({
            rotate(camRoll, center)
            translate(jx, jy)
        }) {
            nvSky(R, cache, time, bolt, boltSeed)
            nvDraw(R.ground, paint)
            nvDraw(R.objs, paint)
            nvDraw(R.glow, addPaint)
            if (rain) drawRain()
            if (tracerT > 0f) {
                drawLine(
                    Color(1f, 0.85f, 0.5f, (tracerT / 0.06f) * 0.7f),
                    Offset(R.cx + muzzleSx, R.cy + muzzleSy), Offset(R.cx + tracerX, R.cy + tracerY),
                    strokeWidth = if (weapon == 1) 2.4f else 1.4f, cap = StrokeCap.Round,
                )
            }
            drawFloats()
        }
        drawVignette()
        if (phase == 1 || phase == 2) drawGun()
        drawOverlay()
    }

    private fun DrawScope.drawRain() {
        val n = 46
        for (k in 0 until n) {
            val hx = ((k * 7919) % 1000) / 1000f
            val hy = ((k * 104729) % 1000) / 1000f
            val x = ((hx * size.width + time * 60f * (0.6f + hx)) % (size.width + 20f)) - 10f
            val y = ((hy * size.height + time * (720f + 300f * hy)) % (size.height + 40f)) - 20f
            drawLine(Color(0.7f, 0.75f, 0.85f, 0.16f), Offset(x, y), Offset(x - 4f, y + 16f), strokeWidth = 1f)
        }
    }

    private fun DrawScope.drawFloats() {
        textPaint.textSize = r * 0.1f
        for (f in floats) {
            if (!R.screenOf(f.x, f.y + f.t * 0.6f, f.z)) continue
            val a = (1f - f.t / 1.1f).coerceIn(0f, 1f)
            textPaint.color = f.color
            textPaint.alpha = (a * 255).toInt()
            textPaint.setShadowLayer(4f, 0f, 1.5f, android.graphics.Color.BLACK)
            drawIntoCanvas { it.nativeCanvas.drawText(f.text, R.cx + R.qx, R.cy + R.qy, textPaint) }
        }
    }

    private fun DrawScope.drawVignette() {
        if (cache.vignette == null || cache.vigR != r) {
            cache.vigR = r
            cache.vignette = Brush.radialGradient(
                0f to Color.Transparent, 0.62f to Color.Transparent, 0.85f to Color(0x8C000000), 1f to Color(0xE6000000),
                center = center, radius = r,
            )
        }
        drawRect(cache.vignette!!)
    }

    private fun DrawScope.drawGun() {
        // aim the gun at the last shot, with recoil, reload dip and the weapon swap
        val tYaw = atan2(aimX, R.fr) * 0.9f
        val tPitch = -atan2(-aimY, R.fr) * 0.9f
        gunYaw += (tYaw - gunYaw) * 0.35f
        gunPitch += (tPitch - gunPitch) * 0.35f
        val rl = if (reloadT > 0f) sin((1f - reloadT / reloadDur) * 3.1416f) else 0f
        val sw = if (switchT > 0f) sin((switchT / 0.35f) * 3.1416f) else 0f
        val pump = if (pumpT > 0f && pumpT < 0.45f) sin(((0.45f - pumpT) / 0.45f) * 3.1416f) else 0f
        val bobG = sin(stepPhase) * 0.006f * bobAmp
        val hurt = if (hurtT > 0f) hurtT * 0.02f else 0f
        val kind = weapon
        val gx = (if (kind == 0) 0.105f else 0.11f) + bobG
        val gy = (if (kind == 0) -0.118f else -0.105f) - rl * 0.09f - sw * 0.16f - hurt + abs(bobG)
        val gz = (if (kind == 0) 0.30f else 0.25f) - kick * (if (kind == 0) 0.03f else 0.05f)
        val pitchG = gunPitch - kick * (if (kind == 0) 0.32f else 0.42f) + rl * 0.55f + sw * 0.6f
        val rollG = rl * 0.7f + sw * 0.3f
        R.gunPass(kind, gx, gy, gz, gunYaw, pitchG, rollG, if (kind == 0) slide else pump, if (muzzleT > 0f) muzzleT / 0.06f else 0f)
        muzzleSx = R.qx
        muzzleSy = R.qy
        nvDraw(R.gun, paint)
        if (muzzleT > 0f) {
            val a = muzzleT / 0.06f
            val mx = R.cx + muzzleSx
            val my = R.cy + muzzleSy
            val big = if (kind == 1) 1.7f else 1f
            drawCircle(Color(1f, 0.75f, 0.3f, 0.35f * a), r * 0.2f * big, Offset(mx, my))
            val p = path
            p.reset()
            val spikes = 7
            val rot = time * 40f
            for (k in 0 until spikes * 2) {
                val ang = rot + k * 3.1416f / spikes
                val rr = if (k % 2 == 0) r * 0.13f * big * (0.7f + 0.3f * ((k * 37) % 5) / 4f) else r * 0.035f * big
                val x = mx + cos(ang) * rr
                val y = my + sin(ang) * rr * 0.8f
                if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, Color(1f, 0.92f, 0.6f, a))
            drawCircle(Color(1f, 1f, 0.9f, a), r * 0.025f * big, Offset(mx, my))
        }
        for (c in casings) {
            withTransform({
                translate(R.cx + c[0], R.cy + c[1])
                rotate(c[4] * 57.3f, Offset.Zero)
            }) {
                drawRect(Color(0.85f, 0.65f, 0.25f, min(1f, c[5] * 2f)), Offset(-r * 0.012f, -r * 0.025f), Size(r * 0.024f, r * 0.05f))
            }
        }
    }

    private fun DrawScope.drawOverlay() {
        val c = center
        // blood on the lens
        for (sp in splats) {
            val ang = sp[0]
            val d = sp[1] * r
            val x = c.x + cos(ang) * d
            val y = c.y + sin(ang) * d
            val a = sp[3].coerceIn(0f, 1f) * 0.8f
            val sz = sp[2] * r
            drawCircle(Color(0.42f, 0.01f, 0.01f, a), sz, Offset(x, y))
            drawCircle(Color(0.30f, 0.0f, 0.0f, a), sz * 0.55f, Offset(x + sin(sp[4]) * sz * 0.7f, y + cos(sp[4]) * sz * 0.6f))
            drawCircle(Color(0.36f, 0.01f, 0.01f, a * 0.9f), sz * 0.3f, Offset(x - cos(sp[4]) * sz * 0.9f, y + sz * 0.8f))
        }
        // hurt flash and low-health pulse
        val beat = if (beat2 > 0f) beat2 / 0.17f else 0f
        val pulse = if (hp < 35f && phase == 2) 0.25f + 0.35f * beat else 0f
        val hurtA = (hurtT * 0.55f).coerceIn(0f, 0.55f) + pulse
        if (hurtA > 0.01f || phase == 3) {
            if (cache.hurt == null || cache.hurtR != r) {
                cache.hurtR = r
                cache.hurt = Brush.radialGradient(
                    0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color(0xFFB00000),
                    center = center, radius = r,
                )
            }
            drawRect(cache.hurt!!, alpha = if (phase == 3) min(0.85f, 0.35f + phaseT * 0.4f) else hurtA.coerceAtMost(1f))
        }
        if (phase == 3) drawRect(Color(0.3f, 0f, 0f, min(0.45f, phaseT * 0.3f)))
        if (phase != 1 && phase != 2) {
            drawGrain()
            return
        }
        // threats you can't see: red arcs on the rim
        val half = 0.62f
        for (z in zombies) {
            if (!z.alive || z.state == ST_RISE && z.y < -0.5f) continue
            val rel = nvAngleDiff(atan2(z.x - px, z.z - pz), yaw)
            if (abs(rel) < half && z.vis) continue
            val near = (1f - (z.dist - 1f) / 14f).coerceIn(0.15f, 1f)
            val blink = if (z.state == ST_WINDUP || z.state == ST_TELL || z.state == ST_CHARGE) 0.5f + 0.5f * sin(time * 25f) else 1f
            val sweep = 18f + 16f * near
            drawArc(
                NV_RED.copy(alpha = 0.85f * near * blink), rel / DEG - 90f - sweep / 2f, sweep, false,
                topLeft = Offset(c.x - r * 0.94f, c.y - r * 0.94f), size = Size(r * 1.88f, r * 1.88f),
                style = Stroke(width = r * (0.03f + 0.03f * near), cap = StrokeCap.Round),
            )
        }
        // health arc on the left rim
        val hpF = (hp / NV.HP).coerceIn(0f, 1f)
        val hpC = when {
            hpF > 0.6f -> Color(0xFF7CB342)
            hpF > 0.3f -> Color(0xFFFFB300)
            else -> NV_RED
        }
        val arcTL = Offset(c.x - r * 0.9f, c.y - r * 0.9f)
        val arcSz = Size(r * 1.8f, r * 1.8f)
        drawArc(Color(0x55000000), 128f, 104f, false, arcTL, arcSz, style = Stroke(r * 0.045f, cap = StrokeCap.Round))
        drawArc(hpC, 232f - 104f * hpF, 104f * hpF, false, arcTL, arcSz, style = Stroke(r * 0.03f, cap = StrokeCap.Round))
        // ammo on the bottom-right rim
        if (weapon == 0) {
            for (k in 0 until NV.PISTOL_MAG) {
                val ang = (22f + k * 7.5f) * DEG
                val x = c.x + cos(ang) * r * 0.86f
                val y = c.y + sin(ang) * r * 0.86f
                val full = k < mag
                drawCircle(if (full) Color(0xFFFFD27A) else Color(0x44FFFFFF), r * (if (full) 0.022f else 0.016f), Offset(x, y))
            }
        } else {
            for (k in 0 until NV.SHOT_MAG) {
                val ang = (30f + k * 12f) * DEG
                val x = c.x + cos(ang) * r * 0.85f
                val y = c.y + sin(ang) * r * 0.85f
                val full = k < shellsMag
                drawCircle(if (full) Color(0xFFE53935) else Color(0x44FFFFFF), r * (if (full) 0.035f else 0.025f), Offset(x, y))
            }
            textPaint.textSize = r * 0.075f
            textPaint.color = android.graphics.Color.WHITE
            textPaint.alpha = 200
            textPaint.setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
            val ang = 58f * DEG
            drawIntoCanvas { it.nativeCanvas.drawText("+$shells", c.x + cos(ang) * r * 0.82f, c.y + sin(ang) * r * 0.82f + r * 0.03f, textPaint) }
        }
        if (reloadT > 0f) {
            val f = 1f - reloadT / reloadDur
            drawArc(Color(0x66FFFFFF), 15f, 75f, false, Offset(c.x - r * 0.97f, c.y - r * 0.97f), Size(r * 1.94f, r * 1.94f), style = Stroke(r * 0.02f))
            drawArc(Color(0xFFFFD27A), 15f, 75f * f, false, Offset(c.x - r * 0.97f, c.y - r * 0.97f), Size(r * 1.94f, r * 1.94f), style = Stroke(r * 0.02f))
        }
        // the butcher's health along the top
        val b = boss
        if (b != null && b.alive) {
            val f = (b.hp / b.maxHp).coerceIn(0f, 1f)
            val tl = Offset(c.x - r * 0.92f, c.y - r * 0.92f)
            val sz = Size(r * 1.84f, r * 1.84f)
            drawArc(Color(0x66000000), 230f, 80f, false, tl, sz, style = Stroke(r * 0.05f, cap = StrokeCap.Round))
            drawArc(Color(0xFFD32F2F), 230f, 80f * f, false, tl, sz, style = Stroke(r * 0.032f, cap = StrokeCap.Round))
        }
        // hit marker
        if (markT > 0f) {
            val a = (markT / 0.2f).coerceIn(0f, 1f)
            val col = if (markHead) Color(1f, 0.25f, 0.2f, a) else Color(1f, 1f, 1f, a)
            val s1 = r * (if (markHead) 0.035f else 0.025f)
            val s2 = s1 * 2.3f
            val mx = c.x + markX
            val my = c.y + markY
            for (k in 0 until 4) {
                val ang = 0.785f + k * 1.5708f
                drawLine(col, Offset(mx + cos(ang) * s1, my + sin(ang) * s1), Offset(mx + cos(ang) * s2, my + sin(ang) * s2), strokeWidth = 2f, cap = StrokeCap.Round)
            }
        }
        drawGrain()
    }

    private fun DrawScope.drawGrain() {
        for (k in 0 until 36) {
            val x = rnd() * size.width
            val y = rnd() * size.height
            val wh = rnd() < 0.5f
            drawRect(if (wh) Color(1f, 1f, 1f, 0.05f) else Color(0f, 0f, 0f, 0.12f), Offset(x, y), Size(1.6f, 1.6f))
        }
    }
}

@Composable
fun NightVillageGame() {
    val h = LocalHaptics.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val context = LocalContext.current
    val g = remember { NightGame(NvWorld.get(context)) }
    g.h = h
    g.sfx = sfx
    g.stats = stats

    KeepScreenOn()

    DisposableEffect(Unit) {
        g.drone = sfx.startLoop(Snd.Drone)
        onDispose { sfx.stop(g.drone) }
    }

    OnBezel { dir ->
        when (g.phase) {
            1, 2 -> {
                g.yawT += dir * NV.TURN_DEG * DEG
                g.lastTurn = g.time
                h.tick(0.3f, 30L)
            }
            3 -> {
                if (g.screen.intValue == 2) g.toTitle()
            }
            4 -> {
                if (g.screen.intValue == 3) g.toTitle()
            }
            else -> {}
        }
    }

    val frame = rememberFrameLoop { dt ->
        if (g.r > 0f) g.step(dt)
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
                    var downT = 0L
                    var fired = false
                    trackTouches(
                        onDown = { p, t ->
                            downX = p.x
                            downY = p.y
                            downT = t
                            fired = false
                            if ((g.phase == 1 || g.phase == 2) && p.y < g.r * 0.6f) {
                                g.fire(p.x, p.y)
                                fired = true
                            }
                        },
                        onMove = { _, _ -> },
                        onUp = { p, t ->
                            val dx = p.x - downX
                            val dy = p.y - downY
                            val swipe = abs(dy) > g.r * 0.28f && abs(dy) > abs(dx) * 1.3f && t - downT < 700L
                            when (g.phase) {
                                0 -> {
                                    if (!swipe) g.startGame()
                                }
                                1, 2 -> {
                                    if (swipe && dy > 0f) {
                                        g.startReload()
                                    } else if (swipe && dy < 0f) {
                                        g.switchWeapon()
                                    } else if (!fired && abs(dx) + abs(dy) < g.r * 0.2f) {
                                        g.fire(downX, downY)
                                    }
                                }
                                3 -> {
                                    if (g.screen.intValue == 2 && !swipe) g.retryZone()
                                }
                                4 -> {
                                    if (g.screen.intValue == 3 && !swipe) g.toTitle()
                                }
                                else -> {}
                            }
                        },
                    )
                },
        ) {
            frame.value
            with(g) { drawNight() }
        }
        NightHud(g, stats)
    }
}

@Composable
private fun NightBump(text: String, key: Any, color: Color, size: TextUnit, modifier: Modifier = Modifier, bump: Float = 1.3f) {
    val sc = remember { Animatable(1f) }
    LaunchedEffect(key) {
        sc.snapTo(bump)
        sc.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
    }
    BasicText(
        text,
        modifier.graphicsLayer {
            scaleX = sc.value
            scaleY = sc.value
        },
        style = TextStyle(color = color, fontSize = size, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, shadow = NV_SHADOW),
    )
}

@Composable
private fun NightBlink(text: String, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "blink")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    BasicText(
        text,
        modifier.graphicsLayer { alpha = a },
        style = TextStyle(color = NV_BONE, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, shadow = NV_SHADOW),
    )
}

@Composable
private fun BoxScope.NightHud(g: NightGame, stats: Stats) {
    when (g.screen.intValue) {
        0 -> {
            Column(Modifier.align(Alignment.TopCenter).padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                NightBump("NIGHT", 0, NV_RED, 22.sp, bump = 1.1f)
                NightBump("VILLAGE", 1, NV_BONE, 15.sp, bump = 1.1f)
                BasicText(
                    "survive until dawn",
                    style = TextStyle(color = Color.White.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center, shadow = NV_SHADOW),
                )
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val best = stats.nightBest.intValue
                if (best > 0) {
                    BasicText(
                        "best $best · rank ${NV_RANKS[stats.nightRank.intValue.coerceIn(0, 4)]}",
                        style = TextStyle(color = NV_GOLD, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, shadow = NV_SHADOW),
                    )
                    Spacer(Modifier.height(3.dp))
                }
                NightBlink("TAP TO ENTER")
            }
        }
        1 -> {
            Column(Modifier.align(Alignment.TopCenter).padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                NightBump("${g.scoreShown.intValue}", g.scoreShown.intValue / 100, Color.White, 13.sp, bump = 1.15f)
                val cb = g.comboShown.intValue
                if (cb >= 2) NightBump("x${min(5, cb)}", cb, NV_GOLD, 10.sp, bump = 1.5f)
            }
            val ban = g.banner.value
            if (ban.isNotEmpty()) {
                Column(Modifier.align(Alignment.Center).offset(y = (-16).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    NightBump(ban, g.bannerKey.intValue, NV_RED, 16.sp, bump = 1.4f)
                    BasicText(
                        g.bannerSub.value,
                        style = TextStyle(color = NV_BONE.copy(alpha = 0.85f), fontSize = 9.sp, textAlign = TextAlign.Center, shadow = NV_SHADOW),
                    )
                }
            }
            val pop = g.popup.value
            if (pop.isNotEmpty()) {
                val col = when (g.popupKind.intValue) {
                    1 -> NV_GOLD
                    2 -> NV_RED
                    else -> Color.White
                }
                NightBump(pop, g.popupKey.intValue, col, 11.sp, Modifier.align(Alignment.Center).offset(y = 30.dp), bump = 1.3f)
            }
        }
        2 -> {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                NightBump("YOU DIED", 2, NV_RED, 22.sp, bump = 1.6f)
                Spacer(Modifier.height(4.dp))
                BasicText(
                    "${g.score} pts · ${NV_ZONES[g.zone].name.lowercase()}",
                    style = TextStyle(color = NV_BONE.copy(alpha = 0.8f), fontSize = 9.sp, textAlign = TextAlign.Center, shadow = NV_SHADOW),
                )
                Spacer(Modifier.height(8.dp))
                NightBlink("tap: retry zone · bezel: title")
            }
        }
        else -> {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(g.resultTitle, style = TextStyle(color = NV_GOLD, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                NightBump(NV_RANKS[g.resultRank.coerceIn(0, 4)], 3, if (g.resultRank >= 4) NV_GOLD else Color.White, 30.sp, bump = 1.8f)
                BasicText(g.resultLine, style = TextStyle(color = Palette.Soft, fontSize = 9.sp, textAlign = TextAlign.Center))
                BasicText(
                    if (g.newBest) "NEW BEST!" else "best ${stats.nightBest.intValue}",
                    style = TextStyle(color = if (g.newBest) NV_GOLD else Palette.Soft, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                )
                BasicText("tap to play again", style = TextStyle(color = Palette.Soft.copy(alpha = 0.7f), fontSize = 9.sp, textAlign = TextAlign.Center))
            }
        }
    }
}

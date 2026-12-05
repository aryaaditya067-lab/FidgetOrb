package com.adityaarya.fidgetorb.games

import android.content.Context
import com.adityaarya.fidgetorb.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Every tunable number for Night Village. Balance the game here.
 * The village itself (houses, lamps, baked light) comes from res/raw/night_world.bin,
 * built by tools/night/build_world.py.
 */
internal object NV {
    // camera and player
    const val EYE = 1.6f
    const val FOCAL = 1.25f
    const val NEAR = 0.12f
    const val FAR = 30f
    const val PITCH = -0.10f
    const val WALK = 2.6f
    const val TURN_DEG = 15f
    const val HP = 100f
    const val IFRAMES = 0.7f

    // light
    const val TORCH = 2.6f
    const val SPOT_IN = 0.965f
    const val SPOT_OUT = 0.80f
    const val TORCH_FALL = 0.045f
    const val FOG = 0.085f
    const val EXPOSURE = 0.6f
    const val LAMP_I = 2.8f          // must match build_world.py
    const val LAMP_FALL = 0.30f

    // weapons
    const val PISTOL_MAG = 8
    const val PISTOL_RELOAD = 1.0f
    const val PISTOL_CD = 0.17f
    const val PISTOL_DMG = 2f
    const val SHOT_MAG = 2
    const val SHOT_RELOAD = 1.5f
    const val SHOT_CD = 0.55f
    const val SHOT_DMG = 8f
    const val SHOT_SPREAD = 0.26f    // pellet circle, fraction of the screen radius
    const val SHELLS_PER_CRATE = 6
    const val HEAL = 40f

    // zombies: walker, runner, crawler, brute, the butcher
    val Z_HP = floatArrayOf(5f, 3f, 3f, 26f, 160f)
    val Z_SPEED = floatArrayOf(0.8f, 2.9f, 0.6f, 0.95f, 0.75f)
    val Z_SCALE = floatArrayOf(0.88f, 0.84f, 0.88f, 1.25f, 1.75f)
    val Z_DMG = floatArrayOf(12f, 9f, 10f, 24f, 30f)
    val Z_REACH = floatArrayOf(1.25f, 1.2f, 1.1f, 1.6f, 2.4f)
    val Z_POINTS = intArrayOf(100, 150, 120, 600, 5000)
    val Z_HEAD_DMG = floatArrayOf(99f, 99f, 99f, 6f, 5f)
    const val WINDUP = 0.55f
    const val ATTACK_CD = 1.1f
    const val STAGGER = 0.28f
    const val BOSS_MINION_EVERY = 7f
    const val BOSS_CHARGE_EVERY = 9f
    const val BOSS_CHARGE_SPEED = 5.5f

    // scoring
    const val COMBO_WINDOW = 3f
    const val ZONE_BONUS = 300
    const val CLEAN_BONUS = 500

    // juice
    const val TRAUMA_DECAY = 1.6f
    const val SHAKE_PX = 10f
    const val HITSTOP = 0.06f
}

internal const val ZW = 0
internal const val ZR = 1
internal const val ZC = 2
internal const val ZB = 3
internal const val ZX = 4

// zone script events (anything >= 100 is a zombie at an absolute world spot: type + 100, x, z)
internal const val EV_WAIT = -1
internal const val EV_HEALTH = 10
internal const val EV_SHELLS = 11
internal const val EV_LIGHTNING = 12
internal const val EV_BELL = 13
internal const val EV_RAIN = 14
internal const val EV_STING = 15
internal const val EV_ABS = 100

/** One stop on the walk: a name, where on the path, and a script of (time, event, angle or x, distance or z). */
internal class NvZone(val name: String, val s: Float, val ev: FloatArray)

private fun ev(vararg v: Float) = v

internal val NV_ZONES = arrayOf(
    NvZone(
        "THE GATE", 7f, ev(
            1.5f, 0f, 0f, 12f,
            0f, -1f, 0f, 0f,
            0.6f, 0f, -13f, 12f,
            2.4f, 0f, 12f, 13f,
            0f, -1f, 0f, 0f,
            0.5f, 0f, -8f, 14f,
            1.6f, 0f, 9f, 13f,
            2.8f, 0f, 0f, 15f,
            0f, -1f, 0f, 0f,
        ),
    ),
    NvZone(
        "MAIN STREET", 25f, ev(
            0f, 10f, -35f, 4.5f,
            0.8f, 0f, 0f, 13f,
            2.6f, 100f, 6.38f, 26.18f,
            4.5f, 100f, -6.07f, 31.74f,
            6.0f, 0f, 8f, 14f,
            0f, -1f, 0f, 0f,
            0.5f, 0f, 178f, 9f,
            1.8f, 0f, -6f, 15f,
            3.2f, 100f, 6.38f, 26.18f,
            4.4f, 0f, 5f, 14f,
            0f, -1f, 0f, 0f,
        ),
    ),
    NvZone(
        "WELL SQUARE", 50f, ev(
            0.2f, 15f, 0f, 0f,
            0.8f, 1f, -26f, 15f,
            0f, -1f, 0f, 0f,
            0.5f, 100f, 5.02f, 58.93f,
            1.2f, 0f, 45f, 9f,
            3.0f, 1f, -10f, 16f,
            4.5f, 2f, -15f, 6f,
            5.5f, 2f, 20f, 6.5f,
            0f, -1f, 0f, 0f,
            0f, 11f, 25f, 4f,
            1.2f, 1f, -26f, 15f,
            2.0f, 1f, -40f, 14f,
            3.0f, 0f, 60f, 9f,
            4.5f, 0f, 160f, 8f,
            5.5f, 0f, -150f, 8f,
            6.5f, 2f, 0f, 5.5f,
            0f, -1f, 0f, 0f,
        ),
    ),
    NvZone(
        "THE BARN", 61f, ev(
            0.3f, 15f, 0f, 0f,
            1.0f, 103f, 17.0f, 60.5f,
            3.0f, 0f, -24f, 12f,
            5.0f, 0f, -22f, 14f,
            0f, -1f, 0f, 0f,
            0f, 10f, -40f, 4f,
            0.5f, 1f, -22f, 15f,
            1.5f, 100f, 17.0f, 60.5f,
            2.5f, 1f, -26f, 15f,
            4.0f, 0f, 175f, 9f,
            0f, -1f, 0f, 0f,
        ),
    ),
    NvZone(
        "GRAVEYARD", 76.5f, ev(
            0f, 14f, 0f, 0f,
            0.2f, 15f, 0f, 0f,
            1.0f, 2f, -30f, 5f,
            2.0f, 2f, 25f, 5.5f,
            3.0f, 2f, 0f, 7f,
            5.0f, 0f, 165f, 8f,
            6.0f, 0f, -165f, 8f,
            0f, -1f, 0f, 0f,
            0f, 11f, 35f, 4.2f,
            1.0f, 1f, 10f, 14f,
            2.0f, 0f, -40f, 9f,
            3.0f, 0f, 40f, 9f,
            4.0f, 2f, -10f, 4.5f,
            0f, -1f, 0f, 0f,
            0.2f, 12f, 0f, 0f,
            1.0f, 103f, -5.66f, 78.48f,
            2.5f, 1f, 20f, 14f,
            4.0f, 0f, 0f, 12f,
            5.0f, 0f, -150f, 9f,
            0f, -1f, 0f, 0f,
        ),
    ),
    NvZone(
        "THE CHURCH", 91f, ev(
            0.5f, 13f, 0f, 0f,
            1.8f, 13f, 0f, 0f,
            1.8f, 13f, 0f, 0f,
            1.0f, 12f, 0f, 0f,
            0.8f, 104f, 0f, 97.75f,
            0f, -1f, 0f, 0f,
        ),
    ),
)

/** The walk through the village, as a polyline with distance along it. */
internal object NvPath {
    private val X = floatArrayOf(0f, 0f, 0f, 6f, 10f, 10f, 4f, 0f, 0f)
    private val Z = floatArrayOf(0f, 12f, 30f, 40f, 48f, 60f, 72f, 84f, 96f)
    private val S = FloatArray(X.size)
    val length: Float

    init {
        for (i in 1 until X.size) S[i] = S[i - 1] + hypot(X[i] - X[i - 1], Z[i] - Z[i - 1])
        length = S[S.size - 1]
    }

    var x = 0f
    var z = 0f
    var heading = 0f

    /** Sets [x], [z] and [heading] (radians, 0 = +z) for distance [s]. */
    fun at(s: Float) {
        var i = 1
        while (i < S.size - 1 && s > S[i]) i++
        val t = ((s - S[i - 1]) / (S[i] - S[i - 1])).coerceIn(-1f, 2f)
        val dx = X[i] - X[i - 1]
        val dz = Z[i] - Z[i - 1]
        x = X[i - 1] + dx * t
        z = Z[i - 1] + dz * t
        heading = atan2(dx, dz)
    }
}

/** The baked village, loaded once from res/raw/night_world.bin. */
internal class NvWorld private constructor(all: FloatArray) {
    val nv: Int
    val nf: Int
    val nc: Int
    val np: Int
    val gw: Int
    val gh: Int
    val nl: Int
    val ncol: Int
    val ng: Int
    val gx0: Float
    val gz0: Float
    val gs: Float

    val vx: FloatArray
    val vy: FloatArray
    val vz: FloatArray
    val fC0: IntArray
    val fN: IntArray
    val fNx: FloatArray
    val fNy: FloatArray
    val fNz: FloatArray
    val fR: FloatArray
    val fG: FloatArray
    val fB: FloatArray
    val fFlag: IntArray
    val fBias: FloatArray
    val cV: IntArray
    val cSR: FloatArray
    val cSG: FloatArray
    val cSB: FloatArray
    val cLR: FloatArray
    val cLG: FloatArray
    val cLB: FloatArray
    val cLamp: IntArray
    val pF0: IntArray
    val pF1: IntArray
    val pV0: IntArray
    val pV1: IntArray
    val pCx: FloatArray
    val pCy: FloatArray
    val pCz: FloatArray
    val pR: FloatArray
    val gBR: FloatArray
    val gBG: FloatArray
    val gBB: FloatArray
    val gSR: FloatArray
    val gSG: FloatArray
    val gSB: FloatArray
    val gLR: FloatArray
    val gLG: FloatArray
    val gLB: FloatArray
    val gLamp: IntArray
    val lampX: FloatArray
    val lampY: FloatArray
    val lampZ: FloatArray
    val colX0: FloatArray
    val colZ0: FloatArray
    val colX1: FloatArray
    val colZ1: FloatArray
    val colH: FloatArray
    val glow: FloatArray      // stride 10: x y z radius r g b nx ny nz

    init {
        var p = 0
        fun take(n: Int): FloatArray {
            val r = all.copyOfRange(p, p + n)
            p += n
            return r
        }

        fun ints(n: Int): IntArray {
            val r = IntArray(n)
            for (i in 0 until n) r[i] = all[p + i].toInt()
            p += n
            return r
        }

        fun split3(n: Int, a: FloatArray, b: FloatArray, c: FloatArray) {
            for (i in 0 until n) {
                a[i] = all[p + i * 3]
                b[i] = all[p + i * 3 + 1]
                c[i] = all[p + i * 3 + 2]
            }
            p += n * 3
        }

        check(all[p++] == 1314f) { "night_world.bin: bad magic" }
        nv = all[p++].toInt()
        nf = all[p++].toInt()
        nc = all[p++].toInt()
        np = all[p++].toInt()
        gw = all[p++].toInt()
        gh = all[p++].toInt()
        nl = all[p++].toInt()
        ncol = all[p++].toInt()
        ng = all[p++].toInt()
        gx0 = all[p++]
        gz0 = all[p++]
        gs = all[p++]

        vx = FloatArray(nv)
        vy = FloatArray(nv)
        vz = FloatArray(nv)
        split3(nv, vx, vy, vz)
        fC0 = ints(nf)
        fN = ints(nf)
        fNx = FloatArray(nf)
        fNy = FloatArray(nf)
        fNz = FloatArray(nf)
        split3(nf, fNx, fNy, fNz)
        fR = FloatArray(nf)
        fG = FloatArray(nf)
        fB = FloatArray(nf)
        split3(nf, fR, fG, fB)
        fFlag = ints(nf)
        fBias = take(nf)
        cV = ints(nc)
        cSR = FloatArray(nc)
        cSG = FloatArray(nc)
        cSB = FloatArray(nc)
        split3(nc, cSR, cSG, cSB)
        cLR = FloatArray(nc)
        cLG = FloatArray(nc)
        cLB = FloatArray(nc)
        split3(nc, cLR, cLG, cLB)
        cLamp = ints(nc)
        pF0 = ints(np)
        pF1 = ints(np)
        pV0 = ints(np)
        pV1 = ints(np)
        pCx = FloatArray(np)
        pCy = FloatArray(np)
        pCz = FloatArray(np)
        pR = FloatArray(np)
        for (i in 0 until np) {
            pCx[i] = all[p + i * 4]
            pCy[i] = all[p + i * 4 + 1]
            pCz[i] = all[p + i * 4 + 2]
            pR[i] = all[p + i * 4 + 3]
        }
        p += np * 4
        val ngv = (gw + 1) * (gh + 1)
        gBR = FloatArray(ngv)
        gBG = FloatArray(ngv)
        gBB = FloatArray(ngv)
        split3(ngv, gBR, gBG, gBB)
        gSR = FloatArray(ngv)
        gSG = FloatArray(ngv)
        gSB = FloatArray(ngv)
        split3(ngv, gSR, gSG, gSB)
        gLR = FloatArray(ngv)
        gLG = FloatArray(ngv)
        gLB = FloatArray(ngv)
        split3(ngv, gLR, gLG, gLB)
        gLamp = ints(ngv)
        lampX = FloatArray(nl)
        lampY = FloatArray(nl)
        lampZ = FloatArray(nl)
        split3(nl, lampX, lampY, lampZ)
        colX0 = FloatArray(ncol)
        colZ0 = FloatArray(ncol)
        colX1 = FloatArray(ncol)
        colZ1 = FloatArray(ncol)
        colH = FloatArray(ncol)
        for (i in 0 until ncol) {
            colX0[i] = all[p + i * 5]
            colZ0[i] = all[p + i * 5 + 1]
            colX1[i] = all[p + i * 5 + 2]
            colZ1[i] = all[p + i * 5 + 3]
            colH[i] = all[p + i * 5 + 4]
        }
        p += ncol * 5
        glow = take(ng * 10)
        check(all[p] == 4242f) { "night_world.bin: bad trailer" }
    }

    /** Index of the collider containing (x, z) grown by [pad], or -1. */
    fun inside(x: Float, z: Float, pad: Float): Int {
        for (i in 0 until ncol) {
            if (x > colX0[i] - pad && x < colX1[i] + pad && z > colZ0[i] - pad && z < colZ1[i] + pad) return i
        }
        return -1
    }

    /** True when the straight line between two points is blocked by a building taller than the line there. */
    fun blocked(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float): Boolean {
        val dx = bx - ax
        val dz = bz - az
        for (i in 0 until ncol) {
            if (colH[i] < 1.6f) continue
            // slab test in xz
            var t0 = 0f
            var t1 = 1f
            if (kotlin.math.abs(dx) < 1e-6f) {
                if (ax < colX0[i] || ax > colX1[i]) continue
            } else {
                var a = (colX0[i] - ax) / dx
                var b = (colX1[i] - ax) / dx
                if (a > b) { val t = a; a = b; b = t }
                t0 = kotlin.math.max(t0, a)
                t1 = kotlin.math.min(t1, b)
                if (t0 > t1) continue
            }
            if (kotlin.math.abs(dz) < 1e-6f) {
                if (az < colZ0[i] || az > colZ1[i]) continue
            } else {
                var a = (colZ0[i] - az) / dz
                var b = (colZ1[i] - az) / dz
                if (a > b) { val t = a; a = b; b = t }
                t0 = kotlin.math.max(t0, a)
                t1 = kotlin.math.min(t1, b)
                if (t0 > t1) continue
            }
            if (t1 < 0.02f || t0 > 0.98f) continue
            val yAt = ay + (by - ay) * ((t0 + t1) * 0.5f)
            if (yAt < colH[i]) return true
        }
        return false
    }

    companion object {
        @Volatile
        private var cached: NvWorld? = null

        fun get(context: Context): NvWorld {
            cached?.let { return it }
            val bytes = context.resources.openRawResource(R.raw.night_world).use { it.readBytes() }
            val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val all = FloatArray(fb.remaining())
            fb.get(all)
            return NvWorld(all).also { cached = it }
        }
    }
}

// ---------------------------------------------------------------- entities

internal const val ST_RISE = 0
internal const val ST_WALK = 1
internal const val ST_WINDUP = 2
internal const val ST_COOL = 3
internal const val ST_STAGGER = 4
internal const val ST_DYING = 5
internal const val ST_DEAD = 6
internal const val ST_TELL = 7      // boss: charge telegraph
internal const val ST_CHARGE = 8    // boss: charging

internal class NvZombie(val type: Int, var x: Float, var z: Float, val seed: Int) {
    var y = 0f
    var yaw = 0f
    var hp = NV.Z_HP[type]
    val maxHp = NV.Z_HP[type]
    var speed = NV.Z_SPEED[type]
    val scale = NV.Z_SCALE[type]
    var state = ST_WALK
    var st = 0f
    var ph = 0f
    var flash = 0f
    var headless = false
    var fall = 0f
    var fallV = 0f
    var fallDir = 1f
    var kbx = 0f
    var kbz = 0f
    var ghost = false
    var arm = 0f
    var jaw = 0.2f
    var groanT = 1f
    var dist = 99f
    var neckBleed = 0f
    var deadT = 0f
    var pooled = false
    var enraged = false
    var chargeT = NV.BOSS_CHARGE_EVERY
    var chargeHits = 0f
    // last frame's screen data (relative to screen centre) for hit tests
    var vis = false
    var hsx = 0f
    var hsy = 0f
    var hsr = 0f
    var b1x = 0f
    var b1y = 0f
    var b2x = 0f
    var b2y = 0f
    var bsr = 0f
    var depth = 0f
    var heartX = 0f
    var heartY = 0f
    var heartR = 0f
    // world points of the head and chest for blood
    var hwx = 0f
    var hwy = 0f
    var hwz = 0f
    var cwx = 0f
    var cwy = 0f
    var cwz = 0f

    val alive get() = state != ST_DYING && state != ST_DEAD
}

internal class NvParticle(
    var x: Float, var y: Float, var z: Float,
    var vx: Float, var vy: Float, var vz: Float,
    var life: Float, val maxLife: Float, val size: Float,
    val r: Float, val g: Float, val b: Float, val grav: Float, val glow: Boolean,
)

internal class NvDecal(val x: Float, val z: Float, val maxR: Float, val seed: Int) {
    var rad = 0.05f
}

internal class NvCrate(val kind: Int, val x: Float, val z: Float) {
    var t = 0f
    var depth = 0f
    var sx = 0f
    var sy = 0f
    var sr = 0f
    var vis = false
}

internal class NvFloat(val text: String, val x: Float, val y: Float, val z: Float, val color: Int) {
    var t = 0f
}

internal class NvWisp(var x: Float, var y: Float, var z: Float, val rad: Float, val seed: Float) {
    var vx = 0f
    var vz = 0f
}

internal fun nvAngleDiff(a: Float, b: Float): Float {
    var d = a - b
    while (d > Math.PI) d -= (2 * Math.PI).toFloat()
    while (d < -Math.PI) d += (2 * Math.PI).toFloat()
    return d
}

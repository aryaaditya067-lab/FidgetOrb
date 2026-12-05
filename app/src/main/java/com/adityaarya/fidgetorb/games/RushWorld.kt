package com.adityaarya.fidgetorb.games

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ---- world units: road spans x in [-1, 1] with three lanes, z runs forward, y is up ----
internal const val RSEG = 0.2f            // length of one road segment
internal const val RCAM_H = 0.62f         // chase camera height above the road
internal const val RLANE = 2f / 3f
internal const val RSTAGE = 1400          // segments per stage (280 units ≈ 1.4 km)
internal const val RSTAGES = 4
internal const val RSTART = 40            // start line segment
internal const val RTRACK = RSTAGE * RSTAGES + 600
internal const val RTUN_W = 1.5f          // tunnel half width
internal const val RTUN_H = 1.5f          // tunnel height
internal const val RMAXDRAW = 64

internal fun rLaneX(l: Int) = (l - 1) * RLANE
internal fun rLaneOf(x: Float) = ((x + 1f) / RLANE).toInt().coerceIn(0, 2)

/** Cheap deterministic 0..1 hash so props stay put frame to frame. */
internal fun rHash(i: Int): Float {
    var h = i * 374761393 + 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777215f
}

/** 1:52.4 style race time from tenths of a second. */
fun rushTime(tenths: Int): String {
    val m = tenths / 600
    val sec = (tenths / 10) % 60
    val d = tenths % 10
    return "$m:${if (sec < 10) "0" else ""}$sec.$d"
}

/** The fixed race course: curves, hills, a city tunnel and the gates. Same every race so times compare. */
internal object RushTrack {
    private val CURVE_MIN = floatArrayOf(0.0018f, 0.0026f, 0.0014f, 0.0028f)
    private val CURVE_MAX = floatArrayOf(0.0042f, 0.0058f, 0.0032f, 0.0062f)
    private val STRAIGHT = intArrayOf(80, 60, 110, 50)
    private val BEND_MIN = intArrayOf(70, 60, 110, 50)
    private val BEND_MAX = intArrayOf(170, 130, 220, 120)
    private val HILL_AMP = floatArrayOf(0.8f, 0.3f, 1.4f, 1.2f)
    private val HILL_MIN = intArrayOf(120, 160, 90, 80)
    private val HILL_MAX = intArrayOf(240, 260, 170, 150)

    const val TUNNEL_FROM = RSTAGE + 560
    const val TUNNEL_TO = RSTAGE + 800
    val gates = intArrayOf(RSTART, RSTAGE, RSTAGE * 2, RSTAGE * 3, RSTAGE * 4)

    val curve = FloatArray(RTRACK)
    val height = FloatArray(RTRACK + 1)

    init {
        build()
    }

    fun stageAt(seg: Int) = (seg / RSTAGE).coerceIn(0, RSTAGES - 1)
    fun curveAt(seg: Int) = curve[seg.coerceIn(0, RTRACK - 1)]
    fun heightAt(edge: Int) = height[edge.coerceIn(0, RTRACK)]
    fun heightAtZ(z: Float): Float {
        val f = z / RSEG
        val i = floor(f).toInt()
        val a = heightAt(i)
        return a + (heightAt(i + 1) - a) * (f - i)
    }
    fun inTunnel(seg: Int) = seg >= TUNNEL_FROM && seg < TUNNEL_TO
    fun tunnelEdge(edge: Int) = edge >= TUNNEL_FROM && edge <= TUNNEL_TO

    /** -1 none, 0 start, 1 checkpoint, 2 finish. */
    fun gateKind(edge: Int): Int = when (edge) {
        RSTART -> 0
        RSTAGE * 4 -> 2
        RSTAGE, RSTAGE * 2, RSTAGE * 3 -> 1
        else -> -1
    }

    private fun build() {
        val rnd = Random(2026)
        for (st in 0 until RSTAGES) {
            var i = st * RSTAGE + if (st == 0) RSTART + 90 else 70
            val end = (st + 1) * RSTAGE - 90
            while (true) {
                i += 20 + rnd.nextInt(STRAIGHT[st])
                val len = BEND_MIN[st] + rnd.nextInt(BEND_MAX[st] - BEND_MIN[st])
                if (i + len >= end) break
                var str = (CURVE_MIN[st] + rnd.nextFloat() * (CURVE_MAX[st] - CURVE_MIN[st])) * if (rnd.nextBoolean()) 1f else -1f
                if (i + len > TUNNEL_FROM - 20 && i < TUNNEL_TO + 20) str *= 0.5f
                for (k in 0 until len) {
                    val p = k / len.toFloat()
                    val e = (min(p, 1f - p) * 4f).coerceAtMost(1f)
                    curve[i + k] = str * e * e * (3f - 2f * e)
                }
                i += len
            }
        }
        var h = 0f
        var e = 0
        while (e < RSTART + 100) { height[e] = 0f; e++ }
        while (e <= RTRACK) {
            val st = stageAt(e)
            val len = HILL_MIN[st] + rnd.nextInt(HILL_MAX[st] - HILL_MIN[st])
            var target = (rnd.nextFloat() * 2f - 1f) * HILL_AMP[st]
            if (rnd.nextFloat() < 0.22f) target = h
            if (e + len > TUNNEL_FROM - 60 && e < TUNNEL_TO + 30) target = h
            var k = 0
            while (k < len && e <= RTRACK) {
                val p = k / len.toFloat()
                height[e] = h + (target - h) * p * p * (3f - 2f * p)
                e++
                k++
            }
            h = target
        }
    }
}

internal class RushTheme(
    val name: String,
    val skyTop: Color, val skyMid: Color, val skyLow: Color,
    val sunTop: Color, val sunLow: Color, val sunY: Float, val sunR: Float, val stripes: Float, val stars: Float,
    val mtnFar: Color, val mtnNear: Color, val mtnStyle: Int,
    val fog: Color,
    val groundA: Color, val groundB: Color,
    val roadA: Color, val roadB: Color,
    val rumbleA: Color, val rumbleB: Color, val lane: Color,
)

internal val RUSH_THEMES = arrayOf(
    RushTheme(
        "SUNSET COAST",
        Color(0xFF1E1650), Color(0xFF8A3B8F), Color(0xFFFF9A62),
        Color(0xFFFFF3B0), Color(0xFFFF5C7A), 0.06f, 0.36f, 1f, 0.15f,
        Color(0xFF6A2C7E), Color(0xFF3B1A55), 0,
        Color(0xFFC86A86),
        Color(0xFF24574F), Color(0xFF1F4D47),
        Color(0xFF3D3B4E), Color(0xFF45435A),
        Color(0xFFE8384F), Color(0xFFF6F2F2), Color(0xFFF6F2F2),
    ),
    RushTheme(
        "NEON CITY",
        Color(0xFF04040C), Color(0xFF0D1536), Color(0xFF3B2470),
        Color(0xFFF4F1FF), Color(0xFFB9B2E8), 0.42f, 0.11f, 0f, 1f,
        Color(0xFF1B2147), Color(0xFF0E1230), 1,
        Color(0xFF2E2660),
        Color(0xFF1A1B2E), Color(0xFF202238),
        Color(0xFF232436), Color(0xFF27283B),
        Color(0xFF19E3FF), Color(0xFFFF2BD6), Color(0xFFBFF6FF),
    ),
    RushTheme(
        "DESERT CANYON",
        Color(0xFF1F6FD1), Color(0xFF5DA8EE), Color(0xFFFFE0A8),
        Color(0xFFFFFFFF), Color(0xFFFFF0B3), 0.55f, 0.1f, 0f, 0f,
        Color(0xFFD98A55), Color(0xFFB35F35), 2,
        Color(0xFFF3D2A2),
        Color(0xFFE8B96F), Color(0xFFDDAB61),
        Color(0xFF6E6873), Color(0xFF77717C),
        Color(0xFFE8384F), Color(0xFFFFFFFF), Color(0xFFFFFFFF),
    ),
    RushTheme(
        "SNOW PASS",
        Color(0xFF22336B), Color(0xFF5C7FC0), Color(0xFFE2EEFA),
        Color(0xFFFFFFFF), Color(0xFFFFE3C2), 0.22f, 0.15f, 0f, 0.1f,
        Color(0xFFE9F1FA), Color(0xFF9DB3D1), 3,
        Color(0xFFD7E4F2),
        Color(0xFFF5F9FD), Color(0xFFE7EFF8),
        Color(0xFF4B5160), Color(0xFF545A6A),
        Color(0xFFE8384F), Color(0xFFFFFFFF), Color(0xFFFFFFFF),
    ),
)

/** The palette actually drawn this frame: two stage themes blended near a stage border. */
internal class RushPal {
    var skyTop = Color.Black; var skyMid = Color.Black; var skyLow = Color.Black
    var sunTop = Color.White; var sunLow = Color.White
    var sunY = 0f; var sunR = 0f; var stripes = 0f; var stars = 0f
    var mtnFar = Color.Black; var mtnNear = Color.Black
    var styleA = 0; var styleB = 0; var styleT = 0f
    var fog = Color.Black
    var groundA = Color.Black; var groundB = Color.Black
    var roadA = Color.Black; var roadB = Color.Black
    var rumbleA = Color.Black; var rumbleB = Color.Black; var lane = Color.White
    var stage = 0

    fun set(a: RushTheme, b: RushTheme, t: Float) {
        skyTop = lerp(a.skyTop, b.skyTop, t); skyMid = lerp(a.skyMid, b.skyMid, t); skyLow = lerp(a.skyLow, b.skyLow, t)
        sunTop = lerp(a.sunTop, b.sunTop, t); sunLow = lerp(a.sunLow, b.sunLow, t)
        sunY = a.sunY + (b.sunY - a.sunY) * t
        sunR = a.sunR + (b.sunR - a.sunR) * t
        stripes = a.stripes + (b.stripes - a.stripes) * t
        stars = a.stars + (b.stars - a.stars) * t
        mtnFar = lerp(a.mtnFar, b.mtnFar, t); mtnNear = lerp(a.mtnNear, b.mtnNear, t)
        styleA = a.mtnStyle; styleB = b.mtnStyle; styleT = t
        fog = lerp(a.fog, b.fog, t)
        groundA = lerp(a.groundA, b.groundA, t); groundB = lerp(a.groundB, b.groundB, t)
        roadA = lerp(a.roadA, b.roadA, t); roadB = lerp(a.roadB, b.roadB, t)
        rumbleA = lerp(a.rumbleA, b.rumbleA, t); rumbleB = lerp(a.rumbleB, b.rumbleB, t)
        lane = lerp(a.lane, b.lane, t)
    }
}

/** Skyline silhouettes, 0..1 tall. style: 0 rolling hills, 1 city blocks, 2 mesas, 3 jagged peaks. */
internal fun rMountain(style: Int, t: Float, layer: Int): Float {
    val k = if (layer == 0) 3.2f else 5.5f
    return when (style) {
        1 -> {
            val bw = if (layer == 0) 0.09f else 0.15f
            val idx = floor(t / bw).toInt()
            (0.3f + 0.7f * rHash(idx * 7 + layer * 1013)) * 1.45f
        }
        2 -> {
            val v = sin(t * k * 0.8f + 0.5f) + 0.35f * sin(t * k * 2.1f)
            ((v + 0.3f) * 1.8f).coerceIn(0.15f, 1f)
        }
        3 -> {
            val x = t * k * 0.5f
            val fl = floor(x)
            val tri = 1f - abs((x - fl) * 2f - 1f)
            0.15f + 0.85f * tri * (0.5f + 0.5f * rHash(fl.toInt() + layer * 77))
        }
        else -> 0.55f + 0.3f * sin(t * k) + 0.15f * sin(t * k * 2.7f + 1.3f)
    }
}

internal class RushCarSpec(
    val name: String, val style: Int, val width: Float,
    val top: Float, val accel: Float, val grip: Float, val nitro: Float,
    val sSpeed: Int, val sAccel: Int, val sGrip: Int, val sNitro: Int,
)

internal val RUSH_CARS = arrayOf(
    RushCarSpec("Coupe", 0, 0.50f, 11.5f, 0.42f, 1.00f, 1.0f, 2, 2, 3, 3),
    RushCarSpec("Sport GT", 1, 0.48f, 12.3f, 0.50f, 1.25f, 1.0f, 4, 3, 5, 3),
    RushCarSpec("Muscle", 2, 0.56f, 12.0f, 0.62f, 0.85f, 1.5f, 3, 5, 2, 5),
    RushCarSpec("Hyper", 3, 0.52f, 13.2f, 0.56f, 1.15f, 1.2f, 5, 4, 4, 4),
)

internal val PAINTS = arrayOf(
    Color(0xFFE63946), Color(0xFF3A86FF), Color(0xFFFFC43D), Color(0xFFF2F2F7),
    Color(0xFF2B2D36), Color(0xFFB8A6FF), Color(0xFFFF7A1A), Color(0xFF22C55E),
)
internal val PAINT_NAMES = arrayOf("Red", "Blue", "Yellow", "White", "Black", "Lavender", "Orange", "Green")
internal val CARBON = Color(0xFF17181E)

internal val RIVAL_COLORS = arrayOf(
    Color(0xFF3A86FF), Color(0xFFFFC43D), Color(0xFF22C55E), Color(0xFFFF7A1A),
    Color(0xFFB8A6FF), Color(0xFF00D1D1), Color(0xFFFF4FA3), Color(0xFFE63946), Color(0xFFF2F2F7),
)
internal val TRAFFIC_COLORS = arrayOf(
    Color(0xFFB8BCC6), Color(0xFF4B4F5A), Color(0xFFD9CBA8), Color(0xFF2C3E66),
    Color(0xFF7A2E3A), Color(0xFFE8E8EC), Color(0xFF5B6B5A), Color(0xFF8C6A4F),
)

/** A car on the road that isn't you: kind 0 = traffic, 1 = rival racer. */
internal class RushCar(
    val kind: Int, val style: Int, val w: Float, val len: Float,
    var x: Float, var z: Float, var speed: Float, val body: Color,
) {
    var targetX = x
    var top = speed
    var changing = false
    var passed = false
    var minGap = 9f
    var smashed = false
    var bumpT = 0f
    var vx = 0f
    var lift = 0f
    var liftV = 0f
    var spin = 0f
    var react = 0f
    var cool = 0f
    var brake = 0f
    var dz = 0f
    var seg = 0
    var glow = Color.Transparent
    var hit = false
    var moving = false
}

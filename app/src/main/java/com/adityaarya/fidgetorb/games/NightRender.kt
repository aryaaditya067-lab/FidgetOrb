package com.adityaarya.fidgetorb.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A batch of coloured triangles drawn with one Canvas.drawVertices call.
 * Sorted batches keep polygons and paint them far to near (painter's algorithm).
 */
internal class NvBatch(private val maxV: Int, private val maxP: Int, private val sorted: Boolean) {
    val xy = FloatArray(maxV * 2)
    val col = IntArray(maxV * 2)          // oversized on purpose: older Android checks colours against the float count
    var nv = 0
    private val pS = IntArray(maxP)
    private val pN = IntArray(maxP)
    private val keys = LongArray(maxP)
    var np = 0
    val idx = ShortArray(maxV * 3)
    var ni = 0

    fun reset() {
        nv = 0
        np = 0
        ni = 0
    }

    fun room(n: Int): Boolean = nv + n <= maxV && np < maxP && ni + (n - 2) * 3 <= idx.size

    fun vert(x: Float, y: Float, c: Int): Int {
        xy[nv * 2] = x
        xy[nv * 2 + 1] = y
        col[nv] = c
        return nv++
    }

    fun tri(a: Int, b: Int, c: Int) {
        if (ni + 3 > idx.size) return
        idx[ni++] = a.toShort()
        idx[ni++] = b.toShort()
        idx[ni++] = c.toShort()
    }

    private fun fan(s: Int, n: Int) {
        for (k in 1 until n - 1) tri(s, s + k, s + k + 1)
    }

    fun poly(start: Int, n: Int, depth: Float) {
        if (!sorted) {
            fan(start, n)
            return
        }
        if (np >= maxP) return
        pS[np] = start
        pN[np] = n
        val d = ((MAXD - depth).coerceIn(0f, MAXD) * 1024f).toLong()
        keys[np] = (d shl 22) or np.toLong()
        np++
    }

    /** Sort polygons far to near and build the index list. */
    fun finish() {
        if (!sorted || np == 0) return
        java.util.Arrays.sort(keys, 0, np)
        for (i in 0 until np) {
            val p = (keys[i] and 0x3FFFFF).toInt()
            fan(pS[p], pN[p])
        }
    }

    companion object {
        const val MAXD = 64f
    }
}

/** 3x4 affine matrix; every op post-multiplies (this = this * op), like walking down a skeleton. */
internal class NvM {
    var a = 1f
    var b = 0f
    var c = 0f
    var tx = 0f
    var d = 0f
    var e = 1f
    var f = 0f
    var ty = 0f
    var g = 0f
    var h = 0f
    var i = 1f
    var tz = 0f

    fun set(o: NvM): NvM {
        a = o.a; b = o.b; c = o.c; tx = o.tx
        d = o.d; e = o.e; f = o.f; ty = o.ty
        g = o.g; h = o.h; i = o.i; tz = o.tz
        return this
    }

    fun ident(): NvM {
        a = 1f; b = 0f; c = 0f; tx = 0f
        d = 0f; e = 1f; f = 0f; ty = 0f
        g = 0f; h = 0f; i = 1f; tz = 0f
        return this
    }

    fun move(x: Float, y: Float, z: Float): NvM {
        tx += a * x + b * y + c * z
        ty += d * x + e * y + f * z
        tz += g * x + h * y + i * z
        return this
    }

    fun rx(t: Float): NvM {
        val cs = cos(t)
        val sn = sin(t)
        val b1 = b * cs + c * sn
        val c1 = -b * sn + c * cs
        val e1 = e * cs + f * sn
        val f1 = -e * sn + f * cs
        val h1 = h * cs + i * sn
        val i1 = -h * sn + i * cs
        b = b1; c = c1; e = e1; f = f1; h = h1; i = i1
        return this
    }

    fun ry(t: Float): NvM {
        val cs = cos(t)
        val sn = sin(t)
        val a1 = a * cs - c * sn
        val c1 = a * sn + c * cs
        val d1 = d * cs - f * sn
        val f1 = d * sn + f * cs
        val g1 = g * cs - i * sn
        val i1 = g * sn + i * cs
        a = a1; c = c1; d = d1; f = f1; g = g1; i = i1
        return this
    }

    fun rz(t: Float): NvM {
        val cs = cos(t)
        val sn = sin(t)
        val a1 = a * cs + b * sn
        val b1 = -a * sn + b * cs
        val d1 = d * cs + e * sn
        val e1 = -d * sn + e * cs
        val g1 = g * cs + h * sn
        val h1 = -g * sn + h * cs
        a = a1; b = b1; d = d1; e = e1; g = g1; h = h1
        return this
    }

    fun scale(s: Float): NvM {
        a *= s; b *= s; c *= s
        d *= s; e *= s; f *= s
        g *= s; h *= s; i *= s
        return this
    }

    fun px(x: Float, y: Float, z: Float) = a * x + b * y + c * z + tx
    fun py(x: Float, y: Float, z: Float) = d * x + e * y + f * z + ty
    fun pz(x: Float, y: Float, z: Float) = g * x + h * y + i * z + tz
}

private const val MOON_X = -0.4417f
private const val MOON_Y = 0.4719f
private const val MOON_Z = 0.7630f
private const val AMB_R = 0.050f
private const val AMB_G = 0.056f
private const val AMB_B = 0.086f
private const val MOONC_R = 0.20f
private const val MOONC_G = 0.24f
private const val MOONC_B = 0.38f
private const val NEAR_G = 0.5f
private const val SPOT_K = 1f / (NV.SPOT_IN - NV.SPOT_OUT)
private const val TONE_K = 1f + NV.EXPOSURE

private val SKIN = floatArrayOf(0.42f, 0.47f, 0.37f, 0.47f, 0.46f, 0.40f, 0.38f, 0.43f, 0.38f)
private val SHIRT = floatArrayOf(
    0.40f, 0.38f, 0.33f, 0.36f, 0.12f, 0.10f, 0.16f, 0.22f, 0.33f, 0.26f, 0.29f, 0.18f, 0.31f, 0.26f, 0.22f,
)
private val PANTS = floatArrayOf(0.12f, 0.12f, 0.16f, 0.22f, 0.17f, 0.12f, 0.10f, 0.14f, 0.22f)

// gun parts: centre xyz, half xyz, rgb, group (0 body, 1 slide/pump, 2 hands), emissive
private val PISTOL = floatArrayOf(
    0f, 0.036f, 0.055f, 0.0165f, 0.0165f, 0.108f, 0.16f, 0.16f, 0.17f, 1f, 0f,
    0f, 0.010f, 0.040f, 0.0150f, 0.0110f, 0.090f, 0.11f, 0.11f, 0.12f, 0f, 0f,
    0f, -0.013f, 0.115f, 0.0165f, 0.0135f, 0.042f, 0.20f, 0.20f, 0.21f, 0f, 0f,
    0f, -0.013f, 0.1575f, 0.012f, 0.010f, 0.0012f, 1.0f, 0.95f, 0.8f, 0f, 1f,
    0f, -0.055f, -0.018f, 0.0145f, 0.056f, 0.025f, 0.09f, 0.09f, 0.10f, 0f, 0f,
    0f, -0.013f, 0.022f, 0.004f, 0.012f, 0.024f, 0.09f, 0.09f, 0.10f, 0f, 0f,
    0f, 0.056f, 0.150f, 0.003f, 0.0045f, 0.004f, 0.12f, 0.12f, 0.12f, 1f, 0f,
    0f, 0.056f, -0.040f, 0.009f, 0.0045f, 0.004f, 0.12f, 0.12f, 0.12f, 1f, 0f,
    0.004f, -0.048f, -0.016f, 0.026f, 0.048f, 0.034f, 0.42f, 0.32f, 0.26f, 2f, 0f,
    0.019f, 0.008f, 0.016f, 0.008f, 0.008f, 0.030f, 0.42f, 0.32f, 0.26f, 2f, 0f,
    -0.022f, -0.050f, 0.004f, 0.018f, 0.044f, 0.036f, 0.40f, 0.30f, 0.25f, 2f, 0f,
    0.032f, -0.095f, -0.130f, 0.038f, 0.040f, 0.090f, 0.10f, 0.11f, 0.13f, 2f, 0f,
    -0.036f, -0.092f, -0.100f, 0.036f, 0.038f, 0.085f, 0.10f, 0.11f, 0.13f, 2f, 0f,
)
private val SHOTGUN = floatArrayOf(
    0f, 0.022f, 0.200f, 0.011f, 0.011f, 0.260f, 0.10f, 0.10f, 0.11f, 0f, 0f,
    0f, -0.004f, 0.160f, 0.010f, 0.010f, 0.210f, 0.09f, 0.09f, 0.10f, 0f, 0f,
    0f, -0.006f, 0.130f, 0.021f, 0.021f, 0.075f, 0.30f, 0.17f, 0.08f, 1f, 0f,
    0f, 0.008f, -0.055f, 0.019f, 0.030f, 0.075f, 0.12f, 0.12f, 0.13f, 0f, 0f,
    0f, -0.030f, -0.215f, 0.018f, 0.040f, 0.110f, 0.28f, 0.16f, 0.08f, 0f, 0f,
    0f, 0.035f, 0.455f, 0.003f, 0.004f, 0.003f, 0.80f, 0.80f, 0.70f, 0f, 0f,
    0f, -0.024f, 0.340f, 0.014f, 0.012f, 0.030f, 0.20f, 0.20f, 0.21f, 0f, 0f,
    0f, -0.024f, 0.3705f, 0.010f, 0.009f, 0.0012f, 1.0f, 0.95f, 0.8f, 0f, 1f,
    0.004f, -0.032f, -0.120f, 0.026f, 0.045f, 0.034f, 0.42f, 0.32f, 0.26f, 2f, 0f,
    -0.004f, -0.030f, 0.130f, 0.027f, 0.030f, 0.045f, 0.40f, 0.30f, 0.25f, 1f, 0f,
    0.030f, -0.080f, -0.230f, 0.040f, 0.040f, 0.090f, 0.10f, 0.11f, 0.13f, 2f, 0f,
    -0.040f, -0.075f, 0.020f, 0.040f, 0.040f, 0.100f, 0.10f, 0.11f, 0.13f, 1f, 0f,
)

/** The Night Village camera, lighting and polygon pipeline. One per game screen. */
internal class NvRender(val w: NvWorld) {
    var width = 1f
    var height = 1f
    var cx = 0f
    var cy = 0f
    var r = 1f
    var fr = 1f
    var far = NV.FAR

    var ex = 0f
    var ey = NV.EYE
    var ez = 0f
    var yaw = 0f
    var pitch = NV.PITCH
    var cyw = 1f
    var syw = 0f
    var cp = 1f
    var sp = 0f
    var fwX = 0f
    var fwY = 0f
    var fwZ = 1f
    var rtX = 1f
    var rtZ = 0f
    var upX = 0f
    var upY = 1f
    var upZ = 0f

    // torch (follows the aim), muzzle flash light, lightning, dawn
    var tpx = 0f
    var tpy = 0f
    var tpz = 0f
    var tdx = 0f
    var tdy = 0f
    var tdz = 1f
    var torchI = NV.TORCH
    var mfx = 0f
    var mfy = 0f
    var mfz = 0f
    var mfI = 0f
    var lightning = 0f
    var dawn = 0f
    var fogK = NV.FOG
    var fogR = 0.020f
    var fogG = 0.025f
    var fogB = 0.042f
    val flick = FloatArray(32) { 1f }

    val ground = NvBatch(7000, 1, false)
    val objs = NvBatch(26000, 9000, true)
    val glow = NvBatch(6000, 1, false)
    val gun = NvBatch(1000, 300, true)

    private val tvx = FloatArray(w.nv)
    private val tvy = FloatArray(w.nv)
    private val tvz = FloatArray(w.nv)
    private val ngv = (w.gw + 1) * (w.gh + 1)
    private val gStamp = IntArray(ngv)
    private val gIdx = IntArray(ngv)
    private val gVx = FloatArray(ngv)
    private val gVy = FloatArray(ngv)
    private val gVz = FloatArray(ngv)
    private val gCr = FloatArray(ngv)
    private val gCg = FloatArray(ngv)
    private val gCb = FloatArray(ngv)
    private var stamp = 0
    val glowLamp = IntArray(w.ng) { -1 }

    private val ix = FloatArray(16)
    private val iy = FloatArray(16)
    private val iz = FloatArray(16)
    private val ir = FloatArray(16)
    private val ig = FloatArray(16)
    private val ib = FloatArray(16)
    private val ia = FloatArray(16)
    private val ox = FloatArray(24)
    private val oy = FloatArray(24)
    private val oz = FloatArray(24)
    private val oR = FloatArray(24)
    private val oG = FloatArray(24)
    private val oB = FloatArray(24)
    private val oA = FloatArray(24)
    private val psx = FloatArray(24)
    private val psy = FloatArray(24)

    // outputs of view() and shade()
    var qx = 0f
    var qy = 0f
    var qz = 0f
    private var lr = 0f
    private var lg = 0f
    private var lb = 0f

    // per-object lamp for moving things
    private var oLx = 0f
    private var oLy = 0f
    private var oLz = 0f
    private var oLi = 0f

    private val m0 = NvM()
    private val m1 = NvM()
    private val m2 = NvM()
    private val m3 = NvM()
    private val m4 = NvM()

    init {
        for (k in 0 until w.ng) {
            val gx = w.glow[k * 10]
            val gy = w.glow[k * 10 + 1]
            val gz = w.glow[k * 10 + 2]
            for (l in 0 until w.nl) {
                val dx = gx - w.lampX[l]
                val dy = gy - w.lampY[l]
                val dz = gz - w.lampZ[l]
                if (dx * dx + dy * dy + dz * dz < 0.2f) glowLamp[k] = l
            }
        }
    }

    fun setScreen(wd: Float, ht: Float) {
        width = wd
        height = ht
        cx = wd / 2f
        cy = ht / 2f
        r = min(wd, ht) / 2f
        fr = NV.FOCAL * r
    }

    fun setCamera(x: Float, y: Float, z: Float, yw: Float, pt: Float) {
        ex = x
        ey = y
        ez = z
        yaw = yw
        pitch = pt
        cyw = cos(yw)
        syw = sin(yw)
        cp = cos(pt)
        sp = sin(pt)
        fwX = syw * cp
        fwY = sp
        fwZ = cyw * cp
        rtX = cyw
        rtZ = -syw
        upX = -sp * syw
        upY = cp
        upZ = -sp * cyw
    }

    /** World point to view space -> [qx], [qy], [qz]. */
    fun view(wx: Float, wy: Float, wz: Float) {
        val dx = wx - ex
        val dy = wy - ey
        val dz = wz - ez
        val xc = dx * cyw - dz * syw
        val zc = dx * syw + dz * cyw
        qx = xc
        qy = dy * cp - zc * sp
        qz = dy * sp + zc * cp
    }

    /** Screen position (relative to the screen centre) of a world point, or false when behind. */
    fun screenOf(wx: Float, wy: Float, wz: Float): Boolean {
        view(wx, wy, wz)
        if (qz < NV.NEAR) return false
        val k = fr / qz
        qx *= k
        qy = -qy * k
        return true
    }

    /** World direction for a screen offset (relative to the centre): -> qx qy qz (unit). */
    fun rayDir(sx: Float, sy: Float) {
        val vx = sx / fr
        val vy = -sy / fr
        var dx = rtX * vx + upX * vy + fwX
        var dy = upY * vy + fwY
        var dz = rtZ * vx + upZ * vy + fwZ
        val l = 1f / sqrt(dx * dx + dy * dy + dz * dz)
        dx *= l
        dy *= l
        dz *= l
        qx = dx
        qy = dy
        qz = dz
    }

    private fun tone(c: Float): Float = if (c <= 0f) 0f else c * TONE_K / (1f + NV.EXPOSURE * c)

    private fun pack(r: Float, g: Float, b: Float, a: Float): Int {
        val ri = (tone(r) * 255f).toInt().coerceIn(0, 255)
        val gi = (tone(g) * 255f).toInt().coerceIn(0, 255)
        val bi = (tone(b) * 255f).toInt().coerceIn(0, 255)
        val ai = (a * 255f).toInt().coerceIn(0, 255)
        return (ai shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun packRaw(r: Float, g: Float, b: Float): Int {
        val ri = (r * 255f).toInt().coerceIn(0, 255)
        val gi = (g * 255f).toInt().coerceIn(0, 255)
        val bi = (b * 255f).toInt().coerceIn(0, 255)
        return (255 shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    /** Light one surface point. s* = baked ambient+moon, l* = baked lamp (already flickered). -> lr lg lb */
    private fun shade(
        wx: Float, wy: Float, wz: Float, nx: Float, ny: Float, nz: Float,
        br: Float, bg: Float, bb: Float, sr: Float, sg: Float, sb: Float, lmr: Float, lmg: Float, lmb: Float,
    ) {
        val vx = wx - tpx
        val vy = wy - tpy
        val vz = wz - tpz
        val d2 = vx * vx + vy * vy + vz * vz + 1e-4f
        val inv = 1f / sqrt(d2)
        var spot = ((vx * tdx + vy * tdy + vz * tdz) * inv - NV.SPOT_OUT) * SPOT_K
        spot = spot.coerceIn(0f, 1f)
        spot = spot * spot * (3f - 2f * spot)
        spot = 0.10f + 0.90f * spot
        val lam = (-(vx * nx + vy * ny + vz * nz) * inv).coerceAtLeast(0f)
        val t = torchI * spot * (0.25f + 0.75f * lam) / (1f + d2 * NV.TORCH_FALL)
        var tr = t
        var tg = t * 0.93f
        var tb = t * 0.80f
        if (mfI > 0.01f) {
            val mx = wx - mfx
            val my = wy - mfy
            val mz = wz - mfz
            val m2 = mx * mx + my * my + mz * mz + 1e-4f
            val mi = 1f / sqrt(m2)
            val ml = (-(mx * nx + my * ny + mz * nz) * mi).coerceAtLeast(0f)
            val m = mfI * (0.3f + 0.7f * ml) / (1f + m2 * 0.06f)
            tr += m
            tg += m * 0.75f
            tb += m * 0.42f
        }
        if (lightning > 0.01f) {
            val l = lightning * (0.35f + 0.65f * max(0f, ny))
            tr += l * 0.55f
            tg += l * 0.62f
            tb += l * 0.85f
        }
        if (dawn > 0.01f) {
            val l = dawn * (0.6f + 0.4f * max(0f, ny))
            tr += l * 0.62f
            tg += l * 0.46f
            tb += l * 0.40f
        }
        val d = d2 * inv
        val ff = exp(-d * fogK)
        val nf = 1f - ff
        lr = (sr + lmr + br * tr) * ff + fogR * nf
        lg = (sg + lmg + bg * tg) * ff + fogG * nf
        lb = (sb + lmb + bb * tb) * ff + fogB * nf
    }

    /** Clip the scratch polygon (ix..ia, view space) at the near plane, project it and add it to [b]. */
    private fun emit(b: NvBatch, n: Int, bias: Float, nearZ: Float = NV.NEAR, raw: Boolean = false): Boolean {
        var m = 0
        var allIn = true
        for (k in 0 until n) {
            if (iz[k] < nearZ) {
                allIn = false
                break
            }
        }
        if (allIn) {
            for (k in 0 until n) {
                ox[k] = ix[k]; oy[k] = iy[k]; oz[k] = iz[k]
                oR[k] = ir[k]; oG[k] = ig[k]; oB[k] = ib[k]; oA[k] = ia[k]
            }
            m = n
        } else {
            for (k in 0 until n) {
                val j = if (k + 1 == n) 0 else k + 1
                val za = iz[k]
                val zb = iz[j]
                val ina = za >= nearZ
                val inb = zb >= nearZ
                if (ina) {
                    ox[m] = ix[k]; oy[m] = iy[k]; oz[m] = za
                    oR[m] = ir[k]; oG[m] = ig[k]; oB[m] = ib[k]; oA[m] = ia[k]
                    m++
                }
                if (ina != inb) {
                    val t = (nearZ - za) / (zb - za)
                    ox[m] = ix[k] + (ix[j] - ix[k]) * t
                    oy[m] = iy[k] + (iy[j] - iy[k]) * t
                    oz[m] = nearZ
                    oR[m] = ir[k] + (ir[j] - ir[k]) * t
                    oG[m] = ig[k] + (ig[j] - ig[k]) * t
                    oB[m] = ib[k] + (ib[j] - ib[k]) * t
                    oA[m] = ia[k] + (ia[j] - ia[k]) * t
                    m++
                }
            }
        }
        if (m < 3 || !b.room(m)) return false
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var dsum = 0f
        for (k in 0 until m) {
            val inv = fr / oz[k]
            val sx = cx + ox[k] * inv
            val sy = cy - oy[k] * inv
            psx[k] = sx
            psy[k] = sy
            if (sx < minX) minX = sx
            if (sx > maxX) maxX = sx
            if (sy < minY) minY = sy
            if (sy > maxY) maxY = sy
            dsum += oz[k]
        }
        if (maxX < -4f || minX > width + 4f || maxY < -4f || minY > height + 4f) return false
        val start = b.nv
        for (k in 0 until m) {
            b.vert(psx[k], psy[k], if (raw) packRaw(oR[k], oG[k], oB[k]) else pack(oR[k], oG[k], oB[k], oA[k]))
        }
        b.poly(start, m, dsum / m + bias)
        return true
    }

    fun begin() {
        ground.reset()
        objs.reset()
        glow.reset()
        gun.reset()
        stamp++
    }

    // ------------------------------------------------------------ ground

    private fun prepG(v: Int, gw1: Int) {
        if (gStamp[v] == stamp) return
        gStamp[v] = stamp
        gIdx[v] = -1
        val i = v % gw1
        val j = v / gw1
        val x = w.gx0 + i * w.gs
        val z = w.gz0 + j * w.gs
        view(x, 0f, z)
        gVx[v] = qx
        gVy[v] = qy
        gVz[v] = qz
        val li = w.gLamp[v]
        val fk = if (li >= 0) flick[li] else 1f
        shade(x, 0f, z, 0f, 1f, 0f, w.gBR[v], w.gBG[v], w.gBB[v], w.gSR[v], w.gSG[v], w.gSB[v],
            w.gLR[v] * fk, w.gLG[v] * fk, w.gLB[v] * fk)
        gCr[v] = lr
        gCg[v] = lg
        gCb[v] = lb
    }

    private fun gVert(v: Int): Int {
        if (gIdx[v] >= 0) return gIdx[v]
        if (!ground.room(3)) return -1
        val inv = fr / gVz[v]
        val id = ground.vert(cx + gVx[v] * inv, cy - gVy[v] * inv, pack(gCr[v], gCg[v], gCb[v], 1f))
        gIdx[v] = id
        return id
    }

    fun groundPass() {
        val gw1 = w.gw + 1
        val gs = w.gs
        val tanH = 1f / NV.FOCAL * 1.2f
        val fx = syw
        val fz = cyw
        val rx = cyw
        val rz = -syw
        val fd = far + gs
        var x0 = ex - fx * 2f - abs(rx) * 2f
        var x1 = ex - fx * 2f + abs(rx) * 2f
        var z0 = ez - fz * 2f - abs(rz) * 2f
        var z1 = ez - fz * 2f + abs(rz) * 2f
        for (s in -1..1 step 2) {
            val px = ex + fx * fd + rx * fd * tanH * s
            val pz = ez + fz * fd + rz * fd * tanH * s
            x0 = min(x0, px)
            x1 = max(x1, px)
            z0 = min(z0, pz)
            z1 = max(z1, pz)
        }
        x0 = min(x0, ex - 2f)
        x1 = max(x1, ex + 2f)
        z0 = min(z0, ez - 2f)
        z1 = max(z1, ez + 2f)
        val i0 = floor((x0 - w.gx0) / gs).toInt().coerceIn(0, w.gw - 1)
        val i1 = floor((x1 - w.gx0) / gs).toInt().coerceIn(0, w.gw - 1)
        val j0 = floor((z0 - w.gz0) / gs).toInt().coerceIn(0, w.gh - 1)
        val j1 = floor((z1 - w.gz0) / gs).toInt().coerceIn(0, w.gh - 1)
        for (j in j0..j1) {
            for (i in i0..i1) {
                val dx = w.gx0 + (i + 0.5f) * gs - ex
                val dz = w.gz0 + (j + 0.5f) * gs - ez
                val ff = dx * fx + dz * fz
                if (ff < -gs * 1.5f) continue
                if (dx * dx + dz * dz > fd * fd) continue
                val fs = dx * rx + dz * rz
                if (abs(fs) > (max(ff, 0f) + gs * 2f) * tanH + gs * 1.5f) continue
                val v00 = j * gw1 + i
                val v10 = v00 + 1
                val v01 = v00 + gw1
                val v11 = v01 + 1
                prepG(v00, gw1)
                prepG(v10, gw1)
                prepG(v11, gw1)
                prepG(v01, gw1)
                if (gVz[v00] >= NEAR_G && gVz[v10] >= NEAR_G && gVz[v11] >= NEAR_G && gVz[v01] >= NEAR_G) {
                    val a = gVert(v00)
                    val b = gVert(v10)
                    val c = gVert(v11)
                    val d = gVert(v01)
                    if (a < 0 || b < 0 || c < 0 || d < 0) continue
                    ground.tri(a, b, c)
                    ground.tri(a, c, d)
                } else {
                    var k = 0
                    for (v in intArrayOf4(v00, v10, v11, v01)) {
                        ix[k] = gVx[v]; iy[k] = gVy[v]; iz[k] = gVz[v]
                        ir[k] = gCr[v]; ig[k] = gCg[v]; ib[k] = gCb[v]; ia[k] = 1f
                        k++
                    }
                    emit(ground, 4, 0f, NEAR_G)
                }
            }
        }
    }

    private val quadIdx = IntArray(4)
    private fun intArrayOf4(a: Int, b: Int, c: Int, d: Int): IntArray {
        quadIdx[0] = a
        quadIdx[1] = b
        quadIdx[2] = c
        quadIdx[3] = d
        return quadIdx
    }

    /** Blood pool on the ground (drawn with the ground, so always under everything else). */
    fun decal(dc: NvDecal) {
        val n = 9
        if (!ground.room(n)) return
        view(dc.x, 0.02f, dc.z)
        if (qz < NEAR_G || qz > far) return
        for (k in 0 until n) {
            val a = k * 6.2831853f / n
            val wob = 0.72f + 0.28f * sin(dc.seed * 1.7f + k * 2.3f)
            val px = dc.x + cos(a) * dc.rad * wob
            val pz = dc.z + sin(a) * dc.rad * wob * 0.9f
            view(px, 0.02f, pz)
            ix[k] = qx; iy[k] = qy; iz[k] = qz
            shade(px, 0.02f, pz, 0f, 1f, 0f, 0.26f, 0.025f, 0.02f, 0.26f * AMB_R, 0.025f * AMB_G, 0.02f * AMB_B, 0f, 0f, 0f)
            ir[k] = lr * 1.1f + 0.012f
            ig[k] = lg
            ib[k] = lb
            ia[k] = 0.88f
        }
        emit(ground, n, 0f, NEAR_G)
    }

    // ------------------------------------------------------------ static village

    fun staticPass() {
        val tanH = 1f / NV.FOCAL
        for (p in 0 until w.np) {
            val rad = w.pR[p]
            val dxp = w.pCx[p] - ex
            val dyp = w.pCy[p] - ey
            val dzp = w.pCz[p] - ez
            if (dxp * dxp + dyp * dyp + dzp * dzp > (far + rad) * (far + rad)) continue
            view(w.pCx[p], w.pCy[p], w.pCz[p])
            if (qz < NV.NEAR - rad) continue
            val mg = rad * 1.3f
            if (abs(qx) > qz * tanH + mg) continue
            if (abs(qy) > qz * tanH + mg) continue
            for (v in w.pV0[p] until w.pV1[p]) {
                view(w.vx[v], w.vy[v], w.vz[v])
                tvx[v] = qx
                tvy[v] = qy
                tvz[v] = qz
            }
            for (f in w.pF0[p] until w.pF1[p]) {
                val c0 = w.fC0[f]
                val v0 = w.cV[c0]
                var nx = w.fNx[f]
                var ny = w.fNy[f]
                var nz = w.fNz[f]
                val fl = w.fFlag[f]
                val dot = nx * (ex - w.vx[v0]) + ny * (ey - w.vy[v0]) + nz * (ez - w.vz[v0])
                if (dot <= 0f) {
                    if ((fl and 2) == 0) continue
                    nx = -nx
                    ny = -ny
                    nz = -nz
                }
                val n = w.fN[f]
                var front = false
                var near = false
                for (k in 0 until n) {
                    val z = tvz[w.cV[c0 + k]]
                    if (z >= NV.NEAR) front = true
                    if (z < far) near = true
                }
                if (!front || !near) continue
                if ((fl and 1) != 0) {
                    for (k in 0 until n) {
                        val c = c0 + k
                        val v = w.cV[c]
                        ix[k] = tvx[v]; iy[k] = tvy[v]; iz[k] = tvz[v]
                        val dd = sqrt(tvx[v] * tvx[v] + tvy[v] * tvy[v] + tvz[v] * tvz[v])
                        val ff = exp(-dd * fogK * 0.55f)
                        ir[k] = w.cSR[c] * ff + fogR * (1f - ff)
                        ig[k] = w.cSG[c] * ff + fogG * (1f - ff)
                        ib[k] = w.cSB[c] * ff + fogB * (1f - ff)
                        ia[k] = 1f
                    }
                } else {
                    val br = w.fR[f]
                    val bg = w.fG[f]
                    val bb = w.fB[f]
                    for (k in 0 until n) {
                        val c = c0 + k
                        val v = w.cV[c]
                        ix[k] = tvx[v]; iy[k] = tvy[v]; iz[k] = tvz[v]
                        val li = w.cLamp[c]
                        val fk = if (li >= 0) flick[li] else 1f
                        shade(w.vx[v], w.vy[v], w.vz[v], nx, ny, nz, br, bg, bb, w.cSR[c], w.cSG[c], w.cSB[c],
                            w.cLR[c] * fk, w.cLG[c] * fk, w.cLB[c] * fk)
                        ir[k] = lr; ig[k] = lg; ib[k] = lb; ia[k] = 1f
                    }
                }
                emit(objs, n, w.fBias[f])
            }
        }
    }

    // ------------------------------------------------------------ moving things

    /** Pick the strongest street lamp for an object at (x, y, z); used for every face of it. */
    fun objLamp(x: Float, y: Float, z: Float) {
        oLi = 0f
        var best = 0f
        for (l in 0 until w.nl) {
            val dx = w.lampX[l] - x
            val dy = w.lampY[l] - y
            val dz = w.lampZ[l] - z
            val d2 = dx * dx + dy * dy + dz * dz
            if (d2 > 90f) continue
            val v = NV.LAMP_I * flick[l] / (1f + NV.LAMP_FALL * d2)
            if (v > best) {
                best = v
                oLx = w.lampX[l]
                oLy = w.lampY[l]
                oLz = w.lampZ[l]
                oLi = flick[l]
            }
        }
    }

    private val fx4 = FloatArray(8)
    private val fy4 = FloatArray(8)
    private val fz4 = FloatArray(8)
    private val gx4 = FloatArray(8)
    private val gy4 = FloatArray(8)
    private val gz4 = FloatArray(8)

    /** One quad of a moving object: centre P, half-edges U and V, unit normal N. Clipped at the ground. */
    private fun face4(
        px: Float, py: Float, pz: Float, ux: Float, uy: Float, uz: Float, vx: Float, vy: Float, vz: Float,
        nx: Float, ny: Float, nz: Float, br: Float, bg: Float, bb: Float, emissive: Boolean, flash: Float, bias: Float,
        b: NvBatch,
    ) {
        if (nx * (ex - px) + ny * (ey - py) + nz * (ez - pz) <= 0f) return
        var below = 0
        for (k in 0 until 4) {
            val su = if (k == 1 || k == 2) 1f else -1f
            val sv = if (k >= 2) 1f else -1f
            fx4[k] = px + ux * su + vx * sv
            fy4[k] = py + uy * su + vy * sv
            fz4[k] = pz + uz * su + vz * sv
            if (fy4[k] < 0f) below++
        }
        if (below == 4) return
        var m = 0
        if (below == 0) {
            for (k in 0 until 4) {
                gx4[k] = fx4[k]; gy4[k] = fy4[k]; gz4[k] = fz4[k]
            }
            m = 4
        } else {
            // there is no depth buffer, so whatever is under the ground must be cut away here
            for (k in 0 until 4) {
                val j = if (k == 3) 0 else k + 1
                val ya = fy4[k]
                val yb = fy4[j]
                if (ya >= 0f) {
                    gx4[m] = fx4[k]; gy4[m] = ya; gz4[m] = fz4[k]
                    m++
                }
                if ((ya >= 0f) != (yb >= 0f)) {
                    val t = ya / (ya - yb)
                    gx4[m] = fx4[k] + (fx4[j] - fx4[k]) * t
                    gy4[m] = 0f
                    gz4[m] = fz4[k] + (fz4[j] - fz4[k]) * t
                    m++
                }
            }
            if (m < 3) return
        }
        val mo = max(0f, nx * MOON_X + ny * MOON_Y + nz * MOON_Z)
        val sr = br * (AMB_R + MOONC_R * mo)
        val sg = bg * (AMB_G + MOONC_G * mo)
        val sb = bb * (AMB_B + MOONC_B * mo)
        var lmr = 0f
        var lmg = 0f
        var lmb = 0f
        if (oLi > 0f && !emissive) {
            val dx = oLx - px
            val dy = oLy - py
            val dz = oLz - pz
            val d2 = dx * dx + dy * dy + dz * dz
            val cs = (nx * dx + ny * dy + nz * dz) / sqrt(d2 + 1e-4f)
            if (cs > 0f) {
                val v = NV.LAMP_I * oLi * cs / (1f + NV.LAMP_FALL * d2)
                lmr = br * v
                lmg = bg * v * 0.60f
                lmb = bb * v * 0.28f
            }
        }
        for (k in 0 until m) {
            val wx = gx4[k]
            val wy = gy4[k]
            val wz = gz4[k]
            view(wx, wy, wz)
            ix[k] = qx; iy[k] = qy; iz[k] = qz
            if (emissive) {
                val dd = sqrt(qx * qx + qy * qy + qz * qz)
                val ff = exp(-dd * fogK * 0.5f)
                ir[k] = br * ff + fogR * (1f - ff)
                ig[k] = bg * ff + fogG * (1f - ff)
                ib[k] = bb * ff + fogB * (1f - ff)
            } else {
                shade(wx, wy, wz, nx, ny, nz, br, bg, bb, sr, sg, sb, lmr, lmg, lmb)
                ir[k] = lr; ig[k] = lg; ib[k] = lb
                if (flash > 0f) {
                    ir[k] += (1.4f - ir[k]) * flash
                    ig[k] += (1.3f - ig[k]) * flash
                    ib[k] += (1.2f - ib[k]) * flash
                }
            }
            ia[k] = 1f
        }
        emit(b, m, bias)
    }

    /** Soft contact shadow on the ground under something standing there. */
    fun blob(x: Float, z: Float, rad: Float, alpha: Float) {
        val n = 10
        if (!ground.room(n + 1)) return
        view(x, 0.015f, z)
        if (qz < NEAR_G + rad || qz > far) return
        val ccx = cx + qx * fr / qz
        val ccy = cy - qy * fr / qz
        for (k in 0 until n) {
            val a = k * 6.2831853f / n
            view(x + cos(a) * rad, 0.015f, z + sin(a) * rad * 0.85f)
            if (qz < NEAR_G) return
            psx[k] = cx + qx * fr / qz
            psy[k] = cy - qy * fr / qz
        }
        val ai = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        val c0 = ground.vert(ccx, ccy, ai shl 24)
        val s0 = ground.nv
        for (k in 0 until n) ground.vert(psx[k], psy[k], 0)
        for (k in 0 until n) ground.tri(c0, s0 + k, s0 + (k + 1) % n)
    }

    /** A box in the frame [M] (which may carry a uniform scale [sc]): local centre l, half sizes h. */
    fun box(
        M: NvM, lx: Float, ly: Float, lz: Float, hx: Float, hy: Float, hz: Float,
        br: Float, bg: Float, bb: Float, sc: Float, emissive: Boolean = false, frontOnly: Boolean = false,
        flash: Float = 0f, bias: Float = 0f,
    ) {
        val wx = M.px(lx, ly, lz)
        val wy = M.py(lx, ly, lz)
        val wz = M.pz(lx, ly, lz)
        val inv = 1f / sc
        val ax = M.a * hx
        val ay = M.d * hx
        val az = M.g * hx
        val bx = M.b * hy
        val by = M.e * hy
        val bz = M.h * hy
        val cx_ = M.c * hz
        val cy_ = M.f * hz
        val cz_ = M.i * hz
        if (!frontOnly) {
            face4(wx + ax, wy + ay, wz + az, bx, by, bz, cx_, cy_, cz_, M.a * inv, M.d * inv, M.g * inv, br, bg, bb, emissive, flash, bias, objs)
            face4(wx - ax, wy - ay, wz - az, cx_, cy_, cz_, bx, by, bz, -M.a * inv, -M.d * inv, -M.g * inv, br, bg, bb, emissive, flash, bias, objs)
            face4(wx + bx, wy + by, wz + bz, cx_, cy_, cz_, ax, ay, az, M.b * inv, M.e * inv, M.h * inv, br, bg, bb, emissive, flash, bias, objs)
            face4(wx - bx, wy - by, wz - bz, ax, ay, az, cx_, cy_, cz_, -M.b * inv, -M.e * inv, -M.h * inv, br, bg, bb, emissive, flash, bias, objs)
            face4(wx - cx_, wy - cy_, wz - cz_, bx, by, bz, ax, ay, az, -M.c * inv, -M.f * inv, -M.i * inv, br, bg, bb, emissive, flash, bias, objs)
        }
        face4(wx + cx_, wy + cy_, wz + cz_, ax, ay, az, bx, by, bz, M.c * inv, M.f * inv, M.i * inv, br, bg, bb, emissive, flash, bias, objs)
    }

    /** Draw one zombie and record where its head and body landed on screen for hit tests. */
    fun zombie(zb: NvZombie, time: Float) {
        val t = zb.type
        val sc = zb.scale
        val sd = zb.seed
        var sr = SKIN[(sd % 3) * 3]
        var sg = SKIN[(sd % 3) * 3 + 1]
        var sbl = SKIN[(sd % 3) * 3 + 2]
        var hr = SHIRT[(sd % 5) * 3]
        var hg = SHIRT[(sd % 5) * 3 + 1]
        var hb = SHIRT[(sd % 5) * 3 + 2]
        var pr = PANTS[(sd % 3) * 3]
        var pg = PANTS[(sd % 3) * 3 + 1]
        var pb = PANTS[(sd % 3) * 3 + 2]
        if (t == ZB) {
            sr = 0.36f; sg = 0.40f; sbl = 0.33f
            hr = sr * 0.9f; hg = sg * 0.9f; hb = sbl * 0.9f
            pr = 0.18f; pg = 0.14f; pb = 0.11f
        } else if (t == ZX) {
            sr = 0.40f; sg = 0.36f; sbl = 0.33f
            hr = 0.25f; hg = 0.22f; hb = 0.20f
            pr = 0.13f; pg = 0.12f; pb = 0.12f
        }
        val ph = zb.ph
        val sw = sin(ph)
        var hipY = 0.92f
        var lean = 0.12f
        var legA = 0.42f * sw
        var armL = -1.38f + 0.12f * sin(ph * 0.5f + 1f)
        var armR = -1.30f + 0.12f * sin(ph * 0.5f + 2.4f)
        var thx = 0.25f
        var thy = 0.32f
        var thz = 0.13f
        when (t) {
            ZR -> {
                lean = 0.42f
                legA = 0.85f * sw
                armL = -0.5f - 0.9f * sw
                armR = -0.5f + 0.9f * sw
            }
            ZC -> {
                hipY = 0.24f
                lean = 1.36f
                armL = -1.0f - 0.5f * sw
                armR = -1.0f + 0.5f * sw
            }
            ZB -> {
                lean = 0.3f
                armL = -0.75f + 0.2f * sw
                armR = -0.75f - 0.2f * sw
                thx = 0.31f; thy = 0.34f; thz = 0.18f
            }
            ZX -> {
                lean = 0.16f
                armL = -0.7f + 0.15f * sw
                armR = -0.5f + 0.15f * sw
                thx = 0.33f; thy = 0.37f; thz = 0.21f
            }
        }
        val raise = zb.arm
        if (raise > 0f) {
            if (t == ZX) {
                armR = armR + (-2.75f - armR) * raise
                armL = armL + (-1.4f - armL) * raise
            } else {
                armL += (-2.6f - armL) * raise
                armR += (-2.5f - armR) * raise
                lean += (-0.15f - lean) * raise
            }
        }
        if (zb.state == ST_TELL) lean = 0.55f
        if (zb.state == ST_CHARGE) {
            lean = 0.5f
            legA = 0.9f * sw
        }
        val flash = if (zb.flash > 0f) (zb.flash / 0.09f).coerceIn(0f, 1f) * 0.8f else 0f
        objLamp(zb.x, 1f, zb.z)

        val lie = sin(zb.fall)
        val rootY = if (t == ZC) zb.y - 0.1f * lie * sc else zb.y + 0.13f * lie * sc
        val root = m0.ident().move(zb.x, rootY, zb.z).ry(zb.yaw).rx(-zb.fall * zb.fallDir).scale(sc)
        val hip = m1.set(root).move(0f, hipY, 0f).rx(lean)
        // torso, with a bloody front on some of them
        box(hip, 0f, thy, 0f, thx, thy, thz, hr, hg, hb, sc, flash = flash)
        if (sd % 2 == 0 || t == ZX) {
            val bl = if (t == ZX) 0.55f else 0.4f
            box(hip, 0.04f, thy * 0.9f, thz + 0.006f, thx * 0.6f, thy * 0.55f, 0.006f,
                hr * (1 - bl) + 0.33f * bl, hg * (1 - bl) + 0.03f * bl, hb * (1 - bl) + 0.02f * bl, sc, frontOnly = true, flash = flash, bias = -0.03f)
        }
        if (t == ZX) {
            // apron
            box(hip, 0f, thy - 0.12f, thz + 0.015f, thx * 0.8f, thy + 0.06f, 0.02f, 0.47f, 0.27f, 0.24f, sc, flash = flash)
        }
        zb.cwx = hip.px(0f, thy, thz)
        zb.cwy = hip.py(0f, thy, thz)
        zb.cwz = hip.pz(0f, thy, thz)
        val neck = m2.set(hip).move(0f, thy * 2f, 0.02f)
        if (t == ZC) neck.rx(-0.85f + 0.25f * sin(ph * 0.5f)) else neck.rx(0.25f * sin(ph * 0.5f) + if (zb.state == ST_TELL) -0.4f else 0f)
        neck.rz(0.22f * sin(ph * 0.37f + sd))
        val hsx_ = if (t == ZX) 0.15f else 0.13f
        val hsy_ = if (t == ZX) 0.17f else 0.15f
        val hsz_ = if (t == ZX) 0.16f else 0.14f
        zb.hwx = neck.px(0f, hsy_, 0.02f)
        zb.hwy = neck.py(0f, hsy_, 0.02f)
        zb.hwz = neck.pz(0f, hsy_, 0.02f)
        if (!zb.headless) {
            if (t == ZX) box(neck, 0f, hsy_, 0.02f, hsx_, hsy_, hsz_, 0.33f, 0.27f, 0.18f, sc, flash = flash)
            else box(neck, 0f, hsy_, 0.02f, hsx_, hsy_, hsz_, sr, sg, sbl, sc, flash = flash)
            val jaw = m3.set(neck).move(0f, 0.04f, 0.10f).rx(zb.jaw)
            box(jaw, 0f, -0.03f, 0.03f, 0.1f, 0.035f, 0.07f, sr * 0.85f, sg * 0.8f, sbl * 0.8f, sc, flash = flash)
            val er: Float
            val eg: Float
            val eb: Float
            if (t == ZW || t == ZC) {
                er = 1.0f; eg = 0.85f; eb = 0.45f
            } else {
                er = 1.0f; eg = 0.22f; eb = 0.10f
            }
            for (s in -1..1 step 2) {
                box(neck, s * 0.055f, hsy_ * 1.13f, hsz_ + 0.026f, 0.032f, 0.016f, 0.004f, er, eg, eb, sc,
                    emissive = true, frontOnly = true, bias = -0.05f)
            }
        } else {
            box(neck, 0f, 0.02f, 0f, 0.06f, 0.03f, 0.06f, 0.35f, 0.02f, 0.02f, sc)
        }
        val aw = if (t == ZB || t == ZX) 0.09f else 0.065f
        for (s in -1..1 step 2) {
            val ap = if (s < 0) armL else armR
            val sh = m3.set(hip).move(s * (thx + 0.07f), thy * 1.75f, 0f).rx(ap).rz(-0.08f * s)
            box(sh, 0f, -0.31f, 0f, aw, 0.31f, aw, sr, sg, sbl, sc, flash = flash)
            if (t == ZX && s == 1) {
                val hand = m4.set(sh).move(0f, -0.62f, 0f)
                box(hand, 0f, -0.05f, 0.22f, 0.015f, 0.13f, 0.26f, 0.55f, 0.56f, 0.60f, sc, flash = flash)
            }
        }
        for (s in -1..1 step 2) {
            val la = if (s < 0) legA else -legA
            val lg = m3.set(root).move(s * 0.11f * (thx / 0.25f), hipY, 0f).rx(la + if (t == ZC) 1.5f else 0f)
            box(lg, 0f, -0.46f, 0f, 0.085f, 0.46f, 0.1f, pr, pg, pb, sc, flash = flash)
        }
        if (t == ZX) {
            val pulse = 0.75f + 0.25f * sin(time * 9f)
            box(hip, -0.1f, thy * 1.3f, thz + 0.04f, 0.07f, 0.07f, 0.03f, 1.0f * pulse, 0.1f, 0.05f, sc,
                emissive = true, bias = -0.04f)
            if (screenOf(hip.px(-0.1f, thy * 1.3f, thz + 0.04f), hip.py(-0.1f, thy * 1.3f, thz + 0.04f), hip.pz(-0.1f, thy * 1.3f, thz + 0.04f))) {
                zb.heartX = qx
                zb.heartY = qy
                zb.heartR = 0.09f * sc * fr / max(0.3f, qz)
            } else {
                zb.heartR = 0f
            }
        }
        // hit data
        zb.vis = false
        if (screenOf(zb.hwx, zb.hwy, zb.hwz)) {
            val hz = qz
            zb.hsx = qx
            zb.hsy = qy
            zb.hsr = (hsy_ + 0.03f) * sc * fr / hz
            zb.depth = hz
            val tx = hip.px(0f, thy * 1.9f, 0f)
            val ty = hip.py(0f, thy * 1.9f, 0f)
            val tz = hip.pz(0f, thy * 1.9f, 0f)
            val bx: Float
            val by: Float
            val bz: Float
            if (t == ZC) {
                bx = root.px(0f, 0.15f, -0.4f); by = root.py(0f, 0.15f, -0.4f); bz = root.pz(0f, 0.15f, -0.4f)
            } else {
                bx = root.px(0f, 0.35f, 0f); by = root.py(0f, 0.35f, 0f); bz = root.pz(0f, 0.35f, 0f)
            }
            if (screenOf(tx, ty, tz)) {
                zb.b1x = qx
                zb.b1y = qy
                val zt = qz
                if (screenOf(bx, by, bz)) {
                    zb.b2x = qx
                    zb.b2y = qy
                    zb.bsr = thx * 1.15f * sc * fr / ((zt + qz) * 0.5f)
                    zb.vis = true
                }
            }
        }
    }

    private val mc = NvM()

    /** A crate you shoot open: health (green cross) or shells (orange band). */
    fun crate(c: NvCrate) {
        val m = mc.ident().move(c.x, 0.28f, c.z).ry(0.5f + c.x)
        objLamp(c.x, 0.5f, c.z)
        if (c.kind == EV_HEALTH) {
            box(m, 0f, 0f, 0f, 0.3f, 0.28f, 0.3f, 0.45f, 0.43f, 0.38f, 1f)
            box(m, 0f, 0.285f, 0f, 0.2f, 0.004f, 0.06f, 0.15f, 0.9f, 0.3f, 1f, emissive = true, bias = -0.03f)
            box(m, 0f, 0.285f, 0f, 0.06f, 0.004f, 0.2f, 0.15f, 0.9f, 0.3f, 1f, emissive = true, bias = -0.03f)
        } else {
            box(m, 0f, 0f, 0f, 0.3f, 0.28f, 0.3f, 0.36f, 0.22f, 0.10f, 1f)
            box(m, 0f, 0.1f, 0f, 0.305f, 0.035f, 0.305f, 0.95f, 0.6f, 0.1f, 1f, emissive = true, bias = -0.03f)
        }
        c.vis = screenOf(c.x, 0.3f, c.z)
        if (c.vis) {
            c.sx = qx
            c.sy = qy
            c.sr = 0.36f * fr / qz
            c.depth = qz
        }
    }

    // ------------------------------------------------------------ effects in the sorted batch

    fun particle(p: NvParticle) {
        view(p.x, p.y, p.z)
        if (qz < NV.NEAR + 0.05f || qz > far) return
        val a = (p.life / p.maxLife).coerceIn(0f, 1f)
        val s = p.size * (0.6f + 0.4f * a)
        val target = if (p.glow) glow else objs
        if (!target.room(4)) return
        val cxv = qx
        val cyv = qy
        val czv = qz
        var lit = 1f
        if (!p.glow) {
            shade(p.x, p.y, p.z, -fwX, -fwY, -fwZ, p.r, p.g, p.b, p.r * AMB_R * 2f, p.g * AMB_G * 2f, p.b * AMB_B * 2f, 0f, 0f, 0f)
        } else {
            lr = p.r * a
            lg = p.g * a
            lb = p.b * a
            lit = 1f
        }
        for (k in 0 until 4) {
            val ang = k * 1.5707964f + 0.4f
            ix[k] = cxv + cos(ang) * s
            iy[k] = cyv + sin(ang) * s
            iz[k] = czv
            ir[k] = lr * lit; ig[k] = lg * lit; ib[k] = lb * lit
            ia[k] = if (p.glow) 1f else min(1f, a * 1.6f)
        }
        emit(target, 4, -0.02f, raw = p.glow)
    }

    /** A soft drifting fog patch near the ground, lit by the torch. */
    fun wisp(wp: NvWisp, time: Float) {
        view(wp.x, wp.y, wp.z)
        if (qz < 1.2f || qz > far * 0.8f) return
        val n = 9
        if (!objs.room(n)) return
        val cxv = qx
        val cyv = qy
        val czv = qz
        shade(wp.x, wp.y, wp.z, -fwX, -fwY, -fwZ, 0.55f, 0.58f, 0.66f, 0.55f * AMB_R * 3f, 0.58f * AMB_G * 3f, 0.66f * AMB_B * 3f, 0f, 0f, 0f)
        val fade = (min(1f, (czv - 1.2f) / 2.5f) * min(1f, (far * 0.8f - czv) / 6f)).coerceIn(0f, 1f)
        ix[0] = cxv; iy[0] = cyv; iz[0] = czv
        ir[0] = lr; ig[0] = lg; ib[0] = lb; ia[0] = 0.16f * fade
        for (k in 1 until n) {
            val a = (k - 1) * 6.2831853f / (n - 1)
            val wob = 0.8f + 0.2f * sin(wp.seed + k * 1.9f + time * 0.4f)
            ix[k] = cxv + cos(a) * wp.rad * wob * 1.6f
            iy[k] = cyv + sin(a) * wp.rad * wob * 0.55f
            iz[k] = czv
            ir[k] = lr; ig[k] = lg; ib[k] = lb; ia[k] = 0f
        }
        // close the fan: emit as polygon centre + ring (fan from vertex 0 covers the ring)
        emitFan(objs, n, 0.5f)
    }

    /** Centre-plus-ring fan (vertex 0 is the centre) without near clipping. */
    private fun emitFan(b: NvBatch, n: Int, bias: Float) {
        if (!b.room(n + 1)) return
        var dsum = 0f
        val start = b.nv
        for (k in 0 until n) {
            val inv = fr / iz[k]
            b.vert(cx + ix[k] * inv, cy - iy[k] * inv, pack(ir[k], ig[k], ib[k], ia[k]))
            dsum += iz[k]
        }
        // ring closes back on vertex 1
        val inv = fr / iz[1]
        b.vert(cx + ix[1] * inv, cy - iy[1] * inv, pack(ir[1], ig[1], ib[1], ia[1]))
        b.poly(start, n + 1, dsum / n + bias)
    }

    // ------------------------------------------------------------ additive glows

    /** Soft additive glow (colour already in display space) at a world point. */
    fun glowAt(x: Float, y: Float, z: Float, radius: Float, r0: Float, g0: Float, b0: Float, checkOcclusion: Boolean) {
        view(x, y, z)
        if (qz < NV.NEAR + 0.2f || qz > far + 4f) return
        val sx = cx + qx * fr / qz
        val sy = cy - qy * fr / qz
        val rad = radius * fr / qz
        if (sx < -rad || sx > width + rad || sy < -rad || sy > height + rad) return
        if (checkOcclusion && w.blocked(ex, ey, ez, x, y, z)) return
        val ff = exp(-sqrt(qx * qx + qy * qy + qz * qz) * fogK * 0.6f)
        glowScreen(sx, sy, rad, r0 * ff, g0 * ff, b0 * ff)
    }

    fun glowScreen(sx: Float, sy: Float, rad: Float, r0: Float, g0: Float, b0: Float) {
        val n = 10
        if (!glow.room(1 + n * 2)) return
        val c = glow.vert(sx, sy, packRaw(r0, g0, b0))
        val inner = glow.nv
        for (k in 0 until n) {
            val a = k * 6.2831853f / n
            glow.vert(sx + cos(a) * rad * 0.32f, sy + sin(a) * rad * 0.32f, packRaw(r0 * 0.38f, g0 * 0.38f, b0 * 0.38f))
        }
        val outer = glow.nv
        for (k in 0 until n) {
            val a = k * 6.2831853f / n
            glow.vert(sx + cos(a) * rad, sy + sin(a) * rad, 0)
        }
        for (k in 0 until n) {
            val k2 = (k + 1) % n
            glow.tri(c, inner + k, inner + k2)
            glow.tri(inner + k, outer + k, outer + k2)
            glow.tri(inner + k, outer + k2, inner + k2)
        }
    }

    fun staticGlows(time: Float) {
        val gl = w.glow
        for (k in 0 until w.ng) {
            val o = k * 10
            val nx = gl[o + 7]
            val ny = gl[o + 8]
            val nz = gl[o + 9]
            val x = gl[o]
            val y = gl[o + 1]
            val z = gl[o + 2]
            if (nx * nx + ny * ny + nz * nz > 0.1f && nx * (ex - x) + ny * (ey - y) + nz * (ez - z) <= 0f) continue
            val li = glowLamp[k]
            val fk = if (li >= 0) flick[li] else 1f
            var s = gl[o + 3]
            var br = 1f
            if (li < 0 && nx * nx + nz * nz < 0.1f) br = 0.85f + 0.15f * sin(time * 3f + k)   // pumpkins breathe
            if (li >= 0) s *= 0.9f + 0.1f * fk
            glowAt(x, y, z, s, gl[o + 4] * fk * br, gl[o + 5] * fk * br, gl[o + 6] * fk * br, true)
        }
    }

    // ------------------------------------------------------------ first-person gun

    private val gm = NvM()
    private val gm2 = NvM()

    /**
     * Pistol (kind 0) or shotgun (kind 1) in view space at (gx, gy, gz) with yaw/pitch/roll.
     * [slide] pulls the slide or pump back. Returns the muzzle's screen point in [qx], [qy].
     */
    fun gunPass(kind: Int, gx: Float, gy: Float, gz: Float, yw: Float, pt: Float, rl: Float, slide: Float, flash: Float) {
        val data = if (kind == 0) PISTOL else SHOTGUN
        gm.ident().move(gx, gy, gz).ry(yw).rx(pt).rz(rl)
        gm2.set(gm).move(0f, 0f, if (kind == 0) -slide * 0.03f else -slide * 0.07f)
        val rows = data.size / 11
        for (row in 0 until rows) {
            val o = row * 11
            val grp = data[o + 9].toInt()
            val M = if (grp == 1) gm2 else gm
            gunBox(M, data[o], data[o + 1], data[o + 2], data[o + 3], data[o + 4], data[o + 5],
                data[o + 6], data[o + 7], data[o + 8], data[o + 10] > 0.5f, flash)
        }
        gun.finish()
        val mzz = if (kind == 0) 0.165f else 0.46f
        val mzy = if (kind == 0) 0.036f else 0.022f
        val vx = gm.px(0f, mzy, mzz)
        val vy = gm.py(0f, mzy, mzz)
        val vz = gm.pz(0f, mzy, mzz)
        qx = vx * fr / vz
        qy = -vy * fr / vz
    }

    private fun gunBox(M: NvM, lx: Float, ly: Float, lz: Float, hx: Float, hy: Float, hz: Float,
                       br: Float, bg: Float, bb: Float, emissive: Boolean, flash: Float) {
        val wx = M.px(lx, ly, lz)
        val wy = M.py(lx, ly, lz)
        val wz = M.pz(lx, ly, lz)
        for (axis in 0 until 3) {
            for (s in -1..1 step 2) {
                val nx: Float
                val ny: Float
                val nz: Float
                val hh: Float
                when (axis) {
                    0 -> { nx = M.a * s; ny = M.d * s; nz = M.g * s; hh = hx }
                    1 -> { nx = M.b * s; ny = M.e * s; nz = M.h * s; hh = hy }
                    else -> { nx = M.c * s; ny = M.f * s; nz = M.i * s; hh = hz }
                }
                val fx = wx + nx * hh
                val fy = wy + ny * hh
                val fz = wz + nz * hh
                if (nx * -fx + ny * -fy + nz * -fz <= 0f) continue
                // tangents
                val ux: Float
                val uy: Float
                val uz: Float
                val vx: Float
                val vy: Float
                val vz: Float
                when (axis) {
                    0 -> { ux = M.b * hy; uy = M.e * hy; uz = M.h * hy; vx = M.c * hz; vy = M.f * hz; vz = M.i * hz }
                    1 -> { ux = M.a * hx; uy = M.d * hx; uz = M.g * hx; vx = M.c * hz; vy = M.f * hz; vz = M.i * hz }
                    else -> { ux = M.a * hx; uy = M.d * hx; uz = M.g * hx; vx = M.b * hy; vy = M.e * hy; vz = M.h * hy }
                }
                var cr: Float
                var cg: Float
                var cb: Float
                if (emissive) {
                    cr = br; cg = bg; cb = bb
                } else {
                    val key = max(0f, -0.42f * nx + 0.78f * ny - 0.46f * nz)
                    val rim = max(0f, 0.6f * nx - 0.3f * ny + 0.74f * nz) * 0.25f
                    val fl = flash * (0.45f + 0.55f * max(0f, ny + 0.3f * nz))
                    val l = 0.16f + key * 0.75f + rim + fl * 1.6f
                    cr = br * l + fl * 0.05f
                    cg = bg * l + fl * 0.035f
                    cb = bb * l * 0.95f
                    if (lightning > 0.01f) {
                        cr += br * lightning * 0.5f; cg += bg * lightning * 0.55f; cb += bb * lightning * 0.7f
                    }
                    if (dawn > 0.01f) {
                        cr += br * dawn * 0.5f; cg += bg * dawn * 0.4f; cb += bb * dawn * 0.35f
                    }
                }
                for (k in 0 until 4) {
                    val su = if (k == 1 || k == 2) 1f else -1f
                    val sv = if (k >= 2) 1f else -1f
                    ix[k] = fx + ux * su + vx * sv
                    iy[k] = fy + uy * su + vy * sv
                    iz[k] = fz + uz * su + vz * sv
                    ir[k] = cr; ig[k] = cg; ib[k] = cb; ia[k] = 1f
                }
                emit(gun, 4, 0f, 0.05f)
            }
        }
    }

}

/** Draw one batch with a single native drawVertices call. */
internal fun DrawScope.nvDraw(b: NvBatch, paint: android.graphics.Paint) {
    if (b.ni < 3) return
    drawIntoCanvas {
        it.nativeCanvas.drawVertices(
            android.graphics.Canvas.VertexMode.TRIANGLES, b.nv * 2, b.xy, 0, null, 0, b.col, 0,
            b.idx, 0, b.ni, paint,
        )
    }
}

/** Brushes and paths reused every frame. */
internal class NvCache {
    var sky: Brush? = null
    var skyKey = -1
    var vignette: Brush? = null
    var vigR = 0f
    var moonGlow: Brush? = null
    var hurt: Brush? = null
    var hurtR = 0f
    val path = Path()
    val path2 = Path()
    val star = FloatArray(180)

    init {
        val rnd = java.util.Random(77)
        for (k in 0 until 60) {
            star[k * 3] = rnd.nextFloat() * 6.2831853f
            star[k * 3 + 1] = 0.06f + rnd.nextFloat() * rnd.nextFloat() * 1.1f
            star[k * 3 + 2] = rnd.nextFloat()
        }
    }
}

/** Night sky: gradient, stars, moon with clouds, distant treeline, lightning flash and the dawn. */
internal fun DrawScope.nvSky(R: NvRender, cache: NvCache, time: Float, bolt: Float, boltSeed: Int) {
    val hy = R.cy + tan(-R.pitch) * R.fr
    val dawnQ = (R.dawn * 20f).toInt()
    val key = (hy.toInt() shl 8) or dawnQ
    if (cache.skyKey != key || cache.sky == null) {
        cache.skyKey = key
        val d = R.dawn
        val top = lerpC(Color(0xFF02030A), Color(0xFF243A6B), d)
        val mid = lerpC(Color(0xFF070B1A), Color(0xFF6A5A88), d)
        val low = lerpC(Color(0xFF111A2E), Color(0xFFE89A6A), d)
        cache.sky = Brush.verticalGradient(
            0f to top, 0.55f to mid, 1f to low,
            startY = hy - R.r * 1.6f, endY = hy,
        )
    }
    drawRect(cache.sky!!, Offset.Zero, Size(size.width, max(0f, hy + 2f)))
    val fogC = Color(R.fogR * 1.15f + R.lightning * 0.1f, R.fogG * 1.15f + R.lightning * 0.11f, R.fogB * 1.15f + R.lightning * 0.14f)
    drawRect(fogC, Offset(0f, hy), Size(size.width, size.height - hy + 2f))
    // stars
    val starA = (1f - R.dawn * 1.3f).coerceIn(0f, 1f)
    if (starA > 0.02f) {
        for (k in 0 until 60) {
            val az = cache.star[k * 3]
            val el = cache.star[k * 3 + 1]
            val dx = sin(az) * cos(el)
            val dy = sin(el)
            val dz = cos(az) * cos(el)
            if (!R.screenOf(R.ex + dx * 500f, R.ey + dy * 500f, R.ez + dz * 500f)) continue
            val sx = R.cx + R.qx
            val sy = R.cy + R.qy
            if (sy > hy - 3f || sx < 0f || sx > size.width) continue
            val tw = 0.55f + 0.45f * sin(time * (1.3f + cache.star[k * 3 + 2] * 2f) + k)
            val a = (0.25f + 0.55f * cache.star[k * 3 + 2]) * tw * starA
            drawCircle(Color(0.85f, 0.88f, 1f, a), radius = 0.7f + cache.star[k * 3 + 2] * 0.9f, center = Offset(sx, sy))
        }
    }
    // moon
    if (R.screenOf(R.ex + MOON_X * 500f, R.ey + MOON_Y * 500f, R.ez + MOON_Z * 500f)) {
        val mx = R.cx + R.qx
        val my = R.cy + R.qy
        val mr = R.r * 0.075f
        if (cache.moonGlow == null) {
            cache.moonGlow = Brush.radialGradient(
                0f to Color(0x55AFC3FF), 0.25f to Color(0x2A7F95D8), 1f to Color(0x00000000),
                center = Offset.Zero, radius = 1f,
            )
        }
        val ma = (1f - R.dawn).coerceIn(0f, 1f)
        withTransform({
            translate(mx, my)
            scale(R.r * 0.6f, R.r * 0.6f, Offset.Zero)
        }) {
            drawCircle(cache.moonGlow!!, radius = 1f, center = Offset.Zero, alpha = ma)
        }
        drawCircle(Color(0.92f, 0.93f, 0.86f, ma), mr, Offset(mx, my))
        drawCircle(Color(0.78f, 0.79f, 0.74f, ma), mr * 0.24f, Offset(mx - mr * 0.3f, my - mr * 0.2f))
        drawCircle(Color(0.80f, 0.81f, 0.76f, ma), mr * 0.16f, Offset(mx + mr * 0.35f, my + mr * 0.3f))
        drawCircle(Color(0.81f, 0.82f, 0.77f, ma), mr * 0.11f, Offset(mx + mr * 0.05f, my + mr * 0.45f))
        // drifting clouds across the moon
        for (k in 0 until 3) {
            val ox = ((time * (6f + k * 3f) + k * 140f) % (R.r * 3.2f)) - R.r * 1.6f
            val oy = (k - 1) * mr * 1.6f + sin(time * 0.2f + k) * mr * 0.5f
            val cw = R.r * (0.55f + 0.2f * k)
            drawOval(Color(0.03f, 0.04f, 0.07f, 0.55f * ma), Offset(mx + ox - cw / 2f, my + oy - mr * 0.5f), Size(cw, mr * 1.1f))
        }
    }
    // treeline silhouette at the horizon
    val p = cache.path
    p.reset()
    p.moveTo(-10f, hy + 3f)
    val steps = 36
    for (k in 0..steps) {
        val sx = -10f + (size.width + 20f) * k / steps
        val az = R.yaw + atan((sx - R.cx) / R.fr)
        val h = 0.035f + 0.02f * sin(az * 7f) + 0.015f * sin(az * 23f + 1f) + 0.045f * pinePeak(az * 53f) + 0.03f * pinePeak(az * 31f + 2f)
        p.lineTo(sx, hy - h * R.fr)
    }
    p.lineTo(size.width + 10f, hy + 3f)
    p.close()
    val tl = lerpC(Color(0xFF05070D), Color(0xFF1C1620), R.dawn)
    drawPath(p, tl)
    // lightning: bright sky and a bolt
    if (R.lightning > 0.02f) {
        drawRect(Color(0.75f, 0.8f, 1f, (R.lightning * 0.35f).coerceAtMost(0.5f)), Offset.Zero, Size(size.width, hy))
        if (bolt > 0f) {
            val rnd = java.util.Random(boltSeed.toLong())
            var x = R.cx + (rnd.nextFloat() - 0.5f) * R.r * 1.4f
            var y = hy - R.r * 1.3f
            val q = cache.path2
            q.reset()
            q.moveTo(x, y)
            while (y < hy - R.r * 0.08f) {
                x += (rnd.nextFloat() - 0.5f) * R.r * 0.22f
                y += R.r * (0.08f + rnd.nextFloat() * 0.1f)
                q.lineTo(x, y)
            }
            drawPath(q, Color(0.9f, 0.93f, 1f, bolt), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f))
        }
    }
}

private fun pinePeak(x: Float): Float {
    val s = sin(x)
    return if (s > 0f) s * s * s * s * s * s * s * s else 0f
}

internal fun lerpC(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, 1f)
}

package com.adityaarya.fidgetorb.games

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.adityaarya.fidgetorb.core.TAU
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A low-poly model: xyz triples, faces as vertex index lists, one colour per face. */
internal class AceMesh(val v: FloatArray, val f: Array<IntArray>, val c: Array<Color>, val glass: BooleanArray)

internal class AceMeshBuilder {
    private val vs = ArrayList<Float>()
    private val fs = ArrayList<IntArray>()
    private val cs = ArrayList<Color>()
    private val gl = ArrayList<Boolean>()

    fun v(x: Float, y: Float, z: Float): Int {
        vs.add(x)
        vs.add(y)
        vs.add(z)
        return vs.size / 3 - 1
    }

    fun face(col: Color, glass: Boolean, vararg idx: Int) {
        fs.add(idx.copyOf())
        cs.add(col)
        gl.add(glass)
    }

    fun tri(col: Color, a: Int, b: Int, c: Int) = face(col, false, a, b, c)
    fun quad(col: Color, a: Int, b: Int, c: Int, d: Int) = face(col, false, a, b, c, d)

    fun box(col: Color, x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, top: Color = col) {
        val a = v(x0, y0, z0)
        val b = v(x1, y0, z0)
        val c = v(x1, y1, z0)
        val d = v(x0, y1, z0)
        val e = v(x0, y0, z1)
        val f = v(x1, y0, z1)
        val g = v(x1, y1, z1)
        val h = v(x0, y1, z1)
        quad(col, a, b, c, d)
        quad(col, e, f, g, h)
        quad(col, a, e, h, d)
        quad(col, b, f, g, c)
        quad(top, d, c, g, h)
        quad(col, a, b, f, e)
    }

    fun build() = AceMesh(vs.toFloatArray(), fs.toTypedArray(), cs.toTypedArray(), gl.toBooleanArray())
}

private val SIDES = floatArrayOf(-1f, 1f)

/** Twin-tail stealth fighter (yours). Nose points to +z. */
private fun buildPlayerJet(): AceMesh {
    val body = Color(0xFFA9B4C4)
    val belly = Color(0xFF6B7687)
    val fin = Color(0xFF2F6FDE)
    val intake = Color(0xFF262A33)
    val glass = Color(0xFFC79A3A)
    val b = AceMeshBuilder()
    val n = b.v(0f, 0f, 1.08f)
    val t1 = b.v(0f, 0.15f, 0.55f); val r1 = b.v(0.15f, 0.02f, 0.55f); val b1 = b.v(0f, -0.11f, 0.55f); val l1 = b.v(-0.15f, 0.02f, 0.55f)
    val t2 = b.v(0f, 0.19f, -0.2f); val r2 = b.v(0.27f, 0f, -0.2f); val b2 = b.v(0f, -0.15f, -0.2f); val l2 = b.v(-0.27f, 0f, -0.2f)
    val t3 = b.v(0f, 0.13f, -0.92f); val r3 = b.v(0.24f, 0f, -0.92f); val b3 = b.v(0f, -0.13f, -0.92f); val l3 = b.v(-0.24f, 0f, -0.92f)
    b.tri(body, n, t1, r1); b.tri(belly, n, r1, b1); b.tri(belly, n, b1, l1); b.tri(body, n, l1, t1)
    b.quad(body, t1, t2, r2, r1); b.quad(belly, r1, r2, b2, b1); b.quad(belly, b1, b2, l2, l1); b.quad(body, l1, l2, t2, t1)
    b.quad(body, t2, t3, r3, r2); b.quad(belly, r2, r3, b3, b2); b.quad(belly, b2, b3, l3, l2); b.quad(body, l2, l3, t3, t2)
    b.quad(intake, t3, r3, b3, l3)
    val c0 = b.v(0f, 0.15f, 0.8f); val c1 = b.v(0f, 0.27f, 0.42f); val cl = b.v(-0.1f, 0.14f, 0.3f); val cr = b.v(0.1f, 0.14f, 0.3f); val cb = b.v(0f, 0.2f, 0.02f)
    b.face(glass, true, c0, cr, c1); b.face(glass, true, c0, c1, cl); b.face(glass, true, c1, cr, cb); b.face(glass, true, c1, cb, cl)
    for (s in SIDES) {
        val w0 = b.v(s * 0.2f, 0f, 0.28f); val w1 = b.v(s * 0.8f, -0.04f, -0.42f); val w2 = b.v(s * 0.8f, -0.04f, -0.62f); val w3 = b.v(s * 0.25f, 0f, -0.56f)
        b.quad(body, w0, w1, w2, w3)
        val h0 = b.v(s * 0.22f, -0.01f, -0.7f); val h1 = b.v(s * 0.52f, -0.03f, -0.9f); val h2 = b.v(s * 0.52f, -0.03f, -1.02f); val h3 = b.v(s * 0.22f, -0.01f, -1.0f)
        b.quad(body, h0, h1, h2, h3)
        val f0 = b.v(s * 0.14f, 0.12f, -0.5f); val f1 = b.v(s * 0.3f, 0.52f, -0.78f); val f2 = b.v(s * 0.3f, 0.52f, -0.98f); val f3 = b.v(s * 0.16f, 0.12f, -0.95f)
        b.quad(fin, f0, f1, f2, f3)
        val i0 = b.v(s * 0.15f, 0.05f, 0.32f); val i1 = b.v(s * 0.27f, 0f, 0.12f); val i2 = b.v(s * 0.27f, -0.1f, 0.12f); val i3 = b.v(s * 0.15f, -0.09f, 0.32f)
        b.quad(intake, i0, i1, i2, i3)
    }
    return b.build()
}

/** Delta-wing interceptor with canards and a single fin. */
private fun buildEnemyJet(body: Color, belly: Color, fin: Color): AceMesh {
    val b = AceMeshBuilder()
    val n = b.v(0f, 0f, 1.0f)
    val t1 = b.v(0f, 0.12f, 0.4f); val r1 = b.v(0.13f, 0f, 0.4f); val b1 = b.v(0f, -0.1f, 0.4f); val l1 = b.v(-0.13f, 0f, 0.4f)
    val t2 = b.v(0f, 0.13f, -0.85f); val r2 = b.v(0.19f, 0f, -0.85f); val b2 = b.v(0f, -0.12f, -0.85f); val l2 = b.v(-0.19f, 0f, -0.85f)
    b.tri(body, n, t1, r1); b.tri(belly, n, r1, b1); b.tri(belly, n, b1, l1); b.tri(body, n, l1, t1)
    b.quad(body, t1, t2, r2, r1); b.quad(belly, r1, r2, b2, b1); b.quad(belly, b1, b2, l2, l1); b.quad(body, l1, l2, t2, t1)
    b.quad(Color(0xFF17181C), t2, r2, b2, l2)
    val glass = Color(0xFF6A8CB0)
    val c0 = b.v(0f, 0.12f, 0.62f); val c1 = b.v(0f, 0.22f, 0.32f); val cl = b.v(-0.08f, 0.11f, 0.22f); val cr = b.v(0.08f, 0.11f, 0.22f)
    b.face(glass, true, c0, cr, c1); b.face(glass, true, c0, c1, cl); b.face(glass, true, c1, cr, cl)
    for (s in SIDES) {
        val w0 = b.v(s * 0.13f, 0f, 0.3f); val w1 = b.v(s * 0.74f, -0.03f, -0.72f); val w2 = b.v(s * 0.19f, 0f, -0.82f)
        b.tri(body, w0, w1, w2)
        val k0 = b.v(s * 0.12f, 0.03f, 0.58f); val k1 = b.v(s * 0.34f, 0.03f, 0.4f); val k2 = b.v(s * 0.13f, 0.03f, 0.38f)
        b.tri(body, k0, k1, k2)
    }
    val f0 = b.v(0f, 0.12f, -0.3f); val f1 = b.v(0f, 0.56f, -0.75f); val f2 = b.v(0f, 0.56f, -0.9f); val f3 = b.v(0f, 0.12f, -0.85f)
    b.quad(fin, f0, f1, f2, f3)
    return b.build()
}

/** Flying wing (bomber, and scaled up for the gunship boss). Span 4 at scale 1. */
private fun buildFlyingWing(top: Color, bottom: Color, glass: Color): AceMesh {
    val b = AceMeshBuilder()
    val nose = b.v(0f, 0.02f, 1.0f)
    val ridge = b.v(0f, 0.24f, 0.3f)
    val keel = b.v(0f, -0.12f, 0.3f)
    val tipR = b.v(2.0f, 0f, -0.35f); val e1R = b.v(1.5f, 0f, -0.75f); val e2R = b.v(1.0f, 0f, -0.38f); val e3R = b.v(0.5f, 0f, -0.85f)
    val tipL = b.v(-2.0f, 0f, -0.35f); val e1L = b.v(-1.5f, 0f, -0.75f); val e2L = b.v(-1.0f, 0f, -0.38f); val e3L = b.v(-0.5f, 0f, -0.85f)
    val tail = b.v(0f, 0f, -0.5f)
    b.tri(top, ridge, nose, tipR); b.tri(top, ridge, tipR, e1R); b.tri(top, ridge, e1R, e2R); b.tri(top, ridge, e2R, e3R); b.tri(top, ridge, e3R, tail)
    b.tri(top, ridge, tipL, nose); b.tri(top, ridge, e1L, tipL); b.tri(top, ridge, e2L, e1L); b.tri(top, ridge, e3L, e2L); b.tri(top, ridge, tail, e3L)
    b.tri(bottom, keel, nose, tipR); b.tri(bottom, keel, tipR, e1R); b.tri(bottom, keel, e1R, e2R); b.tri(bottom, keel, e2R, e3R); b.tri(bottom, keel, e3R, tail)
    b.tri(bottom, keel, tipL, nose); b.tri(bottom, keel, e1L, tipL); b.tri(bottom, keel, e2L, e1L); b.tri(bottom, keel, e3L, e2L); b.tri(bottom, keel, tail, e3L)
    val g0 = b.v(-0.14f, 0.12f, 0.64f); val g1 = b.v(0.14f, 0.12f, 0.64f); val g2 = b.v(0.1f, 0.21f, 0.42f); val g3 = b.v(-0.1f, 0.21f, 0.42f)
    b.face(glass, true, g0, g1, g2, g3)
    return b.build()
}

/** Battleship hull, superstructure and funnel; we chase it from behind. */
private fun buildShip(): AceMesh {
    val hull = Color(0xFF55606C)
    val deck = Color(0xFF8C8270)
    val sup = Color(0xFF98A2AE)
    val dark = Color(0xFF33373E)
    val red = Color(0xFFB3322F)
    val b = AceMeshBuilder()
    val sDL = b.v(-2.2f, 2.2f, -20f); val sDR = b.v(2.2f, 2.2f, -20f); val sWL = b.v(-1.9f, 0f, -20f); val sWR = b.v(1.9f, 0f, -20f)
    val mDL = b.v(-2.7f, 2.2f, 0f); val mDR = b.v(2.7f, 2.2f, 0f); val mWL = b.v(-2.4f, 0f, 0f); val mWR = b.v(2.4f, 0f, 0f)
    val fDL = b.v(-2.2f, 2.4f, 12f); val fDR = b.v(2.2f, 2.4f, 12f); val fWL = b.v(-1.8f, 0f, 12f); val fWR = b.v(1.8f, 0f, 12f)
    val bowD = b.v(0f, 2.8f, 23f); val bowW = b.v(0f, 0f, 20f)
    // deck split just behind the funnel so painter sorting keeps the funnel on top
    val kDL = b.v(-2.6f, 2.2f, -4f); val kDR = b.v(2.6f, 2.2f, -4f)
    b.quad(deck, sDL, sDR, kDR, kDL); b.quad(deck, kDL, kDR, mDR, mDL); b.quad(deck, mDL, mDR, fDR, fDL); b.tri(deck, fDL, fDR, bowD)
    b.quad(hull, sDL, mDL, mWL, sWL); b.quad(hull, mDL, fDL, fWL, mWL); b.quad(hull, fDL, bowD, bowW, fWL)
    b.quad(hull, sDR, mDR, mWR, sWR); b.quad(hull, mDR, fDR, fWR, mWR); b.quad(hull, fDR, bowD, bowW, fWR)
    b.quad(hull, sDL, sDR, sWR, sWL)
    b.box(sup, -1.3f, 2.2f, 1f, 1.3f, 4.6f, 8f)
    b.box(sup, -0.9f, 4.6f, 4f, 0.9f, 6.0f, 7.5f, Color(0xFFB8C0CA))
    b.box(dark, -0.6f, 2.2f, -3.5f, 0.6f, 5.8f, -0.8f)
    b.box(red, -0.6f, 5.8f, -3.5f, 0.6f, 6.6f, -0.8f, dark)
    return b.build()
}

private fun buildTurret(): AceMesh {
    val b = AceMeshBuilder()
    b.box(Color(0xFF6E7884), -0.85f, 0f, -0.95f, 0.85f, 0.65f, 0.95f, Color(0xFF8E98A4))
    return b.build()
}

private fun buildPod(): AceMesh {
    val b = AceMeshBuilder()
    b.box(Color(0xFF3B3F48), -0.38f, -0.32f, -1.0f, 0.38f, 0.32f, 1.0f, Color(0xFF555B66))
    return b.build()
}

/** Storm airship: octagonal envelope, cross tail fins, gondola. */
private fun buildAirship(): AceMesh {
    val env = Color(0xFF9AA3B0)
    val env2 = Color(0xFF7E8794)
    val fin = Color(0xFF5A6270)
    val gond = Color(0xFF3E4450)
    val b = AceMeshBuilder()
    val zs = floatArrayOf(-9f, -6f, -2f, 3f, 7f, 10f)
    val rs = floatArrayOf(0.5f, 1.7f, 2.1f, 2.1f, 1.6f, 0.4f)
    val sides = 8
    val ring = Array(zs.size) { IntArray(sides) }
    for (i in zs.indices) {
        for (k in 0 until sides) {
            val a = k * TAU / sides + TAU / 16f
            ring[i][k] = b.v(cos(a) * rs[i], sin(a) * rs[i], zs[i])
        }
    }
    for (i in 0 until zs.size - 1) {
        for (k in 0 until sides) {
            val k2 = (k + 1) % sides
            b.quad(if (k % 2 == 0) env else env2, ring[i][k], ring[i][k2], ring[i + 1][k2], ring[i + 1][k])
        }
    }
    val tip = b.v(0f, 0f, 10.8f)
    val last = zs.size - 1
    for (k in 0 until sides) b.tri(env, ring[last][k], ring[last][(k + 1) % sides], tip)
    b.face(env2, false, *ring[0])
    b.quad(fin, b.v(0f, 0.8f, -6.5f), b.v(0f, 3.2f, -9.5f), b.v(0f, 3.2f, -10.6f), b.v(0f, 0.4f, -9f))
    b.quad(fin, b.v(0f, -0.8f, -6.5f), b.v(0f, -3.2f, -9.5f), b.v(0f, -3.2f, -10.6f), b.v(0f, -0.4f, -9f))
    b.quad(fin, b.v(0.8f, 0f, -6.5f), b.v(3.2f, 0f, -9.5f), b.v(3.2f, 0f, -10.6f), b.v(0.4f, 0f, -9f))
    b.quad(fin, b.v(-0.8f, 0f, -6.5f), b.v(-3.2f, 0f, -9.5f), b.v(-3.2f, 0f, -10.6f), b.v(-0.4f, 0f, -9f))
    b.box(gond, -0.7f, -2.9f, -1.5f, 0.7f, -2.0f, 3.5f, Color(0xFF59606C))
    return b.build()
}

internal object AceMeshes {
    val player: AceMesh by lazy { buildPlayerJet() }
    val viper: AceMesh by lazy { buildEnemyJet(Color(0xFF3B3F4A), Color(0xFF24272E), Color(0xFFD7263D)) }
    val raptor: AceMesh by lazy { buildEnemyJet(Color(0xFF6B5A44), Color(0xFF3E3428), Color(0xFFFFB020)) }
    val bomber: AceMesh by lazy { buildFlyingWing(Color(0xFF3A3E46), Color(0xFF1F2126), Color(0xFF8A6A2A)) }
    val gunship: AceMesh by lazy { buildFlyingWing(Color(0xFF4A2E34), Color(0xFF241619), Color(0xFFE0453A)) }
    val ship: AceMesh by lazy { buildShip() }
    val turret: AceMesh by lazy { buildTurret() }
    val pod: AceMesh by lazy { buildPod() }
    val airship: AceMesh by lazy { buildAirship() }
}

/** Camera + scratch buffers for projecting and painting meshes (no allocation per frame). */
internal class AceRender {
    var camX = 0f
    var camY = 0f
    var camZ = 0f
    var f = 1f
    var cx = 0f
    var hy = 0f
    var r = 0f
    var sunX = 0.35f
    var sunY = 0.78f
    var sunZ = -0.52f
    var ambient = 1f
    val sx = FloatArray(128)
    val sy = FloatArray(128)
    val dz = FloatArray(128)
    val wx = FloatArray(128)
    val wy = FloatArray(128)
    val wz = FloatArray(128)
    val order = IntArray(96)
    val depth = FloatArray(96)
    val light = FloatArray(96)
    val path = Path()

    // last projected point (see project)
    var ox = 0f
    var oy = 0f
    var ok = 0f
    var odz = 0f

    /** Project a world point; false when it is behind or too close to the camera. */
    fun project(x: Float, y: Float, z: Float): Boolean {
        val d = z - camZ
        if (d < 0.3f) return false
        val k = f / d * r
        ox = cx + (x - camX) * k
        oy = hy - (y - camY) * k
        ok = k
        odz = d
        return true
    }
}

/**
 * Paint a mesh at a world position with yaw/pitch/roll (radians) and uniform scale.
 * Flat shading from a single sun, faces sorted far to near, distance fog, optional hit flash.
 * Returns false when the model is too close to the camera to draw.
 */
internal fun DrawScope.drawAceMesh(
    R: AceRender, m: AceMesh, x: Float, y: Float, z: Float,
    yaw: Float, pitch: Float, roll: Float, scale: Float,
    fog: Float, fogC: Color, flash: Float,
): Boolean {
    val n = m.v.size / 3
    val cr = cos(roll)
    val sr = sin(roll)
    val cp = cos(pitch)
    val sp = sin(pitch)
    val cyw = cos(yaw)
    val syw = sin(yaw)
    for (i in 0 until n) {
        val lx = m.v[i * 3] * scale
        val ly = m.v[i * 3 + 1] * scale
        val lz = m.v[i * 3 + 2] * scale
        val x1 = lx * cr - ly * sr
        val y1 = lx * sr + ly * cr
        val y2 = y1 * cp + lz * sp
        val z2 = -y1 * sp + lz * cp
        val x3 = x1 * cyw + z2 * syw
        val z3 = -x1 * syw + z2 * cyw
        val gx = x + x3
        val gy = y + y2
        val gz = z + z3
        R.wx[i] = gx
        R.wy[i] = gy
        R.wz[i] = gz
        val d = gz - R.camZ
        if (d < 0.25f) return false
        R.dz[i] = d
        val k = R.f / d * R.r
        R.sx[i] = R.cx + (gx - R.camX) * k
        R.sy[i] = R.hy - (gy - R.camY) * k
    }
    var cnt = 0
    for (i in m.f.indices) {
        val idx = m.f[i]
        val a = idx[0]
        val b = idx[1]
        val c = idx[2]
        val ux = R.wx[b] - R.wx[a]
        val uy = R.wy[b] - R.wy[a]
        val uz = R.wz[b] - R.wz[a]
        val vx = R.wx[c] - R.wx[a]
        val vy = R.wy[c] - R.wy[a]
        val vz = R.wz[c] - R.wz[a]
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 1e-7f) continue
        nx /= len
        ny /= len
        nz /= len
        // two-sided: always light the side that faces the camera
        val tx = R.camX - R.wx[a]
        val ty = R.camY - R.wy[a]
        val tz = R.camZ - R.wz[a]
        if (nx * tx + ny * ty + nz * tz < 0f) {
            nx = -nx
            ny = -ny
            nz = -nz
        }
        val l = (nx * R.sunX + ny * R.sunY + nz * R.sunZ).coerceAtLeast(0f)
        R.light[i] = if (m.glass[i]) 0.5f + 0.9f * l * l else 0.4f + 0.6f * l
        var d = 0f
        for (k in idx) d += R.dz[k]
        R.depth[i] = d / idx.size
        R.order[cnt++] = i
    }
    for (i in 1 until cnt) {
        val o = R.order[i]
        val d = R.depth[o]
        var j = i - 1
        while (j >= 0 && R.depth[R.order[j]] < d) {
            R.order[j + 1] = R.order[j]
            j--
        }
        R.order[j + 1] = o
    }
    val p = R.path
    for (o in 0 until cnt) {
        val i = R.order[o]
        val idx = m.f[i]
        val base = m.c[i]
        val l = R.light[i] * R.ambient
        var col = Color(min(1f, base.red * l), min(1f, base.green * l), min(1f, base.blue * l), base.alpha)
        if (flash > 0f) col = lerp(col, Color.White, flash)
        if (fog > 0f) col = lerp(col, fogC, fog)
        p.reset()
        p.moveTo(R.sx[idx[0]], R.sy[idx[0]])
        for (k in 1 until idx.size) p.lineTo(R.sx[idx[k]], R.sy[idx[k]])
        p.close()
        drawPath(p, col)
    }
    return true
}

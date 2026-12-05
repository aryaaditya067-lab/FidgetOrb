package com.adityaarya.fidgetorb.games

import androidx.compose.ui.graphics.Color
import kotlin.math.sin

internal const val ACE_PDZ = 3.2f          // your jet sits this far in front of the camera
internal const val ACE_SPEED = 28f         // forward speed, world units / s
internal const val ACE_XMAX = 4.6f
internal const val ACE_YMIN = 1.4f
internal const val ACE_YMAX = 6.4f
internal const val ACE_VIEW = 110f         // how far ahead things are drawn
internal const val ACE_MISSIONS = 3

/** The canyon winds; walls sit 7 units either side of this centre line. */
internal fun aceCanyonC(z: Float) = 2.6f * sin(z * 0.012f) + 1.1f * sin(z * 0.031f + 1f)

internal class AceTheme(
    val name: String, val boss: String,
    val skyTop: Color, val skyMid: Color, val skyLow: Color,
    val sun: Color, val sunGlow: Color, val sunR: Float, val sunAx: Float, val sunAy: Float,
    val haze: Color,
    val groundA: Color, val groundB: Color, val groundNear: Color,
    val kind: Int,                 // 0 ocean, 1 canyon, 2 storm
    val cloud: Color, val cloudShade: Color,
    val mtn: Color, val mtnStyle: Int,
    val ambient: Float,
)

internal val ACE_THEMES = arrayOf(
    AceTheme(
        "OCEAN STRIKE", "LEVIATHAN",
        Color(0xFF1856B8), Color(0xFF4C9BE6), Color(0xFFD6EEFF),
        Color(0xFFFFFBE6), Color(0xFFFFF0B0), 0.09f, 0.38f, 0.44f,
        Color(0xFFC6E4F6),
        Color(0xFF0E4C7A), Color(0xFF125A8C), Color(0xFF0A3558),
        0,
        Color(0xFFFFFFFF), Color(0xFFC6D6EA),
        Color(0xFF7FA6C2), 0,
        1f,
    ),
    AceTheme(
        "CANYON RUN", "THUNDERHEAD",
        Color(0xFF2A1A4A), Color(0xFFB0476C), Color(0xFFFFA65C),
        Color(0xFFFFE6A8), Color(0xFFFF8A3D), 0.17f, -0.22f, 0.1f,
        Color(0xFFF0A46E),
        Color(0xFFC77A3E), Color(0xFFB86A33), Color(0xFF9C5426),
        1,
        Color(0xFFFFD6B8), Color(0xFFC98A86),
        Color(0xFF8A4A5A), 2,
        0.95f,
    ),
    AceTheme(
        "STORM FRONT", "COLOSSUS",
        Color(0xFF05070F), Color(0xFF141C33), Color(0xFF2E3B5A),
        Color(0xFFE8ECFF), Color(0xFF7E8CC0), 0.06f, 0.3f, 0.52f,
        Color(0xFF2B3654),
        Color(0xFF1E2740), Color(0xFF242E4A), Color(0xFF161D31),
        2,
        Color(0xFF5E6B8C), Color(0xFF2C3552),
        Color(0xFF1B2238), -1,
        0.78f,
    ),
)

/** Enemy aircraft. type: 0 viper, 1 raptor (missiles), 2 helicopter, 3 bomber. */
internal class AceEnemy(val type: Int, var x: Float, var y: Float, var z: Float, var hp: Int) {
    val maxHp = hp
    var baseX = x
    var baseY = y
    var t = 0f
    var ph = 0f
    var ampX = 0f
    var ampY = 0f
    var freq = 1f
    var vz = ACE_SPEED - 12f
    var fireT = 2f
    var lockT = 0f
    var locked = false
    var lockLost = 0f
    var flash = 0f
    var dead = false
    var dying = 0f
    var breaking = false
    var breakDir = 1f
    var breakT = 0f
    var headOn = false
    var roll = 0f
    var smokeT = 0f
    var stayT = 0f
    var wave = 0
    var shotMissile = false
    var passed = false
}

/** One destroyable piece of a boss. kind: 0 turret/pod gun, 1 flak gun, 2 core. */
internal class AceBossPart(val lx: Float, val ly: Float, val lz: Float, val radius: Float, var hp: Int, val kind: Int) {
    val maxHp = hp
    var flash = 0f
    var dead = false
    var fireT = 2.5f
    var lockT = 0f
    var locked = false
    var lockLost = 0f
    var wx = 0f
    var wy = 0f
    var wz = 0f
    var smokeT = 0f
}

internal class AceBoss(val type: Int) {
    var x = 0f
    var y = 0f
    var z = 0f
    var t = 0f
    var dying = 0f
    var sink = 0f
    var intro = 2.5f
    val parts = ArrayList<AceBossPart>()
}

/** Bullets: yours (tracers) or theirs (glowing orbs / flak shells with a fuse). */
internal class AceShot(
    var x: Float, var y: Float, var z: Float,
    val vx: Float, val vy: Float, val vz: Float,
    val enemy: Boolean, var life: Float,
) {
    var px = x
    var py = y
    var pz = z
    var fuse = -1f
    var dead = false
}

internal class AceMissile(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val enemy: Boolean) {
    var te: AceEnemy? = null
    var tp: AceBossPart? = null
    var life = if (enemy) 5f else 3.5f
    var smokeT = 0f
    var dead = false
    var lost = false
}

internal class AcePuff(
    var x: Float, var y: Float, var z: Float,
    var size: Float, val grow: Float, var life: Float, val maxLife: Float,
    val color: Color, val vy: Float,
)

internal class AceBoom(val x: Float, val y: Float, val z: Float, val size: Float) {
    var t = 0f
}

internal class AceCloud(var x: Float, var y: Float, var z: Float, val size: Float, val seed: Int)

internal class AceIsland(val x: Float, val z: Float, val size: Float, val seed: Int)

/** kind: 0 repair, 1 missiles. */
internal class AcePickup(var x: Float, var y: Float, var z: Float, val kind: Int) {
    var dead = false
}

/** Wave scripts per mission (see SkyAceGame.spawnWave). */
internal val ACE_WAVES = arrayOf(
    intArrayOf(1, 0, 3, 2, 4, 0, 5),
    intArrayOf(6, 1, 3, 6, 4, 2, 5, 7),
    intArrayOf(0, 4, 3, 2, 7, 5, 0, 7),
)

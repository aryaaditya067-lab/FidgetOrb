package com.adityaarya.fidgetorb

import com.adityaarya.fidgetorb.games.rushTime
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.OnBezel
import com.adityaarya.fidgetorb.core.PIf
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Springy
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.TAU
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.core.trackTouches
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

enum class Mode(val title: String) {
    Spinner("Spinner"),
    Bubbles("Bubble Wrap"),
    Strings("Strings"),
    Ball("Tilt Ball"),
    Toggle("Switch"),
    Spring("Spring"),
    Pong("Pong"),
    Pool("8-Ball Pool"),
    Snake("Snake"),
    Stack("Stack"),
    Orbit("Orbit Dash"),
    Golf("Mini Golf"),
    Rush("Highway Rush"),
    Shooter("Space Shooter"),
    Ace("Sky Ace"),
    Night("Night Village"),
}

/** Honeycomb items: 0 = home face, 1..16 = modes and games, 17 = sound toggle. */
private const val ITEM_FACE = 0
private const val ITEM_SOUND = 17
private val AXIAL = listOf(
    0 to 0,
    1 to 0, 1 to -1, 0 to -1, -1 to 0, -1 to 1, 0 to 1,
    2 to -1, 1 to -2, -1 to -1, -2 to 1, -1 to 2, 1 to 1, 2 to 0,
    0 to -2, 0 to 2, -2 to 0, 2 to -2,
)
// item index → content: favourites and the games sit in the first ring around the face
private val ITEM_MODE = arrayOf<Mode?>(
    null,
    Mode.Rush, Mode.Ace, Mode.Night, Mode.Shooter, Mode.Spinner, Mode.Pong,
    Mode.Bubbles, Mode.Pool, Mode.Snake, Mode.Stack, Mode.Orbit, Mode.Golf, Mode.Strings, Mode.Ball, Mode.Toggle,
    Mode.Spring, null,
)

fun itemForMode(m: Mode): Int = ITEM_MODE.indexOf(m)

private fun subtitle(mode: Mode, st: Stats): String = when (mode) {
    Mode.Spinner -> if (st.bestRpm.intValue > 0) "best ${st.bestRpm.intValue} rpm" else ""
    Mode.Bubbles -> if (st.bestCombo.intValue > 0) "best combo x${st.bestCombo.intValue}" else ""
    Mode.Strings -> if (st.notes.intValue > 0) "${st.notes.intValue} notes" else ""
    Mode.Ball -> if (st.bestBounces.intValue > 0) "best ${st.bestBounces.intValue} bounces" else ""
    Mode.Pong -> if (st.pongWins.intValue > 0) "${st.pongWins.intValue} wins" else "first to 5"
    Mode.Pool -> if (st.bestPoolShots.intValue > 0) "best ${st.bestPoolShots.intValue} shots" else "sink them all"
    Mode.Snake -> if (st.bestSnake.intValue > 0) "best ${st.bestSnake.intValue}" else "bezel to steer"
    Mode.Stack -> if (st.bestStack.intValue > 0) "best height ${st.bestStack.intValue}" else "tap to drop"
    Mode.Orbit -> if (st.bestOrbit.intValue > 0) "best ${st.bestOrbit.intValue}" else "tap to switch lanes"
    Mode.Golf -> if (st.bestGolf.intValue > 0) "best ${st.bestGolf.intValue} strokes" else "6 holes"
    Mode.Rush -> when {
        st.rushWins.intValue > 0 -> "${st.rushWins.intValue} wins · best ${rushTime(st.rushBestTime.intValue)}"
        st.rushBestPos.intValue > 0 -> "best finish P${st.rushBestPos.intValue}"
        else -> "race 5 rivals"
    }
    Mode.Ace -> if (st.aceBest.intValue > 0) "best ${st.aceBest.intValue} · ${st.aceUnlocked.intValue}/3 missions" else "3 missions · bosses"
    Mode.Shooter -> if (st.bestShooter.intValue > 0) "best ${st.bestShooter.intValue} · wave ${st.bestWave.intValue}" else "bosses every 5 waves"
    Mode.Night -> if (st.nightBest.intValue > 0) {
        "best ${st.nightBest.intValue} · rank ${"-CBAS"[st.nightRank.intValue.coerceIn(0, 4)]}"
    } else {
        "survive until dawn"
    }
    else -> ""
}

private class HoneyState {
    val px = Springy(0f, 160f, 22f)
    val py = Springy(0f, 160f, 22f)
    var vx = 0f
    var vy = 0f
    var dragging = false
    var snapping = true
    var moved = false
    var downX = 0f; var downY = 0f; var downT = 0L
    var lastX = 0f; var lastY = 0f; var lastT = 0L
    var d = 0f               // neighbour spacing
    var r = 0f
    var focused = 0
    val focusShown = mutableIntStateOf(0)
    val pressed = Springy(1f, 900f, 18f)
    var pressedItem = -1

    fun pos(i: Int): Offset {
        val (q, rr) = AXIAL[i]
        return Offset(d * (q + rr / 2f), d * (rr * sqrt(3f) / 2f))
    }

    /** Apple-Watch-style fisheye: big in the middle, shrinking and tucking in toward the edge. */
    fun fish(p: Offset): Pair<Offset, Float> {
        val dist = p.getDistance()
        val t = (dist / (r * 0.92f)).coerceAtMost(1.6f)
        val scale = (1.15f - 0.8f * t * t).coerceIn(0f, 1.15f)
        val pull = (1f - 0.16f * t * t).coerceAtLeast(0.55f)
        return Pair(p * pull, scale)
    }

    fun nearest(): Int {
        var best = 0
        var bd = Float.MAX_VALUE
        for (i in AXIAL.indices) {
            val p = pos(i)
            val dd = hypot(p.x + px.value, p.y + py.value)
            if (dd < bd) { bd = dd; best = i }
        }
        return best
    }

    fun snapTo(i: Int) {
        val p = pos(i)
        px.target = -p.x
        py.target = -p.y
        snapping = true
    }
}

/** Honeycomb launcher: drag the grid around, it snaps the nearest bubble to the middle; tap to open. */
@Composable
fun ModePicker(focusItem: Int, onFocus: (Int) -> Unit, onOpenMode: (Mode) -> Unit, onFace: () -> Unit) {
    val h = LocalHaptics.current
    val sfx = LocalSfx.current
    val stats = LocalStats.current
    val start = focusItem.coerceIn(0, AXIAL.size - 1)
    val s = remember { HoneyState().also { it.focused = start; it.focusShown.intValue = start } }
    val focusCb by rememberUpdatedState(onFocus)
    val openCb by rememberUpdatedState(onOpenMode)
    val faceCb by rememberUpdatedState(onFace)
    val muted by sfx.muted

    fun activate(i: Int) {
        s.pressedItem = i
        s.pressed.value = 0.85f
        s.pressed.target = 1f
        when (i) {
            ITEM_FACE -> { h.click(0.6f); sfx.play(Snd.Blip, 0.6f); faceCb() }
            ITEM_SOUND -> { sfx.toggleMute(); h.click(0.6f); sfx.play(Snd.UiTick, 0.7f) }
            else -> { h.click(0.8f); sfx.play(Snd.UiOpen, 0.7f); openCb(ITEM_MODE[i]!!) }
        }
    }

    OnBezel { dir ->
        val next = (s.focused + dir).mod(AXIAL.size)
        s.snapTo(next)
    }

    val frame = rememberFrameLoop { dt ->
        if (s.r == 0f) return@rememberFrameLoop true
        var moving = false
        if (!s.dragging) {
            if (!s.snapping) {
                // fling with friction, then snap
                s.px.value += s.vx * dt
                s.py.value += s.vy * dt
                val f = exp(-5f * dt)
                s.vx *= f; s.vy *= f
                moving = true
                if (hypot(s.vx, s.vy) < 140f) {
                    val i = s.nearest()
                    s.snapTo(i)
                    s.px.velocity = s.vx; s.py.velocity = s.vy
                }
            } else {
                val a = s.px.step(dt)
                val b = s.py.step(dt)
                moving = a || b
            }
        } else moving = true
        // keep the grid within reach
        val ext = s.d * 2.25f
        val pl = hypot(s.px.value, s.py.value)
        if (pl > ext) {
            s.px.value *= ext / pl; s.py.value *= ext / pl
            s.vx *= 0.5f; s.vy *= 0.5f
        }
        val f = s.nearest()
        if (f != s.focused) {
            s.focused = f
            s.focusShown.intValue = f
            focusCb(f)
            h.tick(0.45f, 30L)
            sfx.play(Snd.UiTick, 0.5f, rate = 0.9f + 0.03f * f, minGapMs = 30L)
        }
        val p = s.pressed.step(dt)
        moving || p
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer()
                .pointerInput(Unit) {
                    trackTouches(
                        onDown = { p, t ->
                            s.dragging = true
                            s.snapping = false
                            s.vx = 0f; s.vy = 0f
                            s.moved = false
                            s.downX = p.x; s.downY = p.y; s.downT = t
                            s.lastX = p.x; s.lastY = p.y; s.lastT = t
                        },
                        onMove = { p, t ->
                            if (hypot(p.x - s.downX, p.y - s.downY) > 10f) s.moved = true
                            if (s.moved) {
                                val dx = p.x - s.lastX
                                val dy = p.y - s.lastY
                                s.px.value += dx
                                s.py.value += dy
                                val dts = (t - s.lastT).coerceAtLeast(1L) / 1000f
                                s.vx = 0.6f * s.vx + 0.4f * dx / dts
                                s.vy = 0.6f * s.vy + 0.4f * dy / dts
                            }
                            s.lastX = p.x; s.lastY = p.y; s.lastT = t
                        },
                        onUp = { p, t ->
                            s.dragging = false
                            if (!s.moved && t - s.downT < 400L) {
                                // tap: find the bubble under the finger
                                var hit = -1
                                for (i in AXIAL.indices) {
                                    val (q, sc) = s.fish(s.pos(i) + Offset(s.px.value, s.py.value))
                                    if (sc > 0.25f && (p - q).getDistance() < s.d * 0.42f * sc) { hit = i; break }
                                }
                                s.snapping = true
                                if (hit >= 0) activate(hit)
                            } else {
                                if (t - s.lastT > 80L) { s.vx = 0f; s.vy = 0f }
                                s.snapping = false
                            }
                        },
                    )
                },
        ) {
            frame.value
            val r = size.minDimension / 2f
            if (s.r == 0f) {
                s.r = r
                s.d = r * 0.47f
                val p0 = s.pos(s.focused)
                s.px.value = -p0.x; s.px.target = -p0.x
                s.py.value = -p0.y; s.py.target = -p0.y
            }
            val baseR = s.d * 0.42f
            val pan = Offset(s.px.value, s.py.value)
            for (i in AXIAL.indices) {
                val (q, sc) = s.fish(s.pos(i) + pan)
                if (sc < 0.12f) continue
                var rr = baseR * sc
                if (i == s.pressedItem) rr *= s.pressed.value
                val c = center + q
                val a = (sc / 0.7f).coerceIn(0f, 1f)
                val focused = i == s.focused
                drawCircle(Color.Black, rr, c)
                drawCircle(
                    if (focused) Palette.Core else Palette.Dim.copy(alpha = a),
                    rr, c, style = Stroke(if (focused) 4f * sc else 2.2f * sc),
                )
                val ic = rr * 0.5f
                val k = if (focused) 1f else 0.75f * a
                when (i) {
                    ITEM_FACE -> drawMiniFace(c, ic, k)
                    ITEM_SOUND -> drawSpeaker(c, ic, k, muted)
                    else -> drawGlyph(ITEM_MODE[i]!!, c, ic, k)
                }
            }
        }

        val f = s.focusShown.intValue
        val title = when (f) {
            ITEM_FACE -> "Home"
            ITEM_SOUND -> if (muted) "Sound off" else "Sound on"
            else -> ITEM_MODE[f]!!.title
        }
        val sub = ITEM_MODE[f]?.let { subtitle(it, stats) } ?: ""
        BasicText(
            text = title,
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-26).dp),
            style = TextStyle(color = Palette.Core, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
        )
        if (sub.isNotEmpty()) {
            BasicText(
                text = sub,
                modifier = Modifier.align(Alignment.BottomCenter).offset(y = (-13).dp),
                style = TextStyle(color = Palette.Soft, fontSize = 9.sp, textAlign = TextAlign.Center),
            )
        }
    }
}

private fun DrawScope.drawMiniFace(c: Offset, r: Float, k: Float) {
    val col = Palette.Core.copy(alpha = k)
    val ew = r * 0.42f
    val eh = r * 0.66f
    for (sx in listOf(-1f, 1f)) {
        val ec = c + Offset(sx * r * 0.42f, -r * 0.2f)
        drawOval(col, ec - Offset(ew / 2f, eh / 2f), Size(ew, eh))
        drawOval(Color.Black, ec + Offset(-ew * 0.22f, -eh * 0.12f), Size(ew * 0.44f, eh * 0.5f))
    }
    drawArc(col, 0f, 180f, true, c + Offset(-r * 0.3f, r * 0.28f), Size(r * 0.6f, r * 0.36f))
}

private fun DrawScope.drawSpeaker(c: Offset, r: Float, k: Float, muted: Boolean) {
    val col = Palette.Core.copy(alpha = k)
    val body = Path().apply {
        moveTo(c.x - r * 0.7f, c.y - r * 0.25f); lineTo(c.x - r * 0.35f, c.y - r * 0.25f); lineTo(c.x, c.y - r * 0.6f)
        lineTo(c.x, c.y + r * 0.6f); lineTo(c.x - r * 0.35f, c.y + r * 0.25f); lineTo(c.x - r * 0.7f, c.y + r * 0.25f); close()
    }
    drawPath(body, col)
    val w = (r * 0.12f).coerceAtLeast(1.5f)
    if (muted) {
        drawLine(col, c + Offset(r * 0.25f, -r * 0.3f), c + Offset(r * 0.75f, r * 0.3f), w, StrokeCap.Round)
        drawLine(col, c + Offset(r * 0.75f, -r * 0.3f), c + Offset(r * 0.25f, r * 0.3f), w, StrokeCap.Round)
    } else {
        drawArc(col, -45f, 90f, false, c + Offset(-r * 0.15f, -r * 0.4f), Size(r * 0.8f, r * 0.8f), style = Stroke(w, cap = StrokeCap.Round))
        drawArc(col, -45f, 90f, false, c + Offset(-r * 0.4f, -r * 0.75f), Size(r * 1.5f, r * 1.5f), style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** Thin white line icon for each mode. */
fun DrawScope.drawGlyph(mode: Mode, c: Offset, r: Float, k: Float) {
    val col = Palette.Core.copy(alpha = k)
    val w = (r * 0.13f).coerceAtLeast(1.5f)
    val st = Stroke(w, cap = StrokeCap.Round)
    when (mode) {
        Mode.Spinner -> {
            for (i in 0 until 3) {
                val a = i * TAU / 3f - PIf / 2f
                val p = c + Offset(cos(a), sin(a)) * (r * 0.52f)
                drawLine(col, c, p, w * 1.6f, StrokeCap.Round)
                drawCircle(col, r * 0.3f, p)
                drawCircle(Color.Black, r * 0.12f, p)
            }
            drawCircle(col, r * 0.26f, c)
            drawCircle(Color.Black, r * 0.1f, c)
        }
        Mode.Ball -> {
            drawCircle(col, r * 0.9f, c, style = st)
            drawCircle(col, r * 0.28f, c + Offset(r * 0.3f, r * 0.35f))
        }
        Mode.Toggle -> {
            drawRoundRect(col, Offset(c.x - r * 0.9f, c.y - r * 0.42f), Size(r * 1.8f, r * 0.84f), androidx.compose.ui.geometry.CornerRadius(r * 0.42f), style = st)
            drawCircle(col, r * 0.26f, Offset(c.x + r * 0.45f, c.y))
        }
        Mode.Strings -> {
            for (i in -2..2) {
                val x = c.x + i * r * 0.34f
                val hh = r * (0.85f - abs(i) * 0.15f)
                drawLine(col, Offset(x, c.y - hh), Offset(x, c.y + hh), w * 0.9f, StrokeCap.Round)
            }
        }
        Mode.Bubbles -> {
            for (o in listOf(Offset(-0.42f, -0.26f), Offset(0.42f, -0.26f), Offset(0f, 0.46f))) {
                drawCircle(col, r * 0.34f, c + o * r, style = st)
            }
        }
        Mode.Pong -> {
            drawArc(col, 200f, 140f, false, c - Offset(r * 0.85f, r * 0.85f), Size(r * 1.7f, r * 1.7f), style = Stroke(w * 1.6f, cap = StrokeCap.Round))
            drawArc(col, 50f, 80f, false, c - Offset(r * 0.85f, r * 0.85f), Size(r * 1.7f, r * 1.7f), style = Stroke(w * 1.6f, cap = StrokeCap.Round))
            drawCircle(col, r * 0.16f, c + Offset(r * 0.15f, r * 0.05f))
        }
        Mode.Pool -> {
            drawCircle(col, r * 0.9f, c, style = st)
            for (o in listOf(Offset(0f, -0.35f), Offset(-0.2f, -0.05f), Offset(0.2f, -0.05f))) drawCircle(col, r * 0.15f, c + o * r)
            drawCircle(col, r * 0.15f, c + Offset(0f, r * 0.45f), style = Stroke(w * 0.8f))
        }
        Mode.Snake -> {
            val path = Path().apply {
                moveTo(c.x - r * 0.7f, c.y + r * 0.45f)
                cubicTo(c.x - r * 0.2f, c.y + r * 0.7f, c.x - r * 0.1f, c.y - r * 0.2f, c.x + r * 0.2f, c.y - r * 0.05f)
                cubicTo(c.x + r * 0.45f, c.y + r * 0.08f, c.x + r * 0.5f, c.y - r * 0.4f, c.x + r * 0.3f, c.y - r * 0.55f)
            }
            drawPath(path, col, style = Stroke(w * 1.8f, cap = StrokeCap.Round))
            drawCircle(col, r * 0.18f, c + Offset(r * 0.3f, -r * 0.58f))
            drawCircle(col, r * 0.12f, c + Offset(-r * 0.45f, -r * 0.4f), style = Stroke(w * 0.8f))
        }
        Mode.Stack -> {
            val widths = floatArrayOf(1.3f, 1.05f, 0.85f, 0.7f)
            for (k in 0 until 4) {
                val bw = r * widths[k]
                val y = c.y + r * 0.55f - k * r * 0.34f
                val xo = if (k % 2 == 0) 0f else r * 0.08f
                drawRoundRect(col, Offset(c.x - bw / 2f + xo, y - r * 0.13f), Size(bw, r * 0.26f), androidx.compose.ui.geometry.CornerRadius(r * 0.05f))
            }
        }
        Mode.Orbit -> {
            drawCircle(col, r * 0.85f, c, style = Stroke(w * 0.8f))
            drawCircle(col, r * 0.5f, c, style = Stroke(w * 0.8f))
            drawArc(col, -40f, 30f, false, c - Offset(r * 0.85f, r * 0.85f), Size(r * 1.7f, r * 1.7f), style = Stroke(w * 2.4f, cap = StrokeCap.Round))
            drawCircle(col, r * 0.15f, c + Offset(-r * 0.5f, 0f))
        }
        Mode.Golf -> {
            drawLine(col, c + Offset(-r * 0.1f, r * 0.55f), c + Offset(-r * 0.1f, -r * 0.6f), w)
            val flag = Path().apply { moveTo(c.x - r * 0.1f, c.y - r * 0.6f); lineTo(c.x + r * 0.45f, c.y - r * 0.42f); lineTo(c.x - r * 0.1f, c.y - r * 0.24f); close() }
            drawPath(flag, col)
            drawOval(col, Offset(c.x - r * 0.45f, c.y + r * 0.45f), Size(r * 0.7f, r * 0.22f), style = Stroke(w * 0.8f))
            drawCircle(col, r * 0.12f, c + Offset(r * 0.5f, r * 0.45f))
        }
        Mode.Rush -> { // car seen from behind, road lines running to the horizon
            drawLine(col, c + Offset(-r * 0.15f, -r * 0.75f), c + Offset(-r * 0.85f, r * 0.75f), w * 0.6f, StrokeCap.Round)
            drawLine(col, c + Offset(r * 0.15f, -r * 0.75f), c + Offset(r * 0.85f, r * 0.75f), w * 0.6f, StrokeCap.Round)
            val by = c.y + r * 0.55f
            drawRoundRect(col, Offset(c.x - r * 0.42f, by - r * 0.14f), Size(r * 0.16f, r * 0.14f), androidx.compose.ui.geometry.CornerRadius(r * 0.04f))
            drawRoundRect(col, Offset(c.x + r * 0.26f, by - r * 0.14f), Size(r * 0.16f, r * 0.14f), androidx.compose.ui.geometry.CornerRadius(r * 0.04f))
            val cab = Path().apply { moveTo(c.x - r * 0.38f, by - r * 0.3f); lineTo(c.x - r * 0.22f, by - r * 0.55f); lineTo(c.x + r * 0.22f, by - r * 0.55f); lineTo(c.x + r * 0.38f, by - r * 0.3f); close() }
            drawPath(cab, col, style = Stroke(w * 0.8f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            drawRoundRect(col, Offset(c.x - r * 0.46f, by - r * 0.34f), Size(r * 0.92f, r * 0.26f), androidx.compose.ui.geometry.CornerRadius(r * 0.08f), style = Stroke(w * 0.8f))
            drawLine(col, c + Offset(-r * 0.36f, r * 0.29f), c + Offset(-r * 0.18f, r * 0.29f), w, StrokeCap.Round)
            drawLine(col, c + Offset(r * 0.18f, r * 0.29f), c + Offset(r * 0.36f, r * 0.29f), w, StrokeCap.Round)
        }
        Mode.Ace -> {
            val jet = Path().apply {
                moveTo(c.x, c.y - r * 0.85f)
                lineTo(c.x + r * 0.12f, c.y - r * 0.35f)
                lineTo(c.x + r * 0.78f, c.y + r * 0.15f)
                lineTo(c.x + r * 0.78f, c.y + r * 0.3f)
                lineTo(c.x + r * 0.14f, c.y + r * 0.18f)
                lineTo(c.x + r * 0.36f, c.y + r * 0.62f)
                lineTo(c.x + r * 0.36f, c.y + r * 0.74f)
                lineTo(c.x, c.y + r * 0.6f)
                lineTo(c.x - r * 0.36f, c.y + r * 0.74f)
                lineTo(c.x - r * 0.36f, c.y + r * 0.62f)
                lineTo(c.x - r * 0.14f, c.y + r * 0.18f)
                lineTo(c.x - r * 0.78f, c.y + r * 0.3f)
                lineTo(c.x - r * 0.78f, c.y + r * 0.15f)
                lineTo(c.x - r * 0.12f, c.y - r * 0.35f)
                close()
            }
            drawPath(jet, col)
        }
        Mode.Night -> { // skull
            drawCircle(col, r * 0.56f, c + Offset(0f, -r * 0.14f))
            drawRoundRect(col, Offset(c.x - r * 0.33f, c.y + r * 0.18f), Size(r * 0.66f, r * 0.46f), androidx.compose.ui.geometry.CornerRadius(r * 0.1f))
            drawCircle(Color.Black, r * 0.16f, c + Offset(-r * 0.22f, -r * 0.08f))
            drawCircle(Color.Black, r * 0.16f, c + Offset(r * 0.22f, -r * 0.08f))
            val nose = Path().apply { moveTo(c.x, c.y + r * 0.08f); lineTo(c.x + r * 0.08f, c.y + r * 0.24f); lineTo(c.x - r * 0.08f, c.y + r * 0.24f); close() }
            drawPath(nose, Color.Black)
            for (k in -1..1) drawLine(Color.Black, c + Offset(k * r * 0.13f, r * 0.42f), c + Offset(k * r * 0.13f, r * 0.62f), (w * 0.55f).coerceAtLeast(1f))
        }
        Mode.Shooter -> {
            val ship = Path().apply { moveTo(c.x, c.y - r * 0.15f); lineTo(c.x + r * 0.45f, c.y + r * 0.7f); lineTo(c.x, c.y + r * 0.48f); lineTo(c.x - r * 0.45f, c.y + r * 0.7f); close() }
            drawPath(ship, col)
            drawLine(col, c + Offset(0f, -r * 0.4f), c + Offset(0f, -r * 0.6f), w, StrokeCap.Round)
            drawLine(col, c + Offset(0f, -r * 0.78f), c + Offset(0f, -r * 0.9f), w, StrokeCap.Round)
            drawCircle(col, r * 0.12f, c + Offset(-r * 0.55f, -r * 0.55f))
            drawCircle(col, r * 0.08f, c + Offset(r * 0.6f, -r * 0.3f))
        }
        Mode.Spring -> {
            val path = Path()
            val segs = 8
            for (i in 0..segs) {
                val y = c.y - r * 0.8f + i * (r * 1.6f / segs)
                val x = when {
                    i == 0 || i == segs -> c.x
                    i % 2 == 1 -> c.x + r * 0.45f
                    else -> c.x - r * 0.45f
                }
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, col, style = Stroke(w, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

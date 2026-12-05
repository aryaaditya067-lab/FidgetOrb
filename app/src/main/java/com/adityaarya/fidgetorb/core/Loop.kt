package com.adityaarya.fidgetorb.core

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalView
import kotlin.math.abs

/**
 * Runs [onFrame] every display frame (dt in seconds, clamped). [onFrame] returns
 * true while something is moving; only then is the returned state bumped, so a
 * Canvas that reads it redraws while animating and costs nothing when idle.
 */
@Composable
fun rememberFrameLoop(onFrame: (dt: Float) -> Boolean): State<Long> {
    val frame = remember { mutableLongStateOf(0L) }
    val latest = rememberUpdatedState(onFrame)
    LaunchedEffect(Unit) {
        var last = 0L
        var idleFrames = 0
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 1f / 30f)
                last = now
                val active = latest.value(dt)
                // one extra frame after going idle so the final resting pose is drawn
                idleFrames = if (active) 0 else idleFrames + 1
                if (idleFrames <= 1) frame.longValue = now
            }
        }
    }
    return frame
}

/** Critically-tunable spring for squash, bounce and settle animations. */
class Springy(initial: Float, private val stiffness: Float = 700f, private val damping: Float = 20f) {
    var value = initial
    var velocity = 0f
    var target = initial

    /** Returns true while still moving. */
    fun step(dt: Float): Boolean {
        velocity += (stiffness * (target - value) - damping * velocity) * dt
        value += velocity * dt
        val moving = abs(velocity) > 0.002f || abs(target - value) > 0.0005f
        if (!moving) { value = target; velocity = 0f }
        return moving
    }

    fun kick(v: Float) { velocity += v }
}

/**
 * Single-finger tracking with positions relative to the screen centre.
 * onUp is always called, even if the gesture gets cancelled.
 */
suspend fun PointerInputScope.trackTouches(
    onDown: (Offset, Long) -> Unit,
    onMove: (Offset, Long) -> Unit,
    onUp: (Offset, Long) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val c = Offset(size.width / 2f, size.height / 2f)
        var last = down.position - c
        var lastT = down.uptimeMillis
        var ended = false
        onDown(last, lastT)
        down.consume()
        try {
            while (true) {
                val event = awaitPointerEvent()
                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) {
                    ended = true
                    onUp(ch.position - c, ch.uptimeMillis)
                    break
                }
                if (ch.positionChanged()) {
                    last = ch.position - c
                    lastT = ch.uptimeMillis
                    onMove(last, lastT)
                    ch.consume()
                }
            }
        } finally {
            if (!ended) onUp(last, lastT)
        }
    }
}

/** Bezel (rotary) events are caught once at the root and routed to the active screen. */
class BezelHub {
    var listener: ((Int) -> Unit)? = null
}

val LocalBezel = staticCompositionLocalOf { BezelHub() }

/** Receive bezel notches: +1 clockwise, -1 anticlockwise. */
@Composable
fun OnBezel(onNotch: (Int) -> Unit) {
    val hub = LocalBezel.current
    val latest = rememberUpdatedState(onNotch)
    DisposableEffect(hub) {
        val l: (Int) -> Unit = { latest.value(it) }
        hub.listener = l
        onDispose { if (hub.listener === l) hub.listener = null }
    }
}

@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

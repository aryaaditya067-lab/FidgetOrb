package com.adityaarya.fidgetorb.core

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Haptic vocabulary tuned for the small LRA in Galaxy watches: everything is a
 * bit longer and stronger than phone defaults, otherwise it simply isn't felt.
 * Amplitude-controlled waveforms first, composition primitives second,
 * predefined effects as the last fallback.
 */
class Haptics(context: Context, private val onFeedback: (Float) -> Unit = {}) {

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    private val ok: Boolean = vibrator?.hasVibrator() == true
    private val amplitude: Boolean = ok && vibrator!!.hasAmplitudeControl()
    private val primitives: Boolean = ok && vibrator!!.areAllPrimitivesSupported(
        VibrationEffect.Composition.PRIMITIVE_TICK,
        VibrationEffect.Composition.PRIMITIVE_CLICK,
    )

    private var lastTick = 0L
    private var lastClick = 0L

    private fun amp(s: Float): Int = (70 + 185 * s).toInt().coerceIn(1, 255)

    private fun fire(effect: VibrationEffect, strength: Float) {
        vibrator!!.vibrate(effect)
        onFeedback(strength)
    }

    /** Light detent. */
    fun tick(strength: Float = 0.5f, minGapMs: Long = 22L) {
        if (!ok) return
        val now = SystemClock.uptimeMillis()
        if (now - lastTick < minGapMs) return
        lastTick = now
        val s = strength.coerceIn(0.05f, 1f)
        val effect = when {
            amplitude -> VibrationEffect.createOneShot(14, amp(s * 0.85f))
            primitives -> VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, s).compose()
            else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        }
        fire(effect, s * 0.6f)
    }

    /** Firm snap. */
    fun click(strength: Float = 0.8f, minGapMs: Long = 30L) {
        if (!ok) return
        val now = SystemClock.uptimeMillis()
        if (now - lastClick < minGapMs) return
        lastClick = now
        lastTick = now
        val s = strength.coerceIn(0.1f, 1f)
        val effect = when {
            amplitude -> VibrationEffect.createWaveform(
                longArrayOf(0, 22, 8, 10), intArrayOf(0, amp(s), 0, amp(s * 0.35f)), -1,
            )
            primitives -> VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, s).compose()
            else -> VibrationEffect.createPredefined(
                if (s > 0.7f) VibrationEffect.EFFECT_HEAVY_CLICK else VibrationEffect.EFFECT_CLICK
            )
        }
        fire(effect, s)
    }

    /** Heavy hit with a decaying tail. */
    fun thud(strength: Float = 1f) {
        if (!ok) return
        val now = SystemClock.uptimeMillis()
        if (now - lastClick < 40L) return
        lastClick = now
        lastTick = now
        val s = strength.coerceIn(0.2f, 1f)
        val effect = when {
            amplitude -> VibrationEffect.createWaveform(
                longArrayOf(0, 30, 25, 20), intArrayOf(0, 255, amp(s * 0.5f), amp(s * 0.2f)), -1,
            )
            primitives -> VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.6f, 30).compose()
            else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
        fire(effect, s)
    }

    /** Bubble pop: sharp crack, tiny gap, soft rebound. */
    fun pop() {
        if (!ok) return
        val now = SystemClock.uptimeMillis()
        if (now - lastClick < 25L) return
        lastClick = now
        lastTick = now
        val effect = when {
            amplitude -> VibrationEffect.createWaveform(
                longArrayOf(0, 16, 14, 26), intArrayOf(0, 255, 0, 150), -1,
            )
            primitives -> VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.5f, 30).compose()
            else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        }
        fire(effect, 1f)
    }
}

val LocalHaptics = staticCompositionLocalOf<Haptics> { error("Haptics not provided") }

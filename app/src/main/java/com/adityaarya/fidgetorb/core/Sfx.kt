package com.adityaarya.fidgetorb.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.adityaarya.fidgetorb.R
import kotlin.random.Random

enum class Snd(val res: Int) {
    Tick(R.raw.sfx_tick),
    Click(R.raw.sfx_click),
    Clack(R.raw.sfx_clack),
    Pop1(R.raw.sfx_pop1),
    Pop2(R.raw.sfx_pop2),
    Pop3(R.raw.sfx_pop3),
    Thud(R.raw.sfx_thud),
    Marble(R.raw.sfx_marble),
    Roll(R.raw.sfx_roll),
    Boing(R.raw.sfx_boing),
    Knock(R.raw.sfx_knock),
    Blip(R.raw.sfx_blip),
    Chime(R.raw.sfx_chime),
    UiTick(R.raw.sfx_ui_tick),
    UiOpen(R.raw.sfx_ui_open),
    Whir(R.raw.sfx_whir),
    Note1(R.raw.sfx_note1),
    Note2(R.raw.sfx_note2),
    Note3(R.raw.sfx_note3),
    Note4(R.raw.sfx_note4),
    Note5(R.raw.sfx_note5),
    Note6(R.raw.sfx_note6),
    Note7(R.raw.sfx_note7),
    Engine(R.raw.sfx_engine),
    Shift(R.raw.sfx_shift),
    Screech(R.raw.sfx_screech),
    Rumble(R.raw.sfx_rumble),
    Whoosh(R.raw.sfx_whoosh),
    Crash(R.raw.sfx_crash),
    BeepLo(R.raw.sfx_beep_lo),
    BeepHi(R.raw.sfx_beep_hi),
    Checkpoint(R.raw.sfx_checkpoint),
    Nitro(R.raw.sfx_nitro),
    Fanfare(R.raw.sfx_fanfare),
    Bump(R.raw.sfx_bump),
    Boost(R.raw.sfx_boost),
    Jet(R.raw.sfx_jet),
    Gun(R.raw.sfx_gun),
    Missile(R.raw.sfx_missile),
    Lock(R.raw.sfx_lock),
    Locked(R.raw.sfx_locked),
    Boom(R.raw.sfx_boom),
    Alarm(R.raw.sfx_alarm),
    Hit(R.raw.sfx_hit),
    Hurt(R.raw.sfx_hurt),
    Flak(R.raw.sfx_flak),
    Thunder(R.raw.sfx_thunder),
    Pistol(R.raw.sfx_pistol),
    Shotgun(R.raw.sfx_shotgun),
    Pump(R.raw.sfx_pump),
    Reload(R.raw.sfx_reload),
    DryFire(R.raw.sfx_dryfire),
    Groan1(R.raw.sfx_groan1),
    Groan2(R.raw.sfx_groan2),
    Scream(R.raw.sfx_scream),
    Splat(R.raw.sfx_splat),
    Headshot(R.raw.sfx_headshot),
    Swipe(R.raw.sfx_swipe),
    Step(R.raw.sfx_step),
    Heart(R.raw.sfx_heart),
    Drone(R.raw.sfx_drone),
    Sting(R.raw.sfx_sting),
    Bell(R.raw.sfx_bell),
    Crate(R.raw.sfx_crate),
    Roar(R.raw.sfx_roar),
    Dawn(R.raw.sfx_dawn),
}

/** Tiny SoundPool wrapper. Volume follows the watch's media volume. */
class Sfx(context: Context) {
    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(14)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val ids = IntArray(Snd.entries.size)
    private val lastPlay = LongArray(Snd.entries.size)
    private val prefs = context.getSharedPreferences("fidget", Context.MODE_PRIVATE)
    val muted = mutableStateOf(prefs.getBoolean("muted", false))

    init {
        for (s in Snd.entries) ids[s.ordinal] = pool.load(context, s.res, 1)
    }

    fun toggleMute() {
        muted.value = !muted.value
        prefs.edit().putBoolean("muted", muted.value).apply()
        if (muted.value) pool.autoPause() else pool.autoResume()
    }

    /** One-shot. [rate] 0.5..2 shifts pitch; [jitter] adds a little random pitch so repeats don't sound robotic. */
    fun play(s: Snd, volume: Float = 1f, rate: Float = 1f, jitter: Float = 0.04f, minGapMs: Long = 12L): Int {
        if (muted.value) return 0
        val now = SystemClock.uptimeMillis()
        if (now - lastPlay[s.ordinal] < minGapMs) return 0
        lastPlay[s.ordinal] = now
        val v = volume.coerceIn(0f, 1f)
        val r = (rate * (1f + (Random.nextFloat() - 0.5f) * 2f * jitter)).coerceIn(0.5f, 2f)
        return pool.play(ids[s.ordinal], v, v, 1, 0, r)
    }

    fun pop(volume: Float = 1f, rate: Float = 1f) {
        val s = when (Random.nextInt(3)) { 0 -> Snd.Pop1; 1 -> Snd.Pop2; else -> Snd.Pop3 }
        play(s, volume, rate, jitter = 0.08f, minGapMs = 0L)
    }

    /** Start a looping sound at zero volume; drive it with [setLoop]. */
    fun startLoop(s: Snd): Int = pool.play(ids[s.ordinal], 0f, 0f, 2, -1, 1f)

    fun setLoop(stream: Int, volume: Float, rate: Float) {
        if (stream == 0) return
        val v = if (muted.value) 0f else volume.coerceIn(0f, 1f)
        pool.setVolume(stream, v, v)
        pool.setRate(stream, rate.coerceIn(0.5f, 2f))
    }

    fun stop(stream: Int) {
        if (stream != 0) pool.stop(stream)
    }

    fun release() = pool.release()
}

val LocalSfx = staticCompositionLocalOf<Sfx> { error("Sfx not provided") }

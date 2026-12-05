package com.adityaarya.fidgetorb.core

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf

/** Lifetime counters and personal bests, saved to SharedPreferences. */
class Stats(context: Context) {
    private val prefs = context.getSharedPreferences("fidget_stats", Context.MODE_PRIVATE)

    val fidgets = mutableIntStateOf(prefs.getInt("fidgets", 0))
    val bestRpm = mutableIntStateOf(prefs.getInt("bestRpm", 0))
    val bestCombo = mutableIntStateOf(prefs.getInt("bestCombo", 0))
    val sheetsCleared = mutableIntStateOf(prefs.getInt("sheets", 0))
    val notes = mutableIntStateOf(prefs.getInt("notes", 0))
    val bestBounces = mutableIntStateOf(prefs.getInt("bestBounces", 0))
    val pongWins = mutableIntStateOf(prefs.getInt("pongWins", 0))
    val bestPoolShots = mutableIntStateOf(prefs.getInt("bestPoolShots", 0))   // 0 = never cleared
    val bestBreakout = mutableIntStateOf(prefs.getInt("bestBreakout", 0))
    val bestSnake = mutableIntStateOf(prefs.getInt("bestSnake", 0))
    val bestStack = mutableIntStateOf(prefs.getInt("bestStack", 0))
    val hockeyWins = mutableIntStateOf(prefs.getInt("hockeyWins", 0))
    val bestSimon = mutableIntStateOf(prefs.getInt("bestSimon", 0))
    val bestOrbit = mutableIntStateOf(prefs.getInt("bestOrbit", 0))
    val bestGolf = mutableIntStateOf(prefs.getInt("bestGolf", 0))          // 0 = never finished
    val bestRush = mutableIntStateOf(prefs.getInt("bestRush", 0))           // metres
    val coins = mutableIntStateOf(prefs.getInt("coins", 0))
    val carsOwned = mutableIntStateOf(prefs.getInt("carsOwned", 1))         // bitmask, car 0 is free
    val selectedCar = mutableIntStateOf(prefs.getInt("selectedCar", 0))
    val bestShooter = mutableIntStateOf(prefs.getInt("bestShooter", 0))
    val bestWave = mutableIntStateOf(prefs.getInt("bestWave", 0))
    val rushWins = mutableIntStateOf(prefs.getInt("rushWins", 0))
    val rushBestTime = mutableIntStateOf(prefs.getInt("rushBestTime", 0))   // tenths of a second, 0 = never finished
    val rushBestPos = mutableIntStateOf(prefs.getInt("rushBestPos", 0))     // 0 = never finished
    val carPaint = mutableIntStateOf(prefs.getInt("carPaint", 0x3120))      // 4 bits of paint index per car
    val rushSteer = mutableIntStateOf(prefs.getInt("rushSteer", 0))         // 0 bezel, 1 wrist tilt
    val aceBest = mutableIntStateOf(prefs.getInt("aceBest", 0))
    val aceUnlocked = mutableIntStateOf(prefs.getInt("aceUnlocked", 1))     // missions open (1..3)
    val aceSteer = mutableIntStateOf(prefs.getInt("aceSteer", 0))           // 0 touch, 1 wrist tilt
    val nightBest = mutableIntStateOf(prefs.getInt("nightBest", 0))
    val nightRank = mutableIntStateOf(prefs.getInt("nightRank", 0))         // 0 none, 1 C .. 4 S

    fun fidget(n: Int = 1) { fidgets.intValue += n }

    /** Returns true when this is a new record. */
    fun recordRpm(rpm: Int): Boolean {
        if (rpm <= bestRpm.intValue) return false
        bestRpm.intValue = rpm
        return true
    }

    fun recordCombo(c: Int): Boolean {
        if (c <= bestCombo.intValue) return false
        bestCombo.intValue = c
        return true
    }

    fun recordBounces(b: Int): Boolean {
        if (b <= bestBounces.intValue) return false
        bestBounces.intValue = b
        return true
    }

    fun save() {
        prefs.edit()
            .putInt("fidgets", fidgets.intValue)
            .putInt("bestRpm", bestRpm.intValue)
            .putInt("bestCombo", bestCombo.intValue)
            .putInt("sheets", sheetsCleared.intValue)
            .putInt("notes", notes.intValue)
            .putInt("bestBounces", bestBounces.intValue)
            .putInt("pongWins", pongWins.intValue)
            .putInt("bestPoolShots", bestPoolShots.intValue)
            .putInt("bestBreakout", bestBreakout.intValue)
            .putInt("bestSnake", bestSnake.intValue)
            .putInt("bestStack", bestStack.intValue)
            .putInt("hockeyWins", hockeyWins.intValue)
            .putInt("bestSimon", bestSimon.intValue)
            .putInt("bestOrbit", bestOrbit.intValue)
            .putInt("bestGolf", bestGolf.intValue)
            .putInt("bestRush", bestRush.intValue)
            .putInt("coins", coins.intValue)
            .putInt("carsOwned", carsOwned.intValue)
            .putInt("selectedCar", selectedCar.intValue)
            .putInt("bestShooter", bestShooter.intValue)
            .putInt("bestWave", bestWave.intValue)
            .putInt("rushWins", rushWins.intValue)
            .putInt("rushBestTime", rushBestTime.intValue)
            .putInt("rushBestPos", rushBestPos.intValue)
            .putInt("carPaint", carPaint.intValue)
            .putInt("rushSteer", rushSteer.intValue)
            .putInt("aceBest", aceBest.intValue)
            .putInt("aceUnlocked", aceUnlocked.intValue)
            .putInt("aceSteer", aceSteer.intValue)
            .putInt("nightBest", nightBest.intValue)
            .putInt("nightRank", nightRank.intValue)
            .apply()
    }
}

val LocalStats = staticCompositionLocalOf<Stats> { error("Stats not provided") }

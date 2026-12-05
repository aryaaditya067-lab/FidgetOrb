package com.adityaarya.fidgetorb

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adityaarya.fidgetorb.core.BezelHub
import com.adityaarya.fidgetorb.core.Fx
import com.adityaarya.fidgetorb.core.FxBackground
import com.adityaarya.fidgetorb.core.FxForeground
import com.adityaarya.fidgetorb.core.Palette
import com.adityaarya.fidgetorb.core.glowRoundRect
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Column
import com.adityaarya.fidgetorb.core.Haptics
import com.adityaarya.fidgetorb.core.LocalBezel
import com.adityaarya.fidgetorb.core.LocalFx
import com.adityaarya.fidgetorb.core.LocalHaptics
import com.adityaarya.fidgetorb.core.LocalSfx
import com.adityaarya.fidgetorb.core.LocalStats
import com.adityaarya.fidgetorb.core.Sfx
import com.adityaarya.fidgetorb.core.Snd
import com.adityaarya.fidgetorb.core.Stats
import com.adityaarya.fidgetorb.core.rememberFrameLoop
import com.adityaarya.fidgetorb.games.GolfGame
import com.adityaarya.fidgetorb.games.HighwayGame
import com.adityaarya.fidgetorb.games.ShooterGame
import com.adityaarya.fidgetorb.games.NightVillageGame
import com.adityaarya.fidgetorb.games.SkyAceGame
import com.adityaarya.fidgetorb.games.OrbitDashGame
import com.adityaarya.fidgetorb.games.SnakeGame
import com.adityaarya.fidgetorb.games.StackGame
import com.adityaarya.fidgetorb.games.PongGame
import com.adityaarya.fidgetorb.games.PoolGame
import com.adityaarya.fidgetorb.modes.BallMode
import com.adityaarya.fidgetorb.modes.BubbleMode
import com.adityaarya.fidgetorb.modes.SpinnerMode
import com.adityaarya.fidgetorb.modes.SpringMode
import com.adityaarya.fidgetorb.modes.StringsMode
import com.adityaarya.fidgetorb.modes.ToggleMode
import kotlinx.coroutines.delay

/**
 * App opens on the mode carousel. Tap a mode to play.
 * Inside a mode: tap the bar at the top (or press Back) to return.
 */
@Composable
fun FidgetApp(sfx: Sfx, stats: Stats) {
    val context = LocalContext.current
    val fx = remember { Fx() }
    val haptics = remember {
        Haptics(context.applicationContext) { s ->
            fx.kick(s)
            if (s >= 0.25f) stats.fidget()
        }
    }
    val hub = remember { BezelHub() }
    val focus = remember { FocusRequester() }
    // screen: -2 = face (home), -1 = honeycomb menu, >= 0 = a mode
    var screen by rememberSaveable { mutableIntStateOf(-2) }
    var menuFocus by rememberSaveable { mutableIntStateOf(1) }
    val frame = rememberFrameLoop { fx.step(it) }

    fun goToMenu() {
        if (screen >= 0) {
            screen = -1
            haptics.click(0.5f)
            sfx.play(Snd.UiOpen, 0.6f, rate = 0.8f)
        }
    }

    BackHandler(enabled = screen != -2) {
        if (screen >= 0) goToMenu() else { screen = -2; haptics.tick(0.4f) }
    }

    CompositionLocalProvider(
        LocalHaptics provides haptics, LocalBezel provides hub, LocalFx provides fx,
        LocalSfx provides sfx, LocalStats provides stats,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onRotaryScrollEvent { e ->
                    val px = e.verticalScrollPixels
                    if (px != 0f) hub.listener?.invoke(if (px > 0f) 1 else -1)
                    true
                }
                .focusRequester(focus)
                .focusable(),
        ) {
            FxBackground()

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = fx.shakeX.floatValue
                        translationY = fx.shakeY.floatValue
                    },
            ) {
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = {
                        if (targetState > initialState) {
                            (fadeIn(tween(240)) + scaleIn(animationSpec = tween(360), initialScale = 0.7f)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(animationSpec = tween(240), targetScale = 1.25f))
                        } else {
                            (fadeIn(tween(240)) + scaleIn(animationSpec = tween(360), initialScale = 1.25f)) togetherWith
                                (fadeOut(tween(160)) + scaleOut(animationSpec = tween(240), targetScale = 0.7f))
                        }
                    },
                    label = "screen",
                ) { target ->
                    when {
                        target == -2 -> FaceScreen(onTap = { screen = -1 })
                        target == -1 -> ModePicker(
                            focusItem = menuFocus,
                            onFocus = { menuFocus = it },
                            onOpenMode = { screen = it.ordinal },
                            onFace = { screen = -2 },
                        )
                        else -> ModeScreen(Mode.entries[target], onMenu = { goToMenu() })
                    }
                }
            }

            FxForeground(fx, frame)
        }
    }

    LaunchedEffect(screen) { focus.requestFocus() }
}

@Composable
private fun ModeScreen(mode: Mode, onMenu: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        when (mode) {
            Mode.Spinner -> SpinnerMode()
            Mode.Bubbles -> BubbleMode()
            Mode.Strings -> StringsMode()
            Mode.Ball -> BallMode()
            Mode.Toggle -> ToggleMode()
            Mode.Spring -> SpringMode()
            Mode.Pong -> PongGame()
            Mode.Pool -> PoolGame()
            Mode.Snake -> SnakeGame()
            Mode.Stack -> StackGame()
            Mode.Orbit -> OrbitDashGame()
            Mode.Golf -> GolfGame()
            Mode.Rush -> HighwayGame()
            Mode.Shooter -> ShooterGame()
            Mode.Ace -> SkyAceGame()
            Mode.Night -> NightVillageGame()
        }

        MenuButton(onMenu, Modifier.align(Alignment.TopCenter).padding(top = 2.dp))

        var show by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(1600)
            show = false
        }
        val a by animateFloatAsState(if (show) 1f else 0f, tween(600), label = "title")
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 44.dp)
                .graphicsLayer { alpha = a },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                mode.title,
                style = TextStyle(color = Palette.Core, fontSize = 14.sp, textAlign = TextAlign.Center),
            )
            BasicText(
                "tap the top bar for menu",
                style = TextStyle(color = Palette.Soft.copy(alpha = 0.6f), fontSize = 10.sp, textAlign = TextAlign.Center),
            )
        }
    }
}

/** Glowing pill at 12 o'clock with a big invisible hit area. */
@Composable
private fun MenuButton(onClick: () -> Unit, modifier: Modifier) {
    val click by rememberUpdatedState(onClick)
    val t = rememberInfiniteTransition(label = "menu")
    val pulse by t.animateFloat(0.5f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "pulse")
    Canvas(
        modifier
            .size(width = 100.dp, height = 42.dp)
            .graphicsLayer()
            .pointerInput(Unit) { detectTapGestures { click() } },
    ) {
        val w = 26.dp.toPx()
        val h = 6.dp.toPx()
        val tl = Offset(size.width / 2f - w / 2f, 15.dp.toPx())
        drawRoundRect(Palette.Glow.copy(alpha = 0.25f * pulse), tl, Size(w, h), CornerRadius(h / 2f, h / 2f))
        glowRoundRect(tl, Size(w, h), h / 2f, 2f, 0.4f + 0.5f * pulse)
    }
}

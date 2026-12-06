# Fidget Orb

**Fidget toys and games for the Galaxy Watch 6 Classic**, with haptics, sound and rotating-bezel control.
Six fidget toys and ten games, written in Kotlin and Jetpack Compose (Canvas) without a game engine.

<img src="docs/night-village.png" alt="Night Village running on the watch: zombies on the main street, the Butcher boss at the church, crawlers in the graveyard" width="100%">

<sub>Night Village, a first-person 3D zombie shooter with its own renderer: torchlight that follows your aim, flickering street lamps, fog and a heartbeat on your wrist when a zombie is close.</sub>

![Kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Canvas-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
![Wear OS](https://img.shields.io/badge/Wear%20OS-API%2030%2B-34A853?style=flat-square&logo=wearos&logoColor=white)
![No game engine](https://img.shields.io/badge/game%20engine-none-24292f?style=flat-square)

**Navigation:** the app opens on a honeycomb menu. Turn the bezel and tap to choose. The **Back button** (lower side key) returns to the menu; pressing Back again on the menu closes the app.

## Fidget toys

| Toy | How to play | Bezel |
|---|---|---|
| Spinner | Drag in a circle to spin it, touch to stop it | Each click kicks the spin |
| Bubble Wrap | Press or slide your finger over the bubbles | Pops bubbles one by one |
| Strings | Drag across the strings to pluck or strum | Plucks the strings one by one |
| Tilt Ball | Tilt the watch, or flick the ball with a finger | Pushes the ball along the rim |
| Switch | Drag, flick or tap | Clockwise = ON, anticlockwise = OFF |
| Spring | Pull the handle down or push it up, then release | Bumps the spring |

## Games

| Game | What it is |
|---|---|
| **Night Village** | First-person zombie horror in a 3D village at night. Tap to shoot, bezel to look around, swipe down to reload, swipe up for the shotgun. Six zones and a boss; the watch pulses like a heartbeat when a zombie is close. |
| **Sky Ace** | Low-poly 3D jet combat: three missions with bosses, guns with aim assist, lock-on missiles, bezel barrel rolls. |
| **Highway Rush** | Behind-the-car racing on a pseudo-3D road with curves, hills and a tunnel against 5 rivals. Bezel changes lanes; hold the screen to drift. |
| Space Shooter | Wave shooter with a boss every 5 waves. |
| Pong | First to 5. |
| 8-Ball Pool | Sink every ball in as few shots as you can. |
| Snake | The bezel steers. |
| Stack | Tap to drop the block. |
| Orbit Dash | Tap to switch lanes. |
| Mini Golf | Six holes. |

## How it is built

- `core/`: frame loop, touch tracking and bezel routing (`Loop.kt`), haptics (`Haptics.kt`), sound effects on SoundPool (`Sfx.kt`), saved scores (`Stats.kt`).
- `modes/`: one file per fidget toy.
- `games/`: one or more files per game. All physics are hand-written.
  - Night Village (`Night*.kt`) draws its whole scene with a few batched `Canvas.drawVertices` calls: view-space near-plane clipping, painter's sorting, and per-vertex torch, street-lamp and moonlight with fog. The village geometry and its baked lamp light ship as `res/raw/night_world.bin`.
  - Sky Ace (`Ace*.kt`) renders flat-shaded low-poly meshes; Highway Rush (`Rush*.kt`, `HighwayGame.kt`) uses a segment-projected pseudo-3D road.
- `tools/`: Python scripts (numpy, scipy, Pillow) that regenerate the assets:
  - `gen_sfx.py`, `gen_car_sfx.py`, `gen_ace_sfx.py`, `gen_night_sfx.py OUT_DIR` write the sound effects into `res/raw`.
  - `night/build_world.py OUT.bin` builds the Night Village world; `night/preview.py WORLD.bin PREFIX` renders preview frames of it offline.

No network and no Firebase; the only permission is `VIBRATE`.

## Build and install (Wi-Fi ADB)

1. In Android Studio choose **Open** and select the `FidgetOrb` folder that contains `settings.gradle.kts`. Let Gradle sync finish (the first sync needs internet).
2. On the watch: Settings → About watch → Software → tap *Software version* 5 times to unlock Developer options.
3. Developer options → turn on **ADB debugging** and **Wireless debugging** → *Pair new device*. The watch and laptop must be on the same Wi-Fi.
4. In Android Studio: device dropdown → **Pair Devices Using Wi-Fi** → *Pair using pairing code*, then enter the code shown on the watch.
   Or from a terminal:
   ```
   adb pair <watch-ip>:<pair-port>      # enter the 6-digit code from the watch
   adb connect <watch-ip>:<port>
   ```
5. Select the watch in the device dropdown and press ▶ Run, or run `./gradlew installDebug`.

## Troubleshooting

- **"Add Configuration" instead of "app":** you opened the wrong folder. Open the folder that contains `settings.gradle.kts`.
- **Sync fails or Studio suggests an AGP/Kotlin upgrade:** run the upgrade assistant. Current versions: AGP 8.7.3, Kotlin 2.1.0, Compose BOM 2024.12.01, Gradle 8.11.1.
- **Bezel feels reversed:** in `FidgetApp.kt`, flip `if (px > 0f) 1 else -1`.
- **Haptics too weak or too strong:** adjust `amp()` or the one-shot durations in `Haptics.kt`.
- **Night Village too dark or stuttering:** raise `TORCH` or lower `FAR` in the `NV` object at the top of `games/NightWorld.kt`.

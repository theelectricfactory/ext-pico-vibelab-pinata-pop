# Piñata Pop

## Overview

Piñata Pop is a mixed-reality party game for PICO OS 6. A piñata hangs in the player's own room and throws treats: the player catches the sweets with their tracked hands (or controllers) and dodges the yucky surprises, across six parties with a different piñata each. The app is available in English and Simplified Chinese.

## Tech Stack

### Platform

- PICO OS 6.
- One `DefaultStage` in the **Mixed** style: the app opens straight into Full Space, with virtual content over the real room (passthrough on).
- 3D content is driven by the Spatial SDK's ECS (entities and a per-frame system). The 2D UI is six attachment panels placed in the room: HUD, countdown, first-time hint, two sign slots, and the main panel (title, party card, pause, results, settings and exit confirmation).

### Language and SDK

- **Kotlin** 2.0.0.
- **Jetpack Compose** (Kotlin Compose compiler plugin 2.0.0), through PICO SpatialUI, which ships its own Compose UI and Foundation.
- **PICO Spatial SDK** 6.2.8 (BOM `com.pico.spatial:bom:6.2.8`), with these modules:
  - `com.pico.spatial.core:core`: entities, models, materials, lights, collision ray casts, blend shapes and the music audio channel.
  - `com.pico.spatial.ui:platform`: the launch activity, Stage navigation, physical length conversion and controller haptics.
  - `com.pico.spatial.ui:foundation`: the Stage, `SpatialView` with attachment panels, ECS system registration, spatial hover effects and haptic feedback on taps.
  - `com.pico.spatial.ui:design`: `PicoTheme` and the SpatialUI text component.
  - `com.pico.spatial.tracking:tracking`: hand, controller and head tracking, used to catch treats and to place the content around the player.
  - `com.pico.spatial.sense:sense`: the room's spatial mesh, used to find the real ceiling the piñata hangs from and the floor its pieces land on.

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

- ElevenLabs
- Tripo AI
- Figma Make
- Weavy
- Blender
- OpenAI

## AI Model

Claude Opus 5.5 (Anthropic).

## Requirements and Setup

- PICO Spatial SDK 6.2 installed.
- JDK 17 or newer, needed to run Android Gradle Plugin 8.x. The code itself targets Java 11.
- Android SDK with API level 35.
- A PICO headset running PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator.

Create a `local.properties` file in the project root that points to your Android SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

On first launch the app asks for two permissions: hand tracking (to catch with the hands) and spatial data (to find the room's ceiling and floor). Without them it still runs: controllers catch instead of hands, and the piñata uses default heights.

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A release build needs its own signing configuration.

## Project Structure

```
app/src/main/
├── AndroidManifest.xml      The Stage configuration and permissions
├── assets/models/           3D models: candy, piñatas, special treats and the title logo
├── assets/audio/            Sound effects and music
├── java/.../vibelab/
│   ├── platform/            Application, launch activity and runtime permissions
│   ├── domain/              Game rules in plain Kotlin: parties, scoring, volleys, ballistics
│   ├── data/                Saved progress and settings
│   ├── state/               Game and settings state
│   ├── game/                The 3D world: piñata, treats, catching, lights, sound
│   └── ui/                  Panels, theme, components and localization
└── res/                     Icons, fonts and strings (English and Simplified Chinese)
```

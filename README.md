# Piñata Pop

## Overview

Piñata Pop is a mixed-reality party game for PICO OS 6. A piñata hangs in the player's own room and throws treats: the player catches the sweets with their tracked hands (or controllers) and dodges the yucky surprises, across six parties with a different piñata each. The app is available in English and Simplified Chinese.

Piñata Pop is made to be published on **PICO VibeLab**.

### Features

- **Six parties**, one per piñata (star, donkey, donut, cupcake, heart and crown), each 60 to 90 seconds long, with a sweetness goal and faster throws, bigger volleys or a new surprise as the parties go on.
- **Treats**: sweets (gummy bears, marshmallows, jellies, hard candy) add sweetness; super treats give a big boost (gold coins, golden candy) or start a **sugar rush** that doubles sweetness for a few seconds (rainbow stars); yucky surprises (sprouts, rubber spiders, whoopee cushions) take sweetness away if caught. Catching several in a row earns a streak bonus.
- **Catching with the hands**: the palm and fingertips touch the treats, with a candy ring around each hand that shows the catch area. Controllers work as a fallback.
- **A physical piñata**: it hangs from the real ceiling when the room's spatial mesh finds one, swings and twists, reacts when the player's hands or controllers push it, and bursts into pieces that land on the real floor when a party is won.
- **Stars and progress**: one to three stars per party, saved on the device. A shelf under the party card shows the stars earned, and any party already reached can be replayed.
- **Help when it is needed**: a hint before the first party, and, in the early parties, golden candy aimed right at the player when they fall well behind the goal's pace.
- **Feedback**: signs pop up near the catches, a countdown starts every party, and every catch and throw has its own sound, with music, controller haptics and confetti.
- **Settings**: language (English or Simplified Chinese), sound effects and music. The party pauses when the system menu opens, and the app can be left at any time, mid-party too, after a confirmation.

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
| Android Gradle Plugin | 8.13.2 |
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

- JDK 17 or newer, needed to run Android Gradle Plugin 8.13. The code itself targets Java 11.
- Android SDK with API level 35.
- Internet access on the first build: Gradle downloads the PICO Spatial SDK from its public Maven repository (`https://artifact.bytedance.com/repository/Volcengine`, declared in `settings.gradle.kts`), and everything else from Google's Maven repository and Maven Central.
- A PICO headset running PICO OS 6, or the PICO emulator.
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator.

Create a `local.properties` file in the project root that points to your Android SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

On first launch the app asks for two permissions: hand tracking (to catch with the hands) and spatial data (to find the room's ceiling and floor). Without them it still runs: controllers catch instead of hands, and the piñata uses default heights.

## Build

For testing, build a debug APK:

```bash
./gradlew :app:assembleDebug
```

It is written to `app/build/outputs/apk/debug/app-debug.apk`, signed with the local debug key, ready to install on a headset or the emulator.

For publishing, build the release APK:

```bash
./gradlew assembleRelease
```

It is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. It is unsigned on purpose: the project configures no release signing, and PICO signs the APK when it publishes the app.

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
licenses/                    Licenses of the fonts the app ships (SIL Open Font License)
```

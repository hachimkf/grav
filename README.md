# GRAV

An offline Android weight tracker built with Kotlin and Jetpack Compose. Since 0.3.0 the design is a pure black (dark) or pure white (light) canvas with colourful watch-complication-style widgets, and a floating liquid-glass tab bar with blurred top and bottom edges (ported from the Mintline app). Earlier blue/pastel and ivory/cobalt directions are superseded.

## Run

Open this folder in Android Studio, select a JDK 17 installation and let Gradle sync. Set `sdk.dir` in your own untracked `local.properties`, or configure `ANDROID_HOME`.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The project pins Gradle 9.1.0, AGP 9.0.1 (built-in Kotlin, compose plugin 2.3.20), Compose BOM 2026.03.01, compileSdk 37 and NDK 28.2.13676358. It targets SDK 35 and requires Android 8/API 26 or later. The NDK pin avoids a broken local NDK 27 install; no application-specific native code is used.

This machine's working command:

```sh
JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Working features

- Home with weekly kg lost/gained, latest weight and editable goal.
- Previous-week navigation, four-week daily weight chart and eight weekly summaries.
- Manual weigh-ins with decimal validation and an Android date picker for older readings.
- Persistent local SQLite readings; name and goal stored in local preferences.
- History and per-reading deletion confirmation; weekly figures recalculate automatically.
- CSV and JSON file export through the Android share sheet.
- Optional, explicitly labeled demo dataset; removing demo readings preserves manual/scale readings.
- Live **Scale** tab: opening it starts a passive Xiaomi 13-byte `0x181B` kg scan (permission asked automatically); the dial follows the scale live. A stable reading is saved automatically once, with Undo. A new save needs you to step off, or a clearly different weight (> 0.3 kg); the same weight within 90 s is never saved twice. Scanning stops when you leave the tab or background the app, and restarts after its 45 s timeout while the tab is open. The first scale used is remembered.
- Back button: from any tab it returns to Home; on Home, press twice within 2 s to close.
- No cloud account, analytics or subscription. Backups/transfers disabled in manifest and extraction rules.
- Internet is used **only** when you tap Settings → *Check for updates*: GRAV asks the public GitHub Releases API for the latest version, downloads the signed APK, checks it is a newer build of this same app, and hands it to the Android installer. Readings are never uploaded.

## Install & update

Download the latest APK from [Releases](https://github.com/hachimkf/grav/releases). Later versions install from inside the app (Settings → *Check for updates*). The first time, Android asks you to allow GRAV to install updates.

## Publish a new version

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Commit and push.
3. `scripts/release.sh "What changed"` — builds, tests, signs with the release key from `~/.gradle/gradle.properties`, tags and creates the GitHub release.

Every release must be signed with the same key (`~/.android/grav-release.jks`); back it up — without it, installed copies can no longer be updated in place.

## Weekly calculation

Monday–Sunday weeks in the device's local timezone. Average readings per day first, then average those daily means per week, so extra measurements on one day do not overweight it. **Kg lost = previous week's mean − selected week's mean.** Negative results are labeled kg up. Current week is explicitly “so far”. A missing adjacent week yields an unknown change, never a fabricated zero. Demo data participates in averages while loaded and is clearly labeled.

## Verify on an emulator

After installing the APK, `python3 scripts/smoke_ui.py` runs the UI workflow on **emulator-5554** and captures screenshots; `python3 scripts/capture_states.py` captures light and dark screens with demo data. Both clear only this app's data on that emulator. Do not point it at a personal device.

See `HANDOVER.md` for implementation limits and the next tasks. This is a working first version, not the complete original hardware/BIA/Health Connect brief.

## Third-party code

`app/src/main/java/com/grav/app/liquid/` adapts Kyant's liquid bottom tabs (Apache License 2.0, via `io.github.kyant0:backdrop`) and the edge-blur helper from the Mintline app.

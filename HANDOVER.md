# GRAV handover · 3 December 2026

## User direction

Build the Android application, using the newer blue-gradient and pastel-health-dashboard references. Weekly kilograms lost are the main product feature. Preserve offline operation. The older generated ivory/cobalt boards are historical references, not the current source of truth.

## Implemented

Native Kotlin/Compose Android project with a working Gradle wrapper, manifest, icon and theme. Four routes: Home, Progress, History, Settings. Soft blue gradient home hero with the week's kg change, pastel weight/goal cards, weekly summary cards and floating bottom navigation. Profile/name/goal editing, manual dated weigh-ins, local SQLite persistence, deletion confirmation, charting and CSV/JSON file exports work. No auto-generated health metrics or fake readings are displayed on first launch. Optional demo data is clearly marked and removable independently.

Weekly results use daily averages followed by weekly averages, Monday–Sunday in the device timezone. Compare adjacent weeks; no data means no claim of kg lost. The current week remains provisional. UI updates immediately after adding/removing readings.

A visible-only passive BLE scale capture flow is implemented: permission request, kg-only 13-byte 0x181B decode, stabilization/load-removed checks, 45-second timeout, preview expiry, explicit user confirmation, and local broadcast-address binding. Repeated packets update one preview; a consumed confirmation cannot save twice within that session. User can forget the saved scale in Settings. Scale readings are saved with source “Xiaomi”; missing impedance never creates invented composition metrics.

## UI pass · 2 December 2026 (Material 3 Expressive navigation + widgets)

User asked for: an icon-only, modern Material 3 Expressive bottom bar (small, blue + white, with a dark version), "sport clock"-style widgets and large smoothly animating sliders showing the data, in calm blue with soft companion colours. The Figma community file (403) and Pinterest pin (JS-only) could not be fetched, so the widgets follow Material 3 Expressive conventions rather than copying those files.

Done:
- `GravTheme.kt`: `GravColors` tokens (light + dark), `GravTheme` (follows system dark mode), `rememberReducedMotion()` (Animator duration scale 0 ⇒ snap), `gravSpring`, `animatedFraction` (springs from 0 on first show).
- `GravComponents.kt`: `GravNavBar` (icon-only floating pill, blue indicator that springs between tabs, separate round blue + button, TalkBack labels kept via contentDescription so UI tests still tap "Home"/"History"…; soft paper fade behind it), `DialCard`, `WeekDial` (7 day segments, Monday at 12 o'clock, white dot = today), `ChangeDial` (stopwatch bezel, 60 ticks, one lap = 1 kg; null change draws only the bezel), `PillSlider` (44dp track, gradient fill + white knob, start/end labels).
- Home: provisional pill ("This week so far · provisional" / "Completed week"), hero number springs between weeks, then the two dials, then "At a glance" sliders: latest weight within its 28-day daily-average range, goal progress (first stored reading → goal; tap edits goal), consistency (days weighed of last 28). All values derive from stored readings and the user's goal only.
- Pages crossfade (snap under reduced motion); hero gradient fades out off Home; content scrolls under the floating bar.
- Dark theme: navy gradient hero, dark pastel cards, `values-night/styles.xml` window background. Cards set `contentColor` so text never falls back to black.
- New copy lives in `res/values/strings.xml`; manifest label uses `@string/app_name`.
- `scripts/capture_states.py`: emulator-only capture of demo + goal states in light and dark (screens 06–13), removes demo data afterwards. Clears GRAV data on emulator-5554.

Still to do (UI):
- Move remaining inline copy in `GravUi.kt`, `ScaleDialog.kt`, `MainActivity.kt` into strings.xml (the smoke test matches some literal texts—update both together).
- Progress chart: axis labels, unit, tap-to-select a point with date/value; visible gaps for missing days.
- History: LazyColumn, richer date headers, source chips; intentional loading/empty state.
- Entry: bottom sheet with Material 3 date picker; scale states (scanning/receiving/stable/expired/permission) with one visual treatment—never imply capture that did not happen.
- Settings grouping and profile sheet; verify 200% font scale and 320dp widths (dial row is two columns—consider stacking under ~360dp or large fonts); haptics on nav switch.

## Dark redesign, icon, GitHub and in-app updates · 2 December 2026

- Dark theme follows the user's dark reference: charcoal surfaces (#131417 / #1F2024), one vivid blue (#2F6BFF), blue radial glow behind the Home hero, glow gradient on the Weekly change card, rounded-rectangle nav + blue rounded-rect active pill in dark (circles in light).
- Launcher icon: adaptive icon from the user's scale-dial artwork. `mipmap-*/grav_icon_fg.webp` (dial cut out with an elliptical mask, 58% height, soft shadow), `drawable/grav_icon_bg.xml` cobalt gradient, `drawable/grav_icon_mono.xml` themed-icon silhouette. 2 MB originals kept locally in `design/icon/` and `design/icons/` (git-ignored).
- Repository: https://github.com/hachimkf/grav (public, branch `main`). Third-party reference images in `design/` are git-ignored.
- Updates: `AppUpdater.kt` + `UpdateCard.kt` (Settings). Manual only; GitHub Releases API → first `.apk` asset → https-only allowed hosts with manual redirect checks → `getPackageArchiveInfo` must be same package and higher versionCode → FileProvider (`cache/updates`) → system installer. `INTERNET` and `REQUEST_INSTALL_PACKAGES` added for this only. `isNewerVersion` has unit tests.
- Signing: release key `~/.android/grav-release.jks`, credentials in `~/.gradle/gradle.properties` (`GRAV_KEYSTORE*`). Never commit them. Losing the key breaks in-place updates. Debug builds use the machine debug key, so a debug install cannot update to a release APK (uninstall needed, which deletes readings).
- Release: bump versionCode/versionName, push, run `scripts/release.sh "notes"`. v0.2.0 published (10.8 MB, unminified; enabling R8 would shrink it — test BLE/Compose after).
- Verified on emulator: a temporary release-signed 0.1.0 found v0.2.0 on GitHub, showed notes, downloaded and verified it, and opened Android's "Install unknown apps" permission. **Not verified:** granting that permission and completing the system install (left for the user), and reading persistence across that update.
- Emulator note: `fasto_test` simulated Wi-Fi has broken DNS; use `adb shell svc wifi disable && adb shell svc data enable` before testing network features.

## Black/white widgets, liquid nav, live Scale tab · 3 December 2026 (v0.3.0)

User asked for: Apple-Watch-style colourful widgets on pure black (pure white in light mode), no + button, the nav bar exactly like the Mintline football app with the same top/bottom blur, two back presses to exit, a live auto-updating scale in its own tab, and a calmer, less hectic layout.

- Toolchain upgraded to Mintline's: Gradle 9.1.0, AGP 9.0.1 (built-in Kotlin, no `kotlin.android` plugin), compose plugin 2.3.20, compileSdk 37, BOM 2026.03.01, `io.github.kyant0:backdrop:1.0.6`.
- `GravTheme.kt`: new `GravColors` (bg #000/#FFF, grey cards, one bright accent per widget: blue, green, lime, cyan, yellow, orange, pink, purple, red).
- `GravWidgets.kt` (replaces `GravComponents.kt`): weekly change hero with 14-day path, weigh-in day capsules, goal zone gauge, latest-weight slider, trend area chart (tap/drag to inspect, gaps kept), weekly average bars (missing weeks dashed), rotating scale dial.
- `GravNav.kt` + `liquid/`: Mintline's LiquidBottomTabs (glass lens + draggable droplet), icon-only with spoken labels. `liquid/EdgeBlur.kt` blurs content under the status bar and behind the bar (RenderEffect on API 31+, scrim fallback below). The highlight shader runs only on API 33+.
- Five tabs: Home, Scale, Progress, History, Settings. The + FAB is gone; *Add weigh-in* lives on History and on the Scale tab (*Enter manually*).
- `ScaleScreen.kt` (replaces `ScaleDialog.kt`): scan starts on entering the tab and stops on leaving/ON_STOP; restarts after the 45 s timeout while visible. **Behaviour change by user request:** a stable reading auto-saves (source "Xiaomi") with Undo instead of explicit confirmation. Duplicate guards: re-arm only after load removed or a > 0.3 kg change; same weight ±0.15 kg within 90 s is skipped.
- Back: non-Home tab → Home; Home needs two presses within 2 s ("Press back again to exit").
- Copy moved into `strings.xml` for the new widgets and scale tab.
- Verified on fasto_test (API 35): build/test/lint pass (12 tests, 0 lint errors); `smoke_ui.py` passes (now also checks the Scale tab and double-back exit); `capture_states.py` → `screenshots/06`–`17` light and dark. The emulator has no BLE scale, so live capture/auto-save is **not** hardware-verified.

## Redesign + Daily tab · 13 December 2026 (uncommitted)

- **Look:** a dot-matrix design language: grey canvas, white tiles, black ink and one orange accent. Files: `DotMatrix.kt` and `GravTheme.kt`.
- **Unchanged:** the liquid nav and edge blur.
- **Tabs:** Home, Scale, History, Daily.
- **History** (`HistoryScreen.kt`): Mintline-style curved day strip plus a draggable week drawer.
- **Settings:** reduced to the essentials and opened from Home's gear.
- **Weekly weigh-in reminder:** `WeighInReminder.kt`, using AlarmManager and a receiver that reschedules after boot and time changes.
- **Daily tab:** `daily/`.
  - Pure logic lives in `MovePlan.kt` (planner and session progress) and `DinnerPicker.kt` (bands, picks, scaling).
  - Storage is `DailyStore.kt`: `daily.db` for the session log, SharedPreferences `daily` for prefs, today's plan, today's picks, resume state and the 7-day shown history.
  - UI is in `DailyPage.kt`, `MoveWindow.kt`, `DinnerWindow.kt` and `DailyUiKit.kt`.
- **Tests:** `DailyLogicTest` (17) covers:
  - rollover
  - repeatable weeks
  - stability
  - swap and lighter
  - intervals
  - skip ≠ complete
  - missing media
  - bundled files
  - calorie boundaries
  - repeats
  - strict diets
  - empty results
  - scaling
  - nutrition
- **Not yet verified on a device or emulator:** player timing, resume after backgrounding, midnight rollover while open, and image rendering.
- **Partial image download:** only 69 of the 201 recipes have bundled images, because the network dropped during curation. Rerun `scripts/daily/curate_dinners.py` to fetch the rest.

## Gauges, entrance motion and Workouts tab · 13 December 2026 (v0.5.1 → next)

- 0.5.1 shipped the watch-style gauges (`Gauges.kt`), the colour spectrum in `GravTheme.kt` and the user's nav and profile icons (`res/drawable/ic_grav_*.xml`).
- **Entrance motion:** `LocalEntrance` goes up on every `ON_START`.
  - `Widget` applies `entranceMotion()`: each card rises, fades and scales in, with a delay that follows its position on screen.
  - `ArcGauge` sweeps up from 0, `SegmentRing` draws its segments in one after another, and `GaugeNumber` counts up. Time values (mm:ss) don't count up.
  - All of it is skipped when reduced motion is on.
- **Dinner removed** at the user's request: code, recipe assets and tests.
- **Daily tab is now Workouts** (`daily/WorkoutsScreen.kt`): a hero photo with a blurred, faded bottom, then a compact layout.
- **Not yet verified on a device:** the blur needs API 31+ (older phones get only the fade), how the photo looks in the light theme, and entrance timing.

## Main files

- `app/src/main/java/com/grav/app/GravUi.kt`: screens and dialogs.
- `GravTheme.kt` / `GravWidgets.kt` / `GravNav.kt` / `liquid/`: tokens, motion helpers, widgets, liquid nav and edge blur.
- `AppUpdater.kt` / `UpdateCard.kt`: GitHub Releases updater and its Settings card.
- `scripts/release.sh`: signed build + GitHub release.
- `MainActivity.kt`: activity state, coroutine-backed database operations, preferences and file sharing.
- `ReadingStore.kt`: SQLite schema, reads/writes and isolated demo transaction.
- `Progress.kt`: daily/weekly aggregation and weight validation; Android-independent.
- `XiaomiScaleParser.kt`: pure 13-byte kg packet decoder.
- `ScaleBleScanner.kt`: Android scanner, errors and timeout.
- `ScaleScreen.kt`: live Scale tab — permissions, visible-only scanning, binding, auto-save with Undo and duplicate guards.
- `app/src/test/...`: calculation and parser tests.
- `scripts/smoke_ui.py`: emulator-only end-to-end UI smoke check.
- `screenshots/`: actual emulator captures, not generated mockups.

## Next tasks in order

1. **Real hardware verification (now including auto-save/Undo on the Scale tab):** test on the user's Xiaomi Body Composition Scale 2 and Samsung/Android phone. Verify advertisements under neverForLocation, kg header, stabilization sequence, scan timing, repeated packets, load removal, Bluetooth changes and permission denial. Current implementation has parser unit tests and emulator UI verification, not real hardware verification. It accepts only header 0x02/kg; lbs/jin and 10-byte scales are intentionally rejected.
2. **Biometric onboarding and BIA:** add height, birth year, biological sex and training-mode profile fields. Preserve raw impedance and measurement metadata in the database. Select and validate appropriately licensed formulas before implementing fat/muscle/water/bone/BMR estimates. Never relabel muscle mass as skeletal muscle without a matching model. Do not infer medical/hydration diagnoses from one reading.
3. **Weekly reminders/notifications:** add local day/time configuration, notification permission handling, reboot/rescheduling support and OEM battery behavior testing. Weekly UI reports exist; scheduled notification delivery does not yet exist.
4. **Health Connect:** optional consent, accurate supported record types, idempotent writes and visible write status. No integration currently exists.
5. **Glance widgets:** 4×2 and 4×4 using the new pastel design, latest weight, weekly delta, chart and a button opening capture. No widgets currently exist.
6. **Storage evolution:** current native SQLite store is deliberately small; the original brief preferred Room. Introduce Room with a migration preserving the existing `readings(id,timestamp,kg,source)` table, rather than destructive recreation, when extending the data model. Add ViewModel/state restoration for a more complex capture flow.
7. **Finish product polish:** dark theme, kg/lb presentation, accessible large-font/small-display review, localization/string resources, a separate 7-day EMA trend, richer chart axes/period labels, live packet/confirmation haptics, deterministic on-device coaching, lazy history for large datasets, full profile onboarding, release signing and distribution setup. Current activity-level state reloads on recreation; failed-save dialogs require re-entry. Export is supported; import/restore is not.

## Validation

Build command: `JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` — passed. Nine unit tests passed (five progress/validation, four parser). Lint: zero errors, twelve warnings, primarily dependency/target update suggestions, KTX style suggestions and newer manifest attributes. Debug APK installed and launched on an API 35 arm64 emulator. Emulator smoke test passed: fresh empty state, manual weigh-in, persistence after force-stop/restart, navigation, demo creation/removal preserving the manual reading, JSON file export with 36 records, confirmed deletion and scale-capture dialog open/cancel. Actual screenshots are in `screenshots/01`–`05` (smoke test) and `06`–`13` (capture_states.py: widgets, glance sliders, progress, history, settings, dark home/glance/progress). Last verified 2 December 2026: build/test/lint passed (9 tests, 0 lint errors, 12 warnings), smoke test passed on API 35 emulator. The home/progress screenshots use explicitly loaded sample readings. Runtime Bluetooth permission/capture on a physical phone, CSV export recipients, profile roundtrip and large-font layouts have not been verified end to end. Hardware correctness must not be inferred from successful emulator tests.

## Protocol reference

`XiaomiScaleParser.kt` follows the documented 0x181B kg frame layout (header byte 0, status flags byte 1, impedance bytes 9–10, weight bytes 11–12). The user's pasted brief described flags across bytes 0–1; the decoder uses the verified byte 1 layout.

Reference: https://github.com/ipanalytics/Xiaomi-Scale-Unlocked-Reverse-Engineering/blob/main/docs/protocol.md

No code or formula was copied from openScale; formula licensing must be reviewed before reuse.

## Continue prompt

“Continue GRAV in /Users/sasa/Grav. Read README.md and HANDOVER.md first. Preserve the newer blue-gradient/pastel design and daily-mean weekly kg comparisons. Build/test the current app before changing it. Prioritize real Xiaomi kg advertisement capture verification, then persist raw impedance/profile data and implement validated, licensed BIA formulas. Do not overwrite existing weights or replace them with sample data. Keep unsupported features explicitly unavailable until implemented.”

> Superseded design direction: the user selected the newer blue-gradient/pastel references. Start with ../README.md and ../HANDOVER.md and the current Compose source. This file preserves the earlier proposal only.

# GRAV UI handoff

Implement the Android UI described here using Kotlin, Jetpack Compose and Material 3. The accompanying boards are visual references; this document governs exact copy, values, states and behavior. The source project brief is product context, not a request to implement the entire Bluetooth engine as part of this design handoff.

## Visual system

- Background: warm ivory `#FAF8F2`; surface: `#FFFFFF`; subtle surface: `#EDEEEB`.
- Ink: `#15171B`; secondary: `#62666E`; accent: cobalt `#1236EF`; decorative cyan: `#A9EAF5`.
- Light theme by default. Dark theme uses `#111315` background, `#1C2024` surfaces, `#F7F7F2` text and `#A9B9FF` accent. Check actual text contrast during implementation.
- Use a 412 × 892 dp reference viewport, adapting to available width and system insets. Horizontal content padding 24 dp; spacing scale 4/8/12/16/24/32/48 dp.
- Cards: 24 dp corners; controls: 16 dp corners; primary buttons: 56 dp high, capsule shape. Use 1 dp dividers and minimal shadows. Minimum touch targets 48 dp.
- Headings: bold sans, 32/36 sp; body: 16/24 sp; labels: 12/16 sp. Hero numbers: condensed bold, 88–112 sp with tabular figures; units: 20 sp. Prefer bundled Roboto Flex or a bundled equivalent, never a network font dependency.
- Cobalt identifies primary actions, selection and live values. Cyan is a decorative hero wash. Do not color weight loss green or weight gain red by default.
- Icons: consistent outlined Material Symbols. Android status/navigation insets; no iOS island or iOS chrome.

## Navigation and screen specifications

### 01 · Profile

Onboarding step 1/3. Back arrow, segmented progress line, headline “Made for your body.” Height with unit selector; birth year; biological sex selection with an explanation of its role in estimates; Standard / Strength training mode. Default screenshot values: 178 cm, 1994, Male, Strength. Continue validates inputs inline. Do not create an account screen. Large text and keyboard must not obscure the primary action; allow scrolling.

### 02 · Ritual

Step 2/3. “A moment for you.” Seven independently labeled day buttons, one selected day, large accessible time picker, “Every Sunday” and “Reminders stay on this device.” Default Sunday 08:00. Continue and Skip for now. Ask for notification permission in context; denied permission shows a settings link without blocking setup. Reminder scheduling details are an engineering task, not a visual promise.

### 03 · Scale discovery

Step 3/3. “Meet your scale.” Simple four-electrode scale outline, “Step on to wake it”, scanning indicator, discovered device row and “Use this scale”. A discovery scan does not imply a BLE pairing or active connection. Device binding saves the chosen broadcast identity locally. Permission denied, Bluetooth off, scanning, device found and no-device-found states need clear next actions. Never display raw MAC addresses as primary content.

### 04 · Live weigh-in

“Find your balance.” Status “Receiving”, hero 78.4 kg, ruler, “Hold still”, and progress labels Weight / Composition / Saved. Number width remains stable during packet changes. “Stay barefoot for body composition.” Cancel returns without saving. Save once only after a finalized valid reading. If impedance is unavailable, allow weight-only completion and explain missing estimates. Scanning timeout offers Try again. Saved state shows “Reading saved”, timestamp and View summary.

### 05 · Today

GRAV wordmark, profile/settings icon and small “On this device” pill. Week strip with selected date. Hero card: “Latest weigh-in”, 78.4 kg, “−0.4 kg vs 7-day average”, timestamp and small 14-day sparkline. Two-column tiles: Body fat 18.6%, Muscle mass 60.8 kg, Body water 57.2%, Visceral fat 7. Card “Your next ritual / Sunday, 08:00”. Coaching card “Keep the rhythm.” with “One reading is a moment. Your trend tells the story.” Primary Weigh now. Bottom navigation Today / Trends / History / Settings. Use a real chart and correctly labeled baseline; sample values are visual placeholders.

### 06 · Trends

Metric selector Weight / Body fat / Muscle; range 7D / 30D / 90D / All with 30D selected. Hero 78.4 kg, change −1.2 kg for selected period. Chart shows measured points and a separate 7-day EMA with legend and accessible text summary. Break lines over absent data; never fabricate interpolated measurements. Below: period start/end, average and reading count. A gentle explanatory card says “Daily changes happen. Look at the longer view.”

### 07 · Reading detail

Back, date/time and “Saved locally”. Hero 78.4 kg. Clear “Body composition estimates” heading. Rows: Body fat 18.6%, Fat mass 14.6 kg, Muscle mass 60.8 kg, Lean body mass 63.8 kg, Water 57.2%, Visceral fat 7, Bone mass 3.0 kg, BMI 24.7, BMR 1,745 kcal/day, Metabolic age 29. Labels in screenshots do not define the calculation model. Muscle mass must not be relabeled skeletal muscle without a matching formula. Brief explanation: “Scale estimates vary with hydration and measurement conditions.” Missing values show em dash with a reason. Menu includes export and delete; deletion requires a concrete confirmation. Health Connect write status is shown only when enabled and actually completed.

### 08 · Settings and widgets

Settings sections: Profile; Units; Appearance System/Light/Dark; Weekly ritual; Scale; Health Connect optional permissions; Export CSV/JSON; Local data management. No cloud sync/account or subscription entry. Export invokes Android share sheet. Show export success/failure. Two widget previews: 4×2 with weight, delta, composition indicators and next ritual; 4×4 with weight, sparkline, four composition tiles and Weigh now. Mark the last reading time, preserve font scaling, and adapt content to actual widget dimensions. Mini bars require labeled meaningful ranges; otherwise show values only.

## Shared states and implementation constraints

- Empty dashboard: “Your first reading starts here.” with Weigh now; no zero-valued fake metrics.
- No history: explain that trends appear after more readings. Never plot synthetic data in production.
- Weight-only reading: keep valid weight, show unavailable composition explicitly.
- Screen-reader labels include units and chart summaries. Selection and state cannot rely on color alone. Respect reduced motion and font scaling.
- Haptic tick on meaningful live change; confirmation on save. Avoid pulsing on every repeated BLE packet.
- Keep health coaching descriptive. Do not infer fat gain, dehydration or prescribe exercise/water intake from a single scale reading. Optional movement prompts must be clearly general suggestions.
- Health Connect is optional. Treat external app sync as permission- and platform-dependent; do not promise Samsung Health synchronization in UI copy.
- Separate composables: GravScaffold, HeroWeight, MetricTile, WeekStrip, TrendChart, StatusPill, PrimaryButton, EmptyState and WidgetPreview. Use theme tokens instead of copied per-screen colors.
- Preview all screens with sample state, dark mode and enlarged fonts. Include preview states for no readings, permissions denied, unavailable impedance, scanning timeout and saved reading.

## Antigravity starting prompt

“Build GRAV's Android UI from design/ANTIGRAVITY-HANDOFF.md and the two design boards. Begin with a shared Compose theme and typed mock UI state, then implement onboarding, Today, live weigh-in, Trends, reading detail, Settings and Glance widgets. Match the ivory/cobalt direction, oversized tabular numerals and roomy cards. Use the written handoff for exact behavior and accessible states. Keep Bluetooth parsing, persistence and Health Connect behind interfaces until integrated; do not simulate successful hardware capture in production. Deliver navigable screens and previews, with all buttons either wired to their defined action or visibly disabled.”

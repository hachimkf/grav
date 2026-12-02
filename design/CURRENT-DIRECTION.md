# Current GRAV design

Use `reference-blue-gradient.png` for the full-width blue-to-white hero, large light-weight number and translucent pill. Use `reference-pastel-dashboard.png` for soft cards, charcoal icons, generous corners and white floating navigation. These references are aesthetic inspiration; heart rate, sleep, calories and hormone measurements are not features provided by this scale and are not fabricated in GRAV.

The primary hero is weekly kilograms lost/gained, with a selected week range and a previous-week comparison. Below it are latest weight, an optional personal goal and a weekly summary. The first launch shows a purposeful empty state. Progress provides real daily-average measurements and weekly summaries. Historical manual readings can be added with the Android date picker.

Tokens in `GravUi.kt`: blue #247BE4, ink #20272B, muted #5F6D75, sky #D9EAF1, lilac #E9E0F2, mint #DFEACF, paper #F7F9FB. Cards use 28dp corners, 24dp outer page margins, 20dp inner card padding. System sans typography with light oversized hero numerals and tabular figures. Main screens are vertically scrollable, with a persistent bottom navigation and + action.

Current reference implementation is the actual Compose source and emulator screenshots, not the older generated boards. Continue from the working code rather than reimplementing the first ivory/cobalt concept.

## Update · Material 3 Expressive pass

Navigation is an icon-only floating pill (white light / navy dark) with a springy blue active circle and a separate round blue + button. Home widgets: Week dial (sky), Weekly change stopwatch dial (lilac), and large "At a glance" pill sliders (sky / lilac / sage accents). Tokens now live in `GravTheme.kt` (`LightGrav`, `DarkGrav`); light blue #2F7FE6, dark blue #5B9DF5, dark paper #0B121C.

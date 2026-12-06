<p align="center">
  <img src="docs/assets/feature-graphic.png" alt="Timelog" width="100%" />
</p>

# Timelog

Offline time and moment tracker for Android 10+. No accounts, no ads, and no internet permission.

[Download v1.0.0 APK](https://github.com/Aforapple3763/timelog/releases/latest) · [Website](https://aforapple3763.github.io/timelog/) · [Privacy Policy](https://aforapple3763.github.io/timelog/privacy.html) · [License (Apache 2.0)](LICENSE)

<p align="center">
  <img src="docs/assets/screenshots-showcase.png" alt="Timelog v1.0.0 screenshots" width="100%" />
</p>

## What it does

Timelog splits your day into two simple entry types:

- **Sessions (start → end):** Run a live timer while working, studying, or exercising and tap **Stop** when done, or log past sessions with quick presets (`-5m`, `-15m`, `-30m`, and `15m`–`2h` durations). Live timers store only the start timestamp, so there is no background service draining battery.
- **Moments (single timestamp):** One-tap check-ins like *"Reached home"*, *"Had coffee"*, or *"Took vitamins"* without running a timer.

Everything stays fast, tactile, and local:

- **Live status-bar timer:** While a Session is running, a silent accent-themed notification shows the live ticking duration with 1-tap **Stop**, **Delete**, and grouped **Stop all** actions (Android 10–15).
- **My Day & Insights:** Scrub across a 24-hour color-coded day bar, backfill unlogged gaps in one tap, check your 7-day pace and peak focus window, compare totals by tag, and track consistency on a 4-week heatmap.
- **Gesture-first logging:** Tap `+` to log immediately, or press and slide `+` left for a Session or right for a Moment. Swipe right on any entry to repeat or restart it; swipe left to delete with Undo.
- **Home Widget & Quick Settings Tile:** Start a Session, stop an active timer, or repeat your latest Moment directly from your home screen or quick settings shade.
- **Light, Dark & 6 handcrafted accents:** Choose System, Light, or Dark mode with Purple, Blue, Forest, Crimson, Amber, or Mono accents.
- **Saved Places (optional):** Local on-device geofence prompts (with optional auto-tag) when arriving at or leaving saved places.
- **Offline & portable:** No `INTERNET` permission. Everything stays in a local SQLite database with full **CSV export and import** anytime.

## Install

- **GitHub Releases:** Download `Timelog-v1.0.0-release.apk` from [Releases](https://github.com/Aforapple3763/timelog/releases/latest) (Android 10 / API 29+).
- **Obtainium:** Add `https://github.com/Aforapple3763/timelog` in [Obtainium](https://obtainium.imranr.dev/) for automatic updates from GitHub Releases.

## Build from source

Requires JDK 17 and Android SDK 35.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug
```

To build a signed release APK/AAB, copy `keystore.properties.example` to `keystore.properties` (gitignored), fill in your keystore path and credentials, and run:

```bash
./gradlew :app:assembleRelease :app:bundleRelease
```

## Privacy & License

Timelog requests zero network permissions and collects nothing. See [privacy.html](https://aforapple3763.github.io/timelog/privacy.html).

Licensed under the [Apache License 2.0](LICENSE).

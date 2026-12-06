<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/feature-graphic-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/feature-graphic.png" />
    <img src="docs/assets/feature-graphic.png" alt="Timelog — Offline Sessions & Moments for Android" width="100%" />
  </picture>
</p>

<h1 align="center">Timelog</h1>

<p align="center">
  Offline time and moment tracker for Android 10+. No accounts, no ads, and no <code>INTERNET</code> permission.
</p>

<p align="center">
  <strong><a href="https://github.com/Aforapple3763/timelog/releases/latest">Download v1.0.0 APK (5.8 MB)</a></strong>
  &nbsp;·&nbsp;
  <a href="https://aforapple3763.github.io/timelog/">Interactive Website</a>
  &nbsp;·&nbsp;
  <a href="https://aforapple3763.github.io/timelog/privacy.html">Privacy Policy</a>
  &nbsp;·&nbsp;
  <a href="LICENSE">Apache 2.0</a>
</p>

<p align="center">
  <code>Android 10–15</code> &nbsp;·&nbsp; <code>5.8 MB APK</code> &nbsp;·&nbsp; <code>0 Network Permissions</code> &nbsp;·&nbsp; <code>CSV Import &amp; Export</code>
</p>

<p align="center">
  <img src="docs/assets/screenshots-showcase.png" alt="Timelog v1.0.0 screenshots across Live Timer, New Log, My Day, Light Forest accent, Offline Settings, and Status Bar Notification & Home Widget" width="100%" />
</p>

## What it does

Timelog splits your day into two simple entry types:

- **Sessions (start → end):** Run a live timer while working, studying, or exercising and tap **Stop** when done, or log past sessions with quick presets (`-5m`, `-15m`, `-30m`, and `15m`–`2h` durations). Live timers store only the start timestamp, so there is no background service draining battery.
- **Moments (single timestamp):** One-tap check-ins like *"Reached home"*, *"Had coffee"*, or *"Took vitamins"* without running a timer.

<table>
  <tr>
    <td width="270" align="center" valign="top">
      <img src="docs/assets/demo-myday.webp" alt="Interactive 24-hour My Day scrubber on Android 15" width="240" />
      <br />
      <sub>Real Android 15 capture — scrubbing across My Day</sub>
    </td>
    <td valign="top">
      <h3>Designed to stay fast, tactile, and local</h3>
      <ul>
        <li><strong>Live status-bar timer:</strong> While a Session is running, a silent accent-themed notification shows the live duration with 1-tap <strong>Stop</strong>, <strong>Delete</strong>, and grouped <strong>Stop all</strong> actions (Android 10–15).</li>
        <li><strong>Interactive My Day &amp; Insights:</strong> Touch or drag across the 24-hour day bar to inspect entries, backfill unlogged gaps in one tap, check your 7-day pace &amp; peak focus window, compare tag totals, and view a 4-week consistency heatmap.</li>
        <li><strong>Gesture-first logging:</strong> Tap <code>+</code> to log immediately, or press and slide <code>+</code> left for a Session or right for a Moment. Swipe right on any entry to repeat or restart it; swipe left to delete with Undo.</li>
        <li><strong>Home Widget &amp; Quick Settings Tile:</strong> Start a Session, stop an active timer, or repeat your latest Moment from your home screen or quick settings shade.</li>
        <li><strong>Light, Dark &amp; 6 handcrafted accents:</strong> System, Light, or Dark mode with Purple, Blue, Forest, Crimson, Amber, and Mono accents.</li>
        <li><strong>Saved Places (optional):</strong> Local on-device geofence prompts (with optional auto-tag) when arriving at or leaving saved places.</li>
        <li><strong>Offline &amp; portable:</strong> Zero <code>INTERNET</code> permission. Everything stays in a local SQLite database with full <strong>CSV export and import</strong> anytime.</li>
      </ul>
    </td>
  </tr>
</table>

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

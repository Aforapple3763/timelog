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
  <strong><a href="https://github.com/Aforapple3763/timelog/releases/latest">Download v1.0.0 APK</a></strong>
  &nbsp;·&nbsp;
  <a href="https://aforapple3763.github.io/timelog/">Website</a>
  &nbsp;·&nbsp;
  <a href="https://aforapple3763.github.io/timelog/privacy.html">Privacy Policy</a>
  &nbsp;·&nbsp;
  <a href="LICENSE">Apache 2.0</a>
</p>

<p align="center">
  <code>Android 10+</code> &nbsp;·&nbsp; <code>5.8 MB APK</code> &nbsp;·&nbsp; <code>Zero Network Permissions</code> &nbsp;·&nbsp; <code>CSV Import &amp; Export</code>
</p>

---

## Screenshots

*Real Android screenshots (Blue accent). Click any image to view full resolution.*

<p align="center">
  <a href="docs/assets/screenshots/01-timeline-dark.png"><img src="docs/assets/screenshots/01-timeline-dark.png" alt="Live timer and dark timeline" width="30%" /></a>
  &nbsp;
  <a href="docs/assets/screenshots/02-new-log.png"><img src="docs/assets/screenshots/02-new-log.png" alt="New log sheet with tags and duration presets" width="30%" /></a>
  &nbsp;
  <a href="docs/assets/screenshots/03-my-day.png"><img src="docs/assets/screenshots/03-my-day.png" alt="Interactive 24-hour My Day scrubber" width="30%" /></a>
</p>

<p align="center">
  <a href="docs/assets/screenshots/04-notification.png"><img src="docs/assets/screenshots/04-notification.png" alt="Live status-bar timer notification" width="30%" /></a>
  &nbsp;
  <a href="docs/assets/screenshots/05-timeline-light.png"><img src="docs/assets/screenshots/05-timeline-light.png" alt="Light theme timeline" width="30%" /></a>
  &nbsp;
  <a href="docs/assets/screenshots/06-settings.png"><img src="docs/assets/screenshots/06-settings.png" alt="Settings with 6 accents, Places, and CSV" width="30%" /></a>
</p>

---

## Features

### Sessions & Moments
- **Sessions (start → end):** Start a live timer with a flowing wave card and 1-tap **Stop**, or log past sessions with quick start (`-5m`, `-15m`, `-30m`) and duration (`15m`–`2h`) presets. Live timers store only the start timestamp—no background service draining battery.
- **Moments (single timestamp):** Save instant check-ins like *"Reached home"*, *"Had coffee"*, or *"Took vitamins"* without running a timer.
- **Dedicated Edit Sheets:** Context-aware **Edit session** and **Edit moment** views with a quiet `⋮` menu to convert between types.

### Live Status-Bar Timer & Quick Access
- **Status-bar notification:** While a Session is running, a silent accent-themed notification displays the ticking duration with 1-tap **Stop**, **Delete**, and grouped **Stop all** actions.
- **Gestures:** Tap `+` to log immediately, or press and slide `+` left for a Session or right for a Moment. Swipe right on any entry to repeat or restart it; swipe left to delete with Undo.
- **Home Widget & Quick Settings Tile:** Start a Session, stop an active timer, or repeat your latest Moment without opening the app.
- **Saved Places (optional):** Local on-device geofence prompts (with optional auto-tag) when arriving at or leaving saved locations.

### My Day & Insights

<table>
  <tr>
    <td width="220" align="center" valign="top">
      <img src="docs/assets/demo-myday.webp" alt="Scrubbing across the 24-hour My Day bar" width="200" />
    </td>
    <td valign="top">
      <ul>
        <li><strong>24-hour interactive day bar:</strong> Touch or drag across your day to inspect any Session or Moment and jump straight to editing.</li>
        <li><strong>1-tap gap backfill:</strong> Unlogged gaps appear in Day flow so you can fill missing time in one tap.</li>
        <li><strong>Week &amp; Month trends:</strong> 7-day pace chart, 3-hour peak focus window, tag totals, activity averages, usual Moment times, and a 4-week consistency heatmap.</li>
      </ul>
    </td>
  </tr>
</table>

### Themes & Portable Data
- **Light, Dark & 6 handcrafted accents:** System, Light, or Dark mode with **Blue**, **Purple**, **Forest**, **Crimson**, **Amber**, and **Mono** accents.
- **100% offline & portable:** Stored locally in Room (SQLite) with full **RFC-4180 CSV export and import** anytime.

---

## Install

- **GitHub Releases:** Download `Timelog-v1.0.0-release.apk` from [Releases](https://github.com/Aforapple3763/timelog/releases/latest) (Android 10 / API 29 and newer).
- **Obtainium:** Add `https://github.com/Aforapple3763/timelog` in [Obtainium](https://obtainium.imranr.dev/) for automatic updates from GitHub Releases.

---

## Permissions

Timelog does **not** declare `INTERNET` or `ACCESS_NETWORK_STATE`. All optional permissions stay strictly on-device:

| Permission | Required? | Why it's used |
| :--- | :--- | :--- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | **Never requested** | Timelog is 100% offline and cannot send data anywhere. |
| `POST_NOTIFICATIONS` | Optional (Android 13+) | Live status-bar timer notifications and Saved Places prompts. |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Optional | Only requested if you configure Saved Places geofences in Settings. |
| `ACCESS_BACKGROUND_LOCATION` | Optional | Lets Saved Places trigger arrival/departure prompts when the app is closed. |
| `RECEIVE_BOOT_COMPLETED` | Automatic | Restores active timer notifications and geofences after a reboot. |

---

## Build from source

Requires **JDK 17** and **Android SDK 35** (`minSdk 29` / Android 10+).

```bash
# Run unit tests & lint
./gradlew :app:testDebugUnitTest :app:lintDebug

# Build debug APK
./gradlew :app:assembleDebug
```

To build a signed release APK/AAB, copy `keystore.properties.example` to `keystore.properties` (gitignored), fill in your keystore path and credentials, and run:

```bash
./gradlew :app:assembleRelease :app:bundleRelease
```

---

## Privacy & License

Timelog collects nothing and has zero network access. Read the full [Privacy Policy](https://aforapple3763.github.io/timelog/privacy.html).

Licensed under the [Apache License 2.0](LICENSE).

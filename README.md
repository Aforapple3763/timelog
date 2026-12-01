<p align="center">
  <img src="docs/assets/feature-graphic.png" alt="TimeLog — Sessions & Moments, 100% Offline" width="100%" />
</p>

<h1 align="center">TimeLog</h1>

<p align="center">
  <strong>Minimal, 100% offline Android time &amp; moment logger.</strong><br/>
  Track timed <strong>Sessions (A → B)</strong> and 1-tap <strong>Moments</strong> — zero accounts, zero ads, zero <code>INTERNET</code> permission.
</p>

<p align="center">
  <a href="https://github.com/Aforapple3763/timelog/releases/latest"><strong>Download Latest APK</strong></a> ·
  <a href="https://aforapple3763.github.io/timelog/">Website</a> ·
  <a href="https://aforapple3763.github.io/timelog/privacy.html">Privacy Policy</a>
</p>

---

<p align="center">
  <img src="docs/assets/screenshots-showcase.png" alt="TimeLog Screenshots Showcase" width="100%" />
</p>

## Why TimeLog?

Most time trackers are built like corporate timesheets (mandatory logins, client workspaces, monthly subscriptions) and only handle timers. Meanwhile, "when did I last do X?" trackers can't run a real stopwatch.

**TimeLog bridges both in one 2-tap timeline — strictly on your device:**

- **Sessions (A → B):** Start a live timer for *Deep work*, *Study session*, or *Morning run* and tap **Stop** from the app or Home Screen Widget — or log past durations anytime. Uses timestamp math (`endTime = null`) for **zero background battery drain**.
- **Moments (Single Point):** Stamp standalone everyday instants like *"Reached home"*, *"Started commute"*, *"Had coffee"*, or *"Took medication"* in one tap.
- **Practical Summary:** No vanity charts — immediately see **where your time went** by tag (+ delta vs. previous period), **how long activities usually take** (`avg / min / max`), and **when you last did it** (recency + usual time of day + 4-week calendar).
- **Home Screen Widget & Quick Settings Tile:** Light & Dark Material You widget with 1-tap Stop / `+ Session` / `+ Moment` / repeat check-in, plus an Android Quick Settings tile.
- **Optional Saved Places (On-Device Geofences):** Quiet arrival/departure quick-log prompt when reaching saved places — processed strictly on-device.
- **Search, Filters & Clean CSV Export:** Filter by keyword, tags, date range, Sessions, or Moments; export formula-safe CSV anytime via Android's Storage Access Framework.
- **Verifiably Offline:** Zero `INTERNET` permission, zero analytics, zero ads, and cloud backup/extraction disabled for your private database.

## Install

### Option 1 — GitHub Releases (Direct APK / Obtainium)
1. Grab the latest signed `TimeLog-v*-release.apk` from [**GitHub Releases**](https://github.com/Aforapple3763/timelog/releases/latest) *(Android 10 / API 29+)*.
2. **Auto-updates with [Obtainium](https://obtainium.imranr.dev/):** Paste `https://github.com/Aforapple3763/timelog` into Obtainium to receive automatic update alerts for new releases.

### Option 2 — Samsung Galaxy Store
Search **TimeLog** on Samsung Galaxy Store *(free, no Google Play account required)*.

## Tech Stack

- **Language & UI:** Kotlin 2.2 · Jetpack Compose · Material 3 Expressive (`MaterialExpressiveTheme`, dynamic Material You colors, `Google Sans Flex` & `Google Sans Code`)
- **Storage & DI:** Room SQLite (with migrations) · DataStore Preferences · Hilt
- **Security:** OWASP MASVS v2 audited · non-exported IPC action receivers · CSV formula-injection neutralization · R8 minification & resource shrinking (~5.6 MB release APK) · 16 KB page-size aligned
- **Compatibility:** Android 10 (API 29) → Android 15 (API 35)

## Build From Source

Requires JDK 17 and Android SDK (API 35).

```bash
# Run unit tests + Android Lint
./gradlew :app:testDebugUnitTest :app:lintDebug

# Build debug APK
./gradlew :app:assembleDebug

# Build signed release APK & AAB (requires untracked keystore.properties — see keystore.properties.example)
./gradlew :app:assembleRelease :app:bundleRelease
```

## Privacy

TimeLog has **no internet permission** and collects **zero user data**. Read the full [Privacy Policy](https://aforapple3763.github.io/timelog/privacy.html).

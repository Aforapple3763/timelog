<p align="center">
  <img src="docs/assets/feature-graphic.png" alt="TimeLog" width="100%" />
</p>

# TimeLog

Offline time and moment tracker for Android 10+. No accounts, no ads, and no internet permission.

[Download APK](https://github.com/Aforapple3763/timelog/releases/latest) · [Website](https://aforapple3763.github.io/timelog/) · [Privacy Policy](https://aforapple3763.github.io/timelog/privacy.html)

<p align="center">
  <img src="docs/assets/screenshots-showcase.png" alt="TimeLog screenshots" width="100%" />
</p>

## What it does

TimeLog splits entries into two types:

- **Sessions (start to end):** Run a live timer while working, studying, or exercising and tap Stop when you finish, or enter past start/end times manually. Timers just store the start timestamp, so there is no background service draining battery.
- **Moments (single timestamp):** Quick standalone notes like "Reached home", "Started commute", "Took meds", or "Had coffee" without starting a timer.

Everything else stays simple:

- **Summary:** Total time over 7 days, 30 days, or all time, broken down by tag, average duration per activity, and when you last logged each Moment.
- **Widget & Quick Settings Tile:** Start a Session, stop a running one, or repeat your last Moment from your home screen or quick settings shade.
- **Search, tags & CSV export:** Filter by text, tags, type, or date, and export your logs to CSV anytime.
- **Saved Places (optional):** Local on-device geofence reminders to log when you arrive at or leave a place.
- **Offline:** The app does not ask for `INTERNET` permission. All data stays in a local SQLite database on your phone.

## Install

- **GitHub Releases:** Download `TimeLog-v*-release.apk` from [Releases](https://github.com/Aforapple3763/timelog/releases/latest). Works with [Obtainium](https://obtainium.imranr.dev/) for automatic updates (`https://github.com/Aforapple3763/timelog`).
- **Samsung Galaxy Store:** Search for **TimeLog**.

## Build from source

Needs JDK 17 and Android SDK 35.

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebug
```

To build a signed release APK/AAB, copy `keystore.properties.example` to `keystore.properties` (gitignored), fill in your keystore paths/passwords, and run:

```bash
./gradlew :app:assembleRelease :app:bundleRelease
```

## Privacy

TimeLog has no internet permission and collects nothing. See [privacy.html](https://aforapple3763.github.io/timelog/privacy.html).

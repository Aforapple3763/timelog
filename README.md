# TimeLog

A small native Android app (Kotlin and Jetpack Compose) for logging time. There are two kinds of log:

- **Moments**: a span from **point A** (start) to **point B** (end). Start one now and tap **Stop** later, or enter both times afterwards.
- **Things**: a **single point** in time, such as "Reached home" or "Started the journey". Each Thing is its own entry and is never linked to another.

## The one screen

| Area | What it does |
|---|---|
| Search bar | Searches titles, descriptions and tag names |
| Filter icon | Filters by type (All, Moments, Things), tags, and date (Today, Last 7 days, Last 30 days, or a custom range). A dot on the icon means a filter is on. |
| Avatar | Opens Settings. The avatar is generated on first launch. |
| List | All logs, newest first, grouped by day. Tap to edit; swipe left to delete (with Undo). |
| **+** | Opens the log popup with **Moments \| Things** tabs: Title, time (calendar and clock), Description, Tags |

Settings has the avatar (with regenerate), tag management (name and colour), theme (System, Light, Dark), 24-hour time, and CSV export.

All data stays on the device: logs and tags in Room/SQLite, preferences in DataStore. There's no account and no network access.

## Tech

Kotlin 2.0, Jetpack Compose, Material 3 (dynamic colour on Android 12 and later), MVVM, Hilt, Room, DataStore, coroutines and Flow.
Min SDK 26, target SDK 35.

```
app/src/main/java/com/timelog/
├── data/        Room entities and DAOs, LogRepository, SettingsRepository, DocumentWriter
├── domain/      LogItem/LogDraft, LogFilter, day grouping and formatting, CsvExporter, Identicon
├── di/          Hilt modules
└── ui/
    ├── main/        MainScreen, LogCard, MainViewModel
    ├── logdialog/   LogDialog (Moments | Things)
    ├── filter/      FilterDialog
    ├── settings/    SettingsDialog
    ├── components/  IdenticonAvatar, DateTimeField, chips
    └── theme/
```

## Build

Requires JDK 17 and the Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest   # 20 JVM unit tests (domain and ViewModel)
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Building on Linux ARM64

Google only publishes `aapt2` for x86-64. On an ARM64 Linux host, get a native ARM64 `aapt2` (for example from `lzhiyong/android-sdk-tools`) and add it to `~/.gradle/gradle.properties`, not to the project:

```properties
android.aapt2FromMavenOverride=/path/to/arm64/aapt2
```

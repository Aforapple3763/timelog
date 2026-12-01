# TimeLog

A minimalist native Android app (Kotlin, Jetpack Compose, **Google Sans Code** monospace, 100% SVG/VectorDrawables) for logging time offline:

- **Moments**: spans from **point A** (start) to **point B** (end). Start one now and tap **Stop** later, or fill in both times afterwards.
- **Things**: **single independent points** in time (like *"Reached home"* or *"Started the journey"*), never linked to another entry.

## Features

| Area | What it does |
|---|---|
| Unified top bar | 48 dp search pill, circular filter button (with active badge), and auto-generated identicon avatar opening Settings |
| Today at a glance | Hero summary card with live Moment time, count, streak, and 7-day mini sparkbars; taps into Insights |
| Insights & Heatmap | 12-week interactive GitHub-style activity heatmap (tap any day to inspect or filter), 7D/30D/All stats, tag breakdown bars, 24h daily rhythm chart, and top recurring Things |
| History list | All logs newest-first grouped by day with per-day totals; tap to edit, swipe left to delete with Undo |
| Log popup (`+`) | **Moments \| Things** tabs, recent-title chips, date/time pickers, description, and inline tag creation |
| Home Screen Widget | Resizable Material You widget with today's summary, 1-tap Stop for running Moments, `+ Moment`, `+ Thing`, and 1-tap Quick Thing logging |
| Quick Settings Tile | Toggle a running Moment straight from Android's Quick Settings shade |
| Places & Geofences | On-device geofences for saved places with quiet 1-tap *"Log now"* arrival/departure notifications |
| Settings | Avatar regeneration, tag manager, saved places, Light/Dark/System theme, 12h/24h time, CSV export |

All data stays strictly on the device: Room/SQLite (v2 with `MIGRATION_1_2`) for logs, tags, and saved places; DataStore for preferences. Zero PNGs — all icons and illustrations are Android VectorDrawables.

## Tech

Kotlin 2.0, Jetpack Compose, Material 3 (dynamic colour on Android 12+), bundled **Google Sans Code** variable font (OFL), MVVM, Hilt, Room, DataStore, Google Play Services Location (Geofencing), coroutines & Flow. Min SDK 26, target SDK 35.

```
app/src/main/java/com/timelog/
├── data/        Room DB v2 & DAOs, LogRepository, PlaceRepository, SettingsRepository, DocumentWriter
├── domain/      LogItem/LogDraft/SavedPlace, LogFilter, InsightsCalculator, Formatters, CsvExporter, Identicon
├── system/      TimeLogWidgetProvider, TimeLogTileService, GeofenceManager/Receivers, NotificationHelper
├── di/          Hilt modules
└── ui/
    ├── main/        MainScreen (+ TodayGlanceCard), LogCard, MainViewModel
    ├── insights/    InsightsDialog (12-week heatmap, tag bars, 24h rhythm, top Things)
    ├── logdialog/   LogDialog (Moments | Things)
    ├── filter/      FilterDialog
    ├── settings/    SettingsDialog (+ Places & Geofences manager)
    ├── components/  IdenticonAvatar, DateTimeField, chips
    └── theme/       TimeLogTheme + Google Sans Code Typography
```

## Build

Requires JDK 17 and Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest   # 24 JVM unit tests (domain, insights & ViewModel)
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Building on Linux ARM64

Google only publishes `aapt2` for x86-64. On an ARM64 Linux host, point `~/.gradle/gradle.properties` to a native ARM64 `aapt2` (e.g. from `lzhiyong/android-sdk-tools`):

```properties
android.aapt2FromMavenOverride=/path/to/arm64/aapt2
```

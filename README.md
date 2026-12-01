# TimeLog

A minimalist native Android app built on **Material 3 Expressive (`material3 1.5.0-alpha18`)**, Kotlin, Jetpack Compose, **Google Sans Flex** + **Google Sans Code**, and 100% SVG/VectorDrawables for logging time offline:

- **Sessions**: spans from **point A** (start) to **point B** (end). Start one now and tap **Stop** later, or fill in both times afterwards.
- **Moments**: **single independent points** in time (like *"Reached home"* or *"Started the journey"*), never linked to another entry.

## Features

| Area | What it does |
|---|---|
| Unified top bar | 48 dp search pill, circular filter button (with active badge), and auto-generated identicon avatar opening Settings |
| Summary strip | Compact 1-line summary (`Today · 5m · 4 logs   Summary ›`) opening the practical Summary sheet |
| Practical Summary | Answers real questions: *Where your time went* (+ period comparison & tag bars), *How long activities take* (avg/min/max per Session), *When you last did it* (recency & usual time per Moment), and a compact 4-week calendar |
| History list | Material 3 Expressive segmented day groups (`24dp` outer / `6dp` inner corners), distinct `MaterialShapes` (`Cookie9Sided` stopwatch for Sessions, `Clover4Leaf` milestone bookmark for Moments), wavy live indicator on running Sessions; tap to edit, swipe left to delete with Undo |
| Log menu (`+`) | Material 3 Expressive `FloatingActionButtonMenu` (`+` → `×`) expanding to **Log Session** and **Log Moment**, opening a `ModalBottomSheet` with Connected `ToggleButton`s |
| Home Screen Widget | Resizable Material You widget with today's summary, 1-tap Stop for running Sessions, `+ Session`, `+ Moment`, and 1-tap Quick Moment logging |
| Quick Settings Tile | Toggle a running Session straight from Android's Quick Settings shade |
| Places & Geofences | On-device geofences for saved places with quiet 1-tap *"Log now"* arrival/departure notifications |
| Settings | Avatar regeneration, tag manager, saved places, Light/Dark/System theme, 12h/24h time, CSV export |

All data stays strictly on the device: Room/SQLite (v2 with `MIGRATION_1_2`) for logs, tags, and saved places; DataStore for preferences. Zero PNGs — all icons and illustrations are Android VectorDrawables.

## Tech

Kotlin 2.2, Jetpack Compose (`compose-bom 2025.10.01`), **Material 3 Expressive (`1.5.0-alpha18`)** with `MaterialExpressiveTheme`, `MotionScheme.expressive()`, `MaterialShapes`, `FloatingActionButtonMenu`, `ButtonGroup`/`ToggleButton`, `LinearWavyProgressIndicator`, and `ModalBottomSheet`, bundled **Google Sans Flex** + **Google Sans Code** variable fonts (OFL), MVVM, Hilt, Room 2.8, DataStore, Play Services Location, coroutines & Flow. Min SDK 29 (Android 10+), target SDK 35 (Android 15).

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

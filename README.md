# Strvaa

**Privacy-first, offline-capable Android running & walking tracker built with Jetpack Compose.**

Strvaa tracks outdoor GPS routes and indoor walks/runs, turns every activity into customizable vector route art, animated 9:16 replay videos, photo overlays, and monthly/yearly collages — with zero accounts, zero cloud lock-in, and all data stored locally on-device.

---

## Features

### Live Tracking & Coaching
- **Outdoor GPS & Indoor Pedometer Modes**: Switch between outdoor GPS tracking (with Fused Location + platform fallback and Kalman/jitter filtering) and indoor step-based tracking with calibrated walk/run stride lengths.
- **Background Auto-Detect**: Hands-free automatic workout detection using Google Play Services Activity Transition API, with automatic start, idle auto-stop, and boot restoration.
- **Battery-Saver GPS Modes**: Switch live between **High Accuracy** (1.5s), **Balanced** (3s), and **Long Hike** (8s) polling profiles.
- **Goal & Interval Workouts**: Configure Distance Goals, Target Pace bands (±20s), or custom Walk/Run Intervals with presets, a live progress banner, and offline Text-to-Speech voice coaching cues.
- **Live Canvas Telemetry**: Real-time distance, duration, pace, speed, steps/cadence, compass heading, ghost route pacing, waypoint pin dropping, pocket-lock protection, and optional OpenStreetMap street tile underlay.
- **Quick Entry Points**: Home screen **Glance Widget** (today's steps + latest route preview + one-tap Start), **Quick Settings Tile**, and launcher **App Shortcuts** (`Start Run`, `Start Walk`, `Indoor Walk`).

### Route Art, Replay & Sharing
- **8 Styled Path Themes**: *Trail*, *Pace*, *Blueprint*, *Poster*, *Neon*, *Minimal*, *Sunset*, and *Topo* — customizable stroke width, glow, grid, and kilometer/mile markers.
- **9:16 Animated Replay Video (MP4)**: Offline `MediaCodec` + `MediaMuxer` H.264 encoder that renders a progressive animated path replay with a glowing live cursor and ticking telemetry footer, ready to save to Gallery (`Movies/Strvaa`) or share.
- **Posters, Transparent Stickers & Photo Overlays**: Export portrait/square posters, transparent PNG route stickers (pure path or with stats), or composite your styled route over any gallery photo.
- **Monthly & Year-in-Routes Collage Poster**: Combine routes from *This Month*, *Last 30 Days*, *This Year*, or *All Time* into a 9:16 **Grid** or **Layered** artwork poster.
- **Route Trimming & Privacy Zones**: Trim accidental start/end tails with a live dual-handle range slider, and enable automatic start/end Privacy Zone masking (around a saved Home pin or first/last *N* meters) on exported posters, videos, and GPX files.
- **GPX Import & Export**: Standard `.gpx` route export and import via Android Storage Access Framework.

### Steps, Stats & Data Ownership
- **All-Day Step Counter & 7/30-Day History**: Hardware `TYPE_STEP_COUNTER` tracking with 90-day local retention, 7D/30D bar chart, daily goal line, goal streak tracking, and average/best summaries.
- **Stats, Streaks & Personal Heatmap**: Weekly distance & session goals, 5-week activity streak calendar, automatic personal records (longest run, fastest pace, best 1 km / 5 km, most steps), and an interactive zoomable Personal Heatmap.
- **Health Connect Sync (Android 8.0+)**: On-device bidirectional sync — auto-exports saved workouts (`ExerciseSessionRecord`, `DistanceRecord`, `StepsRecord`) and merges 14-day step history with Google Fit, Samsung Health, and wearables.
- **One-Tap Offline Backup & Restore**: Export and restore every route, pin, note, setting, goal, and step history day in a single local JSON file via Storage Access Framework.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin `2.5.0` |
| UI | Jetpack Compose (BOM `2026.09.00`), Material 3, custom `Canvas` rendering |
| Widget | Jetpack Glance `1.2.0` |
| Location & Activity | Play Services Location `21.4.0` (Fused Location + Activity Recognition) |
| Health Integration | AndroidX Health Connect `1.1.0` (guarded for API 26+, `minSdk 24`) |
| Media Encoding | Android `MediaCodec` + `MediaMuxer` (offline H.264 MP4) |
| Async & Storage | Kotlin Coroutines `1.11.0`, `StateFlow`, local JSON + SharedPreferences + SAF |
| Build | Android Gradle Plugin `9.5.3`, Gradle `9.6.0`, `compileSdk 37`, `targetSdk 37`, `minSdk 24` |

---

## Project Structure

```text
app/src/main/java/com/example/strvaa/
├── MainActivity.kt                  # Edge-to-edge host + shortcut/widget/tile deep-launch routing
├── StrvaaApplication.kt             # App-wide singletons (repo, tracking, steps, auto-detect, Health Connect)
├── model/
│   └── RunModels.kt                 # Sessions, track points, styles, workout plans, privacy zone, settings
├── domain/
│   ├── GeoMath.kt                   # Distance/bearing/projection, trimming, privacy masking, splits, PRs, streaks
│   ├── WorkoutCoachLogic.kt         # Pure goal, target-pace, and interval workout evaluator
│   ├── GpxCodec.kt                  # GPX 1.1 encoder & parser
│   ├── Formatters.kt                # Distance, pace, speed, duration, and date formatting
│   └── DemoRouteGenerator.kt        # Sample route generator for offline previews & demo runs
├── data/
│   ├── RunRepository.kt             # Persistent local storage for sessions, settings, goals, and preferences
│   ├── BackupManager.kt             # Full JSON backup & restore bundle serializer
│   └── OsmTileStore.kt              # Lightweight cached OpenStreetMap tile loader
├── tracking/
│   ├── LocationTrackingService.kt   # Foreground GPS tracking service with live power-mode switching
│   ├── TrackingSessionManager.kt    # Active session state machine, coaching cues, auto-pause, demo mode
│   ├── DailyStepTracker.kt          # Hardware step counter + 90-day history & streak math
│   ├── AutoDetectManager.kt         # Background activity transition detection + boot receiver
│   ├── HealthConnectManager.kt      # On-device Health Connect read/write integration (API 26+)
│   ├── StrvaaQuickTileService.kt    # Android Quick Settings Tile
│   ├── StepAndCompassTracker.kt     # Live session cadence & compass heading sensors
│   └── VoiceCoach.kt                # Offline Android TextToSpeech cue engine
├── widget/
│   ├── StrvaaWidget.kt              # Glance home screen widget
│   └── WidgetBitmapUtils.kt         # Off-screen route preview renderer for widget
└── ui/
    ├── StrvaaApp.kt                 # Top-level navigation, permission flows, SAF pickers & dialogs
    ├── StrvaaViewModel.kt           # Unidirectional UI state & repository/service actions
    ├── theme/Theme.kt               # Light & dark Material 3 color schemes
    ├── screens/                     # TrackScreen, HistoryScreen, RunDetailScreen, StatsScreen (+ Heatmap)
    └── components/                  # PathDesignCanvas, PathPosterExporter, RouteReplayVideoExporter, Charts, Dialogs
```

---

## Building & Running

### Prerequisites
- Android Studio with **JDK 17+** (project compiles with Java 11 bytecode target)
- Android SDK **API 37** installed

### Build Debug APK
```bash
./gradlew :app:assembleDebug
```

### Run Unit Tests
```bash
./gradlew :app:testDebugUnitTest
```

### Run Android Lint
```bash
./gradlew :app:lintDebug
```

---

## Permissions

Strvaa requests permissions incrementally only when needed for the feature you use:
- `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` — outdoor GPS route recording
- `ACCESS_BACKGROUND_LOCATION` *(optional)* — hands-free automatic workout detection
- `ACTIVITY_RECOGNITION` *(optional, Android 10+)* — all-day hardware step counter, indoor mode, and auto-detect
- `POST_NOTIFICATIONS` *(optional, Android 13+)* — ongoing tracking status and auto-saved workout alerts
- `HEALTH_*` *(optional, Android 8.0+)* — on-device Health Connect sync for exercises, distance, and steps
- `INTERNET` *(optional)* — loading optional OpenStreetMap background tiles when enabled; all core tracking, posters, videos, backup, and coaching work 100% offline.

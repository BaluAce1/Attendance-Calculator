# AttBot

A simple, offline-first Android attendance tracker with a hand-drawn notebook design.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://github.com/BaluAce1/Attendance-Calculator/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-0E9F9A)](#privacy)
[![Release](https://img.shields.io/github/v/release/BaluAce1/Attendance-Calculator?label=Download&color=F5C84B)](https://github.com/BaluAce1/Attendance-Calculator/releases/latest)

---

## Download

Download the latest APK from the [**Releases page**](https://github.com/BaluAce1/Attendance-Calculator/releases/latest) (`AttBot-v0.1.0.apk`).

1. Download the `.apk` file on your Android phone (Android 8.0 / API 26 or newer).
2. Open it and allow **Install unknown apps** if prompted.
3. Launch **AttBot** and complete the quick semester setup.

> Note: `v0.1.0` is currently distributed as a debug-signed APK for direct installation and testing.

---

## Features

- **Clear attendance gauge** — tracks overall attendance with exact safe-missable and classes-needed calculations.
- **Day-wise or period-wise tracking** — supports fixed periods per day, weekly timetables, and partial attendance.
- **Opening totals & "Already included"** — enter classes conducted before installing AttBot and mark overlapping days so they aren't double-counted.
- **Calendar & holiday management** — edit past days, mark no-class/holiday overrides, and toggle bundled Indian national & state/UT holidays or add custom ones.
- **4-week Plan mode** — tap days to simulate attending or hold to simulate missing without touching your real attendance data.
- **Home-screen widget** — hand-drawn notebook gauge with one-tap Present/Absent marking and a pencil shortcut to edit today. It updates itself when you mark attendance in the app and rolls over at midnight without opening AttBot.
- **Opt-in reminders** — independent morning and evening notifications with quick actions (never auto-marks you absent).
- **Multiple semesters** — switch between active and archived semesters while keeping full per-day history, and edit semester metadata or opening base totals.
- **Local backup & restore** — export and restore a full versioned JSON snapshot using Android's system file picker.
- **Light & warm dark mode** — choose System, Light (cream paper), or Dark (warm charcoal notebook).

---

## Performance notes

- **Lightweight startup** — `AttBotApplication.onCreate()` does no database or JSON work. Bundled holidays are merged once (versioned seed marker), so later launches only cost a preferences read; the previous per-launch asset parse and summary rewrite are gone.
- **No work on same-day resumes** — Home, Calendar and Plan only rebuild "today"s state and the cached summary when the date actually changes (or on the first resume of a process). Data edits arrive through observed Room/DataStore flows instead.
- **Cheap widget refreshes** — placed widgets refresh after in-app data changes and at midnight via WorkManager (no exact alarms), and Glance redraws are skipped when the computed state is unchanged.
- **Off-main-thread storage** — all Room/DataStore reads and writes are suspending; release builds use R8 minification and resource shrinking.

---

## Privacy

AttBot is **100% offline**:
- No `INTERNET` permission
- No accounts, cloud sync, ads, or analytics
- All attendance records stay on your device (with optional local JSON backups)

---

## Build from Source

**Requirements:** Android Studio (with JBR 25 / JDK 17+), Android SDK API 37 (`minSdk 26`).

```powershell
# Run unit tests
.\gradlew.bat :domain:test :app:testDebugUnitTest

# Build debug APK
.\gradlew.bat :app:assembleDebug

# Build R8-minified release APK (unsigned)
.\gradlew.bat :app:assembleRelease
```

---

## Repository Layout

```text
Attendance-Calculator/
├── app/            Android app (Jetpack Compose, Hilt, Room, DataStore, Glance, WorkManager)
├── domain/         Pure Kotlin business logic & attendance calculator (no Android deps)
├── docs/           Design/architecture notes (TRADEOFFS.md)
├── legacy/         Original console Java prototype (Main.java)
└── gradle/         Gradle wrapper & version catalog
```

---

## Notes & Credits

- Architecture & design decisions: [docs/TRADEOFFS.md](docs/TRADEOFFS.md)
- Original first console version: [legacy/Main.java](legacy/Main.java)
- Fonts: **Kalam** and **Nunito** under the SIL Open Font License 1.1 (`app/src/main/assets/licenses/`).

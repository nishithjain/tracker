# Daily Mobility Tracker

Native Android application for offline daily mobility workout tracking.

The Android project lives in [`DailyMobilityTracker/`](DailyMobilityTracker/).

## Quick start (Windows)

```powershell
cd DailyMobilityTracker
.\gradlew.bat clean
.\gradlew.bat test
.\gradlew.bat assembleDebug
```

Debug APK:

```text
DailyMobilityTracker/app/build/outputs/apk/debug/app-debug.apk
```

See [`DailyMobilityTracker/README.md`](DailyMobilityTracker/README.md) for full documentation: architecture, workouts.json, Room design, CSV export, privacy, and troubleshooting.

## Note on legacy Python files

The repository root may still contain leftover Flask/Python files from an earlier prototype (`app/`, `tests/`, `run.py`, `requirements.txt`, `config/`). They are **not** part of the Android application. Use the native Android project under `DailyMobilityTracker/` only.

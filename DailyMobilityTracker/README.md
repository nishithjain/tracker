# Daily Mobility Tracker

Native Android app for tracking a daily mobility, activation, and cool-down routine. All data stays on the device.

## Features

- First-launch profile setup with personalized greeting
- Factory workout template in `assets/workouts.json`; editable active config in Room
- In-app Workout & Exercise Editor (Manage Workout): sections, exercises, reorder, import/export JSON, restore defaults
- Daily exercise tracking with sections, targets, instructions, and notes
- Mark all complete and reset day (with optional notes clear)
- History with 7-day, 30-day, current-month, and all filters
- Statistics: streaks, completion rates, most skipped exercise
- CSV/ZIP progress export and separate `workouts.json` configuration export
- Fully offline — no internet permission, no accounts, no cloud sync

## Technology stack

- Kotlin
- Jetpack Compose + Material 3
- Room (SQLite)
- Coroutines + Flow / StateFlow
- ViewModel
- Navigation Compose
- Kotlin Serialization (JSON assets)
- Storage Access Framework + FileProvider
- Gradle Kotlin DSL

## Architecture

```text
UI (Compose screens, ViewModels, UI state)
  → Domain (use cases, validation, progress/streak helpers)
    → Data (Room, repositories, JSON config, CSV export)
```

Compose screens never talk to Room. ViewModels never talk to DAOs.

## Folder structure

```text
DailyMobilityTracker/
  app/src/main/
    assets/workouts.json
    java/com/example/dailymobilitytracker/
      core/            # DI container, Result, date helpers
      data/            # Room, config, CSV, repositories
      domain/          # Use cases and domain helpers
      ui/              # Compose screens, navigation, theme
    res/               # Themes, icons, FileProvider paths
  app/src/test/        # Unit and Room (Robolectric) tests
```

## Requirements

- JDK 17 or newer (JDK 21 works)
- Android Studio Hedgehog or newer recommended
- Android SDK with API 35 platform (minSdk 26)

## Open the project

1. Open Android Studio
2. Choose **Open** and select the `DailyMobilityTracker` folder
3. Let Gradle sync finish
4. If prompted, use the included Gradle wrapper

Command-line sync / build from `DailyMobilityTracker`:

```powershell
.\gradlew.bat --refresh-dependencies
```

## Run on emulator

1. Create or start an Android Virtual Device (API 26+)
2. Click Run in Android Studio, or:

```powershell
.\gradlew.bat installDebug
```

## Run on a physical phone

1. Enable **Developer options** and **USB debugging**
2. Connect the phone with USB and accept the debugging prompt
3. Select the device in Android Studio and run, or use `installDebug`

### USB debugging (Windows)

1. Settings → About phone → tap Build number seven times
2. Settings → Developer options → enable USB debugging
3. Confirm the RSA fingerprint dialog on the phone when prompted

## Build debug APK

### Quick build script (Windows)

From `DailyMobilityTracker`:

```powershell
.\build-apk.bat              # debug APK
.\build-apk.bat clean
.\build-apk.bat test
.\build-release-apk.bat      # release APK
.\build-release-apk.bat clean
```

Or PowerShell:

```powershell
.\build-apk.ps1
.\build-apk.ps1 -Clean
.\build-apk.ps1 -Test
.\build-release-apk.ps1
.\build-release-apk.ps1 -Clean
```

From the repo root:

```powershell
.\build-apk.bat
.\build-release-apk.bat
```

### Debug vs release APK

| | Debug | Release |
|---|---|---|
| Script | `build-apk.bat` | `build-release-apk.bat` |
| Output | `app/build/outputs/apk/debug/app-debug.apk` | `app/build/outputs/apk/release/app-release.apk` |
| Debuggable | Yes | No |
| Typical use | Emulator / day-to-day install | Sharing / sideloading |

Signing: if `keystore.properties` exists it is used for release; otherwise release is signed with the debug keystore so the APK stays installable. See `keystore.properties.example`.

### Manual Gradle commands

From `DailyMobilityTracker`:

```powershell
.\gradlew.bat clean
.\gradlew.bat test
.\gradlew.bat assembleDebug
```

### APK output path

```text
DailyMobilityTracker/app/build/outputs/apk/debug/app-debug.apk
```

### Install APK

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Or copy the APK to the phone and open it (allow install from this source if needed).

## Edit workouts.json

The packaged file:

```text
app/src/main/assets/workouts.json
```

is a **factory default template**. After initialization, the editable active configuration is stored in Room.

```text
Packaged assets/workouts.json
        ↓ first launch or empty Room config / Restore Default
Room SQLite active workout configuration
        ↓
Dashboard, editor, history snapshots and exports
```

Do **not** expect the installed app to rewrite `assets/workouts.json` (Android assets are read-only). Custom edits and imports live only in Room.

### When assets are used

- First install / no active workout configuration row in Room
- User chooses **Restore Default Workout**

After the user edits or imports a workout, startup must **not** overwrite Room from assets on every launch.

### In-app Workout Editor

Settings → **Manage Workout**

You can:

- Edit workout name and description
- Add / edit / deactivate sections
- Add / edit / duplicate / deactivate exercises
- Move exercises between sections
- Reorder sections and exercises (Move Up / Move Down)
- Export the active Room configuration as `workouts.json`
- Import a `workouts.json` file (validated + preview + confirm)
- Restore the factory default from assets

Permanent IDs are generated automatically (normalized name + unique suffix when needed) and are generally not edited in the UI. Renaming a section or exercise does **not** change its ID.

### Tracking types

| Type | Required fields | Dashboard target example |
|------|-----------------|--------------------------|
| `reps` | `targetReps` > 0 | `10 reps` / `10 reps each side` |
| `seconds` | `targetSeconds` > 0 | `30 seconds` |
| `hold_range` | min/max seconds, min ≤ max | `Hold 10–20 seconds` |
| `check_only` | none | `Complete` |

Optional `customTargetText` overrides the displayed target while structured values are still stored.

### Configuration applicability rule

- Configuration changes apply to **today and future dates that are not completed**
- **Completed past workout days** keep their original exercise completion snapshots (names, targets, section labels)
- Deactivating an exercise or section hides it from future workouts; history rows are not deleted
- Old completed percentages are **not** recalculated against the newest configuration

### Import / export workouts.json

- **Export**: Settings → Manage Workout → Export (active items by default; optional include inactive)
- **Import**: OpenDocument SAF picker → validate → preview → confirm → one Room transaction
- Rejects unsupported schema versions, duplicates, oversized files (1 MB), and invalid targets
- Source becomes `IMPORTED`; revision increments
- History, notes, and profile are preserved

### Restore Default Workout

Reads packaged assets, validates, confirms, replaces the active Room configuration, marks missing custom definitions inactive, and preserves history/profile/notes.

### JSON vs CSV

| Export | Contents |
|--------|----------|
| `workouts.json` | Workout configuration (sections/exercises) |
| CSV / ZIP | Progress history, notes, statistics, definition snapshots |

Do not confuse configuration backup with progress export.

### Configuration format

- `schemaVersion`
- `workout.id` / `name` / `description`
- `sections[].id` / `name` / `description` / `order` / `active`
- `sections[].exercises[]` with:
  - `id`, `name`, `order`
  - `trackingType`: `reps` | `seconds` | `hold_range` | `check_only`
  - `targetReps`, `targetSeconds`, `minimumSeconds`, `maximumSeconds`
  - `perSide`, `customTargetText`, `instructions`, `active`

Invalid configuration shows a dedicated error screen instead of crashing silently.

## Room database design

Database name: `daily_mobility_tracker.db`  
Version: **2**  
Destructive migration: **disabled**

Tables:

- `user_profile` — name and setup flag
- `workout_configuration` — active editable workout metadata (source, revision, schema)
- `workout_sections` — editable sections
- `exercise_definitions` — active/inactive exercise definitions (`workoutId`, `customTargetText` added in v2)
- `workout_days` — one row per date (`workoutDate` unique)
- `exercise_completions` — snapshots + completion state (`workoutDayId` + `exerciseId` unique)

Statuses: `NOT_STARTED`, `IN_PROGRESS`, `COMPLETED`

### Migration guidance

When changing the schema, increment `version` in `AppDatabase` and add a Room `Migration`. Do not enable `fallbackToDestructiveMigration()` for production use.

**v1 → v2 (`MIGRATION_1_2`)**: adds `workout_configuration` and `workout_sections`; adds `workoutId` and `customTargetText` on `exercise_definitions`. Existing profile, days, notes, and completion snapshots are preserved. On first run after upgrade, missing workout metadata is rebuilt from existing definitions if needed.

## CSV export

From Settings:

- Workout history CSV
- Exercise details CSV (snapshot fields)
- Statistics CSV (`metric,value`)
- Exercise definitions CSV
- Export all data as ZIP

Exports use UTF-8 (with BOM), escape commas/quotes/newlines, convert booleans to Yes/No, and prefix formula-like values (`=`, `+`, `-`, `@`) with `'` during export only.

Share uses cache + FileProvider + the system share sheet. Saving uses `CreateDocument` (no broad storage permissions).

## Privacy

All workout data is stored locally on this device. The app does not upload your data to any server.

Exported files may contain your name, workout history, and personal notes. Store them securely.

## Tests

```powershell
.\gradlew.bat test
```

Room tests use an in-memory database via Robolectric (no physical device required for unit tests).

Optional instrumentation:

```powershell
.\gradlew.bat connectedAndroidTest
```

## Troubleshooting

- **Gradle sync fails**: confirm JDK 17+, Android SDK installed, and `local.properties` contains `sdk.dir=...`
- **Configuration error screen**: validate `workouts.json` IDs, tracking types, and targets
- **Share fails**: ensure the export wrote to cache and FileProvider authority matches the app id
- **Setup keeps appearing**: setup reset was used, or app data was cleared — workout history is still preserved after a setup reset
- **Build tools / SDK**: project targets compileSdk 35; install that platform in SDK Manager if missing

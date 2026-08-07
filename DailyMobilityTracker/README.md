# Daily Mobility Tracker

Native Android app for tracking a daily mobility, activation, and cool-down routine. All data stays on the device.

## Features

- First-launch profile setup with personalized greeting
- Optional profile photo, date of birth, and gender (local-only)
- Circular profile avatar on the Dashboard header (opens Settings)
- Factory workout template in `assets/workouts.json`; editable active config in Room
- In-app Workout & Exercise Editor (Manage Workout): sections, exercises, reorder, import/export JSON, restore defaults
- Daily exercise tracking with sections, targets, instructions, and notes
- Optional Settings preference to allow editing past and future workouts (OFF by default)
- Built-in exercise timers (live countdown remains today-only)
- Mark all complete and reset day (with optional notes clear)
- History with 7-day, 30-day, current-month, and all filters
- Statistics: streaks, completion rates, most skipped exercise
- CSV/ZIP progress export and separate `workouts.json` configuration export
- Fully offline — no internet permission, no accounts, no cloud sync

## Editing Past and Future Workouts

Default behaviour:

- Only **today** can be edited
- Past and future dates are view-only

Optional Settings preference:

**Settings → Workout Editing → Allow editing past and future workouts** (OFF by default)

When enabled, users can modify for past and future dates:

- Exercise completion
- Notes
- Actual reps/seconds (via completion updates)
- Mark All Complete
- Reset Day

Additional rules:

- Changes to past records recalculate statistics and streaks
- Future records are created only when actually edited
- Merely viewing a date never creates data
- Live exercise timers remain available only for today
- Existing historical snapshots are preserved
- Previously untracked historical dates use the currently active workout configuration if first created through editing
- `completedAt` / `updatedAt` reflect the real edit time; the UI labels completion as “Recorded at …”
- Complete Backup/Restore does **not** include DataStore preferences (timer + this editing flag)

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

## Application Icon

Source artwork:

```text
resources/icon.png
```

Generated Android launcher resources live under `app/src/main/res/mipmap-*` (`ic_launcher`, `ic_launcher_round`, `ic_launcher_foreground`) plus adaptive XML in `mipmap-anydpi-v26` and background colour `values/ic_launcher_background.xml` (`#FFFFFF`).

Regenerate icons (development machine, requires Pillow):

```powershell
python scripts/generate_launcher_icons.py
.\gradlew.bat assembleDebug
```

After installing a new APK, Android launchers may cache the previous icon. If the home-screen icon looks stale, uninstall the old build and reinstall, or restart the emulator/launcher.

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

### Editing past and future workouts

By default, workout progress (exercise completion, notes, Mark All Complete, Reset Day) can be changed **only for today’s local calendar date**.

Settings → **Workout Editing** → **Allow editing past and future workouts** (OFF by default):

- When **OFF**: today is editable; past and future dates are view-only
- When **ON**: past and future workout records can also be changed

Behaviour notes:

- Changes to past records recalculate statistics and streaks through the existing Flow/repository pipeline
- Future records are created only when actually edited — merely viewing a date never creates Room rows
- Existing historical exercise snapshots (names, targets, section labels) are preserved when editing a tracked day
- Previously untracked historical dates use the **currently active** workout configuration when first created through editing (historical configs are not reconstructed)
- `completedAt` / `updatedAt` use the actual modification time; `workoutDate` remains the tracked calendar day (UI shows “Recorded at …”)
- Live exercise timers remain available **only for today**, even when non-today editing is enabled
- Existing installations keep the setting OFF until the user enables it
- Complete Backup/Restore intentionally excludes DataStore preferences (timer + workout-editing); those stay on-device

The rule is enforced in `WorkoutDatePolicy` (preference-aware `canEdit`), `WorkoutUseCase`, and `WorkoutRepository`, with UI driven by `DashboardUiModel.isEditable`.

“Today” uses the device local timezone via `DateTimeProvider` (`ZoneId.systemDefault()` / injectable `Clock`). Returning the app to the foreground refreshes the calendar day so midnight transitions do not require a restart.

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

## Profile details

Name is required. Profile photo, date of birth, and gender are optional and can be set during first-launch setup or later in Settings.

- Photos are copied into private app storage (`files/profile/`) after picker selection; Room stores only a relative path
- No broad storage permissions and no Internet permission are required
- Dashboard shows a circular avatar at the top-right (initial/default when no photo)
- Reset setup preserves name, photo, DOB, and gender and prefills them on the setup screen
- CSV statistics may include name, DOB, gender, and `Has Profile Photo` (never the photo binary or absolute path)
- `workouts.json` never includes profile fields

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

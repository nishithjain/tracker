# Daily Mobility Tracker

Daily Mobility Tracker is a lightweight mobile-first Flask app for tracking daily warm-up, mobility, activation, cool-down, and stretching routines.

## Features

- Single-user daily workout tracker
- First-launch setup with personalized name
- Settings page to update the person name and reset initial setup
- Mobile-friendly dashboard with swipe-friendly layout
- Daily status, completion percentage, and streak tracking
- Notes support with auto-save
- Reset and mark-all-complete actions
- Workout history and flexible filters
- Simple statistics view with streak and skip tracking
- CSV export to Excel/Google Sheets from Settings
- Progressive Web App support for Android home screen install
- Configuration-driven workouts via `config/workouts.json`

## Architecture

- `run.py` – application entry point
- `app/` – Flask application package
- `app/config.py` – configuration classes
- `app/extensions.py` – Flask extensions initialization
- `app/models/` – SQLAlchemy models
- `app/repositories/` – database access layer
- `app/services/` – business logic and configuration sync
- `app/routes/` – page and API route definitions
- `app/templates/` – Jinja2 HTML templates
- `app/static/` – CSS, JavaScript, manifest, service worker, icons
- `config/workouts.json` – workout definition source
- `tests/` – automated test suite

## Installation

### Windows

```powershell
python -m venv .venv
.venv\Scripts\activate
pip install -r requirements.txt
python run.py
```

### Linux / macOS

```bash
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
python run.py
```

## Running the App

Open a browser and visit `http://127.0.0.1:5000`.

### First-launch setup

The app will show a welcome page on first launch where you can enter your name. After setup is complete, the dashboard uses your name and settings are available from the main navigation.

### Accessing from Android on the same network

1. Find your machine IP address.
2. Run the app with `python run.py`.
3. Open `http://<your-ip>:5000` in Android Chrome.
4. Use the Chrome menu to install the app to the home screen.

## CSV Export

The Settings page includes a full export section with:

- Export All Data as a ZIP containing multiple CSV files
- Workout history CSV
- Exercise details CSV
- Statistics summary CSV
- Profile CSV
- Exercise definitions CSV

Exports support optional date ranges and are generated in memory using Python's built-in CSV and ZIP libraries. CSV files use UTF-8 with BOM for Excel compatibility and protect against spreadsheet formula injection.

### Android export instructions

Use the Settings page export buttons in Android Chrome. The browser will download the file to the default Downloads folder. No special browser filesystem API is required.

## PWA and Installation

The app includes `manifest.json`, a service worker, and Android-compatible icons.

For full install behavior, Android Chrome requires HTTPS or localhost. On the same network, use a browser flag or trust the local development environment.

## Configuration

Workout definitions are stored in `config/workouts.json`.

Configuration fields:

- `workout.id` – permanent workout identifier
- `workout.name` – displayed workout name
- `workout.description` – workout description
- `sections[].id` – permanent section identifier
- `sections[].name` – section title
- `sections[].description` – section description
- `sections[].order` – section display order
- `sections[].exercises[].id` – permanent exercise identifier
- `sections[].exercises[].name` – exercise title
- `sections[].exercises[].order` – exercise order
- `sections[].exercises[].tracking_type` – `reps`, `seconds`, `hold_range`, or `check_only`
- `sections[].exercises[].target_reps` – target count for `reps`
- `sections[].exercises[].target_seconds` – target duration for `seconds`
- `sections[].exercises[].minimum_seconds` / `maximum_seconds` – range for `hold_range`
- `sections[].exercises[].per_side` – whether the exercise is performed on both sides
- `sections[].exercises[].instructions` – exercise instructions
- `sections[].exercises[].active` – whether the item is enabled

### Configuration synchronization

On startup, the app loads `config/workouts.json`, validates the structure, and synchronizes the exercise definitions table. Added or updated exercises are persisted. Removed exercises are marked inactive but their historical workout records remain intact.

## Database

The SQLite database is stored in `instance/workout_tracker.db`.

### Profile storage

The app stores the configured person name and setup state in the local SQLite database. This information is used to personalize the dashboard and remember that setup is complete.

### CSV export storage

Exported CSV files are generated in memory and sent as downloadable responses. The application does not save export files to the server filesystem.

### Backup

Copy `instance/workout_tracker.db` to a safe location.

## Tests

Run tests with:

```bash
pytest
```

## Production

Run behind a production WSGI server such as Gunicorn. Set `FLASK_ENV=production` and provide a secure `SECRET_KEY` environment variable.

## Screenshots

- Setup page with personalized name entry
- Dashboard showing greeting and workout progress
- Settings page with name update and reset option

## Troubleshooting

- If the app fails to start, verify `config/workouts.json` is valid JSON.
- If the database is not created, ensure `instance/` exists and is writable.
- If PWA installation does not appear, use Chrome on Android and enable `Add to Home screen`.
- Enable logging by setting `FLASK_ENV=development`.

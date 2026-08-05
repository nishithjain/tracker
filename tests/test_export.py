import csv
import io
import zipfile
from datetime import date, timedelta
from app.models import ExerciseDefinition, WorkoutDay


def setup_profile(client, name="Deepak K V"):
    response = client.post("/setup", data={"person_name": name}, follow_redirects=True)
    assert response.status_code == 200
    return response


def parse_csv_bytes(content):
    text = content.decode("utf-8-sig")
    return list(csv.DictReader(io.StringIO(text)))


def test_workout_history_csv_download(client):
    setup_profile(client)
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    client.put(
        f"/api/workouts/{date.today().isoformat()}/notes",
        json={"notes": "Great workout!"},
    )

    response = client.get("/settings/export/workout-history.csv")
    assert response.status_code == 200
    assert response.headers["Content-Type"].startswith("text/csv")
    assert "workout_history" in response.headers["Content-Disposition"]

    rows = parse_csv_bytes(response.data)
    assert (
        response.headers["Cache-Control"]
        == "no-store, no-cache, must-revalidate, private"
    )
    assert response.headers["Pragma"] == "no-cache"
    assert response.headers["Expires"] == "0"
    assert rows and len(rows) == 1
    assert rows[0]["person_name"] == "Deepak K V"
    assert rows[0]["notes"] == "Great workout!"
    assert rows[0]["completion_percentage"] == "100"


def test_exercise_details_csv_download(client):
    setup_profile(client)
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    response = client.get("/settings/export/exercise-details.csv")

    assert response.status_code == 200
    rows = parse_csv_bytes(response.data)
    assert rows
    assert rows[0]["completed"] in {"Yes", "No"}
    assert rows[0]["workout_date"] == date.today().isoformat()


def test_statistics_csv_download(client):
    setup_profile(client)
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    response = client.get("/settings/export/statistics.csv")

    assert response.status_code == 200
    rows = parse_csv_bytes(response.data)
    metrics = {row["metric"]: row["value"] for row in rows}
    assert metrics["Person Name"] == "Deepak K V"
    assert metrics["Completed Workout Days"] in {"0", "1"}
    assert "Export Generated At" in metrics


def test_profile_csv_download(client):
    setup_profile(client, "Priya")
    response = client.get("/settings/export/profile.csv")

    assert response.status_code == 200
    row = parse_csv_bytes(response.data)[0]
    assert row["person_name"] == "Priya"
    assert row["setup_completed"] == "Yes"


def test_exercise_definitions_csv_download(client):
    setup_profile(client)
    response = client.get("/settings/export/exercise-definitions.csv")

    assert response.status_code == 200
    rows = parse_csv_bytes(response.data)
    assert rows
    assert "exercise_key" in rows[0]
    assert rows[0]["active"] in {"Yes", "No"}


def test_zip_export_download(client):
    setup_profile(client)
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    response = client.get("/settings/export/all.zip")

    assert response.status_code == 200
    assert response.headers["Content-Type"] == "application/zip"
    assert response.headers["Content-Disposition"].endswith(".zip")

    archive = zipfile.ZipFile(io.BytesIO(response.data))
    contents = {info.filename for info in archive.infolist()}
    assert "daily-mobility-export/profile.csv" in contents
    assert "daily-mobility-export/workout_history.csv" in contents
    assert "daily-mobility-export/exercise_completions.csv" in contents
    assert "daily-mobility-export/statistics_summary.csv" in contents
    assert "daily-mobility-export/exercise_definitions.csv" in contents


def test_utf8_name_and_unicode_notes_export(client):
    setup_profile(client, "Élodie")
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    client.put(
        f"/api/workouts/{date.today().isoformat()}/notes",
        data={"notes": "Élodie, workout note"},
        content_type="application/json",
    )
    response = client.get("/settings/export/workout-history.csv")

    rows = parse_csv_bytes(response.data)
    assert rows[0]["person_name"] == "Élodie"
    assert "Élodie" in response.data.decode("utf-8-sig")


def test_notes_with_commas_quotes_and_line_breaks(client):
    setup_profile(client)
    note_text = 'Line one, "quote",\nLine two'
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    client.put(
        f"/api/workouts/{date.today().isoformat()}/notes",
        json={"notes": note_text},
    )
    response = client.get("/settings/export/workout-history.csv")
    rows = parse_csv_bytes(response.data)
    assert rows[0]["notes"] == note_text


def test_formula_injection_protection(client):
    setup_profile(client)
    formula = "=SUM(A1:A3)"
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    client.put(
        f"/api/workouts/{date.today().isoformat()}/notes",
        json={"notes": formula},
    )
    response = client.get("/settings/export/workout-history.csv")
    rows = parse_csv_bytes(response.data)
    assert rows[0]["notes"] == "'" + formula


def test_csv_headers_when_no_records_exist(client):
    setup_profile(client)
    future_date = (date.today() + timedelta(days=30)).isoformat()
    response = client.get(
        f"/settings/export/workout-history.csv?from_date={future_date}&to_date={future_date}"
    )
    rows = parse_csv_bytes(response.data)
    assert rows == []


def test_invalid_date_range_redirects_to_settings(client):
    setup_profile(client)
    response = client.get(
        "/settings/export/workout-history.csv?from_date=2026-13-01&to_date=2026-08-05",
        follow_redirects=False,
    )
    assert response.status_code == 302
    assert "/settings" in response.headers["Location"]


def test_from_date_later_than_to_date_redirects(client):
    setup_profile(client)
    response = client.get(
        "/settings/export/workout-history.csv?from_date=2026-08-10&to_date=2026-08-05",
        follow_redirects=False,
    )
    assert response.status_code == 302
    assert "/settings" in response.headers["Location"]


def test_boolean_formatting_for_definitions(client):
    setup_profile(client)
    response = client.get("/settings/export/exercise-definitions.csv")
    rows = parse_csv_bytes(response.data)
    assert any(row["active"] in {"Yes", "No"} for row in rows)


def test_export_does_not_modify_database(client):
    setup_profile(client)
    with client.application.app_context():
        before_days = WorkoutDay.query.count()
    client.get("/settings/export/statistics.csv")
    with client.application.app_context():
        after_days = WorkoutDay.query.count()
    assert before_days == after_days


def test_export_after_name_update(client):
    setup_profile(client, "Deepak")
    client.post(
        "/settings/profile",
        data={"person_name": "Priya"},
        follow_redirects=True,
    )
    response = client.get("/settings/export/profile.csv")
    row = parse_csv_bytes(response.data)[0]
    assert row["person_name"] == "Priya"

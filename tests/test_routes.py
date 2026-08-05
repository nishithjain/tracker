import json
from datetime import date
from app.models import ExerciseDefinition


def complete_setup(client, name="Test User"):
    response = client.post(
        "/setup",
        data={"person_name": name},
        follow_redirects=True,
    )
    assert response.status_code == 200
    return response


def test_get_workout_api(client):
    complete_setup(client)
    response = client.get(f"/api/workouts/{date.today().isoformat()}")
    payload = response.get_json()

    assert response.status_code == 200
    assert payload["success"] is True
    assert payload["data"]["date"] == date.today().isoformat()


def test_toggle_exercise_api(client):
    complete_setup(client)
    with client.application.app_context():
        exercise = ExerciseDefinition.query.filter_by(active=True).first()
        assert exercise is not None
        exercise_key = exercise.exercise_key

    response = client.post(
        f"/api/workouts/{date.today().isoformat()}/exercises/{exercise_key}/toggle"
    )
    payload = response.get_json()

    assert response.status_code == 200
    assert payload["success"] is True


def test_complete_all_api(client):
    complete_setup(client)
    response = client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    payload = response.get_json()

    assert response.status_code == 200
    assert payload["data"]["status"] == "completed"


def test_reset_api(client):
    complete_setup(client)
    response = client.post(
        f"/api/workouts/{date.today().isoformat()}/reset",
        data=json.dumps({"preserve_notes": True}),
        content_type="application/json",
    )
    payload = response.get_json()

    assert response.status_code == 200
    assert payload["data"]["status"] == "not_started"


def test_notes_api(client):
    complete_setup(client)
    notes = "Test note"
    response = client.put(
        f"/api/workouts/{date.today().isoformat()}/notes",
        data=json.dumps({"notes": notes}),
        content_type="application/json",
    )
    payload = response.get_json()

    assert response.status_code == 200
    assert payload["data"]["notes"] == notes


def test_invalid_date_api(client):
    complete_setup(client)
    response = client.get("/api/workouts/2024-13-01")
    payload = response.get_json()

    assert response.status_code == 400
    assert payload["success"] is False

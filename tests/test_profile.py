import json
from datetime import date
from app.models import WorkoutDay


def test_first_launch_redirects_to_setup(client):
    response = client.get("/", follow_redirects=False)
    assert response.status_code == 302
    assert response.headers["Location"].endswith("/setup")


def test_setup_page_loads(client):
    response = client.get("/setup")
    assert response.status_code == 200
    assert b"Welcome to Daily Mobility Tracker" in response.data


def test_valid_name_completes_setup(client):
    response = client.post(
        "/setup",
        data={"person_name": "Deepak K V"},
        follow_redirects=True,
    )
    assert response.status_code == 200
    assert b"Ready for today" in response.data


def test_empty_name_is_rejected(client):
    response = client.post(
        "/setup",
        data={"person_name": "   "},
        follow_redirects=True,
    )
    assert b"Please enter a valid name" in response.data


def test_one_character_name_is_rejected(client):
    response = client.post(
        "/setup",
        data={"person_name": "A"},
        follow_redirects=True,
    )
    assert b"Please enter a valid name" in response.data


def test_long_name_is_rejected(client):
    response = client.post(
        "/setup",
        data={"person_name": "A" * 51},
        follow_redirects=True,
    )
    assert b"Please enter a valid name" in response.data


def test_invalid_characters_are_rejected(client):
    response = client.post(
        "/setup",
        data={"person_name": "Deepak123"},
        follow_redirects=True,
    )
    assert b"Please enter a valid name" in response.data


def test_hyphenated_name_is_accepted(client):
    response = client.post(
        "/setup",
        data={"person_name": "Anne-Marie"},
        follow_redirects=True,
    )
    assert response.status_code == 200
    assert b"Ready for today" in response.data


def test_apostrophe_name_is_accepted(client):
    response = client.post(
        "/setup",
        data={"person_name": "O'Connor"},
        follow_redirects=True,
    )
    assert response.status_code == 200
    assert b"Ready for today" in response.data


def test_unicode_name_is_accepted(client):
    response = client.post(
        "/setup",
        data={"person_name": "Élodie"},
        follow_redirects=True,
    )
    assert response.status_code == 200
    assert b"Ready for today" in response.data


def test_dashboard_loads_after_setup(client):
    client.post(
        "/setup",
        data={"person_name": "Deepak"},
        follow_redirects=True,
    )
    response = client.get("/")
    assert response.status_code == 200
    assert b"Deepak" in response.data


def test_saved_name_appears_on_dashboard(client):
    client.post(
        "/setup",
        data={"person_name": "Deepak"},
        follow_redirects=True,
    )
    response = client.get("/")
    assert b"Deepak" in response.data


def test_name_can_be_updated_from_settings(client):
    client.post(
        "/setup",
        data={"person_name": "Deepak"},
        follow_redirects=True,
    )
    response = client.post(
        "/settings/profile",
        data={"person_name": "Priya"},
        follow_redirects=True,
    )
    assert b"Settings saved successfully" in response.data
    response = client.get("/")
    assert b"Priya" in response.data


def test_setup_page_skipped_after_completion(client):
    client.post(
        "/setup",
        data={"person_name": "Deepak"},
        follow_redirects=True,
    )
    response = client.get("/setup", follow_redirects=False)
    assert response.status_code == 302
    assert response.headers["Location"].endswith("/")


def test_reset_setup_returns_to_first_launch(client):
    client.post(
        "/setup",
        data={"person_name": "Deepak"},
        follow_redirects=True,
    )
    response = client.post(
        "/settings/reset-setup",
        follow_redirects=False,
    )
    assert response.status_code == 302
    assert response.headers["Location"].endswith("/setup")


def test_reset_setup_does_not_delete_workout_history(client):
    client.post(
        "/setup",
        data={"person_name": "Deepak"},
        follow_redirects=True,
    )
    client.post(f"/api/workouts/{date.today().isoformat()}/complete-all")
    response = client.post(
        "/settings/reset-setup",
        follow_redirects=True,
    )
    assert b"Welcome to Daily Mobility Tracker" in response.data
    with client.application.app_context():
        assert WorkoutDay.query.count() >= 1


def test_static_files_remain_accessible_before_setup(client):
    response = client.get("/static/css/app.css")
    assert response.status_code == 200


def test_no_redirect_loop_occurs_for_setup(client):
    response = client.get("/setup")
    assert response.status_code == 200

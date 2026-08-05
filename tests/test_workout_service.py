from datetime import date, timedelta
import pytest
from app.services.workout_service import WorkoutService
from app.services.statistics_service import StatisticsService
from app.models import ExerciseDefinition, WorkoutDay


def test_creating_workout_day(app):
    service = WorkoutService()
    payload = service.get_day_payload(date.today().isoformat())

    assert payload["date"] == date.today().isoformat()
    assert (
        payload["total_count"]
        == ExerciseDefinition.query.filter_by(active=True).count()
    )
    assert payload["completed_count"] == 0
    assert payload["status"] == "not_started"


def test_toggle_exercise_updates_status(app):
    service = WorkoutService()
    test_date = date.today().isoformat()
    exercise = ExerciseDefinition.query.filter_by(active=True).first()
    assert exercise is not None

    first = service.toggle_exercise(test_date, exercise.exercise_key)
    assert first["status"] in {"in_progress", "completed"}
    assert first["completed_count"] >= 1

    second = service.toggle_exercise(test_date, exercise.exercise_key)
    assert second["completed_count"] == 0
    assert second["status"] == "not_started"


def test_complete_all_and_reset(app):
    service = WorkoutService()
    test_date = date.today().isoformat()
    complete = service.complete_all(test_date)

    assert complete["status"] == "completed"
    assert complete["percent_complete"] == 100

    reset = service.reset_day(test_date, preserve_notes=False)
    assert reset["status"] == "not_started"
    assert reset["completed_count"] == 0


def test_daily_status_calculation(app):
    service = WorkoutService()
    test_date = date.today().isoformat()
    exercise = ExerciseDefinition.query.filter_by(active=True).first()

    service.reset_day(test_date, preserve_notes=False)
    payload = service.get_day_payload(test_date)
    assert payload["status"] == "not_started"

    service.toggle_exercise(test_date, exercise.exercise_key)
    payload = service.get_day_payload(test_date)
    assert payload["status"] in {"in_progress", "completed"}

    service.toggle_exercise(test_date, exercise.exercise_key)
    payload = service.get_day_payload(test_date)
    assert payload["status"] == "not_started"


def test_notes_saving(app):
    service = WorkoutService()
    test_date = date.today().isoformat()
    notes = "Feeling good."
    result = service.save_notes(test_date, notes)

    assert result["notes"] == notes
    payload = service.get_day_payload(test_date)
    assert payload["notes"] == notes


def test_invalid_date_handling(app):
    service = WorkoutService()
    with pytest.raises(ValueError):
        service.get_day_payload("2024-13-01")


def test_streak_calculation(app):
    service = WorkoutService()
    stats = StatisticsService()
    today = date.today()
    service.reset_day(today.isoformat(), preserve_notes=False)
    service.complete_all(today.isoformat())
    service.reset_day((today - timedelta(days=1)).isoformat(), preserve_notes=False)
    service.complete_all((today - timedelta(days=1)).isoformat())

    result = stats.get_statistics()
    assert result["current_streak"] >= 1
    assert result["longest_streak"] >= 1

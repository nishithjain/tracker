import json
import pytest
from types import SimpleNamespace
from app.services.configuration_service import ConfigurationService
from app.models import ExerciseDefinition


def test_load_valid_configuration(app):
    service = ConfigurationService(app)
    config = service.load_workout_config()

    assert config["workout"]["id"] == "daily_mobility_routine"
    assert isinstance(config["sections"], list)


def test_invalid_configuration_rejects_missing_workout():
    fake_app = SimpleNamespace(config={"WORKOUT_CONFIG_PATH": ""})
    service = ConfigurationService(fake_app)
    with pytest.raises(ValueError):
        service.validate_workout_config({})


def test_duplicate_exercise_ids_are_rejected():
    fake_app = SimpleNamespace(config={"WORKOUT_CONFIG_PATH": ""})
    service = ConfigurationService(fake_app)
    config = {
        "workout": {"id": "test", "name": "Test Workout"},
        "sections": [
            {
                "id": "s1",
                "name": "Section 1",
                "order": 1,
                "exercises": [
                    {
                        "id": "same_id",
                        "name": "First",
                        "order": 1,
                        "tracking_type": "reps",
                        "target_reps": 10,
                        "per_side": False,
                        "instructions": "Do it.",
                        "active": True,
                    },
                    {
                        "id": "same_id",
                        "name": "Duplicate",
                        "order": 2,
                        "tracking_type": "reps",
                        "target_reps": 5,
                        "per_side": False,
                        "instructions": "Do it.",
                        "active": True,
                    },
                ],
            }
        ],
    }
    with pytest.raises(ValueError):
        service.validate_workout_config(config)


def test_configuration_synchronization_creates_definitions(app):
    service = ConfigurationService(app)
    service.synchronize()
    count = ExerciseDefinition.query.filter_by(active=True).count()
    assert count >= 20

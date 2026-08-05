import hashlib
import json
import logging
from typing import Dict, Any, List
from flask import current_app
from ..extensions import db
from ..models import ExerciseDefinition
from ..repositories import ExerciseRepository

VALID_TRACKING_TYPES = {"reps", "seconds", "hold_range", "check_only"}


class ConfigurationService:
    def __init__(self, app):
        self.app = app
        self.path = app.config["WORKOUT_CONFIG_PATH"]
        self.exercise_repository = ExerciseRepository()

    def load_workout_config(self) -> Dict[str, Any]:
        try:
            with open(self.path, "r", encoding="utf-8") as config_file:
                return json.load(config_file)
        except FileNotFoundError as exc:
            self.app.logger.error("Workout configuration file not found: %s", self.path)
            raise
        except json.JSONDecodeError as exc:
            self.app.logger.error("Workout configuration file is invalid JSON: %s", exc)
            raise

    def validate_workout_config(self, config: Dict[str, Any]) -> None:
        if not isinstance(config, dict):
            raise ValueError("Configuration must be a JSON object.")

        workout = config.get("workout")
        sections = config.get("sections")
        if not isinstance(workout, dict):
            raise ValueError("Workout configuration must include a workout object.")
        if not isinstance(sections, list) or not sections:
            raise ValueError(
                "Workout configuration must include a non-empty sections array."
            )

        if not workout.get("id") or not workout.get("name"):
            raise ValueError("Workout must include an id and a name.")

        section_ids = set()
        exercise_ids = set()
        for section in sections:
            if not isinstance(section, dict):
                raise ValueError("Each section must be an object.")
            if not section.get("id") or not section.get("name"):
                raise ValueError("Each section must include an id and name.")
            if section["id"] in section_ids:
                raise ValueError(f"Duplicate section id: {section['id']}")
            section_ids.add(section["id"])
            if not isinstance(section.get("order"), int):
                raise ValueError(
                    f"Section order is required and must be an integer for {section['id']}."
                )
            exercises = section.get("exercises")
            if not isinstance(exercises, list) or not exercises:
                raise ValueError(
                    f"Section {section['id']} must include a non-empty exercises array."
                )

            for exercise in exercises:
                self.validate_exercise(exercise, section["id"], exercise_ids)

    def validate_exercise(
        self, exercise: Dict[str, Any], section_id: str, exercise_ids: set
    ) -> None:
        if not isinstance(exercise, dict):
            raise ValueError(f"Exercise in section {section_id} must be an object.")
        if not exercise.get("id") or not exercise.get("name"):
            raise ValueError(
                f"Exercise in section {section_id} must include an id and name."
            )
        if exercise["id"] in exercise_ids:
            raise ValueError(f"Duplicate exercise id: {exercise['id']}")
        exercise_ids.add(exercise["id"])
        if not isinstance(exercise.get("order"), int):
            raise ValueError(
                f"Exercise {exercise['id']} must include an integer order."
            )
        tracking_type = exercise.get("tracking_type")
        if tracking_type not in VALID_TRACKING_TYPES:
            raise ValueError(
                f"Exercise {exercise['id']} has invalid tracking_type {tracking_type}."
            )
        if exercise.get("per_side") is None:
            raise ValueError(
                f"Exercise {exercise['id']} must include per_side true or false."
            )
        if not isinstance(exercise["per_side"], bool):
            raise ValueError(f"Exercise {exercise['id']} per_side must be a boolean.")

        if tracking_type == "reps":
            if (
                not isinstance(exercise.get("target_reps"), int)
                or exercise["target_reps"] <= 0
            ):
                raise ValueError(
                    f"Exercise {exercise['id']} must include positive target_reps."
                )
        elif tracking_type == "seconds":
            if (
                not isinstance(exercise.get("target_seconds"), int)
                or exercise["target_seconds"] <= 0
            ):
                raise ValueError(
                    f"Exercise {exercise['id']} must include positive target_seconds."
                )
        elif tracking_type == "hold_range":
            minimum_seconds = exercise.get("minimum_seconds")
            maximum_seconds = exercise.get("maximum_seconds")
            if not isinstance(minimum_seconds, int) or not isinstance(
                maximum_seconds, int
            ):
                raise ValueError(
                    f"Exercise {exercise['id']} must include minimum_seconds and maximum_seconds."
                )
            if (
                minimum_seconds <= 0
                or maximum_seconds <= 0
                or minimum_seconds > maximum_seconds
            ):
                raise ValueError(
                    f"Exercise {exercise['id']} has invalid hold_range values."
                )

        if not isinstance(exercise.get("instructions"), str):
            raise ValueError(f"Exercise {exercise['id']} must include instructions.")
        if exercise.get("active") is None:
            raise ValueError(
                f"Exercise {exercise['id']} must include active true or false."
            )
        if not isinstance(exercise["active"], bool):
            raise ValueError(f"Exercise {exercise['id']} active must be a boolean.")

    def compute_hash(self, exercise: Dict[str, Any]) -> str:
        normalized = json.dumps(exercise, sort_keys=True, separators=(",", ":"))
        return hashlib.sha256(normalized.encode("utf-8")).hexdigest()

    def synchronize(self) -> None:
        config = self.load_workout_config()
        self.validate_workout_config(config)
        self.app.config["WORKOUT_META"] = config.get("workout", {})
        self.app.config["WORKOUT_SECTIONS"] = config.get("sections", [])

        active_keys = set()
        all_definitions = {
            definition.exercise_key: definition
            for definition in ExerciseDefinition.query.all()
        }
        counts = {"added": 0, "updated": 0, "unchanged": 0, "deactivated": 0}

        for section in config["sections"]:
            section_key = section["id"]
            section_name = section["name"]
            section_order = section["order"]
            for exercise in section["exercises"]:
                exercise_key = exercise["id"]
                active_keys.add(exercise_key)
                configuration_hash = self.compute_hash(exercise)
                definition = all_definitions.get(exercise_key)
                display_order = section_order * 1000 + exercise["order"]
                if definition is None:
                    definition = ExerciseDefinition(
                        exercise_key=exercise_key,
                        section_key=section_key,
                        name=exercise["name"],
                        section_name=section_name,
                        tracking_type=exercise["tracking_type"],
                        target_reps=exercise.get("target_reps"),
                        target_seconds=exercise.get("target_seconds"),
                        minimum_seconds=exercise.get("minimum_seconds"),
                        maximum_seconds=exercise.get("maximum_seconds"),
                        instructions=exercise.get("instructions", ""),
                        per_side=exercise["per_side"],
                        display_order=display_order,
                        active=exercise["active"],
                        configuration_hash=configuration_hash,
                    )
                    db.session.add(definition)
                    counts["added"] += 1
                else:
                    changed = False
                    updated_fields = {
                        "section_key": section_key,
                        "name": exercise["name"],
                        "section_name": section_name,
                        "tracking_type": exercise["tracking_type"],
                        "target_reps": exercise.get("target_reps"),
                        "target_seconds": exercise.get("target_seconds"),
                        "minimum_seconds": exercise.get("minimum_seconds"),
                        "maximum_seconds": exercise.get("maximum_seconds"),
                        "instructions": exercise.get("instructions", ""),
                        "per_side": exercise["per_side"],
                        "display_order": display_order,
                        "active": exercise["active"],
                        "configuration_hash": configuration_hash,
                    }
                    for field, value in updated_fields.items():
                        if getattr(definition, field) != value:
                            setattr(definition, field, value)
                            changed = True
                    if changed:
                        counts["updated"] += 1
                    else:
                        counts["unchanged"] += 1

        counts["deactivated"] = self.exercise_repository.deactivate_missing(active_keys)
        db.session.commit()
        self.app.logger.info(
            "Workout configuration synchronized: %s added, %s updated, %s unchanged, %s deactivated.",
            counts["added"],
            counts["updated"],
            counts["unchanged"],
            counts["deactivated"],
        )

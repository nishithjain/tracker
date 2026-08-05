from datetime import datetime, date, timezone
from typing import Any, Dict, List, Optional
from flask import current_app
from ..extensions import db
from ..models import ExerciseCompletion, WorkoutDay
from ..repositories import WorkoutRepository, ExerciseRepository


class WorkoutService:
    def __init__(self):
        self.workout_repository = WorkoutRepository()
        self.exercise_repository = ExerciseRepository()

    def parse_date(self, date_string: str) -> date:
        try:
            return date.fromisoformat(date_string)
        except ValueError as exc:
            raise ValueError("Invalid date format. Use YYYY-MM-DD.") from exc

    def get_workout_metadata(self) -> Dict[str, Any]:
        return current_app.config.get("WORKOUT_META", {})

    def get_day_payload(self, date_string: str) -> Dict[str, Any]:
        workout_date = self.parse_date(date_string)
        workout_day = self.workout_repository.get_or_create_day(workout_date)
        definitions = self.exercise_repository.get_active_definitions()
        completion_map = {
            completion.exercise_key: completion
            for completion in workout_day.completions
        }

        sections: Dict[str, Dict[str, Any]] = {}
        total_active = len(definitions)
        completed_count = 0

        for definition in definitions:
            section = sections.setdefault(
                definition.section_key,
                {
                    "id": definition.section_key,
                    "name": definition.section_name,
                    "description": self.get_section_description(definition.section_key),
                    "order": definition.display_order // 1000,
                    "exercises": [],
                },
            )
            completion = completion_map.get(definition.exercise_key)
            if completion and completion.completed:
                completed_count += 1
            exercise_data = {
                "exercise_key": definition.exercise_key,
                "name": definition.name,
                "tracking_type": definition.tracking_type,
                "target_text": self.build_target_text(definition),
                "per_side": definition.per_side,
                "instructions": definition.instructions or "",
                "completed": bool(completion and completion.completed),
                "completed_at": (
                    completion.completed_at.isoformat()
                    if completion and completion.completed_at
                    else None
                ),
                "actual_reps": completion.actual_reps if completion else None,
                "actual_seconds": completion.actual_seconds if completion else None,
            }
            section["exercises"].append(exercise_data)

        sections_list = sorted(sections.values(), key=lambda section: section["order"])
        today = workout_day.workout_date == date.today()
        progress = self.calculate_progress(completed_count, total_active)
        payload = {
            "workout_name": self.get_workout_metadata().get(
                "name", "Daily Mobility Tracker"
            ),
            "description": self.get_workout_metadata().get("description", ""),
            "date": workout_date.isoformat(),
            "status": workout_day.status,
            "notes": workout_day.notes or "",
            "started_at": (
                workout_day.started_at.isoformat() if workout_day.started_at else None
            ),
            "completed_at": (
                workout_day.completed_at.isoformat()
                if workout_day.completed_at
                else None
            ),
            "completed_count": completed_count,
            "total_count": total_active,
            "percent_complete": progress,
            "sections": sections_list,
            "today": today,
        }
        return payload

    def build_target_text(self, definition: Any) -> str:
        if definition.tracking_type == "reps":
            return f"{definition.target_reps} reps"
        if definition.tracking_type == "seconds":
            return f"{definition.target_seconds} seconds"
        if definition.tracking_type == "hold_range":
            return f"{definition.minimum_seconds}-{definition.maximum_seconds} seconds"
        return "Check only"

    def calculate_progress(self, completed_count: int, total_active: int) -> int:
        if total_active == 0:
            return 0
        return int((completed_count / total_active) * 100)

    def get_section_description(self, section_key: str) -> str:
        sections = current_app.config.get("WORKOUT_SECTIONS", [])
        for section in sections:
            if section.get("id") == section_key:
                return section.get("description", "")
        return ""

    def get_or_create_completion(
        self, workout_day: WorkoutDay, definition: Any
    ) -> ExerciseCompletion:
        completion = self.exercise_repository.get_completion(
            workout_day, definition.exercise_key
        )
        if completion is None:
            completion = ExerciseCompletion(
                workout_day_id=workout_day.id,
                exercise_key=definition.exercise_key,
                exercise_name_snapshot=definition.name,
                section_key_snapshot=definition.section_key,
                section_name_snapshot=definition.section_name,
                target_snapshot=self.build_target_text(definition),
            )
            db.session.add(completion)
            db.session.flush()
        return completion

    def toggle_exercise(self, date_string: str, exercise_key: str) -> Dict[str, Any]:
        workout_date = self.parse_date(date_string)
        workout_day = self.workout_repository.get_or_create_day(workout_date)
        definition = self.exercise_repository.get_definition_by_key(exercise_key)
        if definition is None or not definition.active:
            raise ValueError("Exercise not found.")

        completion = self.get_or_create_completion(workout_day, definition)
        if completion.completed:
            completion.completed = False
            completion.completed_at = None
            completion.actual_reps = None
            completion.actual_seconds = None
        else:
            completion.completed = True
            completion.completed_at = datetime.now(timezone.utc)
            completion.actual_reps = (
                definition.target_reps if definition.tracking_type == "reps" else None
            )
            completion.actual_seconds = (
                definition.target_seconds
                if definition.tracking_type == "seconds"
                else (
                    definition.minimum_seconds
                    if definition.tracking_type == "hold_range"
                    else None
                )
            )
        self.refresh_status(workout_day)
        db.session.commit()
        return self.get_day_summary(workout_day)

    def complete_all(self, date_string: str) -> Dict[str, Any]:
        workout_date = self.parse_date(date_string)
        workout_day = self.workout_repository.get_or_create_day(workout_date)
        definitions = self.exercise_repository.get_active_definitions()
        for definition in definitions:
            completion = self.get_or_create_completion(workout_day, definition)
            completion.completed = True
            completion.completed_at = datetime.now(timezone.utc)
            completion.actual_reps = (
                definition.target_reps if definition.tracking_type == "reps" else None
            )
            completion.actual_seconds = (
                definition.target_seconds
                if definition.tracking_type == "seconds"
                else (
                    definition.minimum_seconds
                    if definition.tracking_type == "hold_range"
                    else None
                )
            )
        self.refresh_status(workout_day)
        db.session.commit()
        return self.get_day_summary(workout_day)

    def reset_day(
        self, date_string: str, preserve_notes: bool = True
    ) -> Dict[str, Any]:
        workout_date = self.parse_date(date_string)
        workout_day = self.workout_repository.get_or_create_day(workout_date)
        for completion in workout_day.completions:
            completion.completed = False
            completion.completed_at = None
            completion.actual_reps = None
            completion.actual_seconds = None
        workout_day.status = "not_started"
        workout_day.started_at = None
        workout_day.completed_at = None
        if not preserve_notes:
            workout_day.notes = ""
        db.session.commit()
        return self.get_day_summary(workout_day)

    def save_notes(self, date_string: str, notes: str) -> Dict[str, Any]:
        if len(notes or "") > current_app.config["MAX_NOTES_LENGTH"]:
            raise ValueError("Notes exceed maximum allowed length.")
        workout_date = self.parse_date(date_string)
        workout_day = self.workout_repository.get_or_create_day(workout_date)
        workout_day.notes = notes.strip()
        db.session.commit()
        return {"notes": workout_day.notes}

    def refresh_status(self, workout_day: WorkoutDay) -> None:
        active_definitions = self.exercise_repository.get_active_definitions()
        active_keys = {definition.exercise_key for definition in active_definitions}
        completed_keys = {
            completion.exercise_key
            for completion in workout_day.completions
            if completion.completed
        }
        completed_count = len(active_keys.intersection(completed_keys))
        total_active = len(active_keys)

        if completed_count == 0:
            workout_day.status = "not_started"
            workout_day.started_at = None
            workout_day.completed_at = None
        elif completed_count < total_active:
            workout_day.status = "in_progress"
            if workout_day.started_at is None:
                workout_day.started_at = datetime.now(timezone.utc)
            workout_day.completed_at = None
        else:
            workout_day.status = "completed"
            if workout_day.started_at is None:
                workout_day.started_at = datetime.now(timezone.utc)
            if workout_day.completed_at is None:
                workout_day.completed_at = datetime.now(timezone.utc)

    def get_day_summary(self, workout_day: WorkoutDay) -> Dict[str, Any]:
        active_definitions = self.exercise_repository.get_active_definitions()
        total_active = len(active_definitions)
        completed_count = sum(
            1 for completion in workout_day.completions if completion.completed
        )
        percent_complete = self.calculate_progress(completed_count, total_active)
        return {
            "date": workout_day.workout_date.isoformat(),
            "status": workout_day.status,
            "completed_count": completed_count,
            "total_count": total_active,
            "percent_complete": percent_complete,
        }

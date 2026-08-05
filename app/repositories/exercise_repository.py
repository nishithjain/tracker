from datetime import date
from typing import Dict, List, Optional
from ..extensions import db
from ..models import ExerciseDefinition, ExerciseCompletion, WorkoutDay


class ExerciseRepository:
    def get_active_definitions(self) -> List[ExerciseDefinition]:
        return (
            ExerciseDefinition.query.filter_by(active=True)
            .order_by(ExerciseDefinition.display_order)
            .all()
        )

    def get_definition_by_key(self, exercise_key: str) -> Optional[ExerciseDefinition]:
        return ExerciseDefinition.query.filter_by(exercise_key=exercise_key).first()

    def get_all_definitions(self) -> List[ExerciseDefinition]:
        return ExerciseDefinition.query.order_by(ExerciseDefinition.display_order).all()

    def get_definition_map(self) -> Dict[str, ExerciseDefinition]:
        return {
            definition.exercise_key: definition
            for definition in self.get_all_definitions()
        }

    def get_completion(
        self, workout_day: WorkoutDay, exercise_key: str
    ) -> Optional[ExerciseCompletion]:
        return ExerciseCompletion.query.filter_by(
            workout_day_id=workout_day.id, exercise_key=exercise_key
        ).first()

    def get_completions_for_day(
        self, workout_day: WorkoutDay
    ) -> List[ExerciseCompletion]:
        return ExerciseCompletion.query.filter_by(workout_day_id=workout_day.id).all()

    def get_completions_by_date_range(
        self, start_date: Optional[date] = None, end_date: Optional[date] = None
    ) -> List[ExerciseCompletion]:
        query = ExerciseCompletion.query.join(WorkoutDay)
        if start_date is not None:
            query = query.filter(WorkoutDay.workout_date >= start_date)
        if end_date is not None:
            query = query.filter(WorkoutDay.workout_date <= end_date)
        return query.order_by(WorkoutDay.workout_date.desc()).all()

    def deactivate_missing(self, active_keys: set) -> int:
        definitions = ExerciseDefinition.query.filter(
            ExerciseDefinition.active.is_(True)
        ).all()
        deactivated = 0
        for definition in definitions:
            if definition.exercise_key not in active_keys:
                definition.active = False
                deactivated += 1
        db.session.flush()
        return deactivated

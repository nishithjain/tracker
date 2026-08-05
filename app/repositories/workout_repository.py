from datetime import date
from typing import List, Optional
from ..extensions import db
from ..models import WorkoutDay


class WorkoutRepository:
    def get_day_by_date(self, workout_date: date) -> Optional[WorkoutDay]:
        return WorkoutDay.query.filter_by(workout_date=workout_date).first()

    def get_or_create_day(self, workout_date: date) -> WorkoutDay:
        workout_day = self.get_day_by_date(workout_date)
        if workout_day is None:
            workout_day = WorkoutDay(workout_date=workout_date)
            db.session.add(workout_day)
            db.session.flush()
        return workout_day

    def list_days(
        self, start_date: Optional[date] = None, end_date: Optional[date] = None
    ) -> List[WorkoutDay]:
        query = WorkoutDay.query.order_by(WorkoutDay.workout_date.desc())
        if start_date is not None:
            query = query.filter(WorkoutDay.workout_date >= start_date)
        if end_date is not None:
            query = query.filter(WorkoutDay.workout_date <= end_date)
        return query.all()

    def get_completed_days(self):
        return (
            WorkoutDay.query.filter_by(status="completed")
            .order_by(WorkoutDay.workout_date.desc())
            .all()
        )

    def count_completed_days_in_range(self, start_date: date, end_date: date) -> int:
        return WorkoutDay.query.filter(
            WorkoutDay.status == "completed",
            WorkoutDay.workout_date >= start_date,
            WorkoutDay.workout_date <= end_date,
        ).count()

    def get_days_in_month(self, year: int, month: int):
        query = WorkoutDay.query.filter(
            db.extract("year", WorkoutDay.workout_date) == year,
            db.extract("month", WorkoutDay.workout_date) == month,
        )
        return query.all()

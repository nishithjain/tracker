from collections import Counter
from datetime import date, datetime, timedelta
from typing import Dict, List, Optional, Tuple
from ..models import ExerciseCompletion, ExerciseDefinition, WorkoutDay
from ..repositories import WorkoutRepository, ExerciseRepository


class StatisticsService:
    def __init__(self):
        self.workout_repository = WorkoutRepository()
        self.exercise_repository = ExerciseRepository()

    def get_statistics(
        self,
        start_date: Optional[date] = None,
        end_date: Optional[date] = None,
    ) -> Dict[str, object]:
        today = date.today()
        completed_7 = self.workout_repository.count_completed_days_in_range(
            today - timedelta(days=6), today
        )
        month_start = date(today.year, today.month, 1)
        completed_month = self.workout_repository.count_completed_days_in_range(
            month_start, today
        )

        current_streak = self.calculate_current_streak(start_date, end_date)
        longest_streak = self.calculate_longest_streak(start_date, end_date)
        completed_exercises = self.count_total_completed_exercises(start_date, end_date)
        overall_completion = self.calculate_overall_completion(start_date, end_date)
        skipped_exercises = self.most_frequently_skipped_exercises(
            5, start_date, end_date
        )
        workout_days = self.workout_repository.list_days(start_date, end_date)
        completed_days = sum(1 for day in workout_days if day.status == "completed")
        in_progress_days = sum(1 for day in workout_days if day.status == "in_progress")
        not_started_days = sum(1 for day in workout_days if day.status == "not_started")
        first_workout_date = (
            workout_days[-1].workout_date.isoformat() if workout_days else ""
        )
        latest_workout_date = (
            workout_days[0].workout_date.isoformat() if workout_days else ""
        )

        return {
            "current_streak": current_streak,
            "longest_streak": longest_streak,
            "completed_last_7_days": completed_7,
            "completed_current_month": completed_month,
            "overall_completion_percentage": overall_completion,
            "total_completed_exercises": completed_exercises,
            "most_frequently_skipped": skipped_exercises,
            "total_workout_days": len(workout_days),
            "completed_workout_days": completed_days,
            "in_progress_workout_days": in_progress_days,
            "not_started_workout_days": not_started_days,
            "first_workout_date": first_workout_date,
            "latest_workout_date": latest_workout_date,
        }

    def calculate_current_streak(
        self,
        start_date: Optional[date] = None,
        end_date: Optional[date] = None,
    ) -> int:
        completed_days = self.workout_repository.get_completed_days()
        if start_date or end_date:
            completed_days = [
                day
                for day in completed_days
                if (not start_date or day.workout_date >= start_date)
                and (not end_date or day.workout_date <= end_date)
            ]
        completed_dates = sorted(
            [day.workout_date for day in completed_days], reverse=True
        )
        if not completed_dates:
            return 0
        streak = 0
        current = date.today()
        for day in completed_dates:
            if day == current:
                streak += 1
                current -= timedelta(days=1)
            elif day == current - timedelta(days=1) and streak > 0:
                current -= timedelta(days=1)
                streak += 1
            else:
                break
        return streak

    def calculate_longest_streak(
        self,
        start_date: Optional[date] = None,
        end_date: Optional[date] = None,
    ) -> int:
        completed_days = self.workout_repository.get_completed_days()
        if start_date or end_date:
            completed_days = [
                day
                for day in completed_days
                if (not start_date or day.workout_date >= start_date)
                and (not end_date or day.workout_date <= end_date)
            ]
        completed_dates = sorted({day.workout_date for day in completed_days})
        longest = 0
        streak = 0
        previous = None
        for day in completed_dates:
            if previous is None or day == previous + timedelta(days=1):
                streak += 1
            else:
                streak = 1
            previous = day
            longest = max(longest, streak)
        return longest

    def count_total_completed_exercises(
        self,
        start_date: Optional[date] = None,
        end_date: Optional[date] = None,
    ) -> int:
        query = ExerciseCompletion.query.filter_by(completed=True)
        if start_date or end_date:
            query = query.join(WorkoutDay)
            if start_date is not None:
                query = query.filter(WorkoutDay.workout_date >= start_date)
            if end_date is not None:
                query = query.filter(WorkoutDay.workout_date <= end_date)
        return query.count()

    def calculate_overall_completion(
        self,
        start_date: Optional[date] = None,
        end_date: Optional[date] = None,
    ) -> int:
        workout_days = self.workout_repository.list_days(start_date, end_date)
        days = len(workout_days)
        if days == 0:
            return 0
        active_definitions = self.exercise_repository.get_active_definitions()
        total_expected = days * len(active_definitions)
        if total_expected == 0:
            return 0
        completed = self.count_total_completed_exercises(start_date, end_date)
        return int((completed / total_expected) * 100)

    def most_frequently_skipped_exercises(
        self,
        limit: int = 5,
        start_date: Optional[date] = None,
        end_date: Optional[date] = None,
    ) -> List[Dict[str, object]]:
        workout_days = self.workout_repository.list_days(start_date, end_date)
        days = len(workout_days)
        if days == 0:
            return []
        active_definitions = self.exercise_repository.get_active_definitions()
        query = ExerciseCompletion.query.filter_by(completed=True)
        if start_date or end_date:
            query = query.join(WorkoutDay)
            if start_date is not None:
                query = query.filter(WorkoutDay.workout_date >= start_date)
            if end_date is not None:
                query = query.filter(WorkoutDay.workout_date <= end_date)
        completed_counts = Counter(entry.exercise_key for entry in query.all())
        skipped: List[Tuple[str, int, str]] = []
        for definition in active_definitions:
            skipped_times = days - completed_counts.get(definition.exercise_key, 0)
            skipped.append((definition.exercise_key, skipped_times, definition.name))
        skipped.sort(key=lambda item: (-item[1], item[2]))
        return [
            {"exercise_key": key, "skipped_times": count, "name": name}
            for key, count, name in skipped[:limit]
        ]

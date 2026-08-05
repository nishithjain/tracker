import csv
import io
import zipfile
from datetime import date, datetime, timedelta
from typing import Any, Dict, List, Optional, Tuple
from flask import current_app
from ..repositories import WorkoutRepository, ExerciseRepository
from ..services.statistics_service import StatisticsService
from ..services.profile_service import ProfileService
from .workout_service import WorkoutService
from ..utils.export_helpers import sanitize_export_value, safe_filename


class ExportService:
    def __init__(self):
        self.profile_service = ProfileService()
        self.workout_repository = WorkoutRepository()
        self.exercise_repository = ExerciseRepository()
        self.statistics_service = StatisticsService()
        self.workout_service = WorkoutService()

    def parse_date_range(
        self, from_date: Optional[str], to_date: Optional[str]
    ) -> Tuple[Optional[date], Optional[date]]:
        start_date = None
        end_date = None
        if from_date:
            try:
                start_date = date.fromisoformat(from_date)
            except ValueError as exc:
                raise ValueError("Invalid from date. Use YYYY-MM-DD.") from exc
        if to_date:
            try:
                end_date = date.fromisoformat(to_date)
            except ValueError as exc:
                raise ValueError("Invalid to date. Use YYYY-MM-DD.") from exc
        if start_date and end_date and start_date > end_date:
            raise ValueError("From date must not be later than To date.")
        return start_date, end_date

    def get_export_timestamp(self) -> datetime:
        return datetime.now().astimezone()

    def format_timestamp(self, timestamp: datetime) -> str:
        return timestamp.strftime("%Y-%m-%d_%H%M%S")

    def format_datetime(self, value: Optional[datetime]) -> str:
        if value is None:
            return ""
        return value.strftime("%Y-%m-%d %H:%M:%S")

    def encode_csv(self, headers: List[str], rows: List[Dict[str, Any]]) -> bytes:
        output = io.StringIO(newline="")
        writer = csv.DictWriter(
            output, fieldnames=headers, dialect="excel", extrasaction="ignore"
        )
        writer.writeheader()
        for row in rows:
            safe_row = {key: sanitize_export_value(value) for key, value in row.items()}
            writer.writerow(safe_row)
        return output.getvalue().encode("utf-8-sig")

    def get_person_name(self) -> str:
        profile = self.profile_service.get_profile()
        return profile.person_name if profile else "user"

    def get_profile_csv(self) -> bytes:
        profile = self.profile_service.get_profile()
        headers = [
            "person_name",
            "setup_completed",
            "created_at",
            "updated_at",
            "export_generated_at",
        ]
        export_at = self.get_export_timestamp()
        row = {
            "person_name": profile.person_name if profile else "",
            "setup_completed": "Yes" if profile and profile.setup_completed else "No",
            "created_at": self.format_datetime(profile.created_at) if profile else "",
            "updated_at": self.format_datetime(profile.updated_at) if profile else "",
            "export_generated_at": self.format_datetime(export_at),
        }
        return self.encode_csv(headers, [row])

    def get_workout_history_csv(
        self, start_date: Optional[date], end_date: Optional[date]
    ) -> bytes:
        headers = [
            "workout_date",
            "person_name",
            "status",
            "completion_percentage",
            "completed_exercises",
            "total_exercises",
            "notes",
            "started_at",
            "completed_at",
            "created_at",
            "updated_at",
        ]
        profile_name = self.get_person_name()
        days = self.workout_repository.list_days(start_date, end_date)
        rows = []
        for day in days:
            total_active = len(self.exercise_repository.get_active_definitions())
            completed_count = sum(
                1 for completion in day.completions if completion.completed
            )
            rows.append(
                {
                    "workout_date": day.workout_date.isoformat(),
                    "person_name": profile_name,
                    "status": day.status,
                    "completion_percentage": self.workout_service.calculate_progress(
                        completed_count, total_active
                    ),
                    "completed_exercises": completed_count,
                    "total_exercises": total_active,
                    "notes": day.notes or "",
                    "started_at": self.format_datetime(day.started_at),
                    "completed_at": self.format_datetime(day.completed_at),
                    "created_at": self.format_datetime(day.created_at),
                    "updated_at": self.format_datetime(day.updated_at),
                }
            )
        return self.encode_csv(headers, rows)

    def get_exercise_completions_csv(
        self, start_date: Optional[date], end_date: Optional[date]
    ) -> bytes:
        headers = [
            "workout_date",
            "person_name",
            "workout_status",
            "section_key",
            "section_name",
            "exercise_key",
            "exercise_name",
            "tracking_type",
            "target",
            "completed",
            "completed_at",
            "actual_reps",
            "actual_seconds",
            "per_side",
            "notes",
        ]
        days = self.workout_repository.list_days(start_date, end_date)
        definitions = {
            definition.exercise_key: definition
            for definition in self.exercise_repository.get_all_definitions()
        }
        rows = []
        for day in days:
            for completion in sorted(
                day.completions,
                key=lambda item: (
                    definitions.get(item.exercise_key).display_order
                    if definitions.get(item.exercise_key)
                    else 0
                ),
            ):
                definition = definitions.get(completion.exercise_key)
                tracking_type = definition.tracking_type if definition else ""
                rows.append(
                    {
                        "workout_date": day.workout_date.isoformat(),
                        "person_name": self.get_person_name(),
                        "workout_status": day.status,
                        "section_key": completion.section_key_snapshot,
                        "section_name": completion.section_name_snapshot,
                        "exercise_key": completion.exercise_key,
                        "exercise_name": completion.exercise_name_snapshot,
                        "tracking_type": tracking_type,
                        "target": completion.target_snapshot,
                        "completed": "Yes" if completion.completed else "No",
                        "completed_at": self.format_datetime(completion.completed_at),
                        "actual_reps": completion.actual_reps or "",
                        "actual_seconds": completion.actual_seconds or "",
                        "per_side": (
                            "Yes" if definition and definition.per_side else "No"
                        ),
                        "notes": day.notes or "",
                    }
                )
        return self.encode_csv(headers, rows)

    def get_statistics_csv(
        self, start_date: Optional[date], end_date: Optional[date]
    ) -> bytes:
        export_at = self.get_export_timestamp()
        person_name = self.get_person_name()
        stats = self.statistics_service.get_statistics(start_date, end_date)
        headers = ["metric", "value"]
        most_skipped = stats.get("most_frequently_skipped", "")
        if isinstance(most_skipped, list) and most_skipped:
            most_skipped = most_skipped[0].get("name", "")
        rows = [
            {"metric": "Person Name", "value": person_name},
            {"metric": "Export Generated At", "value": self.format_datetime(export_at)},
            {
                "metric": "First Workout Date",
                "value": stats.get("first_workout_date", ""),
            },
            {
                "metric": "Latest Workout Date",
                "value": stats.get("latest_workout_date", ""),
            },
            {
                "metric": "Total Workout Days",
                "value": stats.get("total_workout_days", 0),
            },
            {
                "metric": "Completed Workout Days",
                "value": stats.get("completed_workout_days", 0),
            },
            {
                "metric": "In-Progress Workout Days",
                "value": stats.get("in_progress_workout_days", 0),
            },
            {
                "metric": "Not-Started Workout Days",
                "value": stats.get("not_started_workout_days", 0),
            },
            {"metric": "Current Streak", "value": stats.get("current_streak", 0)},
            {"metric": "Longest Streak", "value": stats.get("longest_streak", 0)},
            {
                "metric": "Overall Completion Percentage",
                "value": stats.get("overall_completion_percentage", 0),
            },
            {
                "metric": "Total Exercises Completed",
                "value": stats.get("total_completed_exercises", 0),
            },
            {"metric": "Most Frequently Skipped Exercise", "value": most_skipped},
            {
                "metric": "Completed Workouts in Last 7 Days",
                "value": stats.get("completed_last_7_days", 0),
            },
            {
                "metric": "Completed Workouts in Current Month",
                "value": stats.get("completed_current_month", 0),
            },
        ]
        return self.encode_csv(headers, rows)

    def get_exercise_definitions_csv(self) -> bytes:
        headers = [
            "section_key",
            "section_name",
            "exercise_key",
            "exercise_name",
            "tracking_type",
            "target_reps",
            "target_seconds",
            "minimum_seconds",
            "maximum_seconds",
            "per_side",
            "display_order",
            "active",
            "created_at",
            "updated_at",
        ]
        rows = []
        for definition in self.exercise_repository.get_all_definitions():
            rows.append(
                {
                    "section_key": definition.section_key,
                    "section_name": definition.section_name,
                    "exercise_key": definition.exercise_key,
                    "exercise_name": definition.name,
                    "tracking_type": definition.tracking_type,
                    "target_reps": definition.target_reps or "",
                    "target_seconds": definition.target_seconds or "",
                    "minimum_seconds": definition.minimum_seconds or "",
                    "maximum_seconds": definition.maximum_seconds or "",
                    "per_side": "Yes" if definition.per_side else "No",
                    "display_order": definition.display_order,
                    "active": "Yes" if definition.active else "No",
                    "created_at": self.format_datetime(definition.created_at),
                    "updated_at": self.format_datetime(definition.updated_at),
                }
            )
        return self.encode_csv(headers, rows)

    def build_zip(self, start_date: Optional[date], end_date: Optional[date]) -> bytes:
        export_at = self.get_export_timestamp()
        zip_buffer = io.BytesIO()
        with zipfile.ZipFile(
            zip_buffer, "w", compression=zipfile.ZIP_DEFLATED
        ) as archive:
            archive.writestr(
                "daily-mobility-export/profile.csv", self.get_profile_csv()
            )
            archive.writestr(
                "daily-mobility-export/workout_history.csv",
                self.get_workout_history_csv(start_date, end_date),
            )
            archive.writestr(
                "daily-mobility-export/exercise_completions.csv",
                self.get_exercise_completions_csv(start_date, end_date),
            )
            archive.writestr(
                "daily-mobility-export/statistics_summary.csv",
                self.get_statistics_csv(start_date, end_date),
            )
            archive.writestr(
                "daily-mobility-export/exercise_definitions.csv",
                self.get_exercise_definitions_csv(),
            )
        return zip_buffer.getvalue()

    def make_filename(self, label: str, extension: str) -> str:
        safe_name = safe_filename(self.get_person_name(), fallback="user")
        timestamp = self.get_export_timestamp().strftime("%Y-%m-%d")
        return f"{safe_name}_{label}_{timestamp}.{extension}"

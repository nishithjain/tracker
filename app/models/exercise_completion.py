from datetime import datetime, timezone
from ..extensions import db


class ExerciseCompletion(db.Model):
    __tablename__ = "exercise_completions"

    id = db.Column(db.Integer, primary_key=True)
    workout_day_id = db.Column(
        db.Integer, db.ForeignKey("workout_days.id"), nullable=False
    )
    exercise_key = db.Column(db.String(128), nullable=False)
    exercise_name_snapshot = db.Column(db.String(256), nullable=False)
    section_key_snapshot = db.Column(db.String(128), nullable=False)
    section_name_snapshot = db.Column(db.String(256), nullable=False)
    target_snapshot = db.Column(db.String(256), nullable=False)
    completed = db.Column(db.Boolean, nullable=False, default=False)
    completed_at = db.Column(db.DateTime, nullable=True)
    actual_reps = db.Column(db.Integer, nullable=True)
    actual_seconds = db.Column(db.Integer, nullable=True)
    created_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    updated_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
    )

    __table_args__ = (
        db.UniqueConstraint("workout_day_id", "exercise_key", name="uq_day_exercise"),
    )

    def __repr__(self):
        return f"<ExerciseCompletion {self.exercise_key} completed={self.completed}>"

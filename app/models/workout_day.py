from datetime import datetime, timezone
from ..extensions import db


class WorkoutDay(db.Model):
    __tablename__ = "workout_days"

    id = db.Column(db.Integer, primary_key=True)
    workout_date = db.Column(db.Date, unique=True, nullable=False)
    status = db.Column(db.String(32), nullable=False, default="not_started")
    notes = db.Column(db.Text, nullable=True, default="")
    started_at = db.Column(db.DateTime, nullable=True)
    completed_at = db.Column(db.DateTime, nullable=True)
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

    completions = db.relationship(
        "ExerciseCompletion",
        backref="workout_day",
        cascade="all, delete-orphan",
        lazy="select",
    )

    def __repr__(self):
        return f"<WorkoutDay {self.workout_date} {self.status}>"

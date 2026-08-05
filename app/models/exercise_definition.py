from datetime import datetime, timezone
from ..extensions import db


class ExerciseDefinition(db.Model):
    __tablename__ = "exercise_definitions"

    id = db.Column(db.Integer, primary_key=True)
    exercise_key = db.Column(db.String(128), unique=True, nullable=False)
    section_key = db.Column(db.String(128), nullable=False)
    name = db.Column(db.String(256), nullable=False)
    section_name = db.Column(db.String(256), nullable=False)
    tracking_type = db.Column(db.String(32), nullable=False)
    target_reps = db.Column(db.Integer, nullable=True)
    target_seconds = db.Column(db.Integer, nullable=True)
    minimum_seconds = db.Column(db.Integer, nullable=True)
    maximum_seconds = db.Column(db.Integer, nullable=True)
    instructions = db.Column(db.Text, nullable=False, default="")
    per_side = db.Column(db.Boolean, nullable=False, default=False)
    display_order = db.Column(db.Integer, nullable=False, default=0)
    active = db.Column(db.Boolean, nullable=False, default=True)
    configuration_hash = db.Column(db.String(128), nullable=False)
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

    def __repr__(self):
        return f"<ExerciseDefinition {self.exercise_key}>"

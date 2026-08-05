from flask import Blueprint, jsonify, request
from ..services.workout_service import WorkoutService

workout_blueprint = Blueprint("workout", __name__, url_prefix="/api/workouts")
workout_service = WorkoutService()


def success_response(message: str, data=None):
    return jsonify({"success": True, "message": message, "data": data or {}})


def error_response(message: str, errors=None, status_code=400):
    payload = {"success": False, "message": message}
    if errors:
        payload["errors"] = errors
    return jsonify(payload), status_code


@workout_blueprint.route("/<date_string>", methods=["GET"])
def get_workout(date_string: str):
    try:
        data = workout_service.get_day_payload(date_string)
        return success_response("Workout loaded successfully", data)
    except ValueError as exc:
        return error_response(str(exc), status_code=400)


@workout_blueprint.route(
    "/<date_string>/exercises/<exercise_key>/toggle", methods=["POST"]
)
def toggle_exercise(date_string: str, exercise_key: str):
    try:
        data = workout_service.toggle_exercise(date_string, exercise_key)
        return success_response("Exercise updated successfully", data)
    except ValueError as exc:
        return error_response(str(exc), status_code=400)
    except Exception:
        return error_response("Unable to update exercise.", status_code=500)


@workout_blueprint.route("/<date_string>/complete-all", methods=["POST"])
def complete_all(date_string: str):
    try:
        data = workout_service.complete_all(date_string)
        return success_response("Workout marked complete.", data)
    except ValueError as exc:
        return error_response(str(exc), status_code=400)
    except Exception:
        return error_response("Unable to complete workout.", status_code=500)


@workout_blueprint.route("/<date_string>/reset", methods=["POST"])
def reset_workout(date_string: str):
    body = request.get_json(silent=True) or {}
    preserve_notes = body.get("preserve_notes", True)
    try:
        data = workout_service.reset_day(
            date_string, preserve_notes=bool(preserve_notes)
        )
        return success_response("Workout reset successfully.", data)
    except ValueError as exc:
        return error_response(str(exc), status_code=400)
    except Exception:
        return error_response("Unable to reset workout.", status_code=500)


@workout_blueprint.route("/<date_string>/notes", methods=["PUT"])
def save_notes(date_string: str):
    body = request.get_json(silent=True)
    notes = body.get("notes") if isinstance(body, dict) else None
    if notes is None:
        return error_response("Notes payload is required.", status_code=400)
    try:
        data = workout_service.save_notes(date_string, notes)
        return success_response("Notes saved successfully.", data)
    except ValueError as exc:
        return error_response(str(exc), status_code=400)
    except Exception:
        return error_response("Unable to save notes.", status_code=500)

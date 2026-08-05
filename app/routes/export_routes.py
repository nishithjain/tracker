import io
from flask import Blueprint, redirect, request, send_file, url_for
from ..services.export_service import ExportService

export_blueprint = Blueprint("export", __name__)
export_service = ExportService()


def _no_cache_headers(response):
    response.headers["Cache-Control"] = "no-store, no-cache, must-revalidate, private"
    response.headers["Pragma"] = "no-cache"
    response.headers["Expires"] = "0"
    response.headers["X-Content-Type-Options"] = "nosniff"
    return response


def _redirect_with_error(message, from_date, to_date):
    return redirect(
        url_for(
            "profile.settings",
            error_message=message,
            from_date=from_date or "",
            to_date=to_date or "",
        )
    )


def _get_date_range():
    return (
        request.args.get("from_date", ""),
        request.args.get("to_date", ""),
    )


def _make_csv_response(content, filename):
    buffer = io.BytesIO(content)
    buffer.seek(0)
    response = send_file(
        buffer,
        mimetype="text/csv; charset=utf-8",
        as_attachment=True,
        download_name=filename,
    )
    return _no_cache_headers(response)


def _make_zip_response(content, filename):
    buffer = io.BytesIO(content)
    buffer.seek(0)
    response = send_file(
        buffer,
        mimetype="application/zip",
        as_attachment=True,
        download_name=filename,
    )
    return _no_cache_headers(response)


@export_blueprint.route("/settings/export/profile.csv")
def profile_csv():
    from_date, to_date = _get_date_range()
    try:
        export_service.parse_date_range(from_date, to_date)
    except ValueError as exc:
        return _redirect_with_error(str(exc), from_date, to_date)
    filename = export_service.make_filename("profile", "csv")
    content = export_service.get_profile_csv()
    return _make_csv_response(content, filename)


@export_blueprint.route("/settings/export/workout-history.csv")
def workout_history_csv():
    from_date, to_date = _get_date_range()
    try:
        start_date, end_date = export_service.parse_date_range(from_date, to_date)
    except ValueError as exc:
        return _redirect_with_error(str(exc), from_date, to_date)
    filename = export_service.make_filename("workout_history", "csv")
    content = export_service.get_workout_history_csv(start_date, end_date)
    return _make_csv_response(content, filename)


@export_blueprint.route("/settings/export/exercise-details.csv")
def exercise_details_csv():
    from_date, to_date = _get_date_range()
    try:
        start_date, end_date = export_service.parse_date_range(from_date, to_date)
    except ValueError as exc:
        return _redirect_with_error(str(exc), from_date, to_date)
    filename = export_service.make_filename("exercise_details", "csv")
    content = export_service.get_exercise_completions_csv(start_date, end_date)
    return _make_csv_response(content, filename)


@export_blueprint.route("/settings/export/statistics.csv")
def statistics_csv():
    from_date, to_date = _get_date_range()
    try:
        start_date, end_date = export_service.parse_date_range(from_date, to_date)
    except ValueError as exc:
        return _redirect_with_error(str(exc), from_date, to_date)
    filename = export_service.make_filename("statistics", "csv")
    content = export_service.get_statistics_csv(start_date, end_date)
    return _make_csv_response(content, filename)


@export_blueprint.route("/settings/export/exercise-definitions.csv")
def exercise_definitions_csv():
    from_date, to_date = _get_date_range()
    try:
        export_service.parse_date_range(from_date, to_date)
    except ValueError as exc:
        return _redirect_with_error(str(exc), from_date, to_date)
    filename = export_service.make_filename("exercise_definitions", "csv")
    content = export_service.get_exercise_definitions_csv()
    return _make_csv_response(content, filename)


@export_blueprint.route("/settings/export/all.zip")
def all_zip():
    from_date, to_date = _get_date_range()
    try:
        start_date, end_date = export_service.parse_date_range(from_date, to_date)
    except ValueError as exc:
        return _redirect_with_error(str(exc), from_date, to_date)
    filename = export_service.make_filename("all", "zip")
    content = export_service.build_zip(start_date, end_date)
    return _make_zip_response(content, filename)

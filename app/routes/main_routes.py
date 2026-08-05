from datetime import date, timedelta
from flask import Blueprint, current_app, render_template, request
from ..services.workout_service import WorkoutService
from ..services.statistics_service import StatisticsService

main_blueprint = Blueprint("main", __name__)
workout_service = WorkoutService()
statistics_service = StatisticsService()


def parse_date_or_today(date_string: str) -> date:
    if not date_string:
        return date.today()
    return workout_service.parse_date(date_string)


@main_blueprint.route("/")
def dashboard():
    date_string = request.args.get("date")
    selected_date = parse_date_or_today(date_string)
    return render_template(
        "dashboard.html",
        selected_date=selected_date,
        workout_name=current_app.config.get("WORKOUT_META", {}).get(
            "name", "Daily Mobility Tracker"
        ),
        page="dashboard",
    )


@main_blueprint.route("/day/<date_string>")
def dashboard_for_date(date_string: str):
    selected_date = parse_date_or_today(date_string)
    return render_template(
        "dashboard.html",
        selected_date=selected_date,
        workout_name=current_app.config.get("WORKOUT_META", {}).get(
            "name", "Daily Mobility Tracker"
        ),
        page="dashboard",
    )


@main_blueprint.route("/history")
def history():
    filter_value = request.args.get("filter", "30")
    today = date.today()
    if filter_value == "7":
        start_date = today - timedelta(days=6)
    elif filter_value == "month":
        start_date = date(today.year, today.month, 1)
    else:
        start_date = today - timedelta(days=29) if filter_value == "30" else None

    from ..models import ExerciseDefinition
    from ..repositories.workout_repository import WorkoutRepository

    workout_repo = WorkoutRepository()
    if start_date is not None:
        days = workout_repo.list_days(start_date=start_date, end_date=today)
    else:
        days = workout_repo.list_days()

    active_count = ExerciseDefinition.query.filter_by(active=True).count()
    history_items = [
        {
            "date": day.workout_date,
            "status": day.status,
            "completed_count": sum(
                1 for completion in day.completions if completion.completed
            ),
            "total_count": active_count,
            "notes": day.notes or "",
        }
        for day in days
    ]

    return render_template(
        "history.html",
        days=history_items,
        selected_filter=filter_value,
        page="history",
    )


@main_blueprint.route("/statistics")
def statistics():
    stats = statistics_service.get_statistics()
    return render_template("statistics.html", statistics=stats, page="statistics")


@main_blueprint.route("/offline")
def offline():
    return render_template("offline.html", page="offline")


@main_blueprint.route("/manifest.json")
def manifest():
    return current_app.send_static_file("manifest.json")


@main_blueprint.route("/service-worker.js")
def service_worker():
    return current_app.send_static_file("service-worker.js")

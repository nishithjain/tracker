from datetime import date, timedelta
from flask import Blueprint, redirect, render_template, request, url_for
from ..services.profile_service import ProfileService

settings_blueprint = Blueprint("profile", __name__)
profile_service = ProfileService()


@settings_blueprint.route("/setup", methods=["GET"])
def setup():
    if profile_service.is_setup_completed():
        return redirect(url_for("main.dashboard"))
    profile = profile_service.get_profile()
    return render_template(
        "first_launch.html",
        person_name=profile.person_name if profile else "",
        error_message=None,
        page="setup",
    )


@settings_blueprint.route("/setup", methods=["POST"])
def submit_setup():
    person_name = request.form.get("person_name", "")
    try:
        profile_service.complete_setup(person_name)
        return redirect(url_for("main.dashboard"))
    except ValueError as exc:
        return render_template(
            "first_launch.html",
            person_name=person_name,
            error_message=str(exc),
            page="setup",
        )


@settings_blueprint.route("/settings", methods=["GET"])
def settings():
    if not profile_service.is_setup_completed():
        return redirect(url_for("profile.setup"))
    profile = profile_service.get_profile()
    message = request.args.get("message")
    error_message = request.args.get("error_message")
    from_date = request.args.get("from_date", "")
    to_date = request.args.get("to_date", "")
    preset = request.args.get("preset")
    if preset and not from_date and not to_date:
        today = date.today()
        if preset == "7":
            from_date = (today - timedelta(days=6)).isoformat()
            to_date = today.isoformat()
        elif preset == "30":
            from_date = (today - timedelta(days=29)).isoformat()
            to_date = today.isoformat()
        elif preset == "month":
            from_date = date(today.year, today.month, 1).isoformat()
            to_date = today.isoformat()
    return render_template(
        "settings.html",
        person_name=profile.person_name if profile else "",
        message=message,
        error_message=error_message,
        from_date=from_date,
        to_date=to_date,
        page="settings",
    )


@settings_blueprint.route("/settings/profile", methods=["POST"])
def update_profile():
    if not profile_service.is_setup_completed():
        return redirect(url_for("profile.setup"))
    person_name = request.form.get("person_name", "")
    try:
        profile_service.update_profile_name(person_name)
        return redirect(url_for("profile.settings", message="saved"))
    except ValueError as exc:
        return render_template(
            "settings.html",
            person_name=person_name,
            message=None,
            error_message=str(exc),
            page="settings",
        )


@settings_blueprint.route("/settings/reset-setup", methods=["POST"])
def reset_setup():
    if not profile_service.is_setup_completed():
        return redirect(url_for("profile.setup"))
    profile_service.reset_setup()
    return redirect(url_for("profile.setup"))

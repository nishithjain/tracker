import os
from flask import Flask, render_template, redirect, request, url_for
from .config import DevelopmentConfig, ProductionConfig, TestingConfig
from .extensions import db
from .services.configuration_service import ConfigurationService
from .services.profile_service import ProfileService
from .routes import register_blueprints


def create_app(config_object=None):
    app = Flask(
        __name__,
        instance_relative_config=True,
        static_folder="static",
        template_folder="templates",
    )
    if config_object is None:
        env = os.getenv("FLASK_ENV", "production")
        if env == "development":
            app.config.from_object(DevelopmentConfig)
        else:
            app.config.from_object(ProductionConfig)
    else:
        app.config.from_object(config_object)

    instance_path = app.instance_path
    os.makedirs(instance_path, exist_ok=True)
    os.makedirs(os.path.join(os.path.dirname(__file__), "..", "config"), exist_ok=True)

    db.init_app(app)
    profile_service = ProfileService()
    app.profile_service = profile_service

    @app.before_request
    def ensure_setup_completed():
        if request.endpoint == "static":
            return
        allowed_paths = (
            "/setup",
            "/offline",
            "/manifest.json",
            "/service-worker.js",
        )
        if request.path.startswith("/static/") or request.path in allowed_paths:
            return
        if profile_service.is_setup_completed():
            return
        return redirect(url_for("profile.setup"))

    @app.context_processor
    def inject_profile():
        profile = profile_service.get_profile()
        first_name = (
            profile_service.get_first_name(profile.person_name) if profile else ""
        )
        return {
            "current_profile": profile,
            "person_name": profile.person_name if profile else None,
            "first_name": first_name,
            "personal_greeting": (
                profile_service.get_greeting(profile.person_name) if profile else ""
            ),
        }

    with app.app_context():
        db.create_all()
        ConfigurationService(app).synchronize()

    register_blueprints(app)
    register_error_handlers(app)
    return app


def register_error_handlers(app):
    @app.errorhandler(400)
    def bad_request(error):
        return (
            render_template("error.html", title="Bad Request", message=str(error)),
            400,
        )

    @app.errorhandler(404)
    def not_found(error):
        return (
            render_template(
                "error.html",
                title="Page Not Found",
                message="The requested page was not found.",
            ),
            404,
        )

    @app.errorhandler(500)
    def server_error(error):
        return (
            render_template(
                "error.html",
                title="Server Error",
                message="An unexpected error occurred.",
            ),
            500,
        )

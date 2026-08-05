from .main_routes import main_blueprint
from .workout_routes import workout_blueprint
from .statistics_routes import statistics_blueprint
from .settings_routes import settings_blueprint
from .export_routes import export_blueprint


def register_blueprints(app):
    app.register_blueprint(main_blueprint)
    app.register_blueprint(workout_blueprint)
    app.register_blueprint(statistics_blueprint)
    app.register_blueprint(settings_blueprint)
    app.register_blueprint(export_blueprint)

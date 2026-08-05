from flask import Blueprint, jsonify
from ..services.statistics_service import StatisticsService

statistics_blueprint = Blueprint("statistics", __name__, url_prefix="/api/statistics")
statistics_service = StatisticsService()


@statistics_blueprint.route("", methods=["GET"])
def get_statistics():
    stats = statistics_service.get_statistics()
    return jsonify(
        {"success": True, "message": "Statistics loaded successfully", "data": stats}
    )

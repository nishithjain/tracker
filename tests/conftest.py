import pytest
from app import create_app
from app.config import TestingConfig
from app.extensions import db
from pathlib import Path


@pytest.fixture
def app():
    app = create_app(config_object=TestingConfig)
    app.config["TESTING"] = True
    with app.app_context():
        db.session.commit()
        yield app
        db.session.remove()
        db.drop_all()


@pytest.fixture
def client(app):
    return app.test_client()

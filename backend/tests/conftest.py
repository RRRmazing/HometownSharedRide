import os
os.environ["DATABASE_URL"] = "sqlite:///./test_unused.db"

import pytest
from datetime import date, timedelta
from fastapi.testclient import TestClient
from sqlalchemy import create_engine, text
from sqlalchemy.engine import make_url
from sqlalchemy.orm import sessionmaker
from app.main import app
from app.db import Base, session
from app.models import User
from app.security import password_hash


@pytest.fixture
def setup(tmp_path):
    url = os.getenv("TEST_DATABASE_URL", f"sqlite:///{tmp_path / 'test.db'}")
    if not url.startswith("sqlite"):
        database_name = make_url(url).database or ""
        if not (database_name.startswith("test_") or database_name.endswith("_test")):
            raise RuntimeError("TEST_DATABASE_URL must name a dedicated test_* or *_test database; fixtures recreate tables")
    engine = create_engine(url, connect_args={"check_same_thread": False, "timeout": 30} if url.startswith("sqlite") else {})
    Base.metadata.drop_all(engine)
    Base.metadata.create_all(engine)
    factory = sessionmaker(engine, expire_on_commit=False)
    def override():
        with factory() as db:
            try:
                yield db
            except Exception:
                db.rollback()
                raise
    app.dependency_overrides[session] = override
    with factory() as db:
        for idx, (name, driver, role) in enumerate([("乘客甲", "none", "passenger"), ("乘客乙", "none", "passenger"), ("车主甲", "approved", "driver"), ("车主乙", "approved", "driver"), ("管理员", "none", "admin")], 1):
            db.add(User(id=idx, phone=f"1380000000{idx}", name=name, driver_status=driver, role=role, password=password_hash("test12345")))
        db.commit()
        if engine.dialect.name == "postgresql":
            # Fixtures use fixed IDs for readable tests; advance PostgreSQL's
            # independent sequence so later real registration can allocate ID 6.
            db.execute(text("SELECT setval(pg_get_serial_sequence('users', 'id'), 5, true)"))
            db.commit()
    client = TestClient(app)
    headers = {}
    for i in range(1, 6):
        r = client.post("/auth/login", json={"phone": f"1380000000{i}", "password": "test12345"})
        assert r.status_code == 200, r.text
        headers[i] = {"Authorization": f"Bearer {r.json()['token']}"}
    data = {"client": client, "headers": headers, "factory": factory, "date": str(date.today() + timedelta(days=1))}
    yield data
    app.dependency_overrides.clear()
    engine.dispose()


def trip(s, who=3, capacity=3):
    r = s["client"].post("/trips", headers=s["headers"][who], json={"date": s["date"], "time_window": "下午", "origin": "河源", "destination": "广州", "capacity": capacity})
    assert r.status_code == 201, r.text
    return r.json()["id"]


def demand(s, who=1, people=1, visibility="all", selected=None, items=None):
    item = {"date": s["date"], "time_window": "下午", "origin": "河源", "destination": "广州", "people": people, "pickup": "私密上车地点", "dropoff": "私密下车地点"}
    r = s["client"].post("/demands", headers=s["headers"][who], json={"visibility": visibility, "selected_drivers": selected or [], "items": items or [item]})
    assert r.status_code == 201, r.text
    return r.json()


def apply(s, t, o, who=1):
    r = s["client"].post(f"/trips/{t}/applications", headers=s["headers"][who], json={"occurrence_id": o})
    assert r.status_code == 201, r.text
    return r.json()["id"]


def familiar(s, first=3, second=4):
    """Fixture: these two drivers have mutually accepted familiarity."""
    from app.models import Vouch
    from sqlalchemy import select
    with s['factory'].begin() as db:
        if not db.scalar(select(Vouch.id).where(Vouch.source_id==first,Vouch.target_id==second)):
            db.add(Vouch(source_id=first,target_id=second,note="同村认识多年，已双方认证",status="accepted"))


PNG_1X1 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="


def driver_application(note="本人白色轿车，周末往返河源和广州，可带一个行李箱。"):
    return {"note": note, "photos": [{"kind": kind, "data_base64": PNG_1X1}
                                     for kind in ("id_card", "driving_license", "vehicle_license", "vehicle")]}

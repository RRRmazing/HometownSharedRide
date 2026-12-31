"""Explicit additive pending driver application for local demo databases, never automatic."""
import argparse
from sqlalchemy import select
from sqlalchemy.engine import make_url
from .db import engine, SessionLocal
from .models import User, Audit
from .seed import add_pending_demo_application, PENDING_DEMO_PHONE

MARKER = "seed_driver_application:v1"


def seed_application(db):
    if db.scalar(select(Audit.id).where(Audit.action == MARKER)):
        return {"already_seeded": True}
    if db.scalar(select(User.id).where(User.phone == PENDING_DEMO_PHONE)):
        raise RuntimeError("Pending demo phone already exists; no data changed")
    admin = db.scalar(select(User.id).where(User.phone == "13800000009"))
    pending = add_pending_demo_application(db)
    db.flush()
    db.add(Audit(actor_id=admin or pending.id, action=MARKER))
    return {"already_seeded": False, "user_id": pending.id, "phone": PENDING_DEMO_PHONE}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    url = make_url(str(engine.url))
    if not args.apply or engine.dialect.name != "postgresql" or url.host not in ("localhost", "127.0.0.1") or not (url.database == "hometown_demo" or (url.database or "").startswith("test_")):
        raise SystemExit("Requires --apply and local hometown_demo or dedicated test_* PostgreSQL database")
    with SessionLocal.begin() as db:
        result = seed_application(db)
    print(result)


if __name__ == "__main__":
    main()

"""Minimal accounts for the focused handoff UI journey; local test DB only."""
from sqlalchemy import select
from sqlalchemy.engine import make_url
from app.db import DATABASE_URL, SessionLocal
from app.models import User
from app.security import password_hash

url = make_url(DATABASE_URL)
if url.host != "127.0.0.1" or not (url.database or "").startswith("test_handoff_"):
    raise RuntimeError("Requires a dedicated local test_handoff_* database")
with SessionLocal.begin() as db:
    if db.scalar(select(User.id).limit(1)):
        raise RuntimeError("Requires an empty test database")
    for phone, name, role in (("13800000001", "小谢", "passenger"),
                              ("13800000002", "刘建国", "driver"),
                              ("13800000003", "盛开的花", "driver"),
                              ("13800000011", "周明远", "driver")):
        db.add(User(phone=phone, name=name, role=role,
                    driver_status="approved" if role == "driver" else "none",
                    vehicle="白色五座轿车 · 粤P · 尾号268" if role == "driver" else "",
                    password=password_hash("hometown123")))
print("Local handoff accounts ready; no trips or orders pre-created")

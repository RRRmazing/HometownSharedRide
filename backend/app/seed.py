"""Explicit, repeatable classroom demo data. Never run automatically in production."""
from datetime import date, timedelta
from sqlalchemy import select
from .db import Base, engine, SessionLocal
from .models import User, DriverApplicationPhoto, Trip, DemandGroup, Occurrence, Post, Agreement, today
from .security import password_hash
from .default_demands import add_default_demands
from .demo_places import demo_region, demo_point
from .application_materials import PHOTO_KINDS, demo_photo_png

PENDING_DEMO_PHONE = "13800000010"
PENDING_DEMO_NAME = "返乡小杨"
PENDING_DEMO_NOTE = "白色五菱宏光 · 粤P · 尾号 618，周末往返河源和广州，可带一个行李箱。"


def add_pending_demo_application(db):
    note = PENDING_DEMO_NOTE
    pending = User(phone=PENDING_DEMO_PHONE, name=PENDING_DEMO_NAME, role="passenger", driver_status="pending",
                   password=password_hash("hometown123"), vehicle=note[:100], vehicle_evidence=note)
    db.add(pending)
    db.flush()
    for kind in PHOTO_KINDS:
        db.add(DriverApplicationPhoto(user_id=pending.id, kind=kind, data=demo_photo_png(kind)))
    return pending


def seed():
    Base.metadata.create_all(engine)
    with SessionLocal() as db:
        if db.scalar(select(User).where(User.phone == "13800000001")):
            print("演示账号已存在，未修改数据。")
            return
        names = [("13800000001", "小谢", "passenger", "none"), ("13800000002", "刘建国", "driver", "approved"), ("13800000003", "盛开的花", "driver", "approved"), ("13800000009", "圈管理员", "admin", "none")]
        users = []
        for phone, name, role, status in names:
            u = User(phone=phone, name=name, role=role, driver_status=status, password=password_hash("hometown123"), vehicle="白色七座商务车 · 粤P · 尾号 268" if status == "approved" else "", vehicle_evidence="本人名下车辆，行驶证与车辆前后排照片已提交。" if status == "approved" else "")
            db.add(u)
            users.append(u)
        db.flush()
        add_pending_demo_application(db)
        db.flush()
        tomorrow = str(today() + timedelta(days=1))
        db.add_all([Trip(driver_id=users[1].id, date=tomorrow, time_window="14:00—16:00", origin="河源 · 家乡镇", destination="广州 · 大学城", capacity=4, note="走高速，可带一个行李箱；具体接人时间提前联系。"), Trip(driver_id=users[2].id, date=tomorrow, time_window="15:00 准时出发", origin="河源 · 家乡镇", destination="广州 · 天河", capacity=3, note="沿途顺路接送，行李较多请提前说明。")])
        db.flush()
        demo_trip = db.scalar(select(Trip).where(Trip.driver_id == users[2].id))
        for t in db.scalars(select(Trip)):
            t.origin, t.destination = demo_region(t.origin), demo_region(t.destination)
        demo_trip.reserved = 1
        db.add(Agreement(trip_id=demo_trip.id, passenger_id=users[0].id, people=1, source="driver_offer", status="confirmed", date=tomorrow, time_window="15:00", origin=demo_trip.origin, destination=demo_trip.destination, pickup=demo_point(demo_trip.origin), dropoff=demo_point(demo_trip.destination), total_price_cents=15000, contact_shared=True))
        add_default_demands(db, users[0].id)
        db.add(Post(user_id=users[3].id, text="这几天回家的人多，大家提前把时间约好。行李多的话先和车主说一声，出发前再互相联系一下。"))
        db.commit()
        print("演示数据已创建。账号尾号 001/002/003/009/010；密码 hometown123")


if __name__ == "__main__":
    seed()

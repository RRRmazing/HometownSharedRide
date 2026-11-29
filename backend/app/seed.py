"""Explicit, repeatable classroom demo data. Never run automatically in production."""
from datetime import date, timedelta
from sqlalchemy import select
from .db import Base, engine, SessionLocal
from .models import User, Trip, DemandGroup, Occurrence, Post, today
from .security import password_hash


def seed():
    Base.metadata.create_all(engine)
    with SessionLocal() as db:
        if db.scalar(select(User).where(User.phone == "13800000001")):
            print("演示账号已存在，未修改数据。")
            return
        names = [("13800000001", "小谢", "passenger", "none"), ("13800000002", "阿林师傅", "passenger", "approved"), ("13800000003", "陈师傅", "passenger", "approved"), ("13800000009", "圈管理员", "admin", "none")]
        users = []
        for phone, name, role, status in names:
            u = User(phone=phone, name=name, role=role, driver_status=status, password=password_hash("Hometown123!"), vehicle="白色七座商务车 · 粤P · 尾号 268" if status == "approved" else "", vehicle_evidence="课堂演示车主，未进行现实身份核验" if status == "approved" else "")
            db.add(u)
            users.append(u)
        db.flush()
        tomorrow = str(today() + timedelta(days=1))
        db.add_all([Trip(driver_id=users[1].id, date=tomorrow, time_window="下午 14:00—16:00", origin="河源 · 家乡镇", destination="广州 · 大学城", capacity=4, note="走高速，可带一个行李箱；具体接人时间提前联系。"), Trip(driver_id=users[2].id, date=tomorrow, time_window="下午 15:00 左右", origin="河源 · 家乡镇", destination="广州 · 天河", capacity=3, note="沿途顺路接送，行李较多请提前说明。")])
        g = DemandGroup(owner_id=users[0].id, title="返校计划")
        db.add(g)
        db.flush()
        db.add(Occurrence(group_id=g.id, owner_id=users[0].id, date=tomorrow, time_window="下午", origin="河源 · 家乡镇", destination="广州 · 大学城", people=1, pickup="镇中心广场东门", dropoff="学校南门", visibility="all"))
        db.add(Post(user_id=users[3].id, text="欢迎回家，也祝返校顺利。这里记录出行与约定；请勿在留言中发布电话号码、住址或就医等私人信息。演示数据均为虚构。"))
        db.commit()
        print("演示数据已创建。账号尾号 001/002/003/009；密码 Hometown123!")


if __name__ == "__main__":
    seed()

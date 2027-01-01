"""One login account, independent passenger/driver business identities."""
from fastapi import HTTPException
from sqlalchemy import select
from .models import User, DriverApplicationPhoto


def same_account(first, second):
    return first.account_id == second.account_id


def forbid_self(first, second):
    if same_account(first, second):
        raise HTTPException(400, "不能与自己的另一个角色空间进行此操作")


def account_profiles(db, user):
    root = db.get(User, user.account_id)
    return [root, *db.scalars(select(User).where(User.account_owner_id == root.id))]


def role_space(db, user, role):
    # Single lock and one unique constraint serialize first-use creation and
    # approval, including requests from multiple devices. No role is overwritten.
    root = db.scalar(select(User).where(User.id == user.account_id).with_for_update().execution_options(populate_existing=True))
    if root.role == "admin":
        raise HTTPException(403, "管理员不提供角色空间切换")
    if root.blocked:
        raise HTTPException(403, "账号暂不可用")
    existing = root if root.role == role else db.scalar(select(User).where(User.account_owner_id == root.id, User.role == role))
    if existing:
        if existing.blocked:
            raise HTTPException(403, "该角色空间暂不可用")
        if role == "driver" and existing.driver_status != "approved":
            raise HTTPException(403, "请先申请成为车主，通过审核后再切换")
        return existing
    if role == "driver" and root.driver_status != "approved":
        raise HTTPException(403, "请先申请成为车主，通过审核后再切换")
    created = User(account_owner_id=root.id, phone=root.phone, name=root.name,
                   password=root.password, role=role,
                   driver_status="approved" if role == "driver" or root.driver_status == "approved" else "none",
                   vehicle=root.vehicle if role == "driver" else "",
                   vehicle_evidence=root.vehicle_evidence if role == "driver" else "")
    db.add(created)
    db.flush()
    if role == "driver":
        for photo in db.scalars(select(DriverApplicationPhoto).where(DriverApplicationPhoto.user_id == root.id)):
            db.add(DriverApplicationPhoto(user_id=created.id, kind=photo.kind, data=photo.data))
    return created

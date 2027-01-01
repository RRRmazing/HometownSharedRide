from datetime import date
from fastapi import HTTPException
from sqlalchemy import select, update
from sqlalchemy.orm import Session
from .models import User, Trip, Occurrence, Agreement, Notice, Audit, Transfer, Interest, now, today
from .security import driver, passenger
from .role_spaces import same_account, forbid_self


def get(db, model, key):
    obj = db.get(model, key)
    if obj is None:
        raise HTTPException(404, "记录不存在")
    return obj


def future(day):
    if str(day) < today().isoformat():
        raise HTTPException(400, "不能操作已过去的出行日期")


NOTICE_CATEGORIES = ("request", "change", "account", "other")


def notify(db, user_id, text, category="other"):
    if category not in NOTICE_CATEGORIES:
        raise ValueError(f"unknown notice category: {category}")
    if user_id:
        db.add(Notice(user_id=user_id, text=text, category=category))


def audit(db, actor, agreement, text):
    db.add(Audit(actor_id=actor.id, agreement_id=agreement.id if agreement else None, action=text))


def visible(occurrence, user, db):
    if occurrence.owner_id != user.id and same_account(get(db, User, occurrence.owner_id), user):
        return False
    return occurrence.owner_id == user.id or (
        user.role == "driver" and user.driver_status == "approved" and (occurrence.visibility in ("all", "drivers") or user.id in occurrence.selected_drivers))


def require_trip_owner(trip, user):
    driver(user)
    if trip.driver_id != user.id:
        raise HTTPException(403, "只能管理自己的行程")


def reserve(db, trip_id, people):
    # Conditional UPDATE takes a row lock on PostgreSQL and is atomic on SQLite.
    result = db.execute(update(Trip).where(Trip.id == trip_id, Trip.status == "open", Trip.capacity - Trip.reserved >= people).values(reserved=Trip.reserved + people, updated_at=now()))
    if result.rowcount != 1:
        raise HTTPException(409, "余座不足或行程已暂停，请重新协调")


def retire_intent(db, occurrence_id, driver_id):
    if occurrence_id:
        db.execute(update(Interest).where(Interest.occurrence_id == occurrence_id, Interest.driver_id == driver_id,
            Interest.source.in_(("driver_interest", "passenger_inquiry"))).values(source="closed"))


def confirm(db: Session, agreement_id: int, user: User, expected_price_cents=None, check_price=False):
    a = get(db, Agreement, agreement_id)
    trip = get(db, Trip, a.trip_id)
    # Serialize with trip edits before reading/using the trip fields.
    db.execute(select(Trip).where(Trip.id == trip.id).with_for_update())
    db.refresh(trip)
    db.refresh(a)
    owner = get(db, User, trip.driver_id)
    if a.passenger_id:
        forbid_self(owner, get(db, User, a.passenger_id))
    if owner.blocked or owner.role != "driver" or owner.driver_status != "approved":
        raise HTTPException(409, "车主账号暂不可承接新的乘车约定")
    if a.source == "driver_offer":
        passenger(user)
        if a.passenger_id != user.id:
            raise HTTPException(403, "承接邀请需要乘客本人同意")
    else:
        require_trip_owner(trip, user)
    if check_price and a.total_price_cents is not None and a.total_price_cents != expected_price_cents:
        raise HTTPException(409, "总价已变化，请刷新核对后重新确认")
    future(trip.date)
    if a.status == "confirmed":
        return a
    if a.status != "pending":
        raise HTTPException(409, "申请状态已变化，请刷新")
    # Lock order: trip -> occurrence -> agreement. Competing confirmations for
    # one occurrence must wait BEFORE locking their own agreement rows.
    db.execute(update(Trip).where(Trip.id == trip.id).values(updated_at=now()))
    if a.occurrence_id:
        claimed_occurrence = db.execute(update(Occurrence).where(Occurrence.id == a.occurrence_id, Occurrence.status == "open").values(status="matched"))
        if claimed_occurrence.rowcount != 1:
            raise HTTPException(409, "这次出行已约好其他车主或已取消")
    # Claim the request first, so repeat confirmations cannot deduct twice.
    claimed = db.execute(update(Agreement).where(Agreement.id == a.id, Agreement.status == "pending").values(status="confirmed", updated_at=now()))
    if claimed.rowcount != 1:
        raise HTTPException(409, "申请已处理，请刷新")
    reserve(db, trip.id, a.people)
    if a.occurrence_id:
        others = db.scalars(select(Agreement).where(Agreement.occurrence_id == a.occurrence_id, Agreement.id != a.id, Agreement.status == "pending")).all()
        for other in others:
            other.status = "withdrawn"
            notify(db, get(db, Trip, other.trip_id).driver_id, "一份待处理申请已在其他行程约好，已自动撤回。", "change")
        db.execute(update(Interest).where(Interest.occurrence_id == a.occurrence_id, Interest.driver_id != trip.driver_id,
            Interest.source.in_(("driver_interest", "passenger_inquiry"))).values(source="closed"))
    notify(db, a.passenger_id, f"已约好：{trip.date} {trip.origin} → {trip.destination}。接人时间可稍后补充。", "change")
    if user.id == a.passenger_id:
        notify(db, trip.driver_id, f"乘客已同意报价，已约好：{trip.date} {trip.origin} → {trip.destination} · {a.people} 人。", "change")
    audit(db, user, a, "车主接单" if user.id == trip.driver_id else "车主接单，乘客确认")
    db.flush()
    db.refresh(a)
    from .order_messages import event
    event(db,a,'confirmed','双方已约好，订单已生效。',user.id)
    return a


def cancel(db, a, user, reason="取消乘车约定"):
    trip = get(db, Trip, a.trip_id)
    if user.id not in (trip.driver_id, a.passenger_id):
        raise HTTPException(403, "无权变更此约定")
    if a.status in ("cancelled", "withdrawn", "rejected"):
        return
    if a.status == "completed":
        raise HTTPException(409, "已完成的乘车不能取消")
    db.execute(update(Trip).where(Trip.id == trip.id).values(updated_at=now()))
    db.refresh(a)
    if a.trip_id != trip.id:
        raise HTTPException(409, "承接行程已变化，请刷新后操作")
    if a.status in ("cancelled", "withdrawn", "rejected"):
        return
    if a.status == "completed":
        raise HTTPException(409, "已完成的乘车不能取消")
    if a.occurrence_id:
        db.execute(update(Occurrence).where(Occurrence.id == a.occurrence_id).values(status=Occurrence.status))
    old_status = a.status
    changed = db.execute(update(Agreement).where(Agreement.id == a.id, Agreement.status == old_status).values(status="cancelled", updated_at=now()))
    if changed.rowcount != 1:
        raise HTTPException(409, "状态已变化，请刷新")
    if old_status == "confirmed":
        db.execute(update(Trip).where(Trip.id == trip.id).values(reserved=Trip.reserved - a.people, updated_at=now()))
        if a.occurrence_id:
            get(db, Occurrence, a.occurrence_id).status = "open"
    for transfer in db.scalars(select(Transfer).where(Transfer.agreement_id == a.id, Transfer.status == "pending")):
        transfer.status = "cancelled"
    retire_intent(db, a.occurrence_id, trip.driver_id)
    notify(db, a.passenger_id, f"{trip.date}：{reason}，如仍需出行可继续找车。", "change")
    notify(db, trip.driver_id, f"{trip.date}：{reason}。", "change")
    who = "车主" if user.id == trip.driver_id else "乘客"
    audit(db, user, a, f"{who}取消订单")
    from .order_messages import event
    event(db,a,'cancelled',f"{who}取消了这次订单，需求已恢复找车。",user.id)

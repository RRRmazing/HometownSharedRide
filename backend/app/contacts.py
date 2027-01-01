"""Contact release is scoped to one relationship, never public profile data."""
import re
from datetime import datetime, timedelta, timezone
from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import select, update
from sqlalchemy.orm import Session
from .db import session
from .models import User, Interest, Occurrence, Agreement, Trip, ContactGrant, now
from .security import current_user
from .schemas import ContactConsent
from .services import get, today

CHINA_TIME = timezone(timedelta(hours=8))


def order_expired(item, trip=None, current=None):
    """Same rule as the client card: exact pickup time wins, otherwise the window end."""
    current = current or datetime.now(CHINA_TIME)
    window = item.time_window or (trip.time_window if trip else '') or ''
    raw = item.pickup_time or window
    times = re.findall(r'\d{1,2}:\d{2}', raw)
    day_text = item.date or (trip.date if trip else '') or ''
    try:
        day = datetime.strptime(day_text, '%Y-%m-%d').date()
        clock = datetime.strptime(times[-1].zfill(5), '%H:%M').time() if times else None
    except ValueError:
        return False
    if clock is None:
        return current.date() > day
    return current > datetime.combine(day, clock, tzinfo=CHINA_TIME)

router = APIRouter()


def parties(db, kind, record_id, user):
    if kind == 'interest':
        item = get(db, Interest, record_id)
        o = get(db, Occurrence, item.occurrence_id)
        initiator, recipient = (o.owner_id, item.driver_id) if item.source == 'passenger_inquiry' else (item.driver_id, o.owner_id)
        active = item.source in ('driver_interest','passenger_inquiry') and o.status == 'open' and (o.date_end or o.date) >= today().isoformat()
    elif kind == 'agreement':
        item = get(db, Agreement, record_id)
        trip = get(db, Trip, item.trip_id)
        if item.passenger_id is None:
            raise HTTPException(404, '没有可开放的账号联系关系')
        driver_id, passenger_id = trip.driver_id, item.passenger_id
        initiator, recipient = (driver_id, passenger_id) if item.source == 'driver_offer' else (passenger_id, driver_id)
        active = item.status in ('confirmed', 'completed') or (item.status == 'pending' and trip.status == 'open' and trip.date >= today().isoformat())
    else:
        raise HTTPException(404, '联系记录不存在')
    if user.id not in (initiator, recipient):
        raise HTTPException(404, '联系记录不存在')
    if not active:
        raise HTTPException(409, '该申请或意向已不可联系')
    other = get(db, User, recipient if user.id == initiator else initiator)
    if other.blocked:
        raise HTTPException(409, '对方账号暂不可联系')
    return item, initiator, recipient, other


@router.post('/contacts/{kind}/{record_id}/open')
def open_contact(kind: str, record_id: int, body: ContactConsent, u: User = Depends(current_user), db: Session = Depends(session)):
    # Lock the relationship before validation; withdrawal/cancel uses the same
    # row, so an opening cannot race a revoked request into exposing a number.
    model = Interest if kind == 'interest' else Agreement if kind == 'agreement' else None
    if model is None:
        raise HTTPException(404, '联系记录不存在')
    candidate = get(db, model, record_id)
    occurrence_trip_id = candidate.trip_id if kind == 'agreement' else None
    if kind == 'agreement':
        db.execute(select(Trip).where(Trip.id == candidate.trip_id).with_for_update())
    occurrence_id = candidate.occurrence_id
    if occurrence_id:
        db.execute(select(Occurrence).where(Occurrence.id == occurrence_id).with_for_update())
    db.execute(select(model).where(model.id == record_id).with_for_update())
    db.refresh(candidate)
    if kind == 'agreement' and candidate.trip_id != occurrence_trip_id:
        raise HTTPException(409, '承接行程已变化，请刷新')
    item, initiator, recipient, other = parties(db, kind, record_id, u)
    grant = db.scalar(select(ContactGrant).where(ContactGrant.kind == kind, ContactGrant.record_id == record_id))
    already_confirmed = kind == 'agreement' and item.status in ('confirmed', 'completed')
    if not already_confirmed and not item.contact_shared:
        raise HTTPException(409, '对方尚未同意开放联系方式')
    if not grant and not already_confirmed:
        if u.id != recipient:
            raise HTTPException(403, '等待接收方询问并确认开放联系方式')
        grant = ContactGrant(kind=kind, record_id=record_id, opened_by=u.id, created_at=now())
        db.add(grant)
    db.commit()
    return {'name': other.name, 'phone': (other.order_phone or other.phone) if other.show_phone else '', 'wechat': other.wechat if other.show_wechat else '', 'mutual': True}


from pydantic import BaseModel, Field
class ContactSettings(BaseModel):
    phone: str | None = Field(default=None, max_length=30)
    wechat: str = Field(default="", max_length=80)
    show_phone: bool = True
    show_wechat: bool = False

@router.put('/me/contact-settings')
def settings(body: ContactSettings, u: User = Depends(current_user), db: Session = Depends(session)):
    if body.show_wechat and not body.wechat.strip():
        raise HTTPException(400, '请填写微信号')
    if body.phone is not None:
        import re
        if (body.phone.strip() or body.show_phone) and not re.fullmatch(r"\+?[0-9][0-9 ()-]{4,29}", body.phone.strip()):
            raise HTTPException(400, '请填写有效的联系电话')
        u.order_phone = body.phone.strip()
    u.wechat, u.show_phone, u.show_wechat = body.wechat.strip(), body.show_phone, body.show_wechat
    db.commit()
    return {'ok': True}

@router.delete('/agreements/{record_id}/list-entry')
def hide_order(record_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    item = get(db, Agreement, record_id)
    trip = get(db, Trip, item.trip_id)
    if u.id not in (item.passenger_id, trip.driver_id):
        raise HTTPException(404, '订单不存在')
    if not order_expired(item, trip):
        raise HTTPException(400, '仍在有效期内的订单不能移除记录')
    db.execute(select(User).where(User.id == u.id).with_for_update())
    db.refresh(u)
    u.hidden_orders = list(set(u.hidden_orders or []) | {record_id})
    db.commit()
    return {'ok': True}

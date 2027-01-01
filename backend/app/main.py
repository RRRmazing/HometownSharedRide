import base64
import hashlib
import os
import secrets
from contextlib import asynccontextmanager
from datetime import datetime, timedelta, timezone, date as calendar_date
from fastapi import FastAPI, Depends, HTTPException
from fastapi.responses import JSONResponse, Response
from sqlalchemy import select, update, or_, delete
from sqlalchemy.exc import IntegrityError, OperationalError
from sqlalchemy.orm import Session
from .db import Base, engine, session
from .models import User, DriverApplicationPhoto, Token, Trip, DemandGroup, Occurrence, Agreement, Transfer, Notice, Vouch, Post, Audit, Interest, DriverFavorite, now, today
from .schemas import Login, Register, DriverApply, AdminReason, TripCreate, TripUpdate, TripBatchCreate, DemandCreate, DemandUpdate, Apply, Offer, Offline, Arrangement, TransferCreate, TextBody, VouchBody, NoticeRead, PushRequest, InterestQuote, ConfirmPrice
from .security import current_user, password_hash, verify, driver, passenger, admin, lock_account
from .services import get, future, notify, audit, visible, require_trip_owner, confirm, cancel, reserve
from .presenters import user_view, trip_view, occurrence_view, agreement_view
from .application_materials import PHOTO_KINDS, valid_photo
from .schemas import SwitchSpace
from .role_spaces import role_space, account_profiles, forbid_self, same_account


@asynccontextmanager
async def lifespan(app):
    if os.getenv("AUTO_CREATE_TABLES", "true").lower() == "true":
        Base.metadata.create_all(engine)
    yield


app = FastAPI(title="家乡顺风车 API", version="1.5.0", lifespan=lifespan)
from .demo_installations import installation_schema, provision
from starlette.concurrency import run_in_threadpool


@app.middleware('http')
async def isolated_demo(request, call_next):
    credential = request.headers.get('X-Demo-Installation')
    if (os.getenv('RENDER') == 'true' and not credential
            and request.url.path in ('/auth/login', '/auth/register')):
        # Public demo passwords must not unlock the original shared development DB.
        # Existing sessions remain valid; the classroom APK sends its installation capability.
        return JSONResponse(status_code=403, content={'detail':'请使用作业提交版APK，演示账号仅在独立安装空间登录'})
    if not credential or request.url.path in ('/health', '/openapi.json', '/docs', '/redoc'):
        return await call_next(request)
    try:
        schema = await run_in_threadpool(provision, credential)
    except ValueError:
        return JSONResponse(status_code=400, content={'detail':'演示空间尚未就绪或安装标识无效，请稍后重试'})
    except Exception:
        return JSONResponse(status_code=503, content={'detail':'演示空间初始化暂不可用，请稍后重试'})
    scope = installation_schema.set(schema)
    try:
        return await call_next(request)
    finally:
        installation_schema.reset(scope)
from .maps import router as maps_router
app.include_router(maps_router)
from .contacts import router as contacts_router
app.include_router(contacts_router)
from .interest_media import router as interest_media_router
app.include_router(interest_media_router)
from .conversations import router as conversations_router
app.include_router(conversations_router)
from .chat_tools import router as chat_tools_router
app.include_router(chat_tools_router)
from .intent_orders import router as intent_orders_router
app.include_router(intent_orders_router)
from .demand_routes import router as demand_routes_router
app.include_router(demand_routes_router)


@app.exception_handler(IntegrityError)
async def database_conflict(request, exc):
    return JSONResponse(status_code=409, content={"detail": "记录已存在或状态发生冲突，请刷新后核对"})


@app.exception_handler(OperationalError)
async def concurrent_conflict(request, exc):
    if getattr(exc.orig, "sqlstate", None) in ("40P01", "40001") or "database is locked" in str(exc.orig):
        return JSONResponse(status_code=409, content={"detail": "其他操作正在更新这份安排，请刷新后重试"})
    raise exc


@app.get("/health")
def health():
    return {"status": "ok", "version": "1.5.0"}


def issue_token(db, user):
    value = secrets.token_urlsafe(32)
    db.add(Token(digest=hashlib.sha256(value.encode()).hexdigest(), user_id=user.id, expires=(datetime.now(timezone.utc) + timedelta(days=7)).isoformat()))
    db.commit()
    return {"token": value, "user": user_view(user, True)}


def driver_activity(db, driver_id, today_s, upcoming_end, cutoff30, cutoff90):
    recent = len(db.scalars(select(Agreement.id).join(Trip, Agreement.trip_id == Trip.id).where(
        Trip.driver_id == driver_id, Agreement.status.in_(["confirmed", "completed"]), Agreement.updated_at >= cutoff30)).all())
    completed = len(db.scalars(select(Agreement.id).join(Trip, Agreement.trip_id == Trip.id).where(
        Trip.driver_id == driver_id, Agreement.status == "completed", Agreement.updated_at >= cutoff90)).all())
    upcoming = len(db.scalars(select(Trip.id).where(
        Trip.driver_id == driver_id, Trip.status == "open", Trip.date >= today_s, Trip.date <= upcoming_end)).all())
    score = round(100 * (0.4 * min(recent, 10) / 10 + 0.3 * min(completed, 10) / 10 + 0.3 * min(upcoming, 5) / 5), 1)
    return score, recent, completed, upcoming


@app.post("/auth/register", status_code=201)
def register(body: Register, db: Session = Depends(session)):
    # Registration always creates a passenger; any client-supplied role is ignored.
    if not body.name.strip():
        raise HTTPException(400, "称呼不能为空")
    u = User(phone=body.phone, name=body.name.strip(), password=password_hash(body.password))
    db.add(u)
    try:
        db.flush()
    except IntegrityError:
        raise HTTPException(409, "该手机号已注册")
    return issue_token(db, u)


@app.post("/auth/login")
def login(body: Login, db: Session = Depends(session)):
    u = db.scalar(select(User).where(User.phone == body.phone, User.account_owner_id.is_(None)))
    if not u or not verify(body.password, u.password):
        raise HTTPException(401, "手机号或密码不正确")
    if u.blocked:
        raise HTTPException(403, "账号暂不可用")
    if body.role == "admin" and u.role != "admin":
        raise HTTPException(403, "该手机号不是管理员账号，请选择乘客/车主标签登录")
    if body.role == "passenger_driver" and u.role == "admin":
        raise HTTPException(403, "该手机号是管理员账号，请选择管理员标签登录")
    return issue_token(db, u)


@app.post("/auth/logout")
def logout(u: User = Depends(current_user), db: Session = Depends(session)):
    # Revoke all sessions for this user, including other devices.
    ids = [profile.id for profile in account_profiles(db, u)]
    for token in db.scalars(select(Token).where(Token.user_id.in_(ids))):
        db.delete(token)
    db.commit()
    return {"ok": True}


@app.post("/auth/switch-space")
def switch_space(body: SwitchSpace, u: User = Depends(current_user), db: Session = Depends(session)):
    target = role_space(db, u, body.role)
    # Each session token is bound to one profile. Switching on another device
    # cannot change the authority of existing or in-flight requests.
    return issue_token(db, target)


@app.get("/me")
def me(u: User = Depends(current_user)):
    return user_view(u, True)


@app.put("/me/favorite-drivers/{driver_id}")
def favorite_driver(driver_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    passenger(u)
    d = get(db, User, driver_id)
    forbid_self(u, d)
    if d.role != "driver" or d.driver_status != "approved" or d.blocked:
        raise HTTPException(400, "只能收藏已通过且未停用的车主")
    if not db.scalar(select(DriverFavorite.id).where(DriverFavorite.passenger_id == u.id, DriverFavorite.driver_id == d.id)):
        db.add(DriverFavorite(passenger_id=u.id, driver_id=d.id))
        db.commit()
    return {"ok": True, "favorite": True}


@app.delete("/me/favorite-drivers/{driver_id}")
def unfavorite_driver(driver_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    passenger(u)
    item = db.scalar(select(DriverFavorite).where(DriverFavorite.passenger_id == u.id, DriverFavorite.driver_id == driver_id))
    if item:
        db.delete(item)
        db.commit()
    return {"ok": True, "favorite": False}


@app.get("/users/{user_id}")
def profile(user_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    target = get(db, User, user_id)
    rows = db.scalars(select(Vouch).where(Vouch.status == "accepted", or_(Vouch.target_id == user_id, Vouch.source_id == user_id)).order_by(Vouch.id)).all()
    vouches=[]; seen=set()
    for v in rows:
        other_id = v.source_id if v.target_id == user_id else v.target_id
        other = db.get(User, other_id)
        if other is None or other_id in seen: continue
        if v.source_id == user_id and not (other.role == "driver" and other.driver_status == "approved"): continue
        seen.add(other_id)
        vouches.append({"id": other.id, "name": other.name, "note": v.note})
    return {**user_view(target, target.id == u.id or u.role == "admin"), "contact_phone": "", "vouches": vouches}


@app.post("/drivers/apply")
def apply_driver(body: DriverApply, u: User = Depends(current_user), db: Session = Depends(session)):
    lock_account(db, u)
    passenger(u)
    if u.driver_status == "approved":
        raise HTTPException(409, "已通过准入，请联系管理员变更车辆资料")
    if {p.kind for p in body.photos} != set(PHOTO_KINDS) or len(body.photos) != len(PHOTO_KINDS):
        raise HTTPException(400, "请提交身份证、驾驶证、行驶证和车辆照片")
    decoded = {}
    for photo in body.photos:
        try:
            data = base64.b64decode(photo.data_base64, validate=True)
        except Exception:
            raise HTTPException(400, "照片格式不正确")
        if not valid_photo(data):
            raise HTTPException(400, "请上传小于 1MB 的 JPEG 或 PNG 照片")
        decoded[photo.kind] = data
    u.vehicle = body.note[:100]
    u.vehicle_evidence = body.note
    u.driver_status = "pending"
    db.execute(delete(DriverApplicationPhoto).where(DriverApplicationPhoto.user_id == u.id))
    for kind in PHOTO_KINDS:
        db.add(DriverApplicationPhoto(user_id=u.id, kind=kind, data=decoded[kind]))
    db.commit()
    return user_view(u, True)


@app.get("/drivers")
def drivers(u: User = Depends(current_user), db: Session = Depends(session)):
    return [user_view(x) for x in db.scalars(select(User).where(User.role == "driver", User.driver_status == "approved", User.blocked == False)) if not same_account(u, x)]


@app.get("/drivers/discover")
def discover_drivers(date: str = "", q: str = "", favorites_first: bool = False, u: User = Depends(current_user), db: Session = Depends(session)):
    q = q.strip()
    if date:
        try:
            chosen = calendar_date.fromisoformat(date)
        except ValueError:
            raise HTTPException(400, "日期格式不正确")
        if chosen < today():
            raise HTTPException(400, "只能筛选今天及以后的日期")
    today_s = today().isoformat()
    upcoming_end = (today() + timedelta(days=30)).isoformat()
    cutoff30 = (datetime.now(timezone.utc) - timedelta(days=30)).isoformat()
    cutoff90 = (datetime.now(timezone.utc) - timedelta(days=90)).isoformat()
    favorites = set(db.scalars(select(DriverFavorite.driver_id).where(DriverFavorite.passenger_id == u.id)).all()) if u.role == "passenger" else set()
    query = select(User).where(User.role == "driver", User.driver_status == "approved", User.blocked == False)
    if q:
        query = query.where(or_(User.name.contains(q, autoescape=True), User.vehicle.contains(q, autoescape=True)))
    rows = []
    for d in db.scalars(query).all():
        if same_account(u, d):
            continue
        future_trips = select(Trip).where(Trip.driver_id == d.id, Trip.status.in_(["open", "paused"]), Trip.date >= today_s)
        if date:
            trips = db.scalars(future_trips.where(Trip.date == date)).all()
            if not trips:
                continue
            trip_count = len(trips)
        else:
            trip_count = len(db.scalars(future_trips).all())
        score, recent, done, upcoming = driver_activity(db, d.id, today_s, upcoming_end, cutoff30, cutoff90)
        next_trip = db.scalars(select(Trip.date).where(Trip.driver_id == d.id, Trip.status.in_(["open", "paused"]), Trip.date >= today_s).order_by(Trip.date, Trip.id)).first() or ""
        rows.append({**user_view(d), "activity": score, "favorite": d.id in favorites, "next_trip_date": next_trip,
                     "trip_count": trip_count, "recent_agreements": recent, "completed_agreements": done, "upcoming_open_trips": upcoming})
    rows.sort(key=lambda row: (0 if favorites_first and row["favorite"] else 1, -row["activity"], row["next_trip_date"] or "9999-12-31", row["id"]))
    return rows


@app.get("/drivers/{driver_id}/schedule")
def driver_schedule(driver_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    d = get(db, User, driver_id)
    if d.role != "driver" or d.driver_status != "approved" or d.blocked:
        raise HTTPException(404, "车主不存在")
    today_s = today().isoformat()
    upcoming_end = (today() + timedelta(days=30)).isoformat()
    cutoff30 = (datetime.now(timezone.utc) - timedelta(days=30)).isoformat()
    cutoff90 = (datetime.now(timezone.utc) - timedelta(days=90)).isoformat()
    score, recent, done, upcoming = driver_activity(db, d.id, today_s, upcoming_end, cutoff30, cutoff90)
    favorite = db.scalar(select(DriverFavorite.id).where(DriverFavorite.passenger_id == u.id, DriverFavorite.driver_id == d.id)) is not None
    trips = db.scalars(select(Trip).where(Trip.driver_id == d.id, Trip.status.in_(["open", "paused"]), Trip.date >= today_s).order_by(Trip.date, Trip.id)).all()
    return {"driver": user_view(d), "activity": score, "favorite": favorite, "recent_agreements": recent,
            "completed_agreements": done, "upcoming_open_trips": upcoming, "trips": [trip_view(db, t) for t in trips]}


@app.post("/drivers/{user_id}/vouch")
def vouch(user_id: int, body: VouchBody, u: User = Depends(current_user), db: Session = Depends(session)):
    driver(u)
    target = get(db, User, user_id)
    if same_account(target, u):
        raise HTTPException(400, "不能向自己申请熟人认证")
    if target.role != "driver" or target.driver_status != "approved" or target.blocked:
        raise HTTPException(400, "只能申请认识已通过准入的其他车主")
    for uid in sorted({u.id, target.id}):
        db.execute(select(User).where(User.id == uid).with_for_update())
    db.refresh(u)
    driver(u)
    db.refresh(target)
    if target.blocked or u.blocked:
        raise HTTPException(409, "对方账号暂不可用")
    reverse = db.scalar(select(Vouch).where(Vouch.status == "accepted", or_(
        (Vouch.source_id == u.id) & (Vouch.target_id == user_id),
        (Vouch.source_id == user_id) & (Vouch.target_id == u.id))))
    if reverse:
        raise HTTPException(409, "你们已经是熟人")
    if db.scalar(select(Vouch.id).where(Vouch.source_id == user_id, Vouch.target_id == u.id, Vouch.status == "pending")):
        raise HTTPException(409, "对方已向你申请，请在对话列表处理")
    existing = db.scalar(select(Vouch).where(Vouch.source_id == u.id, Vouch.target_id == user_id))
    if existing:
        if existing.status == "pending":
            raise HTTPException(409, "已发送过申请，等待对方处理")
        existing.status = "pending"; existing.note = body.text
    else:
        db.add(Vouch(source_id=u.id, target_id=user_id, note=body.text, status="pending"))
    # Pending familiarity requests are actionable messages in the dialogue inbox.
    db.commit()
    return {"ok": True, "status": "pending"}


@app.get("/vouches/pending")
def pending_vouches(u: User = Depends(current_user), db: Session = Depends(session)):
    rows = db.scalars(select(Vouch).where(Vouch.target_id == u.id, Vouch.status == "pending").order_by(Vouch.id.desc())).all()
    return [{"id": v.id, "source_id": v.source_id, "source_name": get(db, User, v.source_id).name, "note": v.note} for v in rows]


@app.get("/vouches/acquaintances")
def acquaintances(u: User = Depends(current_user), db: Session = Depends(session)):
    result = []
    for v in db.scalars(select(Vouch).where(or_(Vouch.source_id == u.id, Vouch.target_id == u.id)).order_by(Vouch.id.desc())).all():
        other_id = v.target_id if v.source_id == u.id else v.source_id
        other = db.get(User, other_id)
        if other is None or other.blocked or other.role != "driver" or other.driver_status != "approved": continue
        if v.status == "accepted":
            result.append({"id": v.id, "user_id": other.id, "name": other.name, "vehicle": other.vehicle, "note": v.note, "status": "accepted"})
        elif v.status == "pending" and v.source_id == u.id:
            result.append({"id": v.id, "user_id": other.id, "name": other.name, "vehicle": other.vehicle, "note": v.note, "status": "sent"})
        elif v.status == "pending" and v.target_id == u.id:
            result.append({"id": v.id, "user_id": other.id, "name": other.name, "vehicle": other.vehicle, "note": v.note, "status": "incoming"})
    unique = {}
    for item in sorted(result, key=lambda item: item['status'] == 'accepted'):
        unique[item['user_id']] = item
    return list(unique.values())


@app.post("/vouches/{vouch_id}/accept")
def accept_vouch(vouch_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    driver(u)
    v = get(db, Vouch, vouch_id)
    if v.target_id != u.id:
        raise HTTPException(404, "熟人认证申请不存在")
    source = get(db, User, v.source_id)
    driver(source)
    if source.blocked:
        raise HTTPException(409, "对方账号暂不可用")
    changed = db.execute(update(Vouch).where(Vouch.id == v.id, Vouch.status == "pending").values(status="accepted"))
    if changed.rowcount != 1:
        raise HTTPException(409, "申请已处理")
    notify(db, v.source_id, f"{u.name} 已同意你的熟人认证申请。", "other")
    db.commit()
    return {"ok": True}


@app.post("/vouches/{vouch_id}/reject")
def reject_vouch(vouch_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    v = get(db, Vouch, vouch_id)
    if v.target_id != u.id:
        raise HTTPException(404, "熟人认证申请不存在")
    changed = db.execute(update(Vouch).where(Vouch.id == v.id, Vouch.status == "pending").values(status="rejected"))
    if changed.rowcount != 1:
        raise HTTPException(409, "申请已处理")
    notify(db, v.source_id, f"{u.name} 未接受你的熟人认证申请。", "other")
    db.commit()
    return {"ok": True}


@app.post("/vouches/{vouch_id}/ignore")
def ignore_vouch(vouch_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    v = get(db, Vouch, vouch_id)
    if v.target_id != u.id:
        raise HTTPException(404, "熟人认证申请不存在")
    changed = db.execute(update(Vouch).where(Vouch.id == v.id, Vouch.status == "pending").values(status="ignored"))
    if changed.rowcount != 1:
        raise HTTPException(409, "申请已处理")
    # Swiping away is silent; it does not tell the sender they were rejected.
    db.commit()
    return {"ok": True}


@app.get("/trips")
def trips(date: str = "", origin: str = "", destination: str = "", mine: bool = False, u: User = Depends(current_user), db: Session = Depends(session)):
    q = select(Trip)
    if mine:
        q = q.where(Trip.driver_id == u.id)
    else:
        q = q.join(User, Trip.driver_id == User.id).where(User.blocked == False, Trip.status.in_(["open", "paused"]))
        q = q.where(Trip.date >= today().isoformat())
        if u.role == "passenger":
            q = q.where(Trip.driver_id.not_in([p.id for p in account_profiles(db, u)]))
    if date:
        q = q.where(Trip.date == date)
    if origin:
        q = q.where(Trip.origin.contains(origin, autoescape=True))
    if destination:
        q = q.where(Trip.destination.contains(destination, autoescape=True))
    return [trip_view(db, x) for x in db.scalars(q.order_by(Trip.date, Trip.id))]


def validate_return_trip(db, driver_id: int, body: TripCreate, exclude_id: int | None = None):
    if body.return_of_id is None:
        return None
    target = get(db, Trip, body.return_of_id)
    if target.driver_id != driver_id or target.return_of_id is not None or target.status == "cancelled":
        raise HTTPException(409, "回程行程不合适")
    if str(body.date) < target.date:
        raise HTTPException(409, "回程日期不能早于去程日期")
    if body.origin != target.destination or body.destination != target.origin:
        raise HTTPException(409, "回程起终点需与去程互换")
    duplicate = db.scalar(select(Trip.id).where(Trip.return_of_id == target.id, Trip.id != (exclude_id or 0)).limit(1))
    if duplicate:
        raise HTTPException(409, "这趟去程已有回程")
    return target


@app.post("/trips", status_code=201)
def create_trip(body: TripCreate, u: User = Depends(current_user), db: Session = Depends(session)):
    driver(u)
    future(body.date)
    target = validate_return_trip(db, u.id, body)
    t = Trip(driver_id=u.id, **{**body.model_dump(exclude={"return_of_id"}), "date": str(body.date), "return_of_id": body.return_of_id})
    db.add(t)
    db.flush()
    if target is not None:
        if not target.group_id:
            target.group_id = target.id
        t.group_id = target.group_id or target.id
    else:
        t.group_id = t.id
    db.commit()
    return trip_view(db, t)


@app.put("/trips/{trip_id}")
def update_trip(trip_id: int, body: TripUpdate, u: User = Depends(current_user), db: Session = Depends(session)):
    t = get(db, Trip, trip_id)
    require_trip_owner(t, u)
    db.execute(select(Trip).where(Trip.id == t.id).with_for_update())
    db.refresh(t)
    if t.status == "cancelled":
        raise HTTPException(409, "已取消的行程不能编辑")
    if t.date < today().isoformat():
        raise HTTPException(409, "已过去的行程不能编辑")
    future(body.date)
    agreements = db.scalars(select(Agreement).where(Agreement.trip_id == t.id)).all()
    if any(a.status == "completed" for a in agreements):
        raise HTTPException(409, "已有完成记录的行程不能编辑")
    material_changed = (str(body.date) != t.date or body.time_window != t.time_window
                        or body.origin != t.origin or body.destination != t.destination)
    if material_changed:
        linked_return = db.scalar(select(Trip.id).where(Trip.return_of_id == t.id, Trip.id != t.id).limit(1))
        if t.return_of_id is not None or linked_return is not None:
            raise HTTPException(409, "这趟行程已与去程或回程关联，请先处理关联行程后再修改日期、时间或路线")
    if material_changed and any(a.status in ("pending", "confirmed") for a in agreements):
        raise HTTPException(409, "已有待确认或已确认的约定，请先处理乘客名单后再修改日期、时间或路线")
    if body.capacity < t.reserved:
        raise HTTPException(409, "容量不能低于已占座位数")
    t.date = str(body.date)
    t.time_window = body.time_window
    t.origin = body.origin
    t.destination = body.destination
    t.capacity = body.capacity
    t.note = body.note
    t.updated_at = now()
    db.commit()
    return trip_view(db, t)


@app.post("/trips/batch", status_code=201)
def create_trips_batch(body: TripBatchCreate, u: User = Depends(current_user), db: Session = Depends(session)):
    driver(u)
    seen = set()
    for item in body.items:
        future(item.date)
        identity = (str(item.date), item.time_window, item.origin, item.destination)
        if identity in seen:
            raise HTTPException(400, "批量行程中有重复行程，请核对日期和方向")
        seen.add(identity)
        validate_return_trip(db, u.id, item)
    created = []
    for item in body.items:
        t = Trip(driver_id=u.id, **{**item.model_dump(exclude={"return_of_id"}), "date": str(item.date), "return_of_id": item.return_of_id})
        db.add(t)
        created.append(t)
    db.flush()
    first_id = created[0].id
    for t in created:
        if t.return_of_id is None:
            t.group_id = first_id
        else:
            target = get(db, Trip, t.return_of_id)
            if not target.group_id:
                target.group_id = target.id
            t.group_id = target.group_id or target.id
    db.commit()
    return [trip_view(db, t) for t in created]


@app.get("/trips/{trip_id}/route-summary")
def route_summary(trip_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    t = get(db, Trip, trip_id)
    if get(db, User, t.driver_id).blocked and u.id != t.driver_id:
        raise HTTPException(404, "行程不可用")
    result = []
    for a in db.scalars(select(Agreement).where(Agreement.trip_id == t.id, Agreement.status == "confirmed")):
        o = get(db, Occurrence, a.occurrence_id) if a.occurrence_id else None
        result.append({"origin": o.origin if o and o.visibility == "all" else "未公开接送区域", "destination": o.destination if o and o.visibility == "all" else "", "people": a.people})
    return result


@app.post("/trips/{trip_id}/status/{status}")
def trip_status(trip_id: int, status: str, u: User = Depends(current_user), db: Session = Depends(session)):
    if status not in ("open", "paused", "cancelled"):
        raise HTTPException(400, "状态不正确")
    t = get(db, Trip, trip_id)
    require_trip_owner(t, u)
    if t.status == "cancelled":
        raise HTTPException(409, "已取消的行程不能重新开放")
    if status == "cancelled":
        # Keep the other leg of a linked round trip untouched but independent: only remove the link.
        if t.return_of_id is not None:
            t.return_of_id = None
        db.execute(update(Trip).where(Trip.return_of_id == t.id).values(return_of_id=None))
    # Lock trip against concurrent confirms before cancelling its agreements.
    db.execute(update(Trip).where(Trip.id == t.id).values(status=status, updated_at=now()))
    if status == "cancelled":
        for a in db.scalars(select(Agreement).where(Agreement.trip_id == t.id, Agreement.status.in_(["pending", "confirmed"]))):
            cancel(db, a, u, "车主取消行程")
    db.commit()
    db.refresh(t)
    return trip_view(db, t)


@app.get("/demands")
def demands(mine: bool = False, date: str = "", origin: str = "", destination: str = "", history: bool = False, u: User = Depends(current_user), db: Session = Depends(session)):
    if history and not mine:
        raise HTTPException(403, "历史需求仅本人可查看")
    q = select(Occurrence)
    if history:
        q = q.where(Occurrence.status.in_(["completed", "cancelled"]))
    else:
        q = q.where(Occurrence.removed == False)
    if mine:
        q = q.where(Occurrence.owner_id == u.id)
    else:
        q = q.where(Occurrence.status == "open", or_(Occurrence.date >= today().isoformat(), Occurrence.date_end >= today().isoformat()))
    if date:
        q = q.where(or_(Occurrence.date == date, (Occurrence.date_flexible == True) & (Occurrence.date <= date) & (Occurrence.date_end >= date)))
    if origin:
        q = q.where(Occurrence.origin.contains(origin, autoescape=True))
    if destination:
        q = q.where(Occurrence.destination.contains(destination, autoescape=True))
    return [occurrence_view(db, x, u) for x in db.scalars(q.order_by(Occurrence.date, Occurrence.id)) if visible(x, u, db)]


@app.get("/demands/{occurrence_id}")
def demand_detail(occurrence_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    """Single-demand detail: visible drivers may see the passenger's precise points."""
    o = get(db, Occurrence, occurrence_id)
    if not visible(o, u, db) or (o.removed and u.id != o.owner_id):
        raise HTTPException(404, "需求不存在")
    data = occurrence_view(db, o, u)
    if u.id == o.owner_id or (u.role == "driver" and u.driver_status == "approved"):
        data.update(pickup=o.pickup, dropoff=o.dropoff)
    return data


@app.post("/demands/{occurrence_id}/interest")
def interest(occurrence_id: int, body: InterestQuote, u: User = Depends(current_user), db: Session = Depends(session)):
    driver(u)
    o = get(db, Occurrence, occurrence_id)
    owner = get(db, User, o.owner_id)
    lock_account(db, owner)
    passenger(owner)
    db.execute(select(Occurrence).where(Occurrence.id == o.id).with_for_update())
    db.refresh(o)
    if not visible(o, u, db):
        raise HTTPException(404, "需求不存在")
    if o.owner_id == u.id or o.status != "open":
        raise HTTPException(409, "仅可对其他人的开放需求表达意向")
    future(o.date_end or o.date)
    if body.trip_id is not None:
        linked=get(db,Trip,body.trip_id)
        require_trip_owner(linked,u)
        if o.date_flexible or linked.date!=o.date or linked.status!='open':raise HTTPException(409,'请选择本次确定日期的有效行程')
    item = db.scalar(select(Interest).where(Interest.driver_id == u.id, Interest.occurrence_id == o.id))
    is_new=item is None
    if not item:
        item = Interest(driver_id=u.id, occurrence_id=o.id)
        db.add(item)
        notify(db, o.owner_id, f"{u.name} 对 {o.date} 的出行有承接意向，尚未约好，可继续找车。", "request")
    from .conversations import ensure_conversation
    if body.request_key and item.last_request_key==body.request_key:
        if item.source == "closed":
            raise HTTPException(409, "这份旧意向已经结束，请重新核对后发送")
        c=ensure_conversation(db,item,o);db.commit()
        return {"ok":True,"id":item.id,"conversation_id":c.id}
    if not is_new and (item.source=='passenger_inquiry' or item.total_price_cents!=body.total_price_cents):
        notify(db,o.owner_id,f"{u.name} 对 {o.date} 的出行有承接意向，已回复搭载报价，请查看意向和对话。","request")
    from .interest_media import replace_voices
    note_changed=item.note != body.note.strip()
    item.note = body.note.strip()
    db.flush()
    new_voices=replace_voices(db, item, body.voices)
    if body.trip_id is not None:item.trip_id=body.trip_id
    item.total_price_cents = body.total_price_cents
    item.demand_revision = o.revision
    item.contact_shared = body.share_contact
    item.source = 'driver_interest'
    from .conversations import append_intent_messages
    append_intent_messages(db,item,note_changed,new_voices)
    c=ensure_conversation(db,item,o)
    if body.request_key:item.last_request_key=body.request_key
    db.commit()
    return {"ok": True, "id": item.id, "conversation_id":c.id}


@app.get("/interests")
def interests(u: User = Depends(current_user), db: Session = Depends(session)):
    result = []
    for item in db.scalars(select(Interest).order_by(Interest.id.desc())):
        o = get(db, Occurrence, item.occurrence_id)
        if u.id in (item.driver_id, o.owner_id):
            from .models import ContactGrant
            opened = bool(db.scalar(select(ContactGrant.id).where(ContactGrant.kind == 'interest', ContactGrant.record_id == item.id)))
            recipient = item.driver_id if item.source == 'passenger_inquiry' else o.owner_id
            from .interest_media import interest_details
            result.append({**interest_details(db,item,o,u), "id": item.id, "driver_id": item.driver_id, "driver_name": get(db, User, item.driver_id).name, "passenger_name": get(db, User, o.owner_id).name, "occurrence_id": o.id, "date": o.date, "date_end": o.date_end, "date_flexible": o.date_flexible, "origin": o.origin, "destination": o.destination, "people": o.people, "status": "cancelled" if item.source == "closed" else o.status, "total_price_cents": item.total_price_cents, "stale": item.demand_revision != o.revision, "source": item.source, "can_inquire": item.source != "closed" and (opened or (u.id == recipient and item.contact_shared))})
    return result


@app.post("/interests/{interest_id}/withdraw")
def withdraw_interest(interest_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    item = get(db, Interest, interest_id)
    if item.driver_id != u.id:
        raise HTTPException(403, "只能撤回自己的意向")
    db.execute(select(Occurrence).where(Occurrence.id == item.occurrence_id).with_for_update())
    db.refresh(item)
    active_order = db.scalar(select(Agreement.id).join(Trip, Trip.id == Agreement.trip_id).where(
        Agreement.occurrence_id == item.occurrence_id, Trip.driver_id == u.id, Agreement.status == "confirmed").limit(1))
    if active_order:
        raise HTTPException(409, "乘客已经确认，请刷新后在有效订单中沟通和取消")
    from .models import InterestVoice
    db.execute(delete(InterestVoice).where(InterestVoice.interest_id==item.id))
    db.delete(item)
    db.commit()
    return {"ok": True}


@app.post('/drivers/{driver_id}/inquiries')
def inquire_future(driver_id: int, body: PushRequest, u: User = Depends(current_user), db: Session = Depends(session)):
    lock_account(db, u)
    passenger(u)
    target = get(db, User, driver_id)
    driver(target)
    o = get(db, Occurrence, body.occurrence_id)
    db.execute(select(Occurrence).where(Occurrence.id == o.id).with_for_update())
    db.refresh(o)
    if target.blocked or o.owner_id != u.id or not visible(o, target, db):
        raise HTTPException(403, '无法向该车主询问这份需求')
    if o.status != 'open' or not body.share_contact:
        raise HTTPException(409, '需开放中的需求并明确同意开放联系方式')
    future(o.date_end or o.date)
    item = db.scalar(select(Interest).where(Interest.driver_id == driver_id, Interest.occurrence_id == o.id))
    if not item:
        db.add(Interest(driver_id=driver_id, occurrence_id=o.id, source='passenger_inquiry', invited_by_passenger=True, contact_shared=True, demand_revision=o.revision))
        notify(db,driver_id,f'{u.name} 想询问未来接送安排，请查看意向。','request')
    else:
        item.invited_by_passenger = True
        if item.source == 'closed':
            item.source = 'passenger_inquiry'
            item.total_price_cents = None
            item.trip_id = None
            item.last_request_key = ''
            item.contact_shared = True
            item.demand_revision = o.revision
            notify(db,driver_id,f'{u.name} 再次邀请你查看出行需求，请重新沟通报价。','request')
    db.commit()
    return {'ok': True}


@app.get("/features")
def features():
    return {"demand_pairs": True, "ride_modes": True, "driver_workspace_v2": True}


@app.post("/demands", status_code=201)
def create_demand(body: DemandCreate, u: User = Depends(current_user), db: Session = Depends(session)):
    passenger(u)
    hash_exclude = {'request_key'}
    for field in ('source_occurrence_id', 'return_of_id'):
        if getattr(body, field) is None:
            hash_exclude.add(field)
    # Preserve old idempotency hashes for pre-mode requests when possible.
    hash_exclude = {key: True for key in hash_exclude}
    if all(item.ride_mode == 'carpool' for item in body.items):
        hash_exclude['items'] = {'__all__': {'ride_mode'}}
    payload_hash = hashlib.sha256(body.model_dump_json(exclude=hash_exclude).encode()).hexdigest()
    from .location_labels import coarse_label
    labels = {}
    for item in body.items:
        if not (item.origin.strip() or item.pickup.strip()) or not (item.destination.strip() or item.dropoff.strip()):
            raise HTTPException(400, "请选择上下车地点")
        if not item.origin:
            if item.pickup not in labels: labels[item.pickup] = coarse_label(item.pickup, "上车区域")
            item.origin = labels[item.pickup]
        if not item.destination:
            if item.dropoff not in labels: labels[item.dropoff] = coarse_label(item.dropoff, "下车区域")
            item.destination = labels[item.dropoff]
    lock_account(db, u)
    passenger(u)
    if body.request_key:
        prior = db.scalar(select(DemandGroup).where(DemandGroup.owner_id == u.id, DemandGroup.request_key == body.request_key))
        if prior:
            if prior.request_hash != payload_hash:
                raise HTTPException(409, "同一个发布请求不能更改内容，请重新核对")
            return [occurrence_view(db, x, u) for x in db.scalars(select(Occurrence).where(Occurrence.group_id == prior.id).order_by(Occurrence.id))]
    source_id = body.source_occurrence_id or body.return_of_id
    if source_id:
        if len(body.items) != 1 or (body.return_of_id and body.source_occurrence_id not in (None, body.return_of_id)):
            raise HTTPException(422, "追加出行每次只填写一趟，并使用同一来源")
        source = get(db, Occurrence, source_id)
        if source.owner_id != u.id or source.removed:
            raise HTTPException(403, "只能沿用自己的未删除需求")
        if body.return_of_id:
            if source.return_of_id is not None:
                raise HTTPException(409, "请在去程上添加回程")
            if db.scalar(select(Occurrence.id).where(Occurrence.return_of_id == source.id, Occurrence.removed == False)):
                raise HTTPException(409, "这趟已有回程，请编辑现有回程")
            if str(body.items[0].date) < source.date:
                raise HTTPException(409, "回程日期不能早于去程日期")
    if body.visibility == "selected" and not body.selected_drivers:
        raise HTTPException(400, "请选择可见车主")
    for key in body.selected_drivers:
        driver(get(db, User, key))
    group = DemandGroup(owner_id=u.id, title=body.title, request_key=body.request_key, request_hash=payload_hash)
    db.add(group)
    db.flush()
    items = []
    seen = set()
    for item in body.items:
        future(item.date)
        identity = (str(item.date), item.origin, item.destination, item.time_window)
        if identity in seen:
            raise HTTPException(400, "同组中有重复出行，请核对日期和方向")
        seen.add(identity)
        o = Occurrence(group_id=group.id, owner_id=u.id, source_occurrence_id=source_id, return_of_id=body.return_of_id, visibility=body.visibility, selected_drivers=body.selected_drivers, **{**item.model_dump(), "date": str(item.date), "date_end": str(item.date_end) if item.date_flexible else ""})
        db.add(o)
        items.append(o)
    db.commit()
    return [occurrence_view(db, x, u) for x in items]


@app.put("/demands/{occurrence_id}")
def update_demand(occurrence_id: int, body: DemandUpdate, u: User = Depends(current_user), db: Session = Depends(session)):
    passenger(u)
    from .location_labels import coarse_label
    if not (body.origin.strip() or body.pickup.strip()) or not (body.destination.strip() or body.dropoff.strip()):
        raise HTTPException(400, "请选择上下车地点")
    if not body.origin: body.origin = coarse_label(body.pickup, "上车区域")
    if not body.destination: body.destination = coarse_label(body.dropoff, "下车区域")
    lock_account(db, u)
    passenger(u)
    o = get(db, Occurrence, occurrence_id)
    if o.owner_id != u.id:
        raise HTTPException(403, "只能修改自己的需求")
    if not body.edit_places:
        body.pickup, body.dropoff = o.pickup, o.dropoff
        body.origin, body.destination = o.origin, o.destination
    if o.status != "open":
        raise HTTPException(409, "仅寻找中的需求可编辑；已约好、已完成或已取消的需求不可直接修改")
    if body.visibility == "selected" and not body.selected_drivers:
        raise HTTPException(400, "请选择可见车主")
    for key in body.selected_drivers:
        driver(get(db, User, key))
    db.execute(select(Occurrence).where(Occurrence.id == o.id).with_for_update())
    db.refresh(o)
    active = db.scalar(select(Agreement.id).where(Agreement.occurrence_id == o.id, Agreement.status.in_(["pending", "confirmed"])).limit(1))
    if active:
        raise HTTPException(409, "已有待确认或已确认的约定，请先处理约定后再修改需求")
    if o.removed:
        raise HTTPException(409, "需求已删除")
    if o.return_of_id:
        parent = get(db, Occurrence, o.return_of_id)
        if str(body.date) < parent.date:
            raise HTTPException(409, "回程日期不能早于去程日期")
    for child in db.scalars(select(Occurrence).where(Occurrence.return_of_id == o.id, Occurrence.removed == False)):
        if str(body.date) > child.date:
            raise HTTPException(409, "去程日期不能晚于已有回程日期")
    future(body.date)
    duplicate = db.scalar(select(Occurrence.id).where(
        Occurrence.owner_id == u.id, Occurrence.id != o.id,
        Occurrence.status.in_(["open", "matched"]),
        Occurrence.date == str(body.date), Occurrence.time_window == body.time_window,
        Occurrence.origin == body.origin, Occurrence.destination == body.destination,
    ).limit(1))
    if duplicate:
        raise HTTPException(409, "已有一份相同的活动需求，请核对日期和方向")
    o.date = str(body.date)
    o.time_window = body.time_window
    o.ride_mode = body.ride_mode
    o.origin = body.origin
    o.destination = body.destination
    o.people = body.people
    o.pickup = body.pickup
    o.dropoff = body.dropoff
    o.visibility = body.visibility
    o.selected_drivers = body.selected_drivers
    o.note = body.note
    o.date_flexible = body.date_flexible
    o.date_end = str(body.date_end) if body.date_flexible else ""
    o.revision += 1
    db.commit()
    return occurrence_view(db, o, u)


@app.post("/demands/{occurrence_id}/remove")
def remove_demand_pair(occurrence_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    lock_account(db, u)
    passenger(u)
    root = get(db, Occurrence, occurrence_id)
    if root.owner_id != u.id:
        raise HTTPException(403, "只能删除自己的需求")
    rows = db.scalars(select(Occurrence).where(or_(Occurrence.id == root.id, Occurrence.return_of_id == root.id)).order_by(Occurrence.id)).all()
    ids = [x.id for x in rows]
    # Same order as confirmation and transfer: trips -> occurrences -> agreements.
    active = db.scalars(select(Agreement).where(Agreement.occurrence_id.in_(ids), Agreement.status.in_(["pending", "confirmed"]))).all()
    for trip_id in sorted({a.trip_id for a in active}):
        db.execute(select(Trip).where(Trip.id == trip_id).with_for_update())
    for row in rows:
        db.execute(select(Occurrence).where(Occurrence.id == row.id).with_for_update())
    active = db.scalars(select(Agreement).where(Agreement.occurrence_id.in_(ids), Agreement.status.in_(["pending", "confirmed"])).order_by(Agreement.id)).all()
    for agreement in active:
        cancel(db, agreement, u, "乘客删除出行需求")
    for row in rows:
        db.refresh(row)
        row.removed = True
        if row.status != "completed":
            row.status = "cancelled"
    db.commit()
    return {"ok": True, "removed_ids": ids}


@app.post("/demands/{occurrence_id}/cancel")
def cancel_demand(occurrence_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    passenger(u)
    o = get(db, Occurrence, occurrence_id)
    if o.owner_id != u.id:
        raise HTTPException(403, "只能取消自己的需求")
    affected = db.scalars(select(Agreement).where(Agreement.occurrence_id == o.id, Agreement.status.in_(["pending", "confirmed"]))).all()
    for trip_id in sorted({a.trip_id for a in affected}):
        db.execute(update(Trip).where(Trip.id == trip_id).values(updated_at=now()))
    db.execute(update(Occurrence).where(Occurrence.id == o.id).values(status=Occurrence.status))
    for a in db.scalars(select(Agreement).where(Agreement.occurrence_id == o.id, Agreement.status.in_(["pending", "confirmed"]))):
        cancel(db, a, u, "乘客取消本次需求")
    o.status = "cancelled"
    db.commit()
    return {"ok": True}


@app.post("/demands/{occurrence_id}/offer", status_code=201)
def offer(occurrence_id: int, body: Offer, u: User = Depends(current_user), db: Session = Depends(session)):
    driver(u)
    o, t = get(db, Occurrence, occurrence_id), get(db, Trip, body.trip_id)
    owner = get(db, User, o.owner_id)
    lock_account(db, owner)
    passenger(owner)
    require_trip_owner(t, u)
    db.execute(select(Trip).where(Trip.id == t.id).with_for_update())
    db.refresh(t)
    future(t.date)
    if not visible(o, u, db):
        raise HTTPException(404, "需求不存在")
    if o.owner_id == u.id or o.date_flexible or o.date != t.date or o.status != "open" or t.status != "open" or t.capacity - t.reserved < o.people:
        raise HTTPException(409, "需求或行程状态不适合承接")
    quote = db.scalar(select(Interest).where(Interest.occurrence_id == o.id, Interest.driver_id == u.id))
    if quote and (quote.demand_revision != o.revision or quote.total_price_cents != body.total_price_cents):
        raise HTTPException(409, "需求或报价已变化，请重新表达意愿并核对总价")
    existing = db.scalar(select(Agreement).where(Agreement.trip_id == t.id, Agreement.occurrence_id == o.id, Agreement.status.in_(["pending", "confirmed"])))
    if existing:
        if existing.total_price_cents != body.total_price_cents:
            raise HTTPException(409, '已有待确认报价，请在该约定中调整并通知乘客')
        return agreement_view(db, existing, u)
    a = Agreement(trip_id=t.id, occurrence_id=o.id, passenger_id=o.owner_id, people=o.people, source="driver_offer", pickup=o.pickup, dropoff=o.dropoff, date=t.date, time_window=t.time_window, origin=t.origin, destination=t.destination, ride_mode=o.ride_mode, note=o.note, total_price_cents=body.total_price_cents, contact_shared=body.share_contact)
    db.add(a)
    notify(db, o.owner_id, f"{u.name} 愿意承接 {o.date} 的出行，请查看安排并决定。", "request")
    db.commit()
    return agreement_view(db, a, u)


@app.post("/trips/{trip_id}/applications", status_code=201)
def application(trip_id: int, body: Apply, u: User = Depends(current_user), db: Session = Depends(session)):
    lock_account(db, u)
    passenger(u)
    t, o = get(db, Trip, trip_id), get(db, Occurrence, body.occurrence_id)
    owner = get(db, User, t.driver_id)
    if owner.blocked or owner.role != "driver" or owner.driver_status != "approved":
        raise HTTPException(409, "目标车主账号暂不可承接")
    db.execute(select(Trip).where(Trip.id == t.id).with_for_update())
    db.refresh(t)
    if o.owner_id != u.id:
        raise HTTPException(403, "只能提交自己的出行需求")
    future(t.date)
    if t.driver_id == u.id or o.date_flexible or t.date != o.date or t.status != "open" or o.status != "open":
        raise HTTPException(409, "日期不一致、已约好或行程不可申请")
    if not visible(o, get(db, User, t.driver_id), db):
        raise HTTPException(403, "该车主不在需求可见范围内")
    a = db.scalar(select(Agreement).where(Agreement.trip_id == t.id, Agreement.occurrence_id == o.id, Agreement.status.in_(["pending", "confirmed"])))
    if not a:
        a = Agreement(trip_id=t.id, occurrence_id=o.id, passenger_id=u.id, people=o.people, source=body.source, pickup=o.pickup, dropoff=o.dropoff, date=t.date, time_window=t.time_window, origin=t.origin, destination=t.destination, ride_mode=o.ride_mode, note=o.note, contact_shared=body.share_contact)
        db.add(a)
        notify(db, t.driver_id, f"收到 {u.name} 的搭乘申请，{o.people} 人，{o.date}。", "request")
    db.flush()
    from .order_messages import event
    if a.status == "pending":
        event(db, a, "passenger_request", f"{u.name} 发来乘车请求：{o.date}，{o.people} 人。请核对后回复报价，尚未占座。", u.id)
    db.commit()
    return agreement_view(db, a, u)


@app.put('/agreements/{agreement_id}/quote')
def quote_application(agreement_id: int, body: InterestQuote, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    t = get(db, Trip, a.trip_id)
    require_trip_owner(t, u)
    if a.passenger_id is None:
        raise HTTPException(409, '线下登记不使用意愿报价')
    owner = get(db, User, a.passenger_id)
    lock_account(db, owner)
    passenger(owner)
    db.execute(select(Trip).where(Trip.id == t.id).with_for_update())
    if a.occurrence_id:
        db.execute(select(Occurrence).where(Occurrence.id == a.occurrence_id).with_for_update())
    db.execute(select(Agreement).where(Agreement.id == a.id).with_for_update())
    db.refresh(a)
    if a.trip_id != t.id or a.status != 'pending':
        raise HTTPException(409, '只可对本趟待确认申请报价')
    future(t.date)
    a.total_price_cents = body.total_price_cents
    a.contact_shared = True
    a.source = 'driver_offer'
    a.driver_ignored = False
    a.updated_at = now()
    notify(db, a.passenger_id, f'{u.name} 已给出本次总报价，请查看并决定是否乘坐。', 'request')
    from .order_messages import event
    db.flush()
    event(db, a, f"driver_quote_{a.total_price_cents}", f"车主已给出本次总报价 ¥{a.total_price_cents // 100}.{a.total_price_cents % 100:02d}，请查看并决定，尚未占座。", u.id)
    db.commit()
    return agreement_view(db, a, u)


@app.post("/trips/{trip_id}/push-requests", status_code=201)
def push_demand(trip_id: int, body: PushRequest, u: User = Depends(current_user), db: Session = Depends(session)):
    lock_account(db, u)
    passenger(u)
    t, o = get(db, Trip, trip_id), get(db, Occurrence, body.occurrence_id)
    if o.owner_id != u.id:
        raise HTTPException(403, "只能推送自己的需求")
    owner = get(db, User, t.driver_id)
    forbid_self(u, owner)
    if owner.blocked or owner.role != "driver" or owner.driver_status != "approved":
        raise HTTPException(409, "目标车主账号暂不可承接")
    db.execute(select(Trip).where(Trip.id == t.id).with_for_update())
    db.refresh(t)
    future(t.date)
    existing = db.scalar(select(Agreement).where(
        Agreement.trip_id == t.id, Agreement.occurrence_id == o.id, Agreement.status.in_(["pending", "confirmed"])))
    if existing:
        return agreement_view(db, existing, u)
    if o.status != "open" or o.date_flexible or o.date != t.date:
        raise HTTPException(409, "需求或行程状态不适合推送")
    if t.status != "open":
        raise HTTPException(409, "该行程已暂停或不可预约")
    a = Agreement(trip_id=t.id, occurrence_id=o.id, passenger_id=u.id, people=o.people, source="passenger_push", ride_mode=o.ride_mode, contact_shared=body.share_contact,
                  pickup=o.pickup, dropoff=o.dropoff, date=t.date, time_window=t.time_window, origin=t.origin, destination=t.destination, note=o.note)
    db.add(a)
    db.flush()
    notify(db, t.driver_id, f"{u.name} 想把 {o.date} {o.people} 人的需求纳入你的行程：{o.origin} → {o.destination}，请审核。", "request")
    from .order_messages import event
    event(db, a, "passenger_request", f"{u.name} 邀请你承接：{o.date}，{o.people} 人。请核对后回复报价，尚未占座。", u.id)
    db.commit()
    return agreement_view(db, a, u)


@app.post("/trips/{trip_id}/offline")
def offline(trip_id: int, body: Offline, u: User = Depends(current_user), db: Session = Depends(session)):
    t = get(db, Trip, trip_id)
    require_trip_owner(t, u)
    future(t.date)
    passenger = db.scalar(select(User).where(User.phone == body.phone, User.role == "passenger")) if body.phone else None
    if body.phone == u.phone:
        raise HTTPException(400, "不能登记自己的另一个角色空间为乘客")
    if body.phone and passenger is None and db.scalar(select(User.id).where(User.phone == body.phone)):
        raise HTTPException(403, "该账号尚未开通用户空间，不能登记为乘客")
    if passenger:
        lock_account(db, passenger)
        if passenger.role != "passenger":
            raise HTTPException(403, "该手机号属于车主或管理员，不能登记为乘客")
    # Account before trip: same order as approval / passenger work creation.
    db.execute(update(Trip).where(Trip.id == t.id).values(updated_at=now()))
    db.refresh(t)
    if passenger and same_account(passenger, u):
        raise HTTPException(400, "不能登记自己为乘客")
    occurrence = None
    if body.occurrence_id:
        occurrence = get(db, Occurrence, body.occurrence_id)
        if not passenger or occurrence.owner_id != passenger.id or occurrence.date != t.date or not visible(occurrence, u, db):
            raise HTTPException(400, "需求与乘客或日期不一致")
        if occurrence.people != body.people:
            raise HTTPException(400, "人数与原需求不一致，请先沟通")
    # Auto-link exactly matching registered requests to avoid duplicate seat deductions.
    if passenger:
        query = select(Agreement).where(Agreement.trip_id == t.id, Agreement.passenger_id == passenger.id, Agreement.status.in_(["pending", "confirmed"]))
        if occurrence:
            # Explicit demand selection must reuse its original request too.
            # Legacy unlinked registrations must be resolved before adding seats.
            query = query.where(or_(Agreement.occurrence_id == occurrence.id, Agreement.occurrence_id.is_(None)))
        pending = db.scalars(query).all()
        if len(pending) > 1:
            raise HTTPException(409, "存在多份申请，请选择具体需求补记")
        if pending:
            a = pending[0]
            if occurrence and a.occurrence_id is None:
                raise HTTPException(409, "该乘客已有未关联需求的补记，请先核对原记录，避免重复占座")
            if a.people != body.people:
                raise HTTPException(409, "人数与已有申请不一致")
            if a.source == "driver_offer" and a.status == "pending":
                a.source = "phone"
                db.flush()
            if a.status != "confirmed":
                confirm(db, a.id, u)
            db.commit()
            return agreement_view(db, a, u)
    existing = db.scalar(select(Agreement).where(Agreement.trip_id == t.id, Agreement.guest_phone == body.phone, Agreement.guest_name == body.name, Agreement.status == "confirmed")) if not body.phone else db.scalar(select(Agreement).where(Agreement.trip_id == t.id, Agreement.guest_phone == body.phone, Agreement.status == "confirmed"))
    if existing:
        if existing.people != body.people:
            raise HTTPException(409, "已登记此乘客，人数不同请先取消原记录")
        return agreement_view(db, existing, u)
    if passenger and not occurrence:
        candidates = db.scalars(select(Occurrence).where(Occurrence.owner_id == passenger.id, Occurrence.date == t.date, Occurrence.origin == t.origin, Occurrence.destination == t.destination, Occurrence.status == "open")).all()
        if len(candidates) == 1 and visible(candidates[0], u, db):
            occurrence = candidates[0]
            if occurrence.people != body.people:
                raise HTTPException(409, "人数与已有需求不一致")
    a = Agreement(trip_id=t.id, occurrence_id=occurrence.id if occurrence else None, passenger_id=passenger.id if passenger else None, guest_name=body.name, guest_phone=body.phone, people=body.people, source="phone", ride_mode=occurrence.ride_mode if occurrence else "carpool", pickup=body.pickup, dropoff=body.dropoff, note=body.note.strip(), date=t.date, time_window=t.time_window, origin=t.origin, destination=t.destination)
    db.add(a)
    db.flush()
    confirm(db, a.id, u)
    db.commit()
    return agreement_view(db, a, u)


@app.get("/agreements")
def agreements(u: User = Depends(current_user), db: Session = Depends(session)):
    q = select(Agreement).join(Trip).where(or_(Trip.driver_id == u.id, Agreement.passenger_id == u.id)).order_by(Agreement.id.desc())
    return [agreement_view(db, x, u) for x in db.scalars(q)]


@app.post("/agreements/{agreement_id}/confirm")
def accept(agreement_id: int, body: ConfirmPrice | None = None, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    if a.source != "driver_offer":
        driver(u)
    a = confirm(db, agreement_id, u, expected_price_cents=body.expected_price_cents if body else None, check_price=True)
    db.commit()
    return agreement_view(db, a, u)


@app.post("/agreements/{agreement_id}/reject")
def reject(agreement_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    trip_id = a.trip_id
    db.execute(select(Trip).where(Trip.id == trip_id).with_for_update())
    db.refresh(a)
    if a.trip_id != trip_id:
        raise HTTPException(409, "承接行程已变化，请刷新后操作")
    if a.occurrence_id:
        db.execute(select(Occurrence).where(Occurrence.id == a.occurrence_id).with_for_update())
        db.refresh(a)
    if a.source == "driver_offer":
        passenger(u)
        if a.passenger_id != u.id:
            raise HTTPException(403, "仅乘客可处理承接邀请")
    else:
        require_trip_owner(get(db, Trip, a.trip_id), u)
    result = db.execute(update(Agreement).where(Agreement.id == a.id, Agreement.status == "pending").values(status="rejected", updated_at=now()))
    if result.rowcount != 1:
        raise HTTPException(409, "申请已处理")
    from .services import retire_intent
    retire_intent(db, a.occurrence_id, get(db, Trip, a.trip_id).driver_id)
    if a.source == "driver_offer":
        notify(db, get(db, Trip, a.trip_id).driver_id, "乘客未接受本次承接邀请，未计入座位。", "change")
    else:
        notify(db, a.passenger_id, "车主未能承接本次申请，请继续寻找合适的行程。", "change")
    db.commit()
    return {"ok": True}


@app.post("/agreements/{agreement_id}/ignore")
def ignore_request(agreement_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    require_trip_owner(get(db, Trip, a.trip_id), u)
    if a.source == "driver_offer":
        raise HTTPException(409, "自己发出的意向不能忽略")
    changed = db.execute(update(Agreement).where(Agreement.id == a.id, Agreement.status == "pending", Agreement.source != "driver_offer").values(driver_ignored=True, updated_at=now()))
    if changed.rowcount != 1:
        raise HTTPException(409, "申请已处理")
    db.commit()
    return {"ok": True}


@app.post("/agreements/{agreement_id}/cancel")
def cancel_agreement(agreement_id: int, pending_only: bool = False, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    if pending_only:
        db.execute(select(Trip).where(Trip.id == a.trip_id).with_for_update())
        db.refresh(a)
        if a.status != "pending":
            raise HTTPException(409, "约定状态已变化，请刷新后在有效订单中处理")
    cancel(db, a, u)
    db.commit()
    return {"ok": True}


@app.put("/agreements/{agreement_id}/arrangement")
def arrangement(agreement_id: int, body: Arrangement, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    require_trip_owner(get(db, Trip, a.trip_id), u)
    if a.status != "confirmed":
        raise HTTPException(409, "仅可更新已约好的安排")
    for key, value in body.model_dump().items():
        setattr(a, key, value)
    a.updated_at = now()
    notify(db, a.passenger_id, f"接人安排已更新：{a.pickup_time or '时间待定'}，{a.pickup}。请查看我的安排。", "change")
    audit(db, u, a, "补充接人时间、位置及换车说明")
    db.commit()
    return agreement_view(db, a, u)


@app.post("/agreements/{agreement_id}/complete")
def complete(agreement_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    t = get(db, Trip, a.trip_id)
    require_trip_owner(t, u)
    if t.date > today().isoformat():
        raise HTTPException(409, "尚未到出行日期")
    changed = db.execute(update(Agreement).where(Agreement.id == a.id, Agreement.status == "confirmed").values(status="completed", updated_at=now()))
    if changed.rowcount != 1:
        raise HTTPException(409, "仅可完成已确认的约定")
    if a.occurrence_id:
        get(db, Occurrence, a.occurrence_id).status = "completed"
    audit(db, u, a, "完成乘车")
    db.commit()
    return {"ok": True}


@app.post("/agreements/{agreement_id}/transfer")
def transfer(agreement_id: int, body: TransferCreate, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    old, target = get(db, Trip, a.trip_id), get(db, Trip, body.target_trip_id)
    require_trip_owner(old, u)
    for trip_id in sorted({old.id, target.id}):
        db.execute(update(Trip).where(Trip.id == trip_id).values(updated_at=now()))
    db.refresh(old); db.refresh(target); db.refresh(a)
    if a.trip_id != old.id:
        raise HTTPException(409, "原订单已变化，请刷新")
    future(old.date)
    target_driver = get(db, User, target.driver_id)
    driver(target_driver)
    if a.passenger_id:
        forbid_self(target_driver, get(db, User, a.passenger_id))
    familiar = db.scalar(select(Vouch.id).where(Vouch.status == "accepted", or_(
        (Vouch.source_id == u.id) & (Vouch.target_id == target.driver_id),
        (Vouch.source_id == target.driver_id) & (Vouch.target_id == u.id))))
    if target_driver.blocked or not familiar:
        raise HTTPException(403, "只能移交给已通过熟人认证且未停用的车主")
    if a.status != "confirmed" or target.driver_id == u.id or target.date != old.date or target.status != "open":
        raise HTTPException(409, "接替行程不合适")
    if db.scalar(select(Transfer).where(Transfer.agreement_id == a.id, Transfer.status == "pending")):
        raise HTTPException(409, "已有待处理接替请求")
    tr = Transfer(agreement_id=a.id, target_trip_id=target.id, note=body.note)
    db.add(tr)
    db.flush()
    from .order_messages import event
    target_driver=get(db,User,target.driver_id)
    event(db,a,'handover_proposed',f"车主提出由【{target_driver.name}】接替，待新车主确认前，原订单继续有效。",u.id,transfer_id=tr.id)
    notify(db, target.driver_id, f"收到接替请求，{old.date}，{a.people} 人。请核对路线后确认。", "request")
    db.commit()
    return {"id": tr.id}


@app.get("/transfers")
def transfers(u: User = Depends(current_user), db: Session = Depends(session)):
    result = []
    for tr in db.scalars(select(Transfer).order_by(Transfer.id.desc())):
        a = get(db, Agreement, tr.agreement_id)
        target = get(db, Trip, tr.target_trip_id)
        old = get(db, Trip, a.trip_id)
        if u.id in (old.driver_id, target.driver_id):
            passenger_name = get(db, User, a.passenger_id).name if a.passenger_id else a.guest_name
            result.append({"id": tr.id, "agreement_id": a.id, "target_trip_id": target.id, "target_driver_id": target.driver_id, "status": tr.status, "note": tr.note, "date": target.date, "people": a.people, "origin": a.origin or old.origin, "destination": a.destination or old.destination, "passenger_name": passenger_name, "source_driver_name": get(db, User, old.driver_id).name if tr.status == "pending" else ""})
    return result


@app.post("/transfers/{transfer_id}/{action}")
def process_transfer(transfer_id: int, action: str, u: User = Depends(current_user), db: Session = Depends(session)):
    tr = get(db, Transfer, transfer_id)
    target = get(db, Trip, tr.target_trip_id)
    require_trip_owner(target, u)
    driver(u)
    if action not in ("accept", "reject"):
        raise HTTPException(400, "操作不正确")
    a = get(db, Agreement, tr.agreement_id)
    if action == "accept" and a.passenger_id:
        forbid_self(u, get(db, User, a.passenger_id))
    old = get(db, Trip, a.trip_id)
    for trip_id in sorted({old.id, target.id}):
        db.execute(update(Trip).where(Trip.id == trip_id).values(updated_at=now()))
    db.refresh(old)
    db.refresh(target)
    if action == "accept" and not db.scalar(select(Vouch.id).where(Vouch.status == "accepted", or_(
        (Vouch.source_id == old.driver_id) & (Vouch.target_id == u.id),
        (Vouch.source_id == u.id) & (Vouch.target_id == old.driver_id)))):
        raise HTTPException(403, "请先与原车主完成熟人认证")
    if a.occurrence_id:
        db.execute(update(Occurrence).where(Occurrence.id == a.occurrence_id).values(status=Occurrence.status))
    # Serialize cancellation/transfer before claiming the transfer record.
    db.execute(update(Agreement).where(Agreement.id == a.id).values(updated_at=now()))
    claimed = db.execute(update(Transfer).where(Transfer.id == tr.id, Transfer.status == "pending").values(status="accepted" if action == "accept" else "rejected"))
    if claimed.rowcount != 1:
        raise HTTPException(409, "接替请求已处理")
    if action == "accept":
        future(target.date)
        # Lock the agreement to serialize against cancellation and other transfers.
        changed = db.execute(update(Agreement).where(Agreement.id == a.id, Agreement.status == "confirmed", Agreement.trip_id == old.id).values(
            trip_id=target.id, date=target.date, time_window=target.time_window, origin=target.origin, destination=target.destination, updated_at=now()))
        if changed.rowcount != 1:
            raise HTTPException(409, "原约定已变化")
        reserve(db, target.id, a.people)
        db.execute(update(Trip).where(Trip.id == old.id).values(reserved=Trip.reserved - a.people, updated_at=now()))
        a.note = tr.note
        # Existing private visibility must permit the replacement driver.
        if a.occurrence_id and not visible(get(db, Occurrence, a.occurrence_id), u, db):
            raise HTTPException(403, "接替车主不在该需求可见范围，请乘客先另行安排")
        notify(db, a.passenger_id, f"{target.date} 承接车主变更为 {u.name}，请查看新的联系方式。{tr.note}", "change")
        audit(db, get(db, User, old.driver_id), a, f"车主转移订单给新车主#{u.id}")
        from .order_messages import event
        event(db,a,'handover_accepted',f"订单已移交给【{u.name}】，请及时联系新车主。",old.driver_id,driver_id=old.driver_id,transfer_id=tr.id)
        event(db,a,'handover_received','已接替这次订单，请及时与乘客联系。',u.id,transfer_id=tr.id)
    notify(db, old.driver_id, "接替车主已确认承接。" if action == "accept" else "对方无法接替，原约定继续有效。", "change")
    db.commit()
    return {"ok": True}


@app.get("/notices")
def notices(category: str = "", u: User = Depends(current_user), db: Session = Depends(session)):
    if category and category not in ("all", "request", "change", "account", "other"):
        raise HTTPException(400, "消息分类不正确")
    query = select(Notice).where(Notice.user_id == u.id, Notice.deleted == False)
    if category and category != "all":
        query = query.where(Notice.category == category)
    return [{"id": x.id, "text": x.text, "read": x.read, "category": x.category, "created_at": x.created_at} for x in db.scalars(query.order_by(Notice.id.desc()).limit(200))]


@app.post("/notices/read")
def read_notices(body: NoticeRead | None = None, u: User = Depends(current_user), db: Session = Depends(session)):
    statement = update(Notice).where(Notice.user_id == u.id, Notice.deleted == False)
    if body and body.category:
        statement = statement.where(Notice.category == body.category)
    db.execute(statement.values(read=True))
    db.commit()
    return {"ok": True, "category": body.category if body else None}


@app.delete("/notices/{notice_id}")
def delete_notice(notice_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    n = get(db, Notice, notice_id)
    if n.user_id != u.id:
        raise HTTPException(404, "消息不存在")
    n.deleted = True
    db.commit()
    return {"ok": True}


@app.post("/notices/{notice_id}/restore")
def restore_notice(notice_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    n = get(db, Notice, notice_id)
    if n.user_id != u.id:
        raise HTTPException(404, "消息不存在")
    n.deleted = False
    db.commit()
    return {"ok": True}


@app.get("/posts")
def posts(u: User = Depends(current_user), db: Session = Depends(session)):
    return [{"id": x.id, "name": get(db, User, x.user_id).name, "text": x.text, "created_at": x.created_at} for x in db.scalars(select(Post).where(Post.hidden == False).order_by(Post.id.desc()).limit(100))]


@app.post("/posts", status_code=201)
def post(body: TextBody, u: User = Depends(current_user), db: Session = Depends(session)):
    db.add(Post(user_id=u.id, text=body.text))
    db.commit()
    return {"ok": True}


@app.get("/admin/users")
def admin_users(u: User = Depends(current_user), db: Session = Depends(session)):
    admin(u)
    photos_by_user = {}
    for photo in db.scalars(select(DriverApplicationPhoto).order_by(DriverApplicationPhoto.id)):
        photos_by_user.setdefault(photo.user_id, []).append({"id": photo.id, "kind": photo.kind})
    return [{**user_view(x, True), "photos": photos_by_user.get(x.id, []), "vouch_count": len(db.scalars(select(Vouch).join(User, Vouch.source_id == User.id).where(Vouch.target_id == x.id, Vouch.status == "accepted", User.blocked == False, User.role == "driver", User.driver_status == "approved")).all())} for x in db.scalars(select(User).order_by(User.id))]


@app.get("/admin/users/{user_id}/photos/{photo_id}")
def admin_user_photo(user_id: int, photo_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    admin(u)
    photo = get(db, DriverApplicationPhoto, photo_id)
    if photo.user_id != user_id:
        raise HTTPException(404, "照片不存在")
    media_type = "image/png" if photo.data.startswith(b"\x89PNG\r\n\x1a\n") else "image/jpeg"
    return Response(photo.data, media_type=media_type, headers={"Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff"})


@app.post("/admin/users/{user_id}/{action}")
def admin_user(user_id: int, action: str, body: AdminReason | None = None, u: User = Depends(current_user), db: Session = Depends(session)):
    admin(u)
    target = get(db, User, user_id)
    lock_account(db, target)
    if target.id == u.id:
        raise HTTPException(400, "不能审核自己")
    reject_reason = ""
    if action == "approve":
        passenger(target)
        if target.driver_status != "pending":
            raise HTTPException(409, "没有待审核申请")
        # Admission is the administrator's decision. Familiarity is optional
        # context, never an automatic count threshold or a real-world guarantee.
        target.driver_status = "approved"
        db.flush()
        role_space(db, target, "driver")
    elif action == "reject":
        if target.role != "passenger" or target.driver_status != "pending":
            raise HTTPException(409, "只能退回待审核的车主申请，不能将车主转回乘客")
        reject_reason = (body.reason if body else "").strip() or "申请资料未通过核查"
        target.driver_status = "rejected"
    else:
        raise HTTPException(400, "操作不正确")
    notice_text = {
        "approve": "恭喜您成为准入车主",
        "reject": f"你的车主申请已被驳回，原因：{reject_reason}",
    }[action]
    notify(db, target.id, notice_text, "account")
    audit(db, u, None, f"账号 {target.id}：{action}")
    db.commit()
    return user_view(target, True)


@app.post("/admin/posts/{post_id}/hide")
def hide_post(post_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    admin(u)
    get(db, Post, post_id).hidden = True
    db.commit()
    return {"ok": True}


@app.get("/agreements/{agreement_id}/history")
def history(agreement_id: int, u: User = Depends(current_user), db: Session = Depends(session)):
    a = get(db, Agreement, agreement_id)
    t = get(db, Trip, a.trip_id)
    if u.id not in (t.driver_id, a.passenger_id) and u.role != "admin":
        former = db.scalar(select(Audit.id).where(Audit.agreement_id == a.id, Audit.actor_id == u.id).limit(1))
        if not former:
            raise HTTPException(403, "无权查看约定历史")
    from .history_text import history_text, transfer_target_id
    rows=[]; last_confirm_driver=None
    for event in db.scalars(select(Audit).where(Audit.agreement_id==a.id).order_by(Audit.id)):
        actor_id=event.actor_id; target_id=transfer_target_id(event.action); target_name=None
        if target_id is not None:
            target=db.get(User,target_id); target_name=target.name if target else None
        elif event.action=='车主转移订单给新车主' and last_confirm_driver and last_confirm_driver!=event.actor_id:
            # Legacy transfers stored the accepting (new) driver as actor; attribute the handover to the previous driver.
            actor_id=last_confirm_driver
            target=db.get(User,event.actor_id); target_name=target.name if target else None
        if event.action in ('车主接单','车主接单，乘客确认','确认乘车，计入座位'): last_confirm_driver=event.actor_id
        label=history_text(event.action,target_name)
        if label is None:continue
        actor=db.get(User,actor_id)
        name='我' if actor_id==u.id else actor.name if actor else '原用户'
        for prefix in ('车主','乘客'):
            if label.startswith(prefix):label=label[len(prefix):];break
        rows.append({"action":f"【{name}】{label}","created_at":event.created_at})
    return rows

"""Explicit additive fixtures for the local PostgreSQL classroom demo, never startup seed.
Run: DATABASE_URL=... python -m app.seed_discovery --apply
"""
import argparse
import json
from datetime import timedelta, datetime, timezone
from sqlalchemy import select, text, func
from sqlalchemy.engine import make_url
from .db import SessionLocal, engine
from .models import User, Trip, DemandGroup, Occurrence, Agreement, Post, Vouch, Audit, DriverFavorite, Notice, Interest, today
from .security import password_hash
from .demo_wording import meeting_point, SEED_MARKER
from .services import confirm

TAG = '[丰富演示v1]'
PASSWORD = 'hometown123'

def enrich(db):
    db.execute(text('SELECT pg_advisory_xact_lock(2026122807)'))
    if db.scalar(select(Audit.id).where(Audit.action == SEED_MARKER)):
        return {'already_seeded': True}
    if db.scalar(select(Post.id).where(Post.text.startswith(TAG))):
        admin_id = db.scalar(select(User.id).where(User.phone == '13800000009'))
        db.add(Audit(actor_id=admin_id, action=SEED_MARKER))
        return {'already_seeded': True}
    def required(phone, role):
        u = db.scalar(select(User).where(User.phone == phone).with_for_update())
        if not u or u.role != role or u.blocked or (role == 'driver' and u.driver_status != 'approved'):
            raise RuntimeError('Required demo account unavailable: ' + phone)
        return u
    passenger = required('13800000001', 'passenger')
    drivers = [required('13800000002', 'driver'), required('13800000003', 'driver')]
    admin = required('13800000009', 'admin')
    new_drivers = [
        ('13800000011', '周师傅', '银色五座轿车 · 车牌尾号 101', 6),
        ('13800000012', '阿莲', '蓝色新能源轿车 · 车牌尾号 202', 4),
        ('13800000013', '老黄', '灰色七座车 · 车牌尾号 303', 2),
        ('13800000014', '小何', '白色SUV · 车牌尾号 404', 0),
        ('13800000015', '阿霞', '绿色轿车 · 车牌尾号 505', 1),
        ('13800000016', '老钟', '黑色商务车 · 车牌尾号 606', 0),
    ]
    def new_account(phone, name, role, vehicle=''):
        if db.scalar(select(User.id).where(User.phone == phone)):
            raise RuntimeError('Reserved fixture phone already exists; no data changed: ' + phone)
        u = User(phone=phone, name=name, role=role, driver_status='approved' if role=='driver' else 'none', password=password_hash(PASSWORD), vehicle=vehicle,
                 vehicle_evidence='本人名下车辆，行驶证与车辆前后排照片已提交。' if role=='driver' else '')
        db.add(u); db.flush()
        return u
    for phone, name, vehicle, _ in new_drivers:
        u = new_account(phone, name, 'driver', vehicle)
        for source in drivers[:2]: db.add(Vouch(source_id=source.id, target_id=u.id, note='老乡，之前一起往返过河源和广州。'))
        db.add(Audit(actor_id=admin.id, action='建立车主资料'))
        drivers.append(u)
    guests = [new_account(f'138000001{i:02}', name, 'passenger') for i,name in enumerate(['小林','阿敏','小文','阿东','小叶','小玲'],1)]
    day = today()
    routes = [
        ('河源 · 家乡镇', '广州 · 大学城', '14:00—16:00', '村口集合，可带一个行李箱'),
        ('河源 · 东源县', '广州 · 天河', '08:30—10:00', '沿途顺路接送，请先沟通接人位置'),
        ('河源 · 紫金县', '深圳 · 龙岗', '09:00—11:00', '小件行李方便，请说明大件物品'),
        ('广州 · 大学城', '河源 · 家乡镇', '17:00—19:00', '返乡方向，学校南门附近上车'),
        ('河源 · 源城区', '惠州 · 惠城区', '13:00—15:00', '周边短途，具体时间可商量'),
        ('河源 · 龙川县', '广州 · 白云', '07:00—09:00', '提前约好，具体村口可地图选点'),
        ('河源 · 连平县', '广州 · 增城', '10:00—12:00', '行李较多请提前说明'),
        ('河源 · 和平县', '深圳 · 龙华', '15:00—17:00', '回龙华上班，沿途顺路的可以一起走'),
    ]
    all_trips = []
    by_driver = {}
    for i, driver in enumerate(drivers):
        ts=[]
        for j, offset in enumerate([1,2,3,5,7,10]):
            origin,dest,window,note=routes[(i+j//3)%len(routes)]
            status = 'paused' if (i==4 and j==1) else 'cancelled' if (i==6 and j==5) else 'open'
            t=Trip(driver_id=driver.id, date=str(day+timedelta(days=offset)), time_window=window, origin=origin,destination=dest,capacity=[4,3,4,3,6,4,3,5][i], note=note, status=status)
            db.add(t);db.flush();ts.append(t);all_trips.append(t)
        by_driver[driver.id]=ts
    def occurrence(owner, t, title, people=1, visibility='all'):
        group=DemandGroup(owner_id=owner.id, title=title);db.add(group);db.flush()
        o=Occurrence(group_id=group.id, owner_id=owner.id, date=t.date,time_window=t.time_window,origin=t.origin,destination=t.destination,people=people,visibility=visibility,selected_drivers=[t.driver_id] if visibility=='selected' else [],pickup=meeting_point(t.origin),dropoff=meeting_point(t.destination))
        db.add(o);db.flush();return o
    def agreement(t, owner, status, people=1, source='app'):
        o=occurrence(owner,t,'去'+t.destination.split(' · ')[0],people)
        a=Agreement(trip_id=t.id,occurrence_id=o.id,passenger_id=owner.id,people=people,source=source,status='pending',date=t.date,time_window=t.time_window,origin=t.origin,destination=t.destination,pickup=o.pickup,dropoff=o.dropoff,note='到集合点后电话联系，行李放后备箱就行。')
        db.add(a);db.flush()
        if status=='confirmed': confirm(db,a.id,db.get(User,t.driver_id))
        elif status=='completed':
            a.status='completed';o.status='completed';t.reserved+=people
            a.updated_at=datetime.fromisoformat(t.date+'T20:00:00+08:00').astimezone(timezone.utc).isoformat()
            db.add(Audit(actor_id=admin.id,agreement_id=a.id,action='本次乘车已完成',created_at=a.updated_at))
        return a
    # Genuine fixture history supports distinct activity scores; not an injected score.
    for i,driver in enumerate(drivers):
        history_count=[8,5]+[v[3] for v in new_drivers]
        for n in range(history_count[i]):
            r=routes[i];t=Trip(driver_id=driver.id,date=str(day-timedelta(days=n+2)),time_window=r[2],origin=r[0],destination=r[1],capacity=4,note='走高速，中途会在服务区休息一下。')
            db.add(t);db.flush();agreement(t,guests[n%len(guests)],'completed')
    for i,driver in enumerate(drivers):
        t=by_driver[driver.id][0]
        if i != 7: agreement(t,guests[i%len(guests)],'confirmed',2 if i==4 else 1)
    # Full, partial, empty and paused trips are all visible as real states.
    agreement(by_driver[drivers[2].id][0],guests[4],'confirmed',3)
    agreement(by_driver[drivers[0].id][1],passenger,'pending',source='passenger_push')
    agreement(by_driver[drivers[1].id][1],guests[5],'pending',source='driver_offer')
    agreement(by_driver[drivers[3].id][2],guests[0],'pending')
    for k,driver in enumerate(drivers[:2]):
        t=by_driver[driver.id][3]
        a=Agreement(trip_id=t.id,people=1,source='phone',status='confirmed',guest_name=['李叔','陈姨'][k],guest_phone=f'1390000090{k}',date=t.date,time_window=t.time_window,origin=t.origin,destination=t.destination,note='电话里已约好，到集合点前再联系。')
        db.add(a);t.reserved+=1
    # Small passenger has several open requests to push, including weekly return journeys.
    group=DemandGroup(owner_id=passenger.id,title='这两周的返校安排');db.add(group);db.flush()
    for offset,origin,dest in [(1,'河源 · 家乡镇','广州 · 大学城'),(5,'广州 · 大学城','河源 · 家乡镇'),(8,'河源 · 家乡镇','广州 · 大学城'),(12,'广州 · 大学城','河源 · 家乡镇')]:
        db.add(Occurrence(group_id=group.id,owner_id=passenger.id,date=str(day+timedelta(days=offset)),time_window='14:00左右',origin=origin,destination=dest,people=1,pickup=meeting_point(origin),dropoff=meeting_point(dest)))
    for i in range(3): occurrence(passenger,by_driver[drivers[i+2].id][i+2],'去'+by_driver[drivers[i+2].id][i+2].destination.split(' · ')[0],visibility=['all','drivers','selected'][i])
    for i,owner in enumerate(guests): occurrence(owner,by_driver[drivers[(i+4)%8].id][4],'这周的出行',people=2 if i%2 else 1)
    db.flush()
    o=db.scalar(select(Occurrence).where(Occurrence.group_id==group.id).order_by(Occurrence.id))
    db.add(Interest(driver_id=drivers[1].id,occurrence_id=o.id))
    for driver in [drivers[2],drivers[5]]:
        if not db.scalar(select(DriverFavorite.id).where(DriverFavorite.passenger_id==passenger.id,DriverFavorite.driver_id==driver.id)):
            db.add(DriverFavorite(passenger_id=passenger.id,driver_id=driver.id))
    db.add(Notice(user_id=passenger.id,category='other',text='有车主更新了近期行程，可以看看是否有适合你的出发时间。'))
    db.add(Post(user_id=admin.id,text='周末准备回家的，记得早点把行程发出来。车主有空座也可以更新一下，大家好提前安排。'))
    db.add(Audit(actor_id=admin.id, action=SEED_MARKER))
    db.flush()
    return {'already_seeded':False,'future_trips_added':len(all_trips),'drivers_added':6,'passengers_added':6,'start_date':str(day+timedelta(days=1)),'end_date':str(day+timedelta(days=12))}

def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--apply',action='store_true');args=parser.parse_args()
    url=make_url(str(engine.url))
    if engine.dialect.name!='postgresql' or url.host not in ('127.0.0.1','localhost') or not (url.database=='hometown_demo' or (url.database or '').startswith('test_')):
        raise SystemExit('Only explicit local demo or dedicated test PostgreSQL databases are supported')
    if not args.apply: raise SystemExit('Explicit --apply required; no records changed')
    with SessionLocal.begin() as db:
        result=enrich(db)
        result['totals']={m.__tablename__:db.scalar(select(func.count()).select_from(m)) for m in [User,Trip,Occurrence,Agreement]}
    print(json.dumps(result,ensure_ascii=False))

if __name__=='__main__': main()

"""Explicit cleanup of classroom passenger fixtures into one long and one single plan."""
import argparse,json
from datetime import timedelta,datetime,timezone
from sqlalchemy import select,func
from .db import engine,SessionLocal
from .models import User,Occurrence,DemandGroup,Agreement,Trip,Audit,today
from .services import cancel
MARK='tidy_demo:v1'

def tidy(db):
    db.execute(__import__('sqlalchemy').text('SELECT pg_advisory_xact_lock(2026122808)'))
    if db.scalar(select(Audit.id).where(Audit.action.in_([MARK,'[体验整理v1]两份计划']))): return {'already_tidy':True}
    u=db.scalar(select(User).where(User.phone=='13800000001').with_for_update())
    if not u or u.role!='passenger': raise RuntimeError('Demo passenger is not available')
    entries=db.scalars(select(Occurrence).where(Occurrence.owner_id==u.id)).all()
    groups={o.group_id:db.get(DemandGroup,o.group_id) for o in entries}
    long=next((gid for gid,g in groups.items() if '两周' in g.title),None)
    single=next((o.group_id for o in entries if o.status=='open' and '两周' not in groups[o.group_id].title),None)
    if long is None or single is None: raise RuntimeError('Expected demo plans missing; no records changed')
    extra=[o for o in entries if o.status in ('open','matched') and o.group_id not in (long,single)]
    ids=[o.id for o in extra]
    active=db.scalars(select(Agreement).where(Agreement.occurrence_id.in_(ids),Agreement.status.in_(['confirmed','pending']))).all() if ids else []
    if any(a.status=='confirmed' or a.note not in ('到集合点后电话联系，行李放后备箱就行。','[丰富演示v1]虚构约定') for a in active):
        raise RuntimeError('Extra plan has a confirmed or non-fixture pending agreement; no records changed')
    for tid in sorted({a.trip_id for a in active}): db.execute(select(Trip).where(Trip.id==tid).with_for_update())
    for o in sorted(extra,key=lambda x:x.id):
        db.execute(select(Occurrence).where(Occurrence.id==o.id).with_for_update());db.refresh(o)
        for a in active:
            if a.occurrence_id==o.id: cancel(db,a,u,'这次计划有变，先取消这趟出行')
        o.status='cancelled'
    # A dedicated completed fixture makes history reuse immediately available.
    driver=db.scalar(select(User).where(User.phone=='13800000002'))
    admin=db.scalar(select(User).where(User.phone=='13800000009'))
    day=str(today()-timedelta(days=10))
    t=Trip(driver_id=driver.id,date=day,time_window='14:00—16:00',origin='广州 · 番禺',destination='河源 · 东源',capacity=4,reserved=1,note='下午回东源，大学城附近可顺路接。')
    db.add(t);db.flush()
    g=DemandGroup(owner_id=u.id,title='回家探亲');db.add(g);db.flush()
    o=Occurrence(group_id=g.id,owner_id=u.id,date=day,time_window=t.time_window,origin=t.origin,destination=t.destination,people=1,status='completed',visibility='drivers',pickup='大学城南地铁站D口 (23.043000,113.400000)',dropoff='镇中心广场东侧便利店 (23.744000,114.700000)')
    db.add(o);db.flush()
    a=Agreement(trip_id=t.id,passenger_id=u.id,occurrence_id=o.id,people=1,status='completed',source='app',date=day,time_window=t.time_window,origin=t.origin,destination=t.destination,pickup=o.pickup,dropoff=o.dropoff,pickup_time='14:30',note='带了一个行李箱，到镇上后自己走回去。',updated_at=datetime.fromisoformat(day+'T18:00:00+08:00').astimezone(timezone.utc).isoformat())
    db.add(a);db.flush()
    db.add(Audit(actor_id=admin.id,agreement_id=a.id,action='本次乘车已完成'))
    db.add(Audit(actor_id=admin.id,action=MARK))
    return {'already_tidy':False,'kept_groups':[long,single],'archived_occurrences':ids,'cancelled_fixture_pending':[a.id for a in active],'history_agreement':a.id}

def main():
    p=argparse.ArgumentParser();p.add_argument('--apply',action='store_true');args=p.parse_args()
    url=engine.url
    if not args.apply or url.host not in ('127.0.0.1','localhost') or engine.dialect.name!='postgresql' or not (url.database=='hometown_demo' or (url.database or '').startswith('test_')): raise SystemExit('Explicit local demo/test PostgreSQL --apply required')
    with SessionLocal.begin() as db: result=tidy(db)
    print(json.dumps(result,ensure_ascii=False))
if __name__=='__main__':main()

"""Explicit single quoted order fixture; local demo only, never automatic."""
import argparse
from datetime import timedelta
from sqlalchemy import select
from sqlalchemy.engine import make_url
from .db import engine, SessionLocal
from .models import User, Trip, Agreement, Audit, today
MARKER='seed_order_contact:v1'
def seed_order(db):
    if db.scalar(select(Audit.id).where(Audit.action==MARKER)):
        return
    passenger=db.scalar(select(User).where(User.phone=='13800000001',User.account_owner_id.is_(None)).with_for_update())
    driver=db.scalar(select(User).where(User.phone=='13800000003',User.account_owner_id.is_(None)))
    if not passenger or passenger.role!='passenger' or not driver or driver.role!='driver':
        raise RuntimeError('Demo identities unavailable')
    # Hide legacy fixture rows only for this demo account; preserve all history and seats.
    passenger.hidden_orders=list(set(passenger.hidden_orders or []) | set(db.scalars(select(Agreement.id).where(Agreement.passenger_id==passenger.id))))
    day=str(today()+timedelta(days=1))
    t=Trip(driver_id=driver.id,date=day,time_window='15:00—16:00',origin='镇中心广场东门',destination='天河客运站B口',capacity=3,reserved=1,note='出发前电话联系')
    db.add(t);db.flush()
    order=Agreement(trip_id=t.id,passenger_id=passenger.id,people=1,status='confirmed',source='driver_offer',date=day,time_window=t.time_window,origin=t.origin,destination=t.destination,pickup=t.origin,dropoff=t.destination,total_price_cents=15000,contact_shared=True,note='一个普通行李箱，出发前电话联系。')
    db.add(order);db.flush()
    db.add(Audit(actor_id=passenger.id,agreement_id=order.id,action=MARKER))
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--apply',action='store_true');args=parser.parse_args()
    url=make_url(str(engine.url))
    if not args.apply or engine.dialect.name!='postgresql' or url.host not in ('localhost','127.0.0.1') or url.database!='hometown_demo':
        raise SystemExit('Requires --apply and local hometown_demo database')
    with SessionLocal.begin() as db: seed_order(db)
if __name__=='__main__': main()

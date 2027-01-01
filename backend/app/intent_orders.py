"""A dated, quoted intent can become one order; flexible dates stay nonbinding."""
from datetime import date
from fastapi import APIRouter,Depends,HTTPException
from pydantic import BaseModel,Field
from sqlalchemy import select
from sqlalchemy.orm import Session
from .db import session
from .models import User,Interest,Occurrence,Trip,Agreement,ChatMessage,now
from .security import current_user,passenger,driver,lock_account
from .services import get,future,visible,confirm
from .schemas import ConfirmPrice
from .presenters import agreement_view,occurrence_view

router=APIRouter()

@router.post('/interests/{iid}/accept')
def accept_intent(iid:int,body:ConfirmPrice,u:User=Depends(current_user),db:Session=Depends(session)):
    passenger(u);lock_account(db,u);passenger(u)
    item=get(db,Interest,iid);o=get(db,Occurrence,item.occurrence_id)
    if o.owner_id!=u.id:raise HTTPException(404,'意向不存在')
    if o.date_flexible:raise HTTPException(409,'请先确定具体出发日期')
    if item.trip_id:
        t=get(db,Trip,item.trip_id)
    else:
        candidates=list(db.scalars(select(Trip).where(Trip.driver_id==item.driver_id,Trip.date==o.date,Trip.status=='open')))
        if len(candidates)!=1:raise HTTPException(409,'请车主在意向中确定承接行程后再同意')
        t=candidates[0]
    db.execute(select(Trip).where(Trip.id==t.id).with_for_update());db.refresh(t)
    db.execute(select(Occurrence).where(Occurrence.id==o.id).with_for_update());db.refresh(o);db.refresh(item)
    owner=get(db,User,item.driver_id);driver(owner)
    if owner.blocked or t.driver_id!=item.driver_id or t.date!=o.date or t.status!='open' or not visible(o,owner,db):raise HTTPException(409,'车主行程已变化，请重新联系')
    if item.source!='driver_interest' or not item.contact_shared or item.total_price_cents is None or item.demand_revision!=o.revision:raise HTTPException(409,'请车主重新核对日期与报价')
    if body.expected_price_cents!=item.total_price_cents:raise HTTPException(409,'报价已变化，请刷新核对')
    future(o.date)
    a=db.scalar(select(Agreement).where(Agreement.occurrence_id==o.id,Agreement.trip_id==t.id,Agreement.status.in_(('pending','confirmed'))))
    if a is not None and a.status=='confirmed':return agreement_view(db,a,u)
    if o.status!='open' or o.removed:raise HTTPException(409,'这趟需求已约好或已取消')
    legacy=db.scalar(select(Agreement.id).where(Agreement.trip_id==t.id,Agreement.passenger_id==u.id,Agreement.occurrence_id.is_(None),Agreement.status.in_(('pending','confirmed'))).limit(1))
    if legacy:raise HTTPException(409,'你在这趟行程已有补记订单，请先联系车主核对，避免重复占座')
    if a is None:
        a=Agreement(trip_id=t.id,occurrence_id=o.id,passenger_id=u.id,people=o.people,pickup=o.pickup,dropoff=o.dropoff,date=t.date,time_window=t.time_window,origin=t.origin,destination=t.destination,ride_mode=o.ride_mode,note=o.note)
        db.add(a)
    a.source='driver_offer';a.total_price_cents=item.total_price_cents;a.contact_shared=True
    db.flush()
    a=confirm(db,a.id,u,expected_price_cents=body.expected_price_cents,check_price=True)
    db.commit()
    return agreement_view(db,a,u)

class ConfirmDate(BaseModel):
    date:date
    time_window:str=Field(min_length=1,max_length=50)

@router.post('/demands/{oid}/confirm-date')
def confirm_date(oid:int,body:ConfirmDate,u:User=Depends(current_user),db:Session=Depends(session)):
    if not body.time_window.strip():raise HTTPException(400,'请填写出发时间或时段')
    passenger(u);lock_account(db,u);passenger(u)
    o=db.scalar(select(Occurrence).where(Occurrence.id==oid).with_for_update())
    if o is None or o.owner_id!=u.id or o.removed:raise HTTPException(404,'需求不存在')
    if not o.date_flexible:
        if o.date==str(body.date) and o.time_window==body.time_window:return occurrence_view(db,o,u)
        raise HTTPException(409,'日期已经确定，请从我的需求修改')
    if o.status!='open' or db.scalar(select(Agreement.id).where(Agreement.occurrence_id==oid,Agreement.status.in_(('pending','confirmed'))).limit(1)):raise HTTPException(409,'请先处理这趟需求已有的约定')
    day=str(body.date);future(day)
    if not o.date<=day<=o.date_end:raise HTTPException(400,'请选择原日期范围内的一天')
    if o.return_of_id and day<get(db,Occurrence,o.return_of_id).date:raise HTTPException(409,'回程不能早于去程')
    if any(day>child.date for child in db.scalars(select(Occurrence).where(Occurrence.return_of_id==oid,Occurrence.removed==False))):raise HTTPException(409,'去程不能晚于已有回程')
    o.date=day;o.date_end='';o.date_flexible=False;o.time_window=body.time_window.strip();o.revision+=1;o.updated_at=now()
    from .conversations import ensure_conversation
    for item in db.scalars(select(Interest).where(Interest.occurrence_id==oid,Interest.source=='driver_interest',Interest.total_price_cents.is_not(None))):
        c=ensure_conversation(db,item,o)
        db.add(ChatMessage(conversation_id=c.id,sender_id=u.id,kind='order_event',text=f'用户已经确定时间：{day} · {o.time_window}。请重新核对行程和报价。',payload={'event':'date_confirmed'},request_key=f'date:{oid}:{o.revision}'))
    db.commit()
    return occurrence_view(db,o,u)

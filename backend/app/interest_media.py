"""Participant-only voice attachments, stored transactionally with the quote."""
import base64
from fastapi import APIRouter, Depends, HTTPException, Response
from sqlalchemy import select
from sqlalchemy.orm import Session
from .db import session
from .models import Interest, InterestVoice, Occurrence, User, ContactGrant
from .security import current_user
from .services import get
router = APIRouter()


def replace_voices(db, item, inputs):
    if inputs is None:
        return []
    old={v.id:v for v in db.scalars(select(InterestVoice).where(InterestVoice.interest_id==item.id))}
    keep=set(); additions=[]
    for value in inputs:
        if value.id is not None:
            if value.id not in old or value.id in keep or value.data_base64:
                raise HTTPException(400, '语音记录无效，请刷新')
            keep.add(value.id)
        else:
            try:
                data=base64.b64decode(value.data_base64,validate=True)
            except Exception:
                raise HTTPException(400, '语音格式不正确')
            if not (16<=len(data)<=1000000) or data[4:8]!=b'ftyp':
                raise HTTPException(400, '请上传一分钟以内的M4A语音')
            additions.append(InterestVoice(interest_id=item.id,data=data,duration_ms=value.duration_ms))
    for key,value in old.items():
        if key not in keep: db.delete(value)
    db.add_all(additions)
    return additions


def interest_details(db,item,o,user):
    voices=db.scalars(select(InterestVoice).where(InterestVoice.interest_id==item.id).order_by(InterestVoice.id)).all()
    other=db.get(User,item.driver_id if user.id==o.owner_id else o.owner_id)
    opened=db.scalar(select(ContactGrant.id).where(ContactGrant.kind=='interest',ContactGrant.record_id==item.id))
    shared=bool(opened) or (user.id==o.owner_id and item.source=='driver_interest' and item.contact_shared) or (user.id==item.driver_id and item.invited_by_passenger)
    shared=shared and item.source!='closed'
    return {'trip_id':item.trip_id,'note':item.note,'invited_by_passenger':item.invited_by_passenger or item.source=='passenger_inquiry',
            'time_window':o.time_window,'ride_mode':o.ride_mode,
            'voices':[{'id':v.id,'duration_ms':v.duration_ms} for v in voices],
            'contact_phone':(other.order_phone or other.phone) if shared and other.show_phone else '',
            'contact_wechat':other.wechat if shared and other.show_wechat else ''}


@router.get('/interests/{interest_id}/voices/{voice_id}')
def voice(interest_id:int,voice_id:int,u:User=Depends(current_user),db:Session=Depends(session)):
    item=get(db,Interest,interest_id);o=get(db,Occurrence,item.occurrence_id)
    if u.id not in (item.driver_id,o.owner_id):raise HTTPException(404,'语音不存在')
    value=get(db,InterestVoice,voice_id)
    if value.interest_id!=item.id:raise HTTPException(404,'语音不存在')
    return Response(value.data,media_type='audio/mp4',headers={'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff'})

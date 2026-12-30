"""Explicit, private photo/location actions inside an existing conversation."""
import base64
import struct
import time
import uuid
from typing import Literal
from fastapi import APIRouter, Depends, HTTPException, Response
from pydantic import BaseModel, Field, model_validator
from sqlalchemy import select, delete
from sqlalchemy.orm import Session
from .db import session
from .models import User, ChatMessage, ConversationLocation
from .security import current_user
from .conversations import party, message_view

router=APIRouter()
SHARE_TTL=90

def valid_jpeg(data):
    if not data.startswith(b'\xff\xd8') or not data.endswith(b'\xff\xd9'):return False
    offset=2
    while offset+4<=len(data):
        if data[offset]!=255:return False
        marker=data[offset+1];offset+=2
        if marker in (0xd8,0xd9):continue
        size=int.from_bytes(data[offset:offset+2],'big')
        if size<2 or offset+size>len(data):return False
        if marker in (0xc0,0xc1,0xc2):
            if size<8:return False
            height,width=struct.unpack('>HH',data[offset+3:offset+7])
            return 0<width<=2048 and 0<height<=2048
        offset+=size
    return False

class Attachment(BaseModel):
    kind:Literal['image','location']
    request_key:str=Field(min_length=1,max_length=80)
    image_base64:str=Field(default='',max_length=1400000)
    latitude:float|None=Field(default=None,ge=-90,le=90,allow_inf_nan=False)
    longitude:float|None=Field(default=None,ge=-180,le=180,allow_inf_nan=False)
    title:str=Field(default='',max_length=120)
    address:str=Field(default='',max_length=300)
    @model_validator(mode='after')
    def valid(self):
        if self.kind=='image' and (not self.image_base64 or self.latitude is not None or self.longitude is not None):raise ValueError('请提供一张图片')
        if self.kind=='location' and (self.image_base64 or self.latitude is None or self.longitude is None):raise ValueError('请选择位置')
        return self

@router.post('/conversations/{cid}/attachments')
def attachment(cid:int,body:Attachment,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    other=db.get(User,c.driver_id if u.id==c.passenger_id else c.passenger_id)
    if other.blocked:raise HTTPException(409,'对方账号暂不可交流')
    previous=db.scalar(select(ChatMessage).where(ChatMessage.conversation_id==cid,ChatMessage.sender_id==u.id,ChatMessage.request_key==body.request_key))
    if previous:return message_view(previous,db,u)
    data=None;payload={}
    if body.kind=='image':
        try:data=base64.b64decode(body.image_base64,validate=True)
        except Exception:raise HTTPException(400,'图片格式不正确')
        if len(data)>1000000 or not valid_jpeg(data):raise HTTPException(400,'请发送压缩后小于1MB的JPEG图片')
    else:payload={'latitude':body.latitude,'longitude':body.longitude,'title':body.title.strip() or '位置','address':body.address.strip()}
    m=ChatMessage(conversation_id=cid,sender_id=u.id,kind=body.kind,payload=payload,media_data=data,request_key=body.request_key)
    db.add(m);db.commit()
    return message_view(m,db,u)

@router.get('/conversations/{cid}/messages/{mid}/image')
def image(cid:int,mid:int,u:User=Depends(current_user),db:Session=Depends(session)):
    party(db,cid,u);m=db.get(ChatMessage,mid)
    if m is None or m.conversation_id!=cid or m.kind!='image':raise HTTPException(404,'图片不存在')
    return Response(m.media_data,media_type='image/jpeg',headers={'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff'})

class LocationPoint(BaseModel):
    latitude:float=Field(ge=-90,le=90,allow_inf_nan=False)
    longitude:float=Field(ge=-180,le=180,allow_inf_nan=False)

@router.get('/conversations/{cid}/locations')
def locations(cid:int,u:User=Depends(current_user),db:Session=Depends(session)):
    party(db,cid,u)
    return [{'user_id':row.user_id,'name':db.get(User,row.user_id).name,'latitude':row.latitude,'longitude':row.longitude,'updated_at':row.updated_at} for row in db.scalars(select(ConversationLocation).where(ConversationLocation.conversation_id==cid,ConversationLocation.updated_at>=time.time()-SHARE_TTL))]

@router.put('/conversations/{cid}/location')
def update_location(cid:int,body:LocationPoint,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    other=db.get(User,c.driver_id if u.id==c.passenger_id else c.passenger_id)
    if other.blocked:raise HTTPException(409,'对方账号暂不可交流')
    row=db.get(ConversationLocation,(cid,u.id))
    starting=row is None or row.updated_at<time.time()-SHARE_TTL
    if starting:db.add(ChatMessage(conversation_id=cid,sender_id=u.id,kind='share_event',text='我发起了位置共享',payload={'active':True},request_key='share:'+uuid.uuid4().hex))
    if row is None:
        row=ConversationLocation(conversation_id=cid,user_id=u.id);db.add(row)
    row.latitude=body.latitude;row.longitude=body.longitude;row.updated_at=time.time()
    db.commit()
    return {'ok':True,'expires_in':SHARE_TTL}

@router.delete('/conversations/{cid}/location')
def leave_location(cid:int,u:User=Depends(current_user),db:Session=Depends(session)):
    party(db,cid,u,True)
    if db.get(ConversationLocation,(cid,u.id)) is not None:db.add(ChatMessage(conversation_id=cid,sender_id=u.id,kind='share_event',text='位置共享已经结束',payload={'active':False},request_key='share-end:'+uuid.uuid4().hex))
    db.execute(delete(ConversationLocation).where(ConversationLocation.conversation_id==cid,ConversationLocation.user_id==u.id))
    db.commit()
    return {'ok':True}

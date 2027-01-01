"""Private conversations for one driver and one passenger demand."""
import base64
from fastapi import APIRouter,Depends,HTTPException,Response
from pydantic import BaseModel,Field,model_validator
from sqlalchemy import select,func
from sqlalchemy.orm import Session
from .db import session
from .models import User,Interest,Occurrence,Conversation,ChatMessage,InterestVoice,Agreement,Trip
from .security import current_user,lock_account,passenger
from .services import get,require_trip_owner
router=APIRouter()

def party(db,cid,u,lock=False):
    query=select(Conversation).where(Conversation.id==cid)
    if lock:query=query.with_for_update()
    c=db.scalar(query)
    if c is None or u.id not in (c.driver_id,c.passenger_id):raise HTTPException(404,'对话不存在')
    return c

def message_view(m,db=None,u=None):
    payload=m.payload or {}
    if m.kind=='order_event' and db is not None:
        from .order_messages import handover_payload
        payload=handover_payload(db,m,u)
    return {'kind':'voice' if m.duration_ms else m.kind,'payload':payload,'id':m.id,'sender_id':m.sender_id,'text':m.text,'duration_ms':m.duration_ms,'created_at':m.created_at,'request_key':m.request_key}

def conversation_view(db,c,u):
    o=get(db,Occurrence,c.occurrence_id);other=get(db,User,c.driver_id if u.id==c.passenger_id else c.passenger_id)
    last=db.scalar(select(ChatMessage).where(ChatMessage.conversation_id==c.id).order_by(ChatMessage.id.desc()).limit(1))
    read=c.passenger_read_id if u.id==c.passenger_id else c.driver_read_id
    unread=db.scalar(select(func.count()).select_from(ChatMessage).where(ChatMessage.conversation_id==c.id,ChatMessage.sender_id!=u.id,ChatMessage.id>read))
    i=db.get(Interest,c.interest_id) if c.interest_id else None
    order=db.scalar(select(Agreement).join(Trip,Trip.id==Agreement.trip_id).where(Agreement.occurrence_id==o.id,Trip.driver_id==c.driver_id,Agreement.passenger_id==c.passenger_id,Agreement.status.in_(('pending','confirmed','completed'))).order_by(Agreement.id.desc()))
    current_quote=i.total_price_cents if i and i.source=='driver_interest' and i.demand_revision==o.revision else None
    trip_id=order.trip_id if order else i.trip_id if i and i.source!='closed' and o.status=='open' else None
    pinned=c.driver_pinned if u.id==c.driver_id else c.passenger_pinned
    return {'pinned':pinned,'trip_id':trip_id,'date_flexible':o.date_flexible,'date_end':o.date_end,'can_confirm_date':o.date_flexible and o.status=='open' and u.id==o.owner_id,'id':c.id,'other_id':other.id,'other_name':other.name,'interest_id':c.interest_id,'occurrence_id':o.id,'date':o.date,'time_window':o.time_window,'origin':o.origin,'destination':o.destination,'people':o.people,'total_price_cents':order.total_price_cents if order else current_quote,'last_text':('[语音]' if last.duration_ms else '[图片]' if last.kind=='image' else '[位置]'+last.payload.get('title','') if last.kind=='location' else last.text) if last else '开始交流','last_id':last.id if last else 0,'unread':unread}

@router.post('/interests/{interest_id}/conversation')
def open_conversation(interest_id:int,u:User=Depends(current_user),db:Session=Depends(session)):
    item=get(db,Interest,interest_id);o=get(db,Occurrence,item.occurrence_id)
    if u.id not in (item.driver_id,o.owner_id):raise HTTPException(404,'搭载意向不存在')
    owner=get(db,User,o.owner_id);lock_account(db,owner)
    db.execute(select(Occurrence).where(Occurrence.id==o.id).with_for_update())
    item=db.scalar(select(Interest).where(Interest.id==interest_id).with_for_update().execution_options(populate_existing=True))
    if item is None:raise HTTPException(404,'搭载意向已撤回')
    other=get(db,User,item.driver_id if u.id==o.owner_id else o.owner_id)
    if other.blocked:raise HTTPException(409,'对方账号暂不可交流')
    c=ensure_conversation(db,item,o)
    db.commit()
    return conversation_view(db,c,u)

@router.post('/agreements/{agreement_id}/conversation')
def agreement_conversation(agreement_id:int,u:User=Depends(current_user),db:Session=Depends(session)):
    a=get(db,Agreement,agreement_id);t=get(db,Trip,a.trip_id)
    if u.id not in (t.driver_id,a.passenger_id):raise HTTPException(404,'订单不存在')
    if a.passenger_id is None:raise HTTPException(409,'对方尚未注册，不能发起APP内对话')
    other=get(db,User,t.driver_id if u.id==a.passenger_id else a.passenger_id)
    if other.blocked:raise HTTPException(409,'对方账号暂不可交流')
    owner=get(db,User,a.passenger_id);lock_account(db,owner)
    if a.occurrence_id is None:
        raise HTTPException(409,'这条补记订单未关联线上需求，请通过电话或微信联系')
    o=db.scalar(select(Occurrence).where(Occurrence.id==a.occurrence_id).with_for_update())
    c=db.scalar(select(Conversation).where(Conversation.driver_id==t.driver_id,Conversation.occurrence_id==o.id))
    if c is None:
        item=db.scalar(select(Interest).where(Interest.driver_id==t.driver_id,Interest.occurrence_id==o.id))
        if item is not None:c=ensure_conversation(db,item,o)
        else:
            c=Conversation(driver_id=t.driver_id,passenger_id=a.passenger_id,occurrence_id=o.id)
            db.add(c);db.flush()
    db.commit()
    return conversation_view(db,c,u)

@router.get('/conversations')
def conversations(trip_id:int|None=None,u:User=Depends(current_user),db:Session=Depends(session)):
    if trip_id is not None:require_trip_owner(get(db,Trip,trip_id),u)
    rows=db.scalars(select(Conversation).where((Conversation.driver_id==u.id)|(Conversation.passenger_id==u.id)))
    result=[]
    for c in rows:
        view=conversation_view(db,c,u)
        hidden=c.driver_hidden_id if u.id==c.driver_id else c.passenger_hidden_id
        if view['last_id']>hidden and (trip_id is None or view['trip_id']==trip_id):result.append(view)
    return sorted(result,key=lambda c:(c['pinned'],c['last_id'],c['id']),reverse=True)

class Pin(BaseModel):
    pinned:bool

@router.put('/conversations/{cid}/pin')
def pin_conversation(cid:int,body:Pin,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    if u.id==c.driver_id:c.driver_pinned=body.pinned
    else:c.passenger_pinned=body.pinned
    db.commit()
    return conversation_view(db,c,u)

@router.delete('/conversations/{cid}')
def hide_conversation(cid:int,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    last=db.scalar(select(func.max(ChatMessage.id)).where(ChatMessage.conversation_id==cid)) or 0
    if u.id==c.driver_id:c.driver_hidden_id=last
    else:c.passenger_hidden_id=last
    db.commit();return {'ok':True}

@router.post('/conversations/{cid}/restore')
def restore_conversation(cid:int,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    if u.id==c.driver_id:c.driver_hidden_id=-1
    else:c.passenger_hidden_id=-1
    db.commit();return {'ok':True}

@router.get('/conversations/{cid}/messages')
def messages(cid:int,before_id:int|None=None,u:User=Depends(current_user),db:Session=Depends(session)):
    party(db,cid,u);q=select(ChatMessage).where(ChatMessage.conversation_id==cid)
    if before_id:q=q.where(ChatMessage.id<before_id)
    rows=list(db.scalars(q.order_by(ChatMessage.id.desc()).limit(100)))
    return [message_view(m,db,u) for m in reversed(rows)]

class Read(BaseModel):
    last_id:int=Field(ge=0)
@router.post('/conversations/{cid}/read')
def read(cid:int,body:Read,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    last=db.scalar(select(func.max(ChatMessage.id)).where(ChatMessage.conversation_id==cid)) or 0
    field='driver_read_id' if u.id==c.driver_id else 'passenger_read_id'
    setattr(c,field,max(getattr(c,field),min(last,body.last_id)));db.commit();return {'ok':True}

class Send(BaseModel):
    text:str=Field(default='',max_length=1000)
    voice_base64:str=Field(default='',max_length=1400000)
    duration_ms:int=Field(default=0,ge=0,le=60000)
    request_key:str=Field(min_length=1,max_length=80)
    @model_validator(mode='after')
    def content(self):
        if bool(self.text.strip())==bool(self.voice_base64):raise ValueError('每条消息应为文字或语音')
        if self.voice_base64 and self.duration_ms<500:raise ValueError('语音太短')
        return self

@router.post('/conversations/{cid}/messages')
def send(cid:int,body:Send,u:User=Depends(current_user),db:Session=Depends(session)):
    c=party(db,cid,u,True)
    other=get(db,User,c.driver_id if u.id==c.passenger_id else c.passenger_id)
    if other.blocked:raise HTTPException(409,'对方账号暂不可交流')
    old=db.scalar(select(ChatMessage).where(ChatMessage.conversation_id==cid,ChatMessage.sender_id==u.id,ChatMessage.request_key==body.request_key))
    if old:return message_view(old)
    data=None
    if body.voice_base64:
        try:data=base64.b64decode(body.voice_base64,validate=True)
        except Exception:raise HTTPException(400,'语音格式不正确')
        if not 16<=len(data)<=1000000 or data[4:8]!=b'ftyp':raise HTTPException(400,'请发送一分钟以内的M4A语音')
    m=ChatMessage(conversation_id=cid,sender_id=u.id,text=body.text.strip(),voice_data=data,duration_ms=body.duration_ms if data else 0,request_key=body.request_key)
    db.add(m);db.commit();return message_view(m)

@router.get('/conversations/{cid}/messages/{mid}/voice')
def audio(cid:int,mid:int,u:User=Depends(current_user),db:Session=Depends(session)):
    party(db,cid,u);m=get(db,ChatMessage,mid)
    if m.conversation_id!=cid or not m.duration_ms:raise HTTPException(404,'语音不存在')
    return Response(m.voice_data,media_type='audio/mp4',headers={'Cache-Control':'private, no-store','X-Content-Type-Options':'nosniff'})


def append_intent_messages(db,item,note_changed,new_voices):
    c=db.scalar(select(Conversation).where(Conversation.driver_id==item.driver_id,Conversation.occurrence_id==item.occurrence_id).with_for_update())
    if c is None:return
    import uuid
    c.interest_id=item.id
    if note_changed and item.note.strip():db.add(ChatMessage(conversation_id=c.id,sender_id=item.driver_id,text=item.note,request_key='intent-note-'+uuid.uuid4().hex))
    db.flush()
    for v in new_voices:db.add(ChatMessage(conversation_id=c.id,sender_id=item.driver_id,voice_data=v.data,duration_ms=v.duration_ms,request_key=f'intent-voice-{v.id}'))

def ensure_conversation(db,item,o):
    db.flush()
    c=db.scalar(select(Conversation).where(Conversation.driver_id==item.driver_id,Conversation.occurrence_id==o.id))
    if c is None:
        c=Conversation(driver_id=item.driver_id,passenger_id=o.owner_id,occurrence_id=o.id,interest_id=item.id);db.add(c);db.flush()
        if item.note.strip():db.add(ChatMessage(conversation_id=c.id,sender_id=item.driver_id,text=item.note,request_key='intent-note'))
        for v in db.scalars(select(InterestVoice).where(InterestVoice.interest_id==item.id).order_by(InterestVoice.id)):
            db.add(ChatMessage(conversation_id=c.id,sender_id=item.driver_id,voice_data=v.data,duration_ms=v.duration_ms,request_key=f'intent-voice-{v.id}'))
    elif c.interest_id!=item.id:c.interest_id=item.id
    return c

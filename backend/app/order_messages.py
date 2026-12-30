"""Business events use private human conversations, never synthetic inboxes."""
from sqlalchemy import select
from .models import Conversation, ChatMessage, Interest, Trip, User

def order_conversation(db,a,driver_id=None):
    driver_id=driver_id or db.get(Trip,a.trip_id).driver_id
    # Conversations belong to a demand, not merely a pair of people. Offline
    # orders without a demand use order notices; never borrow another thread.
    if a.passenger_id is None or a.occurrence_id is None:return None
    query=select(Conversation).where(Conversation.driver_id==driver_id,Conversation.passenger_id==a.passenger_id)
    if a.occurrence_id:query=query.where(Conversation.occurrence_id==a.occurrence_id)
    c=db.scalar(query.order_by(Conversation.id.desc()))
    if c is None and a.occurrence_id:
        from .conversations import ensure_conversation
        from .models import Occurrence
        interest=db.scalar(select(Interest).where(Interest.driver_id==driver_id,Interest.occurrence_id==a.occurrence_id))
        if interest is not None:c=ensure_conversation(db,interest,db.get(Occurrence,a.occurrence_id))
        else:
            c=Conversation(driver_id=driver_id,passenger_id=a.passenger_id,occurrence_id=a.occurrence_id)
            db.add(c);db.flush()
    return c

def event(db,a,event_type,text,actor_id,driver_id=None,transfer_id=None):
    c=order_conversation(db,a,driver_id)
    if c is None:return
    key=f'order:{a.id}:{event_type}:{transfer_id or 0}'
    if db.scalar(select(ChatMessage.id).where(ChatMessage.conversation_id==c.id,ChatMessage.sender_id==actor_id,ChatMessage.request_key==key)):return
    db.add(ChatMessage(conversation_id=c.id,sender_id=actor_id,kind='order_event',text=text,request_key=key,payload={'agreement_id':a.id,'event':event_type,'transfer_id':transfer_id}))

def handover_payload(db,m,u):
    from .models import Transfer,Agreement
    payload=dict(m.payload or {})
    tr=db.get(Transfer,payload.get('transfer_id')) if payload.get('transfer_id') else None
    if tr is None:return payload
    a=db.get(Agreement,tr.agreement_id);trip=db.get(Trip,tr.target_trip_id);driver=db.get(User,trip.driver_id)
    payload.update(transfer_status=tr.status,new_driver_id=driver.id,new_driver_name=driver.name)
    # Only the passenger in the currently transferred order sees selected contacts.
    current=tr.status=='accepted' and a.trip_id==trip.id and a.status in ('confirmed','completed')
    if current and u.id==a.passenger_id:
        payload.update(contact_phone=(driver.order_phone or driver.phone) if driver.show_phone else '',contact_wechat=driver.wechat if driver.show_wechat else '')
        c=db.scalar(select(Conversation).where(Conversation.driver_id==driver.id,Conversation.passenger_id==a.passenger_id,Conversation.occurrence_id==a.occurrence_id)) if a.occurrence_id else None
        if c:payload['conversation_id']=c.id
    return payload

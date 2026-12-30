from conftest import familiar
import base64
import time
from sqlalchemy import select
from conftest import trip,demand,apply
from test_conversations import quoted
from app.models import ConversationLocation,Agreement,Trip

def test_private_attachments_location_join_leave_and_expiry(setup):
    s=setup;c,h=s['client'],s['headers'];_,iid=quoted(s,voices=0)
    cid=c.post(f'/interests/{iid}/conversation',headers=h[1]).json()['id']
    path=f'/conversations/{cid}'
    point={'kind':'location','request_key':'place1','latitude':23.1,'longitude':113.2,'title':'广场东门','address':'路口旁'}
    r=c.post(path+'/attachments',headers=h[1],json=point);assert r.status_code==200,r.text
    assert r.json()['payload']['latitude']==23.1
    assert c.post(path+'/attachments',headers=h[1],json=point).json()['id']==r.json()['id']
    assert c.get(path+'/messages',headers=h[2]).status_code==404
    assert c.put(path+'/location',headers=h[2],json={'latitude':23,'longitude':113}).status_code==404
    assert c.put(path+'/location',headers=h[1],json={'latitude':91,'longitude':113}).status_code==422
    for user in (1,3):assert c.put(path+'/location',headers=h[user],json={'latitude':23,'longitude':113}).status_code==200
    assert {row['user_id'] for row in c.get(path+'/locations',headers=h[1]).json()}=={1,3}
    assert c.delete(path+'/location',headers=h[1]).status_code==200
    assert [row['user_id'] for row in c.get(path+'/locations',headers=h[3]).json()]==[3]
    with s['factory']() as db:
        db.get(ConversationLocation,(cid,3)).updated_at=time.time()-100
        db.commit()
    assert c.get(path+'/locations',headers=h[1]).json()==[]
    bad={'kind':'image','request_key':'badimage','image_base64':base64.b64encode(b'not jpeg').decode()}
    assert c.post(path+'/attachments',headers=h[1],json=bad).status_code==400
    # Small JPEG frame header; the server bounds declared dimensions before delivery.
    jpeg=b'\xff\xd8\xff\xc0\x00\x11\x08\x00\x01\x00\x01'+b'\x00'*10+b'\xff\xd9'
    body={'kind':'image','request_key':'photo','image_base64':base64.b64encode(jpeg).decode()}
    photo=c.post(path+'/attachments',headers=h[3],json=body);assert photo.status_code==200,photo.text
    image=path+f"/messages/{photo.json()['id']}/image"
    assert c.get(image,headers=h[1]).content==jpeg
    assert c.get(image,headers=h[2]).status_code==404
    assert c.get(path+'/messages',headers=h[1]).json()[-1]['kind']=='image'

def test_order_messages_match_visibility_transfer_and_restore(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];t1=trip(s);t2=trip(s,4)
    aid=apply(s,t1,oid)
    assert c.post(f'/agreements/{aid}/confirm',headers=h[3],json={'expected_price_cents':12000}).status_code==200
    assert all(row['id']!=oid for row in c.get('/demands',headers=h[4]).json())
    assert next(row for row in c.get('/demands?mine=true',headers=h[1]).json() if row['id']==oid)['status']=='matched'
    cid=c.post(f'/agreements/{aid}/conversation',headers=h[1]).json()['id']
    assert c.get(f'/conversations/{cid}/messages',headers=h[1]).json()[-1]['payload']['event']=='confirmed'
    familiar(s)
    tr=c.post(f'/agreements/{aid}/transfer',headers=h[3],json={'target_trip_id':t2}).json()['id']
    card=c.get(f'/conversations/{cid}/messages',headers=h[1]).json()[-1]
    assert card['payload']['transfer_status']=='pending' and not card['payload'].get('contact_phone')
    with s['factory']() as db:assert db.get(Agreement,aid).trip_id==t1
    assert c.post(f'/transfers/{tr}/accept',headers=h[4]).status_code==200
    card=c.get(f'/conversations/{cid}/messages',headers=h[1]).json()[-1]
    assert card['payload']['transfer_status']=='accepted' and card['payload']['new_driver_id']==4
    new_cid=card['payload']['conversation_id'];assert new_cid!=cid
    assert c.get(f'/conversations/{new_cid}/messages',headers=h[3]).status_code==404
    assert c.post(f'/agreements/{aid}/cancel',headers=h[4]).status_code==200
    assert any(row['id']==oid for row in c.get('/demands',headers=h[3]).json())
    with s['factory']() as db:assert db.get(Trip,t1).reserved==db.get(Trip,t2).reserved==0

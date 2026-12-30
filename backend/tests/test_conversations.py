import base64
from concurrent.futures import ThreadPoolExecutor
from conftest import demand
VOICE=base64.b64encode(b'\x00\x00\x00\x18ftypM4A '+b'\x00'*16).decode()
def quoted(s,note='可以顺路接你',voices=2):
    c,h=s['client'],s['headers'];oid=demand(s)[0]['id']
    r=c.post(f'/demands/{oid}/interest',headers=h[3],json={'total_price_cents':13800,'share_contact':True,'note':note,'voices':[{'data_base64':VOICE,'duration_ms':1000} for _ in range(voices)]})
    assert r.status_code==200,r.text
    return oid,r.json()['id']
def test_private_notes_voice_chat_history_and_withdrawal(setup):
    s=setup;c,h=s['client'],s['headers'];oid,iid=quoted(s)
    row=c.get('/interests',headers=h[1]).json()[0]
    assert row['note']=='可以顺路接你' and len(row['voices'])==2 and row['total_price_cents']==13800
    assert row['contact_phone']=='13800000003'
    assert not c.get('/interests',headers=h[2]).json()
    vid=row['voices'][0]['id'];path=f'/interests/{iid}/voices/{vid}'
    assert c.get(path,headers=h[2]).status_code==404
    assert c.get(path,headers=h[1]).content==base64.b64decode(VOICE)
    for who in (2,4,5):assert c.post(f'/interests/{iid}/conversation',headers=h[who]).status_code==404
    first=c.post(f'/interests/{iid}/conversation',headers=h[1]);assert first.status_code==200,first.text
    cid=first.json()['id']
    assert c.post(f'/interests/{iid}/conversation',headers=h[3]).json()['id']==cid
    rows=c.get(f'/conversations/{cid}/messages',headers=h[1]).json()
    assert len(rows)==3 and rows[0]['text']=='可以顺路接你'
    assert c.get('/conversations',headers=h[1]).json()[0]['unread']==3
    assert c.get(f'/conversations/{cid}/messages',headers=h[2]).status_code==404
    audio=f"/conversations/{cid}/messages/{rows[1]['id']}/voice"
    assert c.get(audio,headers=h[5]).status_code==404
    assert c.get(audio,headers=h[1]).content==base64.b64decode(VOICE)
    assert c.post(f'/conversations/{cid}/read',headers=h[1],json={'last_id':rows[-1]['id']}).status_code==200
    assert c.get('/conversations',headers=h[1]).json()[0]['unread']==0
    assert c.post(f'/interests/{iid}/withdraw',headers=h[3]).status_code==200
    assert c.get(path,headers=h[1]).status_code==404
    assert c.get(audio,headers=h[1]).status_code==200
    assert len(c.get(f'/conversations/{cid}/messages',headers=h[1]).json())==3

def test_chat_retry_concurrent_idempotence_and_validation(setup):
    s=setup;c,h=s['client'],s['headers'];oid,iid=quoted(s,note='',voices=0)
    cid=c.post(f'/interests/{iid}/conversation',headers=h[3]).json()['id'];path=f'/conversations/{cid}/messages'
    body={'text':'大概几点出发？','request_key':'same-message'}
    with ThreadPoolExecutor(max_workers=2) as pool:result=list(pool.map(lambda _:c.post(path,headers=h[1],json=body),range(2)))
    assert all(r.status_code==200 for r in result)
    assert result[0].json()['id']==result[1].json()['id']
    assert c.post(path,headers=h[2],json=body).status_code==404
    assert c.post(path,headers=h[1],json={'text':' ','request_key':'blank'}).status_code==422
    assert c.post(path,headers=h[1],json={'text':'字'*1001,'request_key':'long'}).status_code==422
    assert c.post(path,headers=h[3],json={'voice_base64':'bad!','duration_ms':1000,'request_key':'bad'}).status_code==400
    voice=c.post(path,headers=h[3],json={'voice_base64':VOICE,'duration_ms':1000,'request_key':'voice1'});assert voice.status_code==200
    assert len(c.get(path,headers=h[1]).json())==2
    assert c.get('/conversations',headers=h[1]).json()[0]['last_text']=='[语音]'

def test_intent_limits_and_invitation_retained_after_driver_reply(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];path=f'/demands/{oid}/interest'
    body={'total_price_cents':14900,'share_contact':True,'note':'字'*80,'voices':[]}
    assert c.post(path,headers=h[3],json={**body,'note':'字'*81}).status_code==422
    assert c.post(path,headers=h[3],json={**body,'voices':[{'data_base64':VOICE,'duration_ms':1000}]*6}).status_code==422
    assert c.post('/drivers/3/inquiries',headers=h[1],json={'occurrence_id':oid,'share_contact':True}).status_code==200
    assert c.post(path,headers=h[3],json=body).status_code==200
    row=c.get('/interests',headers=h[1]).json()[0]
    assert row['source']=='driver_interest' and row['invited_by_passenger'] and len(row['note'])==80
    assert any(n['category']=='request' and '搭载报价' in n['text'] for n in c.get('/notices',headers=h[1]).json())
    cid=c.post(f"/interests/{row['id']}/conversation",headers=h[1]).json()['id']
    assert c.post(path,headers=h[3],json={**body,'note':'更新接送说明','voices':[{'data_base64':VOICE,'duration_ms':1000}]}).status_code==200
    assert len(c.get(f'/conversations/{cid}/messages',headers=h[1]).json())==3


def test_quote_retry_does_not_duplicate_voice_or_initial_chat(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id']
    body={'request_key':'intent-once','total_price_cents':15600,'share_contact':True,'note':'出发前联系','voices':[{'data_base64':VOICE,'duration_ms':1000}]*2}
    with ThreadPoolExecutor(max_workers=2) as pool:rows=list(pool.map(lambda _:c.post(f'/demands/{oid}/interest',headers=h[3],json=body),range(2)))
    assert all(r.status_code==200 for r in rows)
    assert rows[0].json()['conversation_id']==rows[1].json()['conversation_id']
    interest=c.get('/interests',headers=h[1]).json()[0]
    assert len(interest['voices'])==2
    cid=rows[0].json()['conversation_id']
    assert len(c.get(f'/conversations/{cid}/messages',headers=h[1]).json())==3


def test_order_contact_opens_same_private_conversation(setup):
    from conftest import trip,apply
    s=setup;c,h=s['client'],s['headers'];oid,iid=quoted(s,voices=0)
    aid=apply(s,trip(s),oid)
    result=c.post(f'/agreements/{aid}/conversation',headers=h[1])
    assert result.status_code==200,result.text
    cid=result.json()['id']
    assert c.post(f'/agreements/{aid}/conversation',headers=h[3]).json()['id']==cid
    assert c.post(f'/interests/{iid}/conversation',headers=h[1]).json()['id']==cid
    assert c.post(f'/agreements/{aid}/conversation',headers=h[2]).status_code==404
    from app.models import Agreement
    with s['factory']() as db:
        db.get(Agreement,aid).occurrence_id=None
        db.commit()
    assert c.post(f'/agreements/{aid}/conversation',headers=h[1]).status_code==409
    from app.order_messages import event
    with s['factory']() as db:
        event(db,db.get(Agreement,aid),'confirmed','补记订单确认',3)
        db.commit()
    assert not any(row['text']=='补记订单确认' for row in c.get(f'/conversations/{cid}/messages',headers=h[1]).json())


def test_chat_header_hides_stale_quote_but_keeps_agreed_order_price(setup):
    from conftest import trip,apply
    from app.models import Occurrence
    s=setup;c,h=s['client'],s['headers'];oid,iid=quoted(s,voices=0)
    cid=c.post(f'/interests/{iid}/conversation',headers=h[1]).json()['id']
    assert c.get('/conversations',headers=h[1]).json()[0]['total_price_cents']==13800
    with s['factory']() as db:
        db.get(Occurrence,oid).revision+=1
        db.commit()
    assert c.get('/conversations',headers=h[1]).json()[0]['total_price_cents'] is None
    aid=apply(s,trip(s),oid)
    assert c.put(f'/agreements/{aid}/quote',headers=h[3],json={'total_price_cents':15000,'share_contact':True}).status_code==200
    assert c.post(f'/agreements/{aid}/confirm',headers=h[1],json={'expected_price_cents':15000}).status_code==200
    assert c.get('/conversations',headers=h[1]).json()[0]['total_price_cents']==15000


def test_conversation_hide_restore_and_reappear_on_new_message(setup):
    s=setup;c,h=s['client'],s['headers'];oid,iid=quoted(s,note='',voices=0)
    cid=c.post(f'/interests/{iid}/conversation',headers=h[3]).json()['id']
    assert [x['id'] for x in c.get('/conversations',headers=h[3]).json()]==[cid]
    assert c.delete(f'/conversations/{cid}',headers=h[3]).status_code==200
    assert c.get('/conversations',headers=h[3]).json()==[]
    assert [x['id'] for x in c.get('/conversations',headers=h[1]).json()]==[cid]
    assert c.post(f'/conversations/{cid}/messages',headers=h[1],json={'text':'你好','request_key':'m1'}).status_code==200
    assert [x['id'] for x in c.get('/conversations',headers=h[3]).json()]==[cid]
    assert c.delete(f'/conversations/{cid}',headers=h[3]).status_code==200
    assert c.get('/conversations',headers=h[3]).json()==[]
    assert c.post(f'/conversations/{cid}/restore',headers=h[3]).status_code==200
    assert [x['id'] for x in c.get('/conversations',headers=h[3]).json()]==[cid]
    assert c.delete(f'/conversations/{cid}',headers=h[2]).status_code==404
    assert c.post(f'/conversations/{cid}/restore',headers=h[2]).status_code==404

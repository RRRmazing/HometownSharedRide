from conftest import demand,trip

def quote(s,oid,tid,driver=3):
    r=s['client'].post(f'/demands/{oid}/interest',headers=s['headers'][driver],json={
        'total_price_cents':13800,'trip_id':tid,'share_contact':True,'note':'演示搭载报价'})
    assert r.status_code==200,r.text
    return r.json()['id'],r.json()['conversation_id']

def rows(s,who=3,trip_id=None):
    r=s['client'].get('/conversations',headers=s['headers'][who],params={} if trip_id is None else {'trip_id':trip_id})
    assert r.status_code==200,r.text
    return r.json()

def send(s,cid,who,key):
    r=s['client'].post(f'/conversations/{cid}/messages',headers=s['headers'][who],json={'text':'新消息','request_key':key})
    assert r.status_code==200,r.text

def test_acceptance_event_moves_driver_conversation_to_top_and_read_does_not_change_rank(setup):
    s=setup;c,h=s['client'],s['headers'];tid=trip(s)
    iid,a=quote(s,demand(s)[0]['id'],tid)
    _,b=quote(s,demand(s,who=2)[0]['id'],tid)
    assert [x['id'] for x in rows(s)]==[b,a]
    r=c.post(f'/interests/{iid}/accept',headers=h[1],json={'expected_price_cents':13800})
    assert r.status_code==200,r.text
    latest=rows(s)[0]
    assert latest['id']==a and latest['unread']>0
    assert c.post(f'/conversations/{a}/read',headers=h[3],json={'last_id':latest['last_id']}).status_code==200
    assert [x['id'] for x in rows(s)]==[a,b]

def test_passenger_new_message_rank_and_independent_pins_survive_requests(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id']
    _,a=quote(s,oid,trip(s));_,b=quote(s,oid,trip(s,4),4)
    assert [x['id'] for x in rows(s,1)]==[b,a]
    send(s,a,3,'new-driver-message')
    assert [x['id'] for x in rows(s,1)]==[a,b]
    assert c.put(f'/conversations/{b}/pin',headers=h[1],json={'pinned':True}).status_code==200
    assert rows(s,1)[0]['id']==b and rows(s,1)[0]['pinned']
    assert not rows(s,4)[0]['pinned']
    send(s,a,3,'another-message')
    assert [x['id'] for x in rows(s,1)]==[b,a]
    assert c.put(f'/conversations/{b}/pin',headers=h[1],json={'pinned':False}).status_code==200
    assert [x['id'] for x in rows(s,1)]==[a,b]
    for who in (2,3,5):
        assert c.put(f'/conversations/{b}/pin',headers=h[who],json={'pinned':True}).status_code==404

def test_driver_pin_takes_priority_then_unpin_restores_latest_message_order(setup):
    s=setup;c,h=s['client'],s['headers'];tid=trip(s)
    _,a=quote(s,demand(s)[0]['id'],tid);_,b=quote(s,demand(s,who=2)[0]['id'],tid)
    assert c.put(f'/conversations/{a}/pin',headers=h[3],json={'pinned':True}).status_code==200
    send(s,b,2,'passenger-message')
    assert [x['id'] for x in rows(s)]==[a,b]
    assert not rows(s,1)[0]['pinned']
    assert c.put(f'/conversations/{a}/pin',headers=h[3],json={'pinned':False}).status_code==200
    assert [x['id'] for x in rows(s)]==[b,a]

def test_specific_trip_includes_pending_and_confirmed_people_but_not_other_driver(setup):
    s=setup;c,h=s['client'],s['headers'];tid=trip(s);other=trip(s,4)
    _,a=quote(s,demand(s)[0]['id'],tid)
    iid,b=quote(s,demand(s,who=2)[0]['id'],tid)
    accepted=c.post(f'/interests/{iid}/accept',headers=h[2],json={'expected_price_cents':13800})
    assert accepted.status_code==200,accepted.text
    result=rows(s,3,tid)
    assert {x['id'] for x in result}=={a,b} and all(x['trip_id']==tid for x in result)
    assert c.get('/conversations',headers=h[3],params={'trip_id':other}).status_code==403
    assert c.get('/conversations',headers=h[1],params={'trip_id':tid}).status_code==403

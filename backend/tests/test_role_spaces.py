from concurrent.futures import ThreadPoolExecutor
from sqlalchemy import select, func
from app.models import User, Trip, Agreement, Notice, DriverApplicationPhoto
from conftest import trip, demand, apply, driver_application


def switch(s, header, role):
    r = s['client'].post('/auth/switch-space', headers=header, json={'role':role})
    assert r.status_code == 200, r.text
    return {'Authorization':'Bearer ' + r.json()['token']}, r.json()['user']


def test_legacy_driver_new_passenger_space_is_empty_and_persists(setup):
    s=setup; c,h=s['client'],s['headers']
    tid=trip(s); oid=demand(s)[0]['id']; aid=apply(s,tid,oid)
    assert c.post(f'/agreements/{aid}/confirm',headers=h[3]).status_code==200
    ph, user=switch(s,h[3],'passenger')
    assert user['account_id']==3 and user['id']!=3 and user['phone']=='13800000003'
    for path in ('agreements','conversations','interests','notices','demands?mine=true'):
        assert c.get('/'+path,headers=ph).json()==[]
    assert all(t['id']!=tid for t in c.get('/trips',headers=ph).json())
    body={'items':[{'date':s['date'],'time_window':'下午','origin':'新空间起点','destination':'新空间终点','people':1}]}
    created=c.post('/demands',headers=ph,json=body)
    assert created.status_code==201
    new_oid=created.json()[0]['id']
    dh, driver=switch(s,ph,'driver')
    assert driver['id']==3
    assert any(a['id']==aid for a in c.get('/agreements',headers=dh).json())
    ph2, user2=switch(s,dh,'passenger')
    assert user2['id']==user['id']
    assert [o['id'] for o in c.get('/demands?mine=true',headers=ph2).json()]==[new_oid]
    assert c.get('/me',headers=h[3]).json()['role']=='driver'
    assert c.get('/me',headers=ph).json()['role']=='passenger'
    with s['factory']() as db:
        assert db.get(Trip,tid).reserved==1
        assert db.get(Agreement,aid).status=='confirmed'


def test_unapproved_and_admin_cannot_create_spaces_or_choose_other_profile(setup):
    s=setup;c,h=s['client'],s['headers']
    for who in (1,2,5):
        r=c.post('/auth/switch-space',headers=h[who],json={'role':'driver'})
        assert r.status_code==403
        if who!=5: assert '请先申请成为车主' in r.json()['detail']
    assert c.post('/auth/switch-space',headers=h[5],json={'role':'passenger'}).status_code==403
    assert c.post('/auth/switch-space',headers=h[3],json={'role':'admin'}).status_code==422
    with s['factory']() as db:
        assert db.scalar(select(func.count()).select_from(User))==5


def test_spaces_cannot_request_quote_inquire_or_offline_with_self(setup):
    s=setup;c,h=s['client'],s['headers'];tid=trip(s)
    ph, p=switch(s,h[3],'passenger')
    body={'items':[{'date':s['date'],'time_window':'下午','origin':'河源','destination':'广州','people':1}]}
    oid=c.post('/demands',headers=ph,json=body).json()[0]['id']
    assert c.post(f'/trips/{tid}/applications',headers=ph,json={'occurrence_id':oid}).status_code in (400,403)
    assert c.post(f'/trips/{tid}/push-requests',headers=ph,json={'occurrence_id':oid}).status_code==400
    assert c.post('/drivers/3/inquiries',headers=ph,json={'occurrence_id':oid,'share_contact':True}).status_code==403
    assert c.post(f'/demands/{oid}/interest',headers=h[3],json={'trip_id':tid,'share_contact':True,'total_price_cents':12000}).status_code==404
    assert c.post(f'/demands/{oid}/offer',headers=h[3],json={'trip_id':tid,'share_contact':True,'total_price_cents':12000}).status_code==404
    assert c.post(f'/trips/{tid}/offline',headers=h[3],json={'name':'自己','phone':'13800000003','people':1}).status_code==400
    assert c.post('/drivers/3/vouch',headers=h[3],json={'text':'自己'}).status_code==400
    assert all(row['id']!=oid for row in c.get('/demands',headers=h[3]).json())
    assert all(row['id']!=3 for row in c.get('/drivers/discover',headers=ph).json())
    with s['factory']() as db:
        assert db.scalar(select(func.count()).select_from(Agreement))==0
        assert db.get(Trip,tid).reserved==0


def test_approved_space_copies_only_verified_vehicle_materials(setup):
    s=setup;c,h=s['client'],s['headers']
    assert c.post('/drivers/apply',headers=h[1],json=driver_application()).status_code==200
    assert c.post('/admin/users/1/approve',headers=h[5]).status_code==200
    dh,d=switch(s,h[1],'driver')
    with s['factory']() as db:
        assert db.scalar(select(func.count()).select_from(DriverApplicationPhoto).where(DriverApplicationPhoto.user_id==d['id']))==4
        assert db.get(User,1).role=='passenger'
    assert c.get('/trips?mine=true',headers=dh).json()==[]
    assert c.post('/auth/register',json={'phone':'13800000001','password':'test12345','name':'重复账号'}).status_code==409
    auth=c.post('/auth/login',json={'phone':'13800000001','password':'test12345'}).json()
    assert auth['user']['id']==1 and auth['user']['account_id']==1
    assert c.post('/auth/logout',headers=dh).status_code==200
    for header in (dh,h[1],{'Authorization':'Bearer '+auth['token']}):
        assert c.get('/me',headers=header).status_code==401


def test_simultaneous_first_switch_creates_one_profile(setup):
    s=setup;c,h=s['client'],s['headers']
    with ThreadPoolExecutor(2) as pool:
        replies=list(pool.map(lambda _: c.post('/auth/switch-space',headers=h[3],json={'role':'passenger'}),range(2)))
    assert [r.status_code for r in replies]==[200,200]
    assert len({r.json()['user']['id'] for r in replies})==1
    with s['factory']() as db:
        assert db.scalar(select(func.count()).select_from(User).where(User.account_owner_id==3))==1


def test_sibling_cannot_read_or_change_original_chat_notices_or_order(setup):
    s=setup;c,h=s['client'],s['headers'];tid=trip(s);oid=demand(s)[0]['id']
    quote=c.post(f'/demands/{oid}/interest',headers=h[3],json={'trip_id':tid,'share_contact':True,'total_price_cents':12000}).json()
    cid=quote['conversation_id']
    aid=c.post(f'/interests/{quote["id"]}/accept',headers=h[1],json={'expected_price_cents':12000}).json()['id']
    ph,_=switch(s,h[3],'passenger')
    for path in (f'/conversations/{cid}/messages',f'/agreements/{aid}/history'):
        assert c.get(path,headers=ph).status_code in (403,404)
    assert c.post(f'/agreements/{aid}/cancel',headers=ph).status_code==403
    assert c.put(f'/conversations/{cid}/pin',headers=ph,json={'pinned':True}).status_code==404
    notice=c.get('/notices',headers=h[3]).json()[0]['id']
    assert c.delete(f'/notices/{notice}',headers=ph).status_code==404
    # A different driver can legitimately record this new passenger profile.
    other_tid=trip(s,4)
    recorded=c.post(f'/trips/{other_tid}/offline',headers=h[4],json={'name':'车主甲乘客空间','phone':'13800000003','people':1})
    assert recorded.status_code==200,recorded.text
    assert recorded.json()['passenger_id']==c.get('/me',headers=ph).json()['id']


def test_explicit_demo_seed_uses_original_profiles_with_duplicate_phone_spaces(setup):
    from app.seed_order_contact import seed_order
    s=setup;c,h=s['client'],s['headers']
    switch(s,h[3],'passenger')
    assert c.post('/drivers/apply',headers=h[1],json=driver_application()).status_code==200
    assert c.post('/admin/users/1/approve',headers=h[5]).status_code==200
    with s['factory'].begin() as db:
        seed_order(db)
    with s['factory']() as db:
        order=db.scalar(select(Agreement))
        assert order.passenger_id==1
        assert db.get(Trip,order.trip_id).driver_id==3

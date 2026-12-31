from concurrent.futures import ThreadPoolExecutor
from sqlalchemy import select, func
from app.models import Agreement, Trip, Transfer
from conftest import trip, demand, apply, familiar, driver_application


def test_familiar_request_swipe_ignore_is_silent_and_reverse_request_is_not_duplicated(setup):
    s=setup;c,h=s['client'],s['headers']
    assert c.post('/drivers/4/vouch',headers=h[3],json={'text':'同村认识多年'}).status_code==200
    assert c.post('/drivers/3/vouch',headers=h[4],json={'text':'同乡'}).status_code==409
    vid=c.get('/vouches/pending',headers=h[4]).json()[0]['id']
    before=c.get('/notices',headers=h[3]).json()
    assert c.post(f'/vouches/{vid}/ignore',headers=h[3]).status_code==404
    assert c.post(f'/vouches/{vid}/ignore',headers=h[4]).status_code==200
    assert c.get('/vouches/pending',headers=h[4]).json()==[]
    assert c.get('/vouches/acquaintances',headers=h[4]).json()==[]
    assert c.get('/notices',headers=h[3]).json()==before
    assert c.post('/drivers/4/vouch',headers=h[3],json={'text':'再次申请'}).status_code==200


def test_passenger_request_and_quote_appear_in_the_correct_dialogue(setup):
    s=setup;c,h=s['client'],s['headers'];tid=trip(s);oid=demand(s)[0]['id']
    aid=apply(s,tid,oid);assert apply(s,tid,oid)==aid
    row=c.get('/conversations',headers=h[3]).json()[0]
    assert row['occurrence_id']==oid and row['other_id']==1
    messages=c.get(f"/conversations/{row['id']}/messages",headers=h[3]).json()
    assert sum(m['payload'].get('event')=='passenger_request' for m in messages)==1
    assert c.put(f'/agreements/{aid}/quote',headers=h[3],json={'total_price_cents':15000,'share_contact':True}).status_code==200
    assert '150.00' in c.get(f"/conversations/{row['id']}/messages",headers=h[1]).json()[-1]['text']
    with s['factory']() as db:assert db.get(Trip,tid).reserved==0


def test_transfer_requires_familiar_driver_and_is_atomic_under_duplicate_send(setup):
    s=setup;c,h=s['client'],s['headers'];t1=trip(s);t2=trip(s,4);aid=apply(s,t1,demand(s)[0]['id'])
    assert c.post(f'/agreements/{aid}/confirm',headers=h[3]).status_code==200
    path=f'/agreements/{aid}/transfer'
    assert c.post(path,headers=h[3],json={'target_trip_id':t2}).status_code==403
    familiar(s)
    assert c.post(path,headers=h[3],json={'target_trip_id':t2,'note':'字'*51}).status_code==422
    with ThreadPoolExecutor(2) as pool:
        replies=list(pool.map(lambda _:c.post(path,headers=h[3],json={'target_trip_id':t2,'note':'已和刘师傅电话沟通过，乘客带一个行李箱。'}),range(2)))
    assert sorted(r.status_code for r in replies)==[200,409]
    with s['factory']() as db:
        assert db.get(Agreement,aid).trip_id==t1
        assert db.get(Trip,t1).reserved==1 and db.get(Trip,t2).reserved==0
        assert db.scalar(select(func.count()).select_from(Transfer))==1
    tr=next(r for r in replies if r.status_code==200).json()['id']
    inbox=c.get('/transfers',headers=h[4]).json()[0]
    assert inbox['passenger_name']=='乘客甲' and inbox['source_driver_name']=='车主甲'
    assert 'pickup' not in inbox and 'contact_phone' not in inbox
    assert c.post(f'/transfers/{tr}/accept',headers=h[4]).status_code==200
    with s['factory']() as db:
        assert db.get(Agreement,aid).trip_id==t2
        assert db.get(Trip,t1).reserved==0 and db.get(Trip,t2).reserved==1


def test_admin_decides_admission_without_familiarity_count(setup,monkeypatch):
    s=setup;c,h=s['client'],s['headers'];monkeypatch.setenv('MIN_DRIVER_VOUCHES','99')
    assert c.post('/drivers/apply',headers=h[1],json=driver_application('白色五座轿车，已上传证件和车辆照片。')).status_code==200
    assert c.post('/admin/users/1/approve',headers=h[5]).status_code==200

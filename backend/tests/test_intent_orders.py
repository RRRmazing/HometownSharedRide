from concurrent.futures import ThreadPoolExecutor
from datetime import timedelta,date
from conftest import demand,trip
from app.models import Trip,Agreement,Occurrence

def test_quoted_intent_accept_is_one_order_under_concurrency(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];tid=trip(s)
    quote=c.post(f'/demands/{oid}/interest',headers=h[3],json={'trip_id':tid,'total_price_cents':15000,'share_contact':True})
    assert quote.status_code==200,quote.text
    iid=quote.json()['id']
    assert c.post(f'/interests/{iid}/accept',headers=h[2],json={'expected_price_cents':15000}).status_code==404
    with ThreadPoolExecutor(max_workers=2) as pool:
        replies=list(pool.map(lambda _:c.post(f'/interests/{iid}/accept',headers=h[1],json={'expected_price_cents':15000}),range(2)))
    assert all(r.status_code==200 for r in replies),[r.text for r in replies]
    assert replies[0].json()['id']==replies[1].json()['id']
    assert replies[0].json()['status']=='confirmed'
    notices=c.get('/notices',headers=h[3]).json()
    assert sum('乘客已同意报价' in n['text'] for n in notices)==1
    assert all(row['id']!=oid for row in c.get('/demands',headers=h[4]).json())
    with s['factory']() as db:assert db.get(Trip,tid).reserved==1
    assert c.post(f"/agreements/{replies[0].json()['id']}/cancel",headers=h[3]).status_code==200
    assert any(row['id']==oid for row in c.get('/demands',headers=h[4]).json())

def test_fix_flexible_date_notifies_every_interested_driver_once(setup):
    s=setup;c,h=s['client'],s['headers'];start=s['date'];end=(date.fromisoformat(start)+timedelta(days=3)).isoformat()
    oid=demand(s,items=[{'date':start,'date_flexible':True,'date_end':end,'time_window':'下午','origin':'河源','destination':'广州','people':1}])[0]['id']
    ids=[]
    for who in (3,4):
        r=c.post(f'/demands/{oid}/interest',headers=h[who],json={'total_price_cents':14000,'share_contact':True});assert r.status_code==200,r.text;ids.append(r.json()['id'])
    assert c.post(f'/interests/{ids[0]}/accept',headers=h[1],json={'expected_price_cents':14000}).status_code==409
    assert c.post(f'/demands/{oid}/confirm-date',headers=h[2],json={'date':start,'time_window':'15:00—16:00'}).status_code==404
    for _ in range(2):assert c.post(f'/demands/{oid}/confirm-date',headers=h[1],json={'date':start,'time_window':'15:00—16:00'}).status_code==200
    for who in (3,4):
        conversations=c.get('/conversations',headers=h[who]).json();assert len(conversations)==1
        messages=c.get(f"/conversations/{conversations[0]['id']}/messages",headers=h[who]).json()
        assert sum('用户已经确定时间' in row['text'] for row in messages)==1
        assert conversations[0]['date_flexible'] is False
    assert all(item['stale'] for item in c.get('/interests',headers=h[1]).json())


def test_accept_does_not_duplicate_registered_offline_order(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];tid=trip(s)
    iid=c.post(f'/demands/{oid}/interest',headers=h[3],json={'trip_id':tid,'total_price_cents':15000,'share_contact':True}).json()['id']
    offline=c.post(f'/trips/{tid}/offline',headers=h[3],json={'name':'乘客','phone':'13800000001','people':1})
    assert offline.status_code==200,offline.text
    with s['factory']() as db:
        db.get(Agreement,offline.json()['id']).occurrence_id=None
        db.get(Occurrence,oid).status='open'
        db.commit()
    assert c.post(f'/interests/{iid}/accept',headers=h[1],json={'expected_price_cents':15000}).status_code==409
    with s['factory']() as db:assert db.get(Trip,tid).reserved==1

from concurrent.futures import ThreadPoolExecutor
from sqlalchemy import select
from app.models import Interest, Agreement, Trip, Occurrence
from conftest import demand, trip


def quote(s, oid, tid, who=3, key='first'):
    return s['client'].post(f'/demands/{oid}/interest', headers=s['headers'][who], json={
        'trip_id': tid, 'total_price_cents': 15000, 'share_contact': True, 'request_key': key})


def test_confirm_cancel_requote_is_explicit_and_old_quotes_do_not_revive(setup):
    s=setup; c,h=s['client'],s['headers']; oid=demand(s)[0]['id']; t3=trip(s);t4=trip(s,4)
    i3=quote(s,oid,t3).json()['id']; i4=quote(s,oid,t4,4).json()['id']
    r=c.post(f'/interests/{i3}/accept',headers=h[1],json={'expected_price_cents':15000})
    assert r.status_code==200,r.text
    aid=r.json()['id']
    with s['factory']() as db:
        assert db.get(Interest,i4).source=='closed'
    assert c.post(f'/agreements/{aid}/cancel',headers=h[1]).status_code==200
    assert c.post(f'/interests/{i3}/accept',headers=h[1],json={'expected_price_cents':15000}).status_code==409
    for driver_id,iid in ((3,i3),(4,i4)):
        rows=c.get('/interests',headers=h[driver_id]).json()
        assert next(x for x in rows if x['id']==iid)['status']=='cancelled'
        assert any(x['id']==oid for x in c.get('/demands',headers=h[driver_id]).json())
        conversations=c.get('/conversations',headers=h[driver_id]).json()
        assert conversations[0]['total_price_cents'] is None
    assert c.post(f'/contacts/interest/{i3}/open',headers=h[1],json={'consent':True,'phone_confirmed':True}).status_code==409
    assert quote(s,oid,t3,key='first').status_code==409
    assert quote(s,oid,t3,key='new-quote').status_code==200
    again=c.post(f'/interests/{i3}/accept',headers=h[1],json={'expected_price_cents':15000})
    assert again.status_code==200,again.text
    assert again.json()['id']!=aid
    with s['factory']() as db:
        assert db.get(Trip,t3).reserved==1
        assert db.get(Agreement,aid).status=='cancelled'


def test_rejecting_pending_offer_retires_linked_quote_without_seats(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];tid=trip(s)
    iid=quote(s,oid,tid).json()['id']
    a=c.post(f'/demands/{oid}/offer',headers=h[3],json={'trip_id':tid,'total_price_cents':15000,'share_contact':True}).json()['id']
    assert c.post(f'/agreements/{a}/reject',headers=h[1]).status_code==200
    with s['factory']() as db:
        assert db.get(Interest,iid).source=='closed'
        assert db.get(Trip,tid).reserved==0
        assert db.get(Occurrence,oid).status=='open'


def test_cancel_and_new_quote_serialize_on_demand_without_resurrecting_old_order(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];tid=trip(s)
    iid=quote(s,oid,tid).json()['id']
    aid=c.post(f'/interests/{iid}/accept',headers=h[1],json={'expected_price_cents':15000}).json()['id']
    with ThreadPoolExecutor(2) as pool:
        cancel=pool.submit(c.post,f'/agreements/{aid}/cancel',headers=h[1])
        renewed=pool.submit(quote,s,oid,tid,3,'explicit-renewal')
        cancelled,reply=cancel.result(),renewed.result()
    assert cancelled.status_code==200,cancelled.text
    assert reply.status_code in (200,409),reply.text
    with s['factory']() as db:
        assert db.get(Trip,tid).reserved==0
        assert db.get(Agreement,aid).status=='cancelled'
        assert db.get(Interest,iid).source==('driver_interest' if reply.status_code==200 else 'closed')


def test_confirmed_quote_cannot_be_withdrawn_and_cancelled_relationship_can_be_invited_again(setup):
    s=setup;c,h=s['client'],s['headers'];oid=demand(s)[0]['id'];tid=trip(s)
    iid=quote(s,oid,tid).json()['id']
    aid=c.post(f'/interests/{iid}/accept',headers=h[1],json={'expected_price_cents':15000}).json()['id']
    assert c.post(f'/interests/{iid}/withdraw',headers=h[3]).status_code==409
    assert c.post(f'/agreements/{aid}/cancel?pending_only=true',headers=h[3]).status_code==409
    assert c.post(f'/agreements/{aid}/cancel',headers=h[1]).status_code==200
    result=c.post('/drivers/3/inquiries',headers=h[1],json={'occurrence_id':oid,'share_contact':True})
    assert result.status_code==200,result.text
    with s['factory']() as db:
        item=db.get(Interest,iid)
        assert item.source=='passenger_inquiry'
        assert item.total_price_cents is None
        assert item.trip_id is None
        assert db.get(Trip,tid).reserved==0

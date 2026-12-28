from concurrent.futures import ThreadPoolExecutor
from sqlalchemy import select, func
from app.models import Trip, Occurrence, DemandGroup, Agreement
from conftest import trip, demand, apply


def item(s, **values):
    return dict(date=s['date'], time_window='下午', pickup='村口 (23.7,114.7)', dropoff='学校南门 (23.0,113.4)', origin='河源', destination='广州', people=1, **values)


def test_batch_independent_notes_atomic_idempotent(setup):
    s=setup; c,h=s['client'],s['headers']
    a=item(s); b={**a,'time_window':'上午','people':3,'note':'三个人带行李'}
    payload={'items':[a,b],'request_key':'draft-1'}
    first=c.post('/demands',headers=h[1],json=payload)
    assert first.status_code==201
    assert [(r['people'],r['note']) for r in first.json()]==[(1,''),(3,'三个人带行李')]
    assert c.post('/demands',headers=h[1],json=payload).json()==first.json()
    assert c.post('/demands',headers=h[1],json={**payload,'items':[b]}).status_code==409
    assert c.post('/demands',headers=h[1],json={'items':[{**a,'note':'字'*81}]}).status_code==422
    assert c.post('/demands',headers=h[2],json={'items':[a,a]}).status_code==400
    with s['factory']() as db:
        assert db.scalar(select(func.count()).select_from(DemandGroup))==1
    public=c.get('/demands',headers=h[3]).json()
    assert all('note' not in r and 'pickup' not in r for r in public)


def test_quotes_private_contacts_mutual_and_revoked(setup):
    s=setup; c,h=s['client'],s['headers']; o=demand(s)[0]['id']; t=trip(s)
    assert c.post(f'/demands/{o}/interest',headers=h[3],json={}).status_code==422
    for who, price in [(3,12345),(4,18000)]:
        assert c.post(f'/demands/{o}/interest',headers=h[who],json={'total_price_cents':price,'share_contact':True}).status_code==200
    received=c.get('/interests',headers=h[1]).json()
    assert sorted(r['total_price_cents'] for r in received)==[12345,18000]
    assert [r['total_price_cents'] for r in c.get('/interests',headers=h[3]).json()]==[12345]
    quote=next(r for r in received if r['driver_id']==3)
    path=f"/contacts/interest/{quote['id']}/open"
    consent={'consent':True,'phone_confirmed':True}
    assert c.post(path,headers=h[3],json=consent).status_code==403
    assert c.post(path,headers=h[2],json=consent).status_code==404
    assert c.post(path,headers=h[4],json=consent).status_code==404
    assert c.post(path,headers=h[1],json=consent).json()['phone']=='13800000003'
    assert c.post(path,headers=h[3],json=consent).json()['phone']=='13800000001'
    with s['factory']() as db:
        assert db.get(Trip,t).reserved==0
    assert c.post(f"/interests/{quote['id']}/withdraw",headers=h[3]).status_code==200
    assert c.post(path,headers=h[1],json=consent).status_code==404


def test_flexible_date_quote_stale_and_concrete_confirmation(setup):
    s=setup; c,h=s['client'],s['headers']; t=trip(s)
    body=item(s,date_flexible=True,date_end=s['date'],note='时间未定')
    r=c.post('/demands',headers=h[1],json={'items':[body]}); assert r.status_code==201
    o=r.json()[0]['id']
    c.post(f'/demands/{o}/interest',headers=h[3],json={'total_price_cents':10000,'share_contact':True})
    assert c.post(f'/trips/{t}/applications',headers=h[1],json={'occurrence_id':o}).status_code==409
    assert c.post(f'/demands/{o}/offer',headers=h[3],json={'trip_id':t,'total_price_cents':10000}).status_code==409
    assert c.put(f'/demands/{o}',headers=h[1],json={**body,'date_flexible':False,'date_end':None}).status_code==200
    assert c.get('/interests',headers=h[1]).json()[0]['stale']
    assert c.post(f'/demands/{o}/offer',headers=h[3],json={'trip_id':t,'total_price_cents':10000}).status_code==409
    c.post(f'/demands/{o}/interest',headers=h[3],json={'total_price_cents':12000,'share_contact':True})
    a=c.post(f'/demands/{o}/offer',headers=h[3],json={'trip_id':t,'total_price_cents':12000,'share_contact':True}).json()['id']
    assert c.post(f'/agreements/{a}/confirm',headers=h[1],json={"expected_price_cents":12000}).status_code==200
    assert c.get('/agreements',headers=h[1]).json()[0]['total_price_cents']==12000
    assert c.put(f'/agreements/{a}/quote',headers=h[3],json={'total_price_cents':99999,'share_contact':True}).status_code==409


def test_application_contact_and_counterquote(setup):
    s=setup; c,h=s['client'],s['headers']; t=trip(s); o=demand(s)[0]['id']
    r=c.post(f'/trips/{t}/applications',headers=h[1],json={'occurrence_id':o,'share_contact':True})
    a=r.json()['id']; path=f'/contacts/agreement/{a}/open'; consent={'consent':True,'phone_confirmed':True}
    assert c.post(path,headers=h[3],json=consent).json()['phone']=='13800000001'
    assert c.post(path,headers=h[1],json=consent).json()['phone']=='13800000003'
    assert c.put(f'/agreements/{a}/quote',headers=h[3],json={'total_price_cents':9000,'share_contact':True}).status_code==200
    assert c.post(f'/agreements/{a}/confirm',headers=h[3],json={"expected_price_cents":12000}).status_code==403
    assert c.post(f'/agreements/{a}/confirm',headers=h[1],json={"expected_price_cents":9000}).status_code==200
    assert c.post(f'/agreements/{a}/cancel',headers=h[1]).status_code==200
    assert c.post(path,headers=h[3],json=consent).status_code==409


def test_concurrent_batch_retry_only_creates_once(setup):
    s=setup; payload={'items':[item(s)],'request_key':'concurrent-draft'}
    def send(_):
        return s['client'].post('/demands',headers=s['headers'][1],json=payload)
    with ThreadPoolExecutor(max_workers=2) as pool:
        result=list(pool.map(send,range(2)))
    assert all(r.status_code==201 for r in result)
    assert result[0].json()[0]['id']==result[1].json()[0]['id']


def test_future_inquiry_contact_then_driver_quote(setup):
    s=setup; c,h=s['client'],s['headers']; o=demand(s)[0]['id']
    assert c.post('/drivers/3/inquiries',headers=h[2],json={'occurrence_id':o,'share_contact':True}).status_code==403
    assert c.post('/drivers/3/inquiries',headers=h[1],json={'occurrence_id':o,'share_contact':True}).status_code==200
    row=c.get('/interests',headers=h[3]).json()[0]
    assert row['source']=='passenger_inquiry' and row['can_inquire'] and row['total_price_cents'] is None
    consent={'consent':True,'phone_confirmed':True}
    assert c.post(f"/contacts/interest/{row['id']}/open",headers=h[3],json=consent).json()['phone']=='13800000001'
    assert c.get('/interests',headers=h[1]).json()[0]['can_inquire']
    assert c.post(f'/demands/{o}/interest',headers=h[3],json={'total_price_cents':8000,'share_contact':True}).status_code==200
    assert c.get('/interests',headers=h[1]).json()[0]['total_price_cents']==8000
    assert c.get('/interests',headers=h[4]).json()==[]


def test_changed_price_cannot_be_confirmed_from_stale_screen(setup):
    s=setup; c,h=s['client'],s['headers']; t=trip(s); o=demand(s)[0]['id']; a=apply(s,t,o)
    assert c.put(f'/agreements/{a}/quote',headers=h[3],json={'total_price_cents':9000,'share_contact':True}).status_code==200
    assert c.put(f'/agreements/{a}/quote',headers=h[3],json={'total_price_cents':11000,'share_contact':True}).status_code==200
    assert c.post(f'/agreements/{a}/confirm',headers=h[1],json={'expected_price_cents':9000}).status_code==409
    with s['factory']() as db:
        assert db.get(Trip,t).reserved==0 and db.get(Occurrence,o).status=='open'
    assert c.post(f'/agreements/{a}/confirm',headers=h[1],json={'expected_price_cents':11000}).status_code==200


def test_old_application_does_not_release_phone_without_sender_consent(setup):
    s=setup; c,h=s['client'],s['headers']; a=apply(s,trip(s),demand(s)[0]['id'])
    assert c.post(f'/contacts/agreement/{a}/open',headers=h[3],json={'consent':True,'phone_confirmed':True}).status_code==409


def test_pending_offer_price_not_silently_replaced_by_resend(setup):
    s=setup; c,h=s['client'],s['headers']; t=trip(s); o=demand(s)[0]['id']
    body={'trip_id':t,'total_price_cents':9000,'share_contact':True}
    first=c.post(f'/demands/{o}/offer',headers=h[3],json=body)
    assert first.status_code==201
    assert c.post(f'/demands/{o}/offer',headers=h[3],json={**body,'total_price_cents':12000}).status_code==409
    assert c.get('/agreements',headers=h[1]).json()[0]['total_price_cents']==9000


def test_private_journey_note_reaches_confirmed_agreement_as_snapshot(setup):
    s=setup; c,h=s['client'],s['headers']; t=trip(s)
    body=item(s,note='私密村口接人说明')
    o=c.post('/demands',headers=h[1],json={'items':[body]}).json()[0]['id']
    a=apply(s,t,o)
    assert c.get('/agreements',headers=h[3]).json()[0]['note']==''
    assert c.get('/agreements',headers=h[1]).json()[0]['note']==body['note']
    assert c.post(f'/agreements/{a}/confirm',headers=h[3]).status_code==200
    assert c.get('/agreements',headers=h[3]).json()[0]['note']==body['note']
    assert c.post(f'/agreements/{a}/cancel',headers=h[1]).status_code==200
    assert c.put(f'/demands/{o}',headers=h[1],json={**body,'note':'后来改过'}).status_code==200
    assert c.get('/agreements',headers=h[1]).json()[0]['note']==body['note']

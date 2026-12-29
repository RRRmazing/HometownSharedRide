from concurrent.futures import ThreadPoolExecutor
from conftest import demand, trip, apply
from app.models import Occurrence, Agreement, Trip

def add_return(s, root, key=None):
    return s['client'].post('/demands', headers=s['headers'][1], json={
        'return_of_id':root,'request_key':key,'visibility':'all','items':[{
        'date':s['date'],'time_window':'晚上','origin':'广州','destination':'河源',
        'pickup':'校门','dropoff':'村口','people':1,'ride_mode':'charter'}]})

def test_links_modes_idempotency_and_privacy(setup):
    s=setup;root=demand(s)[0]['id'];r=add_return(s,root,'retry')
    assert r.status_code==201,r.text
    ret=r.json()[0];assert ret['return_of_id']==root and ret['ride_mode']=='charter'
    assert add_return(s,root,'retry').json()[0]['id']==ret['id']
    assert add_return(s,root).status_code==409
    public=s['client'].get('/demands',headers=s['headers'][3]).json()
    assert all('return_of_id' not in x and 'source_occurrence_id' not in x for x in public)
    assert any(x['ride_mode']=='charter' for x in public)

def test_ownership_no_return_chains_and_remove_permissions(setup):
    s=setup;other=demand(s,who=2)[0]['id'];assert add_return(s,other).status_code==403
    root=demand(s)[0]['id'];ret=add_return(s,root).json()[0]['id']
    assert add_return(s,ret).status_code==409
    for who in (2,3):assert s['client'].post(f'/demands/{root}/remove',headers=s['headers'][who]).status_code==403

def test_pair_removal_keeps_orders_history_and_releases_seats(setup):
    s=setup;c=s['client'];h=s['headers'];t=trip(s);root=demand(s)[0]['id'];a=apply(s,t,root)
    assert c.post(f'/agreements/{a}/confirm',headers=h[3]).status_code==200
    ret=add_return(s,root).json()[0]['id'];r=c.post(f'/demands/{root}/remove',headers=h[1])
    assert r.status_code==200,r.text
    assert set(r.json()['removed_ids'])=={root,ret}
    assert c.get('/demands?mine=true',headers=h[1]).json()==[]
    assert c.post(f'/demands/{root}/remove',headers=h[1]).status_code==200
    with s['factory']() as db:
        assert db.get(Trip,t).reserved==0 and db.get(Agreement,a).status=='cancelled'
        assert db.get(Occurrence,root).removed and db.get(Occurrence,ret).removed
    assert c.get(f'/agreements/{a}/history',headers=h[1]).json()

def test_return_only_removal_does_not_remove_outbound(setup):
    s=setup;root=demand(s)[0]['id'];ret=add_return(s,root).json()[0]['id']
    assert s['client'].post(f'/demands/{ret}/remove',headers=s['headers'][1]).status_code==200
    assert any(x['id']==root for x in s['client'].get('/demands?mine=true',headers=s['headers'][1]).json())
    assert add_return(s,root).status_code==201

def test_concurrent_returns_and_confirmation_against_pair_removal(setup):
    s=setup;root=demand(s)[0]['id']
    with ThreadPoolExecutor(2) as pool:results=list(pool.map(lambda _:add_return(s,root).status_code,range(2)))
    assert sorted(results)==[201,409]
    t=trip(s);a=apply(s,t,root);c=s['client'];h=s['headers']
    with ThreadPoolExecutor(2) as pool:
        futures=[pool.submit(c.post,f'/agreements/{a}/confirm',headers=h[3]),pool.submit(c.post,f'/demands/{root}/remove',headers=h[1])]
        results=[f.result(timeout=20).status_code for f in futures]
    assert all(x in (200,409) for x in results)
    with s['factory']() as db:
        o=db.get(Occurrence,root);a=db.get(Agreement,a)
        assert not(o.removed and a.status=='confirmed')
        assert db.get(Trip,t).reserved==(1 if a.status=='confirmed' else 0)

def test_charter_mode_is_order_snapshot_not_seat_multiplier(setup):
    s=setup;c=s['client'];h=s['headers'];root=demand(s)[0]['id']
    with s['factory']() as db:db.get(Occurrence,root).ride_mode='charter';db.commit()
    t=trip(s);a=apply(s,t,root);assert c.post(f'/agreements/{a}/confirm',headers=h[3]).status_code==200
    order=next(x for x in c.get('/agreements',headers=h[1]).json() if x['id']==a)
    assert order['ride_mode']=='charter'
    with s['factory']() as db:assert db.get(Trip,t).reserved==1


def test_pair_removal_releases_both_confirmed_trips_in_one_transaction(setup):
    s=setup;c=s['client'];h=s['headers'];root=demand(s)[0]['id'];ret=add_return(s,root).json()[0]['id']
    t1,t2=trip(s),trip(s,who=4)
    a1,a2=apply(s,t1,root),apply(s,t2,ret)
    assert c.post(f'/agreements/{a1}/confirm',headers=h[3]).status_code==200
    assert c.post(f'/agreements/{a2}/confirm',headers=h[4]).status_code==200
    assert c.post(f'/demands/{root}/remove',headers=h[1]).status_code==200
    with s['factory']() as db:
        assert db.get(Trip,t1).reserved==db.get(Trip,t2).reserved==0
        assert db.get(Agreement,a1).status==db.get(Agreement,a2).status=='cancelled'

from concurrent.futures import ThreadPoolExecutor
from datetime import date, timedelta
from conftest import demand, trip, apply
from test_demand_pairs import add_return
from app.models import Occurrence, Agreement, Trip


def edit(s, root, who=1, **body):
    return s['client'].put(f'/demands/{root}/route', headers=s['headers'][who],
                           json=body or {'pickup': '新起点', 'dropoff': '新终点'})


def test_route_updates_explicit_series_reverses_return_preserves_other_fields(setup):
    s=setup;root=demand(s)[0];ret=add_return(s,root['id']).json()[0]
    extra=s['client'].post('/demands',headers=s['headers'][1],json={
        'source_occurrence_id':root['id'],'items':[{'date':str(date.fromisoformat(s['date'])+timedelta(days=3)),
        'time_window':'10:00','pickup':'旧起点','dropoff':'旧终点','people':2}]}).json()[0]
    unrelated=demand(s,items=[{'date':s['date'],'time_window':'早上','origin':'河源','destination':'广州','people':1}])[0]
    assert edit(s,root['id']).status_code==200
    with s['factory']() as db:
        for row in (root,ret,extra):
            o=db.get(Occurrence,row['id'])
            assert (o.pickup,o.dropoff)==(('新终点','新起点') if o.return_of_id else ('新起点','新终点'))
            assert (o.people,o.date,o.time_window,o.ride_mode,o.note)==(row['people'],row['date'],row['time_window'],row['ride_mode'],row['note'])
        assert db.get(Occurrence,unrelated['id']).pickup==''


def test_route_ownership_and_pending_agreement_abort_whole_card(setup):
    s=setup;root=demand(s)[0];ret=add_return(s,root['id']).json()[0]
    assert edit(s,root['id'],who=2).status_code==403
    assert edit(s,root['id'],who=3).status_code==403
    t=trip(s);apply(s,t,ret['id'])
    assert edit(s,root['id']).status_code==409
    with s['factory']() as db:
        assert db.get(Occurrence,root['id']).pickup==root['pickup']
        assert db.get(Occurrence,ret['id']).pickup==ret['pickup']
        assert db.get(Trip,t).reserved==0


def test_info_save_does_not_overwrite_new_card_route(setup):
    s=setup;root=demand(s)[0]
    assert edit(s,root['id']).status_code==200
    payload={k:root[k] for k in ('date','time_window','origin','destination','people','pickup','dropoff','visibility','selected_drivers','note','ride_mode')}
    payload.update(people=3,note='新备注',edit_places=False)
    r=s['client'].put(f"/demands/{root['id']}",headers=s['headers'][1],json=payload)
    assert r.status_code==200,r.text
    assert r.json()['pickup']=='新起点' and r.json()['dropoff']=='新终点'
    assert r.json()['people']==3 and r.json()['note']=='新备注'


def test_conflicting_route_rolls_back_and_removed_legs_stay_untouched(setup):
    s=setup;root=demand(s)[0];ret=add_return(s,root['id']).json()[0]
    assert s['client'].post(f"/demands/{ret['id']}/remove",headers=s['headers'][1]).status_code==200
    assert edit(s,root['id']).status_code==200
    with s['factory']() as db:
        assert db.get(Occurrence,ret['id']).pickup==ret['pickup']
    # Another independent request with identical date/time/regions blocks the edit atomically.
    demand(s,items=[{'date':s['date'],'time_window':root['time_window'],'origin':'深圳市','destination':'珠海市','pickup':'深圳市不同起点','dropoff':'珠海市不同终点','people':1}])
    assert edit(s,root['id'],pickup='深圳市不同起点',dropoff='珠海市不同终点').status_code==409
    with s['factory']() as db:assert db.get(Occurrence,root['id']).pickup=='新起点'


def test_concurrent_route_and_application_keep_order_snapshot_consistent(setup):
    s=setup;root=demand(s)[0];t=trip(s)
    def application():
        return s['client'].post(f'/trips/{t}/applications',headers=s['headers'][1],json={'occurrence_id':root['id']})
    with ThreadPoolExecutor(2) as pool:
        a=pool.submit(application);r=pool.submit(edit,s,root['id'])
        ar,rr=a.result(timeout=20),r.result(timeout=20)
    assert ar.status_code==201 and rr.status_code in (200,409)
    with s['factory']() as db:
        o=db.get(Occurrence,root['id']);a=db.get(Agreement,ar.json()['id'])
        assert (a.pickup,a.dropoff)==(o.pickup,o.dropoff)
        assert db.get(Trip,t).reserved==0

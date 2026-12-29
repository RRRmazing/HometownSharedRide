from conftest import demand
from test_demand_pairs import add_return


def test_removed_pair_stays_in_owner_history_but_not_active_list(setup):
    s=setup;c=s['client'];h=s['headers']
    root=demand(s)[0]['id'];ret=add_return(s,root).json()[0]['id']
    assert c.post(f'/demands/{root}/remove',headers=h[1]).status_code==200
    assert c.get('/demands?mine=true',headers=h[1]).json()==[]
    rows=c.get('/demands?mine=true&history=true',headers=h[1]).json()
    assert {r['id'] for r in rows}=={root,ret}
    assert all(r['removed'] and r['status']=='cancelled' and r['pickup'] for r in rows)
    assert c.get('/demands?mine=true&history=true',headers=h[2]).json()==[]
    for who in (1,2,3,5):
        assert c.get('/demands?history=true',headers=h[who]).status_code==403
    assert c.get('/demands',headers=h[3]).json()==[]


def test_history_excludes_active_and_keeps_cancelled_without_duplicate_restore(setup):
    s=setup;c=s['client'];h=s['headers']
    root=demand(s)[0]['id']
    assert c.get('/demands?mine=true&history=true',headers=h[1]).json()==[]
    assert c.post(f'/demands/{root}/cancel',headers=h[1]).status_code==200
    rows=c.get('/demands?mine=true&history=true',headers=h[1]).json()
    assert len(rows)==1 and not rows[0]['removed']
    assert c.post(f'/demands/{root}/remove',headers=h[1]).status_code==200
    rows=c.get('/demands?mine=true&history=true',headers=h[1]).json()
    assert len(rows)==1 and rows[0]['id']==root and rows[0]['removed']

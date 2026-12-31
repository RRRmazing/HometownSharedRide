from sqlalchemy import select
from app.models import Notice
from conftest import demand, trip, apply


def test_message_delete_owner_restore_and_business_unchanged(setup):
    s = setup
    tid = trip(s)
    oid = demand(s)[0]['id']
    aid = apply(s, tid, oid)
    assert s['client'].post(f'/agreements/{aid}/confirm', headers=s['headers'][3]).status_code == 200
    with s['factory']() as db:
        n = Notice(user_id=1, text='测试可删除消息', category='change')
        db.add(n); db.commit(); nid = n.id
    c, h = s['client'], s['headers']
    assert c.delete(f'/notices/{nid}', headers=h[2]).status_code == 404
    assert c.delete(f'/notices/{nid}', headers=h[1]).status_code == 200
    assert all(x['id'] != nid for x in c.get('/notices', headers=h[1]).json())
    assert c.post(f'/notices/{nid}/restore', headers=h[2]).status_code == 404
    assert c.post(f'/notices/{nid}/restore', headers=h[1]).status_code == 200
    assert next(x for x in c.get('/notices', headers=h[1]).json() if x['id'] == nid)['read'] is False
    assert next(x for x in c.get('/agreements', headers=h[1]).json() if x['id'] == aid)['status'] == 'confirmed'
    assert next(x for x in c.get('/trips', headers=h[1]).json() if x['id'] == tid)['reserved'] == 1


def test_default_privacy_and_no_public_work_phone(setup):
    c, h = setup['client'], setup['headers']
    r = c.post('/demands', headers=h[1], json={'items':[{'date':setup['date'], 'time_window':'下午', 'people':1, 'pickup':'村口李家门前7号', 'dropoff':'学校南门8号'}]})
    assert r.status_code == 201
    o = r.json()[0]
    assert o['visibility'] == 'drivers'
    assert o['origin'] == '上车区域' and o['destination'] == '下车区域'
    assert not c.get('/demands', headers=h[2]).json()
    driver = c.get('/demands', headers=h[3]).json()[0]
    assert 'pickup' not in driver and 'dropoff' not in driver
    assert c.get('/users/3', headers=h[1]).json()['contact_phone'] == ''


def test_generated_labels_exclude_exact_coordinates(setup, monkeypatch):
    from app.location_labels import coarse_label
    import app.location_labels as locations
    monkeypatch.setenv('AMAP_WEB_KEY', 'fixture')
    class Response:
        def json(self):
            return {'status':'1','regeocode':{'addressComponent':{'city':'河源市','district':'东源县','township':'仙塘镇','streetNumber':{'street':'私密道路'}}}}
    monkeypatch.setattr(locations.httpx, 'get', lambda *a,**kw: Response())
    label = coarse_label('私密门牌 (23.744,114.700)', '上车区域')
    assert label == '河源市 · 东源县 · 仙塘镇'
    assert '私密' not in label and '23.744' not in label

def test_new_demand_requires_actual_place_or_legacy_region(setup):
    c,h=setup['client'],setup['headers']
    response=c.post('/demands',headers=h[1],json={'items':[{'date':setup['date'],'time_window':'下午','people':1}]})
    assert response.status_code==400
    assert c.get('/demands?mine=true',headers=h[1]).json()==[]


def test_demand_detail_exposes_precise_points_only_to_visible_driver(setup):
    s = setup; c, h = s['client'], s['headers']
    item = {'date': s['date'], 'time_window': '下午', 'people': 1,
            'pickup': '私密村口 (23.7,114.7)', 'dropoff': '学校南门 (23.0,113.4)'}
    oid = c.post('/demands', headers=h[1], json={'visibility': 'drivers', 'items': [item]}).json()[0]['id']
    public = next(x for x in c.get('/demands', headers=h[3]).json() if x['id'] == oid)
    assert 'pickup' not in public and 'dropoff' not in public
    detail = c.get(f'/demands/{oid}', headers=h[3])
    assert detail.status_code == 200
    assert detail.json()['pickup'] == item['pickup'] and detail.json()['dropoff'] == item['dropoff']
    assert 'contact_phone' not in detail.json()
    assert c.get(f'/demands/{oid}', headers=h[2]).status_code == 404
    selected = c.post('/demands', headers=h[1], json={'visibility': 'selected', 'selected_drivers': [4], 'items': [{**item, 'time_window': '上午'}]}).json()[0]['id']
    assert c.get(f'/demands/{selected}', headers=h[4]).status_code == 200
    assert c.get(f'/demands/{selected}', headers=h[3]).status_code == 404

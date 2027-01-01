from concurrent.futures import ThreadPoolExecutor
import importlib.util
from pathlib import Path

import pytest
from alembic.migration import MigrationContext
from alembic.operations import Operations
from sqlalchemy import select
from app.models import User, Occurrence, Agreement
from conftest import trip, demand, apply, driver_application


def candidate(s):
    c, h = s['client'], s['headers']
    assert c.post('/drivers/apply', headers=h[1], json=driver_application('白色商务车，人与车辆资料已上传。')).status_code == 200


def test_approval_opens_driver_space_and_preserves_passenger_session(setup):
    s = setup; c, h = s['client'], s['headers']
    candidate(s)
    r = c.post('/admin/users/1/approve', headers=h[5])
    assert r.status_code == 200 and r.json()['role'] == 'passenger'
    assert c.get('/me', headers=h[1]).json()['role'] == 'passenger'
    switched = c.post('/auth/switch-space', headers=h[1], json={'role':'driver'})
    assert switched.status_code == 200
    driver_header = {'Authorization': 'Bearer ' + switched.json()['token']}
    assert switched.json()['user']['account_id'] == 1
    assert switched.json()['user']['id'] != 1
    assert c.get('/me', headers=driver_header).json()['role'] == 'driver'
    assert c.post('/trips', headers=h[1], json={'date':s['date'],'time_window':'下午','origin':'河源','destination':'广州','capacity':3}).status_code == 403
    assert demand(s)
    assert c.post('/drivers/apply', headers=driver_header, json=driver_application()).status_code == 403
    assert c.post('/admin/users/1/reject', headers=h[5]).status_code == 409


@pytest.mark.parametrize('state', ['open', 'pending', 'confirmed', 'offline'])
def test_active_passenger_work_survives_opening_driver_space(setup, state):
    s = setup; c, h = s['client'], s['headers']
    candidate(s)
    o = demand(s)[0]['id'] if state != 'offline' else None
    a = None
    if state in ('pending', 'confirmed'):
        a = apply(s, trip(s), o)
        if state == 'confirmed':
            assert c.post(f'/agreements/{a}/confirm', headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    if state == 'offline':
        a = c.post(f'/trips/{trip(s)}/offline', headers=h[3], json={'name':'乘客甲','phone':'13800000001','people':1}).json()['id']
    r = c.post('/admin/users/1/approve', headers=h[5])
    assert r.status_code == 200
    with s['factory']() as db:
        assert db.get(User, 1).role == 'passenger'
        if a:
            assert db.get(Agreement, a).status == ('pending' if state == 'pending' else 'confirmed')
    switched = c.post('/auth/switch-space', headers=h[1], json={'role':'driver'})
    dh = {'Authorization':'Bearer ' + switched.json()['token']}
    assert c.get('/agreements', headers=dh).json() == []
    assert c.get('/demands?mine=true', headers=dh).json() == []
    if o:
        assert any(row['id'] == o for row in c.get('/demands?mine=true', headers=h[1]).json())


def test_rejection_stays_passenger_and_admin_cannot_become_driver(setup):
    s = setup; c, h = s['client'], s['headers']
    candidate(s)
    r = c.post('/admin/users/1/reject', headers=h[5], json={'reason': '车辆资料不清晰'})
    assert r.status_code == 200 and r.json()['role'] == 'passenger'
    notices = c.get('/notices', headers=h[1]).json()
    assert any('被驳回' in n['text'] and '车辆资料不清晰' in n['text'] for n in notices)
    assert demand(s)
    assert c.post('/drivers/apply', headers=h[5], json=driver_application('白色车，管理员申请应被拒绝。')).status_code == 403


def test_rejection_without_reason_keeps_default_notice(setup):
    s = setup; c, h = s['client'], s['headers']
    candidate(s)
    assert c.post('/admin/users/1/reject', headers=h[5]).status_code == 200
    notices = c.get('/notices', headers=h[1]).json()
    assert any('被驳回' in n['text'] and '申请资料未通过核查' in n['text'] for n in notices)


def test_driver_cannot_apply_or_be_registered_as_passenger(setup):
    s = setup; c, h = s['client'], s['headers']
    t = trip(s); o = demand(s)[0]['id']
    assert c.post(f'/trips/{t}/applications', headers=h[4], json={'occurrence_id':o}).status_code == 403
    for phone in ('13800000004','13800000005'):
        assert c.post(f'/trips/{t}/offline', headers=h[3], json={'name':'不能当乘客','phone':phone,'people':1}).status_code == 403


def test_approval_races_with_new_demand(setup):
    s = setup; c, h = s['client'], s['headers']; candidate(s)
    body={'items':[{'date':s['date'],'time_window':'下午','origin':'河源','destination':'广州','people':1}]}
    with ThreadPoolExecutor(2) as pool:
        approval = pool.submit(c.post, '/admin/users/1/approve', headers=h[5])
        creation = pool.submit(c.post, '/demands', headers=h[1], json=body)
        pair=(approval.result().status_code, creation.result().status_code)
    assert pair == (200,201)
    with s['factory']() as db:
        assert db.get(User,1).role == 'passenger'
        assert db.scalar(select(Occurrence.id).where(Occurrence.owner_id==1, Occurrence.status=='open')) is not None
        assert len(list(db.scalars(select(User).where(User.account_owner_id==1,User.role=='driver')))) == 1


def test_role_migration_refuses_conflicts_and_preserves_history(setup):
    s=setup
    item=demand(s)[0]['id']
    path=Path(__file__).parents[1]/'migrations/versions/7e34c110e04a_exclusive_roles.py'
    spec=importlib.util.spec_from_file_location('role_migration',path)
    module=importlib.util.module_from_spec(spec); spec.loader.exec_module(module)
    with s['factory']() as db:
        db.get(User,1).driver_status='approved'; db.commit()
        conn=db.connection()
        with Operations.context(MigrationContext.configure(conn)):
            with pytest.raises(RuntimeError, match='1'):
                module.upgrade()
        assert db.get(User,1).role=='passenger'
        db.get(Occurrence,item).status='cancelled'; db.commit()
        with Operations.context(MigrationContext.configure(db.connection())):
            module.upgrade()
        db.commit(); db.expire_all()
        assert db.get(User,1).role=='driver'
        assert db.get(Occurrence,item).status=='cancelled'
        assert db.get(User,5).role=='admin'

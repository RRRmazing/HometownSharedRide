from concurrent.futures import ThreadPoolExecutor

import pytest
from sqlalchemy import select

from app.models import Agreement, Trip, User
from conftest import apply, demand, trip


@pytest.mark.parametrize('source', ['application', 'offer'])
def test_explicit_offline_reuses_original_request_and_price(setup, source):
    s = setup
    c, h = s['client'], s['headers']
    tid, oid = trip(s), demand(s)[0]['id']
    if source == 'application':
        aid = apply(s, tid, oid)
    else:
        aid = c.post(f'/demands/{oid}/offer', headers=h[3], json={
            'trip_id': tid, 'total_price_cents': 13500, 'share_contact': True,
        }).json()['id']
    body = {'name': '乘客甲', 'phone': '13800000001', 'people': 1, 'occurrence_id': oid}
    with ThreadPoolExecutor(2) as pool:
        replies = list(pool.map(lambda _: c.post(f'/trips/{tid}/offline', headers=h[3], json=body), range(2)))
    assert [r.status_code for r in replies] == [200, 200], [r.text for r in replies]
    assert all(r.json()['id'] == aid for r in replies)
    if source == 'offer':
        assert all(r.json()['total_price_cents'] == 13500 for r in replies)
    with s['factory']() as db:
        assert db.get(Trip, tid).reserved == 1
        assert len(list(db.scalars(select(Agreement).where(Agreement.trip_id == tid)))) == 1


def test_private_demand_push_requires_owner_and_does_not_change_public_visibility(setup):
    s = setup
    c, h = s['client'], s['headers']
    tid = trip(s, 4)
    oid = demand(s, visibility='selected', selected=[3])[0]['id']
    r = c.post(f'/trips/{tid}/push-requests', headers=h[2], json={'occurrence_id': oid})
    assert r.status_code == 403
    assert c.get('/agreements', headers=h[4]).json() == []
    # The owner may explicitly send their own demand to a chosen driver;
    # this does not grant access through ordinary discovery lists.
    r = c.post(f'/trips/{tid}/push-requests', headers=h[1], json={'occurrence_id': oid})
    assert r.status_code == 201 and r.json()['status'] == 'pending'
    assert c.get('/demands', headers=h[4]).json() == []
    with s['factory']() as db:
        assert db.get(Trip, tid).reserved == 0


def test_old_trip_cannot_accept_requests_for_unavailable_driver(setup):
    s = setup
    tid, oid = trip(s), demand(s)[0]['id']
    # Historical unavailable accounts remain protected even though the admin
    # block/unblock feature has been removed.
    with s['factory'].begin() as db:
        db.get(User, 3).blocked = True
    r = s['client'].post(f'/trips/{tid}/applications', headers=s['headers'][1], json={'occurrence_id': oid})
    assert r.status_code == 409
    with s['factory']() as db:
        assert db.scalar(select(Agreement.id)) is None


def test_removed_admin_actions_preserve_driver_and_agreement(setup):
    s = setup
    c, h = s['client'], s['headers']
    tid, oid = trip(s), demand(s)[0]['id']
    aid = apply(s, tid, oid)
    assert c.post(f'/agreements/{aid}/confirm', headers=h[3]).status_code == 200
    for action in ('block', 'unblock'):
        assert c.post(f'/admin/users/3/{action}', headers=h[5]).status_code == 400
    with s['factory']() as db:
        assert not db.get(User, 3).blocked
        assert db.get(Agreement, aid).status == 'confirmed'
        assert db.get(Trip, tid).reserved == 1

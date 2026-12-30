import pytest
from sqlalchemy import select, text
from app.models import Trip, Occurrence, Agreement
from app.demo_places import demo_region, demo_point
from app.repair_demo_places import apply_sql, preview_sql, backup_sql
from conftest import demand, trip


def test_verified_public_pois_have_named_location_address_and_coordinates():
    point=demo_point('河源 · 家乡镇')
    assert '\n广东省河源市东源县' in point
    assert point.endswith('(23.803707,114.743095)')
    assert demo_region('河源 · 家乡镇')=='广东省 · 河源市 · 东源县'
    assert demo_region('用户自己的区域')=='用户自己的区域'


def test_demo_place_repair_preserves_user_points_and_seats_and_is_idempotent(setup):
    s=setup
    if s['factory'].kw['bind'].dialect.name!='postgresql':
        pytest.skip('Repair uses an explicit PostgreSQL transaction')
    tid=trip(s);oid=demand(s)[0]['id']
    with s['factory'].begin() as db:
        t=db.get(Trip,tid);t.origin='河源 · 家乡镇';t.destination='广州 · 大学城';t.reserved=1
        o=db.get(Occurrence,oid);o.origin=t.origin;o.destination=t.destination
        o.pickup='用户自己选择的地点\n广东省河源市某街道 (23.800000,114.740000)'
        o.dropoff=demo_point('广州 · 大学城')
        original=(o.pickup,o.dropoff,o.revision,o.date)
        a=Agreement(trip_id=tid,occurrence_id=oid,passenger_id=1,people=1,status='confirmed',date=o.date,time_window=o.time_window,origin=t.origin,destination=t.destination,pickup='镇中心广场东侧便利店',dropoff='大学城南地铁站D口')
        db.add(a);db.flush();aid=a.id
    with s['factory'].begin() as db:
        # Even backup output only contains allowlisted public legacy values.
        backup=db.execute(text(backup_sql())).mappings().all()
        assert '用户自己选择的地点' not in str(backup)
        db.execute(text(apply_sql()))
        db.expire_all();t=db.get(Trip,tid);o=db.get(Occurrence,oid);a=db.get(Agreement,aid)
        assert (o.pickup,o.dropoff,o.revision,o.date)==original
        assert (a.pickup,a.dropoff)==(o.pickup,o.dropoff)
        assert t.reserved==1 and a.status=='confirmed' and a.trip_id==tid
        assert t.origin=='广东省 · 河源市 · 东源县'
        assert dict(db.execute(text(preview_sql())).mappings().one())=={'trips':0,'occurrences':0,'agreements':0}
        db.execute(text(apply_sql()))
        assert db.get(Trip,tid).reserved==1

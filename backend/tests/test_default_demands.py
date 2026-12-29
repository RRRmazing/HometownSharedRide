from datetime import date
from sqlalchemy import select
from app.default_demands import add_default_demands
from app.models import Occurrence, DemandGroup, User
from app.tidy_demo import tidy


def test_default_cards_preserve_phone_structure_and_shift_dates(setup):
    with setup['factory'].begin() as db:
        rows = add_default_demands(db, 1, date(2027, 2, 1))
        assert len(rows) == 5
        assert len({o.group_id for o in rows}) == 3
        assert sorted(o.date for o in rows) == ['2027-02-01', '2027-02-01', '2027-02-04', '2027-02-06', '2027-02-11']
        outward, returning, single, first, second = rows
        assert returning.return_of_id == outward.id
        assert returning.source_occurrence_id == outward.id
        assert (returning.pickup, returning.dropoff) == (outward.dropoff, outward.pickup)
        assert first.group_id == second.group_id
        assert single.group_id != outward.group_id
        assert all(o.people == 1 and o.status == 'open' and o.ride_mode == 'carpool' for o in rows)
        assert returning.time_window == '时间随意'
        assert single.time_window == '20:00—21:00'
        assert '城柯段' in single.dropoff
        assert '23.791724,114.743455' in outward.pickup
        assert tidy(db)['retired']
        assert len(db.scalars(select(Occurrence)).all()) == 5


def test_enrich_does_not_add_primary_passenger_cards(setup):
    import pytest
    from app.seed_discovery import enrich
    if setup['factory'].kw['bind'].dialect.name != 'postgresql':
        pytest.skip('Rich demo uses PostgreSQL advisory locks')
    with setup['factory'].begin() as db:
        db.get(User, 2).role = 'driver'
        db.get(User, 2).driver_status = 'approved'
        db.get(User, 5).phone = '13800000009'
        rows = add_default_demands(db, 1, date(2027, 2, 1))
        before = {o.id: (o.pickup, o.dropoff, o.date, o.return_of_id) for o in rows}
    with setup['factory'].begin() as db:
        enrich(db)
        assert enrich(db) == {'already_seeded': True}
        after = {o.id: (o.pickup, o.dropoff, o.date, o.return_of_id) for o in db.scalars(select(Occurrence).where(Occurrence.owner_id == 1))}
        assert after == before
        assert len(db.scalars(select(DemandGroup).where(DemandGroup.owner_id == 1)).all()) == 3

import pytest
from sqlalchemy import select, func
from app.models import User, Trip, Post, Vouch, Audit
from app.seed_discovery import enrich


def test_rich_seed_uses_natural_copy_and_internal_idempotency(setup):
    factory = setup['factory']
    if factory.kw['bind'].dialect.name != 'postgresql':
        pytest.skip('Explicit additive seed uses PostgreSQL advisory locks')
    with factory.begin() as db:
        # Match the four base demo identities before exercising the additive seed.
        second = db.get(User, 2)
        second.role = 'driver'
        second.driver_status = 'approved'
        db.get(User, 5).phone = '13800000009'
    with factory.begin() as db:
        result = enrich(db)
        assert result['drivers_added'] == 6 and result['passengers_added'] == 6
        db.flush()
        for model, column in [(User, User.name), (Trip, Trip.note), (Post, Post.text), (Vouch, Vouch.note)]:
            assert all('演示' not in value and '虚构' not in value for value in db.scalars(select(column)))
        before = {m.__tablename__: db.scalar(select(func.count()).select_from(m)) for m in (User, Trip, Post, Audit)}
    with factory.begin() as db:
        assert enrich(db) == {'already_seeded': True}
        after = {m.__tablename__: db.scalar(select(func.count()).select_from(m)) for m in (User, Trip, Post, Audit)}
        assert before == after

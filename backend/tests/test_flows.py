from concurrent.futures import ThreadPoolExecutor
from datetime import date, timedelta
from sqlalchemy import select
from app.models import Trip, Agreement, Occurrence
from conftest import trip, demand, apply


def test_application_then_confirmation_and_cancellation(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]; a = apply(s, t, o)
    assert c.get("/trips", headers=h[1]).json()[0]["remaining"] == 3
    pending = c.get("/agreements", headers=h[3]).json()[0]
    assert "pickup" not in pending and "contact_phone" not in pending
    r = c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    assert r.status_code == 200, r.text
    assert r.json()["pickup"] == "私密上车地点"
    assert r.json()["pickup_time"] == ""
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    assert c.get("/trips", headers=h[1]).json()[0]["remaining"] == 2
    assert c.post(f"/agreements/{a}/cancel", headers=h[1]).status_code == 200
    assert c.post(f"/agreements/{a}/cancel", headers=h[1]).status_code == 200
    assert c.get("/trips", headers=h[1]).json()[0]["remaining"] == 3
    assert c.get("/demands", headers=h[3]).json()[0]["status"] == "open"


def test_last_seat_concurrency(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s, capacity=1)
    aa = [apply(s, t, demand(s, who=u)[0]["id"], who=u) for u in (1, 2)]
    with ThreadPoolExecutor(2) as pool:
        statuses = list(pool.map(lambda a: c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code, aa))
    assert sorted(statuses) == [200, 409]
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 1
        assert len(db.scalars(select(Agreement).where(Agreement.status == "confirmed")).all()) == 1


def test_same_request_double_confirm_does_not_double_deduct(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); a = apply(s, t, demand(s)[0]["id"])
    with ThreadPoolExecutor(2) as pool:
        results = list(pool.map(lambda _: c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code, range(2)))
    assert all(x in (200, 409) for x in results)
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 1


def test_one_occurrence_cannot_match_two_drivers(setup):
    s = setup; c, h = s["client"], s["headers"]
    t1, t2 = trip(s), trip(s, 4)
    o = demand(s)[0]["id"]
    a1, a2 = apply(s, t1, o), apply(s, t2, o)
    with ThreadPoolExecutor(2) as pool:
        results = list(pool.map(lambda args: c.post(f"/agreements/{args[0]}/confirm", headers=h[args[1]]).status_code, [(a1, 3), (a2, 4)]))
    assert sorted(results) == [200, 409]
    with s["factory"]() as db:
        assert db.get(Trip, t1).reserved + db.get(Trip, t2).reserved == 1


def test_offline_guest_idempotent(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s)
    body = {"name": "站外乘客", "phone": "13900000000", "people": 2}
    a = c.post(f"/trips/{t}/offline", headers=h[3], json=body)
    b = c.post(f"/trips/{t}/offline", headers=h[3], json=body)
    assert a.status_code == b.status_code == 200
    assert a.json()["id"] == b.json()["id"]
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 2


def test_offline_links_existing_application(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); a = apply(s, t, demand(s)[0]["id"])
    r = c.post(f"/trips/{t}/offline", headers=h[3], json={"name": "乘客甲", "phone": "13800000001", "people": 1})
    assert r.status_code == 200, r.text
    assert r.json()["id"] == a
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 1


def test_privacy_enforced_by_backend(setup):
    s = setup; c, h = s["client"], s["headers"]
    private = demand(s, visibility="drivers")[0]["id"]
    assert all(x["id"] != private for x in c.get("/demands", headers=h[2]).json())
    driver_items = c.get("/demands", headers=h[3]).json()
    assert any(x["id"] == private for x in driver_items)
    assert all("pickup" not in x for x in driver_items)
    selected = demand(s, who=2, visibility="selected", selected=[3])[0]["id"]
    assert all(x["id"] != selected for x in c.get("/demands", headers=h[4]).json())
    t = trip(s, 4)
    assert c.post(f"/trips/{t}/applications", headers=h[2], json={"occurrence_id": selected}).status_code == 403
    assert c.post(f"/demands/{selected}/offer", headers=h[4], json={"trip_id": t, "total_price_cents":12000, "share_contact":True}).status_code == 404


def test_recurring_partial_accept_and_single_cancel(setup):
    s = setup; c, h = s["client"], s["headers"]
    items = [{"date": str(date.today() + timedelta(days=i)), "time_window": "下午", "origin": "河源" if i % 2 else "广州", "destination": "广州" if i % 2 else "河源", "people": 1} for i in range(1, 9)]
    occurrences = demand(s, items=items)
    assert len(set(x["group_id"] for x in occurrences)) == 1
    t = trip(s)
    a = apply(s, t, occurrences[0]["id"])
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    assert len(c.get("/demands", headers=h[3]).json()) == 7
    assert c.post(f"/demands/{occurrences[0]['id']}/cancel", headers=h[1]).status_code == 200
    own = c.get("/demands?mine=true", headers=h[1]).json()
    assert sum(x["status"] == "cancelled" for x in own) == 1
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 0


def test_transfer_updates_both_seat_ledgers(setup):
    s = setup; c, h = s["client"], s["headers"]
    t1, t2 = trip(s), trip(s, 4)
    a = apply(s, t1, demand(s)[0]["id"])
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    tr = c.post(f"/agreements/{a}/transfer", headers=h[3], json={"target_trip_id": t2, "note": "改由陈师傅从镇上接"})
    assert tr.status_code == 200, tr.text
    with s["factory"]() as db:
        assert db.get(Trip, t1).reserved == 1 and db.get(Trip, t2).reserved == 0
    r = c.post(f"/transfers/{tr.json()['id']}/accept", headers=h[4])
    assert r.status_code == 200, r.text
    with s["factory"]() as db:
        assert db.get(Trip, t1).reserved == 0 and db.get(Trip, t2).reserved == 1
        assert db.get(Agreement, a).trip_id == t2
    notices = c.get("/notices", headers=h[1]).json()
    assert any("变更" in x["text"] for x in notices)


def test_transfer_insufficient_seats_preserves_original(setup):
    s = setup; c, h = s["client"], s["headers"]
    t1, t2 = trip(s), trip(s, 4, 1)
    a = apply(s, t1, demand(s)[0]["id"])
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    tr = c.post(f"/agreements/{a}/transfer", headers=h[3], json={"target_trip_id": t2}).json()["id"]
    c.post(f"/trips/{t2}/offline", headers=h[4], json={"name": "站外", "phone": "13900000000", "people": 1})
    assert c.post(f"/transfers/{tr}/accept", headers=h[4]).status_code == 409
    with s["factory"]() as db:
        assert db.get(Agreement, a).trip_id == t1
        assert db.get(Trip, t1).reserved == 1


def test_trip_cancellation_restores_demand(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]; a = apply(s, t, o)
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    r = c.post(f"/trips/{t}/status/cancelled", headers=h[3])
    assert r.status_code == 200, r.text
    with s["factory"]() as db:
        assert db.get(Occurrence, o).status == "open"
        assert db.get(Trip, t).reserved == 0
        assert db.get(Agreement, a).status == "cancelled"


def test_driver_offer_requires_passenger_consent(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]
    r = c.post(f"/demands/{o}/offer", headers=h[3], json={"trip_id": t, "total_price_cents":12000, "share_contact":True})
    assert r.status_code == 201
    a = r.json()["id"]
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 403
    assert c.post(f"/agreements/{a}/confirm", headers=h[1],json={"expected_price_cents":12000}).status_code == 200


def test_admin_admission_and_permissions(setup):
    s = setup; c, h = s["client"], s["headers"]
    assert c.get("/admin/users", headers=h[1]).status_code == 403
    assert c.post("/trips", headers=h[1], json={"date": s["date"], "time_window": "下午", "origin": "河源", "destination": "广州", "capacity": 3}).status_code == 403
    assert c.post("/drivers/apply", headers=h[1], json={"vehicle": "白色七座车", "evidence": "与管理员线下核查证件"}).status_code == 200
    assert c.post("/admin/users/1/approve", headers=h[5]).status_code == 409
    for i in (3, 4):
        assert c.post("/drivers/1/vouch", headers=h[i], json={"text": "同村认识多年"}).status_code == 200
    assert c.post("/admin/users/1/approve", headers=h[5]).status_code == 200
    assert c.post("/admin/users/2/block", headers=h[5]).status_code == 200
    assert c.get("/trips", headers=h[2]).status_code == 403


def test_other_user_cannot_read_or_mutate_agreement(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); a = apply(s, t, demand(s)[0]["id"])
    assert c.get("/agreements", headers=h[2]).json() == []
    assert c.post(f"/agreements/{a}/cancel", headers=h[2]).status_code == 403
    assert c.get(f"/agreements/{a}/history", headers=h[2]).status_code == 403
    assert c.post(f"/agreements/{a}/confirm", headers=h[4],json={"expected_price_cents":12000}).status_code == 403


def test_arrangement_update_notifies_without_new_confirmation(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); a = apply(s, t, demand(s)[0]["id"])
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    r = c.put(f"/agreements/{a}/arrangement", headers=h[3], json={"pickup": "广场东门", "pickup_time": "14:30", "note": "带一个行李箱"})
    assert r.status_code == 200 and r.json()["status"] == "confirmed"
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 1
    assert any("14:30" in x["text"] for x in c.get("/notices", headers=h[1]).json())

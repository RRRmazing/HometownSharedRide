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


def test_driver_silently_ignores_request_and_quote_clears_it(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]; a = apply(s, t, o)
    passenger_notices = len(c.get("/notices", headers=h[1]).json())
    driver_notices = len(c.get("/notices", headers=h[3]).json())
    assert c.post(f"/agreements/{a}/ignore", headers=h[1]).status_code == 403
    assert c.post(f"/agreements/{a}/ignore", headers=h[4]).status_code == 403
    r = c.post(f"/agreements/{a}/ignore", headers=h[3])
    assert r.status_code == 200, r.text
    driver_row = next(x for x in c.get("/agreements", headers=h[3]).json() if x["id"] == a)
    assert driver_row["status"] == "pending" and driver_row["driver_ignored"] is True
    assert len(c.get("/notices", headers=h[1]).json()) == passenger_notices
    assert len(c.get("/notices", headers=h[3]).json()) == driver_notices
    passenger_row = next(x for x in c.get("/agreements", headers=h[1]).json() if x["id"] == a)
    assert passenger_row["status"] == "pending"
    r = c.put(f"/agreements/{a}/quote", headers=h[3], json={"total_price_cents": 12000, "share_contact": True})
    assert r.status_code == 200, r.text
    assert r.json()["source"] == "driver_offer" and r.json()["driver_ignored"] is False


def test_offline_guest_without_phone_and_note_updates_seats(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s)
    r = c.post(f"/trips/{t}/offline", headers=h[3], json={"name": "村口老王", "people": 2, "note": "在镇口上车"})
    assert r.status_code == 200, r.text
    row = r.json()
    assert row["status"] == "confirmed" and row["note"] == "在镇口上车" and row["passenger_name"] == "村口老王"
    trip_row = next(x for x in c.get("/trips?mine=true", headers=h[3]).json() if x["id"] == t)
    assert trip_row["reserved"] == 2 and trip_row["remaining"] == 1
    again = c.post(f"/trips/{t}/offline", headers=h[3], json={"name": "村口老王", "people": 2, "note": "在镇口上车"})
    assert again.status_code == 409 or again.json()["id"] == row["id"]
    assert next(x for x in c.get("/trips?mine=true", headers=h[3]).json() if x["id"] == t)["reserved"] == 2
    assert c.post(f"/trips/{t}/offline", headers=h[3], json={"name": "坏人", "people": 1, "phone": "123"}).status_code == 422


def test_trip_batch_return_link_and_validation(setup):
    s = setup; c, h = s["client"], s["headers"]
    day = s["date"]
    r = c.post("/trips/batch", headers=h[3], json={"items": [
        {"date": day, "time_window": "09:00—11:00", "origin": "广东省 · 河源市 · 东源县", "destination": "广东省 · 广州市 · 天河区", "capacity": 3},
        {"date": day, "time_window": "09:30—11:30", "origin": "广东省 · 河源市 · 东源县", "destination": "广东省 · 广州市 · 天河区", "capacity": 2},
    ]})
    assert r.status_code == 201, r.text
    out = r.json()
    assert out[0]["group_id"] == out[0]["id"] == out[1]["group_id"] and out[0]["group_id"] != out[1]["id"]
    ret = c.post("/trips/batch", headers=h[3], json={"items": [
        {"date": day, "time_window": "18:00—20:00", "origin": "广东省 · 广州市 · 天河区", "destination": "广东省 · 河源市 · 东源县", "capacity": 3, "return_of_id": out[0]["id"]},
    ]})
    assert ret.status_code == 201, ret.text
    back = ret.json()[0]
    assert back["return_of_id"] == out[0]["id"] and back["group_id"] == out[0]["group_id"]
    bad_route = c.post("/trips", headers=h[3], json={"date": day, "time_window": "20:00", "origin": "广东省 · 河源市 · 东源县", "destination": "广东省 · 广州市 · 天河区", "capacity": 3, "return_of_id": out[1]["id"]})
    assert bad_route.status_code == 409
    dup = c.post("/trips", headers=h[3], json={"date": day, "time_window": "21:00", "origin": "广东省 · 广州市 · 天河区", "destination": "广东省 · 河源市 · 东源县", "capacity": 3, "return_of_id": out[0]["id"]})
    assert dup.status_code == 409
    other = c.post("/trips", headers=h[4], json={"date": day, "time_window": "20:00", "origin": "广东省 · 广州市 · 天河区", "destination": "广东省 · 河源市 · 东源县", "capacity": 3, "return_of_id": out[1]["id"]})
    assert other.status_code == 409


def test_linked_return_blocks_material_edit_but_allows_note_and_capacity(setup):
    s = setup; c, h = s["client"], s["headers"]
    day = s["date"]
    out = c.post("/trips", headers=h[3], json={"date": day, "time_window": "09:00—11:00", "origin": "A区", "destination": "B区", "capacity": 3, "note": "去程"}).json()
    back = c.post("/trips", headers=h[3], json={"date": day, "time_window": "18:00—20:00", "origin": "B区", "destination": "A区", "capacity": 3, "return_of_id": out["id"]}).json()
    changed_time = c.put(f"/trips/{out['id']}", headers=h[3], json={"date": day, "time_window": "10:00—12:00", "origin": "A区", "destination": "B区", "capacity": 3, "note": "去程"})
    assert changed_time.status_code == 409
    changed_route = c.put(f"/trips/{back['id']}", headers=h[3], json={"date": day, "time_window": "18:00—20:00", "origin": "C区", "destination": "A区", "capacity": 3, "return_of_id": back["id"]})
    assert changed_route.status_code == 409
    ok_note = c.put(f"/trips/{out['id']}", headers=h[3], json={"date": day, "time_window": "09:00—11:00", "origin": "A区", "destination": "B区", "capacity": 4, "note": "更新备注"})
    assert ok_note.status_code == 200 and ok_note.json()["capacity"] == 4 and ok_note.json()["note"] == "更新备注"
    assert c.post(f"/trips/{back['id']}/status/cancelled", headers=h[4]).status_code == 403
    assert c.post(f"/trips/{out['id']}/status/cancelled", headers=h[3]).status_code == 200
    with s["factory"]() as db:
        assert db.get(Trip, out["id"]).status == "cancelled"
        kept = db.get(Trip, back["id"])
        assert kept.status == "open" and kept.return_of_id is None
    assert c.post(f"/trips/{back['id']}/status/cancelled", headers=h[3]).status_code == 200

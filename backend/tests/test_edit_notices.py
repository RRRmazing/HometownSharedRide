from datetime import date, timedelta

from conftest import apply, demand, trip


def test_notice_categories_and_scoped_read(setup):
    s = setup
    c, h = s["client"], s["headers"]
    o = demand(s)[0]["id"]
    assert c.post(f"/demands/{o}/interest", headers=h[3], json={"total_price_cents":12000,"share_contact":True}).status_code == 200
    a = apply(s, trip(s), o)
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200

    passenger_notices = c.get("/notices", headers=h[1]).json()
    assert {n["category"] for n in passenger_notices} >= {"request", "change"}
    assert all("category" in n for n in passenger_notices)
    request_notice = next(n for n in passenger_notices if n["category"] == "request")
    assert request_notice["read"] is False

    r = c.post("/notices/read", headers=h[1], json={"category": "change"})
    assert r.status_code == 200 and r.json()["category"] == "change"
    after = c.get("/notices", headers=h[1]).json()
    assert all(n["read"] for n in after if n["category"] == "change")
    assert next(n for n in after if n["id"] == request_notice["id"])["read"] is False

    assert c.get("/notices?category=change", headers=h[1]).json()
    assert all(n["category"] == "change" for n in c.get("/notices?category=change", headers=h[1]).json())
    assert c.post("/notices/read", headers=h[1], json={}).status_code == 200
    assert all(n["read"] for n in c.get("/notices", headers=h[1]).json())
    assert c.get("/notices?category=bad", headers=h[1]).status_code == 400


def test_edit_trip_rules_and_snapshot(setup):
    s = setup
    c, h = s["client"], s["headers"]
    t = trip(s)
    base = {"date": s["date"], "time_window": "上午", "origin": "河源东", "destination": "广州南", "capacity": 4, "note": "可带行李箱"}
    assert c.put(f"/trips/{t}", headers=h[4], json=base).status_code == 403
    r = c.put(f"/trips/{t}", headers=h[3], json=base)
    assert r.status_code == 200 and r.json()["time_window"] == "上午" and r.json()["capacity"] == 4

    o = demand(s, people=2)[0]["id"]
    a = apply(s, t, o)
    material = {**base, "date": s["date"], "time_window": "下午", "origin": "河源", "destination": "广州"}
    assert c.put(f"/trips/{t}", headers=h[3], json=material).status_code == 409
    changed_capacity = {**base, "capacity": 2, "note": "新备注"}
    assert c.put(f"/trips/{t}", headers=h[3], json=changed_capacity).status_code == 200
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    too_small = {**changed_capacity, "capacity": 1}
    assert c.put(f"/trips/{t}", headers=h[3], json=too_small).status_code == 409
    assert c.post(f"/agreements/{a}/cancel", headers=h[3]).status_code == 200
    # cancelled agreement left no confirmed/pending agreement on the trip
    after_reject = c.put(f"/trips/{t}", headers=h[3], json=material)
    assert after_reject.status_code == 200

    # Historical agreement keeps its original snapshot after the trip is edited.
    agreements = c.get("/agreements", headers=h[1]).json()
    old = next(x for x in agreements if x["id"] == a)
    assert old["time_window"] == "上午" and old["origin"] == "河源东" and old["destination"] == "广州南"
    assert old["status"] == "cancelled"


def test_edit_demand_rules(setup):
    s = setup
    c, h = s["client"], s["headers"]
    o = demand(s)[0]["id"]
    changed = {"date": s["date"], "time_window": "上午", "origin": "河源东", "destination": "广州南", "people": 2,
               "pickup": "新上车点", "dropoff": "新下车点", "visibility": "drivers", "selected_drivers": []}
    assert c.put(f"/demands/{o}", headers=h[3], json=changed).status_code == 403
    r = c.put(f"/demands/{o}", headers=h[1], json=changed)
    assert r.status_code == 200 and r.json()["visibility"] == "drivers" and r.json()["people"] == 2
    t = trip(s)
    a = apply(s, t, o)
    assert c.put(f"/demands/{o}", headers=h[1], json=changed).status_code == 409
    assert c.post(f"/agreements/{a}/reject", headers=h[3]).status_code == 200
    assert c.put(f"/demands/{o}", headers=h[1], json={**changed, "time_window": "上午9点"}).status_code == 200

    matched = demand(s)[0]["id"]
    a2 = apply(s, t, matched)
    assert c.post(f"/agreements/{a2}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    assert c.put(f"/demands/{matched}", headers=h[1], json={**changed, "destination": "深圳"}).status_code == 409

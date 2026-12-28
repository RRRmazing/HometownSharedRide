from datetime import date, timedelta

from conftest import apply, demand, trip


def test_driver_discover_favorites_date_search_and_schedule(setup):
    s = setup
    c, h = s["client"], s["headers"]
    t3 = trip(s, who=3)
    t4 = trip(s, who=4)
    later = str(date.today() + timedelta(days=5))
    r = c.post("/trips", headers=h[3], json={"date": later, "time_window": "上午", "origin": "河源", "destination": "深圳", "capacity": 3})
    assert r.status_code == 201

    rows = c.get("/drivers/discover", headers=h[1]).json()
    ids = [x["id"] for x in rows]
    assert 3 in ids and 4 in ids and 5 not in ids
    assert all({"activity", "favorite", "trip_count", "next_trip_date"} <= set(x) for x in rows)
    by_date = c.get(f"/drivers/discover?date={s['date']}", headers=h[1]).json()
    assert {x["id"] for x in by_date} == {3, 4}
    assert {x["id"] for x in c.get("/drivers/discover?date=" + str(date.today() + timedelta(days=1)), headers=h[1]).json()} == {3, 4}
    name3 = next(x["name"] for x in rows if x["id"] == 3)
    searched = c.get("/drivers/discover", params={"q": name3}, headers=h[1]).json()
    assert [x["id"] for x in searched] == [3]
    assert c.get("/drivers/discover?q=没有这个车主", headers=h[1]).json() == []
    assert c.get(f"/drivers/discover?date={date.today() - timedelta(days=1)}", headers=h[1]).status_code == 400

    assert c.put("/me/favorite-drivers/4", headers=h[1]).json()["favorite"] is True
    assert c.put("/me/favorite-drivers/4", headers=h[1]).status_code == 200
    assert c.put("/me/favorite-drivers/3", headers=h[3]).status_code == 403
    assert c.put("/me/favorite-drivers/3", headers=h[5]).status_code == 403
    fav_first = c.get("/drivers/discover?favorites_first=true", headers=h[1]).json()
    assert fav_first[0]["id"] == 4 and fav_first[0]["favorite"] is True
    normal = c.get("/drivers/discover?favorites_first=false", headers=h[1]).json()
    assert normal[0]["id"] == 3
    assert c.delete("/me/favorite-drivers/4", headers=h[1]).json()["favorite"] is False
    assert c.get("/drivers/discover", headers=h[1]).json()[0]["favorite"] is False

    schedule = c.get("/drivers/3/schedule", headers=h[1])
    assert schedule.status_code == 200
    body = schedule.json()
    assert body["driver"]["id"] == 3 and body["driver"]["name"]
    assert [t["date"] for t in body["trips"]] == sorted(t["date"] for t in body["trips"])
    assert len(body["trips"]) == 2
    assert c.get("/drivers/5/schedule", headers=h[1]).status_code == 404


def test_driver_activity_uses_recent_confirmed_and_upcoming(setup):
    s = setup
    c, h = s["client"], s["headers"]
    t = trip(s, who=3)
    trip(s, who=4)
    o = demand(s)[0]["id"]
    a = apply(s, t, o)
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    rows = c.get("/drivers/discover", headers=h[1]).json()
    d3 = next(x for x in rows if x["id"] == 3)
    d4 = next(x for x in rows if x["id"] == 4)
    assert d3["recent_agreements"] == 1 and d3["upcoming_open_trips"] == 1
    assert d3["activity"] == 10.0
    assert d4["activity"] == 6.0
    assert [x["id"] for x in rows][:2] == [3, 4]


def test_push_existing_demand_requires_driver_acceptance(setup):
    s = setup
    c, h = s["client"], s["headers"]
    t = trip(s, who=3)
    o = demand(s)[0]["id"]
    r = c.post(f"/trips/{t}/push-requests", headers=h[1], json={"occurrence_id": o})
    assert r.status_code == 201, r.text
    pushed = r.json()
    assert pushed["status"] == "pending" and pushed["source"] == "passenger_push"
    mine = c.get("/trips?mine=true", headers=h[3]).json()
    assert next(x for x in mine if x["id"] == t)["reserved"] == 0
    assert c.post(f"/trips/{t}/push-requests", headers=h[1], json={"occurrence_id": o}).json()["id"] == pushed["id"]
    assert c.post(f"/agreements/{pushed['id']}/confirm", headers=h[4],json={"expected_price_cents":12000}).status_code == 403
    assert c.post(f"/agreements/{pushed['id']}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200
    mine = c.get("/trips?mine=true", headers=h[3]).json()
    assert next(x for x in mine if x["id"] == t)["reserved"] == 1
    assert c.post(f"/trips/{t}/push-requests", headers=h[1], json={"occurrence_id": o}).json()["id"] == pushed["id"]
    assert next(x for x in c.get("/trips?mine=true", headers=h[3]).json() if x["id"] == t)["reserved"] == 1
    assert any(n["category"] == "request" for n in c.get("/notices", headers=h[3]).json())
    assert any(n["category"] == "change" for n in c.get("/notices", headers=h[1]).json())


def test_private_demand_can_be_explicitly_pushed_and_batch_trip_creation(setup):
    s = setup
    c, h = s["client"], s["headers"]
    o = demand(s, visibility="selected", selected=[4])[0]["id"]
    t3 = trip(s, who=3)
    r = c.post(f"/trips/{t3}/push-requests", headers=h[1], json={"occurrence_id": o})
    assert r.status_code == 201
    future_dates = [str(date.today() + timedelta(days=i)) for i in (1, 8, 15)]
    items = [{"date": d, "time_window": "上午", "origin": "河源", "destination": "广州", "capacity": 3, "note": "批量"} for d in future_dates]
    r = c.post("/trips/batch", headers=h[3], json={"items": items})
    assert r.status_code == 201 and [x["date"] for x in r.json()] == future_dates
    assert c.post("/trips/batch", headers=h[1], json={"items": items}).status_code == 403
    assert c.post("/trips/batch", headers=h[3], json={"items": [items[0], items[0]]}).status_code == 400
    assert c.post("/trips/batch", headers=h[3], json={"items": [{**items[0], "date": str(date.today() - timedelta(days=1))}]}).status_code == 400

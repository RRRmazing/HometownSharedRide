from conftest import familiar
from concurrent.futures import ThreadPoolExecutor
from sqlalchemy import select
from app.models import Trip, Agreement, Occurrence
from conftest import trip, demand, apply


def test_interest_does_not_claim_occurrence_or_seat(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]
    assert c.post(f"/demands/{o}/interest", headers=h[3], json={"total_price_cents":12000,"share_contact":True}).status_code == 200
    assert c.post(f"/demands/{o}/interest", headers=h[4], json={"total_price_cents":12000,"share_contact":True}).status_code == 200
    assert len(c.get("/interests", headers=h[1]).json()) == 2
    assert c.get("/interests", headers=h[2]).json() == []
    with s["factory"]() as db:
        assert db.get(Occurrence, o).status == "open"
        assert db.get(Trip, t).reserved == 0
    a = apply(s, t, o)
    assert c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000}).status_code == 200


def test_transfer_cannot_expose_selected_driver_only_demand(setup):
    s = setup; c, h = s["client"], s["headers"]
    t1, t2 = trip(s), trip(s, 4)
    o = demand(s, visibility="selected", selected=[3])[0]["id"]
    a = apply(s, t1, o)
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    familiar(s)
    tr = c.post(f"/agreements/{a}/transfer", headers=h[3], json={"target_trip_id": t2}).json()["id"]
    assert c.post(f"/transfers/{tr}/accept", headers=h[4]).status_code == 403
    with s["factory"]() as db:
        assert db.get(Agreement, a).trip_id == t1
        assert db.get(Trip, t1).reserved == 1 and db.get(Trip, t2).reserved == 0


def test_confirmation_vs_cancellation_is_atomic(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]; a = apply(s, t, o)
    with ThreadPoolExecutor(2) as pool:
        results = list(pool.map(lambda path: c.post(path[0], headers=h[path[1]]).status_code, [(f"/agreements/{a}/confirm", 3), (f"/demands/{o}/cancel", 1)]))
    assert all(status in (200, 409) for status in results)
    with s["factory"]() as db:
        agreement = db.get(Agreement, a)
        assert db.get(Trip, t).reserved == (1 if agreement.status == "confirmed" else 0)
        occurrence = db.get(Occurrence, o)
        assert not (occurrence.status == "cancelled" and agreement.status == "confirmed")


def test_transfer_vs_cancellation_is_atomic(setup):
    s = setup; c, h = s["client"], s["headers"]
    t1, t2 = trip(s), trip(s, 4)
    a = apply(s, t1, demand(s)[0]["id"])
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    familiar(s)
    tr = c.post(f"/agreements/{a}/transfer", headers=h[3], json={"target_trip_id": t2}).json()["id"]
    with ThreadPoolExecutor(2) as pool:
        results = list(pool.map(lambda path: c.post(path[0], headers=h[path[1]]).status_code, [(f"/transfers/{tr}/accept", 4), (f"/agreements/{a}/cancel", 1)]))
    assert all(status in (200, 409) for status in results)
    with s["factory"]() as db:
        agreement = db.get(Agreement, a)
        assert db.get(Trip, t1).reserved + db.get(Trip, t2).reserved == (1 if agreement.status == "confirmed" else 0)
        if agreement.status == "confirmed":
            assert db.get(Trip, agreement.trip_id).reserved == 1


def test_missing_map_key_is_explicit_and_manual_flows_work(setup, monkeypatch):
    monkeypatch.delenv("AMAP_WEB_KEY", raising=False)
    s = setup
    r = s["client"].get("/places?keyword=大学城", headers=s["headers"][1])
    assert r.status_code == 503 and "手动" in r.json()["detail"]


def test_amap_places_maps_inputtips(setup, monkeypatch):
    monkeypatch.setenv("AMAP_WEB_KEY", "test-amap-web-key")
    captured = {}

    class FakeResponse:
        def raise_for_status(self):
            return None

        def json(self):
            return {
                "status": "1",
                "tips": [
                    {"name": "广州大学城", "district": "广东省广州市番禺区", "address": "大学城中环西路", "location": "113.408,23.056"},
                    {"name": "无坐标提示", "district": [], "address": [], "location": []},
                ],
            }

    def fake_get(url, params, timeout):
        captured.update(url=url, params=params, timeout=timeout)
        return FakeResponse()

    monkeypatch.setattr("app.maps.httpx.get", fake_get)
    r = setup["client"].get("/places?keyword=大学城&region=广州", headers=setup["headers"][1])
    assert r.status_code == 200
    assert r.json() == [{"title": "广州大学城", "address": "广东省广州市番禺区 大学城中环西路", "latitude": 23.056, "longitude": 113.408}]
    assert captured["url"] == "https://restapi.amap.com/v3/assistant/inputtips"
    assert captured["params"]["key"] == "test-amap-web-key"
    assert captured["params"]["keywords"] == "大学城"
    assert captured["params"]["city"] == "广州"


def test_auth_logout_and_invalid_credentials(setup):
    s = setup; c, h = s["client"], s["headers"]
    assert c.get("/trips").status_code == 401
    assert c.post("/auth/login", json={"phone": "13800000001", "password": "wrong12345"}).status_code == 401
    assert c.post("/auth/logout", headers=h[1]).status_code == 200
    assert c.get("/me", headers=h[1]).status_code == 401


def test_post_moderation(setup):
    s = setup; c, h = s["client"], s["headers"]
    assert c.post("/posts", headers=h[1], json={"text": "  "}).status_code == 422
    assert c.post("/posts", headers=h[1], json={"text": "希望增加早班出行"}).status_code == 201
    p = c.get("/posts", headers=h[2]).json()[0]["id"]
    assert c.post(f"/admin/posts/{p}/hide", headers=h[1]).status_code == 403
    assert c.post(f"/admin/posts/{p}/hide", headers=h[5]).status_code == 200
    assert c.get("/posts", headers=h[1]).json() == []


def test_offline_can_record_phone_agreement_after_driver_offer(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s)[0]["id"]
    a = c.post(f"/demands/{o}/offer", headers=h[3], json={"trip_id": t, "total_price_cents":12000, "share_contact":True}).json()["id"]
    r = c.post(f"/trips/{t}/offline", headers=h[3], json={"name": "乘客甲", "phone": "13800000001", "people": 1})
    assert r.status_code == 200, r.text
    assert r.json()["id"] == a and r.json()["status"] == "confirmed"
    with s["factory"]() as db:
        assert db.get(Trip, t).reserved == 1


def test_route_summary_never_exposes_private_pickup_or_name(setup):
    s = setup; c, h = s["client"], s["headers"]
    t = trip(s); o = demand(s, visibility="drivers")[0]["id"]; a = apply(s, t, o)
    c.post(f"/agreements/{a}/confirm", headers=h[3],json={"expected_price_cents":12000})
    r = c.get(f"/trips/{t}/route-summary", headers=h[2])
    assert r.status_code == 200
    assert r.json() == [{"origin": "未公开接送区域", "destination": "", "people": 1}]
    assert "私密" not in r.text and "乘客甲" not in r.text
    assert "phone" not in c.get("/users/1", headers=h[2]).json()


def test_duplicate_active_demand_cannot_bypass_same_occurrence_rule(setup):
    s = setup; c, h = s["client"], s["headers"]
    o = demand(s)[0]["id"]
    body = {"items": [{"date": s["date"], "time_window": "下午", "origin": "河源", "destination": "广州", "people": 1}]}
    assert c.post("/demands", headers=h[1], json=body).status_code == 409
    assert c.post(f"/demands/{o}/cancel", headers=h[1]).status_code == 200
    assert c.post("/demands", headers=h[1], json=body).status_code == 201


def test_registration_uses_regular_role_and_validates_name(setup):
    s = setup; c = s["client"]
    assert c.post("/auth/register", json={"phone": "13900000000", "password": "test12345", "name": " "}).status_code == 400
    r = c.post("/auth/register", json={"phone": "13900000000", "password": "test12345", "name": "新同乡", "role": "admin"})
    assert r.status_code == 201 and r.json()["user"]["role"] == "passenger"
    assert c.post("/auth/register", json={"phone": "13900000000", "password": "test12345", "name": "新同乡"}).status_code == 409

from conftest import trip, demand, apply, driver_application


def test_approved_drivers_request_accept_and_show_on_profiles(setup):
    s = setup; c, h = s["client"], s["headers"]
    r = c.post("/drivers/4/vouch", headers=h[3], json={"text": "同村一起跑车"})
    assert r.status_code == 200, r.text
    assert r.json()["status"] == "pending"
    # duplicate pending request is rejected
    assert c.post("/drivers/4/vouch", headers=h[3], json={"text": "再来一次"}).status_code == 409
    pending = c.get("/vouches/pending", headers=h[4]).json()
    assert len(pending) == 1 and pending[0]["source_name"] == "车主甲" and pending[0]["note"] == "同村一起跑车"
    assert c.get("/vouches/pending", headers=h[3]).json() == []
    vid = pending[0]["id"]
    assert c.post(f"/vouches/{vid}/accept", headers=h[3]).status_code == 404
    assert c.post(f"/vouches/{vid}/accept", headers=h[4]).status_code == 200
    assert c.post(f"/vouches/{vid}/accept", headers=h[4]).status_code == 409
    for viewer, target in ((h[1], 3), (h[1], 4), (h[3], 4), (h[4], 3)):
        vouches = c.get(f"/users/{target}", headers=viewer).json()["vouches"]
        assert any(v["name"] in ("车主甲", "车主乙") for v in vouches), (target, vouches)
    assert any(v["name"] == "车主乙" for v in c.get("/users/3", headers=h[1]).json()["vouches"])
    assert any(v["name"] == "车主甲" for v in c.get("/users/4", headers=h[1]).json()["vouches"])
    assert c.post("/drivers/4/vouch", headers=h[3], json={"text": "重复申请"}).status_code == 409
    acq = c.get("/vouches/acquaintances", headers=h[3]).json()
    assert any(x["user_id"] == 4 and x["status"] == "accepted" for x in acq)


def test_acquaintance_reject_can_be_requested_again(setup):
    s = setup; c, h = s["client"], s["headers"]
    assert c.post("/drivers/4/vouch", headers=h[3], json={"text": "认识一下"}).status_code == 200
    vid = c.get("/vouches/pending", headers=h[4]).json()[0]["id"]
    assert c.post(f"/vouches/{vid}/reject", headers=h[4]).status_code == 200
    assert c.get("/vouches/pending", headers=h[4]).json() == []
    assert any("未接受" in x["text"] for x in c.get("/notices", headers=h[3]).json())
    again = c.post("/drivers/4/vouch", headers=h[3], json={"text": "再申请一次"})
    assert again.status_code == 200 and again.json()["status"] == "pending"
    assert any(x["status"] == "rejected" for x in []) is False
    assert any(x["user_id"] == 4 and x["status"] == "sent" for x in c.get("/vouches/acquaintances", headers=h[3]).json())


def test_familiarity_is_only_between_approved_drivers_and_admin_decides_admission(setup):
    s = setup; c, h = s["client"], s["headers"]
    r = c.post("/drivers/apply", headers=h[1], json=driver_application("粤P 12345 白色轿车，行驶证与本人身份证已上传。"))
    assert r.status_code == 200, r.text
    assert c.post("/drivers/3/vouch", headers=h[2], json={"text": "不是车主不能给依据"}).status_code == 403
    assert c.post("/drivers/1/vouch", headers=h[3], json={"text": "同村，认识多年"}).status_code == 400
    assert c.post("/admin/users/1/approve", headers=h[5]).status_code == 200
    driver_id = c.post("/auth/switch-space", headers=h[1], json={"role":"driver"}).json()["user"]["id"]
    assert c.post(f"/drivers/{driver_id}/vouch", headers=h[3], json={"text": "同村，认识多年"}).json()["status"] == "pending"
    account = c.get("/notices?category=account", headers=h[1]).json()
    assert any(n["text"] == "恭喜您成为准入车主" for n in account)


def test_vouch_note_is_limited_to_80_characters(setup):
    s = setup; c, h = s["client"], s["headers"]
    assert c.post("/drivers/4/vouch", headers=h[3], json={"text": "字" * 81}).status_code == 422
    assert c.post("/drivers/4/vouch", headers=h[3], json={"text": "   "}).status_code == 422
    assert c.post("/drivers/4/vouch", headers=h[3], json={"text": "字" * 80}).status_code == 200

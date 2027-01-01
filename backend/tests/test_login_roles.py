def login(s, phone, role=None, password='test12345'):
    body = {'phone': phone, 'password': password}
    if role is not None:
        body['role'] = role
    return s['client'].post('/auth/login', json=body)


def test_member_tab_accepts_passenger_and_driver_but_not_admin(setup):
    s = setup
    for phone, role in [('13800000001', 'passenger'), ('13800000003', 'driver')]:
        r = login(s, phone, 'passenger_driver')
        assert r.status_code == 200, r.text
        assert r.json()['user']['role'] == role
    r = login(s, '13800000005', 'passenger_driver')
    assert r.status_code == 403
    assert '管理员标签' in r.json()['detail']


def test_admin_tab_accepts_only_admin(setup):
    s = setup
    r = login(s, '13800000005', 'admin')
    assert r.status_code == 200, r.text
    assert r.json()['user']['role'] == 'admin'
    for phone in ('13800000001', '13800000003'):
        r = login(s, phone, 'admin')
        assert r.status_code == 403
        assert '不是管理员账号' in r.json()['detail']


def test_login_without_role_stays_compatible_and_wrong_password_checked_first(setup):
    s = setup
    assert login(s, '13800000003').status_code == 200
    assert login(s, '13800000001', 'admin', password='wrongpass').status_code == 401
    assert s['client'].post('/auth/login', json={'phone': '13800000001', 'password': 'test12345', 'role': 'driver'}).status_code == 422


def test_registration_creates_passenger_only(setup):
    s = setup
    r = s['client'].post('/auth/register', json={'phone': '13900000444', 'name': '新乘客', 'password': 'test12345', 'role': 'passenger_driver'})
    assert r.status_code == 201 and r.json()['user']['role'] == 'passenger'
    r = s['client'].post('/auth/register', json={'phone': '13900000445', 'name': '新车主', 'password': 'test12345', 'role': 'admin'})
    assert r.status_code == 201 and r.json()['user']['role'] == 'passenger'
    assert login(s, '13900000445', 'admin').status_code == 403
    assert login(s, '13900000445', 'passenger_driver').status_code == 200
    r = s['client'].post('/auth/register', json={'phone': '13900000444', 'name': '重复', 'password': 'test12345'})
    assert r.status_code == 409

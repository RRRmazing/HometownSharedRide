from conftest import driver_application
from app.application_materials import PHOTO_KINDS, demo_photo_png, valid_photo


def test_driver_application_requires_note_and_four_photo_kinds(setup):
    s = setup; c, h = s['client'], s['headers']
    body = driver_application('白色轿车，周末往返河源广州。')
    assert c.post('/drivers/apply', headers=h[1], json={**body, 'note': '  '}).status_code == 422
    assert c.post('/drivers/apply', headers=h[1], json={'note': '白色轿车', 'photos': body['photos'][:3]}).status_code == 422
    duplicate = {**body, 'photos': [*body['photos'][:3], body['photos'][0]]}
    assert c.post('/drivers/apply', headers=h[1], json=duplicate).status_code == 400
    not_image = {**body, 'photos': [{**p, 'data_base64': 'aGVsbG8gd29ybGQhISEhISEhISE='} for p in body['photos']]}
    assert c.post('/drivers/apply', headers=h[1], json=not_image).status_code == 400
    assert c.get('/me', headers=h[1]).json()['driver_status'] == 'none'


def test_application_photos_are_private_and_admin_can_view_them(setup):
    s = setup; c, h = s['client'], s['headers']
    body = driver_application('白色七座车，已上传身份证、驾驶证、行驶证和车辆照片。')
    r = c.post('/drivers/apply', headers=h[1], json=body)
    assert r.status_code == 200 and r.json()['driver_status'] == 'pending'
    assert 'photos' not in c.get('/users/1', headers=h[1]).json()
    assert 'photos' not in c.get('/me', headers=h[1]).json()
    assert c.get('/admin/users', headers=h[1]).status_code == 403
    user1 = next(x for x in c.get('/admin/users', headers=h[5]).json() if x['id'] == 1)
    assert [p['kind'] for p in user1['photos']] == list(PHOTO_KINDS)
    assert user1['vehicle_evidence'] == body['note']
    photo_id = user1['photos'][0]['id']
    assert c.get(f'/admin/users/1/photos/{photo_id}', headers=h[1]).status_code == 403
    assert c.get(f'/admin/users/2/photos/{photo_id}', headers=h[5]).status_code == 404
    photo = c.get(f'/admin/users/1/photos/{photo_id}', headers=h[5])
    assert photo.status_code == 200 and photo.headers['content-type'].startswith('image/png')
    assert photo.content.startswith(b'\x89PNG')
    assert photo.headers['cache-control'] == 'private, no-store'
    # Re-applying replaces the four materials instead of accumulating duplicates.
    assert c.post('/drivers/apply', headers=h[1], json=driver_application('更新后的车辆备注。')).status_code == 200
    refreshed = next(x for x in c.get('/admin/users', headers=h[5]).json() if x['id'] == 1)
    assert len(refreshed['photos']) == 4 and refreshed['vehicle_evidence'] == '更新后的车辆备注。'


def test_demo_application_placeholders_are_valid_images():
    assert all(valid_photo(demo_photo_png(kind)) for kind in PHOTO_KINDS)

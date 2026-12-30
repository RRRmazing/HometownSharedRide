from app.demo_wording import natural_text, meeting_point


def test_fixture_copy_is_natural_and_repeatable():
    examples = [
        ('users', 'name', '阿莲·演示', '阿莲'),
        ('users', 'vehicle', '蓝色新能源轿车 · 演示尾号 202', '蓝色新能源轿车 · 车牌尾号 202'),
        ('trips', 'note', '[丰富演示v1] 村口集合，可带一个行李箱（虚构数据）', '村口集合，可带一个行李箱'),
        ('occurrences', 'time_window', '下午（演示往返）', '14:00 准时出发'),
        ('agreements', 'guest_name', '电话约好的阿叔·演示', '李叔'),
    ]
    for table, column, before, expected in examples:
        result = natural_text(table, column, before)
        assert result == expected
        assert natural_text(table, column, result) == result


def test_meeting_points_follow_direction_and_preserve_internal_coordinates():
    row = {'origin': '广州 · 大学城', 'destination': '河源 · 东源', 'id': 1}
    before = '演示学校南门 (23.043000,113.400000)'
    assert natural_text('occurrences', 'pickup', before, row) == '大学城南地铁站D口 (23.043000,113.400000)'
    assert meeting_point(row['destination']) == '东源汽车客运站门口'


def test_user_written_messages_and_actual_selected_places_are_preserved():
    post = '我觉得很好很好很好呀'
    place = '华南理工大学(大学城校区) 广东省广州市番禺区 (23.053342,113.403323)'
    assert natural_text('posts', 'text', post) == post
    assert natural_text('occurrences', 'pickup', place) == place

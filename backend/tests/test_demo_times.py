import pytest
from app.demo_times import canonical_demo_time


def test_known_old_fixture_times_become_clock_only_and_repeatable():
    for old, expected in [
        ("下午", "14:00—16:00"),
        ("下午（演示往返）", "14:00 准时出发"),
        ("下午 14:00—16:00", "14:00—16:00"),
        ("下午 15:00 左右", "15:00 准时出发"),
        ("14:00左右", "14:00 准时出发"),
    ]:
        assert canonical_demo_time(old) == expected
        assert canonical_demo_time(expected) == expected


def test_ambiguous_times_cannot_silently_be_assigned_to_user_data():
    for value in ("晚上", "时间可协商", "时间随意", "17:00—09:00"):
        with pytest.raises(ValueError):
            canonical_demo_time(value)

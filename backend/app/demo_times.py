"""Clock-only times for explicitly identified synthetic records, never user input."""
import re

_CLOCK = r"(?:[01]\d|2[0-3]):[0-5]\d"


def canonical_demo_time(value: str) -> str:
    """Only call after verifying fixture provenance and unchanged original values."""
    if value == "下午":
        return "14:00—16:00"
    if value == "下午（演示往返）":
        return "14:00 准时出发"
    clocks = re.findall(_CLOCK, value)
    if len(clocks) == 2 and clocks[0] <= clocks[1]:
        return "—".join(clocks)
    if len(clocks) == 1:
        return clocks[0] + " 准时出发"
    raise ValueError("No explicit fixture clock mapping")

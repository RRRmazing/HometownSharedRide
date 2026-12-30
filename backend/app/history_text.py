"""Public history labels; raw audit records remain unchanged."""
import re
_INTERNAL=re.compile(r"^[a-z][a-z0-9_]*:[a-z0-9_]*v[0-9]+$")
_TRANSFER_TO=re.compile(r"^车主转移订单给新车主#(\d+)$")


def transfer_target_id(action: str) -> int | None:
    match = _TRANSFER_TO.fullmatch(action)
    return int(match.group(1)) if match else None


def history_text(action: str, target_name: str | None = None) -> str | None:
    if not action.strip() or _INTERNAL.fullmatch(action): return None
    if transfer_target_id(action) is not None or action == '车主转移订单给新车主':
        return f"车主转移订单给【{target_name}】" if target_name else "车主转移订单给新车主"
    labels={'确认乘车，计入座位':'车主接单','取消乘车约定':'取消订单','车主取消行程':'车主取消订单','乘客取消本次需求':'乘客取消订单','乘客删除出行需求':'乘客取消订单'}
    if action.startswith('接替车主，原行程 '):return '车主转移订单给新车主'
    return labels.get(action,action)

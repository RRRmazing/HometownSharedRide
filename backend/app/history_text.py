"""Public history labels; raw audit records remain unchanged."""
import re
_INTERNAL=re.compile(r"^[a-z][a-z0-9_]*:[a-z0-9_]*v[0-9]+$")
def history_text(action:str)->str|None:
    if not action.strip() or _INTERNAL.fullmatch(action):return None
    labels={'确认乘车，计入座位':'车主接单','取消乘车约定':'取消订单','车主取消行程':'车主取消订单','乘客取消本次需求':'乘客取消订单','乘客删除出行需求':'乘客取消订单'}
    if action.startswith('接替车主，原行程 '):return '车主转移订单给新车主'
    return labels.get(action,action)

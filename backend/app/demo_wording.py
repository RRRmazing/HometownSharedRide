"""Presentation-only copy for the explicitly seeded demo dataset.

Synthetic data is documented in docs/DEMO_DATA.md; user-facing copy reads like
ordinary trip planning. This module never changes status, ownership or seats.
"""
import re

LEGACY_TAG = '[丰富演示v1]'
SEED_MARKER = 'seed_discovery:v1'


def meeting_point(area: str) -> str:
    points = [
        ('大学城', '大学城南地铁站D口'), ('天河', '天河客运站地铁站B口'),
        ('白云', '嘉禾望岗地铁站A口'), ('增城', '新塘地铁站A口'),
        ('番禺', '大学城南地铁站D口'), ('龙岗', '龙城广场地铁站D口'),
        ('龙华', '清湖地铁站A口'), ('惠城', '惠州汽车总站门口'),
        ('家乡镇', '镇中心广场东侧便利店'), ('东源', '东源汽车客运站门口'),
        ('紫金', '紫金汽车客运站门口'), ('源城', '河源汽车总站门口'),
        ('龙川', '龙川汽车客运站门口'), ('连平', '连平汽车客运站门口'),
        ('和平', '和平汽车客运站门口'),
    ]
    return next((point for name, point in points if name in area), '客运站门口')


def natural_text(table: str, column: str, value: str, row: dict | None = None) -> str:
    """Rewrite only known fixture markers; preserve messages written by the user."""
    row = row or {}
    if not isinstance(value, str) or not any(word in value for word in ('演示', '虚构', '丰富演示v1', '乘车样例', '待找车需求', '开放需求', '体验整理v1')):
        return value
    index = int(row.get('id', 0))
    clean = value.replace(LEGACY_TAG, '').replace('·演示', '').replace('演示尾号', '车牌尾号')
    if table == 'users':
        if column == 'vehicle_evidence':
            return [
                '本人名下车辆，行驶证与车辆前后排照片已提交。',
                '车辆平时自己开，座位数与行驶证登记一致，已提供车辆照片。',
                '已提交行驶证、车牌和车辆外观照片，方便核对车型与座位数。',
            ][index % 3]
        return clean
    if table == 'vouches':
        return [
            '同一个镇的，回老家时一起走过这条线。',
            '认识好几年了，平时在同乡群里也有联系。',
            '老乡，之前一起往返过河源和广州。',
        ][index % 3]
    if table == 'trips' and column == 'note':
        if '历史' in clean or '新加入车主' in clean:
            return [
                '走高速，中途会在服务区休息一下。',
                '后备箱能放普通行李箱，大件行李先和我说一声。',
                '镇上沿路可以接，提前把集合点定好。',
                '不赶时间，出发前半小时联系。',
            ][index % 4]
        return clean.replace('（虚构数据）', '').replace('具体村口可地图选点', '镇上顺路可接，提前定好集合点').strip()
    if table == 'demand_groups':
        if '两周' in clean:
            return '这两周的返校安排'
        if '历史' in clean:
            return '回家探亲'
        destination = row.get('destination', '').split(' · ')[0]
        return f'去{destination}' if destination else '回家与返程'
    if table in ('occurrences', 'agreements') and column in ('pickup', 'dropoff'):
        area = row.get('origin' if column == 'pickup' else 'destination', '')
        suffix = re.search(r'\s+\(-?\d+(?:\.\d+)?,\s*-?\d+(?:\.\d+)?\)\s*$', value)
        return meeting_point(area) + (suffix.group() if suffix else '')
    if column == 'time_window':
        return clean.replace('下午（演示往返）', '14:00 准时出发')
    if table == 'agreements':
        if column == 'guest_name':
            return '李叔' if '阿叔' in clean else '陈姨'
        return [
            '到集合点后电话联系，行李放后备箱就行。',
            '上车前十分钟联系，路上不赶时间。',
            '带一个普通行李箱，到了集合点给我发消息。',
        ][index % 3]
    if table == 'occurrences' and column == 'note':
        return '一个普通行李箱，时间可以提前商量。'
    if table == 'posts':
        if '欢迎回家' in clean:
            return '这几天回家的人多，大家提前把时间约好。行李多的话先和车主说一声，出发前再互相联系一下。'
        return '周末准备回家的，记得早点把行程发出来。车主有空座也可以更新一下，大家好提前安排。'
    if table == 'notices':
        if '车主列表' in clean:
            return '有车主更新了近期行程，可以看看是否有适合你的出发时间。'
        return clean.replace('整理虚构演示需求', '这趟出行已取消')
    if table == 'audits':
        if '体验整理v1' in value:
            return '本次乘车已完成'
        if '初始化虚构车主' in clean:
            return '建立车主资料'
        if '已完成' in clean:
            return '本次乘车已完成'
        return clean.replace('整理虚构演示需求', '乘客取消了本次出行')
    return clean.replace('（虚构数据）', '').replace('（虚构）', '').strip()

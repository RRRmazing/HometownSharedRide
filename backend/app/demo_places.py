"""Verified public POIs for explicit demo fixtures, not user location defaults."""
import json
from pathlib import Path

CATALOG = json.loads(Path(__file__).with_suffix('.json').read_text(encoding='utf-8'))['places']
LEGACY_AREAS = {
    '河源 · 家乡镇': 'dongyuan', '河源 · 东源县': 'dongyuan', '河源 · 东源': 'dongyuan',
    '广州 · 大学城': 'panyu', '广州 · 番禺': 'panyu', '广州 · 天河': 'tianhe',
    '河源 · 紫金县': 'zijin', '深圳 · 龙岗': 'longgang', '河源 · 源城区': 'yuancheng',
    '惠州 · 惠城区': 'huicheng', '河源 · 龙川县': 'longchuan', '广州 · 白云': 'baiyun',
    '河源 · 连平县': 'lianping', '广州 · 增城': 'zengcheng', '河源 · 和平县': 'heping',
    '深圳 · 龙华': 'longhua', '镇中心广场东门': 'dongyuan', '天河客运站B口': 'tianhe',
}


def demo_key(area):
    if area in LEGACY_AREAS:
        return LEGACY_AREAS[area]
    return next((key for key, place in CATALOG.items() if area == place['region']), None)


def demo_region(area):
    key = demo_key(area)
    return CATALOG[key]['region'] if key else area


def demo_point(area):
    key = demo_key(area)
    if not key:
        raise ValueError('No verified demo POI for this region')
    p = CATALOG[key]
    return f"{p['title']}\n{p['address']} ({p['latitude']:.6f},{p['longitude']:.6f})"

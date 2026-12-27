import os
import httpx
from fastapi import APIRouter, Depends, HTTPException, Query
from .security import current_user

router = APIRouter()


def _text(value) -> str:
    if value is None:
        return ""
    if isinstance(value, list):
        return " ".join(_text(item) for item in value if _text(item))
    if isinstance(value, dict):
        return _text(value.get("name") or value.get("text") or "")
    return str(value).strip()


@router.get("/places")
def places(keyword: str = Query(min_length=1, max_length=100), region: str = Query(default="", max_length=40), user=Depends(current_user)):
    key = os.getenv("AMAP_WEB_KEY", "")
    if not key:
        raise HTTPException(503, "尚未配置高德地图服务 Key，可先手动填写地点")
    params = {"key": key, "keywords": keyword, "datatype": "all", "output": "json"}
    if region:
        params["city"] = region
    try:
        response = httpx.get("https://restapi.amap.com/v3/assistant/inputtips", params=params, timeout=8)
        response.raise_for_status()
        data = response.json()
    except (httpx.HTTPError, ValueError):
        raise HTTPException(502, "地点服务暂不可用，请稍后重试或手动输入")
    if str(data.get("status")) != "1":
        raise HTTPException(502, "地点服务返回错误，请检查 Key 权限与配额")
    tips = data.get("tips")
    if not isinstance(tips, list):
        return []
    result = []
    for tip in tips:
        if not isinstance(tip, dict):
            continue
        location = _text(tip.get("location"))
        parts = location.split(",")
        if len(parts) != 2:
            continue
        try:
            longitude, latitude = float(parts[0]), float(parts[1])
        except ValueError:
            continue
        title = _text(tip.get("name"))
        if not title:
            continue
        address = " ".join(part for part in (_text(tip.get("district")), _text(tip.get("address"))) if part)
        result.append({"title": title, "address": address, "latitude": latitude, "longitude": longitude})
    return result

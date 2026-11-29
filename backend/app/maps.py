import os
import httpx
from fastapi import APIRouter, Depends, HTTPException, Query
from .security import current_user

router = APIRouter()


@router.get("/places")
def places(keyword: str = Query(min_length=1, max_length=100), region: str = Query(default="", max_length=40), user=Depends(current_user)):
    key = os.getenv("TENCENT_MAP_KEY", "")
    if not key:
        raise HTTPException(503, "尚未配置腾讯地图服务 Key，可先手动填写地点")
    try:
        response = httpx.get("https://apis.map.qq.com/ws/place/v1/suggestion", params={"key": key, "keyword": keyword, "region": region, "page_size": 10, "page_index": 1}, timeout=8)
        response.raise_for_status()
        data = response.json()
    except (httpx.HTTPError, ValueError):
        raise HTTPException(502, "地点服务暂不可用，请稍后重试或手动输入")
    if data.get("status") != 0:
        raise HTTPException(502, "地点服务返回错误，请检查 Key 权限与配额")
    return [{"title": x["title"], "address": x.get("address", ""), "latitude": x["location"]["lat"], "longitude": x["location"]["lng"]} for x in data.get("data", []) if x.get("location")]

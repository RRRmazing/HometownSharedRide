"""Produce public administrative labels, never echo a private address/coordinate."""
import os
import re
import httpx


def coarse_label(value: str, fallback: str) -> str:
    match = re.search(r"\((-?\d+(?:\.\d+)?),\s*(-?\d+(?:\.\d+)?)\)\s*$", value)
    key = os.getenv("AMAP_WEB_KEY", "")
    if match and key:
        lat, lng = map(float, match.groups())
        if -90 <= lat <= 90 and -180 <= lng <= 180:
            try:
                response = httpx.get("https://restapi.amap.com/v3/geocode/regeo", params={"key": key, "location": f"{lng},{lat}", "extensions": "base", "output": "json"}, timeout=5)
                data = response.json()
                if str(data.get("status")) == "1":
                    c = data.get("regeocode", {}).get("addressComponent", {})
                    parts = [c.get("city"), c.get("district"), c.get("township")]
                    parts = [p for p in parts if isinstance(p, str) and p]
                    if parts:
                        return " · ".join(parts)[:100]
            except (httpx.HTTPError, ValueError, AttributeError, TypeError):
                pass
    # A typed address may contain a home number; never return arbitrary text.
    city = re.search(r"([\u4e00-\u9fff]{2,6}市)", value)
    return city.group(1) if city else fallback

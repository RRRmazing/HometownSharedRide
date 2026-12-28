"""Local UI acceptance server; business routes are real, venue results are fixtures.

Never deploy this file. Requires a dedicated test_* PostgreSQL database.
"""
from pathlib import Path
import os
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from sqlalchemy.engine import make_url

database = make_url(os.environ["DATABASE_URL"]).database or ""
if not database.startswith("test_"):
    raise RuntimeError("UI acceptance requires a dedicated test_* database")

from app.maps import router as maps_router
maps_router.routes.clear()
from app.main import app
from app.security import current_user
from fastapi import Depends


@app.get("/places")
def fixture_places(keyword: str, region: str = "", user=Depends(current_user)):
    rows = [
        {"title": "榕树下餐厅（中心店）", "address": "广州市番禺区某路12号", "latitude": 23.053123, "longitude": 113.405678, "city": "广州市"},
        {"title": "云溪花园东门", "address": "广州市海珠区某街18号", "latitude": 23.093456, "longitude": 113.322345, "city": "广州市"},
    ]
    return [r for r in rows if keyword in r["title"] or keyword in r["address"] or (keyword == "小区" and "花园" in r["title"])]


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="127.0.0.1", port=int(os.getenv("RIDE_FLOW_TEST_PORT", "18008")))

"""Explicit route editing for one linked card, in one transaction."""
from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import select
from sqlalchemy.orm import Session
from .db import session
from .models import User, Occurrence, Agreement
from .schemas import DemandRouteUpdate
from .security import current_user, passenger, lock_account
from .location_labels import coarse_label

router = APIRouter()


@router.put('/demands/{occurrence_id}/route')
def update_card_route(occurrence_id: int, body: DemandRouteUpdate,
                      u: User = Depends(current_user), db: Session = Depends(session)):
    passenger(u)
    lock_account(db, u)
    passenger(u)
    anchor = db.get(Occurrence, occurrence_id)
    if anchor is None:
        raise HTTPException(404, '需求不存在')
    if anchor.owner_id != u.id:
        raise HTTPException(403, '只能修改自己的需求')
    if anchor.removed:
        raise HTTPException(409, '需求已删除')
    # Same explicit links as Android groupDemandSeries; never merge by route.
    rows = db.scalars(select(Occurrence).where(Occurrence.owner_id == u.id)).all()
    ids = {anchor.id}
    while True:
        groups = {r.group_id for r in rows if r.id in ids}
        refs = ids | {x for r in rows if r.id in ids for x in (r.source_occurrence_id, r.return_of_id) if x}
        linked = {r.id for r in rows if r.id in refs or r.group_id in groups or r.source_occurrence_id in refs or r.return_of_id in refs}
        if linked <= ids:
            break
        ids |= linked
    targets = db.scalars(select(Occurrence).where(Occurrence.id.in_(ids), Occurrence.removed == False,
                        Occurrence.status.in_(['open', 'matched'])).order_by(Occurrence.id).with_for_update()).all()
    if not targets or any(o.status != 'open' for o in targets):
        raise HTTPException(409, '这组出行已有约好或不可编辑的需求，请先处理相关约定')
    if db.scalar(select(Agreement.id).where(Agreement.occurrence_id.in_([o.id for o in targets]),
                         Agreement.status.in_(['pending', 'confirmed'])).limit(1)):
        raise HTTPException(409, '这组出行已有待确认或已确认约定，请先处理约定后再修改地点')
    pickup, dropoff = body.pickup.strip(), body.dropoff.strip()
    if not pickup or not dropoff:
        raise HTTPException(400, '请选择上下车地点')
    origin, destination = coarse_label(pickup, '上车区域'), coarse_label(dropoff, '下车区域')
    for o in targets:
        reverse = (o.return_of_id is not None) != (anchor.return_of_id is not None)
        o.pickup, o.dropoff = (dropoff, pickup) if reverse else (pickup, dropoff)
        o.origin, o.destination = (destination, origin) if reverse else (origin, destination)
        o.revision += 1
    db.commit()
    return {'updated_ids': [o.id for o in targets]}

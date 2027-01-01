from sqlalchemy import select
from .models import User, Trip, Occurrence, Vouch


def user_view(user, own=False):
    data = {k: getattr(user, k) for k in ("id", "name", "role", "driver_status", "vehicle")}
    if own:
        data["account_id"] = user.account_id
        data.update(order_phone=user.order_phone or user.phone, wechat=user.wechat, show_phone=user.show_phone, show_wechat=user.show_wechat, hidden_orders=user.hidden_orders)
        data.update(order_phone=user.order_phone or user.phone, wechat=user.wechat, show_phone=user.show_phone, show_wechat=user.show_wechat, hidden_orders=user.hidden_orders)
        data["phone"] = user.phone
        data["vehicle_evidence"] = user.vehicle_evidence
        data["blocked"] = user.blocked
    return data


def trip_view(db, trip):
    return {**{k: getattr(trip, k) for k in ("id", "driver_id", "date", "time_window", "origin", "destination", "capacity", "reserved", "status", "note", "group_id", "return_of_id", "updated_at")}, "remaining": trip.capacity - trip.reserved, "driver_name": db.get(User, trip.driver_id).name}


def occurrence_view(db, item, user):
    data = {k: getattr(item, k) for k in ("id", "group_id", "owner_id", "date", "time_window", "origin", "destination", "people", "visibility", "status", "ride_mode")}
    data["passenger_name"] = db.get(User, item.owner_id).name
    if item.owner_id == user.id:
        data.update(source_occurrence_id=item.source_occurrence_id, return_of_id=item.return_of_id, pickup=item.pickup, dropoff=item.dropoff, selected_drivers=item.selected_drivers, note=item.note, removed=item.removed)
    data.update(date_flexible=item.date_flexible, date_end=item.date_end, revision=item.revision)
    return data


def agreement_view(db, a, user):
    trip = db.get(Trip, a.trip_id)
    data = {k: getattr(a, k) for k in ("id", "trip_id", "occurrence_id", "passenger_id", "people", "status", "source", "updated_at", "note", "ride_mode", "driver_ignored")}
    data.update(date=a.date or trip.date, origin=a.origin or trip.origin, destination=a.destination or trip.destination,
                time_window=a.time_window or trip.time_window, driver_name=db.get(User, trip.driver_id).name, driver_id=trip.driver_id)
    passenger = db.get(User, a.passenger_id) if a.passenger_id else None
    if a.status not in ('confirmed', 'completed') and user.id != a.passenger_id:
        data['note'] = ''
    if user.id in (a.passenger_id, trip.driver_id):
        data["total_price_cents"] = a.total_price_cents
    data["passenger_name"] = passenger.name if passenger else a.guest_name
    # Precise locations and phones are shared only with the parties after confirmation.
    if a.status in ("confirmed", "completed") or user.id == a.passenger_id:
        data.update(pickup=a.pickup, dropoff=a.dropoff, pickup_time=a.pickup_time)
    if a.status in ("confirmed", "completed"):
        other = passenger if user.id == trip.driver_id else db.get(User, trip.driver_id)
        data["contact_phone"] = ((other.order_phone or other.phone) if other.show_phone else "") if other else a.guest_phone
        data["contact_wechat"] = other.wechat if other and other.show_wechat else ""
    return data

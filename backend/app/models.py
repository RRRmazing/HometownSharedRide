from datetime import datetime, timezone, timedelta
from sqlalchemy import String, Integer, ForeignKey, CheckConstraint, UniqueConstraint, Text, JSON, LargeBinary, Float, Index, text
from sqlalchemy.orm import Mapped, mapped_column
from .db import Base


def now():
    return datetime.now(timezone.utc).isoformat()


def today():
    return datetime.now(timezone(timedelta(hours=8))).date()


class User(Base):
    __tablename__ = "users"
    id: Mapped[int] = mapped_column(primary_key=True)
    phone: Mapped[str] = mapped_column(String(20))
    # Existing IDs retain their business records. A second role is a separate
    # profile owned by the original login account, never another login account.
    account_owner_id: Mapped[int | None] = mapped_column(ForeignKey("users.id"), nullable=True)
    name: Mapped[str] = mapped_column(String(40))
    password: Mapped[str] = mapped_column(Text)
    role: Mapped[str] = mapped_column(String(20), default="passenger")
    driver_status: Mapped[str] = mapped_column(String(20), default="none")
    vehicle: Mapped[str] = mapped_column(String(100), default="")
    vehicle_evidence: Mapped[str] = mapped_column(Text, default="")
    order_phone: Mapped[str] = mapped_column(String(30), default="")
    wechat: Mapped[str] = mapped_column(String(80), default="")
    show_phone: Mapped[bool] = mapped_column(default=True)
    show_wechat: Mapped[bool] = mapped_column(default=False)
    hidden_orders: Mapped[list] = mapped_column(JSON, default=list)
    blocked: Mapped[bool] = mapped_column(default=False)
    __table_args__ = (
        UniqueConstraint("account_owner_id", "role", name="uq_account_role_space"),
        CheckConstraint("account_owner_id IS NULL OR (account_owner_id <> id AND role IN ('passenger', 'driver'))", name="ck_role_space_owner"),
        Index("uq_login_phone", "phone", unique=True,
              postgresql_where=text("account_owner_id IS NULL"), sqlite_where=text("account_owner_id IS NULL")),
    )

    @property
    def account_id(self):
        return self.account_owner_id or self.id


class DriverApplicationPhoto(Base):
    __tablename__ = "driver_application_photos"
    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), index=True)
    kind: Mapped[str] = mapped_column(String(30))
    data: Mapped[bytes] = mapped_column(LargeBinary, deferred=True)
    created_at: Mapped[str] = mapped_column(String(40), default=now)
    __table_args__ = (UniqueConstraint("user_id", "kind"),)


class Token(Base):
    __tablename__ = "tokens"
    digest: Mapped[str] = mapped_column(String(64), primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    expires: Mapped[str] = mapped_column(String(40))


class Vouch(Base):
    __tablename__ = "vouches"
    id: Mapped[int] = mapped_column(primary_key=True)
    source_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    target_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    note: Mapped[str] = mapped_column(String(200))
    status: Mapped[str] = mapped_column(String(20), default="accepted")
    __table_args__ = (UniqueConstraint("source_id", "target_id"),)


class Trip(Base):
    __tablename__ = "trips"
    id: Mapped[int] = mapped_column(primary_key=True)
    driver_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    date: Mapped[str] = mapped_column(String(10), index=True)
    time_window: Mapped[str] = mapped_column(String(50))
    origin: Mapped[str] = mapped_column(String(100))
    destination: Mapped[str] = mapped_column(String(100))
    capacity: Mapped[int] = mapped_column(Integer)
    reserved: Mapped[int] = mapped_column(Integer, default=0)
    status: Mapped[str] = mapped_column(String(20), default="open")
    note: Mapped[str] = mapped_column(Text, default="")
    group_id: Mapped[int] = mapped_column(Integer, default=0)
    return_of_id: Mapped[int | None] = mapped_column(ForeignKey("trips.id"), nullable=True)
    updated_at: Mapped[str] = mapped_column(String(40), default=now)
    __table_args__ = (CheckConstraint("capacity >= 1 AND capacity <= 7"), CheckConstraint("reserved >= 0 AND reserved <= capacity"))


class DemandGroup(Base):
    __tablename__ = "demand_groups"
    id: Mapped[int] = mapped_column(primary_key=True)
    owner_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    title: Mapped[str] = mapped_column(String(100))
    request_key: Mapped[str | None] = mapped_column(String(80), nullable=True)
    request_hash: Mapped[str] = mapped_column(String(64), default="")
    __table_args__ = (UniqueConstraint("owner_id", "request_key", name="uq_demand_request"),)


class Occurrence(Base):
    __tablename__ = "occurrences"
    id: Mapped[int] = mapped_column(primary_key=True)
    group_id: Mapped[int] = mapped_column(ForeignKey("demand_groups.id"))
    source_occurrence_id: Mapped[int | None] = mapped_column(ForeignKey("occurrences.id"), nullable=True)
    return_of_id: Mapped[int | None] = mapped_column(ForeignKey("occurrences.id"), nullable=True)
    removed: Mapped[bool] = mapped_column(default=False)
    ride_mode: Mapped[str] = mapped_column(String(20), default="carpool")
    owner_id: Mapped[int] = mapped_column(ForeignKey("users.id"), index=True)
    date: Mapped[str] = mapped_column(String(10), index=True)
    time_window: Mapped[str] = mapped_column(String(50))
    origin: Mapped[str] = mapped_column(String(100))
    destination: Mapped[str] = mapped_column(String(100))
    people: Mapped[int] = mapped_column(Integer)
    visibility: Mapped[str] = mapped_column(String(20), default="all")
    selected_drivers: Mapped[list] = mapped_column(JSON, default=list)
    pickup: Mapped[str] = mapped_column(String(300), default="")
    dropoff: Mapped[str] = mapped_column(String(300), default="")
    status: Mapped[str] = mapped_column(String(20), default="open")
    note: Mapped[str] = mapped_column(String(80), default="")
    date_flexible: Mapped[bool] = mapped_column(default=False)
    date_end: Mapped[str] = mapped_column(String(10), default="")
    revision: Mapped[int] = mapped_column(Integer, default=1)
    __table_args__ = (
        Index("uq_visible_return", "return_of_id", unique=True, sqlite_where=text("removed = 0"), postgresql_where=text("removed = false")),
        CheckConstraint("people >= 1 AND people <= 7"),
        Index("uq_open_occurrence", "owner_id", "date", "time_window", "origin", "destination", unique=True,
              sqlite_where=text("status IN ('open', 'matched')"), postgresql_where=text("status IN ('open', 'matched')")),
    )


class Agreement(Base):
    __tablename__ = "agreements"
    id: Mapped[int] = mapped_column(primary_key=True)
    trip_id: Mapped[int] = mapped_column(ForeignKey("trips.id"), index=True)
    occurrence_id: Mapped[int | None] = mapped_column(ForeignKey("occurrences.id"), nullable=True)
    passenger_id: Mapped[int | None] = mapped_column(ForeignKey("users.id"), nullable=True)
    guest_name: Mapped[str] = mapped_column(String(40), default="")
    guest_phone: Mapped[str] = mapped_column(String(20), default="")
    people: Mapped[int] = mapped_column(Integer)
    status: Mapped[str] = mapped_column(String(20), default="pending")
    ride_mode: Mapped[str] = mapped_column(String(20), default="carpool")
    source: Mapped[str] = mapped_column(String(20), default="app")
    # Immutable snapshot of the trip at agreement creation/transfer time so a
    # later trip edit cannot rewrite what the two parties agreed to.
    date: Mapped[str] = mapped_column(String(10), default="")
    time_window: Mapped[str] = mapped_column(String(50), default="")
    origin: Mapped[str] = mapped_column(String(100), default="")
    destination: Mapped[str] = mapped_column(String(100), default="")
    pickup: Mapped[str] = mapped_column(String(300), default="")
    dropoff: Mapped[str] = mapped_column(String(300), default="")
    pickup_time: Mapped[str] = mapped_column(String(50), default="")
    note: Mapped[str] = mapped_column(Text, default="")
    updated_at: Mapped[str] = mapped_column(String(40), default=now)
    total_price_cents: Mapped[int | None] = mapped_column(Integer, nullable=True)
    contact_shared: Mapped[bool] = mapped_column(default=False)
    driver_ignored: Mapped[bool] = mapped_column(default=False)
    __table_args__ = (CheckConstraint("people >= 1 AND people <= 7"),)


class Transfer(Base):
    __tablename__ = "transfers"
    id: Mapped[int] = mapped_column(primary_key=True)
    agreement_id: Mapped[int] = mapped_column(ForeignKey("agreements.id"))
    target_trip_id: Mapped[int] = mapped_column(ForeignKey("trips.id"))
    status: Mapped[str] = mapped_column(String(20), default="pending")
    note: Mapped[str] = mapped_column(Text, default="")


class Notice(Base):
    __tablename__ = "notices"
    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"), index=True)
    text: Mapped[str] = mapped_column(Text)
    read: Mapped[bool] = mapped_column(default=False)
    category: Mapped[str] = mapped_column(String(20), default="other")
    deleted: Mapped[bool] = mapped_column(default=False)
    created_at: Mapped[str] = mapped_column(String(40), default=now)


class DriverFavorite(Base):
    __tablename__ = "driver_favorites"
    id: Mapped[int] = mapped_column(primary_key=True)
    passenger_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    driver_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    created_at: Mapped[str] = mapped_column(String(40), default=now)
    __table_args__ = (UniqueConstraint("passenger_id", "driver_id"),)


class Interest(Base):
    __tablename__ = "interests"
    id: Mapped[int] = mapped_column(primary_key=True)
    trip_id: Mapped[int | None] = mapped_column(ForeignKey("trips.id"),nullable=True)
    driver_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    occurrence_id: Mapped[int] = mapped_column(ForeignKey("occurrences.id"))
    total_price_cents: Mapped[int | None] = mapped_column(Integer, nullable=True)
    demand_revision: Mapped[int] = mapped_column(Integer, default=1)
    contact_shared: Mapped[bool] = mapped_column(default=False)
    source: Mapped[str] = mapped_column(String(30), default="driver_interest")
    note: Mapped[str] = mapped_column(String(80), default="")
    invited_by_passenger: Mapped[bool] = mapped_column(default=False)
    last_request_key: Mapped[str] = mapped_column(String(80),default="")
    __table_args__ = (UniqueConstraint("driver_id", "occurrence_id"),)


class ContactGrant(Base):
    __tablename__ = "contact_grants"
    id: Mapped[int] = mapped_column(primary_key=True)
    kind: Mapped[str] = mapped_column(String(20))
    record_id: Mapped[int] = mapped_column(Integer)
    opened_by: Mapped[int] = mapped_column(ForeignKey("users.id"))
    created_at: Mapped[str] = mapped_column(String(40), default=now)
    __table_args__ = (UniqueConstraint("kind", "record_id"),)


class Audit(Base):
    __tablename__ = "audits"
    id: Mapped[int] = mapped_column(primary_key=True)
    actor_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    agreement_id: Mapped[int | None] = mapped_column(ForeignKey("agreements.id"), nullable=True)
    action: Mapped[str] = mapped_column(String(100))
    created_at: Mapped[str] = mapped_column(String(40), default=now)


class Post(Base):
    __tablename__ = "posts"
    id: Mapped[int] = mapped_column(primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    text: Mapped[str] = mapped_column(String(1000))
    hidden: Mapped[bool] = mapped_column(default=False)
    created_at: Mapped[str] = mapped_column(String(40), default=now)


class InterestVoice(Base):
    __tablename__ = "interest_voice_notes"
    id: Mapped[int] = mapped_column(primary_key=True)
    interest_id: Mapped[int] = mapped_column(ForeignKey("interests.id", ondelete="CASCADE"), index=True)
    data: Mapped[bytes] = mapped_column(LargeBinary,deferred=True)
    duration_ms: Mapped[int] = mapped_column(Integer)


class Conversation(Base):
    __tablename__ = "conversations"
    id: Mapped[int] = mapped_column(primary_key=True)
    driver_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    passenger_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    occurrence_id: Mapped[int] = mapped_column(ForeignKey("occurrences.id"))
    interest_id: Mapped[int | None] = mapped_column(ForeignKey("interests.id",ondelete="SET NULL"),nullable=True)
    driver_read_id: Mapped[int] = mapped_column(default=0)
    passenger_read_id: Mapped[int] = mapped_column(default=0)
    driver_hidden_id: Mapped[int] = mapped_column(default=-1)
    passenger_hidden_id: Mapped[int] = mapped_column(default=-1)
    driver_pinned: Mapped[bool] = mapped_column(default=False, server_default=text('false'))
    passenger_pinned: Mapped[bool] = mapped_column(default=False, server_default=text('false'))
    __table_args__ = (UniqueConstraint("driver_id","occurrence_id"),)


class ChatMessage(Base):
    __tablename__ = "chat_messages"
    id: Mapped[int] = mapped_column(primary_key=True)
    conversation_id: Mapped[int] = mapped_column(ForeignKey("conversations.id",ondelete="CASCADE"),index=True)
    sender_id: Mapped[int] = mapped_column(ForeignKey("users.id"))
    text: Mapped[str] = mapped_column(String(1000),default="")
    voice_data: Mapped[bytes | None] = mapped_column(LargeBinary,nullable=True,deferred=True)
    duration_ms: Mapped[int] = mapped_column(default=0)
    created_at: Mapped[str] = mapped_column(String(40),default=now)
    request_key: Mapped[str] = mapped_column(String(80))
    kind: Mapped[str] = mapped_column(String(30),default="text")
    payload: Mapped[dict] = mapped_column(JSON,default=dict)
    media_data: Mapped[bytes | None] = mapped_column(LargeBinary,nullable=True,deferred=True)
    __table_args__ = (UniqueConstraint("conversation_id","sender_id","request_key"),)


class ConversationLocation(Base):
    __tablename__ = "conversation_locations"
    conversation_id: Mapped[int] = mapped_column(ForeignKey("conversations.id",ondelete="CASCADE"),primary_key=True)
    user_id: Mapped[int] = mapped_column(ForeignKey("users.id"),primary_key=True)
    latitude: Mapped[float] = mapped_column(Float)
    longitude: Mapped[float] = mapped_column(Float)
    updated_at: Mapped[float] = mapped_column(Float)

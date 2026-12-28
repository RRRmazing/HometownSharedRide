from datetime import date
from typing import Literal
from pydantic import BaseModel, Field, field_validator


class Login(BaseModel):
    phone: str = Field(pattern=r"^1\d{10}$")
    password: str = Field(min_length=8, max_length=100)


class Register(Login):
    name: str = Field(min_length=1, max_length=40)


class DriverApply(BaseModel):
    vehicle: str = Field(min_length=2, max_length=100)
    evidence: str = Field(min_length=5, max_length=1000)


class TripCreate(BaseModel):
    date: date
    time_window: str = Field(min_length=1, max_length=50)
    origin: str = Field(min_length=1, max_length=100)
    destination: str = Field(min_length=1, max_length=100)
    capacity: int = Field(ge=1, le=7)
    note: str = Field(default="", max_length=1000)


class TripUpdate(TripCreate):
    pass


class TripBatchCreate(BaseModel):
    items: list[TripCreate] = Field(min_length=1, max_length=60)


class DemandItem(BaseModel):
    date: date
    time_window: str = Field(min_length=1, max_length=50)
    origin: str = Field(default="", max_length=100)
    destination: str = Field(default="", max_length=100)
    people: int = Field(ge=1, le=7)
    pickup: str = Field(default="", max_length=300)
    dropoff: str = Field(default="", max_length=300)


class DemandCreate(BaseModel):
    title: str = Field(default="出行计划", min_length=1, max_length=100)
    visibility: Literal["all", "drivers", "selected"] = "drivers"
    selected_drivers: list[int] = Field(default_factory=list, max_length=50)
    items: list[DemandItem] = Field(min_length=1, max_length=60)


class DemandUpdate(DemandItem):
    visibility: Literal["all", "drivers", "selected"] = "drivers"
    selected_drivers: list[int] = Field(default_factory=list, max_length=50)


class Apply(BaseModel):
    occurrence_id: int
    source: Literal["app", "phone"] = "app"


class Offer(BaseModel):
    trip_id: int


class Offline(BaseModel):
    name: str = Field(min_length=1, max_length=40)
    phone: str = Field(pattern=r"^1\d{10}$")
    people: int = Field(ge=1, le=7)
    occurrence_id: int | None = None
    pickup: str = Field(default="", max_length=300)
    dropoff: str = Field(default="", max_length=300)


class Arrangement(BaseModel):
    pickup: str = Field(default="", max_length=300)
    dropoff: str = Field(default="", max_length=300)
    pickup_time: str = Field(default="", max_length=50)
    note: str = Field(default="", max_length=1000)


class TransferCreate(BaseModel):
    target_trip_id: int
    note: str = Field(default="", max_length=1000)


class TextBody(BaseModel):
    text: str = Field(min_length=1, max_length=1000)

    @field_validator("text")
    @classmethod
    def nonblank(cls, value):
        if not value.strip():
            raise ValueError("内容不能为空")
        return value.strip()


class NoticeRead(BaseModel):
    category: Literal["request", "change", "account", "other"] | None = None


class PushRequest(BaseModel):
    occurrence_id: int

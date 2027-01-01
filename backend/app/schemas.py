from datetime import date
import re
from typing import Literal
from pydantic import BaseModel, Field, field_validator, model_validator


class Login(BaseModel):
    phone: str = Field(pattern=r"^1\d{10}$")
    password: str = Field(min_length=8, max_length=100)
    role: Literal["passenger_driver", "admin"] | None = None


class Register(Login):
    name: str = Field(min_length=1, max_length=40)


class SwitchSpace(BaseModel):
    role: Literal["passenger", "driver"]


class ApplicationPhotoInput(BaseModel):
    kind: Literal["id_card", "driving_license", "vehicle_license", "vehicle"]
    data_base64: str = Field(min_length=16, max_length=1400000)


class DriverApply(BaseModel):
    note: str = Field(max_length=200)
    photos: list[ApplicationPhotoInput] = Field(min_length=4, max_length=4)

    @field_validator("note")
    @classmethod
    def nonblank(cls, value):
        value = value.strip()
        if len(value) < 2:
            raise ValueError("请填写备注（车型、颜色、车牌等）")
        return value


class AdminReason(BaseModel):
    reason: str = Field(default="", max_length=300)


class TripCreate(BaseModel):
    date: date
    time_window: str = Field(min_length=1, max_length=50)
    origin: str = Field(min_length=1, max_length=100)
    destination: str = Field(min_length=1, max_length=100)
    capacity: int = Field(ge=1, le=7)
    note: str = Field(default="", max_length=1000)
    return_of_id: int | None = None


class TripUpdate(TripCreate):
    pass


class TripBatchCreate(BaseModel):
    items: list[TripCreate] = Field(min_length=1, max_length=60)


class DemandItem(BaseModel):
    ride_mode: Literal["carpool", "charter"] = "carpool"
    date: date
    time_window: str = Field(min_length=1, max_length=50)
    origin: str = Field(default="", max_length=100)
    destination: str = Field(default="", max_length=100)
    people: int = Field(ge=1, le=7)
    pickup: str = Field(default="", max_length=300)
    dropoff: str = Field(default="", max_length=300)
    note: str = Field(default="", max_length=80)
    date_flexible: bool = False
    date_end: date | None = None

    @model_validator(mode="after")
    def valid_range(self):
        if self.date_flexible and (self.date_end is None or self.date_end < self.date):
            raise ValueError("日期待定需选择有效起止日期")
        if not self.date_flexible and self.date_end is not None:
            raise ValueError("确定日期不应设置日期区间")
        return self


class DemandCreate(BaseModel):
    source_occurrence_id: int | None = Field(default=None, gt=0)
    return_of_id: int | None = Field(default=None, gt=0)
    title: str = Field(default="出行计划", min_length=1, max_length=100)
    visibility: Literal["all", "drivers", "selected"] = "drivers"
    selected_drivers: list[int] = Field(default_factory=list, max_length=50)
    items: list[DemandItem] = Field(min_length=1, max_length=60)
    request_key: str | None = Field(default=None, min_length=1, max_length=80)


class DemandUpdate(DemandItem):
    edit_places: bool = True
    visibility: Literal["all", "drivers", "selected"] = "drivers"
    selected_drivers: list[int] = Field(default_factory=list, max_length=50)


class DemandRouteUpdate(BaseModel):
    pickup: str = Field(min_length=1, max_length=300)
    dropoff: str = Field(min_length=1, max_length=300)


class Apply(BaseModel):
    occurrence_id: int
    source: Literal["app", "phone"] = "app"
    share_contact: bool = False


class Offer(BaseModel):
    trip_id: int
    total_price_cents: int = Field(gt=0, le=10000000, strict=True)
    share_contact: bool = False


class VoiceInput(BaseModel):
    id: int | None = Field(default=None, gt=0)
    data_base64: str = Field(default="", max_length=1400000)
    duration_ms: int = Field(ge=500, le=60000)


class InterestQuote(BaseModel):
    trip_id: int | None = Field(default=None,gt=0)
    request_key: str | None = Field(default=None,max_length=80,min_length=1)
    total_price_cents: int = Field(gt=0, le=10000000, strict=True)
    share_contact: Literal[True]
    note: str = Field(default="", max_length=80)
    voices: list[VoiceInput] | None = Field(default=None, max_length=5)


class ContactConsent(BaseModel):
    consent: Literal[True]
    phone_confirmed: Literal[True]


class ConfirmPrice(BaseModel):
    expected_price_cents: int | None = Field(default=None, gt=0, le=10000000, strict=True)


class Offline(BaseModel):
    name: str = Field(min_length=1, max_length=40)
    phone: str = Field(default="", max_length=20)
    people: int = Field(ge=1, le=7)
    occurrence_id: int | None = None
    pickup: str = Field(default="", max_length=300)
    dropoff: str = Field(default="", max_length=300)
    note: str = Field(default="", max_length=200)

    @field_validator("phone")
    @classmethod
    def valid_optional_phone(cls, value: str) -> str:
        value = value.strip()
        if value and not re.fullmatch(r"1\d{10}", value):
            raise ValueError("手机号格式不正确")
        return value


class Arrangement(BaseModel):
    pickup: str = Field(default="", max_length=300)
    dropoff: str = Field(default="", max_length=300)
    pickup_time: str = Field(default="", max_length=50)
    note: str = Field(default="", max_length=1000)


class TransferCreate(BaseModel):
    target_trip_id: int
    note: str = Field(default="", max_length=50)


class TextBody(BaseModel):
    text: str = Field(min_length=1, max_length=1000)

    @field_validator("text")
    @classmethod
    def nonblank(cls, value):
        if not value.strip():
            raise ValueError("内容不能为空")
        return value.strip()


class VouchBody(BaseModel):
    text: str = Field(min_length=1, max_length=80)

    @field_validator("text")
    @classmethod
    def nonblank(cls, value):
        if not value.strip():
            raise ValueError("备注不能为空")
        return value.strip()


class NoticeRead(BaseModel):
    category: Literal["request", "change", "account", "other"] | None = None


class PushRequest(BaseModel):
    occurrence_id: int
    share_contact: bool = False

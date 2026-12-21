from datetime import datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


class CreateCircleRequest(BaseModel):
    circle_name: str = Field(..., min_length=2, max_length=100)
    display_name: str = Field(..., min_length=1, max_length=80)
    platform: Literal["ANDROID", "IOS"] = "ANDROID"
    fcm_token: str | None = Field(default=None, max_length=512)


class JoinCircleRequest(BaseModel):
    invite_code: str = Field(..., min_length=6, max_length=12)
    display_name: str = Field(..., min_length=1, max_length=80)
    platform: Literal["ANDROID", "IOS"] = "ANDROID"
    fcm_token: str | None = Field(default=None, max_length=512)


class ChannelOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    channel_type: str
    enabled: bool
    linked: bool


class MemberOut(BaseModel):
    id: str
    display_name: str
    role: str
    platform: str
    sound_enabled: bool
    channels: list[ChannelOut] = Field(default_factory=list)


class AuthSessionResponse(BaseModel):
    circle_id: str
    circle_name: str
    invite_code: str
    invite_expires_at: datetime
    member_id: str
    display_name: str
    role: str
    auth_token: str


class CircleDetailResponse(BaseModel):
    id: str
    name: str
    invite_code: str
    invite_expires_at: datetime
    members: list[MemberOut]


class RotateInviteResponse(BaseModel):
    invite_code: str
    invite_expires_at: datetime


class CreateExternalContactRequest(BaseModel):
    display_name: str = Field(..., min_length=1, max_length=80)
    channel_type: Literal["WEB_PUSH", "TELEGRAM"] = "WEB_PUSH"


class ExternalContactLinkResponse(BaseModel):
    member_id: str
    channel_id: str
    channel_type: str
    link_token: str
    web_push_url: str | None = None
    telegram_url: str | None = None
    whatsapp_share_url: str


class UpdateDeviceRequest(BaseModel):
    sound_enabled: bool | None = None
    fcm_token: str | None = Field(default=None, max_length=512)


class UpdateMemberRequest(BaseModel):
    display_name: str = Field(..., min_length=1, max_length=80)


class PlaceCreateRequest(BaseModel):
    name: str = Field(..., min_length=1, max_length=80)
    category: Literal["HOME", "WORK", "RELATIVE", "FRIEND", "OTHER"] = "OTHER"
    lat: float = Field(..., ge=-90.0, le=90.0)
    lng: float = Field(..., ge=-180.0, le=180.0)
    radius_m: int = Field(default=150, ge=50, le=2000)


class PlaceUpdateRequest(BaseModel):
    name: str | None = Field(default=None, min_length=1, max_length=80)
    category: Literal["HOME", "WORK", "RELATIVE", "FRIEND", "OTHER"] | None = None
    lat: float | None = Field(default=None, ge=-90.0, le=90.0)
    lng: float | None = Field(default=None, ge=-180.0, le=180.0)
    radius_m: int | None = Field(default=None, ge=50, le=2000)


class PlaceOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    circle_id: str
    owner_member_id: str | None
    name: str
    category: str
    lat: float
    lng: float
    radius_m: int
    created_at: datetime


class TripStartRequest(BaseModel):
    origin_place_id: str | None = None
    dest_place_id: str | None = None
    dest_lat: float | None = Field(default=None, ge=-90.0, le=90.0)
    dest_lng: float | None = Field(default=None, ge=-180.0, le=180.0)
    dest_radius_m: int = Field(default=150, ge=50, le=2000)
    dest_label: str | None = Field(default=None, min_length=1, max_length=120)
    is_open_destination: bool = False
    eta_minutes: int = Field(..., ge=5, le=360)
    recipient_member_ids: list[str] = Field(default_factory=list)


class TripHeartbeatRequest(BaseModel):
    lat: float = Field(..., ge=-90.0, le=90.0)
    lng: float = Field(..., ge=-180.0, le=180.0)
    accuracy_m: float | None = Field(default=None, ge=0.0, le=10000.0)
    battery_pct: int | None = Field(default=None, ge=0, le=100)


class TripArriveRequest(BaseModel):
    lat: float | None = Field(default=None, ge=-90.0, le=90.0)
    lng: float | None = Field(default=None, ge=-180.0, le=180.0)
    battery_pct: int | None = Field(default=None, ge=0, le=100)


class TripOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    circle_id: str
    member_id: str
    origin_place_id: str | None
    dest_place_id: str | None
    dest_lat: float
    dest_lng: float
    dest_radius_m: int
    dest_label: str
    is_open_destination: bool = False
    status: str
    eta_minutes: int
    started_at: datetime
    eta_at: datetime
    arrived_at: datetime | None
    overdue_notified_at: datetime | None
    last_lat: float | None
    last_lng: float | None
    last_accuracy_m: float | None
    last_battery_pct: int | None
    last_heartbeat_at: datetime | None
    recipient_ids: list[str] = Field(default_factory=list)


class SosTriggerRequest(BaseModel):
    trip_id: str | None = None
    lat: float | None = Field(default=None, ge=-90.0, le=90.0)
    lng: float | None = Field(default=None, ge=-180.0, le=180.0)
    battery_pct: int | None = Field(default=None, ge=0, le=100)


class SosCancelRequest(BaseModel):
    trip_id: str | None = None


class SosAckRequest(BaseModel):
    alert_id: str


class AlertEventOut(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: str
    circle_id: str
    trip_id: str | None
    triggered_by_member_id: str
    type: str
    lat: float | None
    lng: float | None
    battery_pct: int | None
    created_at: datetime


class CircleAlertOut(BaseModel):
    id: str
    circle_id: str
    trip_id: str | None
    triggered_by_member_id: str
    sender_name: str
    type: str
    title: str
    body: str
    lat: float | None
    lng: float | None
    map_url: str | None
    battery_pct: int | None
    is_critical: bool
    created_at: datetime


class WebPushKeys(BaseModel):
    p256dh: str = Field(..., min_length=1)
    auth: str = Field(..., min_length=1)


class WebPushSubscribeRequest(BaseModel):
    endpoint: str = Field(..., min_length=10, max_length=512)
    keys: WebPushKeys

import uuid
from datetime import datetime, timezone

from sqlalchemy import (
    Boolean,
    DateTime,
    Float,
    ForeignKey,
    Integer,
    String,
    Text,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db import Base


def utcnow() -> datetime:
    return datetime.now(timezone.utc)


def new_uuid() -> str:
    return str(uuid.uuid4())


class Circle(Base):
    __tablename__ = "circles"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_uuid)
    name: Mapped[str] = mapped_column(String(100), nullable=False)
    invite_code: Mapped[str] = mapped_column(String(6), unique=True, index=True, nullable=False)
    invite_expires_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    members: Mapped[list["Member"]] = relationship(
        back_populates="circle", cascade="all, delete-orphan"
    )
    places: Mapped[list["Place"]] = relationship(
        back_populates="circle", cascade="all, delete-orphan"
    )
    trips: Mapped[list["Trip"]] = relationship(
        back_populates="circle", cascade="all, delete-orphan"
    )


class Member(Base):
    __tablename__ = "members"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_uuid)
    circle_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("circles.id", ondelete="CASCADE"), index=True, nullable=False
    )
    display_name: Mapped[str] = mapped_column(String(80), nullable=False)
    role: Mapped[str] = mapped_column(String(16), default="MEMBER", nullable=False)  # ADMIN | MEMBER
    auth_token_hash: Mapped[str | None] = mapped_column(
        String(64), unique=True, index=True, nullable=True
    )
    platform: Mapped[str] = mapped_column(
        String(20), default="ANDROID", nullable=False
    )  # ANDROID | IOS | WEB_ONLY | TELEGRAM_ONLY
    sound_enabled: Mapped[bool] = mapped_column(Boolean, default=True, nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    circle: Mapped["Circle"] = relationship(back_populates="members")
    channels: Mapped[list["MemberChannel"]] = relationship(
        back_populates="member", cascade="all, delete-orphan"
    )


class MemberChannel(Base):
    __tablename__ = "member_channels"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_uuid)
    member_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("members.id", ondelete="CASCADE"), index=True, nullable=False
    )
    channel_type: Mapped[str] = mapped_column(
        String(24), nullable=False
    )  # FCM | WEB_PUSH | TELEGRAM | WHATSAPP_CLOUD | SMS
    destination: Mapped[str | None] = mapped_column(String(512), nullable=True)
    metadata_json: Mapped[str | None] = mapped_column(Text, nullable=True)
    link_token: Mapped[str | None] = mapped_column(String(48), unique=True, nullable=True)
    enabled: Mapped[bool] = mapped_column(Boolean, default=True, nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    member: Mapped["Member"] = relationship(back_populates="channels")


class Place(Base):
    __tablename__ = "places"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_uuid)
    circle_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("circles.id", ondelete="CASCADE"), index=True, nullable=False
    )
    owner_member_id: Mapped[str | None] = mapped_column(
        String(36), ForeignKey("members.id", ondelete="SET NULL"), nullable=True
    )
    name: Mapped[str] = mapped_column(String(80), nullable=False)
    category: Mapped[str] = mapped_column(
        String(20), default="OTHER", nullable=False
    )  # HOME | WORK | RELATIVE | FRIEND | OTHER
    lat: Mapped[float] = mapped_column(Float, nullable=False)
    lng: Mapped[float] = mapped_column(Float, nullable=False)
    radius_m: Mapped[int] = mapped_column(Integer, default=150, nullable=False)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

    circle: Mapped["Circle"] = relationship(back_populates="places")


class Trip(Base):
    __tablename__ = "trips"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_uuid)
    circle_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("circles.id", ondelete="CASCADE"), index=True, nullable=False
    )
    member_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("members.id", ondelete="CASCADE"), index=True, nullable=False
    )
    origin_place_id: Mapped[str | None] = mapped_column(
        String(36), ForeignKey("places.id", ondelete="SET NULL"), nullable=True
    )
    dest_place_id: Mapped[str | None] = mapped_column(
        String(36), ForeignKey("places.id", ondelete="SET NULL"), nullable=True
    )
    dest_lat: Mapped[float] = mapped_column(Float, nullable=False)
    dest_lng: Mapped[float] = mapped_column(Float, nullable=False)
    dest_radius_m: Mapped[int] = mapped_column(Integer, default=150, nullable=False)
    dest_label: Mapped[str] = mapped_column(String(120), nullable=False)
    is_open_destination: Mapped[bool] = mapped_column(Boolean, default=False, nullable=False)

    status: Mapped[str] = mapped_column(
        String(16), default="ACTIVE", index=True, nullable=False
    )  # ACTIVE | ARRIVED | OVERDUE | SOS | CANCELLED
    eta_minutes: Mapped[int] = mapped_column(Integer, nullable=False)
    started_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)
    eta_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), index=True, nullable=False)
    arrived_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)
    overdue_notified_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    last_lat: Mapped[float | None] = mapped_column(Float, nullable=True)
    last_lng: Mapped[float | None] = mapped_column(Float, nullable=True)
    last_accuracy_m: Mapped[float | None] = mapped_column(Float, nullable=True)
    last_battery_pct: Mapped[int | None] = mapped_column(Integer, nullable=True)
    last_heartbeat_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True), nullable=True)

    circle: Mapped["Circle"] = relationship(back_populates="trips")
    member: Mapped["Member"] = relationship()
    recipients: Mapped[list["TripRecipient"]] = relationship(
        back_populates="trip", cascade="all, delete-orphan"
    )

    def purge_location(self) -> None:
        """Elimina coordenadas temporales cuando el viaje finaliza o se cancela."""
        self.last_lat = None
        self.last_lng = None
        self.last_accuracy_m = None


class TripRecipient(Base):
    __tablename__ = "trip_recipients"

    trip_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("trips.id", ondelete="CASCADE"), primary_key=True
    )
    member_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("members.id", ondelete="CASCADE"), primary_key=True
    )

    trip: Mapped["Trip"] = relationship(back_populates="recipients")
    member: Mapped["Member"] = relationship()


class AlertEvent(Base):
    __tablename__ = "alert_events"

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=new_uuid)
    circle_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("circles.id", ondelete="CASCADE"), index=True, nullable=False
    )
    trip_id: Mapped[str | None] = mapped_column(
        String(36), ForeignKey("trips.id", ondelete="SET NULL"), index=True, nullable=True
    )
    triggered_by_member_id: Mapped[str] = mapped_column(
        String(36), ForeignKey("members.id", ondelete="CASCADE"), nullable=False
    )
    type: Mapped[str] = mapped_column(
        String(24), nullable=False
    )  # TRIP_STARTED | ARRIVED | ETA_OVERDUE | SOS | SOS_CANCELLED | SOS_ACK
    lat: Mapped[float | None] = mapped_column(Float, nullable=True)
    lng: Mapped[float | None] = mapped_column(Float, nullable=True)
    battery_pct: Mapped[int | None] = mapped_column(Integer, nullable=True)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=utcnow, nullable=False)

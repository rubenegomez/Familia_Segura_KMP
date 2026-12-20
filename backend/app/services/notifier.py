import asyncio
import json
import logging
from abc import ABC, abstractmethod
from dataclasses import dataclass

import httpx
from fastapi import Request
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.models import Member, MemberChannel

logger = logging.getLogger(__name__)


@dataclass(frozen=True)
class AlertPayload:
    event_type: str
    title: str
    body: str
    trip_id: str | None
    sender_name: str
    lat: float | None = None
    lng: float | None = None
    battery_pct: int | None = None
    is_critical: bool = False
    alert_id: str | None = None
    map_url: str | None = None


def build_osm_url(lat: float | None, lng: float | None) -> str | None:
    if lat is None or lng is None:
        return None
    return f"https://www.openstreetmap.org/?mlat={lat}&mlon={lng}#map=16/{lat}/{lng}"


def resolve_target_channels(
    db: Session,
    circle_id: str,
    exclude_member_id: str,
    recipient_ids: list[str] | None = None,
) -> list[MemberChannel]:
    """Devuelve canales habilitados de los destinatarios o del resto del círculo."""
    if recipient_ids:
        target_member_ids = [mid for mid in recipient_ids if mid != exclude_member_id]
    else:
        target_member_ids = list(
            db.scalars(
                select(Member.id).where(
                    Member.circle_id == circle_id,
                    Member.id != exclude_member_id,
                )
            )
        )
    if not target_member_ids:
        return []
    channels = list(
        db.scalars(
            select(MemberChannel).where(
                MemberChannel.member_id.in_(target_member_ids),
                MemberChannel.enabled.is_(True),
                MemberChannel.destination.is_not(None),
            )
        )
    )
    deduped: list[MemberChannel] = []
    seen_targets: set[tuple[str, str]] = set()
    for ch in channels:
        key = (ch.channel_type, ch.destination or "")
        if key not in seen_targets:
            seen_targets.add(key)
            deduped.append(ch)
    return deduped


class NotificationChannel(ABC):
    channel_type: str

    @abstractmethod
    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        """Envía una alerta por el canal dado. Devuelve True si se despachó."""


class FcmChannel(NotificationChannel):
    channel_type = "FCM"

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        if not channel.destination or not self.settings.firebase_credentials_path:
            return False
        try:
            import firebase_admin
            from firebase_admin import credentials, messaging

            if not firebase_admin._apps:
                firebase_admin.initialize_app(
                    credentials.Certificate(self.settings.firebase_credentials_path)
                )

            msg = messaging.Message(
                token=channel.destination,
                android=messaging.AndroidConfig(priority="high"),
                data={
                    "event_type": payload.event_type,
                    "title": payload.title,
                    "body": payload.body,
                    "trip_id": payload.trip_id or "",
                    "alert_id": payload.alert_id or "",
                    "map_url": payload.map_url or "",
                    "is_critical": str(payload.is_critical).lower(),
                    "open_notifications": "true",
                },
            )
            await asyncio.to_thread(messaging.send, msg)
            return True
        except Exception as exc:  # pragma: no cover - depende de credenciales externas
            logger.warning("Fallo enviando FCM a %s: %s", channel.id, exc)
            return False


class WebPushChannel(NotificationChannel):
    channel_type = "WEB_PUSH"

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        if (
            not channel.destination
            or not channel.metadata_json
            or not self.settings.vapid_private_key
        ):
            logger.warning(
                "Web Push omitido para %s: falta destination, metadata o VAPID",
                channel.id,
            )
            return False
        try:
            from pywebpush import webpush

            keys = json.loads(channel.metadata_json)
            subscription_info = {"endpoint": channel.destination, "keys": keys}
            data = json.dumps(
                {
                    "title": payload.title,
                    "body": payload.body,
                    "event_type": payload.event_type,
                    "trip_id": payload.trip_id,
                    "alert_id": payload.alert_id,
                    "lat": payload.lat,
                    "lng": payload.lng,
                    "map_url": payload.map_url,
                    "is_critical": payload.is_critical,
                }
            )
            await asyncio.to_thread(
                webpush,
                subscription_info=subscription_info,
                data=data,
                vapid_private_key=self.settings.vapid_private_key,
                vapid_claims={"sub": self.settings.vapid_subject},
                ttl=3600 if payload.is_critical else 86400,
                headers={"Urgency": "high"},
                timeout=10,
            )
            return True
        except Exception as exc:  # pragma: no cover - depende de endpoint del navegador
            logger.warning("Fallo enviando Web Push a %s: %s", channel.id, exc)
            return False


class TelegramChannel(NotificationChannel):
    channel_type = "TELEGRAM"

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        if not channel.destination or not self.settings.telegram_bot_token:
            return False
        base_url = f"https://api.telegram.org/bot{self.settings.telegram_bot_token}"
        text = f"*{payload.title}*\n{payload.body}"
        if payload.battery_pct is not None:
            text += f"\nBatería: {payload.battery_pct}%"
        try:
            msg_payload: dict = {
                "chat_id": channel.destination,
                "text": text,
                "parse_mode": "Markdown",
            }
            if payload.is_critical and payload.alert_id:
                msg_payload["reply_markup"] = {
                    "inline_keyboard": [
                        [
                            {
                                "text": "✅ Ya vi la alerta",
                                "callback_data": f"sos_ack:{payload.alert_id}",
                            }
                        ]
                    ]
                }
            async with httpx.AsyncClient(timeout=8.0) as client:
                resp = await client.post(
                    f"{base_url}/sendMessage",
                    json=msg_payload,
                )
                if resp.status_code >= 400:
                    return False
                if payload.lat is not None and payload.lng is not None:
                    await client.post(
                        f"{base_url}/sendLocation",
                        json={
                            "chat_id": channel.destination,
                            "latitude": payload.lat,
                            "longitude": payload.lng,
                        },
                    )
            return True
        except Exception as exc:  # pragma: no cover
            logger.warning("Fallo enviando Telegram a %s: %s", channel.id, exc)
            return False


class WhatsAppCloudChannel(NotificationChannel):
    """Adapter preparado para Fase 2+ (WhatsApp Cloud API oficial)."""

    channel_type = "WHATSAPP_CLOUD"

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        if not self.settings.whatsapp_cloud_enabled:
            return False
        logger.info("WhatsAppCloudChannel pendiente de credenciales para %s", channel.id)
        return False


class SmsChannel(NotificationChannel):
    """Adapter preparado para Fase 2+ (SMS de respaldo para SOS/ETA vencido)."""

    channel_type = "SMS"

    def __init__(self, settings: Settings) -> None:
        self.settings = settings

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        if not self.settings.sms_enabled:
            return False
        logger.info("SmsChannel pendiente de proveedor para %s", channel.id)
        return False


class NotificationDispatcher:
    def __init__(self, channels: list[NotificationChannel]) -> None:
        self._channels = {ch.channel_type: ch for ch in channels}

    @property
    def registered_channel_types(self) -> list[str]:
        return list(self._channels.keys())

    async def dispatch(self, target_channels: list[MemberChannel], payload: AlertPayload) -> int:
        enabled_targets = [
            ch for ch in target_channels if ch.enabled and ch.channel_type in self._channels
        ]
        if not enabled_targets:
            return 0

        results = await asyncio.gather(
            *(self._channels[ch.channel_type].send(ch, payload) for ch in enabled_targets),
            return_exceptions=True,
        )
        return sum(1 for item in results if item is True)


def build_default_dispatcher(settings: Settings | None = None) -> NotificationDispatcher:
    cfg = settings or get_settings()
    return NotificationDispatcher(
        channels=[
            FcmChannel(cfg),
            WebPushChannel(cfg),
            TelegramChannel(cfg),
            WhatsAppCloudChannel(cfg),
            SmsChannel(cfg),
        ]
    )


def get_dispatcher(request: Request) -> NotificationDispatcher:
    dispatcher = getattr(request.app.state, "dispatcher", None)
    if dispatcher is None:
        dispatcher = build_default_dispatcher()
        request.app.state.dispatcher = dispatcher
    return dispatcher

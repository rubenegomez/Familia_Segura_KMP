import asyncio
import json
import logging
from abc import ABC, abstractmethod
from dataclasses import dataclass

import httpx

from app.config import Settings, get_settings
from app.models import MemberChannel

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
            from firebase_admin import messaging

            msg = messaging.Message(
                token=channel.destination,
                notification=messaging.Notification(title=payload.title, body=payload.body),
                data={
                    "event_type": payload.event_type,
                    "trip_id": payload.trip_id or "",
                    "is_critical": str(payload.is_critical).lower(),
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
                    "lat": payload.lat,
                    "lng": payload.lng,
                    "is_critical": payload.is_critical,
                }
            )
            await asyncio.to_thread(
                webpush,
                subscription_info=subscription_info,
                data=data,
                vapid_private_key=self.settings.vapid_private_key,
                vapid_claims={"sub": self.settings.vapid_subject},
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
            async with httpx.AsyncClient(timeout=8.0) as client:
                resp = await client.post(
                    f"{base_url}/sendMessage",
                    json={"chat_id": channel.destination, "text": text, "parse_mode": "Markdown"},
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

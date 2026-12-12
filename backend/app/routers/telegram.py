import json
import logging
from datetime import datetime, timezone

import httpx
from fastapi import APIRouter, Depends, Header, HTTPException, Request, status
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.db import get_db
from app.models import AlertEvent, Member, MemberChannel
from app.services.notifier import (
    AlertPayload,
    NotificationDispatcher,
    get_dispatcher,
    resolve_target_channels,
)

logger = logging.getLogger(__name__)

router = APIRouter(prefix="/api/familia/telegram", tags=["telegram"])


async def _send_telegram_reply(bot_token: str, chat_id: str, text: str) -> None:
    if not bot_token:
        return
    try:
        async with httpx.AsyncClient(timeout=5.0) as client:
            await client.post(
                f"https://api.telegram.org/bot{bot_token}/sendMessage",
                json={"chat_id": chat_id, "text": text},
            )
    except Exception as exc:  # pragma: no cover
        logger.warning("No se pudo responder por Telegram a %s: %s", chat_id, exc)


@router.post("/webhook")
async def telegram_webhook(
    request: Request,
    x_telegram_bot_api_secret_token: str | None = Header(default=None),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    dispatcher: NotificationDispatcher = Depends(get_dispatcher),
) -> dict:
    if (
        settings.telegram_webhook_secret
        and x_telegram_bot_api_secret_token != settings.telegram_webhook_secret
    ):
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Secret de webhook inválido",
        )

    try:
        update = await request.json()
    except json.JSONDecodeError:
        return {"ok": True}

    message = update.get("message")
    if isinstance(message, dict):
        text = str(message.get("text") or "").strip()
        chat = message.get("chat") or {}
        chat_id = str(chat.get("id") or "")
        if text.startswith("/start ") and chat_id:
            token = text.removeprefix("/start ").strip()
            channel = db.scalar(
                select(MemberChannel).where(
                    MemberChannel.channel_type == "TELEGRAM",
                    MemberChannel.link_token == token,
                )
            )
            if channel is not None:
                channel.destination = chat_id
                channel.enabled = True
                db.commit()
                await _send_telegram_reply(
                    settings.telegram_bot_token,
                    chat_id,
                    "✅ Tu Telegram quedó vinculado a Familia Segura para recibir avisos y alertas SOS.",
                )
                return {"ok": True, "linked": True, "member_id": channel.member_id}
            return {"ok": True, "linked": False}

    callback_query = update.get("callback_query")
    if isinstance(callback_query, dict):
        data = str(callback_query.get("data") or "")
        from_user = callback_query.get("from") or {}
        msg_obj = callback_query.get("message") or {}
        chat_obj = msg_obj.get("chat") or {}
        chat_id = str(chat_obj.get("id") or from_user.get("id") or "")

        if data.startswith("sos_ack:") and chat_id:
            alert_id = data.removeprefix("sos_ack:").strip()
            channel = db.scalar(
                select(MemberChannel).where(
                    MemberChannel.channel_type == "TELEGRAM",
                    MemberChannel.destination == chat_id,
                    MemberChannel.enabled.is_(True),
                )
            )
            if channel is None:
                return {"ok": True, "acked": False}

            member = db.get(Member, channel.member_id)
            orig_alert = db.get(AlertEvent, alert_id)
            if member is None or orig_alert is None or orig_alert.circle_id != member.circle_id:
                return {"ok": True, "acked": False}

            ack_event = AlertEvent(
                circle_id=member.circle_id,
                trip_id=orig_alert.trip_id,
                triggered_by_member_id=member.id,
                type="SOS_ACK",
                created_at=datetime.now(timezone.utc),
            )
            db.add(ack_event)
            db.commit()
            db.refresh(ack_event)

            targets = resolve_target_channels(
                db=db,
                circle_id=member.circle_id,
                exclude_member_id=member.id,
                recipient_ids=None,
            )
            await dispatcher.dispatch(
                targets,
                AlertPayload(
                    event_type="SOS_ACK",
                    title="Alerta atendida",
                    body=f"{member.display_name} ya vio la alerta y está respondiendo.",
                    trip_id=orig_alert.trip_id,
                    sender_name=member.display_name,
                    is_critical=False,
                    alert_id=ack_event.id,
                ),
            )
            return {"ok": True, "acked": True, "alert_id": ack_event.id}

    return {"ok": True}

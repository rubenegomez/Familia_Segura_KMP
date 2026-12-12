import asyncio
import logging
from datetime import datetime, timezone

from sqlalchemy import select
from sqlalchemy.orm import Session, sessionmaker

from app.models import AlertEvent, Member, MemberChannel, Trip, TripRecipient
from app.services.notifier import AlertPayload, NotificationDispatcher

logger = logging.getLogger(__name__)


async def check_overdue_trips(
    db: Session,
    dispatcher: NotificationDispatcher,
    now: datetime | None = None,
) -> int:
    """Detecta viajes ACTIVE con ETA vencido, registra alerta y notifica destinatarios."""
    current = now or datetime.now(timezone.utc)
    overdue_trips = list(
        db.scalars(
            select(Trip).where(
                Trip.status == "ACTIVE",
                Trip.eta_at <= current,
                Trip.overdue_notified_at.is_(None),
            )
        )
    )
    if not overdue_trips:
        return 0

    notified_count = 0
    for trip in overdue_trips:
        trip.status = "OVERDUE"
        trip.overdue_notified_at = current

        sender = db.get(Member, trip.member_id)
        sender_name = sender.display_name if sender else "Un familiar"

        alert = AlertEvent(
            circle_id=trip.circle_id,
            trip_id=trip.id,
            triggered_by_member_id=trip.member_id,
            type="ETA_OVERDUE",
            lat=trip.last_lat,
            lng=trip.last_lng,
            battery_pct=trip.last_battery_pct,
            created_at=current,
        )
        db.add(alert)
        db.commit()

        recipient_ids = list(
            db.scalars(
                select(TripRecipient.member_id).where(TripRecipient.trip_id == trip.id)
            )
        )
        if not recipient_ids:
            recipient_ids = list(
                db.scalars(
                    select(Member.id).where(
                        Member.circle_id == trip.circle_id,
                        Member.id != trip.member_id,
                    )
                )
            )

        target_channels = (
            list(
                db.scalars(
                    select(MemberChannel).where(
                        MemberChannel.member_id.in_(recipient_ids),
                        MemberChannel.enabled.is_(True),
                    )
                )
            )
            if recipient_ids
            else []
        )

        payload = AlertPayload(
            event_type="ETA_OVERDUE",
            title="Tiempo estimado vencido",
            body=f"{sender_name} no registró llegada a {trip.dest_label}.",
            trip_id=trip.id,
            sender_name=sender_name,
            lat=trip.last_lat,
            lng=trip.last_lng,
            battery_pct=trip.last_battery_pct,
            is_critical=True,
        )
        await dispatcher.dispatch(target_channels, payload)
        notified_count += 1

    return notified_count


async def run_eta_watcher_loop(
    session_factory: sessionmaker[Session],
    dispatcher: NotificationDispatcher,
    interval_sec: int = 30,
) -> None:
    while True:
        try:
            with session_factory() as db:
                await check_overdue_trips(db, dispatcher)
        except asyncio.CancelledError:
            raise
        except Exception as exc:  # pragma: no cover
            logger.exception("Error en eta_watcher: %s", exc)
        await asyncio.sleep(interval_sec)

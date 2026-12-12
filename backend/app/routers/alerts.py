from fastapi import APIRouter, Depends
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import get_db
from app.models import AlertEvent, Member, Trip
from app.schemas import CircleAlertOut
from app.services.auth import get_current_member
from app.services.notifier import build_osm_url

router = APIRouter(prefix="/api/familia/alerts", tags=["alerts"])


def _format_alert_copy(
    event_type: str,
    sender_name: str,
    dest_label: str | None,
    map_url: str | None,
) -> tuple[str, str]:
    dest = dest_label or "su destino"
    if event_type == "TRIP_STARTED":
        return (
            f"{sender_name} inició un viaje",
            f"{sender_name} salió hacia {dest}.",
        )
    if event_type == "ARRIVED":
        return (
            f"{sender_name} llegó bien",
            f"{sender_name} llegó bien a {dest}.",
        )
    if event_type == "OVERDUE":
        body = f"{sender_name} superó su tiempo estimado hacia {dest}."
        if map_url:
            body += f" Última ubicación: {map_url}"
        return (f"ETA vencido — {sender_name}", body)
    if event_type == "SOS":
        body = f"¡ALERTA SOS de {sender_name}!"
        if map_url:
            body += f" Ubicación: {map_url}"
        return (f"ALERTA SOS — {sender_name}", body)
    if event_type == "SOS_CANCELLED":
        return (
            f"{sender_name} canceló el SOS",
            f"{sender_name} canceló la alerta SOS y confirmó estar a salvo.",
        )
    if event_type == "SOS_ACK":
        return (
            f"{sender_name} ya vio la alerta",
            f"{sender_name} ya vio la alerta y está respondiendo.",
        )
    return (f"Aviso de {sender_name}", f"Evento {event_type} registrado.")


@router.get("", response_model=list[CircleAlertOut])
def list_circle_alerts(
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> list[CircleAlertOut]:
    events = list(
        db.scalars(
            select(AlertEvent)
            .where(AlertEvent.circle_id == current_member.circle_id)
            .order_by(AlertEvent.created_at.desc())
            .limit(50)
        )
    )
    if not events:
        return []

    member_names = {
        m.id: m.display_name
        for m in db.scalars(select(Member).where(Member.circle_id == current_member.circle_id))
    }
    trip_ids = {ev.trip_id for ev in events if ev.trip_id}
    trip_labels: dict[str, str] = {}
    if trip_ids:
        trip_labels = {
            t.id: t.dest_label
            for t in db.scalars(select(Trip).where(Trip.id.in_(trip_ids)))
        }

    result: list[CircleAlertOut] = []
    for ev in events:
        sender_name = member_names.get(ev.triggered_by_member_id, "Familiar")
        dest_label = trip_labels.get(ev.trip_id) if ev.trip_id else None
        map_url = build_osm_url(ev.lat, ev.lng)
        title, body = _format_alert_copy(ev.type, sender_name, dest_label, map_url)
        result.append(
            CircleAlertOut(
                id=ev.id,
                circle_id=ev.circle_id,
                trip_id=ev.trip_id,
                triggered_by_member_id=ev.triggered_by_member_id,
                sender_name=sender_name,
                type=ev.type,
                title=title,
                body=body,
                lat=ev.lat,
                lng=ev.lng,
                map_url=map_url,
                battery_pct=ev.battery_pct,
                is_critical=ev.type in ("SOS", "OVERDUE"),
                created_at=ev.created_at,
            )
        )
    return result

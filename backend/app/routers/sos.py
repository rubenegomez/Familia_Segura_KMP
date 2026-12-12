from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.db import get_db
from app.models import AlertEvent, Member, Trip
from app.schemas import AlertEventOut, SosAckRequest, SosCancelRequest, SosTriggerRequest
from app.services.auth import get_current_member
from app.services.notifier import (
    AlertPayload,
    NotificationDispatcher,
    build_osm_url,
    get_dispatcher,
    resolve_target_channels,
)

router = APIRouter(prefix="/api/familia/sos", tags=["sos"])


@router.post("/trigger", response_model=AlertEventOut, status_code=status.HTTP_201_CREATED)
async def trigger_sos(
    payload: SosTriggerRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    dispatcher: NotificationDispatcher = Depends(get_dispatcher),
) -> AlertEvent:
    now = datetime.now(timezone.utc)
    trip: Trip | None = None

    if payload.trip_id:
        trip = db.scalar(
            select(Trip).where(
                Trip.id == payload.trip_id,
                Trip.circle_id == current_member.circle_id,
                Trip.member_id == current_member.id,
            )
        )
    else:
        trip = db.scalar(
            select(Trip)
            .where(
                Trip.member_id == current_member.id,
                Trip.status.in_(("ACTIVE", "OVERDUE", "SOS")),
            )
            .order_by(Trip.started_at.desc())
        )

    lat = payload.lat
    lng = payload.lng
    battery_pct = payload.battery_pct

    if trip is not None:
        trip.status = "SOS"
        if lat is not None:
            trip.last_lat = lat
        else:
            lat = trip.last_lat
        if lng is not None:
            trip.last_lng = lng
        else:
            lng = trip.last_lng
        if battery_pct is not None:
            trip.last_battery_pct = battery_pct
        else:
            battery_pct = trip.last_battery_pct
        trip.last_heartbeat_at = now

    alert = AlertEvent(
        circle_id=current_member.circle_id,
        trip_id=trip.id if trip else None,
        triggered_by_member_id=current_member.id,
        type="SOS",
        lat=lat,
        lng=lng,
        battery_pct=battery_pct,
        created_at=now,
    )
    db.add(alert)
    db.commit()
    db.refresh(alert)

    channels = resolve_target_channels(
        db=db,
        circle_id=current_member.circle_id,
        exclude_member_id=current_member.id,
        recipient_ids=None,
    )
    map_url = build_osm_url(lat, lng)
    body = f"¡ALERTA SOS de {current_member.display_name}!"
    if map_url:
        body += f" Ubicación: {map_url}"

    await dispatcher.dispatch(
        channels,
        AlertPayload(
            event_type="SOS",
            title=f"ALERTA SOS — {current_member.display_name}",
            body=body,
            trip_id=trip.id if trip else None,
            sender_name=current_member.display_name,
            lat=lat,
            lng=lng,
            battery_pct=battery_pct,
            is_critical=True,
            alert_id=alert.id,
            map_url=map_url,
        ),
    )
    return alert


@router.post("/cancel", response_model=AlertEventOut)
async def cancel_sos(
    payload: SosCancelRequest | None = None,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    dispatcher: NotificationDispatcher = Depends(get_dispatcher),
) -> AlertEvent:
    now = datetime.now(timezone.utc)
    query = select(Trip).where(
        Trip.member_id == current_member.id,
        Trip.circle_id == current_member.circle_id,
        Trip.status == "SOS",
    )
    if payload and payload.trip_id:
        query = query.where(Trip.id == payload.trip_id)

    trip = db.scalar(query.order_by(Trip.started_at.desc()))
    if trip is not None:
        trip.status = "OVERDUE" if trip.overdue_notified_at else "ACTIVE"

    alert = AlertEvent(
        circle_id=current_member.circle_id,
        trip_id=trip.id if trip else None,
        triggered_by_member_id=current_member.id,
        type="SOS_CANCELLED",
        created_at=now,
    )
    db.add(alert)
    db.commit()
    db.refresh(alert)

    channels = resolve_target_channels(
        db=db,
        circle_id=current_member.circle_id,
        exclude_member_id=current_member.id,
        recipient_ids=None,
    )
    await dispatcher.dispatch(
        channels,
        AlertPayload(
            event_type="SOS_CANCELLED",
            title=f"{current_member.display_name} canceló el SOS",
            body=f"{current_member.display_name} canceló la alerta SOS y confirmó estar a salvo.",
            trip_id=trip.id if trip else None,
            sender_name=current_member.display_name,
            is_critical=False,
            alert_id=alert.id,
        ),
    )
    return alert


@router.post("/ack", response_model=AlertEventOut)
async def ack_sos(
    payload: SosAckRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    dispatcher: NotificationDispatcher = Depends(get_dispatcher),
) -> AlertEvent:
    orig_alert = db.scalar(
        select(AlertEvent).where(
            AlertEvent.id == payload.alert_id,
            AlertEvent.circle_id == current_member.circle_id,
        )
    )
    if orig_alert is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Alerta no encontrada")

    ack_event = AlertEvent(
        circle_id=current_member.circle_id,
        trip_id=orig_alert.trip_id,
        triggered_by_member_id=current_member.id,
        type="SOS_ACK",
        created_at=datetime.now(timezone.utc),
    )
    db.add(ack_event)
    db.commit()
    db.refresh(ack_event)

    channels = resolve_target_channels(
        db=db,
        circle_id=current_member.circle_id,
        exclude_member_id=current_member.id,
        recipient_ids=None,
    )
    await dispatcher.dispatch(
        channels,
        AlertPayload(
            event_type="SOS_ACK",
            title=f"{current_member.display_name} ya vio la alerta",
            body=f"{current_member.display_name} ya vio la alerta y está respondiendo.",
            trip_id=orig_alert.trip_id,
            sender_name=current_member.display_name,
            is_critical=False,
            alert_id=ack_event.id,
        ),
    )
    return ack_event

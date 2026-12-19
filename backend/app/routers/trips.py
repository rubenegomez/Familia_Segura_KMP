from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import select
from sqlalchemy.orm import Session, selectinload

from app.db import get_db
from app.models import AlertEvent, Member, Place, Trip, TripRecipient
from app.schemas import TripArriveRequest, TripHeartbeatRequest, TripOut, TripStartRequest
from app.services.auth import get_current_member
from app.services.notifier import (
    AlertPayload,
    NotificationDispatcher,
    build_osm_url,
    get_dispatcher,
    resolve_target_channels,
)

router = APIRouter(prefix="/api/familia/trips", tags=["trips"])

IN_PROGRESS_STATUSES = ("ACTIVE", "OVERDUE", "SOS")


def _trip_to_out(trip: Trip) -> TripOut:
    return TripOut(
        id=trip.id,
        circle_id=trip.circle_id,
        member_id=trip.member_id,
        origin_place_id=trip.origin_place_id,
        dest_place_id=trip.dest_place_id,
        dest_lat=trip.dest_lat,
        dest_lng=trip.dest_lng,
        dest_radius_m=trip.dest_radius_m,
        dest_label=trip.dest_label,
        is_open_destination=bool(trip.is_open_destination),
        status=trip.status,
        eta_minutes=trip.eta_minutes,
        started_at=trip.started_at,
        eta_at=trip.eta_at,
        arrived_at=trip.arrived_at,
        overdue_notified_at=trip.overdue_notified_at,
        last_lat=trip.last_lat,
        last_lng=trip.last_lng,
        last_accuracy_m=trip.last_accuracy_m,
        last_battery_pct=trip.last_battery_pct,
        last_heartbeat_at=trip.last_heartbeat_at,
        recipient_ids=[r.member_id for r in trip.recipients],
    )


def _get_owned_trip_or_404(db: Session, trip_id: str, member: Member) -> Trip:
    trip = db.scalar(
        select(Trip)
        .options(selectinload(Trip.recipients))
        .where(
            Trip.id == trip_id,
            Trip.circle_id == member.circle_id,
            Trip.member_id == member.id,
        )
    )
    if trip is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Viaje no encontrado")
    return trip


@router.post("", response_model=TripOut, status_code=status.HTTP_201_CREATED)
async def start_trip(
    payload: TripStartRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    dispatcher: NotificationDispatcher = Depends(get_dispatcher),
) -> TripOut:
    existing_active = db.scalar(
        select(Trip.id).where(
            Trip.member_id == current_member.id,
            Trip.status.in_(IN_PROGRESS_STATUSES),
        )
    )
    if existing_active is not None:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="Ya tenés un viaje activo en curso",
        )

    if payload.origin_place_id:
        origin_place = db.scalar(
            select(Place).where(
                Place.id == payload.origin_place_id,
                Place.circle_id == current_member.circle_id,
            )
        )
        if origin_place is None:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail="Lugar de origen no encontrado",
            )

    is_open_destination = False
    if payload.dest_place_id:
        dest_place = db.scalar(
            select(Place).where(
                Place.id == payload.dest_place_id,
                Place.circle_id == current_member.circle_id,
            )
        )
        if dest_place is None:
            raise HTTPException(
                status_code=status.HTTP_404_NOT_FOUND,
                detail="Lugar de destino no encontrado",
            )
        dest_lat = dest_place.lat
        dest_lng = dest_place.lng
        dest_radius_m = dest_place.radius_m
        dest_label = payload.dest_label.strip() if payload.dest_label else dest_place.name
    elif payload.is_open_destination:
        is_open_destination = True
        dest_lat = 0.0
        dest_lng = 0.0
        dest_radius_m = 0
        dest_label = (payload.dest_label or "").strip() or "Destino libre"
    else:
        if payload.dest_lat is None or payload.dest_lng is None or not payload.dest_label:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail="Indicá dest_place_id o dest_lat, dest_lng y dest_label",
            )
        dest_lat = payload.dest_lat
        dest_lng = payload.dest_lng
        dest_radius_m = payload.dest_radius_m
        dest_label = payload.dest_label.strip()

    unique_recipients = list(dict.fromkeys(mid for mid in payload.recipient_member_ids if mid != current_member.id))
    if unique_recipients:
        circle_member_ids = set(
            db.scalars(
                select(Member.id).where(
                    Member.circle_id == current_member.circle_id,
                    Member.id.in_(unique_recipients),
                )
            )
        )
        if len(circle_member_ids) != len(unique_recipients):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="Uno o más destinatarios no pertenecen a tu círculo",
            )

    now = datetime.now(timezone.utc)
    trip = Trip(
        circle_id=current_member.circle_id,
        member_id=current_member.id,
        origin_place_id=payload.origin_place_id,
        dest_place_id=payload.dest_place_id,
        dest_lat=dest_lat,
        dest_lng=dest_lng,
        dest_radius_m=dest_radius_m,
        dest_label=dest_label,
        is_open_destination=is_open_destination,
        status="ACTIVE",
        eta_minutes=payload.eta_minutes,
        started_at=now,
        eta_at=now + timedelta(minutes=payload.eta_minutes),
    )
    db.add(trip)
    db.flush()

    for mid in unique_recipients:
        db.add(TripRecipient(trip_id=trip.id, member_id=mid))

    alert = AlertEvent(
        circle_id=current_member.circle_id,
        trip_id=trip.id,
        triggered_by_member_id=current_member.id,
        type="TRIP_STARTED",
        created_at=now,
    )
    db.add(alert)
    db.commit()

    refreshed = _get_owned_trip_or_404(db, trip.id, current_member)
    channels = resolve_target_channels(
        db=db,
        circle_id=current_member.circle_id,
        exclude_member_id=current_member.id,
        recipient_ids=unique_recipients or None,
    )
    start_body = (
        f"{current_member.display_name} inició un viaje sin destino fijo (ETA {payload.eta_minutes} min)."
        if is_open_destination and dest_label == "Destino libre"
        else f"{current_member.display_name} salió hacia {dest_label} (ETA {payload.eta_minutes} min)."
    )
    await dispatcher.dispatch(
        channels,
        AlertPayload(
            event_type="TRIP_STARTED",
            title=f"{current_member.display_name} inició un viaje",
            body=start_body,
            trip_id=trip.id,
            sender_name=current_member.display_name,
            alert_id=alert.id,
            is_critical=False,
        ),
    )
    return _trip_to_out(refreshed)


@router.get("/active", response_model=TripOut | None)
def get_active_trip(
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> TripOut | None:
    trip = db.scalar(
        select(Trip)
        .options(selectinload(Trip.recipients))
        .where(
            Trip.member_id == current_member.id,
            Trip.status.in_(IN_PROGRESS_STATUSES),
        )
        .order_by(Trip.started_at.desc())
    )
    return _trip_to_out(trip) if trip else None


@router.get("/circle", response_model=list[TripOut])
def get_circle_active_trips(
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> list[TripOut]:
    trips = list(
        db.scalars(
            select(Trip)
            .options(selectinload(Trip.recipients))
            .where(
                Trip.circle_id == current_member.circle_id,
                Trip.status.in_(IN_PROGRESS_STATUSES),
            )
            .order_by(Trip.started_at.desc())
        )
    )
    return [_trip_to_out(t) for t in trips]


@router.post("/{trip_id}/heartbeat", response_model=TripOut)
def trip_heartbeat(
    trip_id: str,
    payload: TripHeartbeatRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> TripOut:
    trip = _get_owned_trip_or_404(db, trip_id, current_member)
    if trip.status not in IN_PROGRESS_STATUSES:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="El viaje ya finalizó o fue cancelado",
        )

    trip.last_lat = payload.lat
    trip.last_lng = payload.lng
    trip.last_accuracy_m = payload.accuracy_m
    trip.last_battery_pct = payload.battery_pct
    trip.last_heartbeat_at = datetime.now(timezone.utc)
    db.commit()
    db.refresh(trip)
    return _trip_to_out(trip)


@router.post("/{trip_id}/arrive", response_model=TripOut)
async def arrive_trip(
    trip_id: str,
    payload: TripArriveRequest | None = None,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    dispatcher: NotificationDispatcher = Depends(get_dispatcher),
) -> TripOut:
    trip = _get_owned_trip_or_404(db, trip_id, current_member)
    if trip.status not in IN_PROGRESS_STATUSES:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="El viaje ya finalizó o fue cancelado",
        )

    now = datetime.now(timezone.utc)
    battery_pct = payload.battery_pct if payload and payload.battery_pct is not None else trip.last_battery_pct
    if payload and payload.lat is not None and payload.lng is not None:
        alert_lat = payload.lat
        alert_lng = payload.lng
    elif trip.is_open_destination:
        alert_lat = trip.last_lat
        alert_lng = trip.last_lng
    else:
        alert_lat = trip.dest_lat
        alert_lng = trip.dest_lng

    trip.status = "ARRIVED"
    trip.arrived_at = now
    trip.last_battery_pct = battery_pct
    trip.purge_location()

    alert = AlertEvent(
        circle_id=trip.circle_id,
        trip_id=trip.id,
        triggered_by_member_id=current_member.id,
        type="ARRIVED",
        lat=alert_lat,
        lng=alert_lng,
        battery_pct=battery_pct,
        created_at=now,
    )
    db.add(alert)
    db.commit()
    db.refresh(trip)

    recipient_ids = [r.member_id for r in trip.recipients]
    channels = resolve_target_channels(
        db=db,
        circle_id=trip.circle_id,
        exclude_member_id=current_member.id,
        recipient_ids=recipient_ids or None,
    )
    arrived_body = (
        f"{current_member.display_name} avisó que llegó bien."
        if trip.is_open_destination and trip.dest_label == "Destino libre"
        else f"{current_member.display_name} llegó bien a {trip.dest_label}."
    )
    await dispatcher.dispatch(
        channels,
        AlertPayload(
            event_type="ARRIVED",
            title=f"{current_member.display_name} llegó bien",
            body=arrived_body,
            trip_id=trip.id,
            sender_name=current_member.display_name,
            lat=alert_lat,
            lng=alert_lng,
            battery_pct=battery_pct,
            is_critical=False,
            alert_id=alert.id,
            map_url=build_osm_url(alert_lat, alert_lng),
        ),
    )
    return _trip_to_out(trip)


@router.post("/{trip_id}/cancel", response_model=TripOut)
def cancel_trip(
    trip_id: str,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> TripOut:
    trip = _get_owned_trip_or_404(db, trip_id, current_member)
    if trip.status not in IN_PROGRESS_STATUSES:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail="El viaje ya finalizó o fue cancelado",
        )

    trip.status = "CANCELLED"
    trip.purge_location()
    db.commit()
    db.refresh(trip)
    return _trip_to_out(trip)

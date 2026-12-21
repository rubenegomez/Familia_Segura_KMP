from datetime import datetime, timedelta, timezone
from urllib.parse import quote

from fastapi import APIRouter, Depends, HTTPException, Request, Response, status
from sqlalchemy import delete, select, update
from sqlalchemy.orm import Session, selectinload

from app.config import Settings, get_settings
from app.db import get_db
from app.models import AlertEvent, Circle, Member, MemberChannel, Place, Trip, TripRecipient
from app.schemas import (
    AuthSessionResponse,
    ChannelOut,
    CircleDetailResponse,
    CreateCircleRequest,
    CreateExternalContactRequest,
    ExternalContactLinkResponse,
    JoinCircleRequest,
    MemberOut,
    RotateInviteResponse,
    UpdateDeviceRequest,
    UpdateMemberRequest,
)
from app.services.auth import (
    generate_auth_token,
    generate_invite_code,
    generate_link_token,
    get_current_member,
    hash_token,
)
from app.services.rate_limit import join_rate_limiter

router = APIRouter(prefix="/api/familia", tags=["circles"])


def _ensure_utc(dt: datetime) -> datetime:
    return dt.replace(tzinfo=timezone.utc) if dt.tzinfo is None else dt


def _allocate_unique_invite_code(db: Session) -> str:
    for _ in range(10):
        candidate = generate_invite_code()
        exists = db.scalar(select(Circle.id).where(Circle.invite_code == candidate))
        if exists is None:
            return candidate
    raise HTTPException(
        status_code=status.HTTP_500_INTERNAL_SERVER_ERROR,
        detail="No se pudo generar un código de invitación único",
    )


def _upsert_fcm_channel(db: Session, member_id: str, fcm_token: str) -> None:
    rows = list(
        db.scalars(
            select(MemberChannel)
            .where(
                MemberChannel.member_id == member_id,
                MemberChannel.channel_type == "FCM",
            )
            .order_by(MemberChannel.created_at.asc())
        )
    )
    if not rows:
        db.add(
            MemberChannel(
                member_id=member_id,
                channel_type="FCM",
                destination=fcm_token,
                enabled=True,
            )
        )
        return
    rows[0].destination = fcm_token
    rows[0].enabled = True
    for dup in rows[1:]:
        db.delete(dup)


@router.post("/circles", response_model=AuthSessionResponse, status_code=status.HTTP_201_CREATED)
def create_circle(
    payload: CreateCircleRequest,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> AuthSessionResponse:
    now = datetime.now(timezone.utc)
    invite_code = _allocate_unique_invite_code(db)
    expires_at = now + timedelta(hours=settings.invite_code_ttl_hours)

    circle = Circle(
        name=payload.circle_name.strip(),
        invite_code=invite_code,
        invite_expires_at=expires_at,
    )
    db.add(circle)
    db.flush()

    raw_token = generate_auth_token()
    member = Member(
        circle_id=circle.id,
        display_name=payload.display_name.strip(),
        role="ADMIN",
        auth_token_hash=hash_token(raw_token),
        platform=payload.platform,
    )
    db.add(member)
    db.flush()

    if payload.fcm_token:
        _upsert_fcm_channel(db, member.id, payload.fcm_token.strip())

    db.commit()
    return AuthSessionResponse(
        circle_id=circle.id,
        circle_name=circle.name,
        invite_code=circle.invite_code,
        invite_expires_at=_ensure_utc(circle.invite_expires_at),
        member_id=member.id,
        display_name=member.display_name,
        role=member.role,
        auth_token=raw_token,
    )


@router.post(
    "/circles/join",
    response_model=AuthSessionResponse,
    status_code=status.HTTP_201_CREATED,
)
def join_circle(
    payload: JoinCircleRequest,
    request: Request,
    db: Session = Depends(get_db),
) -> AuthSessionResponse:
    client_ip = request.client.host if request.client else "unknown"
    if not join_rate_limiter.check_and_hit(client_ip):
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail="Demasiados intentos de ingreso. Esperá unos minutos.",
        )

    code = payload.invite_code.strip().upper()
    circle = db.scalar(select(Circle).where(Circle.invite_code == code))
    if circle is None:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Código de invitación inválido",
        )

    now = datetime.now(timezone.utc)
    if _ensure_utc(circle.invite_expires_at) < now:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="El código de invitación expiró",
        )

    raw_token = generate_auth_token()
    member = Member(
        circle_id=circle.id,
        display_name=payload.display_name.strip(),
        role="MEMBER",
        auth_token_hash=hash_token(raw_token),
        platform=payload.platform,
    )
    db.add(member)
    db.flush()

    if payload.fcm_token:
        _upsert_fcm_channel(db, member.id, payload.fcm_token.strip())

    db.commit()
    return AuthSessionResponse(
        circle_id=circle.id,
        circle_name=circle.name,
        invite_code=circle.invite_code,
        invite_expires_at=_ensure_utc(circle.invite_expires_at),
        member_id=member.id,
        display_name=member.display_name,
        role=member.role,
        auth_token=raw_token,
    )


@router.get("/circles/me", response_model=CircleDetailResponse)
def get_my_circle(
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> CircleDetailResponse:
    circle = db.scalar(
        select(Circle)
        .options(selectinload(Circle.members).selectinload(Member.channels))
        .where(Circle.id == current_member.circle_id)
    )
    if circle is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Círculo no encontrado")

    now = datetime.now(timezone.utc)
    if _ensure_utc(circle.invite_expires_at) <= now + timedelta(minutes=5):
        circle.invite_code = _allocate_unique_invite_code(db)
        circle.invite_expires_at = now + timedelta(hours=settings.invite_code_ttl_hours)
        db.commit()

    members_out = [
        MemberOut(
            id=m.id,
            display_name=m.display_name,
            role=m.role,
            platform=m.platform,
            sound_enabled=m.sound_enabled,
            channels=[
                ChannelOut(
                    id=ch.id,
                    channel_type=ch.channel_type,
                    enabled=ch.enabled,
                    linked=bool(ch.destination),
                )
                for ch in m.channels
            ],
        )
        for m in circle.members
    ]

    return CircleDetailResponse(
        id=circle.id,
        name=circle.name,
        invite_code=circle.invite_code,
        invite_expires_at=_ensure_utc(circle.invite_expires_at),
        members=members_out,
    )


@router.post("/circles/invite/rotate", response_model=RotateInviteResponse)
def rotate_invite_code(
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> RotateInviteResponse:
    if current_member.role != "ADMIN":
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Solo el administrador del círculo puede rotar el código",
        )

    circle = db.get(Circle, current_member.circle_id)
    if circle is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Círculo no encontrado")

    circle.invite_code = _allocate_unique_invite_code(db)
    circle.invite_expires_at = datetime.now(timezone.utc) + timedelta(
        hours=settings.invite_code_ttl_hours
    )
    db.commit()
    return RotateInviteResponse(
        invite_code=circle.invite_code,
        invite_expires_at=_ensure_utc(circle.invite_expires_at),
    )


@router.post(
    "/circles/contacts/external",
    response_model=ExternalContactLinkResponse,
    status_code=status.HTTP_201_CREATED,
)
def create_external_contact(
    payload: CreateExternalContactRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> ExternalContactLinkResponse:
    platform = "WEB_ONLY" if payload.channel_type == "WEB_PUSH" else "TELEGRAM_ONLY"
    contact = Member(
        circle_id=current_member.circle_id,
        display_name=payload.display_name.strip(),
        role="MEMBER",
        auth_token_hash=None,
        platform=platform,
    )
    db.add(contact)
    db.flush()

    link_token = generate_link_token()
    channel = MemberChannel(
        member_id=contact.id,
        channel_type=payload.channel_type,
        destination=None,
        link_token=link_token,
        enabled=False,
    )
    db.add(channel)
    db.commit()

    base_url = settings.public_base_url.rstrip("/")
    web_push_url: str | None = None
    telegram_url: str | None = None

    if payload.channel_type == "WEB_PUSH":
        web_push_url = f"{base_url}/familia/join/{link_token}"
        target_link = web_push_url
    else:
        bot_username = settings.telegram_bot_username.strip().lstrip("@")
        if bot_username:
            telegram_url = f"https://t.me/{bot_username}?start={link_token}"
            target_link = telegram_url
        else:
            target_link = link_token

    circle = db.get(Circle, current_member.circle_id)
    circle_name = circle.name if circle else "Familia Segura"
    share_msg = (
        f"Hola {contact.display_name}, soy {current_member.display_name}. "
        f"Te agregué al círculo '{circle_name}' en Familia Segura para avisarte cuando salgo, "
        f"llego bien o en SOS. Activá los avisos acá: {target_link}"
    )
    whatsapp_share_url = f"https://wa.me/?text={quote(share_msg)}"

    return ExternalContactLinkResponse(
        member_id=contact.id,
        channel_id=channel.id,
        channel_type=channel.channel_type,
        link_token=link_token,
        web_push_url=web_push_url,
        telegram_url=telegram_url,
        whatsapp_share_url=whatsapp_share_url,
    )


@router.patch("/members/me/device", response_model=MemberOut)
def update_my_device(
    payload: UpdateDeviceRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> MemberOut:
    if payload.sound_enabled is not None:
        current_member.sound_enabled = payload.sound_enabled
    if payload.fcm_token:
        _upsert_fcm_channel(db, current_member.id, payload.fcm_token.strip())

    db.commit()
    db.refresh(current_member)
    channels = list(
        db.scalars(select(MemberChannel).where(MemberChannel.member_id == current_member.id))
    )
    return MemberOut(
        id=current_member.id,
        display_name=current_member.display_name,
        role=current_member.role,
        platform=current_member.platform,
        sound_enabled=current_member.sound_enabled,
        channels=[
            ChannelOut(
                id=ch.id,
                channel_type=ch.channel_type,
                enabled=ch.enabled,
                linked=bool(ch.destination),
            )
            for ch in channels
        ],
    )


@router.patch("/circles/members/{member_id}", response_model=MemberOut)
def update_circle_member(
    member_id: str,
    payload: UpdateMemberRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> MemberOut:
    clean_name = payload.display_name.strip()
    if not clean_name:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="El nombre no puede estar vacío",
        )
    if member_id != current_member.id and current_member.role != "ADMIN":
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Solo el administrador puede cambiar el nombre de otros integrantes",
        )

    target = db.scalar(
        select(Member)
        .options(selectinload(Member.channels))
        .where(
            Member.id == member_id,
            Member.circle_id == current_member.circle_id,
        )
    )
    if target is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Miembro no encontrado en este círculo",
        )

    target.display_name = clean_name
    db.commit()
    db.refresh(target)
    return MemberOut(
        id=target.id,
        display_name=target.display_name,
        role=target.role,
        platform=target.platform,
        sound_enabled=target.sound_enabled,
        channels=[
            ChannelOut(
                id=ch.id,
                channel_type=ch.channel_type,
                enabled=ch.enabled,
                linked=bool(ch.destination),
            )
            for ch in target.channels
        ],
    )


@router.delete("/circles/members/{member_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_circle_member(
    member_id: str,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> Response:
    if current_member.role != "ADMIN":
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Solo el administrador puede eliminar miembros del círculo",
        )
    if member_id == current_member.id:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="No podés eliminarte a vos mismo desde aquí",
        )

    target = db.scalar(
        select(Member).where(
            Member.id == member_id,
            Member.circle_id == current_member.circle_id,
        )
    )
    if target is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Miembro no encontrado en este círculo",
        )

    member_trip_ids = list(db.scalars(select(Trip.id).where(Trip.member_id == target.id)))
    if member_trip_ids:
        db.execute(
            update(AlertEvent)
            .where(AlertEvent.trip_id.in_(member_trip_ids))
            .values(trip_id=None)
        )
        db.execute(delete(TripRecipient).where(TripRecipient.trip_id.in_(member_trip_ids)))
        db.execute(delete(Trip).where(Trip.id.in_(member_trip_ids)))

    db.execute(delete(TripRecipient).where(TripRecipient.member_id == target.id))
    db.execute(delete(AlertEvent).where(AlertEvent.triggered_by_member_id == target.id))
    db.execute(update(Place).where(Place.owner_member_id == target.id).values(owner_member_id=None))

    db.delete(target)
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)

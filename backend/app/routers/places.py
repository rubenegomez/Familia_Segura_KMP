from fastapi import APIRouter, Depends, HTTPException, Response, status
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.db import get_db
from app.models import Member, Place
from app.schemas import PlaceCreateRequest, PlaceOut, PlaceUpdateRequest
from app.services.auth import get_current_member

router = APIRouter(prefix="/api/familia/places", tags=["places"])

MAX_PLACES_PER_CIRCLE = 15


def _get_circle_place_or_404(db: Session, place_id: str, circle_id: str) -> Place:
    place = db.scalar(
        select(Place).where(Place.id == place_id, Place.circle_id == circle_id)
    )
    if place is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Lugar no encontrado",
        )
    return place


@router.get("", response_model=list[PlaceOut])
def list_places(
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> list[Place]:
    return list(
        db.scalars(
            select(Place)
            .where(Place.circle_id == current_member.circle_id)
            .order_by(Place.name.asc())
        )
    )


@router.post("", response_model=PlaceOut, status_code=status.HTTP_201_CREATED)
def create_place(
    payload: PlaceCreateRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> Place:
    current_count = db.scalar(
        select(func.count(Place.id)).where(Place.circle_id == current_member.circle_id)
    )
    if (current_count or 0) >= MAX_PLACES_PER_CIRCLE:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Máximo de {MAX_PLACES_PER_CIRCLE} lugares frecuentes por círculo alcanzado",
        )

    place = Place(
        circle_id=current_member.circle_id,
        owner_member_id=current_member.id,
        name=payload.name.strip(),
        category=payload.category,
        lat=payload.lat,
        lng=payload.lng,
        radius_m=payload.radius_m,
    )
    db.add(place)
    db.commit()
    db.refresh(place)
    return place


@router.patch("/{place_id}", response_model=PlaceOut)
def update_place(
    place_id: str,
    payload: PlaceUpdateRequest,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> Place:
    place = _get_circle_place_or_404(db, place_id, current_member.circle_id)
    if payload.name is not None:
        place.name = payload.name.strip()
    if payload.category is not None:
        place.category = payload.category
    if payload.lat is not None:
        place.lat = payload.lat
    if payload.lng is not None:
        place.lng = payload.lng
    if payload.radius_m is not None:
        place.radius_m = payload.radius_m

    db.commit()
    db.refresh(place)
    return place


@router.delete("/{place_id}", status_code=status.HTTP_204_NO_CONTENT)
def delete_place(
    place_id: str,
    current_member: Member = Depends(get_current_member),
    db: Session = Depends(get_db),
) -> Response:
    place = _get_circle_place_or_404(db, place_id, current_member.circle_id)
    db.delete(place)
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)

from fastapi import APIRouter

from app.services.notifier import build_default_dispatcher

router = APIRouter(prefix="/api/familia", tags=["health"])


@router.get("/health")
async def health_check() -> dict:
    dispatcher = build_default_dispatcher()
    return {
        "status": "ok",
        "service": "familia-segura-api",
        "channels": dispatcher.registered_channel_types,
    }

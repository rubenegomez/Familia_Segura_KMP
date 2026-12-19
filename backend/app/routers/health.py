from fastapi import APIRouter

from app.config import get_settings
from app.services.notifier import build_default_dispatcher

router = APIRouter(prefix="/api/familia", tags=["health"])


@router.get("/health")
async def health_check() -> dict:
    dispatcher = build_default_dispatcher()
    settings = get_settings()
    return {
        "status": "ok",
        "service": "familia-segura-api",
        "channels": dispatcher.registered_channel_types,
        "releases": {
            "official": {
                "version_code": settings.app_official_version_code,
                "version_name": settings.app_official_version_name,
                "download_url": settings.app_official_download_url,
                "changelog": settings.parse_changelog(settings.app_official_changelog),
            },
            "beta": {
                "version_code": settings.app_beta_version_code,
                "version_name": settings.app_beta_version_name,
                "download_url": settings.app_beta_download_url,
                "changelog": settings.parse_changelog(settings.app_beta_changelog),
            },
        },
    }

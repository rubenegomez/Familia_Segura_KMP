from functools import lru_cache
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Configuración del microservicio Familia Segura."""

    database_url: str = "sqlite:///./data/familia_segura.db"
    eta_watcher_interval_sec: int = 30
    invite_code_ttl_hours: int = 24
    public_base_url: str = "https://ellocodelpedal.duckdns.org"

    telegram_bot_token: str = ""
    telegram_bot_username: str = ""
    telegram_webhook_secret: str = ""

    vapid_public_key: str = ""
    vapid_private_key: str = ""
    vapid_subject: str = "mailto:admin@familiasegura.app"

    firebase_credentials_path: str = ""

    whatsapp_cloud_enabled: bool = False
    sms_enabled: bool = False

    app_official_version_code: int = 3
    app_official_version_name: str = "1.0.1"
    app_official_download_url: str = "https://ellocodelpedal.duckdns.org/familia-segura.html"
    app_beta_version_code: int = 3
    app_beta_version_name: str = "1.0.1-beta"
    app_beta_download_url: str = "https://ellocodelpedal.duckdns.org/beta/familia-segura.html"

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


@lru_cache
def get_settings() -> Settings:
    return Settings()

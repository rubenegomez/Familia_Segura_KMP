import json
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

    app_official_version_code: int = 7
    app_official_version_name: str = "1.0.3"
    app_official_download_url: str = "https://ellocodelpedal.duckdns.org/familia-segura.html"
    app_official_changelog: str = "Pantallas compactas con filas deslizables y subpantallas en Lugares, Círculo y Ajustes|Navegación directa en Google Maps desde alertas SOS y notificaciones|Códigos de invitación con renovación automática y edición de nombres en el círculo|ETA flexible con reloj, viaje libre, radio desde 50 m y rutinas cada N días|Switch SOS a todos mis círculos, compatibilidad Android 7 (TLS) y Web Push reforzado"
    app_beta_version_code: int = 7
    app_beta_version_name: str = "1.0.3-beta"
    app_beta_download_url: str = "https://ellocodelpedal.duckdns.org/beta/familia-segura.html"
    app_beta_changelog: str = "Pantallas compactas con filas deslizables y subpantallas en Lugares, Círculo y Ajustes|Navegación directa en Google Maps desde alertas SOS y notificaciones|Códigos de invitación con renovación automática y edición de nombres en el círculo|Avisos pendientes sin conexión con opción de descartar y mejoras de estabilidad"

    @staticmethod
    def parse_changelog(raw: str) -> list[str]:
        text = raw.strip()
        if not text:
            return []
        if text.startswith("["):
            try:
                parsed = json.loads(text)
            except json.JSONDecodeError:
                parsed = None
            if isinstance(parsed, list):
                return [str(item).strip() for item in parsed if str(item).strip()]
        sep = "\n" if "\n" in text else "|"
        return [part.strip() for part in text.split(sep) if part.strip()]

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )


@lru_cache
def get_settings() -> Settings:
    return Settings()

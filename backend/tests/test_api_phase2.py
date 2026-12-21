from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.orm import Session, sessionmaker

from app.config import Settings, get_settings
from app.db import Base, _build_engine, get_db
from app.main import app
from app.models import Circle, MemberChannel
from app.services.notifier import AlertPayload, NotificationChannel, NotificationDispatcher, get_dispatcher
from app.services.rate_limit import join_rate_limiter


class SpyChannel(NotificationChannel):
    def __init__(self, channel_type: str) -> None:
        self.channel_type = channel_type
        self.deliveries: list[tuple[str, str | None, AlertPayload]] = []

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        self.deliveries.append((channel.member_id, channel.destination, payload))
        return True


@dataclass
class ApiHarness:
    client: TestClient
    session_factory: sessionmaker[Session]
    fcm: SpyChannel
    web_push: SpyChannel
    telegram: SpyChannel


@pytest.fixture()
def harness(tmp_path: Path):
    db_file = tmp_path / "phase2.db"
    eng = _build_engine(f"sqlite:///{db_file}")
    Base.metadata.create_all(bind=eng)
    TestingSession = sessionmaker(bind=eng, autoflush=False, autocommit=False, expire_on_commit=False)

    fcm = SpyChannel("FCM")
    web_push = SpyChannel("WEB_PUSH")
    telegram = SpyChannel("TELEGRAM")
    dispatcher = NotificationDispatcher([fcm, web_push, telegram])

    def _override_db():
        db = TestingSession()
        try:
            yield db
        finally:
            db.close()

    test_settings = Settings(
        database_url=f"sqlite:///{db_file}",
        telegram_bot_username="FamiliaSeguraTestBot",
        telegram_webhook_secret="tg-secret-123",
        vapid_public_key="BTestPublicKey123",
        public_base_url="https://ellocodelpedal.duckdns.org",
    )

    app.dependency_overrides[get_db] = _override_db
    app.dependency_overrides[get_dispatcher] = lambda: dispatcher
    app.dependency_overrides[get_settings] = lambda: test_settings
    join_rate_limiter.reset()

    with TestClient(app) as client:
        yield ApiHarness(
            client=client,
            session_factory=TestingSession,
            fcm=fcm,
            web_push=web_push,
            telegram=telegram,
        )

    app.dependency_overrides.clear()
    join_rate_limiter.reset()
    eng.dispose()


def _auth_header(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def test_circle_onboarding_rotate_and_rate_limit(harness: ApiHarness) -> None:
    c = harness.client

    resp_create = c.post(
        "/api/familia/circles",
        json={
            "circle_name": "Familia Gómez",
            "display_name": "Rubén",
            "platform": "ANDROID",
            "fcm_token": "fcm-ruben",
        },
    )
    assert resp_create.status_code == 201
    admin_session = resp_create.json()
    assert len(admin_session["invite_code"]) == 6
    assert admin_session["role"] == "ADMIN"

    # Join case-insensitive
    resp_join = c.post(
        "/api/familia/circles/join",
        json={
            "invite_code": admin_session["invite_code"].lower(),
            "display_name": "Ana",
            "platform": "IOS",
            "fcm_token": "fcm-ana",
        },
    )
    assert resp_join.status_code == 201
    member_session = resp_join.json()
    assert member_session["role"] == "MEMBER"

    # Member no puede rotar
    resp_rot_forbidden = c.post(
        "/api/familia/circles/invite/rotate",
        headers=_auth_header(member_session["auth_token"]),
    )
    assert resp_rot_forbidden.status_code == 403

    # Admin sí puede rotar
    resp_rot = c.post(
        "/api/familia/circles/invite/rotate",
        headers=_auth_header(admin_session["auth_token"]),
    )
    assert resp_rot.status_code == 200
    new_code = resp_rot.json()["invite_code"]
    assert len(new_code) == 6

    # GET /circles/me lista miembros y canales
    resp_me = c.get("/api/familia/circles/me", headers=_auth_header(admin_session["auth_token"]))
    assert resp_me.status_code == 200
    assert len(resp_me.json()["members"]) == 2

    # Código vencido devuelve 400
    with harness.session_factory() as db:
        circle = db.get(Circle, admin_session["circle_id"])
        assert circle is not None
        circle.invite_expires_at = datetime.now(timezone.utc) - timedelta(hours=1)
        db.commit()

    resp_expired = c.post(
        "/api/familia/circles/join",
        json={"invite_code": new_code, "display_name": "Tarde"},
    )
    assert resp_expired.status_code == 400

    # Rate limit (límite=10, ya hubo 2 hits arriba)
    for _ in range(8):
        r = c.post(
            "/api/familia/circles/join",
            json={"invite_code": "ZZZZZZ", "display_name": "Probe"},
        )
        assert r.status_code == 400
    resp_rl = c.post(
        "/api/familia/circles/join",
        json={"invite_code": "ZZZZZZ", "display_name": "Blocked"},
    )
    assert resp_rl.status_code == 429


def test_places_crud_limit_and_idor(harness: ApiHarness) -> None:
    c = harness.client
    admin_a = c.post(
        "/api/familia/circles",
        json={"circle_name": "Casa A", "display_name": "A1"},
    ).json()
    admin_b = c.post(
        "/api/familia/circles",
        json={"circle_name": "Casa B", "display_name": "B1"},
    ).json()

    # Crear, listar, actualizar
    r_create = c.post(
        "/api/familia/places",
        headers=_auth_header(admin_a["auth_token"]),
        json={"name": "Casa", "category": "HOME", "lat": -34.6037, "lng": -58.3816, "radius_m": 150},
    )
    assert r_create.status_code == 201
    place_id = r_create.json()["id"]

    r_list = c.get("/api/familia/places", headers=_auth_header(admin_a["auth_token"]))
    assert r_list.status_code == 200
    assert len(r_list.json()) == 1

    r_patch = c.patch(
        f"/api/familia/places/{place_id}",
        headers=_auth_header(admin_a["auth_token"]),
        json={"name": "Casa Central", "radius_m": 200},
    )
    assert r_patch.status_code == 200
    assert r_patch.json()["name"] == "Casa Central"
    assert r_patch.json()["radius_m"] == 200

    # IDOR desde círculo B -> 404
    assert (
        c.patch(
            f"/api/familia/places/{place_id}",
            headers=_auth_header(admin_b["auth_token"]),
            json={"name": "Hack"},
        ).status_code
        == 404
    )
    assert (
        c.delete(
            f"/api/familia/places/{place_id}",
            headers=_auth_header(admin_b["auth_token"]),
        ).status_code
        == 404
    )

    # Completar hasta 15 lugares y verificar rechazo en #16
    for i in range(2, 16):
        r = c.post(
            "/api/familia/places",
            headers=_auth_header(admin_a["auth_token"]),
            json={"name": f"Lugar {i}", "category": "OTHER", "lat": -34.6, "lng": -58.3},
        )
        assert r.status_code == 201

    r_16 = c.post(
        "/api/familia/places",
        headers=_auth_header(admin_a["auth_token"]),
        json={"name": "Lugar 16", "category": "OTHER", "lat": -34.6, "lng": -58.3},
    )
    assert r_16.status_code == 400

    # Eliminar uno funciona
    r_del = c.delete(
        f"/api/familia/places/{place_id}",
        headers=_auth_header(admin_a["auth_token"]),
    )
    assert r_del.status_code == 204


def test_trip_lifecycle_privacy_and_selective_recipients(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén", "fcm_token": "fcm-ruben"},
    ).json()
    m1 = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin["invite_code"], "display_name": "Mamá", "fcm_token": "fcm-mama"},
    ).json()
    m2 = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin["invite_code"], "display_name": "Tío", "fcm_token": "fcm-tio"},
    ).json()

    place = c.post(
        "/api/familia/places",
        headers=_auth_header(admin["auth_token"]),
        json={"name": "Trabajo", "category": "WORK", "lat": -34.601, "lng": -58.381, "radius_m": 150},
    ).json()

    # Inicia viaje seleccionando solo a Mamá
    r_start = c.post(
        "/api/familia/trips",
        headers=_auth_header(admin["auth_token"]),
        json={
            "dest_place_id": place["id"],
            "eta_minutes": 25,
            "recipient_member_ids": [m1["member_id"]],
        },
    )
    assert r_start.status_code == 201
    trip = r_start.json()
    assert trip["status"] == "ACTIVE"
    assert trip["recipient_ids"] == [m1["member_id"]]

    # Solo Mamá recibió TRIP_STARTED (Tío no)
    started_recipients = [d[0] for d in harness.fcm.deliveries if d[2].event_type == "TRIP_STARTED"]
    assert started_recipients == [m1["member_id"]]
    assert m2["member_id"] not in started_recipients

    # No permite segundo viaje activo -> 409
    r_dup = c.post(
        "/api/familia/trips",
        headers=_auth_header(admin["auth_token"]),
        json={"dest_place_id": place["id"], "eta_minutes": 15},
    )
    assert r_dup.status_code == 409

    # Heartbeat actualiza coordenadas temporales
    r_hb = c.post(
        f"/api/familia/trips/{trip['id']}/heartbeat",
        headers=_auth_header(admin["auth_token"]),
        json={"lat": -34.605, "lng": -58.384, "accuracy_m": 10.0, "battery_pct": 85},
    )
    assert r_hb.status_code == 200
    assert r_hb.json()["last_lat"] == -34.605
    assert r_hb.json()["last_battery_pct"] == 85

    # Llegada purga ubicación y notifica ARRIVED solo a Mamá
    r_arr = c.post(
        f"/api/familia/trips/{trip['id']}/arrive",
        headers=_auth_header(admin["auth_token"]),
        json={"battery_pct": 84},
    )
    assert r_arr.status_code == 200
    arr_data = r_arr.json()
    assert arr_data["status"] == "ARRIVED"
    assert arr_data["last_lat"] is None
    assert arr_data["last_lng"] is None
    assert arr_data["last_accuracy_m"] is None

    arrived_recipients = [d[0] for d in harness.fcm.deliveries if d[2].event_type == "ARRIVED"]
    assert arrived_recipients == [m1["member_id"]]

    # Heartbeat después de llegar -> 409
    r_hb_after = c.post(
        f"/api/familia/trips/{trip['id']}/heartbeat",
        headers=_auth_header(admin["auth_token"]),
        json={"lat": -34.605, "lng": -58.384},
    )
    assert r_hb_after.status_code == 409


def test_sos_trigger_ack_and_cancel(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén", "fcm_token": "fcm-ruben"},
    ).json()
    m1 = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin["invite_code"], "display_name": "Sofía", "fcm_token": "fcm-sofia"},
    ).json()

    trip = c.post(
        "/api/familia/trips",
        headers=_auth_header(admin["auth_token"]),
        json={"dest_lat": -34.6, "dest_lng": -58.38, "dest_label": "Casa", "eta_minutes": 15},
    ).json()

    r_sos = c.post(
        "/api/familia/sos/trigger",
        headers=_auth_header(admin["auth_token"]),
        json={"trip_id": trip["id"], "lat": -34.611, "lng": -58.399, "battery_pct": 18},
    )
    assert r_sos.status_code == 201
    sos_alert = r_sos.json()
    assert sos_alert["type"] == "SOS"
    assert sos_alert["battery_pct"] == 18

    sos_deliveries = [d for d in harness.fcm.deliveries if d[2].event_type == "SOS"]
    assert len(sos_deliveries) == 1
    assert sos_deliveries[0][0] == m1["member_id"]
    assert sos_deliveries[0][2].is_critical is True
    assert "google.com/maps/dir/?api=1&destination=" in (sos_deliveries[0][2].map_url or "")

    # Sofía confirma haber visto la alerta
    r_ack = c.post(
        "/api/familia/sos/ack",
        headers=_auth_header(m1["auth_token"]),
        json={"alert_id": sos_alert["id"]},
    )
    assert r_ack.status_code == 200
    assert r_ack.json()["type"] == "SOS_ACK"

    # Rubén cancela el SOS -> el viaje vuelve a ACTIVE y notifica SOS_CANCELLED
    r_cancel = c.post(
        "/api/familia/sos/cancel",
        headers=_auth_header(admin["auth_token"]),
        json={"trip_id": trip["id"]},
    )
    assert r_cancel.status_code == 200
    assert r_cancel.json()["type"] == "SOS_CANCELLED"

    r_active = c.get("/api/familia/trips/active", headers=_auth_header(admin["auth_token"]))
    assert r_active.status_code == 200
    assert r_active.json()["status"] == "ACTIVE"


def test_external_contact_webpush_flow(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén"},
    ).json()

    r_ext = c.post(
        "/api/familia/circles/contacts/external",
        headers=_auth_header(admin["auth_token"]),
        json={"display_name": "Abuela", "channel_type": "WEB_PUSH"},
    )
    assert r_ext.status_code == 201
    ext = r_ext.json()
    assert ext["web_push_url"].endswith(f"/familia/join/{ext['link_token']}")
    assert "https://wa.me/?text=" in ext["whatsapp_share_url"]

    # Página HTML y Service Worker
    r_page = c.get(f"/familia/join/{ext['link_token']}")
    assert r_page.status_code == 200
    assert "Activar avisos en este celular" in r_page.text
    assert "BTestPublicKey123" in r_page.text

    r_sw = c.get("/familia/sw.js")
    assert r_sw.status_code == 200
    assert "showNotification" in r_sw.text

    # Suscripción Web Push habilita el canal
    r_sub = c.post(
        f"/api/familia/webpush/subscribe/{ext['link_token']}",
        json={
            "endpoint": "https://fcm.googleapis.com/fcm/send/demo-sub",
            "keys": {"p256dh": "key-p256", "auth": "key-auth"},
        },
    )
    assert r_sub.status_code == 200
    assert r_sub.json()["status"] == "subscribed"

    # Al iniciar viaje, la Abuela recibe Web Push
    r_trip = c.post(
        "/api/familia/trips",
        headers=_auth_header(admin["auth_token"]),
        json={"dest_lat": -34.6, "dest_lng": -58.38, "dest_label": "Casa", "eta_minutes": 15},
    )
    assert r_trip.status_code == 201
    assert len(harness.web_push.deliveries) == 1
    assert harness.web_push.deliveries[0][0] == ext["member_id"]


def test_telegram_webhook_link_and_sos_ack(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén", "fcm_token": "fcm-ruben"},
    ).json()

    r_ext = c.post(
        "/api/familia/circles/contacts/external",
        headers=_auth_header(admin["auth_token"]),
        json={"display_name": "Hermano TG", "channel_type": "TELEGRAM"},
    )
    assert r_ext.status_code == 201
    ext = r_ext.json()
    assert ext["telegram_url"] == f"https://t.me/FamiliaSeguraTestBot?start={ext['link_token']}"

    # Webhook con secret inválido -> 403
    r_bad = c.post(
        "/api/familia/telegram/webhook",
        headers={"X-Telegram-Bot-Api-Secret-Token": "wrong"},
        json={"message": {"text": f"/start {ext['link_token']}", "chat": {"id": 998877}}},
    )
    assert r_bad.status_code == 403

    # /start <token> con secret válido vincula chat_id
    r_link = c.post(
        "/api/familia/telegram/webhook",
        headers={"X-Telegram-Bot-Api-Secret-Token": "tg-secret-123"},
        json={"message": {"text": f"/start {ext['link_token']}", "chat": {"id": 998877}}},
    )
    assert r_link.status_code == 200
    assert r_link.json()["linked"] is True

    # Dispara SOS -> Hermano TG recibe alerta con alert_id
    r_sos = c.post(
        "/api/familia/sos/trigger",
        headers=_auth_header(admin["auth_token"]),
        json={"lat": -34.602, "lng": -58.382, "battery_pct": 25},
    )
    assert r_sos.status_code == 201
    alert_id = r_sos.json()["id"]
    assert len(harness.telegram.deliveries) == 1
    assert harness.telegram.deliveries[0][2].alert_id == alert_id

    # Botón inline "Ya vi la alerta" -> callback_query sos_ack:<alert_id>
    r_cb = c.post(
        "/api/familia/telegram/webhook",
        headers={"X-Telegram-Bot-Api-Secret-Token": "tg-secret-123"},
        json={
            "callback_query": {
                "id": "cb-1",
                "from": {"id": 998877},
                "message": {"chat": {"id": 998877}},
                "data": f"sos_ack:{alert_id}",
            }
        },
    )
    assert r_cb.status_code == 200
    assert r_cb.json()["acked"] is True
    ack_fcm = [d for d in harness.fcm.deliveries if d[2].event_type == "SOS_ACK"]
    assert len(ack_fcm) == 1
    assert "Hermano TG" in ack_fcm[0][2].body


def test_delete_circle_member_permissions_and_cleanup(harness: ApiHarness) -> None:
    c = harness.client
    admin_a = c.post(
        "/api/familia/circles",
        json={"circle_name": "Casa A", "display_name": "AdminA"},
    ).json()
    member_a = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin_a["invite_code"], "display_name": "MiembroA"},
    ).json()
    ext_a = c.post(
        "/api/familia/circles/contacts/external",
        headers=_auth_header(admin_a["auth_token"]),
        json={"display_name": "AbuelaWeb", "channel_type": "WEB_PUSH"},
    ).json()

    admin_b = c.post(
        "/api/familia/circles",
        json={"circle_name": "Casa B", "display_name": "AdminB"},
    ).json()

    # Miembro común no puede borrar -> 403
    assert (
        c.delete(
            f"/api/familia/circles/members/{ext_a['member_id']}",
            headers=_auth_header(member_a["auth_token"]),
        ).status_code
        == 403
    )

    # Admin no puede borrarse a sí mismo -> 400
    assert (
        c.delete(
            f"/api/familia/circles/members/{admin_a['member_id']}",
            headers=_auth_header(admin_a["auth_token"]),
        ).status_code
        == 400
    )

    # IDOR desde otro círculo -> 404
    assert (
        c.delete(
            f"/api/familia/circles/members/{member_a['member_id']}",
            headers=_auth_header(admin_b["auth_token"]),
        ).status_code
        == 404
    )

    # Miembro inicia un viaje y lo marca como llegado (genera Trip/TripRecipient/AlertEvent)
    r_trip = c.post(
        "/api/familia/trips",
        headers=_auth_header(member_a["auth_token"]),
        json={
            "dest_lat": -34.6,
            "dest_lng": -58.38,
            "dest_label": "Casa",
            "eta_minutes": 15,
            "recipient_member_ids": [ext_a["member_id"]],
        },
    )
    assert r_trip.status_code == 201

    # Admin elimina al contacto externo y al miembro -> 204
    assert (
        c.delete(
            f"/api/familia/circles/members/{ext_a['member_id']}",
            headers=_auth_header(admin_a["auth_token"]),
        ).status_code
        == 204
    )
    assert (
        c.delete(
            f"/api/familia/circles/members/{member_a['member_id']}",
            headers=_auth_header(admin_a["auth_token"]),
        ).status_code
        == 204
    )

    circle_me = c.get("/api/familia/circles/me", headers=_auth_header(admin_a["auth_token"])).json()
    assert [m["id"] for m in circle_me["members"]] == [admin_a["member_id"]]


def test_list_circle_alerts_isolation(harness: ApiHarness) -> None:
    c = harness.client
    admin_a = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia A", "display_name": "Rubén"},
    ).json()
    admin_b = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia B", "display_name": "Otro"},
    ).json()

    r_trip = c.post(
        "/api/familia/trips",
        headers=_auth_header(admin_a["auth_token"]),
        json={"dest_lat": -34.6, "dest_lng": -58.38, "dest_label": "Casa", "eta_minutes": 20},
    )
    assert r_trip.status_code == 201

    r_sos = c.post(
        "/api/familia/sos/trigger",
        headers=_auth_header(admin_a["auth_token"]),
        json={"lat": -34.601, "lng": -58.381, "battery_pct": 40},
    )
    assert r_sos.status_code == 201

    alerts_a = c.get("/api/familia/alerts", headers=_auth_header(admin_a["auth_token"])).json()
    assert len(alerts_a) == 2
    assert alerts_a[0]["type"] == "SOS"
    assert alerts_a[0]["is_critical"] is True
    assert alerts_a[0]["map_url"] is not None
    assert alerts_a[1]["type"] == "TRIP_STARTED"

    alerts_b = c.get("/api/familia/alerts", headers=_auth_header(admin_b["auth_token"])).json()
    assert alerts_b == []


def test_render_invite_join_page(harness: ApiHarness) -> None:
    r = harness.client.get("/familia/unirse/a7k9m2")
    assert r.status_code == 200
    assert "A7K9M2" in r.text
    assert "familiasegura://join/A7K9M2" in r.text
    assert "Copiar código" in r.text


def test_webpush_icon_badge_and_sw(harness: ApiHarness) -> None:
    c = harness.client
    r_sw = c.get("/familia/sw.js")
    assert r_sw.status_code == 200
    assert "/familia/icon-192.png" in r_sw.text
    assert "/familia/badge-72.png" in r_sw.text

    r_icon = c.get("/familia/icon-192.png")
    assert r_icon.status_code == 200
    assert r_icon.headers["content-type"].startswith("image/png")

    r_badge = c.get("/familia/badge-72.png")
    assert r_badge.status_code == 200
    assert r_badge.headers["content-type"].startswith("image/png")


def test_fcm_channels_are_deduplicated_on_upsert_and_dispatch(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén", "fcm_token": "tok-admin"},
    ).json()
    member = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin["invite_code"], "display_name": "Otro", "fcm_token": "tok-shared"},
    ).json()

    # Inyectar un canal FCM duplicado legado para verificar deduplicación al actualizar y al despachar
    with harness.session_factory() as db:
        db.add(
            MemberChannel(
                member_id=member["member_id"],
                channel_type="FCM",
                destination="tok-shared",
                enabled=True,
            )
        )
        db.commit()

    r_sos = c.post(
        "/api/familia/sos/trigger",
        headers=_auth_header(admin["auth_token"]),
        json={"lat": -34.6, "lng": -58.38},
    )
    assert r_sos.status_code == 201
    assert len([d for d in harness.fcm.deliveries if d[1] == "tok-shared"]) == 1

    # Al actualizar token, se limpia la fila duplicada en DB
    r_patch = c.patch(
        "/api/familia/members/me/device",
        headers=_auth_header(member["auth_token"]),
        json={"fcm_token": "tok-nuevo"},
    )
    assert r_patch.status_code == 200
    fcm_channels = [ch for ch in r_patch.json()["channels"] if ch["channel_type"] == "FCM"]
    assert len(fcm_channels) == 1


def test_open_destination_trip_lifecycle_uses_gps_and_not_zero_coords(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia Libre", "display_name": "Rubén", "fcm_token": "fcm-ruben"},
    ).json()
    m1 = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin["invite_code"], "display_name": "Ana", "fcm_token": "fcm-ana"},
    ).json()

    r_start = c.post(
        "/api/familia/trips",
        headers=_auth_header(admin["auth_token"]),
        json={"is_open_destination": True, "eta_minutes": 45},
    )
    assert r_start.status_code == 201
    trip = r_start.json()
    assert trip["is_open_destination"] is True
    assert trip["dest_label"] == "Destino libre"
    assert trip["dest_radius_m"] == 0

    started = [d for d in harness.fcm.deliveries if d[2].event_type == "TRIP_STARTED"]
    assert len(started) == 1
    assert started[0][0] == m1["member_id"]
    assert "sin destino fijo" in started[0][2].body

    r_hb = c.post(
        f"/api/familia/trips/{trip['id']}/heartbeat",
        headers=_auth_header(admin["auth_token"]),
        json={"lat": -31.4201, "lng": -64.1888, "accuracy_m": 12.0, "battery_pct": 77},
    )
    assert r_hb.status_code == 200

    # Llegada sin coords explícitas debe usar el último GPS del heartbeat y no (0.0, 0.0)
    r_arr = c.post(
        f"/api/familia/trips/{trip['id']}/arrive",
        headers=_auth_header(admin["auth_token"]),
        json={},
    )
    assert r_arr.status_code == 200
    arr_data = r_arr.json()
    assert arr_data["status"] == "ARRIVED"
    assert arr_data["last_lat"] is None
    assert arr_data["last_lng"] is None

    arrived = [d for d in harness.fcm.deliveries if d[2].event_type == "ARRIVED"]
    assert len(arrived) == 1
    assert arrived[0][2].lat == pytest.approx(-31.4201)
    assert arrived[0][2].lng == pytest.approx(-64.1888)
    assert "avisó que llegó bien" in arrived[0][2].body


def test_expired_invite_code_auto_regenerates_on_get_circle(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén"},
    ).json()
    old_code = admin["invite_code"]

    with harness.session_factory() as db:
        circle = db.get(Circle, admin["circle_id"])
        assert circle is not None
        circle.invite_expires_at = datetime.now(timezone.utc) - timedelta(hours=1)
        db.commit()

    resp_me = c.get("/api/familia/circles/me", headers=_auth_header(admin["auth_token"]))
    assert resp_me.status_code == 200
    data = resp_me.json()
    assert data["invite_code"] != old_code
    expires_at = datetime.fromisoformat(data["invite_expires_at"].replace("Z", "+00:00"))
    assert expires_at > datetime.now(timezone.utc) + timedelta(hours=23)

    resp_join = c.post(
        "/api/familia/circles/join",
        json={"invite_code": data["invite_code"], "display_name": "Laura"},
    )
    assert resp_join.status_code == 201


def test_update_circle_member_name_permissions(harness: ApiHarness) -> None:
    c = harness.client
    admin = c.post(
        "/api/familia/circles",
        json={"circle_name": "Familia", "display_name": "Rubén"},
    ).json()
    member = c.post(
        "/api/familia/circles/join",
        json={"invite_code": admin["invite_code"], "display_name": "Ana"},
    ).json()
    ext = c.post(
        "/api/familia/circles/contacts/external",
        headers=_auth_header(admin["auth_token"]),
        json={"display_name": "Abu", "channel_type": "WEB_PUSH"},
    ).json()

    # Miembro puede editar su propio nombre
    r_self = c.patch(
        f"/api/familia/circles/members/{member['member_id']}",
        headers=_auth_header(member["auth_token"]),
        json={"display_name": "Ana María"},
    )
    assert r_self.status_code == 200
    assert r_self.json()["display_name"] == "Ana María"

    # Miembro NO puede editar el nombre del admin
    r_forbidden = c.patch(
        f"/api/familia/circles/members/{admin['member_id']}",
        headers=_auth_header(member["auth_token"]),
        json={"display_name": "Hack"},
    )
    assert r_forbidden.status_code == 403

    # Admin puede editar su propio nombre y el de un contacto externo
    r_admin_self = c.patch(
        f"/api/familia/circles/members/{admin['member_id']}",
        headers=_auth_header(admin["auth_token"]),
        json={"display_name": "Rubén Gómez"},
    )
    assert r_admin_self.status_code == 200
    assert r_admin_self.json()["display_name"] == "Rubén Gómez"

    r_admin_ext = c.patch(
        f"/api/familia/circles/members/{ext['member_id']}",
        headers=_auth_header(admin["auth_token"]),
        json={"display_name": "Abuela Rosa"},
    )
    assert r_admin_ext.status_code == 200
    assert r_admin_ext.json()["display_name"] == "Abuela Rosa"

    names = {
        m["id"]: m["display_name"]
        for m in c.get("/api/familia/circles/me", headers=_auth_header(admin["auth_token"])).json()["members"]
    }
    assert names[admin["member_id"]] == "Rubén Gómez"
    assert names[member["member_id"]] == "Ana María"
    assert names[ext["member_id"]] == "Abuela Rosa"

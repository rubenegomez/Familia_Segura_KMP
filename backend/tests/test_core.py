import asyncio
from datetime import datetime, timedelta, timezone
from pathlib import Path

from fastapi.testclient import TestClient
from sqlalchemy import inspect, select, text
from sqlalchemy.orm import sessionmaker

from app.config import Settings
from app.db import Base, _build_engine
from app.main import app
from app.models import AlertEvent, Circle, Member, MemberChannel, Trip, TripRecipient
from app.services.auth import generate_auth_token, generate_invite_code, hash_token
from app.services.notifier import AlertPayload, NotificationChannel, NotificationDispatcher
from app.workers.eta_watcher import check_overdue_trips


class FakeChannel(NotificationChannel):
    def __init__(self, channel_type: str) -> None:
        self.channel_type = channel_type
        self.sent: list[tuple[str, AlertPayload]] = []

    async def send(self, channel: MemberChannel, payload: AlertPayload) -> bool:
        self.sent.append((channel.id, payload))
        return True


def test_sqlite_schema_wal_and_foreign_keys(tmp_path: Path) -> None:
    db_file = tmp_path / "test_schema.db"
    eng = _build_engine(f"sqlite:///{db_file}")
    Base.metadata.create_all(bind=eng)

    inspector = inspect(eng)
    tables = set(inspector.get_table_names())
    assert {
        "circles",
        "members",
        "member_channels",
        "places",
        "trips",
        "trip_recipients",
        "alert_events",
    }.issubset(tables)

    with eng.connect() as conn:
        journal_mode = conn.execute(text("PRAGMA journal_mode;")).scalar_one()
        fk_enabled = conn.execute(text("PRAGMA foreign_keys;")).scalar_one()
    assert str(journal_mode).lower() == "wal"
    assert fk_enabled == 1
    eng.dispose()


def test_invite_code_and_token_hash() -> None:
    for _ in range(50):
        code = generate_invite_code()
        assert len(code) == 6
        assert all(ch not in {"0", "O", "1", "I"} for ch in code)

    raw_token = generate_auth_token()
    hashed = hash_token(raw_token)
    assert len(raw_token) >= 32
    assert len(hashed) == 64
    assert hashed == hash_token(raw_token)


def test_eta_watcher_notifies_and_does_not_duplicate(tmp_path: Path) -> None:
    db_file = tmp_path / "test_eta.db"
    eng = _build_engine(f"sqlite:///{db_file}")
    Base.metadata.create_all(bind=eng)
    Session = sessionmaker(bind=eng, autoflush=False, autocommit=False, expire_on_commit=False)

    now = datetime(2026, 12, 12, 15, 0, tzinfo=timezone.utc)
    web_push = FakeChannel("WEB_PUSH")
    telegram = FakeChannel("TELEGRAM")
    dispatcher = NotificationDispatcher([web_push, telegram])

    with Session() as db:
        circle = Circle(
            name="Familia Gómez",
            invite_code="A2B3C4",
            invite_expires_at=now + timedelta(hours=24),
        )
        db.add(circle)
        db.flush()

        traveler = Member(
            circle_id=circle.id,
            display_name="Rubén",
            role="ADMIN",
            auth_token_hash=hash_token("token-1"),
            platform="ANDROID",
        )
        contact_web = Member(
            circle_id=circle.id,
            display_name="Mamá",
            role="MEMBER",
            platform="WEB_ONLY",
        )
        contact_tg = Member(
            circle_id=circle.id,
            display_name="Hermano",
            role="MEMBER",
            platform="TELEGRAM_ONLY",
        )
        db.add_all([traveler, contact_web, contact_tg])
        db.flush()

        ch_web = MemberChannel(
            member_id=contact_web.id,
            channel_type="WEB_PUSH",
            destination="https://push.example/sub1",
            metadata_json='{"p256dh":"k1","auth":"a1"}',
            enabled=True,
        )
        ch_tg = MemberChannel(
            member_id=contact_tg.id,
            channel_type="TELEGRAM",
            destination="123456789",
            enabled=True,
        )
        db.add_all([ch_web, ch_tg])

        trip = Trip(
            circle_id=circle.id,
            member_id=traveler.id,
            dest_lat=-34.6037,
            dest_lng=-58.3816,
            dest_radius_m=150,
            dest_label="Casa",
            status="ACTIVE",
            eta_minutes=25,
            started_at=now - timedelta(minutes=30),
            eta_at=now - timedelta(minutes=5),
            last_lat=-34.6100,
            last_lng=-58.3900,
            last_battery_pct=42,
        )
        db.add(trip)
        db.flush()

        db.add_all(
            [
                TripRecipient(trip_id=trip.id, member_id=contact_web.id),
                TripRecipient(trip_id=trip.id, member_id=contact_tg.id),
            ]
        )
        db.commit()

        count_first = asyncio.run(check_overdue_trips(db, dispatcher, now=now))
        count_second = asyncio.run(check_overdue_trips(db, dispatcher, now=now))

        assert count_first == 1
        assert count_second == 0

        refreshed_trip = db.get(Trip, trip.id)
        assert refreshed_trip is not None
        assert refreshed_trip.status == "OVERDUE"
        assert refreshed_trip.overdue_notified_at is not None

        alerts = list(db.scalars(select(AlertEvent).where(AlertEvent.trip_id == trip.id)))
        assert len(alerts) == 1
        assert alerts[0].type == "ETA_OVERDUE"
        assert alerts[0].battery_pct == 42

        assert len(web_push.sent) == 1
        assert len(telegram.sent) == 1
        assert web_push.sent[0][1].lat == -34.6100

    eng.dispose()


def test_purge_location() -> None:
    trip = Trip(
        circle_id="c1",
        member_id="m1",
        dest_lat=-34.6,
        dest_lng=-58.3,
        dest_radius_m=150,
        dest_label="Trabajo",
        status="ARRIVED",
        eta_minutes=15,
        eta_at=datetime.now(timezone.utc),
        last_lat=-34.61,
        last_lng=-58.38,
        last_accuracy_m=12.5,
    )
    trip.purge_location()
    assert trip.last_lat is None
    assert trip.last_lng is None
    assert trip.last_accuracy_m is None


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        resp = client.get("/api/familia/health")
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "ok"
    assert body["service"] == "familia-segura-api"
    assert set(["FCM", "WEB_PUSH", "TELEGRAM", "WHATSAPP_CLOUD", "SMS"]).issubset(
        set(body["channels"])
    )
    for channel in ("official", "beta"):
        changelog = body["releases"][channel]["changelog"]
        assert isinstance(changelog, list)
        assert len(changelog) > 0
        assert all(isinstance(item, str) and item.strip() for item in changelog)


def test_parse_changelog_formats() -> None:
    assert Settings.parse_changelog("") == []
    assert Settings.parse_changelog("   ") == []
    assert Settings.parse_changelog("Cambio 1 | Cambio 2 | | Cambio 3") == [
        "Cambio 1",
        "Cambio 2",
        "Cambio 3",
    ]
    assert Settings.parse_changelog("Línea 1\n\nLínea 2\n  Línea 3  ") == [
        "Línea 1",
        "Línea 2",
        "Línea 3",
    ]
    assert Settings.parse_changelog('["Item A", " ", "Item B"]') == ["Item A", "Item B"]


def test_webpush_channel_sends_nonzero_ttl_and_high_urgency(monkeypatch) -> None:
    import pywebpush
    from app.services.notifier import WebPushChannel

    captured: dict = {}

    def fake_webpush(**kwargs):
        captured.update(kwargs)
        return object()

    monkeypatch.setattr(pywebpush, "webpush", fake_webpush)
    settings = Settings(
        vapid_private_key="fake-private-key",
        vapid_subject="mailto:admin@familiasegura.app",
    )
    channel = MemberChannel(
        id="ch-wp-1",
        member_id="m-1",
        channel_type="WEB_PUSH",
        destination="https://fcm.googleapis.com/fcm/send/abc",
        metadata_json='{"p256dh":"k1","auth":"a1"}',
        enabled=True,
    )
    payload = AlertPayload(
        event_type="TRIP_STARTED",
        title="Rubén inició un viaje",
        body="Salió hacia la plaza.",
        trip_id="t-1",
        sender_name="Rubén",
        alert_id="a-1",
        is_critical=False,
    )
    ok = asyncio.run(WebPushChannel(settings).send(channel, payload))
    assert ok is True
    assert captured["ttl"] >= 3600
    assert captured["headers"] == {"Urgency": "high"}
    assert captured["timeout"] == 10

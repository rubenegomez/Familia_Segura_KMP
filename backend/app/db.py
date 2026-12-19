from pathlib import Path
from typing import Generator

from sqlalchemy import create_engine, event, text
from sqlalchemy.engine import Engine
from sqlalchemy.orm import DeclarativeBase, Session, sessionmaker

from app.config import get_settings


class Base(DeclarativeBase):
    pass


def _build_engine(database_url: str) -> Engine:
    connect_args = {}
    if database_url.startswith("sqlite"):
        connect_args["check_same_thread"] = False
        if database_url.startswith("sqlite:///") and not database_url.endswith(":memory:"):
            raw_path = database_url.removeprefix("sqlite:///")
            if raw_path.startswith("./") or not raw_path.startswith("/"):
                Path(raw_path).parent.mkdir(parents=True, exist_ok=True)
            else:
                Path(raw_path).parent.mkdir(parents=True, exist_ok=True)

    eng = create_engine(database_url, connect_args=connect_args, future=True)

    if database_url.startswith("sqlite"):
        @event.listens_for(eng, "connect")
        def _set_sqlite_pragmas(dbapi_connection, _connection_record) -> None:
            cursor = dbapi_connection.cursor()
            cursor.execute("PRAGMA journal_mode=WAL;")
            cursor.execute("PRAGMA synchronous=NORMAL;")
            cursor.execute("PRAGMA foreign_keys=ON;")
            cursor.execute("PRAGMA busy_timeout=5000;")
            cursor.close()

    return eng


engine = _build_engine(get_settings().database_url)
SessionLocal = sessionmaker(bind=engine, autoflush=False, autocommit=False, expire_on_commit=False)


def init_db(target_engine: Engine | None = None) -> None:
    """Crea las tablas registradas en Base y aplica migraciones SQLite mínimas."""
    from app import models  # noqa: F401

    eng = target_engine or engine
    Base.metadata.create_all(bind=eng)
    if str(eng.url).startswith("sqlite"):
        with eng.begin() as conn:
            cols = {
                row[1]
                for row in conn.execute(text("PRAGMA table_info(trips);")).fetchall()
            }
            if cols and "is_open_destination" not in cols:
                conn.execute(
                    text(
                        "ALTER TABLE trips ADD COLUMN is_open_destination BOOLEAN NOT NULL DEFAULT 0;"
                    )
                )


def get_db() -> Generator[Session, None, None]:
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()

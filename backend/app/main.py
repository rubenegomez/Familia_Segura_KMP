import asyncio
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.config import get_settings
from app.db import SessionLocal, init_db
from app.routers import health
from app.services.notifier import build_default_dispatcher
from app.workers.eta_watcher import run_eta_watcher_loop


@asynccontextmanager
async def lifespan(_app: FastAPI):
    settings = get_settings()
    init_db()
    dispatcher = build_default_dispatcher(settings)
    watcher_task = asyncio.create_task(
        run_eta_watcher_loop(
            session_factory=SessionLocal,
            dispatcher=dispatcher,
            interval_sec=settings.eta_watcher_interval_sec,
        )
    )
    try:
        yield
    finally:
        watcher_task.cancel()
        try:
            await watcher_task
        except asyncio.CancelledError:
            pass


app = FastAPI(
    title="Familia Segura API",
    version="0.1.0",
    lifespan=lifespan,
)
app.include_router(health.router)

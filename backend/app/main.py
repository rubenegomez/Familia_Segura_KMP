import asyncio
from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.config import get_settings
from app.db import SessionLocal, init_db
from app.routers import alerts, circles, health, places, sos, telegram, trips, webpush
from app.services.notifier import build_default_dispatcher
from app.workers.eta_watcher import run_eta_watcher_loop


@asynccontextmanager
async def lifespan(target_app: FastAPI):
    settings = get_settings()
    init_db()
    dispatcher = getattr(target_app.state, "dispatcher", None) or build_default_dispatcher(settings)
    target_app.state.dispatcher = dispatcher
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
    version="0.2.0",
    lifespan=lifespan,
)
app.state.dispatcher = build_default_dispatcher()
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)
app.include_router(health.router)
app.include_router(circles.router)
app.include_router(alerts.router)
app.include_router(places.router)
app.include_router(trips.router)
app.include_router(sos.router)
app.include_router(webpush.router)
app.include_router(telegram.router)

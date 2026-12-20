import html
import json
from pathlib import Path

from fastapi import APIRouter, Depends, HTTPException, Response, status
from fastapi.responses import FileResponse, HTMLResponse
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.db import get_db
from app.models import Member, MemberChannel
from app.schemas import WebPushSubscribeRequest

router = APIRouter(tags=["webpush"])
STATIC_DIR = Path(__file__).resolve().parent.parent / "static"

SERVICE_WORKER_JS = """
// sw-v3
self.addEventListener('install', function() {
  self.skipWaiting();
});

self.addEventListener('activate', function(event) {
  event.waitUntil(self.clients.claim());
});

self.addEventListener('push', function(event) {
  let data = { title: 'Familia Segura', body: 'Nueva alerta familiar', is_critical: false };
  if (event.data) {
    try {
      data = Object.assign(data, event.data.json());
    } catch (e) {
      data.body = event.data.text();
    }
  }
  const options = {
    body: data.body,
    icon: '/familia/icon-192.png',
    badge: '/familia/badge-72.png',
    tag: data.alert_id || (data.is_critical ? 'familia-sos' : 'familia-viaje'),
    renotify: true,
    vibrate: data.is_critical ? [500, 150, 500, 150, 500, 150, 500] : [180, 100, 180],
    requireInteraction: Boolean(data.is_critical),
    data: { map_url: data.map_url || null }
  };
  event.waitUntil(self.registration.showNotification(data.title, options));
});

self.addEventListener('notificationclick', function(event) {
  event.notification.close();
  const targetUrl = event.notification.data && event.notification.data.map_url;
  if (targetUrl) {
    event.waitUntil(clients.openWindow(targetUrl));
  }
});
""".strip()


@router.get("/familia/sw.js")
def get_service_worker() -> Response:
    return Response(
        content=SERVICE_WORKER_JS,
        media_type="application/javascript",
        headers={"Cache-Control": "no-cache, no-store, must-revalidate"},
    )


@router.get("/familia/icon-192.png")
def get_webpush_icon() -> FileResponse:
    return FileResponse(STATIC_DIR / "icon-192.png", media_type="image/png")


@router.get("/familia/badge-72.png")
def get_webpush_badge() -> FileResponse:
    return FileResponse(STATIC_DIR / "badge-72.png", media_type="image/png")


@router.get("/familia/join/{link_token}", response_class=HTMLResponse)
def webpush_join_page(
    link_token: str,
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> HTMLResponse:
    channel = db.scalar(
        select(MemberChannel).where(
            MemberChannel.channel_type == "WEB_PUSH",
            MemberChannel.link_token == link_token,
        )
    )
    if channel is None:
        return HTMLResponse(
            content=(
                "<!doctype html><html lang='es'><meta charset='utf-8'>"
                "<body style='font-family:sans-serif;padding:24px;text-align:center'>"
                "<h2>Enlace no válido</h2><p>Pedile a tu familiar un nuevo link de invitación.</p>"
                "</body></html>"
            ),
            status_code=status.HTTP_404_NOT_FOUND,
        )

    member = db.get(Member, channel.member_id)
    display_name = html.escape(member.display_name if member else "Familiar")
    vapid_public = json.dumps(settings.vapid_public_key)
    token_json = json.dumps(link_token)

    page = f"""<!doctype html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Familia Segura — Activar Avisos</title>
  <style>
    body {{ font-family: system-ui, -apple-system, sans-serif; background: #F6F8F7; color: #13201C; margin: 0; padding: 24px; }}
    .card {{ max-width: 440px; margin: 24px auto; background: #fff; border-radius: 16px; padding: 24px; box-shadow: 0 4px 16px rgba(0,0,0,.08); }}
    h1 {{ font-size: 1.5rem; margin-top: 0; color: #0F6E56; }}
    button {{ width: 100%; padding: 18px; font-size: 1.1rem; font-weight: 700; border: 0; border-radius: 14px; background: #0F6E56; color: #fff; cursor: pointer; }}
    .note {{ font-size: .92rem; color: #455a64; margin-top: 16px; line-height: 1.45; }}
    #status {{ margin-top: 16px; font-weight: 600; }}
  </style>
</head>
<body>
  <div class="card">
    <h1>Hola, {display_name}</h1>
    <p>Tocá el botón para recibir avisos automáticos de llegada, demoras y alertas SOS sin instalar ninguna app.</p>
    <button id="btnActivate">Activar avisos en este celular</button>
    <p id="status"></p>
    <p class="note"><strong>¿Usás Android (Chrome)?</strong> Abrí este link en Chrome (no dentro del navegador de WhatsApp) y verificá que las notificaciones del navegador estén permitidas y sin ahorro agresivo de batería.</p>
    <p class="note"><strong>¿Usás iPhone (Safari)?</strong> Primero tocá <em>Compartir &rarr; Agregar a inicio</em> y abrí la página desde tu pantalla de inicio antes de activar.</p>
  </div>
  <script>
    const VAPID_PUBLIC_KEY = {vapid_public};
    const LINK_TOKEN = {token_json};
    function urlBase64ToUint8Array(base64String) {{
      const padding = '='.repeat((4 - base64String.length % 4) % 4);
      const base64 = (base64String + padding).replace(/-/g, '+').replace(/_/g, '/');
      const rawData = atob(base64);
      return Uint8Array.from([...rawData].map(c => c.charCodeAt(0)));
    }}
    document.getElementById('btnActivate').addEventListener('click', async () => {{
      const statusEl = document.getElementById('status');
      try {{
        if (!('serviceWorker' in navigator) || !('PushManager' in window)) {{
          statusEl.textContent = 'Este navegador no soporta Web Push.';
          return;
        }}
        const perm = await Notification.requestPermission();
        if (perm !== 'granted') {{
          statusEl.textContent = 'Permiso denegado. Habilitá notificaciones en tu navegador.';
          return;
        }}
        const reg = await navigator.serviceWorker.register('/familia/sw.js', {{ scope: '/familia/' }});
        await navigator.serviceWorker.ready;
        const subOpts = {{ userVisibleOnly: true }};
        if (VAPID_PUBLIC_KEY) {{
          subOpts.applicationServerKey = urlBase64ToUint8Array(VAPID_PUBLIC_KEY);
        }}
        const sub = await reg.pushManager.subscribe(subOpts);
        const body = sub.toJSON();
        const resp = await fetch('/api/familia/webpush/subscribe/' + encodeURIComponent(LINK_TOKEN), {{
          method: 'POST',
          headers: {{ 'Content-Type': 'application/json' }},
          body: JSON.stringify({{ endpoint: body.endpoint, keys: body.keys }})
        }});
        if (!resp.ok) throw new Error('Error del servidor');
        try {{
          await reg.showNotification('Familia Segura', {{
            body: '¡Listo! Ya vas a recibir avisos de tu círculo.',
            icon: '/familia/icon-192.png',
            badge: '/familia/badge-72.png'
          }});
        }} catch (_) {{}}
        statusEl.textContent = '¡Listo! Ya estás vinculado para recibir avisos familiares.';
      }} catch (err) {{
        statusEl.textContent = 'No se pudo activar: ' + err.message;
      }}
    }});
  </script>
</body>
</html>"""
    return HTMLResponse(content=page, status_code=status.HTTP_200_OK)


@router.post("/api/familia/webpush/subscribe/{link_token}")
def subscribe_webpush(
    link_token: str,
    payload: WebPushSubscribeRequest,
    db: Session = Depends(get_db),
) -> dict:
    channel = db.scalar(
        select(MemberChannel).where(
            MemberChannel.channel_type == "WEB_PUSH",
            MemberChannel.link_token == link_token,
        )
    )
    if channel is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Enlace no encontrado")

    channel.destination = payload.endpoint
    channel.metadata_json = json.dumps(payload.keys.model_dump())
    channel.enabled = True
    db.commit()
    return {"status": "subscribed", "member_id": channel.member_id}


@router.get("/familia/unirse/{code}", response_class=HTMLResponse)
def render_invite_join_page(code: str) -> HTMLResponse:
    clean_code = "".join(ch for ch in code.upper() if ch.isalnum())[:6]
    safe_code = html.escape(clean_code or "------")
    deep_link = f"familiasegura://join/{safe_code}"
    page = f"""<!doctype html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <meta name="robots" content="noindex, nofollow" />
  <title>Unirme al círculo · Familia Segura</title>
  <style>
    body {{ font-family: system-ui, sans-serif; margin: 0; padding: 24px; background: #0f6e56; color: #ffffff; }}
    .card {{ max-width: 440px; margin: 24px auto; background: #ffffff; color: #13201c; border-radius: 16px; padding: 24px; box-shadow: 0 8px 24px rgba(0,0,0,0.2); text-align: center; }}
    .code {{ font-size: 32px; font-weight: 800; letter-spacing: 6px; padding: 14px; background: #eaf0ed; border-radius: 12px; margin: 16px 0; user-select: all; }}
    .btn {{ display: block; width: 100%; box-sizing: border-box; border: 0; border-radius: 12px; padding: 14px 18px; font-size: 16px; font-weight: 600; cursor: pointer; text-decoration: none; margin-top: 10px; }}
    .primary {{ background: #0f6e56; color: #ffffff; }}
    .secondary {{ background: #d4f2e7; color: #063b2d; }}
    .status {{ margin-top: 10px; font-size: 14px; color: #0b5340; min-height: 20px; }}
  </style>
</head>
<body>
  <div class="card">
    <h2>Familia Segura</h2>
    <p>Tocá para abrir la app o copiar el código de invitación del círculo:</p>
    <div id="codeBox" class="code">{safe_code}</div>
    <a class="btn primary" href="{deep_link}">Abrir Familia Segura</a>
    <button id="copyBtn" class="btn secondary" type="button">Copiar código</button>
    <p id="status" class="status"></p>
  </div>
  <script>
    const code = {json.dumps(clean_code)};
    document.getElementById('copyBtn').addEventListener('click', async () => {{
      try {{
        await navigator.clipboard.writeText(code);
        document.getElementById('status').textContent = 'Código ' + code + ' copiado.';
      }} catch (e) {{
        document.getElementById('status').textContent = 'Mantené presionado el código arriba para copiarlo.';
      }}
    }});
  </script>
</body>
</html>"""
    return HTMLResponse(content=page, status_code=status.HTTP_200_OK)

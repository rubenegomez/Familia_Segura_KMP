import html
import json

from fastapi import APIRouter, Depends, HTTPException, Response, status
from fastapi.responses import HTMLResponse
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.config import Settings, get_settings
from app.db import get_db
from app.models import Member, MemberChannel
from app.schemas import WebPushSubscribeRequest

router = APIRouter(tags=["webpush"])

SERVICE_WORKER_JS = """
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
    vibrate: data.is_critical ? [300, 100, 300, 100, 500] : [150, 75, 150],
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
    return Response(content=SERVICE_WORKER_JS, media_type="application/javascript")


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
    body {{ font-family: system-ui, -apple-system, sans-serif; background: #f4f7f4; color: #1b2a1b; margin: 0; padding: 24px; }}
    .card {{ max-width: 440px; margin: 24px auto; background: #fff; border-radius: 16px; padding: 24px; box-shadow: 0 4px 16px rgba(0,0,0,.08); }}
    h1 {{ font-size: 1.5rem; margin-top: 0; color: #1b5e20; }}
    button {{ width: 100%; padding: 18px; font-size: 1.1rem; font-weight: 700; border: 0; border-radius: 12px; background: #1b5e20; color: #fff; cursor: pointer; }}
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

# Familia Segura

Aplicación nativa de seguridad familiar (**Kotlin Multiplatform + Compose Multiplatform**) con foco en privacidad ("sin rastreo continuo 24/7: solo avisos al iniciar trayecto, al llegar o en SOS"), geofencing nativo, mapas OpenStreetMap/OpenFreeMap y alertas multi-canal para familiares con o sin app instalada.

## Arquitectura de Módulos

- `mobile/`: Proyecto KMP (`:composeApp`) con `androidTarget`, `iosArm64`, `iosSimulatorArm64`, **Ktor 3**, **SQLDelight 2**, **MapLibre + OpenFreeMap**, `TripStateMachine` + `DwellEvaluator` en `commonMain`.
- `mobile/iosApp/`: Wrapper SwiftUI listo para compilación en CI/CD `macos-14` + TestFlight.
- `backend/`: Microservicio **FastAPI + SQLite (modo WAL)** aislado en contenedor Podman (`familia-segura-api:8001` sobre `locopedal-net`, detrás de `Caddyfile`).
  - Worker `eta_watcher` cada 30s para detectar ETA vencidos sin duplicar alertas.
  - Canales desacoplados (`NotificationChannel`): `FCM`, `WEB_PUSH` (compartible por WhatsApp a \$0), `TELEGRAM` opcional, y adapters preparados para `WHATSAPP_CLOUD` y `SMS`.
- `.github/workflows/`: CI de backend + Android (`ubuntu-latest`) y framework iOS (`macos-14`).

## Endpoints API (Fase 2)

- **Salud:** `GET /api/familia/health`
- **Círculos y contactos:** `POST /api/familia/circles`, `POST /api/familia/circles/join` (con rate-limit), `GET /api/familia/circles/me`, `POST /api/familia/circles/invite/rotate`, `POST /api/familia/circles/contacts/external`, `PATCH /api/familia/members/me/device`
- **Lugares frecuentes:** `GET|POST /api/familia/places`, `PATCH|DELETE /api/familia/places/{place_id}` (máx. 15 por círculo)
- **Viajes:** `POST /api/familia/trips`, `GET /api/familia/trips/active`, `GET /api/familia/trips/circle`, `POST /api/familia/trips/{trip_id}/heartbeat|arrive|cancel`
- **SOS:** `POST /api/familia/sos/trigger|cancel|ack`
- **Web Push:** `GET /familia/join/{link_token}`, `GET /familia/sw.js`, `POST /api/familia/webpush/subscribe/{link_token}`
- **Telegram Bot:** `POST /api/familia/telegram/webhook` (`/start <token>` y `callback_query` `sos_ack:<alert_id>`)

## Esquema de Datos Mínimo (Backend)

1. `circles`: círculos familiares y código de invitación de 6 caracteres con expiración.
2. `members`: miembros con app o solo-canal (`WEB_ONLY`, `TELEGRAM_ONLY`), token SHA-256.
3. `member_channels`: canales desacoplados (`FCM`, `WEB_PUSH`, `TELEGRAM`, `WHATSAPP_CLOUD`, `SMS`).
4. `places`: lugares frecuentes y radio de geocerca (~150 m).
5. `trips`: trayecto activo, ETA, última coordenada temporal (se purga al llegar/cancelar).
6. `trip_recipients`: contactos elegidos por viaje.
7. `alert_events`: historial y deduplicación de eventos (`TRIP_STARTED`, `ARRIVED`, `ETA_OVERDUE`, `SOS`).

## Despliegue en Producción (Oracle Cloud + Podman)

1. Clonar en `/home/ubuntu/Proyectos/familia-segura`, configurar `backend/.env` con claves VAPID (`Web Push`) y construir la imagen:
   ```bash
   cd /home/ubuntu/Proyectos/familia-segura/backend
   podman build -t localhost/familia-segura-api:latest .
   podman run -d --name familia-segura-api --network podman --restart always --env-file .env -v ./data:/app/data:Z localhost/familia-segura-api:latest
   ```
2. Agregar el bloque de [backend/Caddyfile.snippet](backend/Caddyfile.snippet) en `/home/ubuntu/Proyectos/loco-pedal-api/Caddyfile` antes de `@dotnet`, validar con `caddy validate` y recargar con `caddy reload`.
3. Para activar el Bot de Telegram tras crearlo en `@BotFather`, cargar `TELEGRAM_BOT_TOKEN` y `TELEGRAM_BOT_USERNAME` en `.env`, reiniciar el contenedor y registrar el webhook:
   ```bash
   curl -X POST "https://api.telegram.org/bot<TOKEN>/setWebhook" \
     -H "Content-Type: application/json" \
     -d '{"url":"https://ellocodelpedal.duckdns.org/api/familia/telegram/webhook","secret_token":"<TELEGRAM_WEBHOOK_SECRET>"}'
   ```

## Comandos de Verificación

### Backend
```bash
cd backend
pytest -v
```

### Mobile KMP
```bash
cd mobile
./gradlew :composeApp:testDebugUnitTest :composeApp:compileDebugKotlinAndroid
```

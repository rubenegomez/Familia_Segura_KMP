# Política Global de Versiones Beta y Release — El Loco del Pedal

Esta política aplica a **Familia Segura** y al resto de las aplicaciones del ecosistema (*Bondi*, *Arena Prode*, *Time Tracker*, etc.).

## 1. Versiones Beta
- **Identidad:** El nombre visible de la app debe incluir la etiqueta `BETA` (ej. `FAMILIA SEGURA BETA`) y el `versionName` llevar el sufijo `-beta`.
- **Sin publicidad:** Toda compilación Beta debe tener deshabilitados los banners e intersticiales (`AppBuildConfig.IS_BETA = true` -> `ADS_ENABLED = false`) para priorizar pruebas limpias y feedback de testers.
- **Distribución oculta y solo por invitación:**
  - La Beta **no debe enlazarse** desde la página principal pública (`index.html`) ni listarse en los catálogos públicos del sitio web.
  - Si existe una página de descarga directa de la Beta en el servidor, debe incluir `<meta name="robots" content="noindex, nofollow">` y compartirse únicamente mediante enlace directo de invitación a testers.
  - Quienes ingresen libremente al sitio web verán exclusivamente las versiones oficiales (Release).

## 2. Versiones Oficiales (Release)
- **Identidad:** Nombre comercial limpio (ej. `Familia Segura`) y versión estable.
- **Con publicidad:** `IS_BETA = false` (`ADS_ENABLED = true`), habilitando los slots publicitarios estándar (AdMob / Unity Ads según plataforma) y la pantalla completa **Acerca de** con créditos, soporte, enlaces legales y licencias.
- **Servidor bloqueado y oculto:** La configuración manual de URL de servidor solo está habilitada en Beta (`ALLOW_SERVER_CONFIG = IS_BETA`). En Release oficial queda completamente oculta en Onboarding y Ajustes, fijada a la URL de producción para evitar errores de usuario.
- **Distribución pública:** Publicada y visible en `https://ellocodelpedal.duckdns.org/` (tarjetas de `index.html`, página dedicada y modales QR).

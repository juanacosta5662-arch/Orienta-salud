# Servidor de llaves de video

`worker.js` es un Cloudflare Worker que entrega a la app el token de Agora de cada videollamada.

- Revisa la sesión de Firebase (ID token) y que la persona sea el usuario o el orientador de la solicitud.
- El Certificado de Agora se guarda como secreto en Cloudflare (`AGORA_APP_CERTIFICATE`), nunca en la app.
- Variables: `AGORA_APP_ID`, `AGORA_APP_CERTIFICATE` (secreto), `FIREBASE_PROJECT_ID`.
- La dirección del Worker va en `app/.../data/ConfigVideo.kt` (`SERVIDOR_LLAVES`).

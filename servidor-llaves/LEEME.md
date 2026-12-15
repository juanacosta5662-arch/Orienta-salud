# Servidor de Orienta Salud (Cloudflare Worker)

`worker.js` hace tres trabajos:

1. **Llaves de video:** entrega a la app el token de Agora de cada videollamada. Revisa la sesión de Firebase (ID token) y que la persona sea el usuario o el orientador de la solicitud. El Certificado de Agora vive solo aquí.
2. **Pagos con Wompi (v0.7):**
   - `POST /pago/crear`: arma el enlace de la página de pago de Wompi con el precio fijo ($35.000 COP) y la firma de integridad. El celular nunca pone el precio.
   - `POST /wompi/eventos`: Wompi avisa aquí cada cambio de una transacción. El servidor comprueba la firma (checksum con el secreto de eventos), vuelve a consultar la transacción en Wompi y, si quedó aprobada por $35.000 COP, pasa la solicitud de `pago_pendiente` a `buscando`.
   - `POST /pago/revisar`: la app lo llama al volver del pago, por si el aviso de Wompi aún no llega.
   - `GET /pago/vuelta`: página a la que Wompi devuelve a la persona, con un botón para volver a la app.
3. **Textos legales (v0.9):** `GET /legal` muestra el aviso de teleorientación, los términos, la política de datos, el consentimiento y la política de devoluciones. Es la dirección pública que piden Google Play y la app.
   - Los textos se escriben solo en `legal/textos-legales.md`. Para pasarlos a `worker.js`, desde la raíz del repositorio: `npm i --no-save marked@12 && node servidor-llaves/generar-legal.mjs`.
   - Si cambia un texto obligatorio, sube la versión en `generar-legal.mjs` y en `app/.../data/Legal.kt`: la app pedirá aceptarlo de nuevo.

4. **Páginas para Google Play:** `GET /privacidad` lleva a la política de datos (URL de privacidad de la ficha) y `GET /borrar-cuenta` explica cómo pedir que se borre la cuenta y qué datos se conservan (URL de eliminación de cuenta que pide Play Console).

Para escribir en Firestore sin pasar por las reglas usa una **cuenta de servicio de Firebase**. Por eso la app no puede marcar un pago como aprobado.

## Variables (Cloudflare > Worker > Settings > Variables and Secrets)

| Nombre | Tipo | Valor |
|---|---|---|
| `AGORA_APP_ID` | Texto | App ID de Agora |
| `AGORA_APP_CERTIFICATE` | Secreto | Certificado primario de Agora |
| `FIREBASE_PROJECT_ID` | Texto | `orienta-salud` |
| `FIREBASE_CUENTA_SERVICIO` | Secreto | Todo el contenido del archivo JSON de la cuenta de servicio |
| `WOMPI_LLAVE_PUBLICA` | Texto | `pub_test_...` (pruebas) o `pub_prod_...` (real) |
| `WOMPI_LLAVE_PRIVADA` | Secreto | `prv_test_...` o `prv_prod_...` |
| `WOMPI_SECRETO_INTEGRIDAD` | Secreto | `test_integrity_...` o `prod_integrity_...` |
| `WOMPI_SECRETO_EVENTOS` | Secreto | `test_events_...` o `prod_events_...` |

Con llaves `pub_test_` el servidor usa el sandbox de Wompi; con `pub_prod_` cobra de verdad.

URL de eventos que se pone en Wompi: `https://<tu-worker>.workers.dev/wompi/eventos`

## Dinero por devolver

Si alguien cancela después de pagar, la solicitud queda `cancelada` con `pago.estado = aprobado`. Si un pago llega a una solicitud ya cancelada o pagada, queda en el campo `pagoPorDevolver`. En el prototipo esas devoluciones se hacen a mano desde el panel de Wompi.

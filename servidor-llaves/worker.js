/**
 * Servidor de Orienta Salud (Cloudflare Worker).
 *
 * 1. Llaves de video: la app le pide una llave (token de Agora) para entrar a la videollamada de
 *    una solicitud. El servidor revisa que quien pide esté conectado en Firebase y que sea parte de
 *    esa solicitud (el usuario o el orientador asignado) antes de entregar la llave.
 * 2. Pagos con Wompi (v0.7): arma el enlace de pago firmado, recibe los avisos (eventos) de Wompi,
 *    comprueba que sean auténticos y solo entonces pasa la solicitud a "buscando". El celular nunca
 *    marca un pago como aprobado.
 *
 * Variables que se configuran en Cloudflare (Settings > Variables and Secrets):
 *   AGORA_APP_ID              (texto)   App ID de Agora
 *   AGORA_APP_CERTIFICATE     (secreto) Certificado primario de Agora
 *   FIREBASE_PROJECT_ID       (texto)   orienta-salud
 *   FIREBASE_CUENTA_SERVICIO  (secreto) Archivo JSON de la cuenta de servicio de Firebase, completo
 *   WOMPI_LLAVE_PUBLICA       (texto)   pub_test_... (pruebas) o pub_prod_... (real)
 *   WOMPI_LLAVE_PRIVADA       (secreto) prv_test_... o prv_prod_...
 *   WOMPI_SECRETO_INTEGRIDAD  (secreto) test_integrity_... o prod_integrity_...
 *   WOMPI_SECRETO_EVENTOS     (secreto) test_events_... o prod_events_...
 *
 * Rutas:
 *   POST /                 llave de video (se mantiene así para la app v0.4 a v0.6)
 *   POST /pago/crear       la app pide el enlace de pago de una solicitud
 *   POST /pago/revisar     la app pide revisar en Wompi si el pago ya se aprobó
 *   POST /wompi/eventos    Wompi avisa cambios de una transacción (URL de eventos)
 *   GET  /pago/vuelta      página a la que Wompi devuelve a la persona después de pagar
 *   GET  /legal            términos, política de datos, consentimiento y devoluciones
 *   GET  /privacidad       lleva a la política de datos (URL de privacidad para Google Play)
 *   GET  /borrar-cuenta    cómo pedir que se borre la cuenta (URL que exige Google Play)
 */

const DURACION_LLAVE_SEG = 60 * 60; // 1 hora: cubre la sesión de 20 minutos con margen

// Precio aprobado: $35.000 COP por sesión de 20 minutos. Se fija aquí, nunca lo manda el celular.
const PRECIO_CENTAVOS = 35000 * 100;
const MONEDA = "COP";

export default {
  async fetch(request, env) {
    const ruta = new URL(request.url).pathname.replace(/\/+$/, "") || "/";
    if (request.method === "OPTIONS") return respuesta(204, null);
    try {
      if (ruta === "/pago/vuelta" && request.method === "GET") return paginaVuelta();
      if (ruta === "/legal" && request.method === "GET") return paginaLegal();
      if (ruta === "/privacidad" && request.method === "GET") return Response.redirect(new URL("/legal#datos", request.url).toString(), 302);
      if (ruta === "/borrar-cuenta" && request.method === "GET") return paginaBorrarCuenta();
      if (request.method !== "POST") return respuesta(405, { error: "Usa POST" });
      if (ruta === "/wompi/eventos") return await recibirEvento(request, env);
      if (ruta === "/pago/crear") return await crearPago(request, env);
      if (ruta === "/pago/revisar") return await revisarPago(request, env);
      if (ruta === "/" || ruta === "/llave") return await entregarLlave(request, env);
      return respuesta(404, { error: "Ruta desconocida" });
    } catch (e) {
      console.log("Error:", e && e.stack ? e.stack : e);
      return respuesta(500, { error: "Error del servidor" });
    }
  },
};

// ---------------------------------------------------------------- Llave de video

async function entregarLlave(request, env) {
  const idToken = leerIdToken(request);
  if (!idToken) return respuesta(401, { error: "Falta iniciar sesión" });

  const cuerpo = await request.json().catch(() => ({}));
  const canal = String(cuerpo.canal || "");
  if (!/^[A-Za-z0-9]{10,64}$/.test(canal)) return respuesta(400, { error: "Canal inválido" });

  const uid = await verificarTokenFirebase(idToken, env.FIREBASE_PROJECT_ID);
  if (!uid) return respuesta(401, { error: "Sesión no válida" });

  // Leer la solicitud con la identidad del usuario: las reglas de Firestore solo la dejan
  // ver a quien la pidió o al orientador asignado.
  const solicitud = await leerSolicitud(canal, idToken, env.FIREBASE_PROJECT_ID);
  if (!solicitud) return respuesta(403, { error: "No tienes acceso a esta sesión" });
  const usuarioId = solicitud.fields?.usuarioId?.stringValue;
  const orientadorId = solicitud.fields?.orientadorId?.stringValue;
  if (uid !== usuarioId && uid !== orientadorId) {
    return respuesta(403, { error: "No eres parte de esta sesión" });
  }

  const token = await crearTokenRtc(env.AGORA_APP_ID, env.AGORA_APP_CERTIFICATE, canal, 0, DURACION_LLAVE_SEG);
  return respuesta(200, { token, expiraEn: DURACION_LLAVE_SEG });
}

function leerIdToken(request) {
  return (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
}

// ---------------------------------------------------------------- Pagos con Wompi

function wompiApi(env) {
  // Las llaves de prueba (pub_test_) van a sandbox; las reales (pub_prod_) a producción.
  return String(env.WOMPI_LLAVE_PUBLICA || "").startsWith("pub_prod_")
    ? "https://production.wompi.co/v1"
    : "https://sandbox.wompi.co/v1";
}

function pagosConfigurados(env) {
  return Boolean(env.WOMPI_LLAVE_PUBLICA && env.WOMPI_LLAVE_PRIVADA && env.WOMPI_SECRETO_INTEGRIDAD &&
    env.WOMPI_SECRETO_EVENTOS && env.FIREBASE_CUENTA_SERVICIO);
}

/** Comprueba quién pide y que la solicitud sea suya. Devuelve { uid, id, doc } o una respuesta de error. */
async function solicitudDelUsuario(request, env) {
  if (!pagosConfigurados(env)) return { error: respuesta(503, { error: "Los pagos aún no están configurados en el servidor" }) };
  const idToken = leerIdToken(request);
  if (!idToken) return { error: respuesta(401, { error: "Falta iniciar sesión" }) };
  const uid = await verificarTokenFirebase(idToken, env.FIREBASE_PROJECT_ID);
  if (!uid) return { error: respuesta(401, { error: "Sesión no válida" }) };

  const cuerpo = await request.json().catch(() => ({}));
  const id = String(cuerpo.solicitud || "");
  if (!/^[A-Za-z0-9]{10,64}$/.test(id)) return { error: respuesta(400, { error: "Solicitud inválida" }) };

  const doc = await leerDocumentoAdmin(env, "solicitudes/" + id);
  if (!doc || texto(doc, "usuarioId") !== uid) return { error: respuesta(403, { error: "Esta solicitud no es tuya" }) };
  return { uid, id, doc };
}

/** La app pide el enlace de pago. El precio y la firma los pone el servidor. */
async function crearPago(request, env) {
  const r = await solicitudDelUsuario(request, env);
  if (r.error) return r.error;
  if (texto(r.doc, "estado") !== "pago_pendiente") {
    return respuesta(409, { error: "Esta solicitud ya no está esperando el pago" });
  }

  // Una referencia nueva por intento (Wompi no acepta repetirla). Empieza con el id de la solicitud.
  const referencia = r.id + "-" + Date.now().toString(36);
  const firma = await sha256Hex(referencia + PRECIO_CENTAVOS + MONEDA + env.WOMPI_SECRETO_INTEGRIDAD);
  await actualizarDocumentoAdmin(env, "solicitudes/" + r.id, { pagoReferencia: { stringValue: referencia } });

  const vuelta = new URL(request.url);
  vuelta.pathname = "/pago/vuelta";
  vuelta.search = "";
  const parametros = new URLSearchParams({
    "public-key": env.WOMPI_LLAVE_PUBLICA,
    currency: MONEDA,
    "amount-in-cents": String(PRECIO_CENTAVOS),
    reference: referencia,
    "signature:integrity": firma,
    "redirect-url": vuelta.toString(),
  });
  return respuesta(200, { url: "https://checkout.wompi.co/p/?" + parametros.toString(), referencia });
}

/** La app vuelve del pago y pide revisar (por si el aviso de Wompi aún no llega). */
async function revisarPago(request, env) {
  const r = await solicitudDelUsuario(request, env);
  if (r.error) return r.error;
  const referencia = texto(r.doc, "pagoReferencia");
  if (texto(r.doc, "estado") === "pago_pendiente" && referencia) {
    const consulta = await fetch(wompiApi(env) + "/transactions?reference=" + encodeURIComponent(referencia), {
      headers: { Authorization: "Bearer " + env.WOMPI_LLAVE_PRIVADA },
    });
    if (consulta.ok) {
      const lista = (await consulta.json()).data || [];
      // Si hay varias, primero la aprobada.
      lista.sort((a, b) => (b.status === "APPROVED") - (a.status === "APPROVED"));
      if (lista[0]) await aplicarTransaccion(env, lista[0]);
    }
  }
  const actual = await leerDocumentoAdmin(env, "solicitudes/" + r.id);
  return respuesta(200, {
    estado: texto(actual, "estado"),
    pago: texto(actual, "pago", "estado") || "sin_pago",
  });
}

/** Wompi avisa que una transacción cambió. Solo se cree si la firma (checksum) cuadra. */
async function recibirEvento(request, env) {
  if (!pagosConfigurados(env)) return respuesta(503, { error: "Pagos sin configurar" });
  const evento = await request.json().catch(() => null);
  if (!evento || !evento.signature || !evento.data) return respuesta(400, { error: "Evento inválido" });

  const propiedades = Array.isArray(evento.signature.properties) ? evento.signature.properties : [];
  let cadena = "";
  for (const p of propiedades) {
    const valor = String(p).split(".").reduce((o, k) => (o == null ? undefined : o[k]), evento.data);
    cadena += valor == null ? "" : String(valor);
  }
  cadena += String(evento.timestamp) + env.WOMPI_SECRETO_EVENTOS;
  const esperado = await sha256Hex(cadena);
  const recibido = String(evento.signature.checksum || request.headers.get("X-Event-Checksum") || "").toLowerCase();
  if (!iguales(esperado, recibido)) {
    console.log("Evento de Wompi con firma inválida: se ignora");
    return respuesta(401, { error: "Firma inválida" });
  }

  if (evento.event !== "transaction.updated" || !evento.data.transaction?.id) return respuesta(200, { ok: true });

  // Volver a leer la transacción directamente en Wompi: es la fuente de verdad.
  const r = await fetch(wompiApi(env) + "/transactions/" + encodeURIComponent(evento.data.transaction.id), {
    headers: { Authorization: "Bearer " + env.WOMPI_LLAVE_PRIVADA },
  });
  if (!r.ok) return respuesta(502, { error: "No se pudo confirmar con Wompi" }); // Wompi lo reintenta
  const transaccion = (await r.json()).data;
  await aplicarTransaccion(env, transaccion);
  return respuesta(200, { ok: true });
}

/**
 * Lleva a la solicitud el resultado de una transacción de Wompi.
 * Aprobada y por $35.000 COP: la solicitud pasa de "pago_pendiente" a "buscando" (llega a los orientadores).
 */
async function aplicarTransaccion(env, tx) {
  if (!tx || !tx.reference) return "sin_datos";
  const id = String(tx.reference).split("-")[0];
  if (!/^[A-Za-z0-9]{10,64}$/.test(id)) return "referencia_ajena";
  const ruta = "solicitudes/" + id;

  for (let intento = 0; intento < 3; intento++) {
    const doc = await leerDocumentoAdmin(env, ruta);
    if (!doc) return "no_existe";
    const estado = texto(doc, "estado");
    const pagoActual = doc.fields?.pago?.mapValue?.fields || {};
    const yaAprobado = pagoActual.estado?.stringValue === "aprobado";
    const montoCorrecto = Number(tx.amount_in_cents) === PRECIO_CENTAVOS && tx.currency === MONEDA;

    const pago = {
      transaccionId: { stringValue: String(tx.id) },
      referencia: { stringValue: String(tx.reference) },
      metodo: { stringValue: String(tx.payment_method_type || "") },
      monto: { integerValue: String(Math.round(Number(tx.amount_in_cents || 0) / 100)) },
      actualizado: { timestampValue: new Date().toISOString() },
    };
    let cambios = null;

    if (tx.status === "APPROVED" && montoCorrecto) {
      if (yaAprobado && pagoActual.transaccionId?.stringValue === String(tx.id)) return "repetido";
      pago.estado = { stringValue: "aprobado" };
      if (estado === "pago_pendiente" && !yaAprobado) {
        cambios = { estado: { stringValue: "buscando" }, pago: { mapValue: { fields: pago } } };
      } else {
        // Pagó una solicitud ya cancelada o pagó dos veces: queda anotado para devolver el dinero.
        pago.motivo = { stringValue: yaAprobado ? "pago_doble" : "solicitud_" + estado };
        cambios = { pagoPorDevolver: { mapValue: { fields: pago } } };
      }
    } else if (estado === "pago_pendiente" && !yaAprobado) {
      if (tx.status === "APPROVED") {
        pago.estado = { stringValue: "rechazado" };
        pago.mensaje = { stringValue: "El valor pagado no coincide con el precio de la sesión" };
      } else if (tx.status === "PENDING") {
        pago.estado = { stringValue: "en_proceso" };
      } else {
        pago.estado = { stringValue: "rechazado" };
        pago.mensaje = { stringValue: String(tx.status_message || tx.status || "") };
      }
      cambios = { pago: { mapValue: { fields: pago } } };
    } else {
      return "sin_cambios";
    }

    const ok = await actualizarDocumentoAdmin(env, ruta, cambios, doc.updateTime);
    if (ok) return "actualizado";
    // Alguien cambió la solicitud al mismo tiempo: leer de nuevo y repetir.
  }
  throw new Error("No se pudo guardar el pago después de 3 intentos");
}

function paginaVuelta() {
  const html = `<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Orienta Salud</title>
<style>body{font-family:system-ui,sans-serif;background:#E8F5F1;color:#123;display:flex;min-height:100vh;align-items:center;justify-content:center;margin:0}
.c{background:#fff;border-radius:16px;padding:28px;max-width:360px;text-align:center;box-shadow:0 2px 12px #0001}
a{display:block;background:#0B6E5F;color:#fff;text-decoration:none;padding:14px;border-radius:12px;font-weight:600;margin-top:18px}</style></head>
<body><div class="c"><h2>Listo</h2><p>Vuelve a Orienta Salud para ver si tu pago quedó aprobado.</p>
<a href="orientasalud://pago">Volver a la app</a></div></body></html>`;
  return new Response(html, { status: 200, headers: { "Content-Type": "text/html; charset=utf-8" } });
}

// Términos, política de datos, consentimiento y devoluciones (página pública que exige Google Play).
function paginaLegal() {
  return new Response(LEGAL_HTML, {
    status: 200,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "public, max-age=3600" },
  });
}

// Cómo pedir que se borre una cuenta (Google Play exige esta página pública).
const CORREO_DATOS = "juanacosta5662@gmail.com";

function paginaBorrarCuenta() {
  const asunto = encodeURIComponent("Borrar mi cuenta - Orienta Salud");
  const cuerpo = encodeURIComponent(
    "Nombre completo:\nNúmero de documento:\nCorreo con el que entro a la app:\n\n" +
      "Pido borrar mi cuenta de Orienta Salud y revoco mi autorización para el tratamiento de mis datos.",
  );
  const html = `<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Orienta Salud - Borrar mi cuenta</title>
<style>body{font-family:system-ui,sans-serif;color:#123;line-height:1.55;margin:0;background:#F4FAF8}
main{max-width:720px;margin:0 auto;padding:24px 18px 60px;background:#fff}
h1,h2{color:#0B6E5F}ol li,ul li{margin-bottom:6px}
a.b{display:inline-block;background:#0B6E5F;color:#fff;text-decoration:none;padding:14px 20px;border-radius:12px;font-weight:600}
.v{color:#567;font-size:14px}</style></head>
<body><main>
<h1>Borrar tu cuenta de Orienta Salud</h1>
<p class="v">App Orienta Salud, de Juan Pablo Acosta (responsable del tratamiento de datos).</p>
<h2>Cómo pedirlo</h2>
<p><strong>Desde la app:</strong> entra a <em>Legal</em> y toca <em>Revocar mi autorización y borrar mi cuenta</em>. Se abre un correo ya escrito; solo envíalo.</p>
<p><strong>Sin la app:</strong> escribe a <a href="mailto:${CORREO_DATOS}">${CORREO_DATOS}</a> desde el correo con el que te registraste, con tu nombre, tu documento y la frase "Pido borrar mi cuenta".</p>
<p><a class="b" href="mailto:${CORREO_DATOS}?subject=${asunto}&body=${cuerpo}">Escribir el correo para borrar mi cuenta</a></p>
<p>Confirmamos que eres el titular de la cuenta y la borramos en máximo 15 días hábiles. Te avisamos por correo cuando esté hecho.</p>
<h2>Qué se borra</h2>
<ul>
<li>Tu cuenta de acceso (correo y contraseña).</li>
<li>Tu perfil: nombre, documento, fecha de nacimiento, celular.</li>
<li>Tus calificaciones y tus preferencias.</li>
<li>Si eres orientador: tus documentos, tu cuenta bancaria y tu perfil público.</li>
</ul>
<h2>Qué se guarda y por cuánto tiempo</h2>
<ul>
<li><strong>Resúmenes de orientación:</strong> 15 años desde la última sesión, el mismo plazo que se exige para la historia clínica. Nadie más que tú, el orientador de la sesión y el responsable pueden verlos.</li>
<li><strong>Registros de pago</strong> (valor, fecha, referencia; nunca el número de tu tarjeta): 10 años, por obligación tributaria y comercial.</li>
<li><strong>Constancia de que aceptaste los términos y diste tu autorización:</strong> el mismo tiempo que los datos anteriores, como prueba exigida por la Ley 1581 de 2012.</li>
</ul>
<p>Cumplidos esos plazos, también se borran. Las videollamadas nunca se graban, así que no hay video ni audio que borrar.</p>
<p>Si solo quieres borrar algunos datos y no toda la cuenta, escríbenos al mismo correo diciendo cuáles.</p>
<p class="v">Política completa de datos: <a href="/legal#datos">orienta-salud-llaves.juanacosta5662.workers.dev/legal</a></p>
</main></body></html>`;
  return new Response(html, {
    status: 200,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "public, max-age=3600" },
  });
}

async function sha256Hex(texto) {
  const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(texto));
  return [...new Uint8Array(hash)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function iguales(a, b) {
  if (a.length !== b.length) return false;
  let dif = 0;
  for (let i = 0; i < a.length; i++) dif |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return dif === 0;
}

/** Lee un texto de un documento de Firestore (REST). texto(doc, "pago", "estado") lee un mapa. */
function texto(doc, campo, sub) {
  const v = doc?.fields?.[campo];
  if (!sub) return v?.stringValue || "";
  return v?.mapValue?.fields?.[sub]?.stringValue || "";
}

// ---------------------------------------------------------------- Firestore como servidor (cuenta de servicio)

let accesoGoogle = null;
let accesoHasta = 0;

/** Token de acceso de la cuenta de servicio: puede leer y escribir Firestore sin pasar por las reglas. */
async function tokenServicio(env) {
  if (accesoGoogle && Date.now() < accesoHasta) return accesoGoogle;
  const cuenta = JSON.parse(env.FIREBASE_CUENTA_SERVICIO);
  const ahora = Math.floor(Date.now() / 1000);
  const b64url = (bytes) => aBase64(bytes).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  const json = (o) => b64url(new TextEncoder().encode(JSON.stringify(o)));
  const sinFirma = json({ alg: "RS256", typ: "JWT" }) + "." + json({
    iss: cuenta.client_email,
    scope: "https://www.googleapis.com/auth/datastore",
    aud: "https://oauth2.googleapis.com/token",
    iat: ahora,
    exp: ahora + 3600,
  });
  const pem = cuenta.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const llave = await crypto.subtle.importKey(
    "pkcs8", Uint8Array.from(atob(pem), (c) => c.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"],
  );
  const firma = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", llave, new TextEncoder().encode(sinFirma)));
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: sinFirma + "." + b64url(firma),
    }),
  });
  if (!r.ok) throw new Error("Google no aceptó la cuenta de servicio: " + r.status);
  const datos = await r.json();
  accesoGoogle = datos.access_token;
  accesoHasta = Date.now() + (Number(datos.expires_in || 3600) - 300) * 1000;
  return accesoGoogle;
}

function urlDocumento(env, ruta) {
  return `https://firestore.googleapis.com/v1/projects/${env.FIREBASE_PROJECT_ID}/databases/(default)/documents/${ruta}`;
}

async function leerDocumentoAdmin(env, ruta) {
  const r = await fetch(urlDocumento(env, ruta), { headers: { Authorization: "Bearer " + (await tokenServicio(env)) } });
  if (r.status === 404) return null;
  if (!r.ok) throw new Error("Firestore lectura " + r.status);
  return r.json();
}

/**
 * Cambia solo los campos dados. Si se pasa "versión" (updateTime), solo guarda si nadie cambió
 * el documento desde que se leyó. Devuelve false si otro lo cambió primero.
 */
async function actualizarDocumentoAdmin(env, ruta, campos, version) {
  const q = new URLSearchParams();
  for (const c of Object.keys(campos)) q.append("updateMask.fieldPaths", c);
  if (version) q.append("currentDocument.updateTime", version);
  else q.append("currentDocument.exists", "true");
  const r = await fetch(urlDocumento(env, ruta) + "?" + q.toString(), {
    method: "PATCH",
    headers: { Authorization: "Bearer " + (await tokenServicio(env)), "Content-Type": "application/json" },
    body: JSON.stringify({ fields: campos }),
  });
  if (r.ok) return true;
  if (version && (r.status === 400 || r.status === 409 || r.status === 412)) return false;
  throw new Error("Firestore escritura " + r.status + " " + (await r.text()).slice(0, 200));
}

function respuesta(estado, datos) {
  return new Response(datos ? JSON.stringify(datos) : null, {
    status: estado,
    headers: { "Content-Type": "application/json; charset=utf-8" },
  });
}

// ---------------------------------------------------------------- Firebase

let clavesGoogle = null;
let clavesHasta = 0;

async function obtenerClavesGoogle() {
  if (clavesGoogle && Date.now() < clavesHasta) return clavesGoogle;
  const r = await fetch("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com");
  const datos = await r.json();
  clavesGoogle = datos.keys;
  clavesHasta = Date.now() + 60 * 60 * 1000;
  return clavesGoogle;
}

function base64UrlABytes(texto) {
  const b64 = texto.replace(/-/g, "+").replace(/_/g, "/") + "===".slice((texto.length + 3) % 4);
  const bin = atob(b64);
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}

/** Verifica el ID token de Firebase Authentication. Devuelve el uid o null. */
async function verificarTokenFirebase(idToken, proyecto) {
  const partes = idToken.split(".");
  if (partes.length !== 3) return null;
  const cabecera = JSON.parse(new TextDecoder().decode(base64UrlABytes(partes[0])));
  const datos = JSON.parse(new TextDecoder().decode(base64UrlABytes(partes[1])));
  if (cabecera.alg !== "RS256") return null;

  const ahora = Math.floor(Date.now() / 1000);
  if (datos.aud !== proyecto) return null;
  if (datos.iss !== "https://securetoken.google.com/" + proyecto) return null;
  if (!datos.exp || datos.exp < ahora) return null;
  if (!datos.iat || datos.iat > ahora + 300) return null;
  if (!datos.sub) return null;

  const claves = await obtenerClavesGoogle();
  const jwk = claves.find((k) => k.kid === cabecera.kid);
  if (!jwk) return null;
  const llave = await crypto.subtle.importKey(
    "jwk", jwk, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"],
  );
  const valido = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5", llave, base64UrlABytes(partes[2]),
    new TextEncoder().encode(partes[0] + "." + partes[1]),
  );
  return valido ? datos.sub : null;
}

async function leerSolicitud(id, idToken, proyecto) {
  const url = `https://firestore.googleapis.com/v1/projects/${proyecto}/databases/(default)/documents/solicitudes/${id}`;
  const r = await fetch(url, { headers: { Authorization: "Bearer " + idToken } });
  if (!r.ok) return null;
  return r.json();
}

// ---------------------------------------------------------------- Token de Agora (AccessToken2 / "007")

class Escritor {
  constructor() { this.partes = []; }
  u16(v) { const b = new Uint8Array(2); new DataView(b.buffer).setUint16(0, v, true); this.partes.push(b); return this; }
  u32(v) { const b = new Uint8Array(4); new DataView(b.buffer).setUint32(0, v >>> 0, true); this.partes.push(b); return this; }
  bytes(b) { this.u16(b.length); this.partes.push(b); return this; }
  texto(s) { return this.bytes(new TextEncoder().encode(s)); }
  mapaU32(m) { const claves = Object.keys(m).map(Number).sort((a, b) => a - b); this.u16(claves.length); for (const k of claves) { this.u16(k); this.u32(m[k]); } return this; }
  armar() { return unir(this.partes); }
}

function unir(lista) {
  const total = lista.reduce((n, b) => n + b.length, 0);
  const salida = new Uint8Array(total);
  let pos = 0;
  for (const b of lista) { salida.set(b, pos); pos += b.length; }
  return salida;
}

async function hmac(llave, mensaje) {
  const k = await crypto.subtle.importKey("raw", llave, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return new Uint8Array(await crypto.subtle.sign("HMAC", k, mensaje));
}

async function comprimir(datos) {
  const flujo = new Blob([datos]).stream().pipeThrough(new CompressionStream("deflate"));
  return new Uint8Array(await new Response(flujo).arrayBuffer());
}

function aBase64(bytes) {
  let bin = "";
  for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin);
}

/** Crea un token RTC con permisos de unirse y publicar audio, video y datos. */
async function crearTokenRtc(appId, certificado, canal, uid, expira, opciones = {}) {
  const emitido = opciones.emitido ?? Math.floor(Date.now() / 1000);
  const sal = opciones.sal ?? (Math.floor(Math.random() * 99999999) + 1);

  // Servicio RTC (tipo 1): privilegios 1 unirse, 2 audio, 3 video, 4 datos. 0 = no vencen antes que el token.
  const privilegios = { 1: 0, 2: 0, 3: 0, 4: 0 };
  const servicio = unir([
    new Escritor().u16(1).mapaU32(privilegios).armar(),
    new Escritor().texto(canal).texto(uid === 0 ? "" : String(uid)).armar(),
  ]);

  const infoFirma = unir([
    new Escritor().texto(appId).u32(emitido).u32(expira).u32(sal).u16(1).armar(),
    servicio,
  ]);

  let firma = await hmac(new Escritor().u32(emitido).armar(), new TextEncoder().encode(certificado));
  firma = await hmac(new Escritor().u32(sal).armar(), firma);
  firma = await hmac(firma, infoFirma);

  const contenido = unir([new Escritor().bytes(firma).armar(), infoFirma]);
  return "007" + aBase64(await comprimir(contenido));
}

// ---- TEXTOS LEGALES (generado por generar-legal.mjs; no editar a mano) ----
const VERSION_LEGAL = "2026-12-14";
const LEGAL_HTML = "<!DOCTYPE html>\n<html lang=\"es\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n<title>Orienta Salud - Términos, privacidad y devoluciones</title>\n<style>body{font-family:system-ui,sans-serif;color:#123;line-height:1.55;margin:0;background:#F4FAF8}\nmain{max-width:760px;margin:0 auto;padding:24px 18px 60px;background:#fff}\nh1{color:#0B6E5F;margin-bottom:4px}h2{color:#0B6E5F;border-top:2px solid #E8F5F1;padding-top:18px;margin-top:32px}\nnav a{display:inline-block;margin:4px 10px 4px 0;color:#0B6E5F}\ntable{border-collapse:collapse;width:100%;font-size:15px}td,th{border:1px solid #cfe3dd;padding:6px 8px;text-align:left;vertical-align:top}\nth{background:#E8F5F1}blockquote{margin:0;padding:8px 14px;background:#F4FAF8;border-left:4px solid #0B6E5F}\n.v{color:#567;font-size:14px}</style></head>\n<body><main><h1>Orienta Salud</h1>\n<p class=\"v\">Versión 2026-12-14. Responsable: Juan Pablo Acosta.</p>\n<nav><a href=\"#aviso\">Aviso</a><a href=\"#terminos\">Términos</a><a href=\"#datos\">Datos personales</a><a href=\"#consentimiento\">Consentimiento</a><a href=\"#devoluciones\">Devoluciones</a></nav>\n<h2 id=\"aviso\">1. Aviso de teleorientación</h2>\n<p><strong>Orienta Salud ofrece orientación en salud, no consulta médica.</strong></p>\n<p>Orienta Salud es un servicio de teleorientación en salud en los términos de la Resolución 1644 de 2026 del Ministerio de Salud y Protección Social. En cada sesión de 20 minutos, un profesional de la salud te da información, educación y consejo sobre tu inquietud, y te indica si necesitas acudir a un servicio de salud.</p>\n<p>En Orienta Salud el orientador <strong>no</strong>:</p>\n<ul>\n<li>hace diagnósticos ni examen físico;</li>\n<li>formula medicamentos ni cambia los que ya tomas;</li>\n<li>ordena exámenes, procedimientos ni remisiones a especialista de tu EPS;</li>\n<li>expide incapacidades, certificados ni constancias médicas.</li>\n</ul>\n<p>La orientación no reemplaza la consulta con tu médico, tu EPS o una IPS. Si el orientador considera que necesitas atención médica, te lo dirá y la app te mostrará opciones de IPS habilitadas para que tú decidas si consultas.</p>\n<p><strong>Orienta Salud no atiende urgencias ni emergencias.</strong> Si tienes dolor en el pecho, dificultad para respirar, desmayo, convulsiones, sangrado abundante, debilidad o adormecimiento de un lado del cuerpo, pensamientos de hacerte daño, o cualquier situación que ponga en riesgo tu vida:</p>\n<ul>\n<li>llama ya a la <strong>Línea de Emergencias 123</strong>, o</li>\n<li>ve al servicio de urgencias más cercano.</li>\n</ul>\n<p>Si durante la sesión el orientador identifica una señal de alarma, terminará la orientación y te indicará que busques atención de urgencias. En ese caso la sesión se cobra solo si ya se había prestado; ver la política de devoluciones.</p>\n<h2 id=\"terminos\">2. Términos y condiciones de uso</h2>\n<p>Última actualización: 14 de diciembre de 2026</p>\n<h3>2.1 Quién presta el servicio</h3>\n<p>Orienta Salud (la &quot;App&quot;) es operada por <strong>Juan Pablo Acosta</strong>, persona natural, identificado con cédula de ciudadanía n.º 76.321.905, con domicilio en la carrera 22 n.º 88-59, barrio Ciudad del Sur, Puerto Tejada (Cauca), Colombia, correo <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a> y teléfono 316 323 7211 (el &quot;Operador&quot;). El Operador no es responsable del impuesto sobre las ventas (IVA).</p>\n<p>Al crear una cuenta y marcar la casilla de aceptación, aceptas estos Términos. La aceptación electrónica tiene la misma validez que una firma, según la Ley 527 de 1999. Si no estás de acuerdo, no uses la App.</p>\n<h3>2.2 Qué es el servicio</h3>\n<ol>\n<li>La App conecta a personas que tienen una inquietud de salud (&quot;Usuarios&quot;) con profesionales de la salud (&quot;Orientadores&quot;) para una sesión de teleorientación por videollamada de hasta 20 minutos.</li>\n<li>La teleorientación consiste en información, educación y consejo en salud. <strong>No es una consulta médica</strong> ni un servicio de telemedicina, y no incluye diagnóstico, formulación, órdenes de exámenes o procedimientos, incapacidades ni certificados.</li>\n<li>La App <strong>no atiende urgencias</strong>. Ante una emergencia, llama al 123 o acude al servicio de urgencias más cercano.</li>\n<li>Cuando el Orientador recomienda atención médica, la App puede mostrar IPS habilitadas para telemedicina o atención presencial. La decisión de consultar es tuya, y el servicio que te preste la IPS se rige por sus propias condiciones y tarifas.</li>\n</ol>\n<h3>2.3 Los Orientadores</h3>\n<ol>\n<li>Todos los Orientadores son profesionales de la salud con título y registro vigente en el Registro Único Nacional del Talento Humano en Salud (ReTHUS). El Operador verifica ese registro antes de activarlos.</li>\n<li>Cada Orientador actúa con autonomía profesional, está sujeto a la ética de su profesión y al secreto profesional, y es responsable del contenido de la orientación que da.</li>\n<li>El Operador responde por la verificación de los Orientadores, por el funcionamiento de la App y por el cumplimiento de estos Términos.</li>\n</ol>\n<h3>2.4 Requisitos para usar la App</h3>\n<ul>\n<li>Ser mayor de 18 años.</li>\n<li>Dar información verdadera en el registro y mantenerla al día.</li>\n<li>Usar la App solo para ti. No puedes pedir orientación en nombre de otra persona sin su autorización.</li>\n<li>Cuidar tu contraseña y el acceso a tu teléfono. Lo que se haga desde tu cuenta se entiende hecho por ti.</li>\n</ul>\n<h3>2.5 Cómo funciona una sesión</h3>\n<ol>\n<li>Describes tu motivo y pagas la sesión.</li>\n<li>La App te asigna el Orientador que elegiste o el primero disponible. Mientras esperas puedes cancelar, y se te devuelve el 100 % del pago.</li>\n<li>La videollamada dura hasta 20 minutos. Las sesiones <strong>no se graban</strong>.</li>\n<li>Al terminar, el Orientador registra un resumen de la orientación que puedes ver en la App, y puedes calificarlo.</li>\n</ol>\n<h3>2.6 Precio y pago</h3>\n<ol>\n<li>Cada sesión cuesta <strong>$35.000 COP</strong>, impuestos incluidos si los hubiera. El precio vigente siempre se muestra antes de pagar.</li>\n<li>El pago se procesa a través de Wompi (Bancolombia). La App no ve ni guarda los datos de tu tarjeta o cuenta bancaria.</li>\n<li>El precio pagado incluye la sesión con el Orientador; la App no cobra cargos adicionales.</li>\n<li>Cancelaciones, retracto y devoluciones: ver la Política de cancelación y devoluciones (sección 5 de este documento).</li>\n</ol>\n<h3>2.7 Conducta esperada</h3>\n<p>No está permitido: insultar, acosar o hacer propuestas inapropiadas a un Orientador o Usuario; grabar la videollamada sin consentimiento de la otra parte; pedir al Orientador fórmulas, incapacidades o certificados; usar la App para fines ilegales; ni intentar dañar, copiar o acceder sin permiso a la App. El Operador puede suspender o cerrar la cuenta de quien incumpla, sin devolución de la sesión en la que ocurrió la falta.</p>\n<h3>2.8 Límites de responsabilidad</h3>\n<ol>\n<li>La orientación es general y se basa en lo que tú cuentas. Si omites o das información falsa, la orientación puede no ser adecuada.</li>\n<li>El Operador no responde por decisiones que tomes sin seguir la recomendación de consultar, ni por la atención que te preste una IPS a la que acudas.</li>\n<li>La App depende de internet, de tu teléfono y de proveedores externos (videollamada, pagos, servidores). Si una falla técnica atribuible a la App impide la sesión, se devuelve el pago o se reprograma, a tu elección.</li>\n<li>Nada en estos Términos limita los derechos que te da la Ley 1480 de 2011 (Estatuto del Consumidor).</li>\n</ol>\n<h3>2.9 Propiedad intelectual</h3>\n<p>El nombre, el logo, el diseño y el código de la App pertenecen al Operador. Puedes usar la App para tu uso personal, sin copiarla, modificarla ni revenderla.</p>\n<h3>2.10 Datos personales</h3>\n<p>Tus datos, incluidos los de salud, se tratan según la Política de tratamiento de datos personales (sección 3) y la autorización que das en el registro (sección 4).</p>\n<h3>2.11 Cambios, quejas y ley aplicable</h3>\n<ol>\n<li>Si cambiamos estos Términos, te avisaremos en la App al menos 15 días antes, y te pediremos aceptarlos de nuevo si el cambio es importante.</li>\n<li>Peticiones, quejas y reclamos: <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a> o el botón &quot;Ayuda&quot; de la App. Respondemos en máximo 15 días hábiles.</li>\n<li>Estos Términos se rigen por la ley colombiana. También puedes acudir a la Superintendencia de Industria y Comercio (SIC) como autoridad de protección al consumidor y de datos personales.</li>\n</ol>\n<h2 id=\"datos\">3. Política de tratamiento de datos personales</h2>\n<p>Esta política cumple la Ley 1581 de 2012 y el Decreto 1377 de 2013, y está publicada en <a href=\"https://orienta-salud-llaves.juanacosta5662.workers.dev/legal\">https://orienta-salud-llaves.juanacosta5662.workers.dev/legal</a>.</p>\n<h3>3.1 Responsable del tratamiento</h3>\n<p>Juan Pablo Acosta, cédula n.º 76.321.905, domicilio en la carrera 22 n.º 88-59, barrio Ciudad del Sur, Puerto Tejada (Cauca), Colombia. Correo para temas de datos: <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a>. Teléfono: 316 323 7211.</p>\n<h3>3.2 Qué datos tratamos</h3>\n<table>\n<thead>\n<tr>\n<th>Tipo de dato</th>\n<th>Ejemplos</th>\n<th>¿Sensible?</th>\n</tr>\n</thead>\n<tbody><tr>\n<td>Identificación y contacto</td>\n<td>Nombre, documento, fecha de nacimiento, correo, celular</td>\n<td>No</td>\n</tr>\n<tr>\n<td>Datos de salud</td>\n<td>Motivo de la solicitud, síntomas que cuentas, resumen de la orientación, recomendación de consultar</td>\n<td><strong>Sí</strong> (art. 5, Ley 1581)</td>\n</tr>\n<tr>\n<td>Datos de pago</td>\n<td>Valor, referencia, estado y medio de pago informados por Wompi (sin número de tarjeta)</td>\n<td>No</td>\n</tr>\n<tr>\n<td>Uso de la App</td>\n<td>Fechas y duración de sesiones, calificaciones, identificador del dispositivo, registros técnicos de errores</td>\n<td>No</td>\n</tr>\n<tr>\n<td>De los Orientadores</td>\n<td>Título, tarjeta profesional, registro ReTHUS, datos bancarios para su pago</td>\n<td>No</td>\n</tr>\n</tbody></table>\n<p>No grabamos el audio ni el video de las sesiones.</p>\n<h3>3.3 Para qué los usamos</h3>\n<ol>\n<li>Crear y administrar tu cuenta.</li>\n<li>Asignarte un Orientador y conectar la videollamada.</li>\n<li>Permitir que el Orientador conozca tu motivo y deje el resumen de la orientación, que tú puedes consultar.</li>\n<li>Cobrar la sesión, hacer devoluciones y llevar la contabilidad.</li>\n<li>Atender peticiones, quejas, reclamos y calificaciones, y controlar la calidad del servicio.</li>\n<li>Mostrarte IPS habilitadas cuando el Orientador recomiende atención médica. <strong>No enviamos tus datos a ninguna IPS</strong> salvo que tú lo pidas.</li>\n<li>Cumplir obligaciones legales y responder a autoridades competentes.</li>\n<li>Con autorización aparte y opcional: enviarte información sobre novedades de la App.</li>\n</ol>\n<p>No vendemos tus datos ni los usamos para publicidad de terceros.</p>\n<h3>3.4 Datos sensibles (salud)</h3>\n<p>Tus datos de salud son sensibles. Por eso:</p>\n<ul>\n<li>Solo se tratan si das tu autorización expresa (sección 4).</li>\n<li><strong>No estás obligado a darla</strong>, pero sin ella no podemos prestarte la orientación, porque el servicio consiste en hablar de tu salud.</li>\n<li>Solo los ven el Orientador asignado a tu sesión y el Operador cuando sea necesario para atender un reclamo o una revisión de calidad. Todos están obligados a guardar confidencialidad.</li>\n</ul>\n<h3>3.5 Niños, niñas y adolescentes</h3>\n<p>La App es solo para mayores de 18 años. Si detectamos una cuenta de un menor, la cerraremos y borraremos sus datos.</p>\n<h3>3.6 Quién más recibe tus datos</h3>\n<p>Usamos proveedores que guardan o procesan datos por cuenta nuestra (encargados). Algunos tienen sus servidores fuera de Colombia, lo cual es una transmisión internacional de datos (art. 26, Ley 1581 y art. 25, Decreto 1377).</p>\n<table>\n<thead>\n<tr>\n<th>Proveedor</th>\n<th>Para qué</th>\n<th>Dónde están los servidores</th>\n</tr>\n</thead>\n<tbody><tr>\n<td>Google (Firebase)</td>\n<td>Cuentas, base de datos, notificaciones</td>\n<td>Estados Unidos y otros países</td>\n</tr>\n<tr>\n<td>Agora</td>\n<td>Videollamada en tiempo real (no guarda grabaciones)</td>\n<td>Estados Unidos y otros países</td>\n</tr>\n<tr>\n<td>Cloudflare</td>\n<td>Servidor que conecta pagos y videollamada</td>\n<td>Red global</td>\n</tr>\n<tr>\n<td>Wompi (Bancolombia)</td>\n<td>Procesar pagos</td>\n<td>Colombia</td>\n</tr>\n</tbody></table>\n<p>Estos proveedores solo pueden usar los datos para prestar su servicio y deben protegerlos con medidas de seguridad equivalentes a las exigidas en Colombia. Al aceptar esta política autorizas expresamente esa transmisión internacional.</p>\n<p>Los Orientadores acceden a tus datos solo durante y para tu sesión, bajo acuerdo de confidencialidad con el Operador.</p>\n<h3>3.7 Tus derechos</h3>\n<p>Como titular tienes derecho a:</p>\n<ol>\n<li>Conocer, actualizar y corregir tus datos.</li>\n<li>Pedir prueba de la autorización que diste.</li>\n<li>Saber para qué se han usado tus datos.</li>\n<li>Revocar la autorización o pedir que se borren tus datos, cuando no exista un deber legal o contractual de conservarlos.</li>\n<li>Acceder gratis a tus datos.</li>\n<li>Presentar quejas ante la Superintendencia de Industria y Comercio (SIC), después de haber hecho tu reclamo ante nosotros.</li>\n</ol>\n<h3>3.8 Cómo ejercerlos</h3>\n<p>Escríbenos a <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a> o usa la opción &quot;Mis datos&quot; de la App, con tu nombre, documento, lo que pides y cómo quieres la respuesta.</p>\n<table>\n<thead>\n<tr>\n<th>Trámite</th>\n<th>Plazo de respuesta</th>\n<th>Prórroga posible</th>\n</tr>\n</thead>\n<tbody><tr>\n<td>Consulta (conocer tus datos)</td>\n<td>10 días hábiles</td>\n<td>5 días hábiles más, con aviso</td>\n</tr>\n<tr>\n<td>Reclamo (corregir, borrar, revocar)</td>\n<td>15 días hábiles</td>\n<td>8 días hábiles más, con aviso</td>\n</tr>\n</tbody></table>\n<p>Si el reclamo está incompleto, te pediremos lo que falta dentro de los 5 días siguientes. Si en 2 meses no lo completas, se entiende desistido.</p>\n<h3>3.9 Cuánto tiempo los guardamos</h3>\n<ul>\n<li>Cuenta y datos de contacto: mientras tengas la cuenta activa.</li>\n<li>Resúmenes de orientación: 15 años después de la última sesión, el mismo plazo que se exige para la historia clínica.</li>\n<li>Datos de pago y contables: 10 años, por obligación tributaria y comercial.</li>\n<li>Al cumplirse el plazo o cuando lo pidas, se borran o anonimizan, salvo que una ley obligue a conservarlos.</li>\n</ul>\n<h3>3.10 Seguridad</h3>\n<p>Usamos conexión cifrada, control de acceso por usuario en la base de datos, cuentas con contraseña, y registros de acceso. Si ocurre un incidente de seguridad que afecte tus datos, te avisaremos y lo reportaremos a la SIC.</p>\n<h3>3.11 Vigencia y cambios</h3>\n<p>Esta política rige desde el 14 de diciembre de 2026. Te avisaremos en la App de cualquier cambio importante antes de aplicarlo.</p>\n<h2 id=\"consentimiento\">4. Autorización de datos y consentimiento informado</h2>\n<p>Al crear tu cuenta aceptas estos textos marcando una casilla para cada uno. Guardamos la fecha, la hora y la versión que aceptaste, como lo exige el artículo 9 de la Ley 1581 de 2012.</p>\n<h3>4.1 Autorización para el tratamiento de datos personales y sensibles (obligatoria)</h3>\n<blockquote>\n<p>Yo, como titular de mis datos, autorizo de manera previa, expresa e informada a Juan Pablo Acosta, c.c. 76.321.905, responsable de Orienta Salud, para tratar mis datos personales, incluidos mis <strong>datos de salud</strong>, con las finalidades descritas en la Política de tratamiento de datos personales, en especial para asignarme un orientador, realizar la sesión, guardar el resumen de la orientación, cobrar y atender mis reclamos.</p>\n<p>Declaro que me informaron que: (i) los datos de salud son sensibles y <strong>no estoy obligado a autorizar su tratamiento</strong>, aunque sin ellos no es posible prestarme el servicio; (ii) mis datos se guardarán en servidores de Google, Agora y Cloudflare ubicados fuera de Colombia, y autorizo esa transmisión internacional; (iii) puedo conocer, corregir, borrar mis datos y revocar esta autorización escribiendo a <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a>; y (iv) la política completa está en <a href=\"https://orienta-salud-llaves.juanacosta5662.workers.dev/legal\">https://orienta-salud-llaves.juanacosta5662.workers.dev/legal</a>.</p>\n</blockquote>\n<p>Texto de la casilla en la app: <em>Autorizo el tratamiento de mis datos personales y de salud según la Política de datos.</em></p>\n<h3>4.2 Consentimiento informado para la teleorientación (obligatorio)</h3>\n<blockquote>\n<p>Entiendo y acepto que:</p>\n<ol>\n<li>Orienta Salud presta <strong>teleorientación en salud</strong>, no consulta médica ni telemedicina. No recibiré diagnóstico, fórmulas, órdenes de exámenes, incapacidades ni certificados.</li>\n<li>La orientación la da un profesional de la salud verificado, por videollamada de hasta 20 minutos, y se basa solo en lo que yo cuente. No hay examen físico.</li>\n<li>La orientación no reemplaza la atención de mi médico, mi EPS o una IPS. Si el orientador me recomienda consultar, la decisión y la responsabilidad de hacerlo son mías.</li>\n<li><strong>Este servicio no atiende emergencias.</strong> Si tengo una emergencia llamaré al 123 o iré a urgencias.</li>\n<li>La videollamada puede fallar por problemas de conexión, y la confidencialidad depende también de que yo esté en un lugar privado.</li>\n<li>La sesión no se graba. El orientador deja un resumen escrito que puedo ver en la app.</li>\n<li>Puedo terminar la sesión cuando quiera.</li>\n</ol>\n</blockquote>\n<p>Texto de la casilla en la app: <em>He leído y acepto el consentimiento informado para la teleorientación.</em></p>\n<h3>4.3 Términos y condiciones (obligatoria)</h3>\n<p>Texto de la casilla en la app: <em>Soy mayor de 18 años y acepto los Términos y condiciones y la Política de cancelación y devoluciones.</em></p>\n<h3>4.4 Comunicaciones (opcional)</h3>\n<p>Texto de la casilla en la app: <em>Quiero recibir novedades de Orienta Salud por correo o notificación.</em> (Se puede usar la app sin marcarla.)</p>\n<h2 id=\"devoluciones\">5. Política de cancelación, retracto y devoluciones</h2>\n<p>La regla general es simple: si la sesión no empezó, te devolvemos el 100 %. Esto también cubre el derecho de retracto del artículo 47 de la Ley 1480 de 2011.</p>\n<h3>5.1 Casos</h3>\n<table>\n<thead>\n<tr>\n<th>Situación</th>\n<th>¿Se devuelve?</th>\n<th>Cómo</th>\n</tr>\n</thead>\n<tbody><tr>\n<td>Cancelas antes de que se asigne un orientador</td>\n<td>Sí, 100 %</td>\n<td>A tu medio de pago</td>\n</tr>\n<tr>\n<td>No hay orientador disponible y cancelas mientras esperas</td>\n<td>Sí, 100 %</td>\n<td>A tu medio de pago</td>\n</tr>\n<tr>\n<td>Cancelas después de asignado, pero antes de que inicie la videollamada</td>\n<td>Sí, 100 %</td>\n<td>A tu medio de pago</td>\n</tr>\n<tr>\n<td>El orientador no se conecta o cancela</td>\n<td>Sí, 100 %</td>\n<td>A tu medio de pago, o nueva sesión sin costo si lo prefieres</td>\n</tr>\n<tr>\n<td>Falla técnica de la App que impide o corta la sesión antes de 10 minutos</td>\n<td>Sí, 100 %</td>\n<td>A tu elección: devolución o nueva sesión</td>\n</tr>\n<tr>\n<td>El orientador detecta una emergencia en los primeros 5 minutos y te remite a urgencias</td>\n<td>Sí, 100 %</td>\n<td>A tu medio de pago</td>\n</tr>\n<tr>\n<td>No te conectas en los 5 minutos siguientes a la asignación</td>\n<td>No</td>\n<td>La sesión se considera prestada</td>\n</tr>\n<tr>\n<td>La sesión ya se realizó (completa o terminada por ti)</td>\n<td>No</td>\n<td>El retracto no aplica a servicios ya prestados con tu acuerdo (art. 47, Ley 1480)</td>\n</tr>\n<tr>\n<td>Se cierra tu cuenta por mala conducta durante la sesión</td>\n<td>No</td>\n<td>Ver Términos, sección 2.7</td>\n</tr>\n</tbody></table>\n<h3>5.2 Plazos</h3>\n<ul>\n<li>Pides la devolución en la App (&quot;Ayuda&quot; → &quot;Pedir devolución&quot;) o en <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a>, hasta 5 días hábiles después del pago.</li>\n<li>Te respondemos en máximo 5 días hábiles.</li>\n<li>Si procede, el dinero se devuelve en máximo <strong>30 días calendario</strong>, al mismo medio de pago. El tiempo en que lo ves reflejado depende de tu banco.</li>\n</ul>\n<h3>5.3 Reversión del pago</h3>\n<p>Si pagaste con tarjeta u otro medio electrónico y fuiste víctima de fraude, la operación no fue solicitada por ti, o el servicio no se prestó, puedes pedir la reversión del pago a tu banco dentro de los 5 días hábiles siguientes a que conociste el problema, según el artículo 51 de la Ley 1480 y el Decreto 587 de 2016. Avísanos también a <a href=\"mailto:juanacosta5662@gmail.com\">juanacosta5662@gmail.com</a>.</p>\n<h3>5.4 Calidad del servicio</h3>\n<p>Si la sesión se prestó pero consideras que la orientación no cumplió lo prometido (por ejemplo, el orientador te formuló o te trató mal), puedes presentar un reclamo por garantía. Lo revisamos y, si tienes razón, te devolvemos el pago o te damos una nueva sesión.</p>\n</main></body></html>";
// ---- FIN TEXTOS LEGALES ----

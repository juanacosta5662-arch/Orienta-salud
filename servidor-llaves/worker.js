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

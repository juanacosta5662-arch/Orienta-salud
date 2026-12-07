/**
 * Servidor de llaves de video de Orienta Salud (Cloudflare Worker).
 *
 * La app le pide una llave (token de Agora) para entrar a la videollamada de una solicitud.
 * El servidor revisa que quien pide esté conectado en Firebase y que sea parte de esa
 * solicitud (el usuario o el orientador asignado) antes de entregar la llave.
 *
 * Variables que se configuran en Cloudflare (Settings > Variables and Secrets):
 *   AGORA_APP_ID           (texto)   App ID de Agora
 *   AGORA_APP_CERTIFICATE  (secreto) Certificado primario de Agora
 *   FIREBASE_PROJECT_ID    (texto)   orienta-salud
 */

const DURACION_LLAVE_SEG = 60 * 60; // 1 hora: cubre la sesión de 20 minutos con margen

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return respuesta(204, null);
    if (request.method !== "POST") return respuesta(405, { error: "Usa POST" });

    try {
      const idToken = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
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
    } catch (e) {
      return respuesta(500, { error: "Error del servidor" });
    }
  },
};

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

// Actualiza la página pública de textos legales dentro de worker.js
// a partir de legal/textos-legales.md (la fuente única de los textos).
// Uso (desde la raíz del repo): npm i --no-save marked@12 && node servidor-llaves/generar-legal.mjs
import { readFileSync, writeFileSync } from "node:fs";
import { marked } from "marked";

const VERSION = "2026-12-14";
const anclas = { "1": "aviso", "2": "terminos", "3": "datos", "4": "consentimiento", "5": "devoluciones" };

const md = readFileSync("legal/textos-legales.md", "utf8");
let cuerpo = marked.parse(md);
cuerpo = cuerpo.replace(/<h2>(\d)\. /g, (_, n) => `<h2 id="${anclas[n]}">${n}. `);

const html = `<!DOCTYPE html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Orienta Salud - Términos, privacidad y devoluciones</title>
<style>body{font-family:system-ui,sans-serif;color:#123;line-height:1.55;margin:0;background:#F4FAF8}
main{max-width:760px;margin:0 auto;padding:24px 18px 60px;background:#fff}
h1{color:#0B6E5F;margin-bottom:4px}h2{color:#0B6E5F;border-top:2px solid #E8F5F1;padding-top:18px;margin-top:32px}
nav a{display:inline-block;margin:4px 10px 4px 0;color:#0B6E5F}
table{border-collapse:collapse;width:100%;font-size:15px}td,th{border:1px solid #cfe3dd;padding:6px 8px;text-align:left;vertical-align:top}
th{background:#E8F5F1}blockquote{margin:0;padding:8px 14px;background:#F4FAF8;border-left:4px solid #0B6E5F}
.v{color:#567;font-size:14px}</style></head>
<body><main><h1>Orienta Salud</h1>
<p class="v">Versión ${VERSION}. Responsable: Juan Pablo Acosta.</p>
<nav><a href="#aviso">Aviso</a><a href="#terminos">Términos</a><a href="#datos">Datos personales</a><a href="#consentimiento">Consentimiento</a><a href="#devoluciones">Devoluciones</a></nav>
${cuerpo}</main></body></html>`;

const INICIO = "// ---- TEXTOS LEGALES (generado por generar-legal.mjs; no editar a mano) ----";
const FIN = "// ---- FIN TEXTOS LEGALES ----";
const bloque = `${INICIO}\nconst VERSION_LEGAL = ${JSON.stringify(VERSION)};\nconst LEGAL_HTML = ${JSON.stringify(html)};\n${FIN}`;
const worker = readFileSync("servidor-llaves/worker.js", "utf8");
const a = worker.indexOf(INICIO);
const b = worker.indexOf(FIN);
const nuevo = a >= 0 && b > a
  ? worker.slice(0, a) + bloque + worker.slice(b + FIN.length)
  : worker.trimEnd() + "\n\n" + bloque + "\n";
writeFileSync("servidor-llaves/worker.js", nuevo);
console.log("Listo:", html.length, "caracteres");

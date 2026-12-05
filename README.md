# Orienta Salud · prototipo Android

App de **orientación en salud virtual** (teleorientación, Res. 1644 de 2026, Colombia).
No es consulta médica: el orientador no diagnostica, no formula ni da órdenes.

Esta primera versión usa **datos simulados**: no hay pagos, videollamadas ni servidor reales.

## Qué se puede probar

**Como usuario** ("Necesito orientación")
1. Alcance del servicio y autorización de datos (Ley 1581).
2. Inicio con el botón "Pedir orientación" ($35.000, 20 min) y el historial.
3. Tema e inquietud, con preguntas de señales de alarma. Si marcas una, va a la pantalla de urgencias (123, línea 106).
4. Confirmar y pagar (pago simulado).
5. Buscando orientador (3,5 s) y orientador asignado.
6. Sesión con video simulado y cuenta regresiva de 20 min (botón para adelantar 5 min).
7. Resumen de orientación; si se recomienda un servicio, botones para IPS aliada o EPS.
8. Calificación con estrellas.

**Como orientador** ("Soy orientador")
1. Activar disponibilidad: a los 5 s llega una solicitud simulada.
2. Aceptar o rechazar en 30 s.
3. Sesión con la inquietud del usuario a la vista.
4. Escribir resumen: avisa si el texto parece diagnóstico o fórmula.
5. Ganancias: $25.000 por sesión (de $35.000; $10.000 para la app).

## Cómo compilar

- Con GitHub: cada cambio en `main` genera el APK en la pestaña *Actions* (artefacto `OrientaSalud-prototipo-apk`).
- Con Android Studio: abrir esta carpeta y pulsar *Run*.

## Técnico

Kotlin + Jetpack Compose, minSdk 26 (Android 8), compileSdk 34.
- `data/DatosSimulados.kt`: precios, orientadores, temas y textos de ejemplo.
- `data/EstadoApp.kt`: navegación y estado en memoria.
- `ui/PantallasUsuario.kt`, `ui/PantallasOrientador.kt`: pantallas.

# Guía: publicar Orienta Salud en Google Play

Para Juan Pablo. Sigue los pasos en orden. Lo técnico (compilar, firmar, páginas legales) ya está hecho; aquí van solo los pasos que necesitan tus manos.

Tiempo total aproximado: 3 a 6 semanas, casi todo esperando el número D-U-N-S y la verificación de Google.

---

## Por qué cuenta de organización

Google solo deja publicar apps de salud con profesionales (telesalud) desde una **cuenta de organización**, y esa cuenta exige un número **D-U-N-S** (un número internacional que identifica a un negocio). La ventaja: las cuentas de organización **no** tienen que hacer la prueba cerrada de 12 personas durante 14 días que Google pide a las cuentas personales nuevas.

---

## Paso 1. Tener tu negocio registrado (1 a 3 días)

El D-U-N-S se le da a un negocio, no a una persona. Tienes dos caminos:

- **Opción A (la más rápida): comerciante persona natural.** Te inscribes en la Cámara de Comercio del Cauca con tu cédula (matrícula mercantil de persona natural) y actualizas el RUT en la DIAN con la actividad económica. El nombre comercial puede ser "Orienta Salud". Los textos legales siguen valiendo porque el responsable sigue siendo Juan Pablo Acosta.
- **Opción B: crear una S.A.S.** Separa tu patrimonio del negocio, pero hay que cambiar el responsable en los textos legales (otra revisión del abogado).

Pregúntale a tu abogado o contador cuál te conviene. Si ya tienes RUT con actividad comercial, puede que no necesites nada más: pregunta primero en el paso 2.

## Paso 2. Pedir el número D-U-N-S, gratis (hasta 15 días hábiles)

1. En Colombia lo asigna **Informa Colombia**: https://www.informacolombia.com/productos-y-soluciones/soluciones-sin-costo/solicita-tu-numero-duns
2. Llena el formulario con los datos **exactamente** como aparecen en la Cámara de Comercio o el RUT: nombre, dirección, teléfono. Google los va a comparar letra por letra.
3. No pagues a nadie por esto. Es gratis y Google advierte que hay intermediarios que cobran.
4. Cuando te llegue el número (9 dígitos), espera unos días a que aparezca en Dun & Bradstreet antes del paso 3.

## Paso 3. Crear la cuenta de desarrollador de organización (25 USD, una sola vez)

1. Entra a https://play.google.com/console/signup con tu correo de Google.
2. Elige **"Una organización o empresa"**.
3. Escribe el D-U-N-S. Revisa que el nombre y la dirección coincidan con lo que muestra.
4. Crea o elige un **perfil de pagos de tipo empresa** con los mismos datos.
5. Pon el correo y el teléfono de contacto (Google los verifica con un código).
6. Paga los 25 USD con tarjeta.
7. Google revisa la cuenta. Puede pedir documentos del negocio (certificado de Cámara de Comercio o RUT). Tarda de unos días a un par de semanas.

## Paso 4. Guardar la llave de subida en GitHub (10 minutos)

Ya creé la llave con la que se firma la app para Google Play. Está en la carpeta del proyecto: `google-play/llave-subida-SECRETA.txt` (y una copia del archivo, `llave-subida-orientasalud.p12`).

1. **Primero, guarda una copia** de esos dos archivos en tu Google Drive o en una USB. No los compartas con nadie.
2. Abre https://github.com/juanacosta5662-arch/orienta-salud/settings/secrets/actions
3. Toca **"New repository secret"** tres veces, una por cada secreto. En cada una copia el **Nombre** y el **Valor** tal como aparecen en `llave-subida-SECRETA.txt`:
   - `LLAVE_SUBIDA_ALIAS`
   - `LLAVE_SUBIDA_CLAVE`
   - `LLAVE_SUBIDA_BASE64` (es una línea muy larga: cópiala completa, sin espacios de más)
4. Toca **"Add secret"** en cada una.

## Paso 5. Volver a publicar el servidor (5 minutos)

El servidor tiene dos páginas nuevas que pide Google: privacidad y borrar cuenta.

1. Abre el archivo `servidor-llaves/worker.js` en GitHub (rama principal, después de que unamos el cambio) y copia todo su contenido.
2. En Cloudflare entra a tu Worker **orienta-salud-llaves** > **Edit code**, borra todo, pega y toca **Deploy**. Igual que en las versiones anteriores; las variables no cambian.
3. Comprueba en el celular que abren:
   - https://orienta-salud-llaves.juanacosta5662.workers.dev/legal
   - https://orienta-salud-llaves.juanacosta5662.workers.dev/borrar-cuenta

## Paso 6. Compilar el archivo para Google Play (10 minutos)

1. Abre https://github.com/juanacosta5662-arch/orienta-salud/actions
2. A la izquierda toca **"Compilar para Google Play"**.
3. Toca **"Run workflow"** > rama **main** > **"Run workflow"**.
4. Espera la marca verde (unos 8 minutos). Si sale roja con "Faltan los secretos", revisa el paso 4.
5. Entra a la ejecución y descarga **OrientaSalud-google-play-aab**. Es un .zip; adentro está `OrientaSalud-v101.aab` (el número sube solo cada vez que lo compilas).

## Paso 7. Crear la app en Play Console (1 hora)

1. En Play Console toca **"Crear app"**.
   - Nombre: `Orienta Salud`
   - Idioma predeterminado: **Español (Latinoamérica) – es-419**
   - App o juego: **App**
   - Gratis o pagada: **Gratis**
   - Marca las declaraciones y toca **Crear app**.
2. **Integridad de la app (firma):** deja que Google administre la firma ("Firma de apps de Play", viene activada). Cuando subas el primer .aab, Google toma la llave de subida.
3. Llena la **ficha de la tienda** y todas las secciones de **Contenido de la app** copiando de `google-play/ficha-tienda.md`. Ahí están los textos, la categoría, la clasificación de contenido, la seguridad de los datos y la declaración de salud.
4. Sube los gráficos de la carpeta del proyecto `google-play/graficos/`.
5. **Capturas de pantalla:** toma de 4 a 6 en tu celular con la app instalada (bienvenida, pedir orientación, elegir orientador, pago, sesión, resumen). Evita que se vean datos reales de pacientes; usa la cuenta de prueba.

## Paso 8. Cuenta para los revisores de Google (10 minutos)

Google necesita entrar a la app para revisarla.

1. Crea un correo nuevo, por ejemplo `revision.orientasalud@gmail.com`.
2. Regístrate con él en la app como **usuario** (no orientador) y acepta los textos legales.
3. Pon ese correo, la contraseña y las instrucciones en **Contenido de la app > Acceso a la app** (el texto está en la ficha).

## Paso 9. Prueba interna (recomendado, 1 a 2 días)

Antes de publicar, prueba la versión de la tienda:

1. **Probar y publicar > Pruebas > Prueba interna > Crear versión**.
2. Sube el .aab del paso 6. Nombre de la versión: `1.0`. Notas: "Primera versión".
3. En **Verificadores**, crea una lista con tu correo y el de otro celular.
4. Abre el enlace de participación en el celular, instala desde Google Play y prueba: registro, pedir orientación, pago, videollamada, resumen, calificación.
5. Mira que nada quede tapado por la barra de arriba o la de abajo del celular (esta versión cambió eso por una exigencia de Android 15/16).

Nota: la versión de Google Play **no** se instala encima del APK de prueba que usabas (tienen firmas distintas). Desinstala la de prueba antes.

## Paso 10. Publicar (revisión de Google: de unos días a 2 semanas)

1. **Probar y publicar > Producción > Crear versión**. Puedes "Promover" la versión de prueba interna.
2. **Países:** solo **Colombia**.
3. Envía a revisión. Las apps de salud se revisan con más cuidado; si Google pide algo, me lo cuentas y lo resolvemos.

---

## Si Google rechaza algo

Copia el correo o la captura del rechazo y pégalo en este hilo. Los motivos más comunes en apps de salud son: falta el aviso de "no es consulta médica" en la descripción (ya está), la política de privacidad no abre (revisa el paso 5) o los revisores no pudieron entrar (revisa el paso 8).

## Pendientes después de publicar

- Cada versión nueva: subir el número de versión es automático; solo corre el paso 6 y sube el .aab.
- Si algún día pierdes la llave de subida, no pasa nada grave: Google deja cambiarla desde Play Console > Integridad de la app.

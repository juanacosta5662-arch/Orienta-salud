# Ficha de Orienta Salud en Google Play

Textos y respuestas para copiar en Play Console. Todo en español (Colombia).

## Detalles de la app (Crecimiento > Presencia en la tienda > Ficha principal)

**Nombre de la app** (máx. 30): `Orienta Salud`

**Descripción breve** (máx. 80):

```
Orientación en salud por videollamada con profesionales de la salud verificados.
```

**Descripción completa** (máx. 4000):

```
Orienta Salud ofrece orientación en salud, no consulta médica. No reemplaza a tu médico ni sirve para emergencias: si tienes una emergencia, llama al 123 o ve a urgencias. Para diagnóstico o tratamiento, consulta siempre a un profesional de la salud en tu EPS o IPS.

¿Tienes una duda de salud y no sabes si debes ir al médico? Con Orienta Salud hablas por videollamada, en minutos, con un profesional de la salud verificado que te escucha, te explica y te dice qué hacer y a dónde acudir.

CÓMO FUNCIONA
1. Cuenta tu inquietud en pocas palabras.
2. Elige un orientador de la lista o deja que te asignemos el primero disponible.
3. Paga la sesión de forma segura con Wompi (tarjeta, PSE, Nequi y otros medios).
4. Habla por videollamada hasta 20 minutos.
5. Recibe en la app un resumen escrito de la orientación y califica la sesión.

QUIÉNES TE ORIENTAN
Solo profesionales de la salud (medicina, enfermería, psicología, nutrición, fisioterapia y otras profesiones) con título y registro vigente en el ReTHUS. Revisamos los documentos de cada orientador antes de activarlo y repetimos la verificación cada año.

QUÉ RECIBES
- Información y educación clara sobre tu inquietud de salud.
- Consejos de autocuidado.
- Señales de alarma a las que debes estar atento.
- Recomendación de si necesitas consultar y a qué tipo de servicio acudir.

QUÉ NO HACE ORIENTA SALUD
Es un servicio de teleorientación (Resolución 1644 de 2026 del Ministerio de Salud). El orientador no hace diagnósticos, no formula medicamentos, no ordena exámenes y no expide incapacidades ni certificados. La app no es un dispositivo médico.

PRECIO CLARO
Cada sesión de 20 minutos cuesta $35.000 COP. Ves el precio antes de pagar. Si cancelas antes de que empiece la videollamada, te devolvemos el 100 %.

TU PRIVACIDAD
Las videollamadas no se graban. Tus datos de salud solo los ven tu orientador y el responsable del servicio, y se tratan según la Ley 1581 de 2012. Puedes pedir que se borre tu cuenta cuando quieras.

¿ERES PROFESIONAL DE LA SALUD?
Regístrate como orientador, sube tus documentos y, cuando los verifiquemos, empieza a recibir solicitudes desde tu celular.

Solo para mayores de 18 años. Servicio disponible en Colombia.
```

**Correo de contacto:** `juanacosta5662@gmail.com`
**Sitio web:** `https://orienta-salud-llaves.juanacosta5662.workers.dev/legal`

**Gráficos** (están en la carpeta del proyecto `google-play/graficos/`):
- Ícono 512 x 512: `icono-512.png`
- Gráfico de funciones 1024 x 500: `grafico-funciones-1024x500.png`
- Capturas de pantalla del teléfono: mínimo 2, máximo 8. Tómalas tú en el celular (ver la guía).

## Configuración de la tienda (Crecimiento > Presencia en la tienda > Configuración de la tienda)

- Tipo: **App**
- Categoría: **Medicina** (Medical)
- Etiquetas: Telesalud, Salud, Bienestar (las que Google ofrezca parecidas)

## Contenido de la app (Política > Contenido de la app)

| Sección | Respuesta |
|---|---|
| Política de privacidad | `https://orienta-salud-llaves.juanacosta5662.workers.dev/legal` |
| Acceso a la app | "Todas o algunas funciones están restringidas". Agregar la cuenta de prueba para revisores (ver abajo). |
| Anuncios | No, la app no tiene anuncios. |
| Clasificación de contenido | Ver cuestionario abajo. |
| Público objetivo | Solo **18 años o más**. No atrae a niños. |
| Seguridad de los datos | Ver tabla abajo. |
| Apps gubernamentales | No. |
| Funciones financieras | "Mi app no ofrece funciones financieras" (el pago de la sesión no es un producto financiero). |
| Apps de salud | Marcar las funciones de salud (ver abajo). |
| Eliminación de cuentas | `https://orienta-salud-llaves.juanacosta5662.workers.dev/borrar-cuenta` |
| Noticias | No es app de noticias. |

### Acceso a la app (para los revisores de Google)

Crea en la app una cuenta de usuario solo para Google, por ejemplo `revision.orientasalud@gmail.com`, y escribe en Play Console:

```
Nombre: Cuenta de revisión
Usuario: (el correo de la cuenta de prueba)
Contraseña: (su contraseña)
Instrucciones: Abra la app, toque "Ingresar" y use estos datos. Para pedir una orientación toque "Pedir orientación", escriba una inquietud y elija "El primero disponible". El pago de $35.000 COP se hace en Wompi y es real; no es necesario pagar para revisar la app. La videollamada solo ocurre cuando un orientador verificado acepta la solicitud. Si necesitan probar una sesión completa, escriban a juanacosta5662@gmail.com y coordinamos un orientador.
```

### Cuestionario de clasificación de contenido (IARC)

- Correo: `juanacosta5662@gmail.com`
- Categoría: **Todos los demás tipos de apps** (All Other App Types)
- Violencia, sexo, lenguaje soez, drogas, apuestas, terror: **No** a todo.
- ¿Los usuarios pueden interactuar o intercambiar contenido? **Sí** (videollamada con el orientador).
- ¿Comparte la ubicación del usuario? **No**.
- ¿Permite comprar productos digitales? **No** (se paga una sesión con una persona, no un producto digital).
- ¿Es un navegador web o motor de búsqueda? **No**.

Resultado esperado: apta para todo público con el aviso "Los usuarios interactúan". Igual la app queda marcada como solo para mayores de 18 en "Público objetivo".

### Seguridad de los datos

Preguntas generales:
- ¿Recopila o comparte datos? **Sí**.
- ¿Todos los datos se cifran en tránsito? **Sí**.
- ¿Los usuarios pueden pedir que se borren sus datos? **Sí** (y pegar la URL de /borrar-cuenta).
- ¿Se comparten datos con terceros? **No** (Firebase, Agora, Cloudflare y Wompi son proveedores que procesan por cuenta nuestra; Google no lo cuenta como "compartir").

Datos que se **recopilan** (ninguno se usa para publicidad ni se vende):

| Tipo de dato en Play Console | ¿Obligatorio? | Para qué |
|---|---|---|
| Información personal > Nombre | Obligatorio | Funcionalidad de la app, Administración de la cuenta |
| Información personal > Dirección de correo | Obligatorio | Funcionalidad, Administración de la cuenta |
| Información personal > Número de teléfono | Obligatorio | Funcionalidad, Administración de la cuenta |
| Información personal > Otra información (documento de identidad, tarjeta profesional) | Obligatorio | Funcionalidad, Prevención de fraudes y seguridad |
| Información financiera > Historial de compras | Obligatorio | Funcionalidad (cobro y devoluciones) |
| Información financiera > Otra información financiera (cuenta bancaria de los orientadores) | Opcional (solo orientadores) | Funcionalidad (pago a orientadores) |
| Salud y actividad física > Información de salud | Obligatorio | Funcionalidad (motivo de la consulta y resumen) |
| Fotos y videos > Fotos | Opcional (solo orientadores) | Funcionalidad, Prevención de fraudes (documentos) |
| Fotos y videos > Videos | Obligatorio | Funcionalidad. Marcar **"se procesa de forma efímera"** (la videollamada no se graba). |
| Audio > Grabaciones de voz o sonido | Obligatorio | Funcionalidad. Marcar **"se procesa de forma efímera"**. |
| Actividad en la app > Otro contenido generado por el usuario (calificaciones) | Opcional | Funcionalidad |
| Actividad en la app > Interacciones con la app | Obligatorio | Funcionalidad (historial de sesiones) |
| Identificadores de dispositivo u otros | Obligatorio | Funcionalidad (conexión de la videollamada) |

### Declaración de apps de salud

Marcar solo lo que aplica:
- **Servicios y gestión de atención médica** > telesalud / conexión con profesionales de la salud (la opción que Google llame parecida).
- No marcar: dispositivo médico, investigación con personas, Health Connect, seguimiento de actividad física.
- Si pregunta por un documento regulatorio: no es dispositivo médico; es teleorientación según la Resolución 1644 de 2026 del Ministerio de Salud de Colombia.

## Precio y países

- Precio de la app: **Gratis** (el cobro de las sesiones se hace con Wompi; Google lo permite porque son servicios de salud y sesiones 1 a 1 que no se graban).
- Países: **solo Colombia**.

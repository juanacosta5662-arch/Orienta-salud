package co.orientasalud.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.orientasalud.app.data.DURACION_SESION_SEG
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.PRECIO_SESION
import co.orientasalud.app.data.Pantalla
import co.orientasalud.app.data.metodosDePago
import co.orientasalud.app.data.pesos
import co.orientasalud.app.data.senalesDeAlarma
import co.orientasalud.app.data.temas
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Bienvenida (U1)

@Composable
fun PantallaBienvenida(estado: EstadoApp) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(VerdeVivo, Verde, AzulPetroleo)))
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.08f), radius = size.width * 0.55f, center = Offset(size.width * 0.95f, size.height * 0.12f))
                drawCircle(Color.White.copy(alpha = 0.06f), radius = size.width * 0.4f, center = Offset(size.width * 0.05f, size.height * 0.62f))
                drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.25f, center = Offset(size.width * 0.8f, size.height * 0.9f))
            }
            .statusBarsPadding()
            .padding(28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.padding(top = 60.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar("+", tamano = 64, fondo = Color.White, texto = Verde)
            Text("Orienta Salud", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(
                "Habla con un profesional de la salud en minutos. Orientación virtual de 20 minutos, sin salir de casa.",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 17.sp,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BotonPrincipal("Necesito orientación", color = Color.White.copy(alpha = 0.18f)) {
                estado.entrarComoUsuario()
            }
            BotonPrincipal("Soy orientador", color = VerdeOscuro) {
                estado.ir(Pantalla.InicioOrientador)
            }
            Text(
                "Prototipo v0.2 con datos simulados. No hay pagos ni videollamadas reales.",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ---------------------------------------------------------------- Alcance y datos (U2)

@Composable
fun PantallaAlcance(estado: EstadoApp) {
    var alcance by remember { mutableStateOf(false) }
    var datos by remember { mutableStateOf(false) }
    PantallaBase(
        titulo = "Antes de empezar",
        alVolver = { estado.atras() },
        abajo = {
            BotonPrincipal("Acepto y continúo", habilitado = alcance && datos) {
                estado.aceptoAlcance = true
                estado.ir(Pantalla.InicioUsuario)
            }
        },
    ) {
        Text(
            "Esto es orientación en salud, no una consulta médica",
            fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        Tarjeta(fondo = VerdeClaro) {
            Text("Lo que sí recibes", fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
            Text("Información sobre hábitos, síntomas y autocuidado, revisión de señales de alarma y una recomendación de a qué servicio de salud acudir.")
        }
        Tarjeta {
            Text("Lo que no recibes", fontWeight = FontWeight.SemiBold)
            Text("Diagnóstico, fórmulas de medicamentos, órdenes de exámenes, incapacidades ni certificados.")
        }
        Tarjeta(fondo = RojoClaro) {
            Text("En una emergencia no uses la app: llama al 123 o ve a urgencias.", color = Rojo, fontWeight = FontWeight.SemiBold)
        }
        FilaCasilla("Entiendo y acepto el alcance del servicio de orientación.", alcance) { alcance = it }
        FilaCasilla("Autorizo el tratamiento de mis datos sensibles de salud (Ley 1581 de 2012).", datos) { datos = it }
    }
}

@Composable
fun FilaCasilla(texto: String, marcado: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = marcado, role = Role.Checkbox, onValueChange = alCambiar),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = marcado, onCheckedChange = null)
        Spacer(Modifier.size(10.dp))
        Text(texto, fontSize = 15.sp)
    }
}

// ---------------------------------------------------------------- Inicio del usuario (U3)

@Composable
fun AvisoTemporal(estado: EstadoApp) {
    val aviso = estado.aviso ?: return
    LaunchedEffect(aviso) {
        delay(3500)
        estado.aviso = null
    }
    Tarjeta(fondo = VerdeOscuro) { Text(aviso, color = Color.White) }
}

@Composable
fun PantallaInicioUsuario(estado: EstadoApp) {
    PantallaBase(
        titulo = "Orienta Salud",
        alVolver = { estado.atras() },
        acciones = {
            TextButton(onClick = { estado.ir(Pantalla.InicioOrientador) }) { Text("Modo orientador", color = Color.White) }
        },
    ) {
        AvisoTemporal(estado)
        Text("Hola, ¿en qué te podemos orientar hoy?", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Tarjeta(fondo = Verde) {
            Text("Habla con un profesional de la salud", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Videollamada de 20 minutos · " + pesos(PRECIO_SESION), color = Color.White.copy(alpha = 0.9f))
            Separador(6)
            BotonPrincipal("Pedir orientación", color = VerdeOscuro) { estado.nuevaOrientacion() }
        }
        Tarjeta {
            Text("Cómo funciona", fontWeight = FontWeight.SemiBold)
            Vineta("Cuéntanos tu inquietud y paga la sesión.")
            Vineta("Te asignamos el orientador disponible más cercano a tu tema.")
            Vineta("Hablan 20 minutos por video y recibes un resumen escrito.")
        }
        Etiqueta("Mis orientaciones")
        if (estado.historialUsuario.isEmpty()) {
            Text("Aún no tienes sesiones. Cuando termines una, verás aquí su resumen.", color = Gris)
        } else {
            estado.historialUsuario.forEach { s ->
                Box(Modifier.clickable { estado.verResumen(s) }) {
                    Tarjeta {
                        Text(s.tema, fontWeight = FontWeight.SemiBold)
                        Text(s.fecha + " · " + s.orientador.nombre, color = Gris, fontSize = 14.sp)
                        if (s.calificacion > 0) Text("★".repeat(s.calificacion), color = Ambar)
                    }
                }
            }
        }
        Tarjeta(fondo = RojoClaro) {
            Text("¿Es una emergencia? Llama al 123.", color = Rojo, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------- Tema e inquietud (U4)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaTema(estado: EstadoApp) {
    val marcadas = remember { mutableStateListOf<String>() }
    val listo = estado.temaElegido != null && estado.inquietud.isNotBlank()
    PantallaBase(
        titulo = "Nueva orientación",
        alVolver = { estado.atras() },
        abajo = {
            if (marcadas.isNotEmpty()) {
                BotonPrincipal("Sí, tengo alguno", color = Rojo) { estado.ir(Pantalla.Alarma) }
            } else {
                BotonPrincipal("No tengo ninguno, continuar", habilitado = listo) {
                    estado.ir(Pantalla.Pago)
                }
            }
        },
    ) {
        Etiqueta("Paso 1 de 2")
        Text("¿Sobre qué tema quieres orientación?", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            temas.forEach { t ->
                FilterChip(
                    selected = estado.temaElegido == t,
                    onClick = { estado.temaElegido = t },
                    label = { Text(t) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Verde,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }
        Text("Cuéntanos tu inquietud", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = estado.inquietud,
            onValueChange = { estado.inquietud = it },
            placeholder = { Text("Ej.: Llevo dos semanas durmiendo mal y me despierto cansada. ¿Qué hábitos me pueden ayudar?") },
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
        )
        Tarjeta(fondo = AmbarClaro) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = Ambar)
                Spacer(Modifier.size(8.dp))
                Text("¿Tienes ahora alguno de estos síntomas?", fontWeight = FontWeight.SemiBold)
            }
            senalesDeAlarma.forEach { s ->
                FilaCasilla(s, s in marcadas) { si -> if (si) marcadas.add(s) else marcadas.remove(s) }
            }
        }
    }
}

// ---------------------------------------------------------------- Señal de alarma (U4b)

@Composable
fun PantallaAlarma(estado: EstadoApp) {
    val contexto = LocalContext.current
    fun llamar(numero: String) {
        contexto.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$numero")))
    }
    PantallaBase(titulo = "Señal de alarma", alVolver = { estado.atras() }) {
        Tarjeta(fondo = RojoClaro) {
            Text("Esto necesita atención de urgencias", color = Rojo, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Por lo que marcaste, una orientación virtual no es suficiente. Llama ya a la línea de emergencias o ve al servicio de urgencias más cercano. No se te cobrará nada.")
        }
        BotonPrincipal("Llamar al 123", color = Rojo) { llamar("123") }
        BotonSecundario("Ver urgencias cercanas") {
            contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=urgencias")))
        }
        Tarjeta {
            Text("Si piensas en hacerte daño", fontWeight = FontWeight.SemiBold)
            Text("Habla ahora con alguien: Línea 106 o línea 192, opción 4. Es gratis y confidencial.")
            TextButton(onClick = { llamar("106") }) { Text("Llamar a la línea 106") }
        }
        TextButton(onClick = { estado.ir(Pantalla.InicioUsuario) }, modifier = Modifier.fillMaxWidth()) {
            Text("Me equivoqué, volver al inicio")
        }
    }
}

// ---------------------------------------------------------------- Confirmar y pagar (U5)

@Composable
fun PantallaPago(estado: EstadoApp) {
    var pagando by remember { mutableStateOf(false) }
    if (pagando) {
        LaunchedEffect(Unit) {
            delay(1500)
            estado.ir(Pantalla.Buscando)
        }
    }
    PantallaBase(
        titulo = "Confirmar y pagar",
        alVolver = { estado.atras() },
        abajo = {
            if (pagando) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Procesando pago simulado…", color = Gris)
            } else {
                BotonPrincipal("Pagar " + pesos(PRECIO_SESION)) { pagando = true }
            }
        },
    ) {
        Etiqueta("Paso 2 de 2")
        Tarjeta {
            Text("Sesión de orientación", fontWeight = FontWeight.SemiBold)
            FilaValor("Tema", estado.temaElegido ?: "")
            FilaValor("Duración", "20 minutos por video")
            FilaValor("Total", pesos(PRECIO_SESION), resaltado = true)
        }
        Text("Método de pago", fontWeight = FontWeight.SemiBold)
        Tarjeta {
            metodosDePago.forEach { m ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = estado.metodoPago == m, role = Role.RadioButton) { estado.metodoPago = m },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = estado.metodoPago == m, onClick = null)
                    Spacer(Modifier.size(10.dp))
                    Text(m)
                }
            }
        }
        Text(
            "Si no encontramos orientador o cancelas antes de que te asignen uno, te devolvemos el dinero.",
            color = Gris, fontSize = 14.sp,
        )
        AvisoPrototipo("el pago es simulado, no se cobra nada.")
    }
}

@Composable
fun FilaValor(etiqueta: String, valor: String, resaltado: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(etiqueta, color = Gris)
        Text(
            valor,
            fontWeight = if (resaltado) FontWeight.Bold else FontWeight.Normal,
            fontSize = if (resaltado) 18.sp else 15.sp,
        )
    }
}

// ---------------------------------------------------------------- Buscando orientador (U6)

@Composable
fun PantallaBuscando(estado: EstadoApp) {
    LaunchedEffect(Unit) {
        delay(3500)
        estado.asignarOrientador()
    }
    PantallaBase(
        titulo = "Buscando orientador",
        abajo = { BotonSecundario("Cancelar búsqueda") { estado.cancelarBusqueda() } },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CircularProgressIndicator(Modifier.size(72.dp), strokeWidth = 6.dp)
            Text("Buscando un profesional disponible…", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text("Tema: " + (estado.temaElegido ?: ""), color = Gris)
            Text("Suele tardar menos de 2 minutos.", color = Gris)
        }
    }
}

// ---------------------------------------------------------------- Orientador asignado (U7)

@Composable
fun PantallaAsignado(estado: EstadoApp) {
    val o = estado.orientadorAsignado ?: return
    PantallaBase(
        titulo = "Orientador asignado",
        abajo = { BotonPrincipal("Entrar a la videollamada") { estado.ir(Pantalla.Sesion) } },
    ) {
        Tarjeta(fondo = VerdeClaro) {
            Text("¡Listo! Te va a orientar:", color = VerdeOscuro, fontWeight = FontWeight.SemiBold)
        }
        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(o.iniciales, tamano = 64)
                Spacer(Modifier.size(14.dp))
                Column {
                    Text(o.nombre, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(o.profesion, color = Gris)
                    Text("★ " + o.calificacion + " · " + o.sesiones + " sesiones", color = Ambar)
                }
            }
            FilaValor("Tarjeta profesional", o.tarjetaProfesional)
            FilaValor("Verificado en ReTHUS", "Sí")
        }
        Text(
            "Busca un lugar tranquilo y con buena señal. La sesión dura 20 minutos.",
            color = Gris,
        )
    }
}

// ---------------------------------------------------------------- Sesión (U8)

@Composable
fun VideoSimulado(iniciales: String, nombre: String, segundosRestantes: Int) {
    val min = segundosRestantes / 60
    val seg = segundosRestantes % 60
    Box(
        Modifier
            .fillMaxWidth()
            .height(380.dp)
            .background(Color(0xFF1E2A27), RoundedCornerShape(22.dp)),
    ) {
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Avatar(iniciales, tamano = 96)
            Text(nombre, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Video simulado", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        }
        Text(
            "%02d:%02d".format(min, seg),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .background(
                    if (segundosRestantes <= 120) Rojo else Color.Black.copy(alpha = 0.4f),
                    RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .size(width = 84.dp, height = 112.dp)
                .background(Color(0xFF3B4A46), RoundedCornerShape(12.dp))
                .border(2.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) { Text("Tú", color = Color.White) }
    }
}

@Composable
fun ControlesLlamada(alColgar: () -> Unit) {
    var mic by remember { mutableStateOf(true) }
    var cam by remember { mutableStateOf(true) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) { BotonSecundario(if (mic) "Silenciar" else "Activar mic") { mic = !mic } }
        Box(Modifier.weight(1f)) { BotonSecundario(if (cam) "Apagar cámara" else "Encender") { cam = !cam } }
    }
    BotonPrincipal("Terminar sesión", color = Rojo, alTocar = alColgar)
}

/** Cuenta regresiva de la sesión. El botón "Adelantar" existe solo para probar el prototipo. */
@Composable
fun rememberCuentaRegresiva(): Pair<Int, () -> Unit> {
    var restantes by remember { mutableIntStateOf(DURACION_SESION_SEG) }
    LaunchedEffect(Unit) {
        while (restantes > 0) {
            delay(1000)
            restantes--
        }
    }
    return restantes to { restantes = maxOf(0, restantes - 5 * 60) }
}

@Composable
fun PantallaSesion(estado: EstadoApp) {
    val o = estado.orientadorAsignado ?: return
    val (restantes, adelantar) = rememberCuentaRegresiva()
    val minutos = maxOf(1, (DURACION_SESION_SEG - restantes + 59) / 60)
    LaunchedEffect(restantes) {
        if (restantes == 0) estado.terminarSesionUsuario(20)
    }
    PantallaBase(titulo = "Sesión de orientación") {
        VideoSimulado(o.iniciales, o.nombre, restantes)
        if (restantes <= 120) {
            Tarjeta(fondo = AmbarClaro) { Text("Quedan menos de 2 minutos de sesión.") }
        }
        ControlesLlamada { estado.terminarSesionUsuario(minutos) }
        TextButton(onClick = adelantar, modifier = Modifier.fillMaxWidth()) {
            Text("Prototipo: adelantar 5 minutos")
        }
    }
}

// ---------------------------------------------------------------- Resumen (U9)

@Composable
fun PantallaResumen(estado: EstadoApp) {
    val s = estado.sesionActual ?: return
    var avisoIps by remember { mutableStateOf<String?>(null) }
    val yaCalificada = s.calificacion > 0
    PantallaBase(
        titulo = "Resumen de orientación",
        alVolver = if (yaCalificada) ({ estado.atras(); Unit }) else null,
        abajo = {
            if (!yaCalificada) BotonPrincipal("Calificar la sesión") { estado.ir(Pantalla.Calificar) }
        },
    ) {
        Text(s.fecha + " · " + s.orientador.nombre, color = Gris)
        Tarjeta {
            Etiqueta("Tema")
            Text(s.tema, fontWeight = FontWeight.SemiBold)
        }
        Tarjeta {
            Etiqueta("Orientación dada")
            s.orientacion.forEach { Vineta(it) }
        }
        Tarjeta {
            Etiqueta("Señales de alerta revisadas")
            Text("Ninguna presente")
        }
        Tarjeta {
            Etiqueta("Servicio recomendado")
            Text(s.servicioRecomendado, fontWeight = FontWeight.SemiBold)
        }
        if (s.servicioRecomendado != "Ninguno") {
            Tarjeta(fondo = VerdeClaro) {
                Text("Te recomendamos atención profesional. Puedes pedir cita en tu EPS o hacer una teleconsulta con nuestra IPS aliada.")
                BotonPrincipal("Pedir teleconsulta con IPS aliada") {
                    avisoIps = "Aquí se abriría la IPS aliada con tu autorización para compartir este resumen."
                }
                BotonSecundario("Cómo pedir cita en mi EPS") {
                    avisoIps = "Aquí se mostrarían los pasos para pedir cita en tu EPS."
                }
                Text(
                    "La IPS hace su propia consulta y cobro. Solo le compartimos este resumen si lo autorizas.",
                    fontSize = 13.sp, color = Gris,
                )
            }
        }
        avisoIps?.let { AvisoPrototipo(it) }
        Text(
            "Este resumen es orientación en salud. No es un diagnóstico ni una fórmula médica.",
            fontSize = 13.sp, color = Gris,
        )
    }
}

// ---------------------------------------------------------------- Calificar (U10)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaCalificar(estado: EstadoApp) {
    val o = estado.sesionActual?.orientador ?: return
    var estrellas by remember { mutableIntStateOf(0) }
    var comentario by remember { mutableStateOf("") }
    val etiquetas = remember { mutableStateListOf<String>() }
    PantallaBase(
        titulo = "Calificar",
        abajo = {
            BotonPrincipal("Enviar calificación", habilitado = estrellas > 0) { estado.enviarCalificacion(estrellas) }
        },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Avatar(o.iniciales, tamano = 80)
            Text("¿Cómo te fue con " + o.nombre + "?", fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Row {
                (1..5).forEach { i ->
                    IconButton(onClick = { estrellas = i }) {
                        Icon(
                            if (i <= estrellas) Icons.Filled.Star else Icons.Outlined.Star,
                            contentDescription = "$i estrellas",
                            tint = if (i <= estrellas) Color(0xFFE0A100) else Color(0xFFC9CFCC),
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Explicó claro", "Puntual", "Amable", "Me ayudó").forEach { e ->
                FilterChip(
                    selected = e in etiquetas,
                    onClick = { if (e in etiquetas) etiquetas.remove(e) else etiquetas.add(e) },
                    label = { Text(e) },
                )
            }
        }
        OutlinedTextField(
            value = comentario,
            onValueChange = { comentario = it },
            label = { Text("Comentario (opcional)") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

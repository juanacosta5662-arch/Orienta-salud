package co.orientasalud.app.ui

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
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
import co.orientasalud.app.data.Legal
import co.orientasalud.app.data.Orientador
import co.orientasalud.app.data.PRECIO_SESION
import co.orientasalud.app.data.Pantalla
import co.orientasalud.app.data.mediosDePago
import co.orientasalud.app.data.pesos
import co.orientasalud.app.data.senalesDeAlarma
import co.orientasalud.app.data.temas
import kotlinx.coroutines.delay
import java.util.Date

// ---------------------------------------------------------------- Alcance y datos (U2)

@Composable
fun PantallaAlcance(estado: EstadoApp) {
    val esOrientador = estado.perfil?.esOrientador == true
    var aceptacion by remember { mutableStateOf(aceptacionVacia) }
    PantallaBase(
        titulo = "Antes de empezar",
        acciones = { BotonSalir(estado) },
        abajo = {
            if (estado.ocupado) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            } else {
                BotonPrincipal("Acepto y continúo", habilitado = aceptacion.completa(esOrientador)) {
                    estado.aceptarAlcance(aceptacion)
                }
            }
        },
    ) {
        if (estado.perfil?.legalVersion?.isNotBlank() == true) {
            Tarjeta(fondo = AmbarClaro) {
                Text("Actualizamos nuestros textos legales. Léelos y acéptalos de nuevo para seguir usando la app.")
            }
        }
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
        MensajeErrorSimple(estado)
        CasillasLegales(esOrientador, aceptacion) { aceptacion = it }
    }
}

@Composable
private fun MensajeErrorSimple(estado: EstadoApp) {
    val e = estado.error ?: return
    Text(e, color = Rojo)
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
        acciones = {
            BotonLegal(estado)
            BotonSalir(estado)
        },
    ) {
        AvisoTemporal(estado)
        Text("Hola, " + (estado.perfil?.nombre?.substringBefore(" ") ?: "") + ". ¿En qué te podemos orientar hoy?", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Tarjeta(fondo = Verde) {
            Text("Habla con un profesional de la salud", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("Videollamada de 20 minutos · " + pesos(PRECIO_SESION), color = Color.White.copy(alpha = 0.9f))
            Separador(6)
            BotonPrincipal("Pedir orientación", color = VerdeOscuro) { estado.nuevaOrientacion() }
        }
        Tarjeta {
            Text("Cómo funciona", fontWeight = FontWeight.SemiBold)
            Vineta("Cuéntanos tu inquietud y paga la sesión.")
            Vineta("Elige un orientador de la lista o deja que te asignemos el primero disponible.")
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
                        Text(s.fecha + " · " + s.orientadorNombre, color = Gris, fontSize = 14.sp)
                        if (s.calificacion > 0) Text("★".repeat(s.calificacion), color = Ambar)
                    }
                }
            }
        }
        if (estado.perfil?.esAdmin == true) {
            BotonSecundario("Validar orientadores (administrador)") { estado.abrirAdmin() }
            BotonSecundario("Pagos a orientadores (administrador)") { estado.abrirPagosAdmin() }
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
                    estado.ir(Pantalla.ElegirOrientador)
                }
            }
        },
    ) {
        Etiqueta("Paso 1 de 3")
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

// ---------------------------------------------------------------- Elegir orientador (nuevo en v0.5)

@Composable
fun PantallaElegirOrientador(estado: EstadoApp) {
    // Se revisa cada 20 s quién sigue conectado (cada orientador avisa una vez por minuto).
    var ahora by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            ahora = Date()
        }
    }
    val libres = estado.orientadoresConectados
        .filter { it.libreAhora(ahora) }
        .sortedWith(compareByDescending<Orientador> { it.promedio }.thenByDescending { it.sesiones })
    val cambiando = estado.solicitudActiva?.estado == co.orientasalud.app.data.EstadoSolicitud.BUSCANDO
    val rechazo = estado.solicitudActiva?.rechazadaPor.orEmpty()
    // null = "el primero disponible"
    var elegido by remember { mutableStateOf(estado.orientadorElegido?.uid) }
    val elegidoLibre = libres.firstOrNull { it.uid == elegido }
    PantallaBase(
        titulo = if (cambiando) "Elegir otro orientador" else "Elegir orientador",
        alVolver = { estado.atras() },
        abajo = {
            BotonPrincipal(
                when {
                    elegidoLibre != null -> "Continuar con " + elegidoLibre.nombre.substringBefore(" ")
                    else -> "Continuar con el primero disponible"
                },
            ) { estado.confirmarOrientador(elegidoLibre) }
        },
    ) {
        if (!cambiando) Etiqueta("Paso 2 de 3")
        Text("¿Con quién quieres hablar?", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Todos son profesionales de la salud con tarjeta profesional.", color = Gris)

        TarjetaOpcionOrientador(
            marcada = elegido == null,
            alTocar = { elegido = null },
        ) {
            Text("⚡", fontSize = 30.sp)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("El primero disponible", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Lo más rápido: tu solicitud les llega a todos y la toma el primero que acepte.", color = Gris, fontSize = 14.sp)
            }
        }

        Etiqueta("Conectados ahora (" + libres.size + ")")
        if (libres.isEmpty()) {
            Text(
                "En este momento no hay orientadores conectados. Puedes seguir con \"El primero disponible\" y esperar a que alguno se conecte.",
                color = Gris,
            )
        }
        libres.forEach { o ->
            val noPudo = o.uid in rechazo
            TarjetaOpcionOrientador(
                marcada = elegido == o.uid,
                habilitada = !noPudo,
                alTocar = { elegido = o.uid },
            ) {
                Avatar(o.iniciales, tamano = 52)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(o.nombre, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(o.profesion, color = Gris)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(o.textoCalificacion, color = Ambar, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("  ·  " + o.sesiones + if (o.sesiones == 1) " sesión" else " sesiones", color = Gris, fontSize = 14.sp)
                    }
                    if (o.tarjeta.isNotBlank()) Text("T.P. " + o.tarjeta, color = Gris, fontSize = 13.sp)
                    if (noPudo) Text("No pudo atender tu solicitud", color = Rojo, fontSize = 13.sp)
                }
            }
        }
        Text(
            "Si eliges a alguien y no puede atenderte, podrás elegir a otro o pasar al primero disponible sin pagar de nuevo.",
            color = Gris, fontSize = 14.sp,
        )
    }
}

@Composable
private fun TarjetaOpcionOrientador(
    marcada: Boolean,
    habilitada: Boolean = true,
    alTocar: () -> Unit,
    contenido: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .border(
                width = if (marcada) 2.dp else 0.dp,
                color = if (marcada) Verde else Color.Transparent,
                shape = RoundedCornerShape(18.dp),
            )
            .selectable(selected = marcada, enabled = habilitada, role = Role.RadioButton, onClick = alTocar),
    ) {
        Tarjeta(fondo = if (marcada) VerdeClaro else Color.White) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                contenido()
                RadioButton(selected = marcada, onClick = null, enabled = habilitada)
            }
        }
    }
}

// ---------------------------------------------------------------- Confirmar y pagar (U5)

@Composable
fun PantallaPago(estado: EstadoApp) {
    PantallaBase(
        titulo = "Confirmar y pagar",
        alVolver = { estado.atras() },
        abajo = {
            if (estado.ocupado) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Preparando el pago seguro…", color = Gris)
            } else {
                BotonPrincipal("Pagar " + pesos(PRECIO_SESION) + " con Wompi") { estado.iniciarPago() }
            }
        },
    ) {
        Etiqueta("Paso 3 de 3")
        Tarjeta {
            Text("Sesión de orientación", fontWeight = FontWeight.SemiBold)
            FilaValor("Tema", estado.temaElegido ?: "")
            FilaValor("Orientador", estado.orientadorElegido?.nombre ?: "El primero disponible")
            FilaValor("Duración", "20 minutos por video")
            FilaValor("Total", pesos(PRECIO_SESION), resaltado = true)
        }
        Text("Cómo pagas", fontWeight = FontWeight.SemiBold)
        Tarjeta {
            Text("Se abre la página segura de Wompi (Bancolombia). Allí eliges cómo pagar:")
            mediosDePago.forEach { Vineta(it) }
            Text("Orienta Salud nunca ve ni guarda los datos de tu tarjeta.", color = Gris, fontSize = 14.sp)
        }
        Text(
            "Los orientadores reciben tu solicitud solo cuando Wompi aprueba el pago. " +
                "Si cancelas antes de que empiece la videollamada, te devolvemos el dinero.",
            color = Gris, fontSize = 14.sp,
        )
        Tarjeta(fondo = AmbarClaro) {
            Text(
                "Esto es orientación en salud, no una consulta médica: no recibirás diagnóstico, fórmulas, " +
                    "órdenes ni incapacidades. Si es una emergencia, llama al 123 o ve a urgencias.",
                fontSize = 14.sp,
            )
        }
        val contexto = LocalContext.current
        TextButton(onClick = { abrirEnlace(contexto, Legal.enlace(Legal.DEVOLUCIONES)) }) {
            Text("Ver la política de cancelación y devoluciones", color = Verde)
        }
    }
}

// ---------------------------------------------------------------- Esperando el pago de Wompi

@Composable
fun PantallaEsperandoPago(estado: EstadoApp) {
    val s = estado.solicitudActiva
    val rechazado = s?.pagoEstado == "rechazado"
    val enProceso = s?.pagoEstado == "en_proceso"
    PantallaBase(
        titulo = "Pago",
        abajo = {
            if (estado.ocupado || estado.revisandoPago) LinearProgressIndicator(Modifier.fillMaxWidth())
            BotonPrincipal(if (rechazado) "Intentar de nuevo" else "Abrir la página de pago", habilitado = !estado.ocupado) {
                estado.abrirPagoOtraVez()
            }
            if (!rechazado) {
                BotonSecundario("Ya pagué: revisar") { estado.revisarPago() }
            }
            TextButton(onClick = { estado.cancelarBusqueda() }, modifier = Modifier.fillMaxWidth()) {
                Text("Cancelar", color = Rojo)
            }
        },
    ) {
        AvisoTemporal(estado)
        if (rechazado) {
            Tarjeta(fondo = RojoClaro) {
                Text("El pago no fue aprobado", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                val motivo = s?.pagoMensaje.orEmpty()
                if (motivo.isNotBlank()) Text("Wompi dice: $motivo")
                Text("No se te cobró nada. Puedes intentar con otro medio de pago.")
            }
            return@PantallaBase
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CircularProgressIndicator(Modifier.size(72.dp), strokeWidth = 6.dp)
            Text(
                if (enProceso) "Wompi está procesando tu pago…" else "Completa el pago en Wompi",
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            Text(
                "Cuando Wompi apruebe el pago, esta pantalla cambia sola y buscamos tu orientador. " +
                    "Si cerraste la página de pago, ábrela de nuevo con el botón de abajo.",
                color = Gris, textAlign = TextAlign.Center,
            )
        }
    }
}

/** Abre la página de pago de Wompi dentro de la app (pestaña de Chrome) cuando el estado lo pide. */
@Composable
fun AbrirPagoPendiente(estado: EstadoApp) {
    val enlace = estado.enlacePagoPorAbrir ?: return
    val contexto = LocalContext.current
    LaunchedEffect(enlace) {
        estado.enlacePagoPorAbrir = null
        try {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(contexto, Uri.parse(enlace))
        } catch (_: Exception) {
            contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(enlace)))
        }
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
    val s = estado.solicitudActiva
    val elegidoNombre = s?.orientadorElegidoNombre.orEmpty().ifEmpty { estado.orientadorElegido?.nombre.orEmpty() }
    val esperandoElegido = elegidoNombre.isNotEmpty() && s?.elegidoNoPudo != true
    PantallaBase(
        titulo = "Buscando orientador",
        abajo = { BotonSecundario("Cancelar búsqueda") { estado.cancelarBusqueda() } },
    ) {
        AvisoTemporal(estado)
        if (s?.elegidoNoPudo == true) {
            Tarjeta(fondo = AmbarClaro) {
                Text(elegidoNombre + " no puede atenderte ahora", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Tu pago sigue activo. Elige qué hacer:")
                BotonPrincipal("Pasar al primero disponible") { estado.cambiarOrientadorElegido(null) }
                BotonSecundario("Elegir otro orientador") { estado.ir(Pantalla.ElegirOrientador) }
            }
            return@PantallaBase
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CircularProgressIndicator(Modifier.size(72.dp), strokeWidth = 6.dp)
            Text(
                if (esperandoElegido) "Esperando a que $elegidoNombre acepte…" else "Buscando un profesional disponible…",
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            Text("Tema: " + (s?.tema ?: estado.temaElegido ?: ""), color = Gris)
            Text(
                if (esperandoElegido) "Tu solicitud le llegó solo a $elegidoNombre. Si no responde en un minuto, podrás elegir a otro."
                else "Tu solicitud ya les llegó a los orientadores disponibles. En cuanto uno la acepte, pasas a la siguiente pantalla.",
                color = Gris, textAlign = TextAlign.Center,
            )
        }
        if (esperandoElegido) {
            BotonSecundario("No esperar: pasar al primero disponible") { estado.cambiarOrientadorElegido(null) }
        }
    }
}

// ---------------------------------------------------------------- Orientador asignado (U7)

@Composable
fun PantallaAsignado(estado: EstadoApp) {
    val o = estado.solicitudActiva ?: return
    PantallaBase(
        titulo = "Orientador asignado",
        abajo = { BotonPrincipal("Entrar a la videollamada") { estado.ir(Pantalla.Sesion) } },
    ) {
        Tarjeta(fondo = VerdeClaro) {
            Text("¡Listo! Te va a orientar:", color = VerdeOscuro, fontWeight = FontWeight.SemiBold)
        }
        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(o.inicialesOrientador, tamano = 64)
                Spacer(Modifier.size(14.dp))
                Column {
                    Text(o.orientadorNombre, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(o.orientadorProfesion, color = Gris)
                    estado.orientadorAsignado?.let { a ->
                        Text(a.textoCalificacion + " · " + a.sesiones + " sesiones", color = Ambar, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            FilaValor("Tarjeta profesional", o.orientadorTarjeta)
            FilaValor("Verificado en ReTHUS", "Pendiente")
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
    val o = estado.solicitudActiva ?: return
    val (restantes, adelantar) = rememberCuentaRegresiva()
    LaunchedEffect(restantes) {
        if (restantes == 0) estado.terminarSesionUsuario()
    }
    PantallaBase(titulo = "Sesión de orientación") {
        AvisoTemporal(estado)
        VideoSesion(o.id, o.inicialesOrientador, o.orientadorNombre, restantes) { estado.terminarSesionUsuario() }
        if (restantes <= 120) {
            Tarjeta(fondo = AmbarClaro) { Text("Quedan menos de 2 minutos de sesión.") }
        }
        // Solo en las versiones de prueba; la de Google Play no muestra este botón.
        if (co.orientasalud.app.BuildConfig.DEBUG) {
            TextButton(onClick = adelantar, modifier = Modifier.fillMaxWidth()) {
                Text("Prototipo: adelantar 5 minutos")
            }
        }
    }
}

// ---------------------------------------------------------------- Esperando el resumen

@Composable
fun PantallaEsperandoResumen(estado: EstadoApp) {
    PantallaBase(titulo = "Sesión terminada") {
        AvisoTemporal(estado)
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            CircularProgressIndicator(Modifier.size(64.dp), strokeWidth = 6.dp)
            Text("Tu orientador está escribiendo el resumen…", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text("Aparecerá aquí apenas lo envíe. También quedará en \"Mis orientaciones\".", color = Gris, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------- Resumen (U9)

@Composable
fun PantallaResumen(estado: EstadoApp) {
    val s = estado.resumenVisto ?: return
    var verPasosEps by remember { mutableStateOf(false) }
    val yaCalificada = s.calificacion > 0
    PantallaBase(
        titulo = "Resumen de orientación",
        alVolver = if (yaCalificada) ({ estado.atras(); Unit }) else null,
        abajo = {
            if (!yaCalificada) BotonPrincipal("Calificar la sesión") { estado.ir(Pantalla.Calificar) }
        },
    ) {
        Text(s.fecha + " · " + s.duracionMin + " min · " + s.orientadorNombre, color = Gris)
        Tarjeta {
            Etiqueta("Tema")
            Text(s.tema, fontWeight = FontWeight.SemiBold)
        }
        Tarjeta {
            Etiqueta("Orientación dada")
            s.puntosOrientacion.forEach { Vineta(it) }
        }
        Tarjeta {
            Etiqueta("Señales de alerta revisadas")
            Text(s.senalesAlarma, color = if (s.senalesAlarma == "Ninguna") Color.Unspecified else Rojo)
        }
        Tarjeta {
            Etiqueta("Servicio recomendado")
            Text(s.servicioRecomendado, fontWeight = FontWeight.SemiBold)
        }
        if (s.servicioRecomendado != "Ninguno") {
            Tarjeta(fondo = VerdeClaro) {
                Text("Te recomendamos atención profesional. Pide cita en tu EPS o en una IPS habilitada y muestra este resumen al profesional que te atienda.")
                BotonSecundario("Cómo pedir cita en mi EPS") { verPasosEps = !verPasosEps }
                if (verPasosEps) {
                    Text(
                        "1. Busca la línea de atención, la app o la página web de tu EPS (están en tu carné o en internet).\n" +
                            "2. Pide una cita de medicina general, o la que te recomendó el orientador.\n" +
                            "3. Ten a mano tu documento y este resumen.\n" +
                            "Si empeoras o aparece una señal de alarma, no esperes la cita: llama al 123 o ve a urgencias.",
                        fontSize = 14.sp,
                    )
                }
            }
        }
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
    val o = estado.resumenVisto ?: return
    var estrellas by remember { mutableIntStateOf(0) }
    var comentario by remember { mutableStateOf("") }
    val etiquetas = remember { mutableStateListOf<String>() }
    PantallaBase(
        titulo = "Calificar",
        abajo = {
            BotonPrincipal("Enviar calificación", habilitado = estrellas > 0) { estado.calificar(estrellas, comentario) }
        },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Avatar(o.inicialesOrientador, tamano = 80)
            Text("¿Cómo te fue con " + o.orientadorNombre + "?", fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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

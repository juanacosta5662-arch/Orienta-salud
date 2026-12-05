package co.orientasalud.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.orientasalud.app.data.COMISION_APP
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.GANANCIA_ORIENTADOR
import co.orientasalud.app.data.PRECIO_SESION
import co.orientasalud.app.data.Pantalla
import co.orientasalud.app.data.palabrasFueraDeAlcance
import co.orientasalud.app.data.pesos
import co.orientasalud.app.data.serviciosRecomendables
import kotlinx.coroutines.delay

// ---------------------------------------------------------------- Inicio del orientador (O2)

@Composable
fun PantallaInicioOrientador(estado: EstadoApp) {
    if (estado.disponible) {
        LaunchedEffect(Unit) {
            delay(5000)
            estado.llegaSolicitud()
        }
    }
    PantallaBase(
        titulo = "Modo orientador",
        alVolver = { estado.atras() },
        acciones = {
            TextButton(onClick = { estado.entrarComoUsuario() }) { Text("Modo usuario", color = Color.White) }
        },
    ) {
        AvisoTemporal(estado)
        Tarjeta(fondo = if (estado.disponible) Verde else Color.White) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (estado.disponible) "Estás disponible" else "No estás disponible",
                        fontSize = 19.sp, fontWeight = FontWeight.Bold,
                        color = if (estado.disponible) Color.White else Color.Unspecified,
                    )
                    Text(
                        if (estado.disponible) "Te avisaremos cuando llegue una solicitud."
                        else "Actívate para empezar a recibir solicitudes.",
                        color = if (estado.disponible) Color.White.copy(alpha = 0.9f) else Gris,
                    )
                }
                Switch(checked = estado.disponible, onCheckedChange = { estado.disponible = it })
            }
            if (estado.disponible) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.White)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                Tarjeta {
                    Etiqueta("Hoy")
                    Text(pesos(estado.gananciaHoy()), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.weight(1f)) {
                Tarjeta {
                    Etiqueta("Sesiones hoy")
                    Text(estado.sesionesHoy().toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        BotonSecundario("Ver mis ganancias") { estado.ir(Pantalla.Ganancias) }
        Tarjeta(fondo = VerdeClaro) {
            Text("Recuerda el alcance", fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
            Vineta("Orientas: hábitos, autocuidado y a qué servicio acudir.")
            Vineta("No diagnosticas, no formulas, no das órdenes ni incapacidades.")
            Vineta("Si hay señales de alarma, remite a urgencias.")
        }
        AvisoPrototipo("al activarte, una solicitud simulada llega a los 5 segundos.")
    }
}

// ---------------------------------------------------------------- Nueva solicitud (O3)

@Composable
fun PantallaNuevaSolicitud(estado: EstadoApp) {
    val s = estado.solicitudActual ?: return
    val limite = 30
    var segundos by remember { mutableIntStateOf(limite) }
    LaunchedEffect(Unit) {
        while (segundos > 0) {
            delay(1000)
            segundos--
        }
        estado.rechazarSolicitud(porTiempo = true)
    }
    PantallaBase(
        titulo = "Nueva solicitud",
        abajo = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { BotonSecundario("Rechazar") { estado.rechazarSolicitud(porTiempo = false) } }
                Box(Modifier.weight(1f)) { BotonPrincipal("Aceptar") { estado.ir(Pantalla.SesionOrientador) } }
            }
        },
    ) {
        LinearProgressIndicator(
            progress = { segundos / limite.toFloat() },
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Tienes $segundos segundos para aceptar", color = Gris)
        Tarjeta {
            Text(s.tema, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Video · 20 min · " + s.perfil, color = Gris)
            HorizontalDivider()
            Etiqueta("Inquietud")
            Text("“" + s.inquietud + "”")
            Etiqueta("Señales de alarma")
            Text("Ninguna marcada")
        }
        Tarjeta(fondo = VerdeClaro) {
            FilaValor("Recibes por esta sesión", pesos(GANANCIA_ORIENTADOR), resaltado = true)
        }
        Text("Si no aceptas a tiempo, la solicitud pasa al siguiente orientador.", color = Gris, fontSize = 14.sp)
    }
}

// ---------------------------------------------------------------- Sesión del orientador (O4)

@Composable
fun PantallaSesionOrientador(estado: EstadoApp) {
    val s = estado.solicitudActual ?: return
    val (restantes, adelantar) = rememberCuentaRegresiva()
    LaunchedEffect(restantes) {
        if (restantes == 0) estado.ir(Pantalla.EscribirResumen)
    }
    PantallaBase(titulo = "Sesión · " + s.tema) {
        VideoSimulado("U", s.perfil, restantes)
        Tarjeta {
            Etiqueta("Inquietud del usuario")
            Text(s.inquietud)
        }
        ControlesLlamada { estado.ir(Pantalla.EscribirResumen) }
        TextButton(onClick = adelantar, modifier = Modifier.fillMaxWidth()) {
            Text("Prototipo: adelantar 5 minutos")
        }
    }
}

// ---------------------------------------------------------------- Escribir resumen (O5)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaEscribirResumen(estado: EstadoApp) {
    var orientacion by remember { mutableStateOf("") }
    var hayAlarma by remember { mutableStateOf(false) }
    var servicio by remember { mutableStateOf(serviciosRecomendables.first()) }
    val texto = orientacion.lowercase()
    val fueraDeAlcance = palabrasFueraDeAlcance.filter { texto.contains(it) }
    PantallaBase(
        titulo = "Escribir resumen",
        abajo = {
            BotonPrincipal("Enviar resumen", habilitado = orientacion.isNotBlank() && fueraDeAlcance.isEmpty()) {
                estado.enviarResumenOrientador()
            }
        },
    ) {
        Text("El usuario recibirá este resumen. Escríbelo en lenguaje sencillo.", color = Gris)
        Text("Orientación dada", fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = orientacion,
            onValueChange = { orientacion = it },
            placeholder = { Text("Ej.: Horario fijo para dormir, sin pantallas después de las 6 p. m.…") },
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
            isError = fueraDeAlcance.isNotEmpty(),
        )
        if (fueraDeAlcance.isNotEmpty()) {
            Tarjeta(fondo = RojoClaro) {
                Text(
                    "Revisa el texto: parece incluir algo fuera del alcance de orientación (" +
                        fueraDeAlcance.joinToString() + "). No se puede diagnosticar ni formular.",
                    color = Rojo,
                )
            }
        }
        Text("¿Encontraste señales de alarma?", fontWeight = FontWeight.SemiBold)
        Tarjeta {
            listOf(false to "No, ninguna", true to "Sí, remití a urgencias").forEach { (valor, etiqueta) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = hayAlarma == valor, role = Role.RadioButton) {
                            hayAlarma = valor
                            if (valor) servicio = "Urgencias"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = hayAlarma == valor, onClick = null)
                    Spacer(Modifier.size(10.dp))
                    Text(etiqueta)
                }
            }
        }
        Text("Servicio recomendado", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            serviciosRecomendables.forEach { sv ->
                FilterChip(
                    selected = servicio == sv,
                    onClick = { servicio = sv },
                    label = { Text(sv) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Verde,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }
        if (servicio != "Ninguno" && servicio != "Urgencias") {
            Text(
                "El usuario verá la opción de pedir teleconsulta con la IPS aliada o cita en su EPS.",
                color = Gris, fontSize = 14.sp,
            )
        }
    }
}

// ---------------------------------------------------------------- Ganancias (O6)

@Composable
fun PantallaGanancias(estado: EstadoApp) {
    val total = estado.historialOrientador.sumOf { it.ganancia }
    PantallaBase(titulo = "Mis ganancias", alVolver = { estado.atras() }) {
        Tarjeta(fondo = Verde) {
            Text("Total acumulado", color = Color.White.copy(alpha = 0.9f))
            Text(pesos(total), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(estado.historialOrientador.size.toString() + " sesiones atendidas", color = Color.White.copy(alpha = 0.9f))
        }
        Tarjeta {
            Etiqueta("Así se reparte cada sesión")
            FilaValor("Paga el usuario", pesos(PRECIO_SESION))
            FilaValor("Recibes tú", pesos(GANANCIA_ORIENTADOR), resaltado = true)
            FilaValor("Comisión de la app", pesos(COMISION_APP))
        }
        Etiqueta("Sesiones")
        estado.historialOrientador.forEach { s ->
            Tarjeta {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(s.tema, fontWeight = FontWeight.SemiBold)
                        Text(s.fecha + " · " + s.perfil, color = Gris, fontSize = 14.sp)
                    }
                    Text(pesos(s.ganancia), fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
                }
            }
        }
        AvisoPrototipo("los pagos a orientadores se harían cada semana a su cuenta bancaria.")
    }
}

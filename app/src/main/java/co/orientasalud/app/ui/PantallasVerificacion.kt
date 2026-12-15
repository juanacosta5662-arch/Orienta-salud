package co.orientasalud.app.ui

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import co.orientasalud.app.data.Archivos
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.EstadoVerificacion
import co.orientasalud.app.data.Revision
import co.orientasalud.app.data.TipoDocumento
import co.orientasalud.app.data.URL_RETHUS
import co.orientasalud.app.data.Verificacion
import co.orientasalud.app.data.fechaCorta
import co.orientasalud.app.data.fechaHora

private val profesionesValidas = listOf(
    "Medicina", "Enfermería", "Psicología", "Nutrición", "Fisioterapia", "Otra profesión de la salud",
)

// ---------------------------------------------------------------- Orientador: mi validación

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaMiVerificacion(estado: EstadoApp) {
    val p = estado.perfil ?: return
    val v = estado.miVerificacion
    val habilitado = estado.orientadorHabilitado
    val vence = estado.miPerfilPublico?.verificadoHasta
    val puedeCambiarDocs = v == null || v.estado != EstadoVerificacion.APROBADO || v.porVencer() || v.vencida()
    var corrigiendo by rememberSaveable { mutableStateOf(false) }

    PantallaBase(
        titulo = "Validación de tu perfil",
        alVolver = if (habilitado) { { estado.irAInicio() } } else null,
        acciones = {
            if (p.esAdmin) TextButton(onClick = { estado.abrirAdmin() }) { Text("Admin", color = Color.White) }
            BotonLegal(estado)
            BotonSalir(estado)
        },
        abajo = {
            if (estado.ocupado) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            } else if (puedeCambiarDocs && v?.estado != EstadoVerificacion.PENDIENTE) {
                BotonPrincipal(
                    if (v == null) "Enviar a revisión" else "Enviar de nuevo a revisión",
                    habilitado = estado.puedeEnviarARevision && estado.subiendo == null,
                ) { estado.enviarARevision() }
            }
        },
    ) {
        AvisoTemporal(estado)

        // Estado actual
        val (fondo, colorTexto) = when {
            habilitado && v?.porVencer() != true -> Verde to Color.White
            v?.estado == EstadoVerificacion.RECHAZADO || v?.estado == EstadoVerificacion.SUSPENDIDO || v?.vencida() == true ->
                RojoClaro to Rojo
            else -> AmbarClaro to Ambar
        }
        Tarjeta(fondo = fondo) {
            val titulo = when {
                v?.estado == EstadoVerificacion.PENDIENTE && habilitado -> "Renovación en revisión"
                v?.estado == EstadoVerificacion.PENDIENTE -> "En revisión"
                v?.vencida() == true || (v?.estado == EstadoVerificacion.APROBADO && !habilitado) -> "Tu validación venció"
                v?.porVencer() == true -> "Tu validación vence pronto"
                habilitado -> "Perfil validado"
                v?.estado == EstadoVerificacion.RECHAZADO -> "Documentos rechazados"
                v?.estado == EstadoVerificacion.SUSPENDIDO -> "Perfil suspendido"
                else -> "Falta validar tu perfil"
            }
            Text(titulo, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colorTexto)
            val detalle = when {
                v?.estado == EstadoVerificacion.PENDIENTE && habilitado ->
                    "Puedes seguir atendiendo hasta el " + fechaCorta(vence) + " mientras revisamos tus documentos nuevos."
                v?.estado == EstadoVerificacion.PENDIENTE ->
                    "Estamos revisando tus documentos y tu registro en ReTHUS. Te avisaremos aquí. Mientras tanto no apareces a los usuarios."
                v?.vencida() == true || (v?.estado == EstadoVerificacion.APROBADO && !habilitado) ->
                    "Cada año revisamos de nuevo tu registro en ReTHUS. Sube tus documentos actualizados y envíalos a revisión."
                v?.porVencer() == true ->
                    "Vence el " + fechaCorta(v?.vence) + ". Sube tus documentos actualizados y envíalos para renovarla."
                habilitado -> "Puedes atender hasta el " + fechaCorta(vence) + ". Ese día revisaremos de nuevo tu registro."
                v?.estado == EstadoVerificacion.RECHAZADO -> "Motivo: " + v?.motivo.orEmpty().ifBlank { "sin detalle" } +
                    "\nCorrige lo que haga falta y envía de nuevo."
                v?.estado == EstadoVerificacion.SUSPENDIDO -> "Motivo: " + v?.motivo.orEmpty().ifBlank { "sin detalle" }
                else -> "Sube los tres documentos y envíalos a revisión. No aparecerás a los usuarios hasta que los aprobemos."
            }
            Text(detalle, color = colorTexto)
            if (habilitado) BotonPrincipal("Ir a modo orientador", color = VerdeOscuro) { estado.irAInicio() }
        }

        // Datos profesionales
        Tarjeta {
            Etiqueta("Tus datos")
            if (!corrigiendo) {
                Text(p.nombre, fontWeight = FontWeight.SemiBold)
                Text("Cédula: " + p.documento, color = Gris)
                Text("Profesión: " + p.profesion.ifBlank { "—" }, color = Gris)
                Text("Tarjeta profesional: " + p.tarjetaProfesional.ifBlank { "—" }, color = Gris)
                if (puedeCambiarDocs && v?.estado != EstadoVerificacion.PENDIENTE) {
                    TextButton(onClick = { corrigiendo = true }) { Text("Corregir datos") }
                }
            } else {
                var documento by rememberSaveable { mutableStateOf(p.documento) }
                var profesion by rememberSaveable { mutableStateOf(p.profesion) }
                var tarjeta by rememberSaveable { mutableStateOf(p.tarjetaProfesional) }
                OutlinedTextField(documento, { documento = it }, label = { Text("Cédula") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    profesionesValidas.forEach { pr ->
                        FilterChip(selected = profesion == pr, onClick = { profesion = pr }, label = { Text(pr) })
                    }
                }
                OutlinedTextField(tarjeta, { tarjeta = it }, label = { Text("Número de tarjeta profesional") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { BotonSecundario("Cancelar") { corrigiendo = false } }
                    Box(Modifier.weight(1f)) {
                        BotonPrincipal("Guardar", habilitado = documento.isNotBlank() && tarjeta.isNotBlank() && profesion.isNotBlank()) {
                            estado.corregirDatos(documento, profesion, tarjeta)
                            corrigiendo = false
                        }
                    }
                }
            }
        }

        // Documentos
        Etiqueta("Tus documentos")
        TipoDocumento.entries.forEach { tipo ->
            CargaDocumento(estado, tipo, habilitado = puedeCambiarDocs && v?.estado != EstadoVerificacion.PENDIENTE)
        }
        Text(
            "Tus documentos solo los ven tú y el administrador que valida los perfiles. Se tratan según la Ley 1581 de 2012.",
            fontSize = 13.sp, color = Gris,
        )
        if (p.esAdmin) {
            BotonPrincipal("Validar orientadores (administrador)", color = VerdeOscuro) { estado.abrirAdmin() }
        } else {
            // Para quien administra la app: comprobar de nuevo sin cerrar sesión.
            val portapapeles = LocalClipboardManager.current
            Tarjeta {
                Etiqueta("¿Administras la app?")
                Text("Tu código de usuario (UID):", fontSize = 13.sp, color = Gris)
                Text(estado.miUid, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        portapapeles.setText(AnnotatedString(estado.miUid))
                        estado.aviso = "Código copiado."
                    }, modifier = Modifier.weight(1f)) { Text("Copiar código") }
                    OutlinedButton(
                        onClick = { estado.comprobarAdmin() },
                        enabled = !estado.ocupado,
                        modifier = Modifier.weight(1f),
                    ) { Text("Soy administrador") }
                }
            }
        }
    }
}

@Composable
private fun CargaDocumento(estado: EstadoApp, tipo: TipoDocumento, habilitado: Boolean) {
    val context = LocalContext.current
    val subido = estado.misDocumentos.firstOrNull { it.tipo == tipo }
    var fotoPendiente by remember { mutableStateOf<Uri?>(null) }

    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) estado.subirDocumento(tipo, uri)
    }
    val tomarFoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = fotoPendiente
        if (ok && uri != null) estado.subirDocumento(tipo, uri)
    }
    val abrirCamara = {
        val archivo = Archivos.archivoParaFoto(context)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", archivo)
        fotoPendiente = uri
        tomarFoto.launch(uri)
    }
    // La app tiene permiso de cámara para las videollamadas; Android exige pedirlo antes de abrir la cámara.
    val permisoCamara = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) abrirCamara() else estado.error = "Sin permiso de cámara. Puedes elegir una foto o un PDF de tu celular."
    }

    Tarjeta(fondo = if (subido != null) VerdeClaro else Color.White) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text((if (subido != null) "✓ " else "") + tipo.titulo, fontWeight = FontWeight.SemiBold)
                Text(
                    if (subido != null) subido.nombreArchivo + " · " + subido.tamanoKb + " KB" else tipo.ayuda,
                    fontSize = 13.sp, color = Gris,
                )
            }
            if (estado.subiendo == tipo) CircularProgressIndicator(Modifier.size(24.dp))
        }
        if (habilitado && estado.subiendo == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { permisoCamara.launch(Manifest.permission.CAMERA) }, modifier = Modifier.weight(1f)) {
                    Text("Tomar foto")
                }
                OutlinedButton(onClick = { elegir.launch(arrayOf("image/*", "application/pdf")) }, modifier = Modifier.weight(1f)) {
                    Text(if (subido != null) "Cambiar" else "Elegir archivo")
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Administrador: lista

private enum class FiltroAdmin(val texto: String) {
    PENDIENTES("Pendientes"), POR_VENCER("Vencen pronto"), VENCIDOS("Vencidos"),
    APROBADOS("Aprobados"), RECHAZADOS("Rechazados o suspendidos"),
}

private fun Verificacion.enFiltro(f: FiltroAdmin): Boolean = when (f) {
    FiltroAdmin.PENDIENTES -> estado == EstadoVerificacion.PENDIENTE
    FiltroAdmin.POR_VENCER -> porVencer()
    FiltroAdmin.VENCIDOS -> vencida()
    FiltroAdmin.APROBADOS -> estado == EstadoVerificacion.APROBADO && !vencida()
    FiltroAdmin.RECHAZADOS -> estado == EstadoVerificacion.RECHAZADO || estado == EstadoVerificacion.SUSPENDIDO
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaAdmin(estado: EstadoApp) {
    var filtro by rememberSaveable { mutableStateOf(FiltroAdmin.PENDIENTES) }
    val lista = estado.listaVerificaciones.filter { it.enFiltro(filtro) }.sortedBy { it.enviada ?: it.vence }
    PantallaBase(titulo = "Validar orientadores", alVolver = { estado.atras() }) {
        AvisoTemporal(estado)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FiltroAdmin.entries.forEach { f ->
                val n = estado.listaVerificaciones.count { it.enFiltro(f) }
                FilterChip(
                    selected = filtro == f,
                    onClick = { filtro = f },
                    label = { Text(f.texto + " (" + n + ")") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Verde, selectedLabelColor = Color.White),
                )
            }
        }
        if (lista.isEmpty()) {
            Text(
                when (filtro) {
                    FiltroAdmin.PENDIENTES -> "No hay orientadores esperando revisión."
                    FiltroAdmin.POR_VENCER -> "Nadie vence en los próximos 30 días."
                    else -> "No hay orientadores en esta lista."
                },
                color = Gris,
            )
        }
        lista.forEach { v ->
            Box(Modifier.clickable { estado.verVerificacion(v) }) {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(co.orientasalud.app.data.iniciales(v.nombre), tamano = 44)
                        Column(Modifier.weight(1f)) {
                            Text(v.nombre, fontWeight = FontWeight.SemiBold)
                            Text(v.profesion + " · CC " + v.documento, fontSize = 14.sp, color = Gris)
                            Text(
                                v.textoEstado + when {
                                    v.estado == EstadoVerificacion.PENDIENTE -> " · enviado " + fechaCorta(v.enviada)
                                    v.estado == EstadoVerificacion.APROBADO -> " · vence " + fechaCorta(v.vence)
                                    else -> ""
                                },
                                fontSize = 13.sp, color = if (v.vencida()) Rojo else VerdeOscuro,
                            )
                        }
                    }
                }
            }
        }
        AvisoPrototipo("la revisión en ReTHUS es manual: no existe un servicio público que la app pueda consultar sola.")
    }
}

// ---------------------------------------------------------------- Administrador: revisar a un orientador

@Composable
fun PantallaAdminDetalle(estado: EstadoApp) {
    val v = estado.verificacionVista ?: return
    val portapapeles = LocalClipboardManager.current
    val enlaces = LocalUriHandler.current
    val marcados = remember(v.uid) { mutableStateOf(setOf<String>()) }
    var motivo by rememberSaveable(v.uid) { mutableStateOf("") }
    val obligatoriasOk = Revision.entries.filter { it.obligatoria }.all { it.clave in marcados.value }
    val faltanDocs = TipoDocumento.entries.filter { t -> estado.documentosVistos.none { it.first.tipo == t } }

    PantallaBase(
        titulo = "Revisar orientador",
        alVolver = { estado.atras() },
        abajo = {
            if (estado.ocupado) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        BotonPrincipal("Rechazar", habilitado = motivo.isNotBlank(), color = Rojo) {
                            estado.decidir(EstadoVerificacion.RECHAZADO, marcados.value.toList(), motivo)
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        BotonPrincipal("Aprobar", habilitado = obligatoriasOk) {
                            estado.decidir(EstadoVerificacion.APROBADO, marcados.value.toList(), motivo)
                        }
                    }
                }
                if (v.estado == EstadoVerificacion.APROBADO) {
                    BotonSecundario("Suspender (escribe el motivo)") {
                        if (motivo.isNotBlank()) estado.decidir(EstadoVerificacion.SUSPENDIDO, marcados.value.toList(), motivo)
                        else estado.error = "Escribe el motivo de la suspensión."
                    }
                }
                Text(
                    if (!obligatoriasOk) "Para aprobar, marca las tres revisiones obligatorias. Para rechazar, escribe el motivo."
                    else "Al aprobar, queda habilitado por un año.",
                    fontSize = 12.sp, color = Gris,
                )
            }
        },
    ) {
        Tarjeta {
            Etiqueta("Datos registrados")
            Text(v.nombre, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("Cédula: " + v.documento)
            Text("Profesión: " + v.profesion)
            Text("Tarjeta profesional: " + v.tarjeta)
            Text("Correo: " + v.correo, color = Gris, fontSize = 14.sp)
            Text("Estado: " + v.textoEstado + (if (v.estado == EstadoVerificacion.APROBADO) " hasta " + fechaCorta(v.vence) else ""), color = VerdeOscuro)
            Text("Enviado: " + fechaHora(v.enviada), color = Gris, fontSize = 14.sp)
        }

        Tarjeta(fondo = VerdeClaro) {
            Text("1. Consulta ReTHUS", fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
            Vineta("Copia la cédula y abre la consulta pública de ReTHUS.")
            Vineta("Elige \"Cédula de ciudadanía\", pega el número y busca.")
            Vineta("Confirma que el nombre y la profesión coincidan y que el registro esté vigente.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    portapapeles.setText(AnnotatedString(v.documento.filter { it.isDigit() }))
                    estado.aviso = "Cédula copiada."
                }, modifier = Modifier.weight(1f)) { Text("Copiar cédula") }
                OutlinedButton(onClick = { enlaces.openUri(URL_RETHUS) }, modifier = Modifier.weight(1f)) { Text("Abrir ReTHUS") }
            }
        }
        AvisoTemporal(estado)

        Etiqueta("2. Documentos")
        if (estado.cargandoDocumentos) CircularProgressIndicator()
        if (!estado.cargandoDocumentos && faltanDocs.isNotEmpty()) {
            Text("Falta: " + faltanDocs.joinToString { it.titulo }, color = Rojo)
        }
        estado.documentosVistos.forEach { (info, imagenes) ->
            Tarjeta {
                Text(info.tipo.titulo, fontWeight = FontWeight.SemiBold)
                Text(info.nombreArchivo + " · subido " + fechaHora(info.subido), fontSize = 13.sp, color = Gris)
                if (imagenes.isEmpty()) Text("No se pudo mostrar este archivo.", color = Rojo)
                imagenes.forEachIndexed { i, img ->
                    if (imagenes.size > 1) Text("Página " + (i + 1), fontSize = 12.sp, color = Gris)
                    Image(
                        bitmap = img.asImageBitmap(),
                        contentDescription = info.tipo.titulo,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Etiqueta("3. Qué revisaste")
        Tarjeta {
            Revision.entries.forEach { r ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            marcados.value = if (r.clave in marcados.value) marcados.value - r.clave else marcados.value + r.clave
                        },
                ) {
                    Checkbox(checked = r.clave in marcados.value, onCheckedChange = null)
                    Text(r.texto, modifier = Modifier.padding(start = 8.dp))
                }
            }
            OutlinedTextField(
                value = motivo,
                onValueChange = { motivo = it },
                label = { Text("Motivo o nota (obligatorio para rechazar)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (v.historial.isNotEmpty()) {
            Etiqueta("Historial")
            Tarjeta {
                v.historial.forEachIndexed { i, d ->
                    if (i > 0) HorizontalDivider()
                    val accion = when (d.accion) {
                        EstadoVerificacion.APROBADO -> "Aprobado"
                        EstadoVerificacion.RECHAZADO -> "Rechazado"
                        EstadoVerificacion.SUSPENDIDO -> "Suspendido"
                        else -> d.accion
                    }
                    Text(accion + " por " + d.porNombre + " · " + fechaHora(d.fecha), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (d.revisado.isNotEmpty()) {
                        Text(
                            "Revisó: " + d.revisado.mapNotNull { c -> Revision.entries.firstOrNull { it.clave == c }?.corto }.joinToString(", "),
                            fontSize = 13.sp, color = Gris,
                        )
                    }
                    if (d.motivo.isNotBlank()) Text("Nota: " + d.motivo, fontSize = 13.sp, color = Gris)
                }
            }
        }
    }
}

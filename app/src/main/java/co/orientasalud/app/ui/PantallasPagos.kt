package co.orientasalud.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import co.orientasalud.app.data.COMISION_APP
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.GANANCIA_ORIENTADOR
import co.orientasalud.app.data.Liquidacion
import co.orientasalud.app.data.PRECIO_SESION
import co.orientasalud.app.data.Pantalla
import co.orientasalud.app.data.PorPagar
import co.orientasalud.app.data.TipoCuenta
import co.orientasalud.app.data.archivoPagosCsv
import co.orientasalud.app.data.bancos
import co.orientasalud.app.data.cuentaDeCobro
import co.orientasalud.app.data.fechaCorta
import co.orientasalud.app.data.pesos
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- Mis pagos (orientador, O6)

@Composable
fun PantallaGanancias(estado: EstadoApp) {
    val porCobrar = estado.misSesionesPorCobrar
    val cuenta = estado.miCuentaPago
    PantallaBase(titulo = "Mis pagos", alVolver = { estado.atras() }) {
        AvisoTemporal(estado)
        Tarjeta(fondo = Verde) {
            Text("Por recibir", color = Color.White.copy(alpha = 0.9f))
            Text(pesos(porCobrar.size * GANANCIA_ORIENTADOR), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                porCobrar.size.toString() + (if (porCobrar.size == 1) " sesión" else " sesiones") + " pendiente(s) de pago",
                color = Color.White.copy(alpha = 0.9f),
            )
            Text("Pagamos cada semana a tu cuenta.", color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
        }

        if (cuenta == null) {
            Tarjeta(fondo = AmbarClaro) {
                Text("Registra dónde quieres recibir tus pagos", fontWeight = FontWeight.SemiBold, color = Ambar)
                Text("Sin una cuenta no podemos pagarte.", color = Ambar)
                BotonPrincipal("Registrar mi cuenta", color = Ambar) { estado.ir(Pantalla.CuentaPago) }
            }
        } else {
            Tarjeta {
                Etiqueta("Recibes tus pagos en")
                Text(cuenta.resumen, fontWeight = FontWeight.SemiBold)
                Text(cuenta.titular + " · " + cuenta.tipoDocumento + " " + cuenta.documento, color = Gris, fontSize = 14.sp)
                TextButton(onClick = { estado.ir(Pantalla.CuentaPago) }) { Text("Cambiar cuenta") }
            }
        }

        Tarjeta {
            Etiqueta("Así se reparte cada sesión")
            FilaValor("Paga el usuario", pesos(PRECIO_SESION))
            FilaValor("Recibes tú", pesos(GANANCIA_ORIENTADOR), resaltado = true)
            FilaValor("Comisión de la app", pesos(COMISION_APP))
        }

        if (estado.misLiquidaciones.isNotEmpty()) {
            Etiqueta("Pagos recibidos")
            estado.misLiquidaciones.forEach { l -> FilaLiquidacion(l) { estado.verCuentaDeCobro(l) } }
        }

        if (porCobrar.isNotEmpty()) {
            Etiqueta("Sesiones por pagar")
            porCobrar.forEach { s ->
                Tarjeta {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(s.tema, fontWeight = FontWeight.SemiBold)
                            Text(s.fecha + " · " + s.usuarioNombre, color = Gris, fontSize = 14.sp)
                        }
                        Text(pesos(GANANCIA_ORIENTADOR), fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
                    }
                }
            }
        }
        Text(
            "Solo cuentan las sesiones terminadas que el usuario pagó con Wompi. Si el usuario cancela antes de empezar, la sesión no se paga.",
            color = Gris, fontSize = 13.sp,
        )
    }
}

@Composable
private fun FilaLiquidacion(l: Liquidacion, alTocar: () -> Unit) {
    Box(Modifier.clickable(onClick = alTocar)) {
        Tarjeta {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(l.orientadorNombre, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Pagado el " + fechaCorta(l.pagada) + " · " + l.sesiones.size + (if (l.sesiones.size == 1) " sesión" else " sesiones"),
                        color = Gris, fontSize = 14.sp,
                    )
                    Text("Ver cuenta de cobro", color = Verde, fontSize = 14.sp)
                }
                Text(pesos(l.total), fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
            }
        }
    }
}

// ---------------------------------------------------------------- Cuenta para recibir pagos

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaCuentaPago(estado: EstadoApp) {
    val actual = estado.miCuentaPago
    var titular by rememberSaveable { mutableStateOf(actual?.titular ?: estado.perfil?.nombre.orEmpty()) }
    var tipoDoc by rememberSaveable { mutableStateOf(actual?.tipoDocumento ?: "CC") }
    var documento by rememberSaveable { mutableStateOf(actual?.documento ?: estado.perfil?.documento.orEmpty()) }
    var correo by rememberSaveable { mutableStateOf(actual?.correo ?: com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email.orEmpty()) }
    var codigoBanco by rememberSaveable { mutableStateOf(actual?.codigoBanco ?: "") }
    var tipoCuenta by rememberSaveable { mutableStateOf(actual?.tipoCuenta ?: TipoCuenta.AHORROS) }
    var numero by rememberSaveable { mutableStateOf(actual?.numero ?: "") }
    val banco = bancos.firstOrNull { it.codigo == codigoBanco }
    val digitos = numero.filter { it.isDigit() }
    val numeroValido = if (banco?.esBilletera == true) digitos.length == 10 && digitos.startsWith("3") else digitos.length in 6..20
    val valido = titular.isNotBlank() && documento.length >= 5 && correo.contains("@") && banco != null && numeroValido

    PantallaBase(
        titulo = "Cuenta para tus pagos",
        alVolver = { estado.atras() },
        abajo = {
            if (estado.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
            BotonPrincipal("Guardar cuenta", habilitado = valido && !estado.ocupado) {
                estado.guardarCuentaPago(titular, tipoDoc, documento, correo, banco!!, tipoCuenta, numero)
            }
        },
    ) {
        Text("La cuenta debe estar a tu nombre. Solo tú y el administrador pueden ver estos datos.", color = Gris)
        OutlinedTextField(titular, { titular = it }, label = { Text("Nombre completo del titular") }, modifier = Modifier.fillMaxWidth())
        Etiqueta("Tipo de documento")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("CC" to "Cédula", "CE" to "Cédula de extranjería").forEach { (codigo, texto) ->
                Chip(texto, tipoDoc == codigo) { tipoDoc = codigo }
            }
        }
        OutlinedTextField(
            documento, { documento = it.filter { c -> c.isLetterOrDigit() } },
            label = { Text("Número de documento") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        OutlinedTextField(
            correo, { correo = it.trim() }, label = { Text("Correo") }, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        )
        Etiqueta("Banco o billetera")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            bancos.forEach { b -> Chip(b.nombre, codigoBanco == b.codigo) { codigoBanco = b.codigo } }
        }
        if (banco != null && !banco.esBilletera) {
            Etiqueta("Tipo de cuenta")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Ahorros", tipoCuenta == TipoCuenta.AHORROS) { tipoCuenta = TipoCuenta.AHORROS }
                Chip("Corriente", tipoCuenta == TipoCuenta.CORRIENTE) { tipoCuenta = TipoCuenta.CORRIENTE }
            }
        }
        OutlinedTextField(
            numero, { numero = it.filter { c -> c.isDigit() } },
            label = { Text(if (banco?.esBilletera == true) "Número de celular de " + banco.nombre else "Número de cuenta") },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = numero.isNotEmpty() && !numeroValido,
            supportingText = {
                if (numero.isNotEmpty() && !numeroValido) {
                    Text(if (banco?.esBilletera == true) "Debe ser un celular de 10 dígitos." else "Entre 6 y 20 dígitos, sin puntos ni guiones.")
                }
            },
        )
    }
}

@Composable
private fun Chip(texto: String, elegido: Boolean, alTocar: () -> Unit) {
    FilterChip(
        selected = elegido,
        onClick = alTocar,
        label = { Text(texto) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Verde, selectedLabelColor = Color.White),
    )
}

// ---------------------------------------------------------------- Cuenta de cobro (soporte del pago)

@Composable
fun PantallaCuentaCobro(estado: EstadoApp) {
    val l = estado.liquidacionVista ?: return
    val texto = remember(l) { cuentaDeCobro(l) }
    val context = LocalContext.current
    PantallaBase(
        titulo = "Cuenta de cobro",
        alVolver = { estado.atras() },
        abajo = {
            BotonPrincipal("Compartir o guardar") {
                val envio = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Cuenta de cobro " + l.referencia)
                    putExtra(Intent.EXTRA_TEXT, texto)
                }
                context.startActivity(Intent.createChooser(envio, "Compartir cuenta de cobro"))
            }
        },
    ) {
        Tarjeta { Text(texto, fontSize = 14.sp) }
        Text(
            "Es el soporte del pago para la contabilidad. El orientador la firma y se guarda junto al comprobante de Wompi.",
            color = Gris, fontSize = 13.sp,
        )
    }
}

// ---------------------------------------------------------------- Administrador: pagos a orientadores

@Composable
fun PantallaAdminPagos(estado: EstadoApp) {
    val context = LocalContext.current
    var confirmar by remember { mutableStateOf<PorPagar?>(null) }
    val listos = estado.porPagar.filter { it.cuenta != null }
    val total = estado.porPagar.sumOf { it.total }
    PantallaBase(
        titulo = "Pagos a orientadores",
        alVolver = { estado.atras() },
        abajo = {
            if (estado.cargandoPagos || estado.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
            BotonPrincipal("Descargar archivo para Wompi", habilitado = listos.isNotEmpty()) {
                compartirArchivoPagos(context, archivoPagosCsv(listos))
            }
            BotonSecundario("Actualizar") { estado.calcularPorPagar() }
        },
    ) {
        AvisoTemporal(estado)
        Tarjeta(fondo = Verde) {
            Text("Por pagar", color = Color.White.copy(alpha = 0.9f))
            Text(pesos(total), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                estado.porPagar.size.toString() + " orientador(es) · " + estado.porPagar.sumOf { it.sesiones.size } + " sesiones",
                color = Color.White.copy(alpha = 0.9f),
            )
        }
        Text(
            "1. Descarga el archivo y súbelo en Wompi > Pagos a Terceros.  2. Cuando Wompi confirme cada pago, toca \"Ya le pagué\" en ese orientador.",
            color = Gris, fontSize = 14.sp,
        )
        if (!estado.cargandoPagos && estado.porPagar.isEmpty()) Text("No hay sesiones pendientes de pago.", color = Gris)
        estado.porPagar.forEach { pp ->
            Tarjeta(fondo = if (pp.cuenta == null) AmbarClaro else Color.White) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(pp.orientadorNombre, fontWeight = FontWeight.SemiBold)
                        Text(
                            pp.sesiones.size.toString() + " sesiones · " + fechaCorta(pp.desde) + " a " + fechaCorta(pp.hasta),
                            color = Gris, fontSize = 14.sp,
                        )
                    }
                    Text(pesos(pp.total), fontWeight = FontWeight.Bold, color = VerdeOscuro)
                }
                val c = pp.cuenta
                if (c == null) {
                    Text("No ha registrado su cuenta: no sale en el archivo. Pídele que la registre en Mis pagos.", color = Ambar, fontSize = 14.sp)
                } else {
                    Text(c.resumen + " · " + c.tipoDocumento + " " + c.documento, fontSize = 14.sp)
                    Text("Referencia: " + pp.referencia(), color = Gris, fontSize = 13.sp)
                    BotonSecundario("Ya le pagué") { confirmar = pp }
                }
            }
        }
        if (estado.liquidacionesAdmin.isNotEmpty()) {
            Etiqueta("Pagos hechos")
            estado.liquidacionesAdmin.take(30).forEach { l -> FilaLiquidacion(l) { estado.verCuentaDeCobro(l) } }
        }
    }

    confirmar?.let { pp ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("¿Ya le pagaste a " + pp.orientadorNombre + "?") },
            text = {
                Text(
                    "Marca el pago solo cuando Wompi lo muestre como exitoso. Se registran " + pesos(pp.total) + " por " +
                        pp.sesiones.size + " sesiones y no se le volverán a contar.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmar = null; estado.marcarPagado(pp) }) { Text("Sí, ya le pagué") }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } },
        )
    }
}

/** Guarda el CSV y abre el menú de Android para mandarlo al correo, Drive o WhatsApp y subirlo a Wompi. */
private fun compartirArchivoPagos(context: Context, contenido: String) {
    val carpeta = File(context.cacheDir, "pagos").apply { mkdirs() }
    val nombre = "pagos-orientadores-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".csv"
    val archivo = File(carpeta, nombre)
    // BOM para que Excel lea bien las tildes.
    archivo.writeText("﻿" + contenido, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".archivos", archivo)
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, nombre)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(envio, "Guardar o enviar el archivo de pagos"))
}

package co.orientasalud.app.data

import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pagos a orientadores (v0.8).
 * Cada semana el administrador liquida las sesiones finalizadas y pagadas por Wompi que aún no se
 * le han pagado al orientador, descarga un archivo para Wompi > Pagos a Terceros y, al pagar,
 * las marca como pagadas. Cada pago queda en la colección "liquidaciones".
 */

/** Bancos y billeteras con su código en Wompi Pagos a Terceros. */
data class Banco(val nombre: String, val codigo: String, val esBilletera: Boolean = false)

val bancos = listOf(
    Banco("Nequi", "1507", esBilletera = true),
    Banco("Daviplata", "1551", esBilletera = true),
    Banco("Bancolombia", "1007"),
    Banco("Davivienda", "1051"),
    Banco("Banco de Bogotá", "1001"),
    Banco("BBVA Colombia", "1013"),
    Banco("Banco de Occidente", "1023"),
    Banco("Banco Popular", "1002"),
    Banco("Banco Caja Social", "1032"),
    Banco("Banco AV Villas", "1052"),
    Banco("Scotiabank Colpatria", "1019"),
    Banco("Banco Agrario", "1040"),
    Banco("Banco Falabella", "1062"),
    Banco("Itaú", "1006"),
)

object TipoCuenta {
    const val AHORROS = "AHORROS"
    const val CORRIENTE = "CORRIENTE"
}

/** Cuenta donde el orientador recibe sus pagos (colección "cuentasPago", la ven solo él y el administrador). */
data class CuentaPago(
    val uid: String,
    val titular: String,
    val tipoDocumento: String,
    val documento: String,
    val correo: String,
    val banco: String,
    val codigoBanco: String,
    val tipoCuenta: String,
    val numero: String,
) {
    /** Ej.: "Nequi · 300 123 4567" o "Bancolombia ahorros ···4321". */
    val resumen: String
        get() = if (bancos.any { it.codigo == codigoBanco && it.esBilletera }) "$banco · $numero"
        else banco + " " + tipoCuenta.lowercase() + " ···" + numero.takeLast(4)
}

fun DocumentSnapshot.aCuentaPago(): CuentaPago = CuentaPago(
    uid = id,
    titular = getString("titular") ?: "",
    tipoDocumento = getString("tipoDocumento") ?: "CC",
    documento = getString("documento") ?: "",
    correo = getString("correo") ?: "",
    banco = getString("banco") ?: "",
    codigoBanco = getString("codigoBanco") ?: "",
    tipoCuenta = getString("tipoCuenta") ?: TipoCuenta.AHORROS,
    numero = getString("numero") ?: "",
)

/** Un pago hecho a un orientador por varias sesiones (colección "liquidaciones"). */
data class Liquidacion(
    val id: String,
    val orientadorId: String,
    val orientadorNombre: String,
    val sesiones: List<String>,
    val total: Int,
    val desde: Date?,
    val hasta: Date?,
    val pagada: Date?,
    val referencia: String,
    val cuenta: String,
    val titular: String,
    val tipoDocumento: String,
    val documento: String,
)

fun DocumentSnapshot.aLiquidacion(): Liquidacion = Liquidacion(
    id = id,
    orientadorId = getString("orientadorId") ?: "",
    orientadorNombre = getString("orientadorNombre") ?: "",
    sesiones = (get("sesiones") as? List<*>).orEmpty().filterIsInstance<String>(),
    total = getLong("total")?.toInt() ?: 0,
    desde = getTimestamp("desde")?.toDate(),
    hasta = getTimestamp("hasta")?.toDate(),
    pagada = getTimestamp("pagada")?.toDate(),
    referencia = getString("referencia") ?: "",
    cuenta = getString("cuenta") ?: "",
    titular = getString("titular") ?: "",
    tipoDocumento = getString("tipoDocumento") ?: "CC",
    documento = getString("documento") ?: "",
)

/** Lo que se le debe a un orientador: sus sesiones pagadas por el usuario y aún no liquidadas. */
data class PorPagar(
    val orientadorId: String,
    val orientadorNombre: String,
    val sesiones: List<Solicitud>,
    val cuenta: CuentaPago?,
) {
    val total: Int get() = sesiones.size * GANANCIA_ORIENTADOR
    val desde: Date? get() = sesiones.mapNotNull { it.inicio ?: it.creada }.minOrNull()
    val hasta: Date? get() = sesiones.mapNotNull { it.inicio ?: it.creada }.maxOrNull()

    /** Referencia única del pago: OS-AAAAMMDD-xxxxxx (fecha de hoy + inicio del UID). */
    fun referencia(hoy: Date = Date()): String =
        "OS-" + SimpleDateFormat("yyyyMMdd", Locale.US).format(hoy) + "-" + orientadorId.take(6).uppercase()
}

/** Sesión que cuenta para el pago del orientador: finalizada, pagada por Wompi y aún sin liquidar. */
val Solicitud.porLiquidar: Boolean
    get() = estado == EstadoSolicitud.FINALIZADA && pagoEstado == "aprobado" && liquidacionId.isEmpty()

/**
 * Archivo CSV con los pagos de la semana, una fila por orientador, con los datos que pide
 * Wompi Pagos a Terceros. Valor en pesos, sin puntos.
 */
fun archivoPagosCsv(lista: List<PorPagar>, hoy: Date = Date()): String {
    val filas = mutableListOf(
        listOf(
            "Tipo de documento", "Número de documento", "Nombre", "Correo", "Código del banco", "Banco",
            "Tipo de cuenta", "Número de cuenta", "Valor", "Referencia",
        ),
    )
    for (p in lista) {
        val c = p.cuenta ?: continue
        filas += listOf(
            c.tipoDocumento, c.documento, c.titular, c.correo, c.codigoBanco, c.banco,
            c.tipoCuenta, c.numero, p.total.toString(), p.referencia(hoy),
        )
    }
    return filas.joinToString("\r\n") { fila -> fila.joinToString(",") { csv(it) } } + "\r\n"
}

private fun csv(valor: String): String =
    if (valor.any { it == ',' || it == '"' || it == '\n' }) "\"" + valor.replace("\"", "\"\"") + "\"" else valor

private val formatoLargo = SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "CO"))

/** Cuenta de cobro del orientador por una liquidación: sirve de soporte del pago. */
fun cuentaDeCobro(l: Liquidacion): String {
    val fecha = l.pagada ?: Date()
    val periodo = listOfNotNull(l.desde, l.hasta).joinToString(" al ") { formatoLargo.format(it) }
    return """
CUENTA DE COBRO No. ${l.referencia}

Fecha: ${formatoLargo.format(fecha)}

${ConfigPagos.PAGADOR_NOMBRE.uppercase()}
${ConfigPagos.PAGADOR_DOCUMENTO.ifBlank { "C.C. ________________" }}
(Orienta Salud)

DEBE A:

${l.titular.ifBlank { l.orientadorNombre }}
${l.tipoDocumento} ${l.documento}

La suma de ${pesos(l.total)} (pesos colombianos) por concepto de ${l.sesiones.size} ${if (l.sesiones.size == 1) "sesión" else "sesiones"} de orientación en salud (teleorientación) prestadas a través de la plataforma Orienta Salud${if (periodo.isNotBlank()) ", del $periodo" else ""}, a razón de ${pesos(GANANCIA_ORIENTADOR)} por sesión.

Pago realizado a: ${l.cuenta}

Declaro que no soy responsable de IVA y que presto este servicio de forma independiente, sin vínculo laboral.

Firma: ______________________
${l.titular.ifBlank { l.orientadorNombre }}
${l.tipoDocumento} ${l.documento}
""".trimIndent()
}

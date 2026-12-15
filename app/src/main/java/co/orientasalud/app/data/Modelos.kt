package co.orientasalud.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Estados por los que pasa una solicitud de orientación. */
object EstadoSolicitud {
    /** Creada, esperando que Wompi apruebe el pago. Los orientadores aún no la ven. */
    const val PAGO_PENDIENTE = "pago_pendiente"
    const val BUSCANDO = "buscando"
    const val ASIGNADA = "asignada"
    const val RESUMEN_PENDIENTE = "resumen_pendiente"
    const val FINALIZADA = "finalizada"
    const val CANCELADA = "cancelada"
}

object Rol {
    const val USUARIO = "usuario"
    const val ORIENTADOR = "orientador"
}

/** Datos de la persona que inició sesión (colección "usuarios"). */
data class Perfil(
    val uid: String,
    val nombre: String,
    val documento: String,
    val rol: String,
    val profesion: String = "",
    val tarjetaProfesional: String = "",
    val aceptoAlcance: Boolean = false,
    /** Versión de los textos legales que aceptó ("" si nunca los aceptó en la app). */
    val legalVersion: String = "",
    val legalFecha: java.util.Date? = null,
    val legalComunicaciones: Boolean = false,
    /** Puede validar orientadores (tiene su UID en la colección "admins"). */
    val esAdmin: Boolean = false,
) {
    val esOrientador: Boolean get() = rol == Rol.ORIENTADOR
}

fun DocumentSnapshot.aPerfil(): Perfil = Perfil(
    uid = id,
    nombre = getString("nombre") ?: "",
    documento = getString("documento") ?: "",
    rol = getString("rol") ?: Rol.USUARIO,
    profesion = getString("profesion") ?: "",
    tarjetaProfesional = getString("tarjetaProfesional") ?: "",
    aceptoAlcance = getBoolean("aceptoAlcance") ?: false,
    legalVersion = getString("legal.version") ?: "",
    legalFecha = getTimestamp("legal.fecha")?.toDate(),
    legalComunicaciones = getBoolean("legal.comunicaciones") ?: false,
)

/** Una solicitud de orientación (colección "solicitudes"). Sirve de registro de la sesión. */
data class Solicitud(
    val id: String,
    val usuarioId: String,
    val usuarioNombre: String,
    val usuarioDocumento: String,
    val tema: String,
    val inquietud: String,
    val estado: String,
    val orientadorId: String,
    val orientadorNombre: String,
    val orientadorProfesion: String,
    val orientadorTarjeta: String,
    val creada: Date?,
    val inicio: Date?,
    val duracionMin: Int,
    val orientacion: String,
    val senalesAlarma: String,
    val servicioRecomendado: String,
    val calificacion: Int,
    val orientadorElegidoId: String = "",
    val orientadorElegidoNombre: String = "",
    val rechazadaPor: List<String> = emptyList(),
    /** Lo escribe solo el servidor: "" (sin intento), "en_proceso", "rechazado" o "aprobado". */
    val pagoEstado: String = "",
    /** Motivo que da Wompi cuando no aprueba el pago. */
    val pagoMensaje: String = "",
    /** Liquidación (pago al orientador) en la que ya se incluyó esta sesión. "" = aún no se le paga. */
    val liquidacionId: String = "",
) {
    /** El usuario eligió un orientador y ese orientador rechazó o dejó pasar la solicitud. */
    val elegidoNoPudo: Boolean
        get() = estado == EstadoSolicitud.BUSCANDO && orientadorElegidoId.isNotEmpty() && orientadorElegidoId in rechazadaPor

    val fecha: String get() = creada?.let { formatoFecha.format(it).replace(".", "") } ?: "—"
    val hora: String get() = (inicio ?: creada)?.let { formatoHora.format(it) } ?: "—"

    val inicialesUsuario: String get() = iniciales(usuarioNombre)
    val inicialesOrientador: String get() = iniciales(orientadorNombre)

    /** La orientación dada, separada por líneas o puntos, para mostrarla como lista. */
    val puntosOrientacion: List<String>
        get() = orientacion.split("\n", ". ").map { it.trim().trimEnd('.') }.filter { it.isNotBlank() }
}

fun iniciales(nombre: String): String =
    nombre.split(" ").filter { it.isNotBlank() && !it.endsWith(".") }
        .take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

private val formatoFecha = SimpleDateFormat("d MMM yyyy", Locale("es", "CO"))
private val formatoHora = SimpleDateFormat("h:mm a", Locale("es", "CO"))

fun DocumentSnapshot.aSolicitud(): Solicitud = Solicitud(
    id = id,
    usuarioId = getString("usuarioId") ?: "",
    usuarioNombre = getString("usuarioNombre") ?: "",
    usuarioDocumento = getString("usuarioDocumento") ?: "",
    tema = getString("tema") ?: "",
    inquietud = getString("inquietud") ?: "",
    estado = getString("estado") ?: "",
    orientadorId = getString("orientadorId") ?: "",
    orientadorNombre = getString("orientadorNombre") ?: "",
    orientadorProfesion = getString("orientadorProfesion") ?: "",
    orientadorTarjeta = getString("orientadorTarjeta") ?: "",
    creada = getTimestamp("creada")?.toDate(),
    inicio = getTimestamp("inicio")?.toDate(),
    duracionMin = getLong("duracionMin")?.toInt() ?: 0,
    orientacion = getString("orientacion") ?: "",
    senalesAlarma = getString("senalesAlarma") ?: "",
    servicioRecomendado = getString("servicioRecomendado") ?: "Ninguno",
    calificacion = getLong("calificacion")?.toInt() ?: 0,
    orientadorElegidoId = getString("orientadorElegidoId") ?: "",
    orientadorElegidoNombre = getString("orientadorElegidoNombre") ?: "",
    rechazadaPor = (get("rechazadaPor") as? List<*>).orEmpty().filterIsInstance<String>(),
    pagoEstado = getString("pago.estado") ?: "",
    pagoMensaje = getString("pago.mensaje") ?: "",
    liquidacionId = getString("liquidacionId") ?: "",
)

/**
 * Perfil público de un orientador (colección "orientadores"): lo que el usuario ve
 * al elegir con quién hablar. Lo mantiene al día la app del propio orientador.
 */
data class Orientador(
    val uid: String,
    val nombre: String,
    val profesion: String,
    val tarjeta: String,
    val disponible: Boolean,
    val enSesion: Boolean,
    val ultimaSenal: Date?,
    val promedio: Double,
    val calificaciones: Int,
    val sesiones: Int,
    /** Lo marca solo el administrador al aprobar los documentos. */
    val verificado: Boolean = false,
    /** Fecha en que vence la verificación (revisión anual). */
    val verificadoHasta: Date? = null,
) {
    val iniciales: String get() = iniciales(nombre)

    /** Aprobado por el administrador y con la verificación anual al día. */
    fun habilitado(ahora: Date = Date()): Boolean =
        verificado && verificadoHasta != null && verificadoHasta.after(ahora)

    /** Conectado de verdad: verificado, disponible, sin sesión en curso y con señal de vida en los últimos 3 minutos. */
    fun libreAhora(ahora: Date = Date()): Boolean =
        habilitado(ahora) && disponible && !enSesion && ultimaSenal != null && ahora.time - ultimaSenal.time < 3 * 60_000L

    /** Ej.: "4,8 ★ (12)" o "Nuevo" si aún no tiene calificaciones. */
    val textoCalificacion: String
        get() = if (calificaciones == 0) "Nuevo" else
            String.format(Locale("es", "CO"), "%.1f ★ (%d)", promedio, calificaciones)
}

fun DocumentSnapshot.aOrientador(): Orientador = Orientador(
    uid = id,
    nombre = getString("nombre") ?: "",
    profesion = getString("profesion") ?: "",
    tarjeta = getString("tarjeta") ?: "",
    disponible = getBoolean("disponible") ?: false,
    enSesion = getBoolean("enSesion") ?: false,
    ultimaSenal = getTimestamp("ultimaSenal")?.toDate(),
    promedio = getDouble("promedio") ?: 0.0,
    calificaciones = getLong("calificaciones")?.toInt() ?: 0,
    sesiones = getLong("sesiones")?.toInt() ?: 0,
    verificado = getBoolean("verificado") ?: false,
    verificadoHasta = getTimestamp("verificadoHasta")?.toDate(),
)

@Suppress("unused")
private fun ahora(): Timestamp = Timestamp.now()

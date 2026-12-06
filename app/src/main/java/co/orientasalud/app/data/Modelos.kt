package co.orientasalud.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Estados por los que pasa una solicitud de orientación. */
object EstadoSolicitud {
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
) {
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
)

@Suppress("unused")
private fun ahora(): Timestamp = Timestamp.now()

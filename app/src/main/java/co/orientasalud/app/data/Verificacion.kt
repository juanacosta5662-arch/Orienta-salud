package co.orientasalud.app.data

import com.google.firebase.firestore.DocumentSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Validación de orientadores (v0.6).
 *
 * - "verificaciones/{uid}": la solicitud de validación. La crea el orientador al enviar sus documentos
 *   y la decide el administrador (aprobar, rechazar o suspender). La ven solo el dueño y el administrador.
 * - "documentos/{uid}/archivos/{tipo}": hoja de vida, documento de identidad y diploma o tarjeta,
 *   guardados dentro de Firestore (comprimidos, máximo ~700 KB cada uno). Solo los ven el dueño y el administrador.
 * - "orientadores/{uid}".verificado y .verificadoHasta: solo los cambia el administrador. Sin eso,
 *   el orientador no aparece a los usuarios ni puede tomar solicitudes (lo exigen las reglas).
 */
object EstadoVerificacion {
    const val SIN_ENVIAR = "sin_enviar"
    const val PENDIENTE = "pendiente"
    const val APROBADO = "aprobado"
    const val RECHAZADO = "rechazado"
    const val SUSPENDIDO = "suspendido"
}

/** Cada cuántos días hay que volver a revisar ReTHUS. */
const val DIAS_VIGENCIA_VERIFICACION = 365

/** Con cuántos días de anticipación se avisa que la verificación va a vencer. */
const val DIAS_AVISO_VENCIMIENTO = 30

/** Consulta pública de ReTHUS por número de identificación (SISPRO, Ministerio de Salud). */
const val URL_RETHUS = "https://web.sispro.gov.co/THS/Cliente/ConsultasPublicas/ConsultaPublicaDeTHxIdentificacion.aspx"

/** Los documentos que debe subir cada orientador. */
enum class TipoDocumento(val clave: String, val titulo: String, val ayuda: String) {
    HOJA_DE_VIDA("hoja_de_vida", "Hoja de vida", "PDF de menos de 700 KB o fotos de la primera página."),
    IDENTIDAD("identidad", "Documento de identidad", "Foto clara de la cédula por el frente."),
    TITULO("titulo", "Diploma o tarjeta profesional", "Foto del diploma, del acta de grado o de la tarjeta profesional."),
    ;

    companion object {
        fun de(clave: String): TipoDocumento? = entries.firstOrNull { it.clave == clave }
    }
}

/** Lo que el administrador revisa antes de aprobar. Los tres primeros son obligatorios. */
enum class Revision(val clave: String, val texto: String, val corto: String, val obligatoria: Boolean) {
    RETHUS("rethus", "Aparece en ReTHUS con la misma cédula y profesión, y el registro está vigente", "ReTHUS", true),
    IDENTIDAD("identidad", "El nombre y la cédula coinciden con el documento de identidad", "documento de identidad", true),
    TITULO("titulo", "El diploma o la tarjeta coinciden con la profesión registrada", "diploma o tarjeta", true),
    VIDEO("videollamada", "Videollamada: su cara coincide con la del documento (opcional)", "videollamada", false),
}

/** Una decisión guardada en el historial de la verificación. */
data class Decision(
    val accion: String,
    val porNombre: String,
    val fecha: Date?,
    val motivo: String,
    val revisado: List<String>,
)

data class Verificacion(
    val uid: String,
    val nombre: String,
    val documento: String,
    val profesion: String,
    val tarjeta: String,
    val correo: String,
    val estado: String,
    val enviada: Date?,
    val motivo: String,
    val revisadoNombre: String,
    val revisadoEn: Date?,
    val vence: Date?,
    val revisado: List<String>,
    val historial: List<Decision>,
) {
    fun vencida(ahora: Date = Date()): Boolean =
        estado == EstadoVerificacion.APROBADO && vence != null && !vence.after(ahora)

    fun porVencer(ahora: Date = Date()): Boolean =
        estado == EstadoVerificacion.APROBADO && vence != null && vence.after(ahora) &&
            vence.time - ahora.time < DIAS_AVISO_VENCIMIENTO * 86_400_000L

    /** Ya fue aprobado antes y ahora envió documentos para renovar. */
    val esRenovacion: Boolean get() = historial.any { it.accion == EstadoVerificacion.APROBADO }

    val textoEstado: String
        get() = when {
            vencida() -> "Vencida"
            estado == EstadoVerificacion.PENDIENTE && esRenovacion -> "Renovación pendiente"
            estado == EstadoVerificacion.PENDIENTE -> "Pendiente de revisión"
            estado == EstadoVerificacion.APROBADO -> "Aprobado"
            estado == EstadoVerificacion.RECHAZADO -> "Rechazado"
            estado == EstadoVerificacion.SUSPENDIDO -> "Suspendido"
            else -> "Sin enviar"
        }
}

fun fechaCorta(d: Date?): String =
    d?.let { SimpleDateFormat("d MMM yyyy", Locale("es", "CO")).format(it).replace(".", "") } ?: "—"

fun fechaHora(d: Date?): String =
    d?.let { SimpleDateFormat("d MMM yyyy, h:mm a", Locale("es", "CO")).format(it).replace(".", "") } ?: "—"

fun DocumentSnapshot.aVerificacion(): Verificacion = Verificacion(
    uid = id,
    nombre = getString("nombre") ?: "",
    documento = getString("documento") ?: "",
    profesion = getString("profesion") ?: "",
    tarjeta = getString("tarjeta") ?: "",
    correo = getString("correo") ?: "",
    estado = getString("estado") ?: EstadoVerificacion.SIN_ENVIAR,
    enviada = getTimestamp("enviada")?.toDate(),
    motivo = getString("motivo") ?: "",
    revisadoNombre = getString("revisadoNombre") ?: "",
    revisadoEn = getTimestamp("revisadoEn")?.toDate(),
    vence = getTimestamp("vence")?.toDate(),
    revisado = (get("revisado") as? List<*>).orEmpty().filterIsInstance<String>(),
    historial = (get("historial") as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().map { m ->
        Decision(
            accion = m["accion"] as? String ?: "",
            porNombre = m["porNombre"] as? String ?: "",
            fecha = (m["fecha"] as? com.google.firebase.Timestamp)?.toDate(),
            motivo = m["motivo"] as? String ?: "",
            revisado = (m["revisado"] as? List<*>).orEmpty().filterIsInstance<String>(),
        )
    }.sortedByDescending { it.fecha },
)

/** Un documento subido (sin el contenido, para listar). */
data class DocumentoSubido(
    val tipo: TipoDocumento,
    val nombreArchivo: String,
    val mime: String,
    val tamanoKb: Int,
    val subido: Date?,
)

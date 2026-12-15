package co.orientasalud.app.data

/**
 * Textos legales (v0.9). La fuente única de los textos es legal/textos-legales.md del repositorio;
 * se publican en la página /legal del servidor de Cloudflare.
 *
 * Si cambia un texto obligatorio, sube VERSION (aquí y en servidor-llaves/generar-legal.mjs):
 * al abrir la app, cada persona tendrá que aceptarlo de nuevo.
 */
object Legal {
    const val VERSION = "2026-12-14"
    const val CORREO = "juanacosta5662@gmail.com"

    val URL: String get() = ConfigVideo.SERVIDOR_LLAVES.trimEnd('/') + "/legal"

    // Secciones de la página (anclas).
    const val AVISO = "aviso"
    const val TERMINOS = "terminos"
    const val DATOS = "datos"
    const val CONSENTIMIENTO = "consentimiento"
    const val DEVOLUCIONES = "devoluciones"

    fun enlace(seccion: String) = "$URL#$seccion"
}

/** Lo que la persona marcó al aceptar. Se guarda con la fecha del servidor y la versión. */
data class Aceptacion(
    val datos: Boolean,
    val terminos: Boolean,
    /** Solo usuarios: consentimiento informado para la teleorientación. */
    val consentimiento: Boolean,
    /** Solo orientadores: compromiso de confidencialidad y secreto profesional. */
    val confidencialidad: Boolean,
    val comunicaciones: Boolean,
) {
    fun completa(esOrientador: Boolean) =
        datos && terminos && (if (esOrientador) confidencialidad else consentimiento)
}

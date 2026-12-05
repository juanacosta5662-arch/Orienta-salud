package co.orientasalud.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Pantalla {
    // Común
    Bienvenida,

    // Usuario (U1-U10 de las maquetas)
    Alcance, InicioUsuario, Tema, Alarma, Pago, Buscando, Asignado, Sesion, Resumen, Calificar,

    // Orientador (O2-O6 de las maquetas)
    InicioOrientador, NuevaSolicitud, SesionOrientador, EscribirResumen, Ganancias,
    RegistroSesiones, DetalleRegistro,
}

/**
 * Guarda todo el estado del prototipo en memoria. Si se cierra la app, se pierde
 * (en la versión real esto vivirá en un servidor).
 */
class EstadoApp : ViewModel() {
    var pantalla by mutableStateOf(Pantalla.Bienvenida)
        private set

    // ----- Usuario -----
    var aceptoAlcance by mutableStateOf(false)
    var temaElegido by mutableStateOf<String?>(null)
    var inquietud by mutableStateOf("")
    var metodoPago by mutableStateOf(metodosDePago.first())
    var orientadorAsignado by mutableStateOf<Orientador?>(null)
        private set
    var sesionActual by mutableStateOf<SesionUsuario?>(null)
        private set
    val historialUsuario = mutableStateListOf<SesionUsuario>()

    // ----- Orientador -----
    var disponible by mutableStateOf(false)
    var solicitudActual by mutableStateOf<SolicitudEntrante?>(null)
        private set
    val historialOrientador = mutableStateListOf<SesionAtendida>().apply {
        addAll(historialOrientadorInicial)
    }
    var aviso by mutableStateOf<String?>(null)
    var registroSeleccionado by mutableStateOf<SesionAtendida?>(null)
        private set
    private var minutosSesionOrientador = 20
    private var horaInicioSesion = ""
    private var indiceSolicitud = 0

    fun ir(destino: Pantalla) {
        pantalla = destino
    }

    /** Qué pasa al tocar "atrás" del teléfono en cada pantalla. */
    fun atras(): Boolean {
        val anterior = when (pantalla) {
            Pantalla.Bienvenida -> return false
            Pantalla.Alcance, Pantalla.InicioUsuario -> Pantalla.Bienvenida
            Pantalla.Tema, Pantalla.Alarma -> Pantalla.InicioUsuario
            Pantalla.Pago -> Pantalla.Tema
            Pantalla.Buscando, Pantalla.Asignado -> Pantalla.InicioUsuario
            Pantalla.Sesion -> return true // no se sale de una sesión con "atrás"
            Pantalla.Resumen, Pantalla.Calificar -> Pantalla.InicioUsuario
            Pantalla.InicioOrientador -> Pantalla.Bienvenida
            Pantalla.NuevaSolicitud -> Pantalla.InicioOrientador
            Pantalla.SesionOrientador, Pantalla.EscribirResumen -> return true
            Pantalla.Ganancias, Pantalla.RegistroSesiones -> Pantalla.InicioOrientador
            Pantalla.DetalleRegistro -> Pantalla.RegistroSesiones
        }
        pantalla = anterior
        return true
    }

    // ----- Flujo del usuario -----
    fun entrarComoUsuario() {
        pantalla = if (aceptoAlcance) Pantalla.InicioUsuario else Pantalla.Alcance
    }

    fun nuevaOrientacion() {
        temaElegido = null
        inquietud = ""
        pantalla = Pantalla.Tema
    }

    fun asignarOrientador() {
        orientadorAsignado = orientadoresSimulados.random()
        pantalla = Pantalla.Asignado
    }

    fun cancelarBusqueda() {
        aviso = "Búsqueda cancelada. No se te cobró nada."
        pantalla = Pantalla.InicioUsuario
    }

    fun terminarSesionUsuario(minutos: Int) {
        val tema = temaElegido ?: "Otro"
        sesionActual = SesionUsuario(
            fecha = hoy() + " · " + minutos + " min",
            tema = tema,
            orientador = orientadorAsignado ?: orientadoresSimulados.first(),
            orientacion = orientacionDeEjemplo(tema),
            servicioRecomendado = servicioRecomendadoDeEjemplo(tema),
        )
        pantalla = Pantalla.Resumen
    }

    fun enviarCalificacion(estrellas: Int) {
        sesionActual?.let { historialUsuario.add(0, it.copy(calificacion = estrellas)) }
        sesionActual = null
        aviso = "¡Gracias por calificar!"
        pantalla = Pantalla.InicioUsuario
    }

    fun verResumen(sesion: SesionUsuario) {
        sesionActual = sesion
        pantalla = Pantalla.Resumen
    }

    // ----- Flujo del orientador -----
    fun llegaSolicitud() {
        solicitudActual = solicitudesSimuladas[indiceSolicitud % solicitudesSimuladas.size]
        indiceSolicitud++
        pantalla = Pantalla.NuevaSolicitud
    }

    fun rechazarSolicitud(porTiempo: Boolean) {
        solicitudActual = null
        aviso = if (porTiempo) "La solicitud pasó al siguiente orientador."
        else "Solicitud rechazada."
        pantalla = Pantalla.InicioOrientador
    }

    fun aceptarSolicitud() {
        horaInicioSesion = horaActual()
        pantalla = Pantalla.SesionOrientador
    }

    fun terminarSesionOrientador(minutos: Int) {
        minutosSesionOrientador = minutos
        pantalla = Pantalla.EscribirResumen
    }

    fun enviarResumenOrientador(orientacion: String, hayAlarma: Boolean, servicio: String) {
        val s = solicitudActual
        if (s != null) {
            historialOrientador.add(
                0,
                SesionAtendida(
                    nombre = s.nombre,
                    documento = s.documento,
                    perfil = s.perfil,
                    fecha = hoy(),
                    hora = horaInicioSesion,
                    duracionMin = minutosSesionOrientador,
                    tema = s.tema,
                    inquietud = s.inquietud,
                    orientacion = orientacion.trim(),
                    senalesAlarma = if (hayAlarma) "Sí, remitido a urgencias" else "Ninguna",
                    servicioRecomendado = servicio,
                ),
            )
        }
        solicitudActual = null
        aviso = "Resumen enviado y guardado en tu registro. Ganaste " + pesos(GANANCIA_ORIENTADOR) + "."
        pantalla = Pantalla.InicioOrientador
    }

    fun verRegistro(registro: SesionAtendida) {
        registroSeleccionado = registro
        pantalla = Pantalla.DetalleRegistro
    }

    fun gananciaHoy(): Int =
        historialOrientador.filter { it.fecha == hoy() }.sumOf { it.ganancia }

    fun sesionesHoy(): Int = historialOrientador.count { it.fecha == hoy() }

    private fun horaActual(): String =
        SimpleDateFormat("h:mm a", Locale("es", "CO")).format(Date())

    private fun hoy(): String =
        SimpleDateFormat("d MMM yyyy", Locale("es", "CO")).format(Date()).replace(".", "")
}

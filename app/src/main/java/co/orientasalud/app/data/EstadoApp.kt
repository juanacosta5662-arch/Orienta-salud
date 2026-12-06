package co.orientasalud.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Pantalla {
    // Cuenta
    Cargando, SinConfigurar, Ingreso, Registro,

    // Usuario (U2-U10 de las maquetas)
    Alcance, InicioUsuario, Tema, Alarma, Pago, Buscando, Asignado, Sesion, EsperandoResumen, Resumen, Calificar,

    // Orientador (O2-O6 de las maquetas)
    InicioOrientador, NuevaSolicitud, SesionOrientador, EscribirResumen, Ganancias,
    RegistroSesiones, DetalleRegistro,
}

/**
 * Cerebro de la app: guarda qué pantalla se ve y habla con Firebase
 * (Authentication para las cuentas y Firestore para solicitudes y registros).
 */
class EstadoApp : ViewModel() {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val solicitudes get() = db.collection("solicitudes")
    private val usuarios get() = db.collection("usuarios")

    var pantalla by mutableStateOf(Pantalla.Cargando)
        private set
    var perfil by mutableStateOf<Perfil?>(null)
        private set
    var ocupado by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
    var aviso by mutableStateOf<String?>(null)

    // ----- Usuario -----
    var temaElegido by mutableStateOf<String?>(null)
    var inquietud by mutableStateOf("")
    var metodoPago by mutableStateOf(metodosDePago.first())
    var solicitudActiva by mutableStateOf<Solicitud?>(null)
        private set
    var resumenVisto by mutableStateOf<Solicitud?>(null)
        private set
    val historialUsuario = mutableStateListOf<Solicitud>()

    // ----- Orientador -----
    var disponible by mutableStateOf(false)
        private set
    val pendientes = mutableStateListOf<Solicitud>()
    var solicitudOrientador by mutableStateOf<Solicitud?>(null)
        private set
    val registros = mutableStateListOf<Solicitud>()
    var registroSeleccionado by mutableStateOf<Solicitud?>(null)
        private set
    private val rechazadas = mutableSetOf<String>()

    private var escuchaHistorial: ListenerRegistration? = null
    private var escuchaSolicitud: ListenerRegistration? = null
    private var escuchaPendientes: ListenerRegistration? = null

    init {
        if (!ConfigFirebase.configurado) {
            pantalla = Pantalla.SinConfigurar
        } else {
            val actual = auth.currentUser
            if (actual == null) pantalla = Pantalla.Ingreso else cargarPerfil(actual.uid)
        }
    }

    fun ir(destino: Pantalla) {
        error = null
        pantalla = destino
    }

    /** Qué pasa al tocar "atrás" del teléfono. Devuelve false para cerrar la app. */
    fun atras(): Boolean {
        val anterior = when (pantalla) {
            Pantalla.Cargando, Pantalla.SinConfigurar, Pantalla.Ingreso,
            Pantalla.Alcance, Pantalla.InicioUsuario, Pantalla.InicioOrientador -> return false
            Pantalla.Registro -> Pantalla.Ingreso
            Pantalla.Tema, Pantalla.Alarma -> Pantalla.InicioUsuario
            Pantalla.Pago -> Pantalla.Tema
            // En medio de una solicitud o sesión no se sale con "atrás".
            Pantalla.Buscando, Pantalla.Asignado, Pantalla.Sesion, Pantalla.EsperandoResumen,
            Pantalla.Calificar, Pantalla.NuevaSolicitud, Pantalla.SesionOrientador,
            Pantalla.EscribirResumen -> return true
            Pantalla.Resumen -> Pantalla.InicioUsuario
            Pantalla.Ganancias, Pantalla.RegistroSesiones -> Pantalla.InicioOrientador
            Pantalla.DetalleRegistro -> Pantalla.RegistroSesiones
        }
        pantalla = anterior
        return true
    }

    // ================================================================ Cuenta

    fun ingresar(correo: String, clave: String) = trabajar {
        val resultado = auth.signInWithEmailAndPassword(correo.trim(), clave).await()
        cargarPerfilAhora(resultado.user!!.uid)
    }

    fun registrarse(
        correo: String, clave: String, nombre: String, documento: String,
        rol: String, profesion: String, tarjeta: String,
    ) = trabajar {
        val resultado = auth.createUserWithEmailAndPassword(correo.trim(), clave).await()
        val uid = resultado.user!!.uid
        val datos = hashMapOf<String, Any>(
            "nombre" to nombre.trim(),
            "documento" to documento.trim(),
            "correo" to correo.trim(),
            "rol" to rol,
            "profesion" to profesion,
            "tarjetaProfesional" to tarjeta.trim(),
            "aceptoAlcance" to false,
            "disponible" to false,
            "creado" to FieldValue.serverTimestamp(),
        )
        usuarios.document(uid).set(datos).await()
        cargarPerfilAhora(uid)
    }

    private fun cargarPerfil(uid: String) = trabajar { cargarPerfilAhora(uid) }

    private suspend fun cargarPerfilAhora(uid: String) {
        val doc = usuarios.document(uid).get().await()
        if (!doc.exists()) {
            auth.signOut()
            pantalla = Pantalla.Ingreso
            error = "No encontramos tu perfil. Crea la cuenta de nuevo."
            return
        }
        val p = doc.aPerfil()
        perfil = p
        empezarEscuchas(p)
        pantalla = when {
            p.esOrientador -> Pantalla.InicioOrientador
            !p.aceptoAlcance -> Pantalla.Alcance
            else -> Pantalla.InicioUsuario
        }
    }

    fun aceptarAlcance() = trabajar {
        val p = perfil ?: return@trabajar
        usuarios.document(p.uid).set(mapOf("aceptoAlcance" to true), SetOptions.merge()).await()
        perfil = p.copy(aceptoAlcance = true)
        pantalla = Pantalla.InicioUsuario
    }

    fun cerrarSesion() {
        if (disponible) cambiarDisponible(false)
        escuchaHistorial?.remove()
        escuchaSolicitud?.remove()
        escuchaPendientes?.remove()
        historialUsuario.clear()
        registros.clear()
        pendientes.clear()
        solicitudActiva = null
        solicitudOrientador = null
        perfil = null
        auth.signOut()
        pantalla = Pantalla.Ingreso
    }

    private fun empezarEscuchas(p: Perfil) {
        escuchaHistorial?.remove()
        val campo = if (p.esOrientador) "orientadorId" else "usuarioId"
        val lista = if (p.esOrientador) registros else historialUsuario
        escuchaHistorial = solicitudes
            .whereEqualTo(campo, p.uid)
            .whereEqualTo("estado", EstadoSolicitud.FINALIZADA)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    error = traducir(e)
                    return@addSnapshotListener
                }
                if (snap != null) {
                    lista.clear()
                    lista.addAll(snap.documents.map { it.aSolicitud() }.sortedByDescending { it.creada })
                }
            }
    }

    // ================================================================ Usuario

    fun nuevaOrientacion() {
        temaElegido = null
        inquietud = ""
        pantalla = Pantalla.Tema
    }

    /** Se llama cuando el pago (simulado) termina: crea la solicitud y empieza a buscar orientador. */
    fun pagarYPedir() = trabajar {
        val p = perfil ?: return@trabajar
        val datos = hashMapOf<String, Any>(
            "usuarioId" to p.uid,
            "usuarioNombre" to p.nombre,
            "usuarioDocumento" to p.documento,
            "tema" to (temaElegido ?: "Otro"),
            "inquietud" to inquietud.trim(),
            "estado" to EstadoSolicitud.BUSCANDO,
            "orientadorId" to "",
            "rechazadaPor" to emptyList<String>(),
            "metodoPago" to metodoPago,
            "precio" to PRECIO_SESION,
            "creada" to FieldValue.serverTimestamp(),
        )
        val ref = solicitudes.add(datos).await()
        escucharSolicitud(ref.id)
        pantalla = Pantalla.Buscando
    }

    fun cancelarBusqueda() {
        val s = solicitudActiva
        escuchaSolicitud?.remove()
        solicitudActiva = null
        if (s != null && s.estado == EstadoSolicitud.BUSCANDO) {
            solicitudes.document(s.id).update("estado", EstadoSolicitud.CANCELADA)
        }
        aviso = "Búsqueda cancelada. No se te cobró nada."
        pantalla = Pantalla.InicioUsuario
    }

    fun terminarSesionUsuario() {
        val s = solicitudActiva ?: return
        if (s.estado == EstadoSolicitud.ASIGNADA) {
            solicitudes.document(s.id).update(
                mapOf("estado" to EstadoSolicitud.RESUMEN_PENDIENTE, "duracionMin" to minutosDesde(s.inicio)),
            )
        }
        if (s.estado == EstadoSolicitud.FINALIZADA) {
            resumenVisto = s
            pantalla = Pantalla.Resumen
        } else {
            pantalla = Pantalla.EsperandoResumen
        }
    }

    fun calificar(estrellas: Int, comentario: String) {
        val s = resumenVisto ?: return
        solicitudes.document(s.id).update(mapOf("calificacion" to estrellas, "comentario" to comentario.trim()))
        escuchaSolicitud?.remove()
        solicitudActiva = null
        resumenVisto = null
        aviso = "¡Gracias por calificar!"
        pantalla = Pantalla.InicioUsuario
    }

    fun verResumen(s: Solicitud) {
        resumenVisto = s
        pantalla = Pantalla.Resumen
    }

    // ================================================================ Orientador

    fun cambiarDisponible(activo: Boolean) {
        val p = perfil ?: return
        disponible = activo
        usuarios.document(p.uid).set(mapOf("disponible" to activo), SetOptions.merge())
        escuchaPendientes?.remove()
        pendientes.clear()
        if (!activo) return
        escuchaPendientes = solicitudes
            .whereEqualTo("estado", EstadoSolicitud.BUSCANDO)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    error = traducir(e)
                    return@addSnapshotListener
                }
                val nuevas = snap?.documents.orEmpty()
                    .filter { doc ->
                        val rechazadaPor = (doc.get("rechazadaPor") as? List<*>).orEmpty()
                        doc.id !in rechazadas && p.uid !in rechazadaPor
                    }
                    .map { it.aSolicitud() }
                    .sortedBy { it.creada ?: Date() }
                pendientes.clear()
                pendientes.addAll(nuevas)
            }
    }

    fun verSolicitud(s: Solicitud) {
        solicitudOrientador = s
        pantalla = Pantalla.NuevaSolicitud
    }

    fun rechazarSolicitud(porTiempo: Boolean) {
        val s = solicitudOrientador
        val p = perfil
        if (s != null && p != null) {
            rechazadas.add(s.id)
            pendientes.removeAll { it.id == s.id }
            solicitudes.document(s.id).update("rechazadaPor", FieldValue.arrayUnion(p.uid))
        }
        solicitudOrientador = null
        aviso = if (porTiempo) "La solicitud pasó al siguiente orientador." else "Solicitud rechazada."
        pantalla = Pantalla.InicioOrientador
    }

    fun aceptarSolicitud() {
        val s = solicitudOrientador ?: return
        val p = perfil ?: return
        val ref = solicitudes.document(s.id)
        ocupado = true
        viewModelScope.launch {
            try {
                db.runTransaction { tx ->
                    val actual = tx.get(ref)
                    if (actual.getString("estado") != EstadoSolicitud.BUSCANDO) {
                        throw IllegalStateException("tomada")
                    }
                    tx.update(
                        ref,
                        mapOf(
                            "estado" to EstadoSolicitud.ASIGNADA,
                            "orientadorId" to p.uid,
                            "orientadorNombre" to p.nombre,
                            "orientadorProfesion" to p.profesion,
                            "orientadorTarjeta" to p.tarjetaProfesional,
                            "inicio" to FieldValue.serverTimestamp(),
                        ),
                    )
                    true
                }.await()
                escucharSolicitud(s.id)
                pantalla = Pantalla.SesionOrientador
            } catch (e: Exception) {
                rechazadas.add(s.id)
                pendientes.removeAll { it.id == s.id }
                solicitudOrientador = null
                aviso = "Otro orientador ya tomó esta solicitud o la cancelaron."
                pantalla = Pantalla.InicioOrientador
            } finally {
                ocupado = false
            }
        }
    }

    fun terminarSesionOrientador() {
        val s = solicitudOrientador ?: return
        if (s.estado == EstadoSolicitud.ASIGNADA) {
            solicitudes.document(s.id).update(
                mapOf("estado" to EstadoSolicitud.RESUMEN_PENDIENTE, "duracionMin" to minutosDesde(s.inicio)),
            )
        }
        pantalla = Pantalla.EscribirResumen
    }

    fun enviarResumen(orientacion: String, hayAlarma: Boolean, servicio: String) = trabajar {
        val s = solicitudOrientador ?: return@trabajar
        val duracion = if (s.duracionMin > 0) s.duracionMin else minutosDesde(s.inicio)
        solicitudes.document(s.id).update(
            mapOf(
                "orientacion" to orientacion.trim(),
                "senalesAlarma" to if (hayAlarma) "Sí, remitido a urgencias" else "Ninguna",
                "servicioRecomendado" to servicio,
                "estado" to EstadoSolicitud.FINALIZADA,
                "duracionMin" to duracion,
                "fin" to FieldValue.serverTimestamp(),
            ),
        ).await()
        escuchaSolicitud?.remove()
        solicitudOrientador = null
        aviso = "Resumen enviado y guardado en tu registro. Ganaste " + pesos(GANANCIA_ORIENTADOR) + "."
        pantalla = Pantalla.InicioOrientador
    }

    fun verRegistro(r: Solicitud) {
        registroSeleccionado = r
        pantalla = Pantalla.DetalleRegistro
    }

    fun gananciaHoy(): Int = sesionesHoy() * GANANCIA_ORIENTADOR

    fun sesionesHoy(): Int {
        val formato = SimpleDateFormat("yyyyMMdd", Locale.US)
        val hoy = formato.format(Date())
        return registros.count { r -> r.creada?.let { formato.format(it) } == hoy }
    }

    // ================================================================ Comunes

    /** Escucha en tiempo real los cambios de una solicitud (la otra persona puede cambiarla). */
    private fun escucharSolicitud(id: String) {
        escuchaSolicitud?.remove()
        escuchaSolicitud = solicitudes.document(id).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            val s = snap.aSolicitud()
            if (perfil?.esOrientador == true) alCambiarComoOrientador(s) else alCambiarComoUsuario(s)
        }
    }

    private fun alCambiarComoUsuario(s: Solicitud) {
        solicitudActiva = s
        when (s.estado) {
            EstadoSolicitud.ASIGNADA ->
                if (pantalla == Pantalla.Buscando) pantalla = Pantalla.Asignado
            EstadoSolicitud.RESUMEN_PENDIENTE ->
                if (pantalla == Pantalla.Sesion || pantalla == Pantalla.Asignado) {
                    aviso = "El orientador terminó la sesión."
                    pantalla = Pantalla.EsperandoResumen
                }
            EstadoSolicitud.FINALIZADA ->
                if (pantalla == Pantalla.Sesion || pantalla == Pantalla.EsperandoResumen || pantalla == Pantalla.Asignado) {
                    resumenVisto = s
                    pantalla = Pantalla.Resumen
                }
        }
    }

    private fun alCambiarComoOrientador(s: Solicitud) {
        solicitudOrientador = s
        if (s.estado == EstadoSolicitud.RESUMEN_PENDIENTE && pantalla == Pantalla.SesionOrientador) {
            aviso = "El usuario terminó la sesión. Escribe el resumen."
            pantalla = Pantalla.EscribirResumen
        }
    }

    private fun minutosDesde(inicio: Date?): Int {
        if (inicio == null) return 1
        val min = ((Date().time - inicio.time) / 60_000L).toInt() + 1
        return min.coerceIn(1, 20)
    }

    /** Ejecuta una tarea con Firebase mostrando "cargando" y traduciendo los errores. */
    private fun trabajar(tarea: suspend () -> Unit) {
        error = null
        ocupado = true
        viewModelScope.launch {
            try {
                tarea()
            } catch (e: Exception) {
                error = traducir(e)
                if (pantalla == Pantalla.Cargando) pantalla = Pantalla.Ingreso
            } finally {
                ocupado = false
            }
        }
    }

    private fun traducir(e: Exception): String = when (e) {
        is FirebaseAuthUserCollisionException -> "Ya existe una cuenta con ese correo. Ingresa con tu clave."
        is FirebaseAuthWeakPasswordException -> "La clave es muy corta: usa al menos 6 caracteres."
        is FirebaseAuthInvalidUserException -> "No hay una cuenta con ese correo."
        is FirebaseAuthInvalidCredentialsException -> "El correo o la clave no son correctos."
        is FirebaseFirestoreException -> when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Sin permiso en la base de datos. Revisa las reglas de Firestore."
            FirebaseFirestoreException.Code.UNAVAILABLE -> "Sin conexión a internet. Intenta de nuevo."
            else -> "Error de la base de datos: " + e.code.name
        }
        else -> "Algo salió mal: " + (e.message ?: e.javaClass.simpleName)
    }
}

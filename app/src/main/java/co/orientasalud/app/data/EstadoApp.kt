package co.orientasalud.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Pantalla {
    // Cuenta
    Cargando, SinConfigurar, Ingreso, Registro,

    // Usuario (U2-U10 de las maquetas)
    Alcance, InicioUsuario, Tema, Alarma, ElegirOrientador, Pago, EsperandoPago, Buscando, Asignado, Sesion, EsperandoResumen, Resumen, Calificar,

    // Orientador (O2-O6 de las maquetas)
    InicioOrientador, NuevaSolicitud, SesionOrientador, EscribirResumen, Ganancias,
    RegistroSesiones, DetalleRegistro,

    // Validación de orientadores (v0.6)
    MiVerificacion, Admin, AdminDetalle,

    // Pagos a orientadores (v0.8)
    CuentaPago, CuentaCobro, AdminPagos,

    // Textos legales (v0.9)
    Legal,
}

/**
 * Cerebro de la app: guarda qué pantalla se ve y habla con Firebase
 * (Authentication para las cuentas y Firestore para solicitudes y registros).
 */
class EstadoApp(app: Application) : AndroidViewModel(app) {
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val solicitudes get() = db.collection("solicitudes")
    private val usuarios get() = db.collection("usuarios")
    private val orientadores get() = db.collection("orientadores")
    private val verificaciones get() = db.collection("verificaciones")
    private fun archivosDe(uid: String) = db.collection("documentos").document(uid).collection("archivos")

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
    /** Enlace de la página de pago de Wompi que la pantalla debe abrir (se borra al abrirlo). */
    var enlacePagoPorAbrir by mutableStateOf<String?>(null)
    /** Último enlace de pago, por si la persona cerró la página sin pagar. */
    private var ultimoEnlacePago: String? = null
    var revisandoPago by mutableStateOf(false)
        private set
    var solicitudActiva by mutableStateOf<Solicitud?>(null)
        private set
    var resumenVisto by mutableStateOf<Solicitud?>(null)
        private set
    val historialUsuario = mutableStateListOf<Solicitud>()

    /** Orientadores con el interruptor "disponible" encendido (la pantalla filtra los que siguen conectados). */
    val orientadoresConectados = mutableStateListOf<Orientador>()

    /** El orientador que el usuario eligió. null = "el primero disponible". */
    var orientadorElegido by mutableStateOf<Orientador?>(null)

    /** Perfil público del orientador asignado (para mostrar su calificación). */
    var orientadorAsignado by mutableStateOf<Orientador?>(null)
        private set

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

    // ----- Validación del orientador -----
    /** Mi solicitud de validación (null = aún no la he enviado). */
    var miVerificacion by mutableStateOf<Verificacion?>(null)
        private set
    /** Mi perfil público: dice si el administrador me aprobó y hasta cuándo. */
    var miPerfilPublico by mutableStateOf<Orientador?>(null)
        private set
    val misDocumentos = mutableStateListOf<DocumentoSubido>()
    /** Tipo de documento que se está subiendo en este momento. */
    var subiendo by mutableStateOf<TipoDocumento?>(null)
        private set

    // ----- Administrador -----
    val listaVerificaciones = mutableStateListOf<Verificacion>()
    var verificacionVista by mutableStateOf<Verificacion?>(null)
        private set
    /** Documentos del orientador que el administrador está revisando, ya listos para verse. */
    val documentosVistos = mutableStateListOf<Pair<DocumentoSubido, List<Bitmap>>>()
    var cargandoDocumentos by mutableStateOf(false)
        private set

    private var escuchaMiVerificacion: ListenerRegistration? = null
    private var escuchaMiPerfilPublico: ListenerRegistration? = null
    private var escuchaMisDocumentos: ListenerRegistration? = null
    private var escuchaAdmin: ListenerRegistration? = null

    // ----- Pagos a orientadores -----
    private val cuentasPago get() = db.collection("cuentasPago")
    private val liquidaciones get() = db.collection("liquidaciones")
    /** Cuenta donde este orientador recibe sus pagos (null = aún no la registra). */
    var miCuentaPago by mutableStateOf<CuentaPago?>(null)
        private set
    /** Pagos ya hechos a este orientador, el más reciente primero. */
    val misLiquidaciones = mutableStateListOf<Liquidacion>()
    /** Administrador: lo que se le debe a cada orientador. */
    val porPagar = mutableStateListOf<PorPagar>()
    /** Administrador: pagos ya hechos a todos los orientadores. */
    val liquidacionesAdmin = mutableStateListOf<Liquidacion>()
    var cargandoPagos by mutableStateOf(false)
        private set
    /** Cuenta de cobro que se está viendo y a qué pantalla se vuelve. */
    var liquidacionVista by mutableStateOf<Liquidacion?>(null)
        private set
    private var volverDeCobro = Pantalla.Ganancias
    private var escuchaMiCuentaPago: ListenerRegistration? = null
    private var escuchaMisLiquidaciones: ListenerRegistration? = null
    private var escuchaLiquidacionesAdmin: ListenerRegistration? = null

    private var escuchaHistorial: ListenerRegistration? = null
    private var escuchaSolicitud: ListenerRegistration? = null
    private var escuchaPendientes: ListenerRegistration? = null
    private var escuchaPendientesElegido: ListenerRegistration? = null
    private var escuchaOrientadores: ListenerRegistration? = null
    private var latido: Job? = null
    private var pendientesGenerales = emptyList<Solicitud>()
    private var pendientesParaMi = emptyList<Solicitud>()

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
            Pantalla.ElegirOrientador ->
                if (solicitudActiva?.estado == EstadoSolicitud.BUSCANDO) Pantalla.Buscando else Pantalla.Tema
            Pantalla.Pago -> Pantalla.ElegirOrientador
            // En medio de una solicitud o sesión no se sale con "atrás".
            Pantalla.EsperandoPago,
            Pantalla.Buscando, Pantalla.Asignado, Pantalla.Sesion, Pantalla.EsperandoResumen,
            Pantalla.Calificar, Pantalla.NuevaSolicitud, Pantalla.SesionOrientador,
            Pantalla.EscribirResumen -> return true
            Pantalla.Resumen -> Pantalla.InicioUsuario
            Pantalla.Ganancias, Pantalla.RegistroSesiones -> Pantalla.InicioOrientador
            Pantalla.DetalleRegistro -> Pantalla.RegistroSesiones
            Pantalla.MiVerificacion -> if (orientadorHabilitado) Pantalla.InicioOrientador else return false
            Pantalla.Admin -> inicio()
            Pantalla.AdminDetalle -> Pantalla.Admin
            Pantalla.CuentaPago -> Pantalla.Ganancias
            Pantalla.CuentaCobro -> volverDeCobro
            Pantalla.AdminPagos -> inicio()
            Pantalla.Legal -> inicio()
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
        rol: String, profesion: String, tarjeta: String, aceptacion: Aceptacion,
    ) = trabajar {
        if (!aceptacion.completa(rol == Rol.ORIENTADOR)) {
            error = "Debes aceptar los textos obligatorios para crear la cuenta."
            return@trabajar
        }
        val resultado = auth.createUserWithEmailAndPassword(correo.trim(), clave).await()
        val uid = resultado.user!!.uid
        val datos = hashMapOf<String, Any>(
            "nombre" to nombre.trim(),
            "documento" to documento.trim(),
            "correo" to correo.trim(),
            "rol" to rol,
            "profesion" to profesion,
            "tarjetaProfesional" to tarjeta.trim(),
            "aceptoAlcance" to (rol == Rol.USUARIO),
            "legal" to mapaLegal(aceptacion),
            "disponible" to false,
            "creado" to FieldValue.serverTimestamp(),
        )
        usuarios.document(uid).set(datos).await()
        guardarConstancia(uid, rol, aceptacion)
        if (rol == Rol.ORIENTADOR) {
            orientadores.document(uid).set(
                mapOf(
                    "nombre" to nombre.trim(),
                    "profesion" to profesion,
                    "tarjeta" to tarjeta.trim(),
                    "disponible" to false,
                    "enSesion" to false,
                    "promedio" to 0.0,
                    "calificaciones" to 0,
                    "sesiones" to 0,
                    "verificado" to false,
                ),
            ).await()
        }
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
        // ¿Es administrador? Solo el dueño puede leer su propia entrada en "admins".
        val esAdmin = try {
            db.collection("admins").document(uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
        val p = doc.aPerfil().copy(esAdmin = esAdmin)
        perfil = p
        if (p.esOrientador) {
            // Cuentas creadas antes de la v0.5 no tenían perfil público: se crea o actualiza aquí.
            orientadores.document(p.uid).set(
                mapOf(
                    "nombre" to p.nombre,
                    "profesion" to p.profesion,
                    "tarjeta" to p.tarjetaProfesional,
                    "disponible" to false,
                    "enSesion" to false,
                ),
                SetOptions.merge(),
            )
            miPerfilPublico = try {
                orientadores.document(p.uid).get().await().takeIf { it.exists() }?.aOrientador()
            } catch (_: Exception) {
                null
            }
            escucharMiValidacion(p.uid)
            escucharMisPagos(p.uid)
        }
        empezarEscuchas(p)
        pantalla = when {
            // Textos legales sin aceptar o con versión vieja: primero se aceptan (usuarios y orientadores).
            p.legalVersion != Legal.VERSION -> Pantalla.Alcance
            else -> inicio()
        }
    }

    /** Acepta la versión vigente de los textos legales (cuentas viejas o textos actualizados). */
    fun aceptarAlcance(aceptacion: Aceptacion) = trabajar {
        val p = perfil ?: return@trabajar
        if (!aceptacion.completa(p.esOrientador)) {
            error = "Debes aceptar los textos obligatorios para continuar."
            return@trabajar
        }
        usuarios.document(p.uid).set(
            mapOf("aceptoAlcance" to true, "legal" to mapaLegal(aceptacion)),
            SetOptions.merge(),
        ).await()
        guardarConstancia(p.uid, p.rol, aceptacion)
        perfil = p.copy(
            aceptoAlcance = true,
            legalVersion = Legal.VERSION,
            legalFecha = Date(),
            legalComunicaciones = aceptacion.comunicaciones,
        )
        pantalla = inicio()
    }

    private fun mapaLegal(a: Aceptacion) = mapOf(
        "version" to Legal.VERSION,
        "fecha" to FieldValue.serverTimestamp(),
        "comunicaciones" to a.comunicaciones,
    )

    /**
     * Constancia de la autorización (art. 9, Ley 1581): un registro por cada aceptación que nadie
     * puede cambiar ni borrar desde la app (ver firestore.rules).
     */
    private suspend fun guardarConstancia(uid: String, rol: String, a: Aceptacion) {
        usuarios.document(uid).collection("aceptaciones").add(
            mapOf(
                "version" to Legal.VERSION,
                "fecha" to FieldValue.serverTimestamp(),
                "rol" to rol,
                "datos" to a.datos,
                "terminos" to a.terminos,
                "consentimiento" to a.consentimiento,
                "confidencialidad" to a.confidencialidad,
                "comunicaciones" to a.comunicaciones,
                "app" to co.orientasalud.app.BuildConfig.VERSION_NAME,
            ),
        ).await()
    }

    fun cerrarSesion() {
        if (disponible) cambiarDisponible(false)
        escuchaHistorial?.remove()
        escuchaSolicitud?.remove()
        escuchaPendientes?.remove()
        escuchaPendientesElegido?.remove()
        escuchaOrientadores?.remove()
        escuchaMiVerificacion?.remove()
        escuchaMiPerfilPublico?.remove()
        escuchaMisDocumentos?.remove()
        escuchaAdmin?.remove()
        escuchaMiCuentaPago?.remove()
        escuchaMisLiquidaciones?.remove()
        escuchaLiquidacionesAdmin?.remove()
        miCuentaPago = null
        misLiquidaciones.clear()
        porPagar.clear()
        liquidacionesAdmin.clear()
        latido?.cancel()
        miVerificacion = null
        miPerfilPublico = null
        misDocumentos.clear()
        listaVerificaciones.clear()
        verificacionVista = null
        documentosVistos.clear()
        orientadoresConectados.clear()
        orientadorElegido = null
        orientadorAsignado = null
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
                    if (p.esOrientador) publicarEstadisticas(p.uid)
                }
            }
        if (!p.esOrientador) escucharOrientadores()
    }

    /** El usuario ve en tiempo real qué orientadores tienen el interruptor encendido. */
    private fun escucharOrientadores() {
        escuchaOrientadores?.remove()
        escuchaOrientadores = orientadores
            .whereEqualTo("disponible", true)
            .whereEqualTo("verificado", true)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    error = traducir(e)
                    return@addSnapshotListener
                }
                if (snap != null) {
                    orientadoresConectados.clear()
                    orientadoresConectados.addAll(snap.documents.map { it.aOrientador() })
                }
            }
    }

    /** El orientador publica su calificación promedio y número de sesiones, calculados de su registro. */
    private fun publicarEstadisticas(uid: String) {
        val calificadas = registros.filter { it.calificacion > 0 }
        val promedio = if (calificadas.isEmpty()) 0.0 else calificadas.map { it.calificacion }.average()
        orientadores.document(uid).set(
            mapOf(
                "promedio" to promedio,
                "calificaciones" to calificadas.size,
                "sesiones" to registros.size,
            ),
            SetOptions.merge(),
        )
    }

    // ================================================================ Usuario

    fun nuevaOrientacion() {
        temaElegido = null
        inquietud = ""
        orientadorElegido = null
        pantalla = Pantalla.Tema
    }

    /**
     * Paso "Pagar": crea la solicitud en "pago_pendiente" (los orientadores aún no la ven),
     * pide al servidor el enlace de Wompi y lo abre. Cuando Wompi aprueba, el servidor pasa
     * la solicitud a "buscando" y la escucha lleva a la pantalla de búsqueda.
     */
    fun iniciarPago() = trabajar {
        val p = perfil ?: return@trabajar
        if (!ConfigVideo.configurado) throw IllegalStateException("falta la dirección del servidor (ConfigVideo.SERVIDOR_LLAVES)")
        val existente = solicitudActiva?.takeIf { it.estado == EstadoSolicitud.PAGO_PENDIENTE }?.id
        val id: String = existente ?: run {
            val datos = hashMapOf<String, Any>(
                "usuarioId" to p.uid,
                "usuarioNombre" to p.nombre,
                "usuarioDocumento" to p.documento,
                "tema" to (temaElegido ?: "Otro"),
                "inquietud" to inquietud.trim(),
                "estado" to EstadoSolicitud.PAGO_PENDIENTE,
                "orientadorId" to "",
                "rechazadaPor" to emptyList<String>(),
                "orientadorElegidoId" to (orientadorElegido?.uid ?: ""),
                "orientadorElegidoNombre" to (orientadorElegido?.nombre ?: ""),
                "precio" to PRECIO_SESION,
                "creada" to FieldValue.serverTimestamp(),
            )
            val ref = solicitudes.add(datos).await()
            escucharSolicitud(ref.id)
            ref.id
        }
        val url = try {
            pedirEnlacePago(id)
        } catch (e: Exception) {
            throw IllegalStateException("no se pudo preparar el pago (" + (e.message ?: "sin conexión") + ")")
        }
        ultimoEnlacePago = url
        enlacePagoPorAbrir = url
        pantalla = Pantalla.EsperandoPago
    }

    /** Vuelve a abrir la página de pago (si la cerró) o pide un enlace nuevo (si el pago fue rechazado). */
    fun abrirPagoOtraVez() {
        val s = solicitudActiva
        val enlace = ultimoEnlacePago
        if (s?.pagoEstado == "rechazado" || enlace == null) iniciarPago() else enlacePagoPorAbrir = enlace
    }

    /** Pregunta al servidor si Wompi ya aprobó el pago (al volver a la app o al tocar "Ya pagué"). */
    fun revisarPago(silencioso: Boolean = false) {
        val s = solicitudActiva ?: return
        if (s.estado != EstadoSolicitud.PAGO_PENDIENTE || revisandoPago) return
        revisandoPago = true
        viewModelScope.launch {
            try {
                val pago = revisarPagoEnServidor(s.id)
                if (!silencioso && pago != "aprobado") {
                    aviso = when (pago) {
                        "rechazado" -> "Wompi no aprobó el pago."
                        "en_proceso" -> "Wompi todavía está procesando tu pago. Te avisamos al aprobarse."
                        else -> "Aún no vemos tu pago. Si ya pagaste, espera unos segundos y revisa de nuevo."
                    }
                }
            } catch (e: Exception) {
                if (!silencioso) error = "No se pudo revisar el pago: " + (e.message ?: "sin conexión")
            } finally {
                revisandoPago = false
            }
        }
    }

    /** La persona volvió a la app (desde la página de Wompi u otra app). */
    fun alVolverALaApp() {
        if (pantalla == Pantalla.EsperandoPago) revisarPago(silencioso = true)
    }

    /**
     * Mientras se busca: cambia a quién va la solicitud.
     * null = la ve cualquier orientador disponible (el primero que acepte).
     */
    fun cambiarOrientadorElegido(o: Orientador?) {
        val s = solicitudActiva ?: return
        if (s.estado != EstadoSolicitud.BUSCANDO) return
        orientadorElegido = o
        solicitudes.document(s.id).update(
            mapOf(
                "orientadorElegidoId" to (o?.uid ?: ""),
                "orientadorElegidoNombre" to (o?.nombre ?: ""),
            ),
        )
        aviso = if (o == null) "Ahora tu solicitud les llega a todos los orientadores disponibles."
        else "Enviamos tu solicitud a " + o.nombre + "."
        pantalla = Pantalla.Buscando
    }

    /** En el paso de elegir: guarda la elección y sigue al pago, o cambia la solicitud si ya se pagó. */
    fun confirmarOrientador(o: Orientador?) {
        if (solicitudActiva?.estado == EstadoSolicitud.BUSCANDO) {
            cambiarOrientadorElegido(o)
        } else {
            orientadorElegido = o
            ir(Pantalla.Pago)
        }
    }

    fun cancelarBusqueda() {
        val s = solicitudActiva
        escuchaSolicitud?.remove()
        solicitudActiva = null
        val yaPago = s?.estado == EstadoSolicitud.BUSCANDO
        if (s != null && (s.estado == EstadoSolicitud.BUSCANDO || s.estado == EstadoSolicitud.PAGO_PENDIENTE)) {
            solicitudes.document(s.id).update("estado", EstadoSolicitud.CANCELADA)
        }
        ultimoEnlacePago = null
        aviso = if (yaPago) "Búsqueda cancelada. Te devolveremos los " + pesos(PRECIO_SESION) + " en los próximos días hábiles."
        else "Pago cancelado. No se te cobró nada."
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
        orientadorAsignado = null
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
        if (activo && !orientadorHabilitado) {
            aviso = "Aún no puedes atender: tu validación no está aprobada o venció."
            pantalla = Pantalla.MiVerificacion
            return
        }
        disponible = activo
        usuarios.document(p.uid).set(mapOf("disponible" to activo), SetOptions.merge())
        orientadores.document(p.uid).set(
            mapOf("disponible" to activo, "enSesion" to false, "ultimaSenal" to FieldValue.serverTimestamp()),
            SetOptions.merge(),
        )
        escuchaPendientes?.remove()
        escuchaPendientesElegido?.remove()
        latido?.cancel()
        pendientesGenerales = emptyList()
        pendientesParaMi = emptyList()
        pendientes.clear()
        if (!activo) return

        // Cada minuto la app avisa "sigo conectado". Si se cierra, el usuario deja de verlo a los 3 minutos.
        latido = viewModelScope.launch {
            while (true) {
                delay(60_000)
                if (!orientadorHabilitado) {
                    aviso = "Tu validación venció. Actualiza tus documentos para seguir atendiendo."
                    cambiarDisponible(false)
                    break
                }
                orientadores.document(p.uid).set(
                    mapOf("ultimaSenal" to FieldValue.serverTimestamp()), SetOptions.merge(),
                )
            }
        }

        val base = solicitudes.whereEqualTo("estado", EstadoSolicitud.BUSCANDO)
        // Solicitudes para "el primero disponible".
        escuchaPendientes = base.whereEqualTo("orientadorElegidoId", "")
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    error = traducir(e)
                    return@addSnapshotListener
                }
                pendientesGenerales = snap?.documents.orEmpty().map { it.aSolicitud() }
                juntarPendientes(p.uid)
            }
        // Solicitudes de usuarios que me eligieron a mí.
        escuchaPendientesElegido = base.whereEqualTo("orientadorElegidoId", p.uid)
            .addSnapshotListener { snap, e ->
                if (e != null) {
                    error = traducir(e)
                    return@addSnapshotListener
                }
                pendientesParaMi = snap?.documents.orEmpty().map { it.aSolicitud() }
                juntarPendientes(p.uid)
            }
    }

    /** Une las dos listas: primero las que me eligieron a mí, luego las generales por orden de llegada. */
    private fun juntarPendientes(uid: String) {
        val visibles = { s: Solicitud -> s.id !in rechazadas && uid !in s.rechazadaPor }
        val nuevas = pendientesParaMi.filter(visibles).sortedBy { it.creada ?: Date() } +
            pendientesGenerales.filter(visibles).sortedBy { it.creada ?: Date() }
        pendientes.clear()
        pendientes.addAll(nuevas)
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
                orientadores.document(p.uid).set(mapOf("enSesion" to true), SetOptions.merge())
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
        perfil?.let { orientadores.document(it.uid).set(mapOf("enSesion" to false), SetOptions.merge()) }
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

    // ================================================================ Validación del orientador

    /** Aprobado por el administrador y con la revisión anual al día. */
    val orientadorHabilitado: Boolean get() = miPerfilPublico?.habilitado() == true

    private fun inicio(): Pantalla = when {
        perfil?.esOrientador == true && orientadorHabilitado -> Pantalla.InicioOrientador
        perfil?.esOrientador == true -> Pantalla.MiVerificacion
        else -> Pantalla.InicioUsuario
    }

    fun irAInicio() = ir(inicio())

    private fun escucharMiValidacion(uid: String) {
        escuchaMiVerificacion?.remove()
        escuchaMiVerificacion = verificaciones.document(uid).addSnapshotListener { snap, _ ->
            miVerificacion = snap?.takeIf { it.exists() }?.aVerificacion()
        }
        escuchaMiPerfilPublico?.remove()
        escuchaMiPerfilPublico = orientadores.document(uid).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) return@addSnapshotListener
            val antes = orientadorHabilitado
            miPerfilPublico = snap.aOrientador()
            val ahora = orientadorHabilitado
            if (!antes && ahora && pantalla == Pantalla.MiVerificacion) {
                aviso = "¡Tu validación fue aprobada! Ya puedes activarte y atender."
                pantalla = Pantalla.InicioOrientador
            }
            if (antes && !ahora) {
                if (disponible) cambiarDisponible(false)
                if (pantalla == Pantalla.InicioOrientador) pantalla = Pantalla.MiVerificacion
            }
        }
        escuchaMisDocumentos?.remove()
        escuchaMisDocumentos = archivosDe(uid).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            misDocumentos.clear()
            misDocumentos.addAll(snap.documents.mapNotNull { it.aDocumentoSubido() })
        }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.aDocumentoSubido(): DocumentoSubido? {
        val tipo = TipoDocumento.de(id) ?: return null
        return DocumentoSubido(
            tipo = tipo,
            nombreArchivo = getString("nombreArchivo") ?: "",
            mime = getString("mime") ?: "",
            tamanoKb = ((getBlob("datos")?.toBytes()?.size ?: 0) / 1024),
            subido = getTimestamp("subido")?.toDate(),
        )
    }

    /** Comprime la foto o revisa el PDF y lo guarda en Firestore. Solo lo ven el dueño y el administrador. */
    fun subirDocumento(tipo: TipoDocumento, uri: Uri) {
        val p = perfil ?: return
        error = null
        subiendo = tipo
        viewModelScope.launch {
            try {
                val archivo = withContext(Dispatchers.IO) { Archivos.preparar(getApplication<Application>(), uri) }
                archivosDe(p.uid).document(tipo.clave).set(
                    mapOf(
                        "tipo" to tipo.clave,
                        "nombreArchivo" to archivo.nombre,
                        "mime" to archivo.mime,
                        "datos" to Blob.fromBytes(archivo.bytes),
                        "subido" to FieldValue.serverTimestamp(),
                    ),
                ).await()
                aviso = tipo.titulo + " subido."
            } catch (e: Archivos.ArchivoNoValido) {
                error = e.message
            } catch (e: Exception) {
                error = traducir(e)
            } finally {
                subiendo = null
            }
        }
    }

    /** Puede enviar (o reenviar) sus documentos a revisión. */
    val puedeEnviarARevision: Boolean
        get() {
            val v = miVerificacion
            val completos = TipoDocumento.entries.all { t -> misDocumentos.any { it.tipo == t } }
            val estadoPermite = v == null || v.estado != EstadoVerificacion.PENDIENTE &&
                (v.estado != EstadoVerificacion.APROBADO || v.porVencer() || v.vencida())
            return completos && estadoPermite
        }

    /** Corrige cédula, profesión o tarjeta (por ejemplo, después de un rechazo). */
    fun corregirDatos(documento: String, profesion: String, tarjeta: String) = trabajar {
        val p = perfil ?: return@trabajar
        val nuevo = p.copy(documento = documento.trim(), profesion = profesion, tarjetaProfesional = tarjeta.trim())
        usuarios.document(p.uid).set(
            mapOf("documento" to nuevo.documento, "profesion" to nuevo.profesion, "tarjetaProfesional" to nuevo.tarjetaProfesional),
            SetOptions.merge(),
        ).await()
        orientadores.document(p.uid).set(
            mapOf("profesion" to nuevo.profesion, "tarjeta" to nuevo.tarjetaProfesional), SetOptions.merge(),
        ).await()
        perfil = nuevo
        aviso = "Datos actualizados. Recuerda enviarlos a revisión."
    }

    fun enviarARevision() = trabajar {
        val p = perfil ?: return@trabajar
        verificaciones.document(p.uid).set(
            mapOf(
                "nombre" to p.nombre,
                "documento" to p.documento,
                "profesion" to p.profesion,
                "tarjeta" to p.tarjetaProfesional,
                "correo" to (auth.currentUser?.email ?: ""),
                "estado" to EstadoVerificacion.PENDIENTE,
                "enviada" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
        aviso = "Documentos enviados. Te avisaremos aquí cuando los revisen."
    }

    // ================================================================ Administrador

    /** Código de la cuenta (UID): es el que va como ID del documento en la colección "admins". */
    val miUid: String get() = auth.currentUser?.uid ?: ""

    /**
     * Vuelve a preguntar a Firebase si esta cuenta es administradora (sin cerrar sesión)
     * y, si lo es, abre el panel. Si no, explica qué revisar.
     */
    fun comprobarAdmin() {
        val p = perfil ?: return
        error = null
        ocupado = true
        viewModelScope.launch {
            try {
                val doc = db.collection("admins").document(p.uid)
                    .get(com.google.firebase.firestore.Source.SERVER).await()
                if (doc.exists()) {
                    perfil = p.copy(esAdmin = true)
                    abrirAdmin()
                } else {
                    error = "Esta cuenta no está en la colección admins. En Firebase, el ID del documento debe ser exactamente: " + p.uid
                }
            } catch (e: Exception) {
                error = "No se pudo comprobar si eres administrador (" + traducir(e) +
                    "). Revisa que publicaste las reglas v0.6."
            } finally {
                ocupado = false
            }
        }
    }

    fun abrirAdmin() {
        if (perfil?.esAdmin != true) return
        escuchaAdmin?.remove()
        escuchaAdmin = verificaciones.addSnapshotListener { snap, e ->
            if (e != null) {
                error = traducir(e)
                return@addSnapshotListener
            }
            listaVerificaciones.clear()
            listaVerificaciones.addAll(snap?.documents.orEmpty().map { it.aVerificacion() })
            verificacionVista?.let { v -> verificacionVista = listaVerificaciones.firstOrNull { it.uid == v.uid } ?: v }
        }
        ir(Pantalla.Admin)
    }

    fun verVerificacion(v: Verificacion) {
        verificacionVista = v
        documentosVistos.clear()
        cargandoDocumentos = true
        ir(Pantalla.AdminDetalle)
        viewModelScope.launch {
            try {
                val docs = archivosDe(v.uid).get().await().documents
                val listos = withContext(Dispatchers.Default) {
                    docs.mapNotNull<com.google.firebase.firestore.DocumentSnapshot, Pair<DocumentoSubido, List<Bitmap>>> { d ->
                        val info = d.aDocumentoSubido() ?: return@mapNotNull null
                        val bytes = d.getBlob("datos")?.toBytes() ?: return@mapNotNull null
                        val imagenes: List<Bitmap> = try {
                            Archivos.aImagenes(getApplication<Application>(), bytes, info.mime)
                        } catch (_: Exception) {
                            emptyList()
                        }
                        Pair(info, imagenes)
                    }.sortedBy { par -> par.first.tipo.ordinal }
                }
                if (verificacionVista?.uid == v.uid) documentosVistos.addAll(listos)
            } catch (e: Exception) {
                error = traducir(e)
            } finally {
                cargandoDocumentos = false
            }
        }
    }

    /**
     * Guarda la decisión del administrador: quién, cuándo, qué revisó y el motivo.
     * Aprobar da vigencia por un año; rechazar o suspender oculta al orientador de inmediato.
     */
    fun decidir(accion: String, revisado: List<String>, motivo: String) = trabajar {
        val p = perfil ?: return@trabajar
        val v = verificacionVista ?: return@trabajar
        val ahora = Timestamp.now()
        val aprobado = accion == EstadoVerificacion.APROBADO
        val vence = Timestamp(Date(ahora.toDate().time + DIAS_VIGENCIA_VERIFICACION * 86_400_000L))
        val datos = mutableMapOf<String, Any>(
            "estado" to accion,
            "motivo" to motivo.trim(),
            "revisado" to revisado,
            "revisadoPor" to p.uid,
            "revisadoNombre" to p.nombre,
            "revisadoEn" to FieldValue.serverTimestamp(),
            "historial" to FieldValue.arrayUnion(
                mapOf(
                    "accion" to accion,
                    "porUid" to p.uid,
                    "porNombre" to p.nombre,
                    "fecha" to ahora,
                    "motivo" to motivo.trim(),
                    "revisado" to revisado,
                ),
            ),
        )
        if (aprobado) datos["vence"] = vence
        val lote = db.batch()
        lote.set(verificaciones.document(v.uid), datos, SetOptions.merge())
        lote.set(
            orientadores.document(v.uid),
            if (aprobado) mapOf("verificado" to true, "verificadoHasta" to vence)
            else mapOf("verificado" to false, "disponible" to false),
            SetOptions.merge(),
        )
        lote.commit().await()
        aviso = when (accion) {
            EstadoVerificacion.APROBADO -> v.nombre + " quedó aprobado hasta el " + fechaCorta(vence.toDate()) + "."
            EstadoVerificacion.RECHAZADO -> "Rechazado. " + v.nombre.substringBefore(" ") + " verá el motivo en su app."
            else -> v.nombre + " quedó suspendido."
        }
        pantalla = Pantalla.Admin
    }

    // ================================================================ Pagos a orientadores

    /** El orientador ve en tiempo real su cuenta bancaria y los pagos que ya recibió. */
    private fun escucharMisPagos(uid: String) {
        escuchaMiCuentaPago?.remove()
        escuchaMiCuentaPago = cuentasPago.document(uid).addSnapshotListener { snap, _ ->
            miCuentaPago = snap?.takeIf { it.exists() }?.aCuentaPago()
        }
        escuchaMisLiquidaciones?.remove()
        escuchaMisLiquidaciones = liquidaciones.whereEqualTo("orientadorId", uid).addSnapshotListener { snap, _ ->
            if (snap == null) return@addSnapshotListener
            misLiquidaciones.clear()
            misLiquidaciones.addAll(snap.documents.map { it.aLiquidacion() }.sortedByDescending { it.pagada })
        }
    }

    /** Sesiones atendidas por este orientador que ya pagó el usuario y aún no se le pagan. */
    val misSesionesPorCobrar: List<Solicitud> get() = registros.filter { it.porLiquidar }

    fun guardarCuentaPago(
        titular: String, tipoDocumento: String, documento: String, correo: String,
        banco: Banco, tipoCuenta: String, numero: String,
    ) = trabajar {
        val p = perfil ?: return@trabajar
        val limpio = numero.filter { it.isDigit() }
        val datos = mapOf(
            "titular" to titular.trim(),
            "tipoDocumento" to tipoDocumento,
            "documento" to documento.filter { it.isLetterOrDigit() },
            "correo" to correo.trim(),
            "banco" to banco.nombre,
            "codigoBanco" to banco.codigo,
            "tipoCuenta" to if (banco.esBilletera) TipoCuenta.AHORROS else tipoCuenta,
            "numero" to limpio,
            "actualizada" to FieldValue.serverTimestamp(),
        )
        cuentasPago.document(p.uid).set(datos).await()
        aviso = "Cuenta guardada. Ahí te llegarán tus pagos."
        pantalla = Pantalla.Ganancias
    }

    fun verCuentaDeCobro(l: Liquidacion) {
        volverDeCobro = pantalla
        liquidacionVista = l
        pantalla = Pantalla.CuentaCobro
    }

    /** Administrador: abre el panel de pagos y calcula lo que se le debe a cada orientador. */
    fun abrirPagosAdmin() {
        if (perfil?.esAdmin != true) return
        escuchaLiquidacionesAdmin?.remove()
        escuchaLiquidacionesAdmin = liquidaciones.addSnapshotListener { snap, e ->
            if (e != null) {
                error = traducir(e)
                return@addSnapshotListener
            }
            liquidacionesAdmin.clear()
            liquidacionesAdmin.addAll(snap?.documents.orEmpty().map { it.aLiquidacion() }.sortedByDescending { it.pagada })
        }
        ir(Pantalla.AdminPagos)
        calcularPorPagar()
    }

    fun calcularPorPagar() {
        cargandoPagos = true
        viewModelScope.launch {
            try {
                val sesiones = solicitudes.whereEqualTo("estado", EstadoSolicitud.FINALIZADA).get().await()
                    .documents.map { it.aSolicitud() }.filter { it.porLiquidar && it.orientadorId.isNotEmpty() }
                val lista = sesiones.groupBy { it.orientadorId }.map { (uid, suyas) ->
                    val cuenta = try {
                        cuentasPago.document(uid).get().await().takeIf { it.exists() }?.aCuentaPago()
                    } catch (_: Exception) {
                        null
                    }
                    PorPagar(uid, suyas.first().orientadorNombre, suyas.sortedBy { it.inicio ?: it.creada }, cuenta)
                }.sortedBy { it.orientadorNombre }
                porPagar.clear()
                porPagar.addAll(lista)
            } catch (e: Exception) {
                error = traducir(e)
            } finally {
                cargandoPagos = false
            }
        }
    }

    /**
     * Administrador: ya le pagó a este orientador en Wompi. Guarda el pago y marca sus sesiones,
     * todo junto, para que no se le vuelvan a contar.
     */
    fun marcarPagado(pp: PorPagar) = trabajar {
        val cuenta = pp.cuenta ?: throw IllegalStateException("este orientador aún no registra su cuenta")
        val ref = liquidaciones.document()
        val lote = db.batch()
        lote.set(
            ref,
            mapOf(
                "orientadorId" to pp.orientadorId,
                "orientadorNombre" to pp.orientadorNombre,
                "sesiones" to pp.sesiones.map { it.id },
                "total" to pp.total,
                "desde" to (pp.desde?.let { Timestamp(it) } ?: FieldValue.serverTimestamp()),
                "hasta" to (pp.hasta?.let { Timestamp(it) } ?: FieldValue.serverTimestamp()),
                "pagada" to FieldValue.serverTimestamp(),
                "referencia" to pp.referencia(),
                "cuenta" to cuenta.resumen,
                "titular" to cuenta.titular,
                "tipoDocumento" to cuenta.tipoDocumento,
                "documento" to cuenta.documento,
            ),
        )
        pp.sesiones.forEach { lote.update(solicitudes.document(it.id), "liquidacionId", ref.id) }
        lote.commit().await()
        porPagar.removeAll { it.orientadorId == pp.orientadorId }
        aviso = "Pago a " + pp.orientadorNombre + " registrado (" + pesos(pp.total) + ")."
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
            EstadoSolicitud.BUSCANDO ->
                if (pantalla == Pantalla.EsperandoPago) {
                    ultimoEnlacePago = null
                    aviso = "¡Pago aprobado! Ya estamos buscando tu orientador."
                    pantalla = Pantalla.Buscando
                }
            EstadoSolicitud.ASIGNADA -> {
                if (orientadorAsignado?.uid != s.orientadorId) cargarOrientadorAsignado(s.orientadorId)
                if (pantalla == Pantalla.Buscando || pantalla == Pantalla.EsperandoPago) pantalla = Pantalla.Asignado
            }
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

    private fun cargarOrientadorAsignado(uid: String) {
        if (uid.isEmpty()) return
        orientadores.document(uid).get().addOnSuccessListener { doc ->
            if (doc.exists()) orientadorAsignado = doc.aOrientador()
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

package co.orientasalud.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import co.orientasalud.app.data.ConfigFirebase
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.Pantalla
import co.orientasalud.app.ui.PantallaAlarma
import co.orientasalud.app.ui.PantallaAlcance
import co.orientasalud.app.ui.PantallaAsignado
import co.orientasalud.app.ui.PantallaCargando
import co.orientasalud.app.ui.PantallaElegirOrientador
import co.orientasalud.app.ui.PantallaEsperandoResumen
import co.orientasalud.app.ui.PantallaIngreso
import co.orientasalud.app.ui.PantallaRegistro
import co.orientasalud.app.ui.PantallaSinConfigurar
import co.orientasalud.app.ui.AvisoError
import co.orientasalud.app.ui.PantallaBuscando
import co.orientasalud.app.ui.PantallaCalificar
import co.orientasalud.app.ui.PantallaEscribirResumen
import co.orientasalud.app.ui.PantallaDetalleRegistro
import co.orientasalud.app.ui.PantallaGanancias
import co.orientasalud.app.ui.PantallaCuentaPago
import co.orientasalud.app.ui.PantallaCuentaCobro
import co.orientasalud.app.ui.PantallaAdminPagos
import co.orientasalud.app.ui.PantallaRegistroSesiones
import co.orientasalud.app.ui.PantallaInicioOrientador
import co.orientasalud.app.ui.PantallaInicioUsuario
import co.orientasalud.app.ui.PantallaNuevaSolicitud
import co.orientasalud.app.ui.PantallaPago
import co.orientasalud.app.ui.PantallaEsperandoPago
import co.orientasalud.app.ui.AbrirPagoPendiente
import co.orientasalud.app.ui.PantallaResumen
import co.orientasalud.app.ui.PantallaSesion
import co.orientasalud.app.ui.PantallaSesionOrientador
import co.orientasalud.app.ui.PantallaTema
import co.orientasalud.app.ui.TemaOrientaSalud
import co.orientasalud.app.ui.Verde
import co.orientasalud.app.ui.PantallaAdmin
import co.orientasalud.app.ui.PantallaAdminDetalle
import co.orientasalud.app.ui.PantallaMiVerificacion
import co.orientasalud.app.ui.PantallaLegal

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 15+ dibuja la app bajo las barras del sistema; con íconos claros sobre el verde.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        ConfigFirebase.iniciar(applicationContext)
        setContent {
            TemaOrientaSalud { App() }
        }
    }
}

@Composable
fun App(estado: EstadoApp = viewModel()) {
    val activity = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current
    BackHandler {
        if (!estado.atras()) (activity as? ComponentActivity)?.finish()
    }

    // Al volver de la página de pago de Wompi (u otra app), revisar si el pago ya se aprobó.
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) estado.alVolverALaApp()
        }
        ciclo.lifecycle.addObserver(observador)
        onDispose { ciclo.lifecycle.removeObserver(observador) }
    }
    AbrirPagoPendiente(estado)

    // Fondo verde detrás de las barras del sistema y contenido siempre dentro de la zona segura
    // (sin quedar debajo de la barra de estado, la de navegación o el teclado).
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier
            .fillMaxSize()
            .background(Verde)
            .safeDrawingPadding(),
    ) {
        Pantallas(estado)
        AvisoError(estado)
    }
}

@Composable
private fun Pantallas(estado: EstadoApp) {
    when (estado.pantalla) {
        Pantalla.Cargando -> PantallaCargando()
        Pantalla.SinConfigurar -> PantallaSinConfigurar()
        Pantalla.Ingreso -> PantallaIngreso(estado)
        Pantalla.Registro -> PantallaRegistro(estado)
        Pantalla.EsperandoResumen -> PantallaEsperandoResumen(estado)
        Pantalla.Alcance -> PantallaAlcance(estado)
        Pantalla.InicioUsuario -> PantallaInicioUsuario(estado)
        Pantalla.Tema -> PantallaTema(estado)
        Pantalla.Alarma -> PantallaAlarma(estado)
        Pantalla.ElegirOrientador -> PantallaElegirOrientador(estado)
        Pantalla.Pago -> PantallaPago(estado)
        Pantalla.EsperandoPago -> PantallaEsperandoPago(estado)
        Pantalla.Buscando -> PantallaBuscando(estado)
        Pantalla.Asignado -> PantallaAsignado(estado)
        Pantalla.Sesion -> PantallaSesion(estado)
        Pantalla.Resumen -> PantallaResumen(estado)
        Pantalla.Calificar -> PantallaCalificar(estado)
        Pantalla.InicioOrientador -> PantallaInicioOrientador(estado)
        Pantalla.NuevaSolicitud -> PantallaNuevaSolicitud(estado)
        Pantalla.SesionOrientador -> PantallaSesionOrientador(estado)
        Pantalla.EscribirResumen -> PantallaEscribirResumen(estado)
        Pantalla.Ganancias -> PantallaGanancias(estado)
        Pantalla.RegistroSesiones -> PantallaRegistroSesiones(estado)
        Pantalla.DetalleRegistro -> PantallaDetalleRegistro(estado)
        Pantalla.MiVerificacion -> PantallaMiVerificacion(estado)
        Pantalla.Admin -> PantallaAdmin(estado)
        Pantalla.AdminDetalle -> PantallaAdminDetalle(estado)
        Pantalla.CuentaPago -> PantallaCuentaPago(estado)
        Pantalla.CuentaCobro -> PantallaCuentaCobro(estado)
        Pantalla.AdminPagos -> PantallaAdminPagos(estado)
        Pantalla.Legal -> PantallaLegal(estado)
    }
}

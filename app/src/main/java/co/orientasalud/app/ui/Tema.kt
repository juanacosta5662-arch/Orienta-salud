package co.orientasalud.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Verde = Color(0xFF0B6E5F)
val VerdeOscuro = Color(0xFF08564A)
val VerdeClaro = Color(0xFFDDF1EC)
val Rojo = Color(0xFFB42318)
val RojoClaro = Color(0xFFFDECEA)
val Ambar = Color(0xFF8A5A00)
val AmbarClaro = Color(0xFFFFF4DC)
val Gris = Color(0xFF5B6460)
val Fondo = Color(0xFFE3F3EE)
val VerdeVivo = Color(0xFF14A38B)
val AzulPetroleo = Color(0xFF0A4F66)

private val colores = lightColorScheme(
    primary = Verde,
    onPrimary = Color.White,
    primaryContainer = VerdeClaro,
    onPrimaryContainer = VerdeOscuro,
    secondary = VerdeOscuro,
    error = Rojo,
    background = Fondo,
    surface = Color.White,
    onSurfaceVariant = Gris,
)

@Composable
fun TemaOrientaSalud(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colores, content = content)
}

/** Marco común de cada pantalla: barra superior + contenido con scroll. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaBase(
    titulo: String,
    alVolver: (() -> Unit)? = null,
    acciones: @Composable () -> Unit = {},
    abajo: (@Composable ColumnScope.() -> Unit)? = null,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = Fondo,
        topBar = {
            TopAppBar(
                title = { Text(titulo, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (alVolver != null) {
                        IconButton(onClick = alVolver) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
                actions = { acciones() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Verde,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            if (abajo != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = abajo,
                )
            }
        },
    ) { relleno ->
        Column(
            Modifier
                .padding(relleno)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = contenido,
        )
    }
}

@Composable
fun BotonPrincipal(texto: String, habilitado: Boolean = true, color: Color = Verde, alTocar: () -> Unit) {
    Button(
        onClick = alTocar,
        enabled = habilitado,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
    ) { Text(texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun BotonSecundario(texto: String, alTocar: () -> Unit) {
    OutlinedButton(
        onClick = alTocar,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text(texto, fontSize = 16.sp) }
}

@Composable
fun Tarjeta(
    fondo: Color = Color.White,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = fondo),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = contenido,
        )
    }
}

@Composable
fun Etiqueta(texto: String) {
    Text(texto.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Gris, letterSpacing = 0.8.sp)
}

@Composable
fun Avatar(iniciales: String, tamano: Int = 56, fondo: Color = VerdeClaro, texto: Color = VerdeOscuro) {
    Box(
        Modifier
            .size(tamano.dp)
            .background(fondo, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(iniciales, color = texto, fontWeight = FontWeight.Bold, fontSize = (tamano / 2.6).sp)
    }
}

@Composable
fun Vineta(texto: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .padding(top = 8.dp)
                .size(6.dp)
                .background(Verde, CircleShape),
        )
        Text(texto, fontSize = 15.sp)
    }
}

@Composable
fun AvisoPrototipo(texto: String) {
    // Notas de prueba: solo en las compilaciones de prueba, nunca en la versión de Google Play.
    if (!co.orientasalud.app.BuildConfig.DEBUG) return
    Text(
        "Prototipo: $texto",
        fontSize = 12.sp,
        color = Gris,
        modifier = Modifier
            .fillMaxWidth()
            .background(AmbarClaro, RoundedCornerShape(10.dp))
            .padding(10.dp),
    )
}

@Composable
fun Separador(alto: Int = 4) = Spacer(Modifier.height(alto.dp))

val SinRelleno = PaddingValues(0.dp)

/** Muestra abajo cualquier error de Firebase (menos en ingreso y registro, que lo muestran en su formulario). */
@Composable
fun BoxScope.AvisoError(estado: co.orientasalud.app.data.EstadoApp) {
    val e = estado.error ?: return
    if (estado.pantalla == co.orientasalud.app.data.Pantalla.Ingreso ||
        estado.pantalla == co.orientasalud.app.data.Pantalla.Registro
    ) return
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(16.dp)
            .fillMaxWidth()
            .background(Rojo, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(e, color = Color.White, modifier = Modifier.weight(1f))
        androidx.compose.material3.TextButton(onClick = { estado.error = null }) {
            Text("Cerrar", color = Color.White)
        }
    }
}

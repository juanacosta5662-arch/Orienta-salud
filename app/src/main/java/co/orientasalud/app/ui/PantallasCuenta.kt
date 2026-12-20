package co.orientasalud.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.Pantalla
import co.orientasalud.app.data.Rol

private val profesiones = listOf(
    "Medicina", "Enfermería", "Psicología", "Nutrición", "Fisioterapia", "Otra profesión de la salud",
)

/** Fondo verde con degradado y círculos, para las pantallas de cuenta. */
@Composable
private fun FondoMarca(contenido: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(VerdeVivo, Verde, AzulPetroleo)))
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.08f), radius = size.width * 0.55f, center = Offset(size.width * 0.95f, size.height * 0.12f))
                drawCircle(Color.White.copy(alpha = 0.06f), radius = size.width * 0.4f, center = Offset(size.width * 0.05f, size.height * 0.62f))
                drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.25f, center = Offset(size.width * 0.8f, size.height * 0.9f))
            },
    ) { contenido() }
}

@Composable
private fun campoColores() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    errorContainerColor = Color.White,
)

@Composable
private fun MensajeError(estado: EstadoApp) {
    val e = estado.error ?: return
    Text(
        e,
        color = Rojo,
        modifier = Modifier
            .fillMaxWidth()
            .background(RojoClaro, RoundedCornerShape(12.dp))
            .padding(12.dp),
    )
}

@Composable
fun PantallaCargando() {
    FondoMarca {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Orienta Salud", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Separador(20)
            CircularProgressIndicator(color = Color.White)
        }
    }
}

@Composable
fun PantallaSinConfigurar() {
    FondoMarca {
        Column(
            Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Falta conectar Firebase", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Separador(10)
            Text(
                "Esta versión todavía no tiene los datos del proyecto de Firebase. Cuando se agreguen, aquí aparecerá el ingreso con correo.",
                color = Color.White,
            )
        }
    }
}

// ---------------------------------------------------------------- Ingreso (U1)

@Composable
fun PantallaIngreso(estado: EstadoApp) {
    var correo by rememberSaveable { mutableStateOf("") }
    var clave by rememberSaveable { mutableStateOf("") }
    FondoMarca {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Separador(40)
            Avatar("+", tamano = 64, fondo = Color.White, texto = Verde)
            Text("Orienta Salud", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(
                "Habla con un profesional de la salud en minutos. Orientación virtual de 20 minutos, sin salir de casa.",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 17.sp,
            )
            Separador(10)
            OutlinedTextField(
                value = correo,
                onValueChange = { correo = it },
                label = { Text("Correo") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = campoColores(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = clave,
                onValueChange = { clave = it },
                label = { Text("Clave") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors = campoColores(),
                modifier = Modifier.fillMaxWidth(),
            )
            MensajeError(estado)
            if (estado.ocupado) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally))
            } else {
                BotonPrincipal("Ingresar", habilitado = correo.isNotBlank() && clave.isNotBlank(), color = VerdeOscuro) {
                    estado.ingresar(correo, clave)
                }
                BotonPrincipal("Crear una cuenta", color = Color.White.copy(alpha = 0.18f)) {
                    estado.ir(Pantalla.Registro)
                }
            }
            Text(
                "Versión ${co.orientasalud.app.BuildConfig.VERSION_NAME}. Términos, privacidad y consentimiento.",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ---------------------------------------------------------------- Crear cuenta

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaRegistro(estado: EstadoApp) {
    var rol by rememberSaveable { mutableStateOf(Rol.USUARIO) }
    var nombre by rememberSaveable { mutableStateOf("") }
    var documento by rememberSaveable { mutableStateOf("") }
    var correo by rememberSaveable { mutableStateOf("") }
    var clave by rememberSaveable { mutableStateOf("") }
    var profesion by rememberSaveable { mutableStateOf("") }
    var tarjeta by rememberSaveable { mutableStateOf("") }
    var aceptacion by remember { mutableStateOf(aceptacionVacia) }
    val esOrientador = rol == Rol.ORIENTADOR
    val completo = nombre.isNotBlank() && documento.isNotBlank() && correo.isNotBlank() && clave.length >= 6 &&
        (!esOrientador || (profesion.isNotBlank() && tarjeta.isNotBlank())) &&
        aceptacion.completa(esOrientador)

    PantallaBase(
        titulo = "Crear cuenta",
        alVolver = { estado.atras() },
        abajo = {
            if (estado.ocupado) {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            } else {
                BotonPrincipal("Crear cuenta", habilitado = completo) {
                    estado.registrarse(correo, clave, nombre, documento, rol, if (esOrientador) profesion else "", tarjeta, aceptacion)
                }
            }
        },
    ) {
        Text("¿Cómo vas a usar la app?", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Rol.USUARIO to "Busco orientación", Rol.ORIENTADOR to "Soy profesional de la salud").forEach { (valor, texto) ->
                FilterChip(
                    selected = rol == valor,
                    onClick = { rol = valor },
                    label = { Text(texto) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Verde,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }
        Campo("Nombre completo", nombre) { nombre = it }
        Campo(if (esOrientador) "Número de cédula" else "Documento (ej.: CC 1.020.456.789)", documento) { documento = it }
        Campo("Correo", correo, KeyboardType.Email) { correo = it }
        OutlinedTextField(
            value = clave,
            onValueChange = { clave = it },
            label = { Text("Clave (mínimo 6 caracteres)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        if (esOrientador) {
            Text("Profesión", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                profesiones.forEach { pr ->
                    FilterChip(selected = profesion == pr, onClick = { profesion = pr }, label = { Text(pr) })
                }
            }
            Campo("Número de tarjeta profesional", tarjeta) { tarjeta = it }
            Tarjeta(fondo = VerdeClaro) {
                Text("Antes de atender validamos tu perfil", fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
                Vineta("Después de crear la cuenta subes tu hoja de vida, tu cédula y tu diploma o tarjeta profesional.")
                Vineta("Revisamos tu registro en ReTHUS y tus documentos.")
                Vineta("Cuando lo aprobemos, apareces a los usuarios. La validación se renueva cada año.")
            }
        }
        if (!esOrientador) {
            Tarjeta(fondo = RojoClaro) {
                Text(
                    "Orienta Salud es orientación en salud, no consulta médica, y no atiende emergencias: en una emergencia llama al 123.",
                    color = Rojo, fontSize = 14.sp,
                )
            }
        }
        CasillasLegales(esOrientador, aceptacion) { aceptacion = it }
        MensajeError(estado)
    }
}

@Composable
private fun Campo(etiqueta: String, valor: String, teclado: KeyboardType = KeyboardType.Text, alCambiar: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = alCambiar,
        label = { Text(etiqueta) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Botón "Salir" para la barra superior. */
@Composable
fun BotonSalir(estado: EstadoApp) {
    TextButton(onClick = { estado.cerrarSesion() }) { Text("Salir", color = Color.White) }
}

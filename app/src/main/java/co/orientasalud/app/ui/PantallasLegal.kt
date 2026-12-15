package co.orientasalud.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.orientasalud.app.data.Aceptacion
import co.orientasalud.app.data.EstadoApp
import co.orientasalud.app.data.Legal
import java.text.SimpleDateFormat
import java.util.Locale

/** Abre una página web dentro de la app (pestaña de Chrome) o, si no se puede, en el navegador. */
fun abrirEnlace(contexto: Context, enlace: String) {
    val uri = Uri.parse(enlace)
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(contexto, uri)
    } catch (_: Exception) {
        try {
            contexto.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: Exception) {
        }
    }
}

/** Abre el correo con destinatario y asunto listos. */
fun escribirCorreo(contexto: Context, asunto: String, cuerpo: String) {
    val intento = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(Legal.CORREO))
        putExtra(Intent.EXTRA_SUBJECT, asunto)
        putExtra(Intent.EXTRA_TEXT, cuerpo)
    }
    try {
        contexto.startActivity(intento)
    } catch (_: Exception) {
        abrirEnlace(contexto, "mailto:" + Legal.CORREO)
    }
}

/** Botón "Legal" para la barra superior. */
@Composable
fun BotonLegal(estado: EstadoApp) {
    TextButton(onClick = { estado.ir(co.orientasalud.app.data.Pantalla.Legal) }) { Text("Legal", color = Color.White) }
}

/** Casilla con su texto y un enlace "Leer" al texto completo. */
@Composable
fun CasillaLegal(texto: String, marcado: Boolean, seccion: String?, alCambiar: (Boolean) -> Unit) {
    val contexto = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = marcado, role = Role.Checkbox, onValueChange = alCambiar),
            verticalAlignment = Alignment.Top,
        ) {
            Checkbox(checked = marcado, onCheckedChange = null, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.size(10.dp))
            Text(texto, fontSize = 15.sp)
        }
        if (seccion != null) {
            TextButton(onClick = { abrirEnlace(contexto, Legal.enlace(seccion)) }, modifier = Modifier.padding(start = 30.dp)) {
                Text("Leer el texto completo", fontSize = 14.sp, color = Verde)
            }
        }
    }
}

/**
 * Las casillas de aceptación (sección 4 de los textos legales). Empiezan sin marcar.
 * Usuarios: datos + consentimiento + términos. Orientadores: datos + confidencialidad + términos.
 */
@Composable
fun CasillasLegales(esOrientador: Boolean, valor: Aceptacion, alCambiar: (Aceptacion) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Para continuar, lee y acepta", fontWeight = FontWeight.SemiBold)
        CasillaLegal(
            "Autorizo el tratamiento de mis datos personales y de salud según la Política de datos, " +
                "incluido su almacenamiento en servidores fuera de Colombia.",
            valor.datos, Legal.DATOS,
        ) { alCambiar(valor.copy(datos = it)) }
        if (esOrientador) {
            CasillaLegal(
                "Me comprometo a guardar la confidencialidad y el secreto profesional sobre los datos de las personas que oriente, " +
                    "y a no diagnosticar, formular, ordenar exámenes ni expedir incapacidades o certificados en la app.",
                valor.confidencialidad, null,
            ) { alCambiar(valor.copy(confidencialidad = it)) }
        } else {
            CasillaLegal(
                "He leído y acepto el consentimiento informado para la teleorientación: no es una consulta médica " +
                    "y no atiende emergencias.",
                valor.consentimiento, Legal.CONSENTIMIENTO,
            ) { alCambiar(valor.copy(consentimiento = it)) }
        }
        CasillaLegal(
            "Soy mayor de 18 años y acepto los Términos y condiciones y la Política de cancelación y devoluciones.",
            valor.terminos, Legal.TERMINOS,
        ) { alCambiar(valor.copy(terminos = it)) }
        CasillaLegal(
            "Quiero recibir novedades de Orienta Salud por correo o notificación (opcional).",
            valor.comunicaciones, null,
        ) { alCambiar(valor.copy(comunicaciones = it)) }
    }
}

val aceptacionVacia = Aceptacion(
    datos = false, terminos = false, consentimiento = false, confidencialidad = false, comunicaciones = false,
)

// ---------------------------------------------------------------- Perfil > Legal

@Composable
fun PantallaLegal(estado: EstadoApp) {
    val p = estado.perfil ?: return
    val contexto = LocalContext.current
    val fecha = p.legalFecha?.let { SimpleDateFormat("d 'de' MMMM 'de' yyyy, h:mm a", Locale("es", "CO")).format(it) }
    PantallaBase(titulo = "Legal y mis datos", alVolver = { estado.atras() }) {
        Tarjeta(fondo = VerdeClaro) {
            Text("Lo que aceptaste", fontWeight = FontWeight.SemiBold, color = VerdeOscuro)
            Text("Versión de los textos: " + p.legalVersion.ifBlank { "sin registro" })
            if (fecha != null) Text("Fecha: $fecha")
            Text("Novedades por correo: " + if (p.legalComunicaciones) "sí" else "no")
        }
        Text("Textos completos", fontWeight = FontWeight.SemiBold)
        listOf(
            "Aviso de teleorientación" to Legal.AVISO,
            "Términos y condiciones" to Legal.TERMINOS,
            "Política de tratamiento de datos" to Legal.DATOS,
            "Autorización y consentimiento" to Legal.CONSENTIMIENTO,
            "Cancelación y devoluciones" to Legal.DEVOLUCIONES,
        ).forEach { (titulo, seccion) ->
            BotonSecundario(titulo) { abrirEnlace(contexto, Legal.enlace(seccion)) }
        }
        Separador(6)
        Text("Mis datos personales", fontWeight = FontWeight.SemiBold)
        Text(
            "Puedes conocer, corregir o borrar tus datos y revocar tu autorización. " +
                "Respondemos consultas en 10 días hábiles y reclamos en 15 días hábiles.",
            color = Gris, fontSize = 14.sp,
        )
        BotonSecundario("Consultar o corregir mis datos") {
            escribirCorreo(
                contexto,
                "Consulta de datos personales - Orienta Salud",
                "Nombre: ${p.nombre}\nDocumento: ${p.documento}\nCuenta: ${p.uid}\n\nQuiero: ",
            )
        }
        BotonSecundario("Revocar mi autorización y borrar mi cuenta") {
            escribirCorreo(
                contexto,
                "Revocar autorización y borrar cuenta - Orienta Salud",
                "Nombre: ${p.nombre}\nDocumento: ${p.documento}\nCuenta: ${p.uid}\n\n" +
                    "Revoco mi autorización para el tratamiento de mis datos y pido borrar mi cuenta.",
            )
        }
        Text(
            "Los datos de pago se conservan 10 años por obligación tributaria aunque borres la cuenta.",
            color = Gris, fontSize = 13.sp,
        )
    }
}

package co.orientasalud.app.data

import java.text.NumberFormat
import java.util.Locale

/** Constantes y listas fijas de la app. */

// Modelo de negocio aprobado: $35.000 por sesión de 20 minutos.
const val PRECIO_SESION = 35_000
const val GANANCIA_ORIENTADOR = 25_000
const val COMISION_APP = 10_000
const val DURACION_SESION_SEG = 20 * 60

fun pesos(valor: Int): String {
    val f = NumberFormat.getIntegerInstance(Locale("es", "CO"))
    return "$" + f.format(valor)
}

val temas = listOf(
    "Hábitos y alimentación",
    "Sueño y descanso",
    "Síntomas leves",
    "Bienestar emocional",
    "Cómo usar mi EPS",
    "Cuidar a un familiar",
    "Otro",
)

val senalesDeAlarma = listOf(
    "Dolor fuerte en el pecho o dificultad para respirar",
    "Desmayo, confusión o convulsiones",
    "Sangrado abundante o un golpe fuerte en la cabeza",
    "Pensamientos de hacerte daño",
)

val serviciosRecomendables = listOf(
    "Ninguno",
    "Medicina general",
    "Psicología",
    "Nutrición",
    "Urgencias",
)

/** Medios que ofrece Wompi en su página de pago. */
val mediosDePago = listOf("Tarjeta débito o crédito", "PSE", "Nequi", "Bancolombia")

/** Palabras que sugieren que el resumen se sale del alcance de orientación. */
val palabrasFueraDeAlcance = listOf(
    "diagnóstico", "diagnostico", "receta", "fórmula", "formula", "mg",
    "tome ", "tomar pastilla", "incapacidad", "orden de examen", "certificado",
)

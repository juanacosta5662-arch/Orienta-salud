package co.orientasalud.app.data

import java.text.NumberFormat
import java.util.Locale

/**
 * Datos simulados del prototipo. Nada de esto se conecta a un servidor:
 * en la versión real vendrán de la base de datos de la app.
 */

// Modelo de negocio aprobado: $35.000 por sesión de 20 minutos.
const val PRECIO_SESION = 35_000
const val GANANCIA_ORIENTADOR = 25_000
const val COMISION_APP = 10_000
const val DURACION_SESION_SEG = 20 * 60

fun pesos(valor: Int): String {
    val f = NumberFormat.getIntegerInstance(Locale("es", "CO"))
    return "$" + f.format(valor)
}

data class Orientador(
    val nombre: String,
    val profesion: String,
    val tarjetaProfesional: String,
    val calificacion: Double,
    val sesiones: Int,
) {
    val iniciales: String
        get() = nombre.split(" ").filter { it.isNotBlank() && !it.endsWith(".") }
            .take(2).joinToString("") { it.first().uppercase() }
}

val orientadoresSimulados = listOf(
    Orientador("Enf. Laura Gómez", "Enfermera", "TP 52.314", 4.9, 312),
    Orientador("Ps. Andrés Rojas", "Psicólogo", "TP 118.902", 4.8, 207),
    Orientador("Nut. Camila Torres", "Nutricionista", "TP 7.455", 4.9, 158),
    Orientador("Fis. Diego Martínez", "Fisioterapeuta", "TP 23.871", 4.7, 96),
)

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

val metodosDePago = listOf("Tarjeta débito o crédito", "PSE", "Nequi", "Daviplata")

/** Orientación de ejemplo según el tema, para el resumen simulado. */
fun orientacionDeEjemplo(tema: String): List<String> = when (tema) {
    "Sueño y descanso" -> listOf(
        "Horario fijo para acostarse y levantarse",
        "Sin pantallas ni café después de las 6 p. m.",
        "Llevar un diario de sueño por 2 semanas",
    )
    "Hábitos y alimentación" -> listOf(
        "Incluir frutas y verduras en cada comida",
        "Tomar agua durante el día en lugar de bebidas azucaradas",
        "Caminar 30 minutos al menos 5 días a la semana",
    )
    "Síntomas leves" -> listOf(
        "Descansar e hidratarse bien",
        "Vigilar si aparecen señales de alarma (fiebre alta, dificultad para respirar)",
        "Pedir valoración médica para revisar el síntoma",
    )
    "Bienestar emocional" -> listOf(
        "Identificar momentos del día que generan más estrés",
        "Practicar respiración lenta 5 minutos dos veces al día",
        "Hablar con alguien de confianza y considerar apoyo de psicología",
    )
    "Cómo usar mi EPS" -> listOf(
        "Pedir cita de medicina general por la app o línea de tu EPS",
        "Tener a mano tu documento y la orden si la tienes",
        "Si te niegan un servicio, puedes radicar una PQRS",
    )
    "Cuidar a un familiar" -> listOf(
        "Organizar horarios de medicamentos ya formulados con una lista",
        "Tomar pausas de descanso para quien cuida",
        "Consultar la red de apoyo de la EPS para cuidadores",
    )
    else -> listOf(
        "Información general sobre tu inquietud",
        "Revisión de señales de alarma",
        "Recomendación sobre a qué servicio acudir si lo necesitas",
    )
}

fun servicioRecomendadoDeEjemplo(tema: String): String = when (tema) {
    "Síntomas leves" -> "Medicina general"
    "Bienestar emocional" -> "Psicología"
    else -> "Ninguno"
}

data class SolicitudEntrante(
    val nombre: String,
    val documento: String,
    val tema: String,
    val perfil: String,
    val inquietud: String,
)

val solicitudesSimuladas = listOf(
    SolicitudEntrante(
        "María Fernanda López", "CC 1.020.456.789",
        "Sueño y descanso", "Mujer, 34 años",
        "Llevo dos semanas durmiendo mal y me despierto cansada. ¿Qué hábitos me pueden ayudar?",
    ),
    SolicitudEntrante(
        "Carlos Andrés Pérez", "CC 79.845.112",
        "Hábitos y alimentación", "Hombre, 45 años",
        "Quiero bajar de peso y no sé por dónde empezar con la alimentación.",
    ),
    SolicitudEntrante(
        "Gloria Inés Ramírez", "CC 41.733.905",
        "Cuidar a un familiar", "Mujer, 52 años",
        "Mi mamá tiene 80 años y no sé cómo organizar sus cuidados en casa.",
    ),
    SolicitudEntrante(
        "Sebastián Moreno", "CC 1.015.998.240",
        "Bienestar emocional", "Hombre, 27 años",
        "Me siento muy estresado con el trabajo y me cuesta concentrarme.",
    ),
)

/** Una sesión terminada, vista por el usuario. */
data class SesionUsuario(
    val fecha: String,
    val tema: String,
    val orientador: Orientador,
    val orientacion: List<String>,
    val servicioRecomendado: String,
    val calificacion: Int = 0,
)

/** Registro de una sesión atendida, visto por el orientador. */
data class SesionAtendida(
    val nombre: String,
    val documento: String,
    val perfil: String,
    val fecha: String,
    val hora: String,
    val duracionMin: Int,
    val tema: String,
    val inquietud: String,
    val orientacion: String,
    val senalesAlarma: String,
    val servicioRecomendado: String,
    val ganancia: Int = GANANCIA_ORIENTADOR,
)

val historialOrientadorInicial = listOf(
    SesionAtendida(
        "Jorge Eliécer Castro", "CC 80.233.671", "Hombre, 45 años", "3 dic 2026", "6:10 p. m.", 19,
        "Hábitos y alimentación", "Tengo el colesterol alto y quiero saber qué comer.",
        "Aumentar fibra (avena, frutas, verduras). Reducir fritos y embutidos. Caminar 30 min diarios.",
        "Ninguna", "Medicina general",
    ),
    SesionAtendida(
        "Valentina Ruiz", "CC 1.032.554.218", "Mujer, 29 años", "3 dic 2026", "11:40 a. m.", 17,
        "Sueño y descanso", "Me cuesta dormirme por las noches.",
        "Rutina fija de sueño, evitar pantallas una hora antes de dormir, limitar café en la tarde.",
        "Ninguna", "Ninguno",
    ),
    SesionAtendida(
        "Luz Marina Ospina", "CC 39.612.087", "Mujer, 61 años", "2 dic 2026", "9:05 a. m.", 20,
        "Cómo usar mi EPS", "No sé cómo pedir cita con especialista en mi EPS.",
        "Pasos para pedir cita por la app y línea de la EPS. Cómo radicar una PQRS si la niegan.",
        "Ninguna", "Ninguno",
    ),
)

/** Palabras que sugieren que el resumen se sale del alcance de orientación. */
val palabrasFueraDeAlcance = listOf(
    "diagnóstico", "diagnostico", "receta", "fórmula", "formula", "mg",
    "tome ", "tomar pastilla", "incapacidad", "orden de examen", "certificado",
)

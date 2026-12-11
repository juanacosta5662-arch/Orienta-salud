package co.orientasalud.app.data

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Habla con el servidor de Orienta Salud (Cloudflare Worker, carpeta servidor-llaves).
 * Envía la sesión de Firebase para que el servidor sepa quién pide.
 * [ruta] es "" para la llave de video, "pago/crear" o "pago/revisar" para los pagos.
 */
suspend fun llamarServidor(ruta: String, cuerpo: JSONObject): JSONObject {
    val usuario = FirebaseAuth.getInstance().currentUser ?: error("No has iniciado sesión")
    val idToken = usuario.getIdToken(false).await().token ?: error("No se pudo leer tu sesión")
    val direccion = ConfigVideo.SERVIDOR_LLAVES.trimEnd('/') + "/" + ruta
    return withContext(Dispatchers.IO) {
        val conexion = URL(direccion).openConnection() as HttpURLConnection
        try {
            conexion.requestMethod = "POST"
            conexion.doOutput = true
            conexion.connectTimeout = 15_000
            conexion.readTimeout = 20_000
            conexion.setRequestProperty("Content-Type", "application/json")
            conexion.setRequestProperty("Authorization", "Bearer $idToken")
            conexion.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val texto = flujo?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(texto) }.getOrNull()
            if (codigo !in 200..299) error(json?.optString("error")?.ifBlank { null } ?: "código $codigo")
            json ?: error("respuesta vacía del servidor")
        } finally {
            conexion.disconnect()
        }
    }
}

/** Pide al servidor de llaves el token de Agora para entrar a la videollamada de una solicitud. */
suspend fun pedirLlaveVideo(canal: String): String =
    llamarServidor("", JSONObject().put("canal", canal)).optString("token").ifBlank { null }
        ?: error("el servidor no envió la llave")

/** Pide al servidor el enlace de pago de Wompi (el precio y la firma los pone el servidor). */
suspend fun pedirEnlacePago(solicitudId: String): String =
    llamarServidor("pago/crear", JSONObject().put("solicitud", solicitudId)).optString("url").ifBlank { null }
        ?: error("el servidor no envió el enlace de pago")

/** Pide al servidor que revise en Wompi si el pago ya se aprobó. Devuelve el estado del pago. */
suspend fun revisarPagoEnServidor(solicitudId: String): String =
    llamarServidor("pago/revisar", JSONObject().put("solicitud", solicitudId)).optString("pago")

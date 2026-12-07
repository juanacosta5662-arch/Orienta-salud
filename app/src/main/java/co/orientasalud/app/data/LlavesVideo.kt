package co.orientasalud.app.data

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pide al servidor de llaves el token de Agora para entrar a la videollamada de una solicitud.
 * Envía la sesión de Firebase para que el servidor compruebe que esta persona es parte de la sesión.
 */
suspend fun pedirLlaveVideo(canal: String): String {
    val usuario = FirebaseAuth.getInstance().currentUser ?: error("No has iniciado sesión")
    val idToken = usuario.getIdToken(false).await().token ?: error("No se pudo leer tu sesión")
    return withContext(Dispatchers.IO) {
        val conexion = URL(ConfigVideo.SERVIDOR_LLAVES).openConnection() as HttpURLConnection
        try {
            conexion.requestMethod = "POST"
            conexion.doOutput = true
            conexion.connectTimeout = 15_000
            conexion.readTimeout = 15_000
            conexion.setRequestProperty("Content-Type", "application/json")
            conexion.setRequestProperty("Authorization", "Bearer $idToken")
            conexion.outputStream.use { it.write(JSONObject().put("canal", canal).toString().toByteArray()) }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            val texto = flujo?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(texto) }.getOrNull()
            if (codigo !in 200..299) error(json?.optString("error")?.ifBlank { null } ?: "código $codigo")
            json?.optString("token")?.ifBlank { null } ?: error("el servidor no envió la llave")
        } finally {
            conexion.disconnect()
        }
    }
}

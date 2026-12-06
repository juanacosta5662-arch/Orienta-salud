package co.orientasalud.app.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Datos del proyecto de Firebase "orienta-salud".
 * Se copian del archivo google-services.json que se descarga de la consola de Firebase.
 * No son contraseñas: la seguridad la dan las reglas de Firestore (firestore.rules).
 */
object ConfigFirebase {
    const val API_KEY = "PENDIENTE"
    const val APP_ID = "PENDIENTE"
    const val PROJECT_ID = "PENDIENTE"
    const val SENDER_ID = "PENDIENTE"
    const val STORAGE_BUCKET = "PENDIENTE"

    val configurado: Boolean get() = API_KEY != "PENDIENTE"

    fun iniciar(contexto: Context) {
        if (!configurado || FirebaseApp.getApps(contexto).isNotEmpty()) return
        val opciones = FirebaseOptions.Builder()
            .setApiKey(API_KEY)
            .setApplicationId(APP_ID)
            .setProjectId(PROJECT_ID)
            .setGcmSenderId(SENDER_ID)
            .setStorageBucket(STORAGE_BUCKET)
            .build()
        FirebaseApp.initializeApp(contexto, opciones)
    }
}

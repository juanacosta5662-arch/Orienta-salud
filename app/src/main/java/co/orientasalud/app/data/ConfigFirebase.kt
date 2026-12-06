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
    const val API_KEY = "AIzaSyBs8kB4slRpeD5SP6R3K0o6rsZeEV9tXOs"
    const val APP_ID = "1:415912882878:android:f74d1c225faa185270e4ef"
    const val PROJECT_ID = "orienta-salud"
    const val SENDER_ID = "415912882878"
    const val STORAGE_BUCKET = "orienta-salud.firebasestorage.app"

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

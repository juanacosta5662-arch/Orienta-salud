package co.orientasalud.app.data

/**
 * Datos del proyecto de Agora (videollamadas).
 * El App ID se copia de console.agora.io > Projects.
 * Prototipo en "Testing mode" (sin token). Antes de lanzar hay que pasar a modo seguro con tokens.
 */
object ConfigVideo {
    const val AGORA_APP_ID = "29e85bf5c0174f9493dd7dcd4b61914f"

    val configurado: Boolean get() = AGORA_APP_ID != "PENDIENTE"
}

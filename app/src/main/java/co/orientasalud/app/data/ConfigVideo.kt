package co.orientasalud.app.data

/**
 * Datos de las videollamadas (Agora).
 * - AGORA_APP_ID: de console.agora.io > Projects.
 * - SERVIDOR_LLAVES: dirección del servidor de Cloudflare (carpeta servidor-llaves) que entrega
 *   la llave (token) de cada llamada. El Certificado de Agora vive solo en ese servidor, nunca en la app.
 */
object ConfigVideo {
    const val AGORA_APP_ID = "29e85bf5c0174f9493dd7dcd4b61914f"
    const val SERVIDOR_LLAVES = "https://orienta-salud-llaves.juanacosta5662.workers.dev/"

    val configurado: Boolean get() = AGORA_APP_ID != "PENDIENTE" && SERVIDOR_LLAVES != "PENDIENTE"
}

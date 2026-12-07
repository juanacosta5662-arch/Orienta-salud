package co.orientasalud.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.SurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import co.orientasalud.app.data.ConfigVideo
import co.orientasalud.app.data.pedirLlaveVideo
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas

private val permisosVideo = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

private fun tienePermisos(contexto: Context) = permisosVideo.all {
    ContextCompat.checkSelfPermission(contexto, it) == PackageManager.PERMISSION_GRANTED
}

/**
 * Videollamada de la sesión. Si Agora no está configurado, muestra el video simulado.
 * Ambos celulares entran al mismo "canal", que es el id de la solicitud.
 */
@Composable
fun VideoSesion(
    canal: String,
    iniciales: String,
    nombre: String,
    segundosRestantes: Int,
    alColgar: () -> Unit,
) {
    if (!ConfigVideo.configurado) {
        VideoSimulado(iniciales, nombre, segundosRestantes)
        ControlesLlamada(alColgar)
        return
    }
    val contexto = LocalContext.current
    var permisos by remember { mutableStateOf(tienePermisos(contexto)) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permisos = tienePermisos(contexto)
    }
    LaunchedEffect(Unit) {
        if (!permisos) pedir.launch(permisosVideo)
    }
    if (!permisos) {
        Tarjeta(fondo = AmbarClaro) {
            Text("Para la videollamada, la app necesita permiso de cámara y micrófono.", fontWeight = FontWeight.SemiBold)
            BotonPrincipal("Dar permisos") { pedir.launch(permisosVideo) }
        }
        BotonPrincipal("Terminar sesión", color = Rojo, alTocar = alColgar)
        return
    }
    VideoAgora(canal, iniciales, nombre, segundosRestantes, alColgar)
}

@Composable
private fun VideoAgora(
    canal: String,
    iniciales: String,
    nombre: String,
    segundosRestantes: Int,
    alColgar: () -> Unit,
) {
    val contexto = LocalContext.current
    val principal = remember { Handler(Looper.getMainLooper()) }
    var uidRemoto by remember { mutableStateOf<Int?>(null) }
    var conectado by remember { mutableStateOf(false) }
    var errorVideo by remember { mutableStateOf<String?>(null) }
    var mic by remember { mutableStateOf(true) }
    var cam by remember { mutableStateOf(true) }

    val motor = remember {
        val manejador = object : IRtcEngineEventHandler() {
            override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
                principal.post { conectado = true }
            }

            override fun onUserJoined(uid: Int, elapsed: Int) {
                principal.post { uidRemoto = uid }
            }

            override fun onUserOffline(uid: Int, reason: Int) {
                principal.post { if (uidRemoto == uid) uidRemoto = null }
            }

            override fun onError(err: Int) {
                principal.post { errorVideo = "Error de video (código $err)" }
            }
        }
        try {
            val config = RtcEngineConfig().apply {
                mContext = contexto.applicationContext
                mAppId = ConfigVideo.AGORA_APP_ID
                mEventHandler = manejador
            }
            RtcEngine.create(config)
        } catch (e: Exception) {
            errorVideo = "No se pudo iniciar el video: " + (e.message ?: "")
            null
        }
    }

    // 1) Pedir la llave al servidor y 2) entrar al canal de la sesión.
    LaunchedEffect(motor, canal) {
        val m = motor ?: return@LaunchedEffect
        try {
            val llave = pedirLlaveVideo(canal)
            m.enableVideo()
            m.startPreview()
            val opciones = ChannelMediaOptions().apply {
                clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                publishCameraTrack = true
                publishMicrophoneTrack = true
                autoSubscribeAudio = true
                autoSubscribeVideo = true
            }
            val resultado = m.joinChannel(llave, canal, 0, opciones)
            if (resultado < 0) errorVideo = "No se pudo entrar a la llamada (código $resultado)"
        } catch (e: Exception) {
            errorVideo = "No se pudo obtener la llave de video: " + (e.message ?: "")
        }
    }

    DisposableEffect(motor) {
        onDispose {
            motor?.apply {
                stopPreview()
                leaveChannel()
            }
            RtcEngine.destroy()
        }
    }

    val min = segundosRestantes / 60
    val seg = segundosRestantes % 60
    Box(
        Modifier
            .fillMaxWidth()
            .height(460.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF1E2A27)),
    ) {
        // Video de la otra persona (pantalla grande)
        val remoto = uidRemoto
        if (remoto != null && motor != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { motor.setupRemoteVideo(VideoCanvas(it, VideoCanvas.RENDER_MODE_HIDDEN, remoto)) }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(iniciales, tamano = 96)
                Text(nombre, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    errorVideo ?: if (conectado) "Esperando a que $nombre entre a la llamada…" else "Conectando…",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Tiempo restante
        Text(
            "%02d:%02d".format(min, seg),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .background(
                    if (segundosRestantes <= 120) Rojo else Color.Black.copy(alpha = 0.4f),
                    RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )

        // Mi cámara (pequeña)
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .size(width = 96.dp, height = 132.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF3B4A46))
                .border(2.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (motor != null && cam) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).also {
                            it.setZOrderMediaOverlay(true)
                            motor.setupLocalVideo(VideoCanvas(it, VideoCanvas.RENDER_MODE_HIDDEN, 0))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text("Cámara apagada", color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            BotonSecundario(if (mic) "Silenciar" else "Activar mic") {
                mic = !mic
                motor?.muteLocalAudioStream(!mic)
            }
        }
        Box(Modifier.weight(1f)) {
            BotonSecundario(if (cam) "Apagar cámara" else "Encender cámara") {
                cam = !cam
                motor?.muteLocalVideoStream(!cam)
                motor?.enableLocalVideo(cam)
            }
        }
    }
    BotonSecundario("Cambiar cámara") { motor?.switchCamera() }
    BotonPrincipal("Terminar sesión", color = Rojo, alTocar = alColgar)
}

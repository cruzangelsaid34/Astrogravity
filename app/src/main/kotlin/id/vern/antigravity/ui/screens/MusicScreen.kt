package id.vern.antigravity.ui.screens

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.vern.antigravity.service.MusicNotificationService

/**
 * Reproductor del stream de musica en vivo (Zeno FM).
 *
 * El reproductor vive en el objeto [MusicStreamPlayer], no en la
 * pantalla: asi la musica sigue sonando al cambiar a otra seccion
 * (Chat, Publicar, Historias o Perfil). No toca el chat.
 */
object MusicStreamPlayer {

    /** Stream en vivo de la musica. */
    const val STREAM_URL = "https://stream.zeno.fm/f3wvbbqmdg8uv"

    enum class State {
        IDLE,
        LOADING,
        PLAYING,
        PAUSED,
        ERROR
    }

    var state by mutableStateOf(State.IDLE)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    private var player: MediaPlayer? = null

    private var appContext: Context? = null

    /** Guarda el contexto para mostrar/quitar la notificacion de musica. */
    fun attach(context: Context) {
        appContext = context.applicationContext
    }

    /** Cambia el estado y sincroniza la notificacion de musica. */
    private fun updateState(newState: State) {
        state = newState
        appContext?.let { MusicNotificationService.sync(it) }
    }

    /** Play / pausa: si no hay nada cargado, conecta con el stream. */
    fun toggle() {
        when (state) {
            State.PLAYING -> pause()
            State.PAUSED -> resume()
            State.IDLE, State.ERROR -> startStream()
            State.LOADING -> { /* Esperando a que conecte; no hacer nada. */ }
        }
    }

    fun pause() {
        try {
            player?.pause()
            updateState(State.PAUSED)
        } catch (e: Exception) {
            updateState(State.ERROR)
            errorMessage = "No se pudo pausar la música."
        }
    }

    fun resume() {
        try {
            player?.start()
            updateState(State.PLAYING)
        } catch (e: Exception) {
            updateState(State.ERROR)
            errorMessage = "No se pudo reanudar la música."
        }
    }

    fun retry() {
        startStream()
    }

    fun stop() {
        releasePlayer()
        updateState(State.IDLE)
        errorMessage = null
    }

    private fun startStream() {
        releasePlayer()
        errorMessage = null
        updateState(State.LOADING)
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(STREAM_URL)
                setOnPreparedListener {
                    updateState(State.PLAYING)
                    it.start()
                }
                setOnErrorListener { _, _, _ ->
                    updateState(State.ERROR)
                    errorMessage = "No se pudo conectar con el stream. Revisa tu internet."
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            updateState(State.ERROR)
            errorMessage = "No se pudo conectar con el stream. Revisa tu internet."
        }
    }

    private fun releasePlayer() {
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        MusicStreamPlayer.attach(context)
        // Si la musica ya esta sonando al entrar, asegurar la notificacion.
        MusicNotificationService.sync(context)
    }
    val state = MusicStreamPlayer.state
    val errorMessage = MusicStreamPlayer.errorMessage

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("Música") })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(32.dp))

            // Icono de musica.
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(128.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = "Música",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(64.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "Música en vivo",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when (state) {
                    MusicStreamPlayer.State.IDLE -> "Toca reproducir para escuchar el stream en vivo."
                    MusicStreamPlayer.State.LOADING -> "Conectando con el stream…"
                    MusicStreamPlayer.State.PLAYING -> "● Sonando en vivo"
                    MusicStreamPlayer.State.PAUSED -> "En pausa"
                    MusicStreamPlayer.State.ERROR -> errorMessage
                        ?: "No se pudo conectar con el stream."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (state == MusicStreamPlayer.State.ERROR) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            if (state == MusicStreamPlayer.State.LOADING) {
                CircularProgressIndicator()
            } else {
                // Boton grande de play / pausa.
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.size(88.dp)
                ) {
                    IconButton(
                        onClick = { MusicStreamPlayer.toggle() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Icon(
                            imageVector = if (state == MusicStreamPlayer.State.PLAYING) {
                                Icons.Filled.Pause
                            } else {
                                Icons.Filled.PlayArrow
                            },
                            contentDescription = if (state == MusicStreamPlayer.State.PLAYING) {
                                "Pausar"
                            } else {
                                "Reproducir"
                            },
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (state == MusicStreamPlayer.State.ERROR) {
                Button(onClick = { MusicStreamPlayer.retry() }) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Reintentar")
                }
                Spacer(modifier = Modifier.height(16.dp))
            } else if (state == MusicStreamPlayer.State.PLAYING ||
                state == MusicStreamPlayer.State.PAUSED
            ) {
                Button(onClick = { MusicStreamPlayer.stop() }) {
                    Text("Detener")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Text(
                text = "La música sigue sonando mientras usas las otras secciones de la app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = MusicStreamPlayer.STREAM_URL,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

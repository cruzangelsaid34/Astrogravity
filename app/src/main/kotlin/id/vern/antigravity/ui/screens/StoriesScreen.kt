package id.vern.antigravity.ui.screens

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.CeoService
import id.vern.antigravity.peoplechat.CeoState
import id.vern.antigravity.peoplechat.CommunityService
import id.vern.antigravity.peoplechat.CommunityStory
import id.vern.antigravity.peoplechat.PeopleChatService
import id.vern.antigravity.peoplechat.PeopleProfileStore
import id.vern.antigravity.peoplechat.storyTimeLeftLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun queryFileName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    } catch (e: Exception) {
        null
    }
}

/**
 * Duracion de un video en segundos, o null si no se pudo leer.
 * Se usa para validar el maximo de 3 minutos de las historias.
 */
private fun videoDurationSeconds(context: Context, uri: Uri): Long? {
    return try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
        try {
            retriever.release()
        } catch (_: Exception) {
        }
        ms?.let { it / 1000 }
    } catch (e: Exception) {
        null
    }
}

/**
 * Seccion Historias: fotos y videos de maximo 3 minutos que duran
 * 24 horas. Solo se muestran las activas (ultimas 24 h).
 * No toca el chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val usernameSet = AuthModeStore.hasUsername(context)
    val myUsername = AuthModeStore.getUsername(context)
    // Con el perfil privado no se comparte la foto en las historias nuevas.
    val myAvatar = if (PeopleProfileStore.isPerfilPublico(context)) {
        PeopleProfileStore.getAvatarUrl(context)
    } else {
        ""
    }

    var stories by remember { mutableStateOf<List<CommunityStory>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var uploadBusy by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }

    var viewing by remember { mutableStateOf<CommunityStory?>(null) }
    var deleteTarget by remember { mutableStateOf<CommunityStory?>(null) }

    fun refetch() {
        scope.launch {
            try {
                val fetched = CommunityService.fetchStories()
                try {
                    CommunityService.sweepExpiredStories(fetched)
                } catch (_: Exception) {
                }
                stories = fetched
                loadError = null
            } catch (e: Exception) {
                if (stories.isEmpty()) {
                    loadError = "No se pudieron cargar las historias. Revisa tu internet."
                }
            } finally {
                loading = false
            }
        }
    }

    // Actualiza las historias cada 15 segundos.
    LaunchedEffect(usernameSet) {
        if (!usernameSet) return@LaunchedEffect
        refetch()
        while (true) {
            delay(15_000)
            refetch()
        }
    }

    /** Sube la foto o el video elegido y lo publica como historia. */
    fun uploadAndPost(uri: Uri, mediaTipo: String) {
        scope.launch {
            uploadBusy = true
            uploadError = null
            try {
                // El CEO puede banear: un baneado no puede subir historias.
                val ceo = try {
                    CeoService.getCachedOrFetch()
                } catch (_: Exception) {
                    CeoState.EMPTY
                }
                if (CeoService.activeBan(ceo, myUsername) != null) {
                    uploadError = "Estás baneado, no puedes subir historias."
                    uploadBusy = false
                    return@launch
                }
                if (mediaTipo == "video") {
                    val seconds = videoDurationSeconds(context, uri)
                    if (seconds != null && seconds > CommunityService.STORY_MAX_DURATION_SECONDS) {
                        uploadError = "El video dura ${seconds / 60}m ${seconds % 60}s. " +
                            "Las historias aceptan videos de máximo 3 minutos."
                        uploadBusy = false
                        return@launch
                    }
                }
                val carpeta = "historias"
                val mime = context.contentResolver.getType(uri)
                    ?: if (mediaTipo == "video") "video/mp4" else "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw java.io.IOException("No se pudo leer el archivo")
                val nombre = queryFileName(context, uri)
                    ?: if (mediaTipo == "video") "video.mp4" else "foto.jpg"
                val url = PeopleChatService.uploadMedia(bytes, mime, carpeta, myUsername, nombre)
                CommunityService.createStory(
                    usuario = myUsername,
                    mediaUrl = url,
                    mediaTipo = mediaTipo,
                    avatarUrl = myAvatar.takeIf { it.isNotBlank() }
                )
                refetch()
            } catch (e: Exception) {
                uploadError = "No se pudo subir la historia. Revisa tu internet."
            } finally {
                uploadBusy = false
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAndPost(uri, "foto")
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAndPost(uri, "video")
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Historias") },
                actions = {
                    IconButton(onClick = { refetch() }) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Actualizar"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!usernameSet) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Primero elige tu nombre de usuario en el Chat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = "Las historias duran 24 horas. Videos de máximo 3 minutos.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (loading && stories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (loadError != null && stories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = loadError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    // Circulo para agregar una historia propia.
                    item(key = "add") {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(72.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        2.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        CircleShape
                                    )
                                    .clickable {
                                        // Foto por defecto; el video se elige con
                                        // mantener presionado.
                                        photoPicker.launch("image/*")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Agregar historia",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tu historia",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            TextButton(
                                onClick = { videoPicker.launch("video/*") },
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("🎥 Video", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    items(stories, key = { it.id }) { story ->
                        StoryCircle(
                            story = story,
                            onClick = { viewing = story }
                        )
                    }
                }

                if (stories.isEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "No hay historias activas. ¡Publica la primera!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uploadBusy) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Subiendo historia…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (uploadError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = uploadError ?: "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    // Visor de historia a pantalla completa.
    val current = viewing
    if (current != null) {
        StoryViewer(
            story = current,
            isMine = current.autorNombre == myUsername,
            onClose = { viewing = null },
            onDelete = { deleteTarget = current }
        )
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar historia") },
            text = { Text("¿Seguro que quieres eliminar esta historia?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                CommunityService.deleteStory(deleting.id)
                                viewing = null
                                refetch()
                            } catch (e: Exception) {
                                uploadError = "No se pudo eliminar la historia."
                            }
                        }
                        deleteTarget = null
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

/** Circulo de una historia: avatar del autor con borde y nombre. */
@Composable
private fun StoryCircle(
    story: CommunityStory,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                .padding(3.dp)
        ) {
            AuthorAvatar(
                avatarUrl = story.autorAvatar,
                nombre = story.autorNombre,
                size = 58.dp
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = story.autorNombre +
                if (story.autorNombre == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = storyTimeLeftLabel(story.creadoEn),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

/** Visor de historia a pantalla completa: foto o video con autor y cierre. */
@Composable
private fun StoryViewer(
    story: CommunityStory,
    isMine: Boolean,
    onClose: () -> Unit,
    onDelete: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (story.tipo == "video") {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(story.url))
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setOnPreparedListener { it.start() }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = story.url,
                    contentDescription = "Historia de ${story.autorNombre}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Barra superior: autor, tiempo restante y cierre.
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AuthorAvatar(
                        avatarUrl = story.autorAvatar,
                        nombre = story.autorNombre,
                        size = 36.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = story.autorNombre +
                                if (story.autorNombre == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = storyTimeLeftLabel(story.creadoEn),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    if (isMine) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Eliminar historia",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Cerrar",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

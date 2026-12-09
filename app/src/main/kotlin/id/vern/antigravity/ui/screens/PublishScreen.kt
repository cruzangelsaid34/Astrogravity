@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package id.vern.antigravity.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.MediaController
import android.widget.VideoView
import coil.compose.AsyncImage
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.CeoService
import id.vern.antigravity.peoplechat.CeoState
import id.vern.antigravity.peoplechat.CommunityPost
import id.vern.antigravity.peoplechat.CommunityService
import id.vern.antigravity.peoplechat.PeopleChatService
import id.vern.antigravity.peoplechat.PeopleProfileStore
import id.vern.antigravity.peoplechat.formatCommunityDate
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
 * Muro de publicaciones (seccion Publicar), tipo MichiHub: texto,
 * fotos y videos. Cada publicacion muestra su autor y su fecha.
 * No toca el chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublishScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val usernameSet = AuthModeStore.hasUsername(context)
    val myUsername = AuthModeStore.getUsername(context)
    // Con el perfil privado no se comparte la foto en lo nuevo que publiques.
    val myAvatar = if (PeopleProfileStore.isPerfilPublico(context)) {
        PeopleProfileStore.getAvatarUrl(context)
    } else {
        ""
    }

    var posts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var texto by remember { mutableStateOf("") }
    var pendingMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pendingMediaTipo by remember { mutableStateOf("foto") }
    var pendingMediaNombre by remember { mutableStateOf("") }
    var publishing by remember { mutableStateOf(false) }
    var publishError by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<CommunityPost?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    // Carga breve al abrir Buscar gente: la misma pantalla de
    // carga de MichiHub que al cambiar de seccion (450 ms).
    var searchLoading by remember { mutableStateOf(false) }

    // Favoritas y "me gusta": solo en este telefono (ver PeopleProfileStore).
    var likedIds by remember { mutableStateOf(PeopleProfileStore.getMeGusta(context)) }
    var favoritaIds by remember { mutableStateOf(PeopleProfileStore.getFavoritas(context)) }
    var showFavoritasOnly by remember { mutableStateOf(false) }

    // Comentarios.
    var expandedPostId by remember { mutableStateOf<String?>(null) }
    var commentsByPost by remember { mutableStateOf<Map<String, List<CommunityPost>>>(emptyMap()) }
    var commentDraft by remember { mutableStateOf("") }
    var commentSending by remember { mutableStateOf(false) }
    var deleteCommentTarget by remember { mutableStateOf<CommunityPost?>(null) }

    fun refetch() {
        scope.launch {
            try {
                posts = CommunityService.fetchPosts()
                loadError = null
            } catch (e: Exception) {
                if (posts.isEmpty()) {
                    loadError = "No se pudo cargar el muro. Revisa tu internet."
                }
            } finally {
                loading = false
            }
        }
    }

    // Actualiza el muro cada 15 segundos.
    LaunchedEffect(usernameSet) {
        if (!usernameSet) return@LaunchedEffect
        refetch()
        while (true) {
            delay(15_000)
            refetch()
        }
    }

    /** Carga los comentarios de una publicacion. */
    fun loadComments(post: CommunityPost) {
        scope.launch {
            try {
                val list = CommunityService.fetchComments(post.id)
                commentsByPost = commentsByPost + (post.id to list)
            } catch (e: Exception) {
            }
        }
    }

    /** Envia el comentario escrito en la publicacion dada. */
    fun sendComment(post: CommunityPost) {
        val text = commentDraft.trim()
        if (text.isEmpty() || commentSending) return
        commentSending = true
        scope.launch {
            try {
                CommunityService.createComment(
                    postId = post.id,
                    usuario = myUsername,
                    texto = text,
                    avatarUrl = myAvatar.takeIf { it.isNotBlank() }
                )
                commentDraft = ""
                loadComments(post)
            } catch (e: Exception) {
                publishError = "No se pudo enviar el comentario."
            } finally {
                commentSending = false
            }
        }
    }

    /** Sube el medio elegido (si hay) y publica. */
    fun publicar() {
        val text = texto.trim()
        val mediaUri = pendingMediaUri
        if (publishing) return
        if (text.isEmpty() && mediaUri == null) return
        publishing = true
        publishError = null
        scope.launch {
            try {
                // El CEO puede banear: un baneado no puede publicar.
                val ceo = try {
                    CeoService.getCachedOrFetch()
                } catch (_: Exception) {
                    CeoState.EMPTY
                }
                if (CeoService.activeBan(ceo, myUsername) != null) {
                    publishError = "Estás baneado, no puedes publicar."
                    return@launch
                }
                var mediaUrl: String? = null
                var mediaTipo = "foto"
                if (mediaUri != null) {
                    val carpeta = if (pendingMediaTipo == "video") "videos" else "fotos"
                    mediaTipo = pendingMediaTipo
                    val mime = context.contentResolver.getType(mediaUri)
                        ?: if (mediaTipo == "video") "video/mp4" else "image/jpeg"
                    val bytes = context.contentResolver.openInputStream(mediaUri)?.use { it.readBytes() }
                        ?: throw java.io.IOException("No se pudo leer el archivo")
                    val nombre = queryFileName(context, mediaUri)
                        ?: if (mediaTipo == "video") "video.mp4" else "foto.jpg"
                    mediaUrl = PeopleChatService.uploadMedia(bytes, mime, carpeta, myUsername, nombre)
                }
                CommunityService.createPost(
                    usuario = myUsername,
                    texto = if (text.isEmpty()) {
                        if (mediaTipo == "video") "🎥 Video" else "📷 Foto"
                    } else {
                        text
                    },
                    mediaUrl = mediaUrl,
                    mediaTipo = mediaTipo,
                    avatarUrl = myAvatar.takeIf { it.isNotBlank() }
                )
                texto = ""
                pendingMediaUri = null
                pendingMediaNombre = ""
                refetch()
            } catch (e: Exception) {
                publishError = "No se pudo publicar. Revisa tu internet."
            } finally {
                publishing = false
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pendingMediaUri = uri
            pendingMediaTipo = "foto"
            pendingMediaNombre = queryFileName(context, uri) ?: "foto.jpg"
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pendingMediaUri = uri
            pendingMediaTipo = "video"
            pendingMediaNombre = queryFileName(context, uri) ?: "video.mp4"
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (!showSearch) {
                TopAppBar(
                    title = { Text("Publicar") },
                    actions = {
                        IconButton(onClick = {
                            searchLoading = true
                            scope.launch {
                                delay(450)
                                showSearch = true
                                searchLoading = false
                            }
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Buscar gente"
                            )
                        }
                        IconButton(onClick = { refetch() }) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Actualizar"
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        if (searchLoading) {
            SectionLoadingScreen(sectionName = "Buscar gente")
            return@Scaffold
        }
        if (showSearch) {
            SearchPeopleScreen(
                onBack = { showSearch = false },
                modifier = Modifier.fillMaxSize()
            )
            return@Scaffold
        }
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
                .imePadding()
        ) {
            // Caja para publicar.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    OutlinedTextField(
                        value = texto,
                        onValueChange = { texto = it },
                        placeholder = { Text("¿Qué quieres compartir?") },
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pendingMediaUri != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = (if (pendingMediaTipo == "video") "🎥 " else "📷 ") + pendingMediaNombre,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                pendingMediaUri = null
                                pendingMediaNombre = ""
                            }) {
                                Text("Quitar")
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = { photoPicker.launch("image/*") }) {
                            Icon(
                                imageVector = Icons.Filled.Image,
                                contentDescription = "Foto"
                            )
                        }
                        IconButton(onClick = { videoPicker.launch("video/*") }) {
                            Icon(
                                imageVector = Icons.Filled.Videocam,
                                contentDescription = "Video"
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = { publicar() },
                            enabled = !publishing &&
                                (texto.trim().isNotEmpty() || pendingMediaUri != null)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (publishing) "Publicando…" else "Publicar")
                        }
                    }
                    if (publishError != null) {
                        Text(
                            text = publishError ?: "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            // Filtro: todas o solo favoritas.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !showFavoritasOnly,
                    onClick = { showFavoritasOnly = false },
                    label = { Text("Todas") }
                )
                FilterChip(
                    selected = showFavoritasOnly,
                    onClick = { showFavoritasOnly = true },
                    label = { Text("⭐ Favoritas") }
                )
            }

            val displayedPosts = if (showFavoritasOnly) {
                posts.filter { favoritaIds.contains(it.id) }
            } else {
                posts
            }

            if (loading && posts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (loadError != null && posts.isEmpty()) {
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
            } else if (displayedPosts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (showFavoritasOnly) {
                            "No tienes publicaciones favoritas todavía. Toca la estrella ⭐ en una publicación para guardarla."
                        } else {
                            "Aún no hay publicaciones. ¡Sé el primero en publicar!"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayedPosts, key = { it.id }) { post ->
                        PostCard(
                            post = post,
                            isMine = post.autorNombre == myUsername,
                            myUsername = myUsername,
                            isLiked = likedIds.contains(post.id),
                            isFavorita = favoritaIds.contains(post.id),
                            onToggleLike = {
                                likedIds = if (PeopleProfileStore.toggleMeGusta(context, post.id)) {
                                    likedIds + post.id
                                } else {
                                    likedIds - post.id
                                }
                            },
                            onToggleFavorita = {
                                favoritaIds = if (PeopleProfileStore.toggleFavorita(context, post.id)) {
                                    favoritaIds + post.id
                                } else {
                                    favoritaIds - post.id
                                }
                            },
                            commentsExpanded = expandedPostId == post.id,
                            comments = commentsByPost[post.id] ?: emptyList(),
                            commentDraft = commentDraft,
                            onCommentDraftChange = { commentDraft = it },
                            onToggleComments = {
                                if (expandedPostId == post.id) {
                                    expandedPostId = null
                                } else {
                                    expandedPostId = post.id
                                    loadComments(post)
                                }
                            },
                            onSendComment = { sendComment(post) },
                            commentSending = commentSending,
                            onDeleteComment = { deleteCommentTarget = it },
                            onDelete = { deleteTarget = post },
                            onOpenVideo = { url ->
                                try {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(url), "video/*")
                                        }
                                    )
                                } catch (e: Exception) {
                                    publishError = "No se pudo abrir el video."
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar publicación") },
            text = { Text("¿Seguro que quieres eliminar esta publicación?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                CommunityService.deletePost(deleting.id)
                                refetch()
                            } catch (e: Exception) {
                                publishError = "No se pudo eliminar la publicación."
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

    val deletingComment = deleteCommentTarget
    if (deletingComment != null) {
        AlertDialog(
            onDismissRequest = { deleteCommentTarget = null },
            title = { Text("Eliminar comentario") },
            text = { Text("¿Seguro que quieres eliminar este comentario?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                CommunityService.deleteComment(deletingComment.id)
                                val postId = CommunityService.commentPostId(deletingComment.descripcion)
                                if (postId != null) {
                                    commentsByPost = commentsByPost +
                                        (postId to CommunityService.fetchComments(postId))
                                }
                            } catch (e: Exception) {
                                publishError = "No se pudo eliminar el comentario."
                            }
                        }
                        deleteCommentTarget = null
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCommentTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

/** Circulo con la foto del autor o su inicial si no tiene foto. */
@Composable
fun AuthorAvatar(
    avatarUrl: String,
    nombre: String,
    size: androidx.compose.ui.unit.Dp = 40.dp
) {
    if (avatarUrl.isNotBlank()) {
        AsyncImage(
            model = avatarUrl,
            contentDescription = "Foto de $nombre",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = nombre.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/** Punto verde con el texto "En línea" para quien está usando la app. */
@Composable
fun OnlineIndicator(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Color(0xFF22C55E))
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "En línea",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF22C55E)
        )
    }
}

/**
 * Una publicacion del muro: autor, fecha, texto, foto o video, con
 * "me gusta", favorita y comentarios.
 */
@Composable
private fun PostCard(
    post: CommunityPost,
    isMine: Boolean,
    myUsername: String,
    isLiked: Boolean,
    isFavorita: Boolean,
    onToggleLike: () -> Unit,
    onToggleFavorita: () -> Unit,
    commentsExpanded: Boolean,
    comments: List<CommunityPost>,
    commentDraft: String,
    onCommentDraftChange: (String) -> Unit,
    onToggleComments: () -> Unit,
    onSendComment: () -> Unit,
    commentSending: Boolean,
    onDeleteComment: (CommunityPost) -> Unit,
    onDelete: () -> Unit,
    onOpenVideo: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AuthorAvatar(
                    avatarUrl = post.autorAvatar,
                    nombre = post.autorNombre
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = post.autorNombre +
                            if (post.autorNombre == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatCommunityDate(post.creadoEn),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isMine) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Eliminar publicación",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (post.descripcion.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = post.descripcion,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            // Foto o video: solo si hay URL (las de solo texto tienen url vacia).
            if (post.tipo == "foto" && post.url.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = post.url,
                    contentDescription = "Foto de la publicación",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else if (post.tipo == "video" && post.url.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(post.url))
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setOnPreparedListener { it.start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                TextButton(onClick = { onOpenVideo(post.url) }) {
                    Text("Abrir en reproductor")
                }
            }

            // Acciones: me gusta, comentarios y favorita.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (isLiked) {
                            Icons.Filled.Favorite
                        } else {
                            Icons.Outlined.FavoriteBorder
                        },
                        contentDescription = if (isLiked) "Quitar me gusta" else "Me gusta",
                        tint = if (isLiked) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Text(
                    text = if (isLiked) "Te gusta" else "Me gusta",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = onToggleComments) {
                    Icon(
                        imageVector = Icons.Filled.ChatBubbleOutline,
                        contentDescription = "Comentarios",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (commentsExpanded) {
                        "Comentarios (${comments.size})"
                    } else {
                        "Comentarios"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleFavorita) {
                    Icon(
                        imageVector = if (isFavorita) {
                            Icons.Filled.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = if (isFavorita) {
                            "Quitar de favoritas"
                        } else {
                            "Guardar en favoritas"
                        },
                        tint = if (isFavorita) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Lista de comentarios y caja para escribir uno.
            if (commentsExpanded) {
                // Al tocar el campo de comentario, subirlo para que el
                // teclado no lo tape (está dentro de la lista de posts).
                val commentBringIntoView = remember { BringIntoViewRequester() }
                val commentScope = rememberCoroutineScope()
                var commentFocused by remember { mutableStateOf(false) }
                val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                LaunchedEffect(imeVisible) {
                    if (imeVisible && commentFocused) {
                        commentBringIntoView.bringIntoView()
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    if (comments.isEmpty()) {
                        Text(
                            text = "Aún no hay comentarios. ¡Escribe el primero!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        for (comment in comments) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                AuthorAvatar(
                                    avatarUrl = comment.autorAvatar,
                                    nombre = comment.autorNombre,
                                    size = 28.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = comment.autorNombre +
                                                if (comment.autorNombre == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = formatCommunityDate(comment.creadoEn),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = CommunityService.commentText(comment.descripcion),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (comment.autorNombre == myUsername) {
                                    IconButton(
                                        onClick = { onDeleteComment(comment) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Eliminar comentario",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .bringIntoViewRequester(commentBringIntoView)
                    ) {
                        OutlinedTextField(
                            value = commentDraft,
                            onValueChange = onCommentDraftChange,
                            placeholder = { Text("Escribe un comentario…") },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { focusState ->
                                    commentFocused = focusState.isFocused
                                    if (focusState.isFocused) {
                                        commentScope.launch {
                                            commentBringIntoView.bringIntoView()
                                        }
                                    }
                                }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onSendComment,
                            enabled = !commentSending && commentDraft.trim().isNotEmpty()
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Enviar comentario"
                            )
                        }
                    }
                }
            }
        }
    }
}

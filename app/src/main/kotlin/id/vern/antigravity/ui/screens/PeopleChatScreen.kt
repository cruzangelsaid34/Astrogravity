@file:OptIn(ExperimentalLayoutApi::class)

package id.vern.antigravity.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import id.vern.antigravity.R
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.CeoService
import id.vern.antigravity.peoplechat.CeoState
import id.vern.antigravity.peoplechat.CeoWarning
import id.vern.antigravity.peoplechat.PeopleChatService
import id.vern.antigravity.peoplechat.PeopleMessage
import id.vern.antigravity.peoplechat.PeopleProfileStore
import id.vern.antigravity.peoplechat.PresenceService
import id.vern.antigravity.peoplechat.TypingService
import id.vern.antigravity.viewmodel.AntigravityViewModel
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun formatChatTime(iso: String): String {
    return try {
        OffsetDateTime.parse(iso)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    } catch (e: Exception) {
        ""
    }
}

private fun expiryLabel(segundos: Long?): String = when (segundos) {
    PeopleChatService.EXP_1_HORA_SEGUNDOS -> "1 h"
    PeopleChatService.EXP_24_HORAS_SEGUNDOS -> "24 h"
    PeopleChatService.EXP_7_DIAS_SEGUNDOS -> "7 días"
    else -> ""
}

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

/** Enlace para descargar la app, que se comparte al invitar amigos al chat. */
private const val INVITAR_ENLACE = "https://github.com/cruzangelsaid34/Astrogravity/releases"

/** Abre el compartir de Android con la invitacion al chat de MichiHub. */
private fun compartirInvitacion(context: Context) {
    val texto = "Únete al chat de MichiHub\n$INVITAR_ENLACE"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, texto)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Invitar amigos"))
    } catch (e: Exception) {
    }
}

/**
 * Chat principal de la app: chat entre personas estilo WhatsApp, por internet.
 * No usa el CLI ni el agente de Antigravity. La identidad es el nombre de
 * usuario guardado (maximo 30 caracteres); AngelSaid lleva palomita ✅.
 *
 * Oleada 2: fotos, videos, notas de voz, palomitas de leido,
 * borrar, responder, buscar, mensajes que se borran solos,
 * fijar.
 * Oleada 3: invitar amigos al chat; se quitaron stickers, GIFs,
 * encuestas, bloqueo, reenvio, edicion de mensajes y reacciones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleChatScreen(
    viewModel: AntigravityViewModel,
    onNavigateToSettings: () -> Unit,
    openSettingsRequestTrigger: Int = 0,
    onSettingsSheetVisibleChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var usernameSet by remember { mutableStateOf(AuthModeStore.hasUsername(context)) }
    var myUsername by remember { mutableStateOf(AuthModeStore.getUsername(context)) }
    var nameDraft by remember { mutableStateOf(AuthModeStore.getUsername(context)) }

    var messages by remember { mutableStateOf<List<PeopleMessage>>(emptyList()) }

    // Quien esta en linea: usuarios con un mensaje en los ultimos 5 minutos.
    val onlineUsers = remember(messages) {
        PresenceService.onlineUsersFromMessages(messages)
    }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }

    // Quien esta escribiendo ahora mismo (Realtime; ver TypingService).
    val typingUsers by TypingService.typingUsers.collectAsState()
    val typingNames = remember(typingUsers, messages) {
        typingUsers
            .filterKeys { it != myUsername.lowercase() }
            .filterValues { System.currentTimeMillis() - it < TypingService.TYPING_TTL_MS }
            .keys
            .mapNotNull { lower ->
                messages.lastOrNull { it.usuario.lowercase() == lower }?.usuario
                    ?: lower.replaceFirstChar { c -> c.uppercaseChar() }
            }
            .distinct()
    }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }

    // Estado del CEO (bans, advertencias, chat cerrado). Se lee al abrir
    // el chat y cada ~32 segundos en el sondeo de mensajes.
    var ceoState by remember { mutableStateOf(CeoState.EMPTY) }
    var ceoWarning by remember { mutableStateOf<CeoWarning?>(null) }
    var warnedKey by remember { mutableStateOf<String?>(null) }
    var uploadBusy by remember { mutableStateOf(false) }

    var pinnedIds by remember { mutableStateOf(PeopleProfileStore.getMensajesFijados(context)) }

    // Busqueda
    var searchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<PeopleMessage>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    // Responder / caducidad / ver una vez (se aplican al siguiente mensaje)
    var replyTo by remember { mutableStateOf<PeopleMessage?>(null) }
    var pendingExpiry by remember {
        mutableStateOf<Long?>(PeopleProfileStore.getBorradoAutomaticoSegundos(context).takeIf { it > 0 })
    }
    var verUnaVezNext by remember { mutableStateOf(false) }

    // Menus y dialogos
    var showAttachMenu by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<PeopleMessage?>(null) }
    var deleteTarget by remember { mutableStateOf<PeopleMessage?>(null) }

    // Notas de voz
    var isRecording by remember { mutableStateOf(false) }
    val recorderRef = remember { mutableStateOf<MediaRecorder?>(null) }
    val recorderFile = remember { mutableStateOf<File?>(null) }
    val mediaPlayer = remember { MediaPlayer() }
    var playingAudioId by remember { mutableStateOf<Long?>(null) }

    // Ids de mensajes ver_una_vez ya mostrados (para borrarlos una sola vez).
    val viewOnceShown = remember { mutableSetOf<Long>() }

    var showSettingsBottomSheet by remember { mutableStateOf(false) }

    LaunchedEffect(openSettingsRequestTrigger) {
        if (openSettingsRequestTrigger > 0) {
            showSettingsBottomSheet = true
        }
    }

    LaunchedEffect(showSettingsBottomSheet) {
        onSettingsSheetVisibleChange?.invoke(showSettingsBottomSheet)
    }

    DisposableEffect(Unit) {
        mediaPlayer.setOnCompletionListener { playingAudioId = null }
        onDispose {
            TypingService.disconnect()
            try {
                recorderRef.value?.release()
            } catch (_: Exception) {
            }
            try {
                mediaPlayer.release()
            } catch (_: Exception) {
            }
        }
    }

    // Busqueda con debounce: se ejecuta 400 ms despues de dejar de teclear.
    LaunchedEffect(searchQuery, searchActive) {
        if (!searchActive) return@LaunchedEffect
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            searchResults = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(400)
        searching = true
        try {
            searchResults = PeopleChatService.searchMessages(query)
        } catch (e: Exception) {
            searchResults = emptyList()
        } finally {
            searching = false
        }
    }

    fun refetch() {
        scope.launch {
            try {
                messages = PeopleChatService.fetchMessages()
            } catch (e: Exception) {
            }
        }
    }

    /**
     * Envia un mensaje (texto y/o medio) aplicando la respuesta y la caducidad.
     * Despues limpia la respuesta y la caducidad.
     */
    fun enviarMensaje(
        texto: String,
        mediaUrl: String? = null,
        mediaTipo: String? = null,
        verUnaVez: Boolean = false
    ) {
        if (sending) return
        sending = true
        sendError = null
        val reply = replyTo
        val expiry = pendingExpiry
        scope.launch {
            try {
                // El CEO puede banear o cerrar el chat: no enviar en ese caso.
                val freshCeo = try {
                    CeoService.fetchState()
                } catch (_: Exception) {
                    ceoState
                }
                ceoState = freshCeo
                if (CeoService.activeBan(freshCeo, myUsername) != null) {
                    sendError = "Estás baneado, no puedes enviar mensajes."
                    return@launch
                }
                if (freshCeo.chatCerrado && !CeoService.isCeo(myUsername)) {
                    sendError = "El chat está cerrado por el CEO."
                    return@launch
                }
                PeopleChatService.sendMessage(
                    usuario = myUsername,
                    texto = texto,
                    mediaUrl = mediaUrl,
                    mediaTipo = mediaTipo,
                    respuestaAId = reply?.id,
                    respuestaAUsuario = reply?.usuario?.takeIf { it.isNotBlank() },
                    respuestaATexto = reply?.texto?.takeIf { it.isNotBlank() },
                    verUnaVez = verUnaVez,
                    expiraEnSegundos = expiry
                )
                replyTo = null
                pendingExpiry = null
                verUnaVezNext = false
                messages = PeopleChatService.fetchMessages()
            } catch (e: Exception) {
                sendError = "No se pudo enviar. Revisa tu internet."
            } finally {
                sending = false
            }
        }
    }

    fun enviarTexto() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        input = ""
        TypingService.sendStopped(myUsername)
        enviarMensaje(text)
    }

    /** Sube un archivo elegido de la galeria y lo envia como foto o video. */
    fun uploadAndSend(uri: Uri, carpeta: String, mediaTipo: String, mimeFallback: String, nombreFallback: String) {
        scope.launch {
            uploadBusy = true
            try {
                val mime = context.contentResolver.getType(uri) ?: mimeFallback
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw java.io.IOException("No se pudo leer el archivo")
                val nombre = queryFileName(context, uri) ?: nombreFallback
                val url = PeopleChatService.uploadMedia(bytes, mime, carpeta, myUsername, nombre)
                val caption = if (mediaTipo == "foto") "📷 Foto" else "🎥 Video"
                enviarMensaje(caption, mediaUrl = url, mediaTipo = mediaTipo, verUnaVez = verUnaVezNext)
            } catch (e: Exception) {
                sendError = "No se pudo subir el archivo. Revisa tu internet."
            } finally {
                uploadBusy = false
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAndSend(uri, "fotos", "foto", "image/jpeg", "foto.jpg")
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadAndSend(uri, "videos", "video", "video/mp4", "video.mp4")
    }

    fun startRecording() {
        try {
            val file = File(context.cacheDir, "voz_${System.currentTimeMillis()}.m4a")
            val recorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorderRef.value = recorder
            recorderFile.value = file
            isRecording = true
        } catch (e: Exception) {
            sendError = "No se pudo grabar el audio."
        }
    }

    fun stopRecorderOnly(): File? {
        val recorder = recorderRef.value
        val file = recorderFile.value
        recorderRef.value = null
        recorderFile.value = null
        isRecording = false
        if (recorder != null) {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            try {
                recorder.release()
            } catch (_: Exception) {
            }
        }
        return file
    }

    fun stopRecordingAndSend() {
        val file = stopRecorderOnly() ?: return
        scope.launch {
            uploadBusy = true
            try {
                val bytes = file.readBytes()
                val url = PeopleChatService.uploadMedia(bytes, "audio/mp4", "audios", myUsername, file.name)
                enviarMensaje("🎤 Nota de voz", mediaUrl = url, mediaTipo = "audio")
            } catch (e: Exception) {
                sendError = "No se pudo enviar la nota de voz."
            } finally {
                uploadBusy = false
                try {
                    file.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun cancelRecording() {
        val file = stopRecorderOnly()
        try {
            file?.delete()
        } catch (_: Exception) {
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording() else sendError = "Se necesita el permiso de micrófono para grabar voz."
    }

    fun onMicClick() {
        if (isRecording) {
            stopRecordingAndSend()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            startRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleAudio(msg: PeopleMessage) {
        if (playingAudioId == msg.id) {
            try {
                mediaPlayer.pause()
            } catch (_: Exception) {
            }
            playingAudioId = null
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                mediaPlayer.reset()
                mediaPlayer.setDataSource(msg.mediaUrl)
                mediaPlayer.prepare()
                mediaPlayer.start()
                withContext(Dispatchers.Main) { playingAudioId = msg.id }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { sendError = "No se pudo reproducir el audio." }
            }
        }
    }

    fun togglePin(msg: PeopleMessage) {
        if (PeopleProfileStore.isMensajeFijado(context, msg.id)) {
            PeopleProfileStore.desfijarMensaje(context, msg.id)
        } else {
            PeopleProfileStore.fijarMensaje(context, msg.id)
        }
        pinnedIds = PeopleProfileStore.getMensajesFijados(context)
    }

    // Actualiza el chat cada 4 segundos para que los mensajes lleguen casi en tiempo real.
    LaunchedEffect(usernameSet) {
        if (!usernameSet) return@LaunchedEffect
        TypingService.connect()
        try {
            ceoState = CeoService.getCachedOrFetch(force = true)
        } catch (_: Exception) {
        }
        var ceoTick = 0
        while (true) {
            try {
                val fetched = PeopleChatService.fetchMessages()
                try {
                    PeopleChatService.sweepExpired(fetched)
                } catch (_: Exception) {
                }
                val noVistos = fetched
                    .filter { it.usuario != myUsername && !it.visto }
                    .map { it.id }
                if (noVistos.isNotEmpty()) {
                    try {
                        PeopleChatService.markSeen(noVistos)
                    } catch (_: Exception) {
                    }
                }
                // Los mensajes de ver una sola vez se borran 10 segundos
                // despues de mostrarse por primera vez (solo los de otros;
                // los propios se borran cuando el otro los ve).
                for (msg in fetched) {
                    if (msg.verUnaVez && msg.usuario != myUsername && !viewOnceShown.contains(msg.id)) {
                        viewOnceShown.add(msg.id)
                        scope.launch {
                            delay(10_000)
                            try {
                                PeopleChatService.deleteViewOnce(msg.id)
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
                messages = fetched
                loadError = null
            } catch (e: Exception) {
                if (messages.isEmpty()) {
                    loadError = "No se pudo cargar el chat. Revisa tu internet."
                }
            } finally {
                loading = false
            }
            // Estado del CEO cada ~32 s y aviso de advertencia (una sola vez).
            ceoTick++
            if (ceoTick % 8 == 0) {
                try {
                    ceoState = CeoService.getCachedOrFetch(force = true)
                } catch (_: Exception) {
                }
            }
            val warning = CeoService.activeWarning(ceoState, myUsername)
            val warningKey = warning?.let { it.usuario + "|" + it.motivo + "|" + it.fecha }
            if (warning != null && warningKey != warnedKey) {
                warnedKey = warningKey
                ceoWarning = warning
            }
            delay(4000)
        }
    }

    val visibleMessages = messages
    val pinnedMessages = messages.filter { pinnedIds.contains(it.id.toString()) }
    val listState = rememberLazyListState()
    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isEmpty() || searchActive) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (lastVisible >= visibleMessages.size - 2) {
            listState.scrollToItem(visibleMessages.lastIndex)
        }
    }

    // Al abrir el teclado, bajar al último mensaje para que la barra
    // de escribir no tape el chat ni el último mensaje.
    // (Se detecta con el alto del IME, sin API experimental.)
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(imeVisible) {
        if (imeVisible && visibleMessages.isNotEmpty() && !searchActive) {
            listState.scrollToItem(visibleMessages.lastIndex)
        }
    }

    val shownMessages = if (searchActive && searchQuery.trim().isNotEmpty()) searchResults else visibleMessages

    // Si el CEO me baneo o cerro el chat, se muestra eso en vez del chat.
    val myBan = CeoService.activeBan(ceoState, myUsername)
    if (myBan != null) {
        CeoBannedScreen(ban = myBan, modifier = modifier)
        return
    }
    if (ceoState.chatCerrado && !CeoService.isCeo(myUsername)) {
        CeoChatClosedScreen(modifier = modifier)
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Chat") },
                actions = {
                    IconButton(onClick = { compartirInvitacion(context) }) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Invitar amigos"
                        )
                    }
                    IconButton(onClick = {
                        searchActive = !searchActive
                        if (!searchActive) {
                            searchQuery = ""
                            searchResults = emptyList()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Buscar"
                        )
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Ajustes"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!usernameSet) {
            // Sin nombre guardado: pedirlo antes de chatear.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Elige tu nombre de usuario",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Asi te veran las demas personas en el chat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { if (it.length <= 30) nameDraft = it },
                    label = { Text("Nombre de usuario") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${nameDraft.length}/30",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        AuthModeStore.saveUsername(context, nameDraft)
                        myUsername = AuthModeStore.getUsername(context)
                        usernameSet = true
                    },
                    enabled = nameDraft.isNotBlank()
                ) {
                    Text("Guardar y entrar al chat")
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (searchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar en el chat") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                searchQuery = ""
                                searchResults = emptyList()
                            }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Limpiar búsqueda"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Barra de mensajes fijados.
                if (!searchActive && pinnedMessages.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(pinnedMessages, key = { it.id }) { pinned ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.clickable {
                                    val index = visibleMessages.indexOfFirst { it.id == pinned.id }
                                    if (index >= 0) {
                                        scope.launch { listState.scrollToItem(index) }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = "Fijado",
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = pinned.texto.take(40),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                if (loading && messages.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (loadError != null && messages.isEmpty()) {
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
                    if (searchActive && searchQuery.trim().isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (searching) {
                                    "Buscando…"
                                } else {
                                    "${searchResults.size} resultado(s)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = {
                                searchActive = false
                                searchQuery = ""
                                searchResults = emptyList()
                            }) {
                                Text("Cerrar búsqueda")
                            }
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(shownMessages, key = { it.id }) { msg ->
                            PeopleMessageBubble(
                                msg = msg,
                                isMine = msg.usuario == myUsername,
                                isOnline = onlineUsers.contains(msg.usuario.lowercase()),
                                playingAudioId = playingAudioId,
                                onLongPress = { menuTarget = it },
                                onToggleAudio = { toggleAudio(it) },
                                onOpenVideo = { url ->
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(Uri.parse(url), "video/*")
                                            }
                                        )
                                    } catch (e: Exception) {
                                        sendError = "No se pudo abrir el video."
                                    }
                                }
                            )
                        }
                    }
                }

                if (sendError != null) {
                    Text(
                        text = sendError ?: "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (uploadBusy) {
                    Text(
                        text = "Subiendo…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }

                // Cita del mensaje al que se responde.
                if (replyTo != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Respondiendo a ${replyTo?.usuario}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = replyTo?.texto?.take(80) ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            }
                            IconButton(onClick = { replyTo = null }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Cancelar respuesta"
                                )
                            }
                        }
                    }
                }

                // Aviso de caducidad del siguiente mensaje.
                if (pendingExpiry != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "⏳ El siguiente mensaje se borra en ${expiryLabel(pendingExpiry)}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { pendingExpiry = null }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Quitar caducidad"
                                )
                            }
                        }
                    }
                }

                // Aviso de grabacion de voz.
                if (isRecording) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "● Grabando… toca el micrófono para enviar",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { cancelRecording() }) {
                                Text("Cancelar")
                            }
                        }
                    }
                }

                // Quien esta escribiendo ahora mismo.
                if (typingNames.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (typingNames.size) {
                                1 -> stringResource(R.string.typing_one, typingNames[0])
                                2 -> stringResource(R.string.typing_two, typingNames[0], typingNames[1])
                                else -> stringResource(R.string.typing_many)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        LoadingDots()
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .imePadding(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        IconButton(onClick = { showAttachMenu = true }) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Adjuntar"
                            )
                        }
                        DropdownMenu(
                            expanded = showAttachMenu,
                            onDismissRequest = { showAttachMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("📷 Foto") },
                                onClick = {
                                    showAttachMenu = false
                                    photoPicker.launch("image/*")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("🎥 Video") },
                                onClick = {
                                    showAttachMenu = false
                                    videoPicker.launch("video/*")
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("⏳ Se borra en 1 h") },
                                onClick = {
                                    pendingExpiry = PeopleChatService.EXP_1_HORA_SEGUNDOS
                                    showAttachMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("⏳ Se borra en 24 h") },
                                onClick = {
                                    pendingExpiry = PeopleChatService.EXP_24_HORAS_SEGUNDOS
                                    showAttachMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("⏳ Se borra en 7 días") },
                                onClick = {
                                    pendingExpiry = PeopleChatService.EXP_7_DIAS_SEGUNDOS
                                    showAttachMenu = false
                                }
                            )
                            if (pendingExpiry != null) {
                                DropdownMenuItem(
                                    text = { Text("No se borra") },
                                    onClick = {
                                        pendingExpiry = null
                                        showAttachMenu = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (verUnaVezNext) "👁️ Ver una vez ✓" else "👁️ Ver una vez"
                                    )
                                },
                                onClick = {
                                    verUnaVezNext = !verUnaVezNext
                                    showAttachMenu = false
                                }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            if (it.isNotBlank()) TypingService.sendTyping(myUsername)
                        },
                        placeholder = { Text("Escribe un mensaje") },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    if (input.isBlank()) {
                        IconButton(onClick = { onMicClick() }) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = if (isRecording) "Enviar nota de voz" else "Grabar nota de voz"
                            )
                        }
                    } else {
                        IconButton(
                            onClick = { enviarTexto() },
                            enabled = !sending
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Enviar"
                            )
                        }
                    }
                }
            }
        }
    }

    // Menu de mantener presionado: acciones sobre el mensaje.
    val target = menuTarget
    if (target != null) {
        val isMineTarget = target.usuario == myUsername
        val isPinned = pinnedIds.contains(target.id.toString())
        AlertDialog(
            onDismissRequest = { menuTarget = null },
            title = { Text(if (isMineTarget) "Tu mensaje" else "Mensaje de ${target.usuario}") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            replyTo = target
                            menuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("↩️ Responder", modifier = Modifier.fillMaxWidth())
                    }
                    if (isMineTarget) {
                        TextButton(
                            onClick = {
                                deleteTarget = target
                                menuTarget = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🗑️ Eliminar", modifier = Modifier.fillMaxWidth())
                        }
                    }
                    TextButton(
                        onClick = {
                            togglePin(target)
                            menuTarget = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (isPinned) "📌 Desfijar" else "📌 Fijar",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { menuTarget = null }) {
                    Text("Cerrar")
                }
            }
        )
    }

    // Dialogo de confirmar eliminacion.
    val deleting = deleteTarget
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Eliminar mensaje") },
            text = { Text("¿Seguro que quieres eliminar este mensaje?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            try {
                                PeopleChatService.deleteMessage(deleting.id)
                                if (pinnedIds.contains(deleting.id.toString())) {
                                    PeopleProfileStore.desfijarMensaje(context, deleting.id)
                                    pinnedIds = PeopleProfileStore.getMensajesFijados(context)
                                }
                                refetch()
                            } catch (e: Exception) {
                                sendError = "No se pudo eliminar el mensaje."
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

    // Advertencia del CEO: se muestra una sola vez por advertencia.
    val warningToShow = ceoWarning
    if (warningToShow != null) {
        AlertDialog(
            onDismissRequest = { ceoWarning = null },
            title = { Text("Advertencia del CEO") },
            text = { Text(warningToShow.motivo) },
            confirmButton = {
                TextButton(onClick = { ceoWarning = null }) {
                    Text("Entendido")
                }
            }
        )
    }

    if (showSettingsBottomSheet) {
        SettingsBottomSheet(
            viewModel = viewModel,
            initialPage = SettingsPage.MAIN,
            onDismissRequest = { showSettingsBottomSheet = false }
        )
    }
}

/**
 * Una burbuja del chat: texto, foto, video o audio, con cita de
 * respuesta y palomitas de leido. Mantener presionado abre el
 * menu de acciones.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PeopleMessageBubble(
    msg: PeopleMessage,
    isMine: Boolean,
    isOnline: Boolean = false,
    playingAudioId: Long?,
    onLongPress: (PeopleMessage) -> Unit,
    onToggleAudio: (PeopleMessage) -> Unit,
    onOpenVideo: (String) -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier.widthIn(max = 300.dp),
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
        ) {
            Surface(
                color = if (isMine) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.combinedClickable(
                    onClick = {},
                    onLongClick = { onLongPress(msg) }
                )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    // Cita del mensaje respondido.
                    if (msg.respuestaAId != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Text(
                                    text = msg.respuestaAUsuario,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = msg.respuestaATexto.take(100),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    if (!isMine) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = msg.usuario +
                                    if (msg.usuario == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (isOnline) {
                                Spacer(modifier = Modifier.width(6.dp))
                                OnlineIndicator()
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    when {
                        msg.mediaTipo == "foto" -> {
                            AsyncImage(
                                model = msg.mediaUrl,
                                contentDescription = "Foto",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            if (msg.texto.isNotBlank() && msg.texto != "📷 Foto") {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = msg.texto,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        msg.mediaTipo == "video" -> {
                            AndroidView(
                                factory = { ctx ->
                                    VideoView(ctx).apply {
                                        setVideoURI(Uri.parse(msg.mediaUrl))
                                        val controller = MediaController(ctx)
                                        controller.setAnchorView(this)
                                        setMediaController(controller)
                                        setOnPreparedListener { it.start() }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            TextButton(onClick = { onOpenVideo(msg.mediaUrl) }) {
                                Text("Abrir en reproductor")
                            }
                        }
                        msg.mediaTipo == "audio" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onToggleAudio(msg) }) {
                                    Icon(
                                        imageVector = if (playingAudioId == msg.id) {
                                            Icons.Filled.Pause
                                        } else {
                                            Icons.Filled.PlayArrow
                                        },
                                        contentDescription = if (playingAudioId == msg.id) {
                                            "Pausar"
                                        } else {
                                            "Reproducir"
                                        }
                                    )
                                }
                                Text(
                                    text = "🎤 Nota de voz",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = msg.texto,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (msg.mediaTipo.startsWith(PeopleChatService.EXP_PREFIX)) {
                                Text(
                                    text = "⏳ Se borra solo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatChatTime(msg.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isMine) {
                            Text(
                                text = if (msg.visto) " ✓✓" else " ✓",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.visto) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

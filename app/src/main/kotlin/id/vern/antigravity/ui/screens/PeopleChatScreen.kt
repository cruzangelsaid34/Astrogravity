package id.vern.antigravity.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.PeopleChatService
import id.vern.antigravity.peoplechat.PeopleMessage
import id.vern.antigravity.viewmodel.AntigravityViewModel
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun formatChatTime(iso: String): String {
    return try {
        OffsetDateTime.parse(iso)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
    } catch (e: Exception) {
        ""
    }
}

/**
 * Chat principal de la app: chat entre personas estilo WhatsApp, por internet.
 * No usa el CLI ni el agente de Antigravity. La identidad es el nombre de
 * usuario guardado (maximo 30 caracteres); AngelSaid lleva palomita ✅.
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
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }

    var showSettingsBottomSheet by remember { mutableStateOf(false) }

    LaunchedEffect(openSettingsRequestTrigger) {
        if (openSettingsRequestTrigger > 0) {
            showSettingsBottomSheet = true
        }
    }

    LaunchedEffect(showSettingsBottomSheet) {
        onSettingsSheetVisibleChange?.invoke(showSettingsBottomSheet)
    }

    // Actualiza el chat cada 4 segundos para que los mensajes lleguen casi en tiempo real.
    LaunchedEffect(usernameSet) {
        if (!usernameSet) return@LaunchedEffect
        while (true) {
            try {
                messages = PeopleChatService.fetchMessages()
                loadError = null
            } catch (e: Exception) {
                if (messages.isEmpty()) {
                    loadError = "No se pudo cargar el chat. Revisa tu internet."
                }
            } finally {
                loading = false
            }
            delay(4000)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isEmpty()) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        if (lastVisible >= messages.size - 2) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    fun sendMessage() {
        val text = input.trim()
        if (text.isEmpty() || sending) return
        sending = true
        sendError = null
        input = ""
        scope.launch {
            try {
                PeopleChatService.sendMessage(myUsername, text)
                messages = PeopleChatService.fetchMessages()
            } catch (e: Exception) {
                sendError = "No se pudo enviar. Revisa tu internet."
                input = text
            } finally {
                sending = false
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Chat") },
                actions = {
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
                    .padding(24.dp),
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
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(messages, key = { it.id }) { msg ->
                            val isMine = msg.usuario == myUsername
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    color = if (isMine) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.widthIn(max = 300.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        if (!isMine) {
                                            Text(
                                                text = msg.usuario +
                                                    if (msg.usuario == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                        }
                                        Text(
                                            text = msg.texto,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = formatChatTime(msg.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Escribe un mensaje") },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { sendMessage() },
                        enabled = input.isNotBlank() && !sending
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

    if (showSettingsBottomSheet) {
        SettingsBottomSheet(
            viewModel = viewModel,
            initialPage = SettingsPage.MAIN,
            onDismissRequest = { showSettingsBottomSheet = false }
        )
    }
}

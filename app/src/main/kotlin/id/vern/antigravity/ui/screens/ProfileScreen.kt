@file:OptIn(ExperimentalLayoutApi::class)

package id.vern.antigravity.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.PeopleChatService
import id.vern.antigravity.peoplechat.PeopleProfileStore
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
 * Mi perfil: foto de perfil, foto de portada y descripcion
 * (biografia). Las fotos se suben al bucket "comunidad" de Supabase
 * y la URL queda guardada en el telefono. La foto y la descripcion
 * se muestran como autor en las publicaciones y las historias.
 * No toca el chat, el login ni los ajustes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val usernameSet = AuthModeStore.hasUsername(context)
    val myUsername = AuthModeStore.getUsername(context)

    var avatarUrl by remember { mutableStateOf(PeopleProfileStore.getAvatarUrl(context)) }
    var portadaUrl by remember { mutableStateOf(PeopleProfileStore.getFotoPortada(context)) }
    var descripcion by remember { mutableStateOf(PeopleProfileStore.getDescripcion(context)) }
    var perfilPublico by remember { mutableStateOf(PeopleProfileStore.isPerfilPublico(context)) }

    var editingBio by remember { mutableStateOf(false) }
    var bioDraft by remember { mutableStateOf(descripcion) }
    var uploading by remember { mutableStateOf<String?>(null) }
    var uploadError by remember { mutableStateOf<String?>(null) }

    /** Sube una foto elegida como avatar o portada y guarda su URL. */
    fun uploadPhoto(uri: Uri, carpeta: String, esPortada: Boolean) {
        scope.launch {
            uploading = if (esPortada) "portada" else "avatar"
            uploadError = null
            try {
                val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw java.io.IOException("No se pudo leer el archivo")
                val nombre = queryFileName(context, uri) ?: "foto.jpg"
                val url = PeopleChatService.uploadMedia(bytes, mime, carpeta, myUsername, nombre)
                if (esPortada) {
                    PeopleProfileStore.setFotoPortada(context, url)
                    portadaUrl = url
                } else {
                    PeopleProfileStore.setAvatarUrl(context, url)
                    avatarUrl = url
                }
            } catch (e: Exception) {
                uploadError = "No se pudo subir la foto. Revisa tu internet."
            } finally {
                uploading = null
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadPhoto(uri, "avatares", false)
    }

    val portadaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) uploadPhoto(uri, "portadas", true)
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("Mi perfil") })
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
                .verticalScroll(rememberScrollState())
                .imePadding()
        ) {
            // Foto de portada.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                if (portadaUrl.isNotBlank()) {
                    AsyncImage(
                        model = portadaUrl,
                        contentDescription = "Foto de portada",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                ) {
                    IconButton(
                        onClick = { portadaPicker.launch("image/*") },
                        enabled = uploading == null
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Cambiar foto de portada"
                        )
                    }
                }
                if (uploading == "portada") {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // Foto de perfil, montada sobre la portada.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier.offset(y = (-36).dp)
                ) {
                    AuthorAvatar(
                        avatarUrl = avatarUrl,
                        nombre = myUsername,
                        size = 96.dp
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    ) {
                        IconButton(
                            onClick = { avatarPicker.launch("image/*") },
                            enabled = uploading == null,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = "Cambiar foto de perfil",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (uploading == "avatar") {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(32.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .offset(y = (-24).dp)
            ) {
                Text(
                    text = myUsername +
                        if (myUsername == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnlineIndicator()
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (perfilPublico) "Perfil público" else "Perfil privado",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Descripción",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        bioDraft = descripcion
                        editingBio = !editingBio
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Editar descripción"
                        )
                    }
                }
                if (editingBio) {
                    OutlinedTextField(
                        value = bioDraft,
                        onValueChange = { if (it.length <= PeopleProfileStore.MAX_DESCRIPCION) bioDraft = it },
                        placeholder = { Text("Cuéntanos algo de ti…") },
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "${bioDraft.length}/${PeopleProfileStore.MAX_DESCRIPCION}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        Button(
                            onClick = {
                                PeopleProfileStore.setDescripcion(context, bioDraft)
                                descripcion = PeopleProfileStore.getDescripcion(context)
                                editingBio = false
                            }
                        ) {
                            Text("Guardar")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { editingBio = false }
                        ) {
                            Text("Cancelar")
                        }
                    }
                } else {
                    Text(
                        text = descripcion.ifBlank { "Sin descripción todavía." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (descripcion.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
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

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Perfil público",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (perfilPublico) {
                                "Tu foto se comparte en tus publicaciones, historias y comentarios."
                            } else {
                                "Tu foto no se comparte en lo nuevo que publiques: los demás verán tu inicial."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = perfilPublico,
                        onCheckedChange = {
                            PeopleProfileStore.setPerfilPublico(context, it)
                            perfilPublico = it
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Tu foto de perfil y tu descripción se muestran junto a tu nombre en tus publicaciones y tus historias.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

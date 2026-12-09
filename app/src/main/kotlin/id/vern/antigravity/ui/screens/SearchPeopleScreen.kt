@file:OptIn(ExperimentalLayoutApi::class)

package id.vern.antigravity.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.peoplechat.CommunityPerson
import id.vern.antigravity.peoplechat.CommunityPost
import id.vern.antigravity.peoplechat.CommunityService
import id.vern.antigravity.peoplechat.PresenceService
import id.vern.antigravity.peoplechat.formatCommunityDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Buscar gente por nombre de usuario: busca entre los participantes
 * del chat y los autores de publicaciones de MichiHub. Al tocar
 * a una persona se ven sus publicaciones recientes.
 * No toca el chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchPeopleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CommunityPerson>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<CommunityPerson?>(null) }
    var userPosts by remember { mutableStateOf<List<CommunityPost>>(emptyList()) }
    var loadingPosts by remember { mutableStateOf(false) }

    // Busqueda con debounce: se ejecuta 400 ms despues de dejar de teclear.
    LaunchedEffect(query) {
        val text = query.trim()
        if (text.isEmpty()) {
            results = emptyList()
            searching = false
            selected = null
            return@LaunchedEffect
        }
        delay(400)
        searching = true
        try {
            results = CommunityService.searchPeople(text)
        } catch (e: Exception) {
            results = emptyList()
        } finally {
            searching = false
        }
    }

    fun selectPerson(person: CommunityPerson) {
        selected = person
        loadingPosts = true
        scope.launch {
            try {
                val all = CommunityService.fetchPosts(limit = 50)
                userPosts = all.filter { it.autorNombre == person.nombre }
            } catch (e: Exception) {
                userPosts = emptyList()
            } finally {
                loadingPosts = false
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                title = { Text("Buscar gente") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Nombre de usuario…") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Buscar"
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            results = emptyList()
                            selected = null
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Limpiar búsqueda"
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )

            if (query.trim().isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Escribe un nombre de usuario para buscar entre la gente del chat y del muro.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
                return@Scaffold
            }

            if (searching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No se encontró a nadie con ese nombre.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    items(results, key = { it.nombre.lowercase() }) { person ->
                        PersonRow(
                            person = person,
                            selected = selected?.nombre == person.nombre,
                            onClick = { selectPerson(person) }
                        )
                    }

                    val person = selected
                    if (person != null) {
                        item(key = "posts-${person.nombre.lowercase()}") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Text(
                                    text = "Publicaciones de ${person.nombre}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                                if (loadingPosts) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                } else if (userPosts.isEmpty()) {
                                    Text(
                                        text = "${person.nombre} aún no ha publicado nada.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                } else {
                                    for (post in userPosts) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    text = formatCommunityDate(post.creadoEn),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (post.descripcion.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = post.descripcion,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                }
                                                if (post.tipo == "foto" && post.url.isNotBlank()) {
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    AsyncImage(
                                                        model = post.url,
                                                        contentDescription = "Foto de la publicación",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(180.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Una fila de resultado: avatar y nombre de usuario. */
@Composable
private fun PersonRow(
    person: CommunityPerson,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AuthorAvatar(
                avatarUrl = person.avatarUrl,
                nombre = person.nombre
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = person.nombre +
                        if (person.nombre == AuthModeStore.DEFAULT_USERNAME) " ✅" else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (PresenceService.isOnline(person.ultimaActividad)) {
                    Spacer(modifier = Modifier.height(2.dp))
                    OnlineIndicator()
                }
            }
        }
    }
}

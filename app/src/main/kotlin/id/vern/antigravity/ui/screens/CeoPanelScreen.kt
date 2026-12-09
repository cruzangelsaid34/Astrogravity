@file:OptIn(ExperimentalLayoutApi::class)

package id.vern.antigravity.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.vern.antigravity.peoplechat.CeoBan
import id.vern.antigravity.peoplechat.CeoSectionBlock
import id.vern.antigravity.peoplechat.CeoService
import id.vern.antigravity.peoplechat.CeoState
import id.vern.antigravity.peoplechat.CeoWarning
import id.vern.antigravity.ui.theme.AntigravityBlue
import kotlinx.coroutines.launch

private data class SectionInfo(
    val id: String,
    val nombre: String,
    val icon: ImageVector
)

private val SECTIONS = listOf(
    SectionInfo("chat", "Chat", Icons.AutoMirrored.Filled.Chat),
    SectionInfo("publicar", "Publicar", Icons.Filled.Public),
    SectionInfo("historias", "Historias", Icons.Filled.AutoStories),
    SectionInfo("perfil", "Perfil", Icons.Filled.Person),
    SectionInfo("musica", "Música", Icons.Filled.MusicNote),
    SectionInfo("juegos", "Juegos", Icons.Filled.SportsEsports),
    SectionInfo("sismos", "Sismos", Icons.Filled.Vibration),
    SectionInfo("reflexion", "Reflexión", Icons.Filled.Lightbulb),
    SectionInfo("imagenes", "Imágenes", Icons.Filled.Image)
)

/**
 * Panel de CEO (solo AngelSaid, con ✅).
 *
 * - Moderacion: banear permanente, banear por tiempo o advertir a un
 *   usuario, y quitar baneos o advertencias.
 * - Bloqueo de secciones: cerrar Chat, Publicar, Historias, Perfil o
 *   Musica con temporizador (se abre sola al acabarse el tiempo) o
 *   abrirla a mano con "Abrir ahora".
 * - Chat general: cerrar o abrir todo el chat.
 */
@Composable
fun CeoPanelScreen(
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(CeoState.EMPTY) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    var usuario by remember { mutableStateOf("") }
    var motivo by remember { mutableStateOf("") }
    var duracionBan by remember { mutableStateOf<Long?>(CeoService.DURACION_24_HORAS) }
    var duracionSeccion by remember { mutableStateOf<Long?>(CeoService.BLOQUEO_1_HORA) }

    val scrollState = rememberScrollState()

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                state = CeoService.fetchState()
            } catch (_: Exception) {
                error = "No se pudo cargar el panel. Revisa tu internet."
            }
            loading = false
        }
    }

    fun save(newState: CeoState) {
        scope.launch {
            saving = true
            error = null
            try {
                CeoService.saveState(newState)
                state = newState
            } catch (_: Exception) {
                error = "No se pudo guardar. Intenta de nuevo."
            }
            saving = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    val activeBans = state.bans.filter { !CeoService.isExpired(it.hasta) }
    val activeWarnings = state.warnings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .imePadding()
    ) {
        SubSheetHeader(
            title = "Panel de CEO",
            subtitle = "Solo para AngelSaid ✅",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
        ) {
            if (loading) {
                Text(
                    text = "Cargando…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }

            if (error != null) {
                Text(
                    text = error ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }

            // ---- Moderacion ----
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Moderación",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Banea o advierte a un usuario por su nombre. El baneo le impide escribir en el chat, publicar y subir historias en todos los teléfonos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = usuario,
                        onValueChange = { if (it.length <= 30) usuario = it },
                        label = { Text("Nombre de usuario") },
                        placeholder = { Text("Ejemplo: Juan123") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = motivo,
                        onValueChange = { motivo = it },
                        label = { Text("Motivo (opcional)") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Tiempo del baneo",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DurationChip("Permanente", duracionBan == null) { duracionBan = null }
                        DurationChip("1 h", duracionBan == CeoService.DURACION_1_HORA) { duracionBan = CeoService.DURACION_1_HORA }
                        DurationChip("24 h", duracionBan == CeoService.DURACION_24_HORAS) { duracionBan = CeoService.DURACION_24_HORAS }
                        DurationChip("7 días", duracionBan == CeoService.DURACION_7_DIAS) { duracionBan = CeoService.DURACION_7_DIAS }
                        DurationChip("30 días", duracionBan == CeoService.DURACION_30_DIAS) { duracionBan = CeoService.DURACION_30_DIAS }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val nombre = usuario.trim()
                                if (nombre.isBlank()) return@Button
                                val nuevo = CeoBan(
                                    usuario = nombre,
                                    hasta = CeoService.hastaFromDuration(duracionBan),
                                    motivo = motivo.trim().ifBlank { "Sin motivo" }
                                )
                                val bans = state.bans.filterNot {
                                    it.usuario.equals(nombre, ignoreCase = true)
                                } + nuevo
                                save(state.copy(bans = bans))
                                usuario = ""
                                motivo = ""
                            },
                            enabled = usuario.trim().isNotBlank() && !saving,
                            colors = ButtonDefaults.buttonColors(containerColor = AntigravityBlue),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Banear")
                        }
                        OutlinedButton(
                            onClick = {
                                val nombre = usuario.trim()
                                if (nombre.isBlank()) return@OutlinedButton
                                val nueva = CeoWarning(
                                    usuario = nombre,
                                    motivo = motivo.trim().ifBlank { "Sin motivo" },
                                    fecha = java.time.Instant.now().toString()
                                )
                                save(state.copy(warnings = state.warnings + nueva))
                                usuario = ""
                                motivo = ""
                            },
                            enabled = usuario.trim().isNotBlank() && !saving,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Advertir")
                        }
                    }

                    if (activeBans.isEmpty() && activeWarnings.isEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Nadie baneado y sin advertencias.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activeBans.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Baneados",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        for (ban in activeBans) {
                            BanRow(
                                ban = ban,
                                enabled = !saving,
                                onRemove = {
                                    save(state.copy(bans = state.bans.filterNot { it.usuario == ban.usuario }))
                                }
                            )
                        }
                    }
                    if (activeWarnings.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Advertencias",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        for (warning in activeWarnings) {
                            WarningRow(
                                warning = warning,
                                enabled = !saving,
                                onRemove = {
                                    save(state.copy(warnings = state.warnings.filterNot { it === warning }))
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ---- Bloqueo de secciones ----
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Bloquear secciones",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Cierra una sección para todos. Con temporizador se abre sola cuando se acaba el tiempo; también la puedes abrir a mano. Tú, como CEO, siempre puedes entrar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Tiempo del bloqueo",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DurationChip("15 min", duracionSeccion == CeoService.BLOQUEO_15_MIN) { duracionSeccion = CeoService.BLOQUEO_15_MIN }
                        DurationChip("1 h", duracionSeccion == CeoService.BLOQUEO_1_HORA) { duracionSeccion = CeoService.BLOQUEO_1_HORA }
                        DurationChip("6 h", duracionSeccion == CeoService.BLOQUEO_6_HORAS) { duracionSeccion = CeoService.BLOQUEO_6_HORAS }
                        DurationChip("24 h", duracionSeccion == CeoService.BLOQUEO_24_HORAS) { duracionSeccion = CeoService.BLOQUEO_24_HORAS }
                        DurationChip("Permanente", duracionSeccion == null) { duracionSeccion = null }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    for (section in SECTIONS) {
                        val block = CeoService.activeSectionBlock(state, section.id)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = section.nombre,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (block == null) {
                                        "Abierta"
                                    } else if (block.hasta == null) {
                                        "Cerrada (permanente)"
                                    } else {
                                        "Cerrada · quedan ${CeoService.formatRemaining(block.hasta)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (block == null) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            if (block == null) {
                                OutlinedButton(
                                    onClick = {
                                        val nuevo = CeoSectionBlock(
                                            seccion = section.id,
                                            hasta = CeoService.hastaFromDuration(duracionSeccion)
                                        )
                                        val secciones = state.secciones.filterNot {
                                            it.seccion == section.id
                                        } + nuevo
                                        save(state.copy(secciones = secciones))
                                    },
                                    enabled = !saving,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Bloquear")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        save(
                                            state.copy(
                                                secciones = state.secciones.filterNot {
                                                    it.seccion == section.id
                                                }
                                            )
                                        )
                                    },
                                    enabled = !saving,
                                    colors = ButtonDefaults.buttonColors(containerColor = AntigravityBlue),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Abrir ahora")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ---- Chat general ----
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cerrar todo el chat",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Cuando el chat está cerrado, nadie puede escribir excepto tú.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.chatCerrado,
                            onCheckedChange = { value ->
                                save(state.copy(chatCerrado = value))
                            },
                            enabled = !saving
                        )
                    }
                }
            }

            if (saving) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Guardando…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun DurationChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    if (selected) {
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = AntigravityBlue),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text(label)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.height(36.dp)
        ) {
            Text(label)
        }
    }
}

@Composable
private fun BanRow(
    ban: CeoBan,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ban.usuario,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (ban.hasta == null) {
                    "Permanente · ${ban.motivo}"
                } else {
                    "Hasta ${CeoService.formatUntil(ban.hasta)} · ${ban.motivo}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onRemove, enabled = enabled) {
            Text("Quitar")
        }
    }
}

@Composable
private fun WarningRow(
    warning: CeoWarning,
    enabled: Boolean,
    onRemove: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = warning.usuario,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = warning.motivo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onRemove, enabled = enabled) {
            Text("Quitar")
        }
    }
}

/** Pantalla que se muestra en lugar de una seccion bloqueada por el CEO. */
@Composable
fun SectionClosedScreen(
    block: CeoSectionBlock,
    sectionName: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Sección cerrada",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (block.hasta == null) {
                "El CEO cerró la sección $sectionName."
            } else {
                "El CEO cerró la sección $sectionName. Se abre sola en ${CeoService.formatRemaining(block.hasta)}."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** Pantalla que se muestra cuando el usuario esta baneado por el CEO. */
@Composable
fun CeoBannedScreen(
    ban: CeoBan,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Fuiste baneado",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (ban.hasta == null) {
                "El CEO te baneó de MichiHub (permanente)."
            } else {
                "El CEO te baneó de MichiHub hasta ${CeoService.formatUntil(ban.hasta)}."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (ban.motivo.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Motivo: ${ban.motivo}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Pantalla que se muestra cuando el CEO cerro todo el chat. */
@Composable
fun CeoChatClosedScreen(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Chat cerrado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "El CEO cerró el chat por ahora. Vuelve más tarde.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

package id.vern.antigravity.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.vern.antigravity.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sismos en tiempo real, como la seccion de Sismos de MichiHub web.
 *
 * Usa el feed publico del USGS (sismos de magnitud 4.5 o mas en las
 * ultimas 24 horas). No necesita clave ni cuenta. Tocar un sismo abre
 * su ubicacion en Google Maps.
 */
data class Sismo(
    val magnitud: Double,
    val lugar: String,
    val hora: Long,
    val profundidadKm: Double,
    val latitud: Double,
    val longitud: Double
)

private const val USGS_URL =
    "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson"

private fun colorMagnitud(mag: Double) =
    when {
        mag >= 6.0 -> 0xFFC62828
        mag >= 5.0 -> 0xFFEF6C00
        else -> 0xFFF9A825
    }

private fun haceCuanto(horaMs: Long): String {
    val minutos = ((System.currentTimeMillis() - horaMs) / 60_000).coerceAtLeast(0)
    return when {
        minutos < 1 -> "ahora mismo"
        minutos < 60 -> "hace $minutos min"
        minutos < 60 * 24 -> "hace ${minutos / 60} h"
        else -> "hace ${minutos / (60 * 24)} d"
    }
}

private suspend fun cargarSismos(): List<Sismo> = withContext(Dispatchers.IO) {
    val connection = URL(USGS_URL).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 15_000
    connection.setRequestProperty("User-Agent", "MichiHub-Android")
    try {
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val root = JSONObject(body)
        val features = root.optJSONArray("features") ?: return@withContext emptyList()
        val lista = mutableListOf<Sismo>()
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val props = feature.optJSONObject("properties") ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 3) continue
            lista.add(
                Sismo(
                    magnitud = props.optDouble("mag", 0.0),
                    lugar = props.optString("place", "Lugar desconocido"),
                    hora = props.optLong("time", 0L),
                    profundidadKm = coords.optDouble(2, 0.0),
                    longitud = coords.optDouble(0, 0.0),
                    latitud = coords.optDouble(1, 0.0)
                )
            )
        }
        lista.sortedByDescending { it.hora }
    } finally {
        connection.disconnect()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SismosScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var sismos by remember { mutableStateOf<List<Sismo>?>(null) }
    var cargando by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var actualizados by remember { mutableStateOf(0L) }

    fun cargar() {
        cargando = true
        error = null
        CoroutineScope(Dispatchers.Main).launch {
            try {
                sismos = cargarSismos()
                actualizados = System.currentTimeMillis()
            } catch (e: Exception) {
                error = "No se pudieron cargar los sismos. Revisa tu internet."
            } finally {
                cargando = false
            }
        }
    }

    LaunchedEffect(Unit) { cargar() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.nav_item_sismos), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { cargar() }) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Actualizar")
                    }
                }
            )
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "Sismos de magnitud 4.5 o más en las últimas 24 horas (USGS). Toca uno para verlo en el mapa.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actualizados > 0L) {
                Text(
                    text = "Actualizado: " + SimpleDateFormat("HH:mm", Locale("es", "MX")).format(Date(actualizados)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            when {
                cargando -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                error != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(text = error!!, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { cargar() }) { Text("Reintentar") }
                    }
                }
                sismos.isNullOrEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No hubo sismos de magnitud 4.5 o más en las últimas 24 horas.")
                    }
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sismos!!) { sismo ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val uri = Uri.parse(
                                            "https://www.google.com/maps?q=${sismo.latitud},${sismo.longitud}"
                                        )
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(
                                                androidx.compose.ui.graphics.Color(colorMagnitud(sismo.magnitud))
                                            )
                                    ) {
                                        Text(
                                            text = String.format(Locale.US, "%.1f", sismo.magnitud),
                                            color = androidx.compose.ui.graphics.Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sismo.lugar,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${haceCuanto(sismo.hora)} · Profundidad: ${sismo.profundidadKm.toInt()} km",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

@file:OptIn(ExperimentalLayoutApi::class)

package id.vern.antigravity.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import id.vern.antigravity.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Buscador de Imagenes, como el de la pagina web de MichiHub.
 *
 * Busca fotos libres en Wikimedia Commons y, con el boton de gatos,
 * fotos de gatos de TheCatAPI. No necesita clave ni cuenta. Tocar una
 * imagen la muestra grande y permite compartir su enlace.
 */
data class ImagenResultado(
    val titulo: String,
    val miniaturaUrl: String,
    val paginaUrl: String
)

private fun buscarWikimedia(consulta: String): List<ImagenResultado> {
    val q = URLEncoder.encode(consulta, "UTF-8")
    val url = "https://commons.wikimedia.org/w/api.php?action=query" +
        "&generator=search&gsrnamespace=6&gsrlimit=12&gsrsearch=$q" +
        "&prop=imageinfo&iiprop=url&iiurlwidth=400&format=json"
    val body = leerUrl(url)
    val root = JSONObject(body)
    val query = root.optJSONObject("query") ?: return emptyList()
    val pages = query.optJSONObject("pages") ?: return emptyList()
    val lista = mutableListOf<ImagenResultado>()
    val keys = pages.keys()
    while (keys.hasNext()) {
        val page = pages.optJSONObject(keys.next()) ?: continue
        val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
        val thumb = info.optString("thumburl", "")
        val full = info.optString("url", "")
        if (thumb.isEmpty()) continue
        lista.add(
            ImagenResultado(
                titulo = page.optString("title", "").removePrefix("File:"),
                miniaturaUrl = thumb,
                paginaUrl = full
            )
        )
    }
    return lista
}

private fun buscarGatos(): List<ImagenResultado> {
    val body = leerUrl("https://api.thecatapi.com/v1/images/search?limit=12")
    val arr = org.json.JSONArray(body)
    val lista = mutableListOf<ImagenResultado>()
    for (i in 0 until arr.length()) {
        val url = arr.optJSONObject(i)?.optString("url", "") ?: continue
        if (url.isEmpty()) continue
        lista.add(ImagenResultado(titulo = "Gato ${i + 1}", miniaturaUrl = url, paginaUrl = url))
    }
    return lista
}

private fun leerUrl(urlStr: String): String {
    val connection = URL(urlStr).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 15_000
    connection.setRequestProperty("User-Agent", "MichiHub-Android")
    try {
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagenesScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var consulta by remember { mutableStateOf("") }
    var resultados by remember { mutableStateOf<List<ImagenResultado>?>(null) }
    var cargando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var seleccionada by remember { mutableStateOf<ImagenResultado?>(null) }

    fun buscar(buscarFn: () -> List<ImagenResultado>) {
        cargando = true
        error = null
        resultados = null
        CoroutineScope(Dispatchers.Main).launch {
            try {
                resultados = withContext(Dispatchers.IO) { buscarFn() }
                if (resultados.isNullOrEmpty()) error = "No encontré imágenes. Prueba con otra palabra."
            } catch (e: Exception) {
                error = "No se pudieron buscar imágenes. Revisa tu internet."
            } finally {
                cargando = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.nav_item_imagenes), fontWeight = FontWeight.Bold) })
        },
        modifier = modifier
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .imePadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = consulta,
                    onValueChange = { consulta = it },
                    label = { Text("Buscar imágenes…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val q = consulta.trim()
                        if (q.isNotEmpty()) buscar { buscarWikimedia(q) }
                    },
                    enabled = consulta.trim().isNotEmpty()
                ) { Text("Buscar") }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                Button(onClick = { buscar { buscarGatos() } }) { Text("🐱 Gatos") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = {
                    val q = consulta.trim()
                    if (q.isNotEmpty()) buscar { buscarWikimedia(q) }
                }) { Text("Wikimedia") }
            }
            Spacer(modifier = Modifier.height(12.dp))
            when {
                cargando -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                error != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = error!!)
                    }
                }
                resultados == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Busca una palabra o toca «Gatos» para ver fotos.")
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(resultados!!) { imagen ->
                            AsyncImage(
                                model = imagen.miniaturaUrl,
                                contentDescription = imagen.titulo,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { seleccionada = imagen }
                            )
                        }
                    }
                }
            }
        }
    }

    seleccionada?.let { imagen ->
        AlertDialog(
            onDismissRequest = { seleccionada = null },
            title = { Text(imagen.titulo) },
            text = {
                AsyncImage(
                    model = imagen.paginaUrl,
                    contentDescription = imagen.titulo,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, imagen.paginaUrl)
                    }
                    context.startActivity(Intent.createChooser(intent, "Compartir imagen"))
                }) { Text("Compartir enlace") }
            },
            dismissButton = {
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(imagen.paginaUrl)))
                }) { Text("Abrir") }
            }
        )
    }
}

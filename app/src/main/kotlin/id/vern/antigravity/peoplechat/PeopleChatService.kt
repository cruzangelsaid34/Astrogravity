package id.vern.antigravity.peoplechat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Mensaje del chat entre personas.
 */
data class PeopleMessage(
    val id: Long,
    val usuario: String,
    val texto: String,
    val createdAt: String
)

/**
 * Chat entre personas por internet con Supabase (proyecto de MichiHub).
 *
 * No se pudo crear una tabla propia "astrogravity_mensajes": la llave anon
 * (publicable) no puede crear tablas y no hay credenciales de administracion
 * disponibles. Por eso se usa la tabla existente "mensajes" de MichiHub y
 * los mensajes de Astrogravity se separan con correo = "astrogravity@app".
 * Ojo: esos mensajes tambien se ven en el chat de MichiHub, porque MichiHub
 * muestra todos los mensajes de la tabla; los mensajes de MichiHub NO se ven
 * en Astrogravity porque aqui se filtra por ese correo.
 *
 * Solo se usa la anon key publica de Supabase (la misma que lleva incrustada
 * el sitio publico de MichiHub). Nunca la service role key.
 */
object PeopleChatService {

    private const val SUPABASE_URL = "https://xeongtzcemodcpfdzqws.supabase.co"
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhlb25ndHpjZW1vZGNwZmR6cXdzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODk3ODQ4NzksImV4cCI6MjEwNTM2MDg3OX0.CiB3HW5KzRYPvpYS1SwfncSny_sXOvY48nustEsmnLQ"

    /** Marca los mensajes de Astrogravity dentro de la tabla compartida. */
    const val MARKER_CORREO = "astrogravity@app"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000

    private fun newConnection(url: String, method: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        connection.setRequestProperty("apikey", SUPABASE_ANON_KEY)
        connection.setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
        connection.setRequestProperty("Content-Type", "application/json")
        return connection
    }

    private fun readBody(connection: HttpURLConnection): String {
        val stream = if (connection.responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        } ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseMessage(obj: JSONObject): PeopleMessage {
        return PeopleMessage(
            id = obj.optLong("id"),
            usuario = obj.optString("usuario"),
            texto = obj.optString("texto"),
            createdAt = obj.optString("created_at")
        )
    }

    /** Lee los ultimos mensajes del chat de Astrogravity, del mas viejo al mas nuevo. */
    suspend fun fetchMessages(limit: Int = 100): List<PeopleMessage> = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/mensajes" +
            "?select=id,created_at,usuario,texto" +
            "&correo=eq.$encodedMarker" +
            "&order=created_at.asc" +
            "&limit=$limit"
        val connection = newConnection(url, "GET")
        try {
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase GET fallo con codigo $code")
            val out = mutableListOf<PeopleMessage>()
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                out.add(parseMessage(arr.getJSONObject(i)))
            }
            out
        } finally {
            connection.disconnect()
        }
    }

    /** Envia un mensaje como [usuario] y devuelve el mensaje guardado. */
    suspend fun sendMessage(usuario: String, texto: String): PeopleMessage = withContext(Dispatchers.IO) {
        val url = "$SUPABASE_URL/rest/v1/mensajes"
        val connection = newConnection(url, "POST")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Prefer", "return=representation")
            val payload = JSONObject().apply {
                put("usuario", usuario)
                put("texto", texto)
                put("correo", MARKER_CORREO)
            }
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase POST fallo con codigo $code")
            val arr = JSONArray(body)
            if (arr.length() == 0) throw java.io.IOException("Supabase no devolvio el mensaje")
            parseMessage(arr.getJSONObject(0))
        } finally {
            connection.disconnect()
        }
    }
}

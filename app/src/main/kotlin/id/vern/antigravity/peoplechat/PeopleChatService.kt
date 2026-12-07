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
import java.time.Instant

/**
 * Mensaje del chat entre personas.
 */
data class PeopleMessage(
    val id: Long,
    val usuario: String,
    val texto: String,
    val createdAt: String,
    val avatarUrl: String = "",
    val mediaUrl: String = "",
    val mediaTipo: String = "",
    val verUnaVez: Boolean = false,
    val visto: Boolean = false,
    val editado: Boolean = false,
    val reacciones: Map<String, List<String>> = emptyMap(),
    val respuestaAId: Long? = null,
    val respuestaAUsuario: String = "",
    val respuestaATexto: String = ""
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
 *
 * Tipos de media_tipo que usa la UI:
 * - "foto": media_url es la URL publica de la imagen en el bucket "comunidad".
 * - "video": media_url es la URL publica del video.
 * - "audio": media_url es la URL publica del audio (nota de voz).
 * - "sticker": texto es el emoji del sticker (sin media_url).
 * - "gif": media_url es el enlace del GIF (no se sube al bucket).
 * - "ubicacion": texto es https://maps.google.com/?q=<lat>,<lng>.
 * - "exp:<segundos>": solo texto que se borra solo; p. ej. "exp:3600" (1 h),
 *   "exp:86400" (24 h), "exp:604800" (7 dias). Ver [sweepExpired].
 *   Si el mensaje lleva medio y debe verse una sola vez, se usa
 *   ver_una_vez=true en vez de "exp:<segundos>".
 */
object PeopleChatService {

    private const val SUPABASE_URL = "https://xeongtzcemodcpfdzqws.supabase.co"
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhlb25ndHpjZW1vZGNwZmR6cXdzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODk3ODQ4NzksImV4cCI6MjEwNTM2MDg3OX0.CiB3HW5KzRYPvpYS1SwfncSny_sXOvY48nustEsmnLQ"

    /** Marca los mensajes de Astrogravity dentro de la tabla compartida. */
    const val MARKER_CORREO = "astrogravity@app"

    /** Bucket publico de Storage donde se suben fotos, videos, audios y avatares. */
    const val STORAGE_BUCKET = "comunidad"

    /** Base de las URLs publicas del bucket "comunidad". */
    const val STORAGE_PUBLIC_BASE = "$SUPABASE_URL/storage/v1/object/public/$STORAGE_BUCKET"

    /** Duraciones para los mensajes que se borran solos. */
    const val EXP_1_HORA_SEGUNDOS = 3600L
    const val EXP_24_HORAS_SEGUNDOS = 86400L
    const val EXP_7_DIAS_SEGUNDOS = 604800L

    /** Prefijo de media_tipo para los mensajes de texto que se borran solos. */
    const val EXP_PREFIX = "exp:"

    /** Emojis de opcion de encuesta, en orden (maximo 4 opciones). */
    val POLL_OPTION_EMOJIS = listOf("1️⃣", "2️⃣", "3️⃣", "4️⃣")

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000

    private const val SELECT_ALL =
        "id,created_at,usuario,texto,correo,avatar_url,media_url,media_tipo," +
            "ver_una_vez,visto,editado,reacciones,respuesta_a_id,respuesta_a_usuario,respuesta_a_texto"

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

    private fun parseReactions(obj: JSONObject?): Map<String, List<String>> {
        if (obj == null) return emptyMap()
        val out = mutableMapOf<String, List<String>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = obj.optJSONArray(key) ?: continue
            val users = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                users.add(arr.optString(i))
            }
            out[key] = users
        }
        return out
    }

    private fun reactionsToJson(reacciones: Map<String, List<String>>): JSONObject {
        val obj = JSONObject()
        for ((emoji, users) in reacciones) {
            obj.put(emoji, JSONArray(users))
        }
        return obj
    }

    private fun parseMessage(obj: JSONObject): PeopleMessage {
        return PeopleMessage(
            id = obj.optLong("id"),
            usuario = obj.optString("usuario"),
            texto = obj.optString("texto"),
            createdAt = obj.optString("created_at"),
            avatarUrl = obj.optString("avatar_url"),
            mediaUrl = obj.optString("media_url"),
            mediaTipo = obj.optString("media_tipo"),
            verUnaVez = obj.optBoolean("ver_una_vez", false),
            visto = obj.optBoolean("visto", false),
            editado = obj.optBoolean("editado", false),
            reacciones = parseReactions(obj.optJSONObject("reacciones")),
            respuestaAId = if (obj.isNull("respuesta_a_id")) null else obj.optLong("respuesta_a_id"),
            respuestaAUsuario = obj.optString("respuesta_a_usuario"),
            respuestaATexto = obj.optString("respuesta_a_texto")
        )
    }

    /** Lee los ultimos mensajes del chat de Astrogravity, del mas viejo al mas nuevo. */
    suspend fun fetchMessages(limit: Int = 100): List<PeopleMessage> = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/mensajes" +
            "?select=$SELECT_ALL" +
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

    /**
     * Envia un mensaje como [usuario] y devuelve el mensaje guardado.
     *
     * Parametros opcionales:
     * - [mediaUrl] y [mediaTipo]: "foto", "video", "audio", "gif" o "ubicacion".
     * - [respuestaAId], [respuestaAUsuario], [respuestaATexto]: mensaje al que responde.
     * - [verUnaVez]: true si el mensaje (con medio) debe borrarse al verse una vez.
     * - [avatarUrl]: avatar del remitente en el momento del envio.
     * - [expiraEnSegundos]: si no lleva medio, guarda media_tipo="exp:<segundos>"
     *   para que el mensaje se borre solo (ver [sweepExpired]).
     */
    suspend fun sendMessage(
        usuario: String,
        texto: String,
        mediaUrl: String? = null,
        mediaTipo: String? = null,
        respuestaAId: Long? = null,
        respuestaAUsuario: String? = null,
        respuestaATexto: String? = null,
        verUnaVez: Boolean = false,
        avatarUrl: String? = null,
        expiraEnSegundos: Long? = null
    ): PeopleMessage = withContext(Dispatchers.IO) {
        val url = "$SUPABASE_URL/rest/v1/mensajes"
        val connection = newConnection(url, "POST")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Prefer", "return=representation")
            val tipoFinal = when {
                mediaTipo != null -> mediaTipo
                expiraEnSegundos != null && expiraEnSegundos > 0 -> "$EXP_PREFIX$expiraEnSegundos"
                else -> null
            }
            val payload = JSONObject().apply {
                put("usuario", usuario)
                put("texto", texto)
                put("correo", MARKER_CORREO)
                if (mediaUrl != null) put("media_url", mediaUrl)
                if (tipoFinal != null) put("media_tipo", tipoFinal)
                if (respuestaAId != null) put("respuesta_a_id", respuestaAId)
                if (respuestaAUsuario != null) put("respuesta_a_usuario", respuestaAUsuario)
                if (respuestaATexto != null) put("respuesta_a_texto", respuestaATexto)
                if (verUnaVez) put("ver_una_vez", true)
                if (avatarUrl != null) put("avatar_url", avatarUrl)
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

    /** Lee un solo mensaje de Astrogravity por id (null si no existe). */
    private suspend fun fetchMessageById(id: Long): PeopleMessage? = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/mensajes" +
            "?select=$SELECT_ALL" +
            "&id=eq.$id" +
            "&correo=eq.$encodedMarker" +
            "&limit=1"
        val connection = newConnection(url, "GET")
        try {
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase GET fallo con codigo $code")
            val arr = JSONArray(body)
            if (arr.length() == 0) null else parseMessage(arr.getJSONObject(0))
        } finally {
            connection.disconnect()
        }
    }

    /** Aplica un PATCH a un mensaje de Astrogravity y devuelve el mensaje actualizado. */
    private suspend fun patchMessage(id: Long, changes: JSONObject): PeopleMessage = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/mensajes?id=eq.$id&correo=eq.$encodedMarker"
        val connection = newConnection(url, "PATCH")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Prefer", "return=representation")
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(changes.toString())
            }
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase PATCH fallo con codigo $code")
            val arr = JSONArray(body)
            if (arr.length() == 0) throw java.io.IOException("Supabase no devolvio el mensaje")
            parseMessage(arr.getJSONObject(0))
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Agrega o quita la reaccion [emoji] de [username] en el mensaje [id].
     * Si el usuario ya habia reaccionado con ese emoji, se quita (toggle).
     * Devuelve el mensaje actualizado.
     */
    suspend fun toggleReaction(id: Long, emoji: String, username: String): PeopleMessage {
        val message = fetchMessageById(id)
            ?: throw java.io.IOException("Mensaje $id no encontrado")
        val current = message.reacciones.toMutableMap()
        val users = current[emoji]?.toMutableList() ?: mutableListOf()
        if (users.contains(username)) {
            users.remove(username)
        } else {
            users.add(username)
        }
        if (users.isEmpty()) {
            current.remove(emoji)
        } else {
            current[emoji] = users
        }
        return patchMessage(id, JSONObject().apply {
            put("reacciones", reactionsToJson(current))
        })
    }

    /**
     * Marca como vistos los mensajes con los [ids] dados.
     * Pasar solo ids de mensajes de otros usuarios (nunca los propios).
     * Devuelve cuantos se marcaron.
     */
    suspend fun markSeen(ids: List<Long>): Int {
        var count = 0
        for (id in ids) {
            try {
                patchMessage(id, JSONObject().apply { put("visto", true) })
                count++
            } catch (_: Exception) {
                // Si uno falla, se sigue con los demas.
            }
        }
        return count
    }

    /** Edita el texto de un mensaje y marca editado=true. Devuelve el mensaje actualizado. */
    suspend fun editMessage(id: Long, nuevoTexto: String): PeopleMessage {
        return patchMessage(id, JSONObject().apply {
            put("texto", nuevoTexto)
            put("editado", true)
        })
    }

    /** Borra un mensaje de Astrogravity por id. Devuelve true si se borro. */
    suspend fun deleteMessage(id: Long): Boolean = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/mensajes?id=eq.$id&correo=eq.$encodedMarker"
        val connection = newConnection(url, "DELETE")
        try {
            val code = connection.responseCode
            readBody(connection)
            code in 200..299
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Busca mensajes de Astrogravity cuyo texto contenga [query]
     * (sin distinguir mayusculas y minusculas). Del mas nuevo al mas viejo.
     */
    suspend fun searchMessages(query: String, limit: Int = 50): List<PeopleMessage> = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val encodedQuery = URLEncoder.encode("*$query*", "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/mensajes" +
            "?select=$SELECT_ALL" +
            "&correo=eq.$encodedMarker" +
            "&texto=ilike.$encodedQuery" +
            "&order=created_at.desc" +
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

    /**
     * Sube un archivo al bucket publico "comunidad" y devuelve su URL publica.
     *
     * [carpeta]: "fotos", "videos", "audios" o "perfil".
     * La ruta queda: astrogravity/<carpeta>/<usuario>_<timestamp>_<nombreArchivo>
     */
    suspend fun uploadMedia(
        bytes: ByteArray,
        mimeType: String,
        carpeta: String,
        usuario: String,
        nombreArchivo: String
    ): String = withContext(Dispatchers.IO) {
        val limpio = nombreArchivo.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
        val ruta = "astrogravity/$carpeta/${usuario}_${System.currentTimeMillis()}_$limpio"
        val encodedRuta = ruta.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        val url = "$SUPABASE_URL/storage/v1/object/$STORAGE_BUCKET/$encodedRuta"
        val connection = newConnection(url, "POST")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", mimeType)
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Storage POST fallo con codigo $code: $body")
            "$STORAGE_PUBLIC_BASE/$encodedRuta"
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Borra un mensaje de ver una sola vez despues de que se vio.
     * Es lo mismo que borrar el mensaje; se separa para que la UI lo
     * llame con intencion clara.
     */
    suspend fun deleteViewOnce(id: Long): Boolean = deleteMessage(id)

    /**
     * Borra de Supabase los mensajes vencidos de la lista dada:
     * aquellos con media_tipo="exp:<segundos>" cuya created_at mas esos
     * segundos ya quedo en el pasado. Devuelve cuantos se borraron.
     * La UI debe llamarlo despues de cada fetchMessages.
     */
    suspend fun sweepExpired(messages: List<PeopleMessage>): Int {
        val now = Instant.now()
        var deleted = 0
        for (message in messages) {
            val tipo = message.mediaTipo
            if (!tipo.startsWith(EXP_PREFIX)) continue
            val segundos = tipo.removePrefix(EXP_PREFIX).toLongOrNull() ?: continue
            val created = try {
                Instant.parse(message.createdAt)
            } catch (_: Exception) {
                continue
            }
            if (created.plusSeconds(segundos).isBefore(now)) {
                if (deleteMessage(message.id)) deleted++
            }
        }
        return deleted
    }

    // ---- Encuestas ----

    /**
     * Formato de encuesta en texto:
     * "📊 Encuesta\n<pregunta>\n1️⃣ <opcion>\n2️⃣ <opcion>..." (maximo 4 opciones).
     * Devuelve Triple(pregunta, opciones, esEncuesta).
     */
    fun parsePoll(texto: String): Triple<String, List<String>, Boolean> {
        val lines = texto.lines()
        if (lines.isEmpty() || lines[0].trim() != "📊 Encuesta") {
            return Triple("", emptyList(), false)
        }
        if (lines.size < 3) return Triple("", emptyList(), false)
        val pregunta = lines[1].trim()
        val opciones = mutableListOf<String>()
        for (i in 2 until lines.size) {
            if (opciones.size >= POLL_OPTION_EMOJIS.size) break
            val line = lines[i].trim()
            val emoji = POLL_OPTION_EMOJIS.getOrNull(opciones.size) ?: break
            if (!line.startsWith(emoji)) break
            opciones.add(line.removePrefix(emoji).trim())
        }
        if (pregunta.isBlank() || opciones.size < 2) return Triple("", emptyList(), false)
        return Triple(pregunta, opciones, true)
    }

    /** Construye el texto de una encuesta a partir de la pregunta y sus opciones (2 a 4). */
    fun buildPollText(pregunta: String, opciones: List<String>): String {
        val limpias = opciones.map { it.trim() }.filter { it.isNotBlank() }.take(POLL_OPTION_EMOJIS.size)
        require(limpias.size >= 2) { "Una encuesta necesita al menos 2 opciones" }
        val sb = StringBuilder("📊 Encuesta\n").append(pregunta.trim())
        limpias.forEachIndexed { index, opcion ->
            sb.append("\n").append(POLL_OPTION_EMOJIS[index]).append(" ").append(opcion)
        }
        return sb.toString()
    }

    /**
     * Vota en una encuesta: usa toggleReaction con la clave 1️⃣/2️⃣/3️⃣/4️⃣
     * segun [indiceOpcion] (0 = primera opcion). Devuelve el mensaje actualizado.
     */
    suspend fun votePoll(id: Long, indiceOpcion: Int, username: String): PeopleMessage {
        val emoji = POLL_OPTION_EMOJIS.getOrNull(indiceOpcion)
            ?: throw IllegalArgumentException("indiceOpcion fuera de rango: $indiceOpcion")
        return toggleReaction(id, emoji, username)
    }
}

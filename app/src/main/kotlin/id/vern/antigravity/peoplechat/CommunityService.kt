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
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Publicacion del muro (seccion Publicar).
 *
 * La tabla "publicaciones" de MichiHub NO tiene columna "content": el
 * contenido se guarda en "descripcion". La tabla tampoco tiene columna
 * "correo"; el marcador de Astrogravity es "autor_correo" =
 * "astrogravity@app".
 *
 * Ojo: la tabla "publicaciones" tiene un check constraint sobre "tipo"
 * que solo acepta "foto", "video" y "audio" ("texto" da error 400).
 * Por eso las publicaciones de solo texto se guardan con tipo="foto"
 * y url vacia; la UI las muestra como texto cuando la url esta vacia.
 * Esas publicaciones tambien se ven en el muro de MichiHub (como
 * "foto" sin imagen), porque MichiHub muestra todas las filas de la
 * tabla; las de MichiHub NO se ven en Astrogravity porque aqui se
 * filtra por autor_correo = "astrogravity@app".
 *
 * Solo se usa la anon key publica de Supabase (la misma que lleva
 * incrustada el sitio publico de MichiHub). Nunca la service role key.
 * No se pudo crear una tabla propia: la anon key no permite DDL.
 */
data class CommunityPost(
    val id: String,
    val autorNombre: String,
    val autorAvatar: String = "",
    val tipo: String,
    val url: String = "",
    val descripcion: String = "",
    val creadoEn: String
)

/**
 * Historia (seccion Historias). Vive en la tabla "historias" de
 * MichiHub, marcada con autor_correo = "astrogravity@app" y filtrada
 * por ese valor, para no mezclarlas con las de MichiHub.
 */
data class CommunityStory(
    val id: String,
    val autorNombre: String,
    val autorAvatar: String = "",
    val tipo: String,
    val url: String = "",
    val creadoEn: String
)

/** Una persona de Astrogravity (para buscar gente por nombre de usuario). */
data class CommunityPerson(
    val nombre: String,
    val avatarUrl: String = "",
    /** Ultima actividad conocida (ISO 8601): ultimo mensaje o publicacion. */
    val ultimaActividad: String = ""
)

/** Fecha de una publicacion o historia, en hora local. Hoy: "HH:mm"; antes: "dd/MM HH:mm". */
fun formatCommunityDate(iso: String): String {
    return try {
        val zoned = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault())
        val hoy = OffsetDateTime.now().atZoneSameInstant(ZoneId.systemDefault())
        if (zoned.toLocalDate() == hoy.toLocalDate()) {
            zoned.format(DateTimeFormatter.ofPattern("HH:mm"))
        } else {
            zoned.format(DateTimeFormatter.ofPattern("dd/MM HH:mm"))
        }
    } catch (e: Exception) {
        ""
    }
}

/** Cuanto falta para que expire una historia creada en [creadoEnIso] (24 h de vida). */
fun storyTimeLeftLabel(creadoEnIso: String): String {
    return try {
        val created = Instant.parse(creadoEnIso)
        val remaining = CommunityService.STORY_TTL_SECONDS -
            (Instant.now().epochSecond - created.epochSecond)
        if (remaining <= 0) return "expirada"
        val hours = remaining / 3600
        val minutes = (remaining % 3600) / 60
        if (hours > 0) "quedan ${hours}h ${minutes}m" else "quedan ${minutes}m"
    } catch (e: Exception) {
        ""
    }
}

object CommunityService {

    private const val SUPABASE_URL = "https://xeongtzcemodcpfdzqws.supabase.co"
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhlb25ndHpjZW1vZGNwZmR6cXdzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODk3ODQ4NzksImV4cCI6MjEwNTM2MDg3OX0.CiB3HW5KzRYPvpYS1SwfncSny_sXOvY48nustEsmnLQ"

    /** Marca las publicaciones e historias de Astrogravity en las tablas compartidas. */
    const val MARKER_CORREO = "astrogravity@app"

    /** Duracion maxima de un video de historia, en segundos (3 minutos). */
    const val STORY_MAX_DURATION_SECONDS = 180L

    /** Vida de una historia, en segundos (24 horas). */
    const val STORY_TTL_SECONDS = 86400L

    /**
     * Prefijo de las filas de comentarios en "publicaciones".
     * No existe una tabla "comentarios" y la anon key no puede crear
     * tablas, asi que un comentario es una fila de "publicaciones"
     * con descripcion "[c:<idPublicacion>] <texto>". Esas filas se
     * excluyen del muro (ver [isCommentRow]) y se leen como
     * comentarios de esa publicacion (ver [fetchComments]).
     * Ojo: en MichiHub se ven como publicaciones de texto normales.
     */
    const val COMMENT_PREFIX = "[c:"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000

    private const val POSTS_SELECT =
        "id,autor_nombre,autor_avatar,tipo,url,descripcion,creado_en"

    private const val STORIES_SELECT =
        "id,autor_nombre,autor_avatar,tipo,url,creado_en"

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

    private fun parsePost(obj: JSONObject): CommunityPost {
        return CommunityPost(
            id = obj.optString("id"),
            autorNombre = obj.optString("autor_nombre"),
            autorAvatar = obj.optString("autor_avatar"),
            tipo = obj.optString("tipo"),
            url = obj.optString("url"),
            descripcion = obj.optString("descripcion"),
            creadoEn = obj.optString("creado_en")
        )
    }

    private fun parseStory(obj: JSONObject): CommunityStory {
        return CommunityStory(
            id = obj.optString("id"),
            autorNombre = obj.optString("autor_nombre"),
            autorAvatar = obj.optString("autor_avatar"),
            tipo = obj.optString("tipo"),
            url = obj.optString("url"),
            creadoEn = obj.optString("creado_en")
        )
    }

    // ---- Publicaciones (muro) ----

    /** True si la descripcion es una fila de comentario, no una publicacion. */
    fun isCommentRow(descripcion: String): Boolean = descripcion.startsWith(COMMENT_PREFIX)

    /** Id de la publicacion a la que pertenece un comentario, o null. */
    fun commentPostId(descripcion: String): String? {
        if (!isCommentRow(descripcion)) return null
        val end = descripcion.indexOf(']')
        if (end <= COMMENT_PREFIX.length) return null
        return descripcion.substring(COMMENT_PREFIX.length, end)
    }

    /** Texto de un comentario, sin el prefijo "[c:<id>] ". */
    fun commentText(descripcion: String): String {
        val end = descripcion.indexOf(']')
        if (end < 0) return descripcion
        return descripcion.substring(end + 1).trim()
    }

    /**
     * Lee las publicaciones de Astrogravity, de la mas nueva a la mas
     * vieja. Las filas de comentarios se excluyen del muro.
     */
    suspend fun fetchPosts(limit: Int = 50): List<CommunityPost> = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/publicaciones" +
            "?select=$POSTS_SELECT" +
            "&autor_correo=eq.$encodedMarker" +
            "&order=creado_en.desc" +
            "&limit=$limit"
        val connection = newConnection(url, "GET")
        try {
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase GET fallo con codigo $code")
            val out = mutableListOf<CommunityPost>()
            val arr = JSONArray(body)
            for (i in 0 until arr.length()) {
                val post = parsePost(arr.getJSONObject(i))
                if (!isCommentRow(post.descripcion)) out.add(post)
            }
            out
        } finally {
            connection.disconnect()
        }
    }

    /** Lee los comentarios de una publicacion, del mas viejo al mas nuevo. */
    suspend fun fetchComments(postId: String, limit: Int = 100): List<CommunityPost> =
        withContext(Dispatchers.IO) {
            val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
            val pattern = URLEncoder.encode("$COMMENT_PREFIX$postId]", "UTF-8") + "*"
            val url = "$SUPABASE_URL/rest/v1/publicaciones" +
                "?select=$POSTS_SELECT" +
                "&autor_correo=eq.$encodedMarker" +
                "&descripcion=like.$pattern" +
                "&order=creado_en.asc" +
                "&limit=$limit"
            val connection = newConnection(url, "GET")
            try {
                val code = connection.responseCode
                val body = readBody(connection)
                if (code !in 200..299) throw java.io.IOException("Supabase GET fallo con codigo $code")
                val out = mutableListOf<CommunityPost>()
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    out.add(parsePost(arr.getJSONObject(i)))
                }
                out
            } finally {
                connection.disconnect()
            }
        }

    /** Publica un comentario en una publicacion (ver [COMMENT_PREFIX]). */
    suspend fun createComment(
        postId: String,
        usuario: String,
        texto: String,
        avatarUrl: String? = null
    ): CommunityPost {
        return createPost(
            usuario = usuario,
            texto = "$COMMENT_PREFIX$postId] $texto",
            mediaUrl = null,
            mediaTipo = "foto",
            avatarUrl = avatarUrl
        )
    }

    /** Borra un comentario de Astrogravity por id. Devuelve true si se borro. */
    suspend fun deleteComment(id: String): Boolean = deletePost(id)

    /**
     * Publica en el muro como [usuario].
     *
     * - Solo texto: [mediaUrl] null y [mediaTipo] "foto" (la tabla no
     *   acepta tipo "texto"; ver el comentario de [CommunityPost]).
     * - Con foto: [mediaTipo] "foto" y la URL publica del bucket.
     * - Con video: [mediaTipo] "video" y la URL publica del bucket.
     */
    suspend fun createPost(
        usuario: String,
        texto: String,
        mediaUrl: String? = null,
        mediaTipo: String = "foto",
        avatarUrl: String? = null
    ): CommunityPost = withContext(Dispatchers.IO) {
        val url = "$SUPABASE_URL/rest/v1/publicaciones"
        val connection = newConnection(url, "POST")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Prefer", "return=representation")
            val payload = JSONObject().apply {
                put("autor_nombre", usuario)
                put("autor_correo", MARKER_CORREO)
                if (avatarUrl != null) put("autor_avatar", avatarUrl)
                put("tipo", mediaTipo)
                put("url", mediaUrl ?: "")
                put("descripcion", texto)
            }
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase POST fallo con codigo $code")
            val arr = JSONArray(body)
            if (arr.length() == 0) throw java.io.IOException("Supabase no devolvio la publicacion")
            parsePost(arr.getJSONObject(0))
        } finally {
            connection.disconnect()
        }
    }

    /** Borra una publicacion de Astrogravity por id. Devuelve true si se borro. */
    suspend fun deletePost(id: String): Boolean = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/publicaciones?id=eq.$id&autor_correo=eq.$encodedMarker"
        val connection = newConnection(url, "DELETE")
        try {
            val code = connection.responseCode
            readBody(connection)
            code in 200..299
        } finally {
            connection.disconnect()
        }
    }

    // ---- Historias ----

    /**
     * Lee las historias activas de Astrogravity (ultimas 24 h), de la
     * mas nueva a la mas vieja. Se filtra en el servidor por
     * creado_en y se vuelve a filtrar en el cliente por seguridad.
     */
    suspend fun fetchStories(limit: Int = 100): List<CommunityStory> = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val since = URLEncoder.encode(
            Instant.now().minusSeconds(STORY_TTL_SECONDS).toString(),
            "UTF-8"
        )
        val url = "$SUPABASE_URL/rest/v1/historias" +
            "?select=$STORIES_SELECT" +
            "&autor_correo=eq.$encodedMarker" +
            "&creado_en=gt.$since" +
            "&order=creado_en.desc" +
            "&limit=$limit"
        val connection = newConnection(url, "GET")
        try {
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase GET fallo con codigo $code")
            val out = mutableListOf<CommunityStory>()
            val arr = JSONArray(body)
            val cutoff = Instant.now().minusSeconds(STORY_TTL_SECONDS)
            for (i in 0 until arr.length()) {
                val story = parseStory(arr.getJSONObject(i))
                val created = try {
                    Instant.parse(story.creadoEn)
                } catch (_: Exception) {
                    continue
                }
                if (created.isAfter(cutoff)) out.add(story)
            }
            out
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Publica una historia como [usuario]: foto ([mediaTipo] "foto") o
     * video de maximo 3 minutos ([mediaTipo] "video"). La duracion del
     * video debe validarla la UI antes de llamar aqui (ver
     * [STORY_MAX_DURATION_SECONDS]); la tabla no valida duraciones.
     */
    suspend fun createStory(
        usuario: String,
        mediaUrl: String,
        mediaTipo: String,
        avatarUrl: String? = null
    ): CommunityStory = withContext(Dispatchers.IO) {
        val url = "$SUPABASE_URL/rest/v1/historias"
        val connection = newConnection(url, "POST")
        try {
            connection.doOutput = true
            connection.setRequestProperty("Prefer", "return=representation")
            val payload = JSONObject().apply {
                put("autor_nombre", usuario)
                put("autor_correo", MARKER_CORREO)
                if (avatarUrl != null) put("autor_avatar", avatarUrl)
                put("tipo", mediaTipo)
                put("url", mediaUrl)
            }
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }
            val code = connection.responseCode
            val body = readBody(connection)
            if (code !in 200..299) throw java.io.IOException("Supabase POST fallo con codigo $code")
            val arr = JSONArray(body)
            if (arr.length() == 0) throw java.io.IOException("Supabase no devolvio la historia")
            parseStory(arr.getJSONObject(0))
        } finally {
            connection.disconnect()
        }
    }

    /** Borra una historia de Astrogravity por id. Devuelve true si se borro. */
    suspend fun deleteStory(id: String): Boolean = withContext(Dispatchers.IO) {
        val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
        val url = "$SUPABASE_URL/rest/v1/historias?id=eq.$id&autor_correo=eq.$encodedMarker"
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
     * Borra de Supabase las historias vencidas (mas de 24 h) de la
     * lista dada. Devuelve cuantas se borraron. La UI debe llamarlo
     * despues de cada fetchStories.
     */
    suspend fun sweepExpiredStories(stories: List<CommunityStory>): Int {
        val cutoff = Instant.now().minusSeconds(STORY_TTL_SECONDS)
        var deleted = 0
        for (story in stories) {
            val created = try {
                Instant.parse(story.creadoEn)
            } catch (_: Exception) {
                continue
            }
            if (created.isBefore(cutoff)) {
                if (deleteStory(story.id)) deleted++
            }
        }
        return deleted
    }

    // ---- Buscar gente ----

    /**
     * Busca gente de Astrogravity por nombre de usuario: busca en los
     * participantes del chat (tabla "mensajes") y en los autores de
     * publicaciones, y junta los resultados sin repetir. Devuelve el
     * nombre y la foto de perfil cuando se conoce.
     */
    suspend fun searchPeople(query: String, limit: Int = 50): List<CommunityPerson> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            val encodedMarker = URLEncoder.encode(MARKER_CORREO, "UTF-8")
            val encodedQuery = URLEncoder.encode("*$trimmed*", "UTF-8")
            val found = linkedMapOf<String, CommunityPerson>()

            // Participantes del chat.
            try {
                val url = "$SUPABASE_URL/rest/v1/mensajes" +
                    "?select=usuario,avatar_url,created_at" +
                    "&correo=eq.$encodedMarker" +
                    "&usuario=ilike.$encodedQuery" +
                    "&limit=$limit"
                val connection = newConnection(url, "GET")
                try {
                    if (connection.responseCode in 200..299) {
                        val arr = JSONArray(readBody(connection))
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val nombre = obj.optString("usuario")
                            if (nombre.isBlank()) continue
                            val key = nombre.lowercase()
                            val avatar = obj.optString("avatar_url")
                            val actividad = obj.optString("created_at")
                            val prev = found[key]
                            if (prev == null) {
                                found[key] = CommunityPerson(nombre, avatar, actividad)
                            } else {
                                val mejorAvatar =
                                    if (prev.avatarUrl.isBlank()) avatar else prev.avatarUrl
                                val mejorActividad =
                                    if (prev.ultimaActividad.isBlank()) actividad
                                    else if (actividad.isBlank()) prev.ultimaActividad
                                    else maxOf(prev.ultimaActividad, actividad)
                                found[key] = CommunityPerson(nombre, mejorAvatar, mejorActividad)
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
            }

            // Autores de publicaciones.
            try {
                val url = "$SUPABASE_URL/rest/v1/publicaciones" +
                    "?select=autor_nombre,autor_avatar,creado_en" +
                    "&autor_correo=eq.$encodedMarker" +
                    "&autor_nombre=ilike.$encodedQuery" +
                    "&limit=$limit"
                val connection = newConnection(url, "GET")
                try {
                    if (connection.responseCode in 200..299) {
                        val arr = JSONArray(readBody(connection))
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val nombre = obj.optString("autor_nombre")
                            if (nombre.isBlank()) continue
                            val key = nombre.lowercase()
                            val avatar = obj.optString("autor_avatar")
                            val actividad = obj.optString("creado_en")
                            val prev = found[key]
                            if (prev == null) {
                                found[key] = CommunityPerson(nombre, avatar, actividad)
                            } else {
                                val mejorAvatar =
                                    if (prev.avatarUrl.isBlank()) avatar else prev.avatarUrl
                                val mejorActividad =
                                    if (prev.ultimaActividad.isBlank()) actividad
                                    else if (actividad.isBlank()) prev.ultimaActividad
                                    else maxOf(prev.ultimaActividad, actividad)
                                found[key] = CommunityPerson(nombre, mejorAvatar, mejorActividad)
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (_: Exception) {
            }

            found.values.sortedBy { it.nombre.lowercase() }
        }
}

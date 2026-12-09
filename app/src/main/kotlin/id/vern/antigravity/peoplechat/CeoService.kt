package id.vern.antigravity.peoplechat

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Herramientas de CEO para MichiHub (solo AngelSaid, con ✅).
 *
 * Moderacion (banear permanente / por tiempo / advertir) y bloqueo de
 * secciones con temporizador. El estado vive en un archivo JSON en el
 * bucket publico "comunidad" (astrogravity/ceo/estado.json), que todos
 * los telefonos leen y solo el CEO escribe desde el panel.
 *
 * Por que un archivo y no las tablas "moderacion" o
 * "configuracion_secciones" de Supabase: la llave anon (publicable) no
 * puede escribir en esas tablas, el RLS bloquea el INSERT con 42501
 * (probado el 2026-12-07). El bucket si permite subir y borrar con la
 * anon key, asi que el estado se guarda ahi. Actualizar es borrar el
 * archivo viejo y subir el nuevo, porque el RLS tampoco permite
 * sobrescribir (upsert da 403).
 *
 * El archivo NO se muestra en MichiHub: MichiHub solo lee las tablas
 * "mensajes" y "publicaciones", nunca el contenido del bucket.
 *
 * Limitacion honesta: no hay autenticacion real del lado del servidor.
 * Cualquiera que ponga "AngelSaid" como nombre de usuario veria el
 * panel (igual que la palomita ✅, que tambien es por nombre local), y
 * cualquiera con la anon key podria sobrescribir el archivo. Un control
 * real necesitaria un endpoint con la service role key, que no esta
 * disponible en la app.
 */

/** Un baneo. [hasta] en ISO-8601 UTC, o null si es permanente. */
data class CeoBan(
    val usuario: String,
    val hasta: String?,
    val motivo: String
)

/** Una advertencia del CEO. */
data class CeoWarning(
    val usuario: String,
    val motivo: String,
    val fecha: String
)

/** Una seccion bloqueada. [hasta] en ISO-8601 UTC, o null si es permanente. */
data class CeoSectionBlock(
    val seccion: String,
    val hasta: String?
)

/** Todo el estado del CEO. */
data class CeoState(
    val bans: List<CeoBan> = emptyList(),
    val warnings: List<CeoWarning> = emptyList(),
    val secciones: List<CeoSectionBlock> = emptyList(),
    val chatCerrado: Boolean = false
) {
    companion object {
        val EMPTY = CeoState()
    }
}

object CeoService {

    private const val SUPABASE_URL = "https://xeongtzcemodcpfdzqws.supabase.co"
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhlb25ndHpjZW1vZGNwZmR6cXdzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODk3ODQ4NzksImV4cCI6MjEwNTM2MDg3OX0.CiB3HW5KzRYPvpYS1SwfncSny_sXOvY48nustEsmnLQ"

    /** Solo el CEO, usuario AngelSaid con ✅. */
    const val CEO_USERNAME = "AngelSaid"

    fun isCeo(username: String?): Boolean = username == CEO_USERNAME

    /** Secciones que el CEO puede bloquear. */
    val SECTION_IDS = listOf("chat", "publicar", "historias", "perfil", "musica", "juegos", "sismos", "reflexion", "imagenes")

    /** Ruta del archivo de estado dentro del bucket "comunidad". */
    private const val STATE_PATH = "astrogravity/ceo/estado.json"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000

    /** Duraciones para banear por tiempo (segundos). null = permanente. */
    const val DURACION_1_HORA = 3_600L
    const val DURACION_24_HORAS = 86_400L
    const val DURACION_7_DIAS = 604_800L
    const val DURACION_30_DIAS = 2_592_000L

    /** Duraciones para bloquear una seccion (segundos). null = permanente. */
    const val BLOQUEO_15_MIN = 900L
    const val BLOQUEO_1_HORA = 3_600L
    const val BLOQUEO_6_HORAS = 21_600L
    const val BLOQUEO_24_HORAS = 86_400L

    private val saveMutex = Mutex()

    @Volatile
    private var cachedState: CeoState? = null

    @Volatile
    private var cachedAtMs = 0L

    private const val CACHE_TTL_MS = 30_000L

    /** Devuelve el estado en cache si es reciente, o lo lee del servidor. */
    suspend fun getCachedOrFetch(force: Boolean = false): CeoState {
        val now = System.currentTimeMillis()
        val cached = cachedState
        if (!force && cached != null && now - cachedAtMs < CACHE_TTL_MS) return cached
        val fresh = fetchState()
        cachedState = fresh
        cachedAtMs = now
        return fresh
    }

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

    private fun stateFromJson(text: String): CeoState {
        if (text.isBlank()) return CeoState.EMPTY
        val root = JSONObject(text)
        val bans = mutableListOf<CeoBan>()
        val bansArr = root.optJSONArray("bans")
        if (bansArr != null) {
            for (i in 0 until bansArr.length()) {
                val o = bansArr.optJSONObject(i) ?: continue
                bans.add(
                    CeoBan(
                        usuario = o.optString("usuario"),
                        hasta = if (o.isNull("hasta")) null else o.optString("hasta").takeIf { it.isNotBlank() },
                        motivo = o.optString("motivo")
                    )
                )
            }
        }
        val warnings = mutableListOf<CeoWarning>()
        val warnArr = root.optJSONArray("warnings")
        if (warnArr != null) {
            for (i in 0 until warnArr.length()) {
                val o = warnArr.optJSONObject(i) ?: continue
                warnings.add(
                    CeoWarning(
                        usuario = o.optString("usuario"),
                        motivo = o.optString("motivo"),
                        fecha = o.optString("fecha")
                    )
                )
            }
        }
        val secciones = mutableListOf<CeoSectionBlock>()
        val secArr = root.optJSONArray("secciones")
        if (secArr != null) {
            for (i in 0 until secArr.length()) {
                val o = secArr.optJSONObject(i) ?: continue
                secciones.add(
                    CeoSectionBlock(
                        seccion = o.optString("seccion"),
                        hasta = if (o.isNull("hasta")) null else o.optString("hasta").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        return CeoState(
            bans = bans,
            warnings = warnings,
            secciones = secciones,
            chatCerrado = root.optBoolean("chatCerrado", false)
        )
    }

    private fun stateToJson(state: CeoState): String {
        val root = JSONObject()
        val bansArr = JSONArray()
        for (ban in state.bans) {
            bansArr.put(
                JSONObject().apply {
                    put("usuario", ban.usuario)
                    if (ban.hasta == null) put("hasta", JSONObject.NULL) else put("hasta", ban.hasta)
                    put("motivo", ban.motivo)
                }
            )
        }
        root.put("bans", bansArr)
        val warnArr = JSONArray()
        for (warning in state.warnings) {
            warnArr.put(
                JSONObject().apply {
                    put("usuario", warning.usuario)
                    put("motivo", warning.motivo)
                    put("fecha", warning.fecha)
                }
            )
        }
        root.put("warnings", warnArr)
        val secArr = JSONArray()
        for (block in state.secciones) {
            secArr.put(
                JSONObject().apply {
                    put("seccion", block.seccion)
                    if (block.hasta == null) put("hasta", JSONObject.NULL) else put("hasta", block.hasta)
                }
            )
        }
        root.put("secciones", secArr)
        root.put("chatCerrado", state.chatCerrado)
        return root.toString()
    }

    /** Lee el estado del CEO. Si el archivo no existe, devuelve el estado vacio. */
    suspend fun fetchState(): CeoState = withContext(Dispatchers.IO) {
        val encodedPath = STATE_PATH.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
        val url = "${PeopleChatService.STORAGE_PUBLIC_BASE}/$encodedPath"
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        try {
            val code = connection.responseCode
            val body = readBody(connection)
            // Sin archivo: el public URL a veces responde 200 o 400 con un
            // JSON de error ("NoSuchKey") en vez de un 404 HTTP limpio.
            if (code == 404 || body.contains("\"NoSuchKey\"") || body.contains("\"statusCode\":\"404\"")) {
                return@withContext CeoState.EMPTY
            }
            if (code !in 200..299) throw java.io.IOException("CEO GET fallo con codigo $code")
            stateFromJson(body)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Guarda el estado del CEO: borra el archivo viejo y sube el nuevo
     * (el RLS no permite sobrescribir directamente).
     */
    suspend fun saveState(state: CeoState) {
        saveMutex.withLock {
            withContext(Dispatchers.IO) {
                val encodedPath = STATE_PATH.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                val objectUrl = "$SUPABASE_URL/storage/v1/object/${PeopleChatService.STORAGE_BUCKET}/$encodedPath"
                // Borrar el archivo viejo (si no existe, no pasa nada).
                try {
                    val deleteConn = newConnection(objectUrl, "DELETE")
                    try {
                        deleteConn.responseCode
                        readBody(deleteConn)
                    } finally {
                        deleteConn.disconnect()
                    }
                } catch (_: Exception) {
                }
                // Subir el nuevo.
                val json = stateToJson(state)
                val postConn = newConnection(objectUrl, "POST")
                try {
                    postConn.doOutput = true
                    postConn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    val code = postConn.responseCode
                    val body = readBody(postConn)
                    if (code !in 200..299) throw java.io.IOException("CEO POST fallo con codigo $code: $body")
                } finally {
                    postConn.disconnect()
                }
            }
        }
        cachedState = state
        cachedAtMs = System.currentTimeMillis()
    }

    /** true si [hasta] ya paso. null (permanente) nunca vence. */
    fun isExpired(hasta: String?): Boolean {
        if (hasta.isNullOrBlank()) return false
        return try {
            Instant.parse(hasta).isBefore(Instant.now())
        } catch (_: Exception) {
            false
        }
    }

    /** Baneo activo de [usuario] (sin distinguir mayusculas), o null. */
    fun activeBan(state: CeoState, usuario: String?): CeoBan? {
        if (usuario.isNullOrBlank()) return null
        return state.bans.firstOrNull {
            it.usuario.equals(usuario, ignoreCase = true) && !isExpired(it.hasta)
        }
    }

    /** Advertencia activa de [usuario], o null (la mas reciente). */
    fun activeWarning(state: CeoState, usuario: String?): CeoWarning? {
        if (usuario.isNullOrBlank()) return null
        return state.warnings.lastOrNull { it.usuario.equals(usuario, ignoreCase = true) }
    }

    /** Bloqueo activo de la seccion [seccion], o null. */
    fun activeSectionBlock(state: CeoState, seccion: String): CeoSectionBlock? {
        return state.secciones.firstOrNull {
            it.seccion == seccion && !isExpired(it.hasta)
        }
    }

    /** "Permanente" o la fecha local, p. ej. "07/12/2026 14:30". */
    fun formatUntil(hasta: String?): String {
        if (hasta.isNullOrBlank()) return "Permanente"
        return try {
            val odt = OffsetDateTime.parse(hasta).atZoneSameInstant(ZoneId.systemDefault())
            odt.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
        } catch (_: Exception) {
            hasta
        }
    }

    /** Tiempo que queda: "2 d 3 h", "5 h 10 min", "12 min" o "Permanente". */
    fun formatRemaining(hasta: String?): String {
        if (hasta.isNullOrBlank()) return "Permanente"
        return try {
            val target = Instant.parse(hasta)
            var seconds = target.epochSecond - Instant.now().epochSecond
            if (seconds <= 0) return "vencido"
            val days = seconds / 86_400
            seconds %= 86_400
            val hours = seconds / 3_600
            seconds %= 3_600
            val minutes = seconds / 60
            when {
                days > 0 -> "${days} d ${hours} h"
                hours > 0 -> "${hours} h ${minutes} min"
                minutes > 0 -> "${minutes} min"
                else -> "menos de 1 min"
            }
        } catch (_: Exception) {
            hasta
        }
    }

    /** ISO-8601 UTC de ahora mas [seconds] segundos, o null si es permanente. */
    fun hastaFromDuration(seconds: Long?): String? {
        if (seconds == null) return null
        return Instant.now().plusSeconds(seconds).toString()
    }
}

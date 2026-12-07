package id.vern.antigravity.peoplechat

import java.time.Instant

/**
 * Indicador "En línea": quien esta usando la app ahora mismo.
 *
 * No se pudo crear una tabla propia de presencia: la llave anon no
 * puede crear tablas y no hay credenciales de administracion. Por
 * eso "en linea" se calcula de la actividad real: un usuario esta en
 * linea si envio un mensaje, publico algo o subio una historia en
 * los ultimos 5 minutos (tablas compartidas "mensajes" y
 * "publicaciones", filtradas por autor_correo = "astrogravity@app").
 * Abrir la app sin hacer nada no escribe nada en el servidor, asi
 * que alguien que solo esta mirando no aparece en linea hasta que
 * escribe o publica algo.
 *
 * El usuario actual siempre esta en linea mientras usa la app: su
 * propio indicador se muestra sin consultar el servidor.
 */
object PresenceService {

    /** Ventana de actividad para considerar a alguien en linea. */
    const val ONLINE_WINDOW_SECONDS = 300L // 5 minutos

    /** True si [ultimaActividadIso] (ISO 8601) esta dentro de la ventana. */
    fun isOnline(ultimaActividadIso: String): Boolean {
        if (ultimaActividadIso.isBlank()) return false
        return try {
            val last = Instant.parse(ultimaActividadIso)
            val ageSeconds = Instant.now().epochSecond - last.epochSecond
            ageSeconds in 0..ONLINE_WINDOW_SECONDS
        } catch (_: Exception) {
            false
        }
    }

    /** Usuarios (en minusculas) con un mensaje en los ultimos 5 minutos. */
    fun onlineUsersFromMessages(messages: List<PeopleMessage>): Set<String> {
        val now = Instant.now().epochSecond
        val latest = mutableMapOf<String, Long>()
        for (msg in messages) {
            if (msg.usuario.isBlank()) continue
            val created = try {
                Instant.parse(msg.createdAt).epochSecond
            } catch (_: Exception) {
                continue
            }
            val key = msg.usuario.lowercase()
            val prev = latest[key]
            if (prev == null || created > prev) latest[key] = created
        }
        return latest.filterValues { now - it in 0..ONLINE_WINDOW_SECONDS }.keys
    }

    /** Usuarios (en minusculas) con una publicacion en los ultimos 5 minutos. */
    fun onlineUsersFromPosts(posts: List<CommunityPost>): Set<String> {
        val now = Instant.now().epochSecond
        val latest = mutableMapOf<String, Long>()
        for (post in posts) {
            if (post.autorNombre.isBlank()) continue
            val created = try {
                Instant.parse(post.creadoEn).epochSecond
            } catch (_: Exception) {
                continue
            }
            val key = post.autorNombre.lowercase()
            val prev = latest[key]
            if (prev == null || created > prev) latest[key] = created
        }
        return latest.filterValues { now - it in 0..ONLINE_WINDOW_SECONDS }.keys
    }
}

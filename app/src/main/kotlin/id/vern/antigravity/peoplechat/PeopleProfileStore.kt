package id.vern.antigravity.peoplechat

import android.content.Context

/**
 * Preferencias del perfil y del chat entre personas (SharedPreferences
 * "people_profile_prefs"). No toca el login ni los ajustes de la app.
 *
 * - avatarUrl: URL publica del avatar del usuario (bucket "comunidad").
 * - descripcion: descripcion del perfil, maximo 150 caracteres.
 * - fondoChat: nombre del color de fondo del chat (p. ej. "predeterminado").
 * - modoOscuro: true si el chat usa tema oscuro.
 * - mensajesFijados: ids de mensajes fijados (como texto).
 * - borradoAutomaticoSegundos: duracion por defecto de los mensajes que se
 *   borran solos (0 = apagado; 3600 = 1 h, 86400 = 24 h, 604800 = 7 dias).
 */
object PeopleProfileStore {

    private const val PREFS_NAME = "people_profile_prefs"

    private const val KEY_AVATAR_URL = "avatar_url"
    private const val KEY_FOTO_PORTADA = "foto_portada"
    private const val KEY_DESCRIPCION = "descripcion"
    private const val KEY_FONDO_CHAT = "fondo_chat"
    private const val KEY_MODO_OSCURO = "modo_oscuro"
    private const val KEY_MENSAJES_FIJADOS = "mensajes_fijados"
    private const val KEY_PUBLICACIONES_FAVORITAS = "publicaciones_favoritas"
    private const val KEY_PUBLICACIONES_MEGUSTA = "publicaciones_megusta"
    private const val KEY_BORRADO_AUTOMATICO_SEGUNDOS = "borrado_automatico_segundos"
    private const val KEY_PERFIL_PUBLICO = "perfil_publico"

    const val MAX_DESCRIPCION = 150
    const val FONDO_PREDETERMINADO = "predeterminado"
    const val BORRADO_APAGADO = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAvatarUrl(context: Context): String =
        prefs(context).getString(KEY_AVATAR_URL, "") ?: ""

    fun setAvatarUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_AVATAR_URL, url.trim()).apply()
    }

    fun getFotoPortada(context: Context): String =
        prefs(context).getString(KEY_FOTO_PORTADA, "") ?: ""

    fun setFotoPortada(context: Context, url: String) {
        prefs(context).edit().putString(KEY_FOTO_PORTADA, url.trim()).apply()
    }

    fun getDescripcion(context: Context): String =
        prefs(context).getString(KEY_DESCRIPCION, "") ?: ""

    fun setDescripcion(context: Context, descripcion: String) {
        prefs(context).edit().putString(KEY_DESCRIPCION, descripcion.trim().take(MAX_DESCRIPCION)).apply()
    }

    fun getFondoChat(context: Context): String =
        prefs(context).getString(KEY_FONDO_CHAT, FONDO_PREDETERMINADO) ?: FONDO_PREDETERMINADO

    fun setFondoChat(context: Context, nombreColor: String) {
        prefs(context).edit().putString(KEY_FONDO_CHAT, nombreColor.trim()).apply()
    }

    fun isModoOscuro(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MODO_OSCURO, false)

    fun setModoOscuro(context: Context, oscuro: Boolean) {
        prefs(context).edit().putBoolean(KEY_MODO_OSCURO, oscuro).apply()
    }

    fun getMensajesFijados(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_MENSAJES_FIJADOS, emptySet())?.toSet() ?: emptySet()

    fun setMensajesFijados(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_MENSAJES_FIJADOS, ids.toSet()).apply()
    }

    fun fijarMensaje(context: Context, id: Long) {
        val actual = getMensajesFijados(context).toMutableSet()
        actual.add(id.toString())
        setMensajesFijados(context, actual)
    }

    fun desfijarMensaje(context: Context, id: Long) {
        val actual = getMensajesFijados(context).toMutableSet()
        actual.remove(id.toString())
        setMensajesFijados(context, actual)
    }

    fun isMensajeFijado(context: Context, id: Long): Boolean =
        getMensajesFijados(context).contains(id.toString())

    fun getBorradoAutomaticoSegundos(context: Context): Long =
        prefs(context).getLong(KEY_BORRADO_AUTOMATICO_SEGUNDOS, BORRADO_APAGADO)

    fun setBorradoAutomaticoSegundos(context: Context, segundos: Long) {
        prefs(context).edit().putLong(KEY_BORRADO_AUTOMATICO_SEGUNDOS, segundos.coerceAtLeast(0L)).apply()
    }

    /**
     * Perfil publico o privado (por defecto publico).
     *
     * No hay tabla en Supabase para guardar este ajuste y la anon key
     * no puede crear tablas, asi que vive en el telefono. Con el perfil
     * privado, tu foto no se comparte en tus publicaciones, historias
     * y comentarios nuevos: los demas ven tu inicial en vez de tu foto.
     * Lo ya publicado antes mantiene su foto.
     */
    fun isPerfilPublico(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERFIL_PUBLICO, true)

    fun setPerfilPublico(context: Context, publico: Boolean) {
        prefs(context).edit().putBoolean(KEY_PERFIL_PUBLICO, publico).apply()
    }

    /**
     * Publicaciones guardadas como favoritas (solo en este telefono).
     * No hay tabla en Supabase para favoritos, asi que se guardan
     * localmente por id de publicacion.
     */
    fun getFavoritas(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PUBLICACIONES_FAVORITAS, emptySet())?.toSet() ?: emptySet()

    fun setFavoritas(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_PUBLICACIONES_FAVORITAS, ids.toSet()).apply()
    }

    fun isFavorita(context: Context, id: String): Boolean =
        getFavoritas(context).contains(id)

    /** Cambia el estado de favorita y devuelve el estado nuevo. */
    fun toggleFavorita(context: Context, id: String): Boolean {
        val actual = getFavoritas(context).toMutableSet()
        val nuevo = if (actual.contains(id)) {
            actual.remove(id)
            false
        } else {
            actual.add(id)
            true
        }
        setFavoritas(context, actual)
        return nuevo
    }

    /**
     * "Me gusta" en publicaciones (solo en este telefono).
     * La tabla "likes" de Supabase no permite insertar con la anon
     * key (RLS) y no hay otra tabla para likes, asi que el corazon
     * solo marca que a ti te gusta, en este telefono. No es un
     * contador compartido.
     */
    fun getMeGusta(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_PUBLICACIONES_MEGUSTA, emptySet())?.toSet() ?: emptySet()

    fun setMeGusta(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_PUBLICACIONES_MEGUSTA, ids.toSet()).apply()
    }

    fun isMeGusta(context: Context, id: String): Boolean =
        getMeGusta(context).contains(id)

    /** Cambia el "me gusta" y devuelve el estado nuevo. */
    fun toggleMeGusta(context: Context, id: String): Boolean {
        val actual = getMeGusta(context).toMutableSet()
        val nuevo = if (actual.contains(id)) {
            actual.remove(id)
            false
        } else {
            actual.add(id)
            true
        }
        setMeGusta(context, actual)
        return nuevo
    }
}

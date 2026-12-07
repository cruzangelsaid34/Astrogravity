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
 * - usuariosBloqueados: nombres de usuario bloqueados.
 * - mensajesFijados: ids de mensajes fijados (como texto).
 * - borradoAutomaticoSegundos: duracion por defecto de los mensajes que se
 *   borran solos (0 = apagado; 3600 = 1 h, 86400 = 24 h, 604800 = 7 dias).
 */
object PeopleProfileStore {

    private const val PREFS_NAME = "people_profile_prefs"

    private const val KEY_AVATAR_URL = "avatar_url"
    private const val KEY_DESCRIPCION = "descripcion"
    private const val KEY_FONDO_CHAT = "fondo_chat"
    private const val KEY_MODO_OSCURO = "modo_oscuro"
    private const val KEY_USUARIOS_BLOQUEADOS = "usuarios_bloqueados"
    private const val KEY_MENSAJES_FIJADOS = "mensajes_fijados"
    private const val KEY_BORRADO_AUTOMATICO_SEGUNDOS = "borrado_automatico_segundos"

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

    fun getUsuariosBloqueados(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_USUARIOS_BLOQUEADOS, emptySet())?.toSet() ?: emptySet()

    fun setUsuariosBloqueados(context: Context, usuarios: Set<String>) {
        prefs(context).edit().putStringSet(KEY_USUARIOS_BLOQUEADOS, usuarios.toSet()).apply()
    }

    fun bloquearUsuario(context: Context, usuario: String) {
        val actual = getUsuariosBloqueados(context).toMutableSet()
        actual.add(usuario)
        setUsuariosBloqueados(context, actual)
    }

    fun desbloquearUsuario(context: Context, usuario: String) {
        val actual = getUsuariosBloqueados(context).toMutableSet()
        actual.remove(usuario)
        setUsuariosBloqueados(context, actual)
    }

    fun isUsuarioBloqueado(context: Context, usuario: String): Boolean =
        getUsuariosBloqueados(context).contains(usuario)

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
}

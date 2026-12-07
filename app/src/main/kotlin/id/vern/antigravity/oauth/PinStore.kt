package id.vern.antigravity.oauth

import android.content.Context
import java.security.MessageDigest
import java.util.UUID

/**
 * Clave de digitos (PIN) para bloquear la app, guardada en el telefono
 * (SharedPreferences "pin_prefs"). La clave nunca se guarda en texto
 * claro: se guarda el hash SHA-256 de la clave con una sal aleatoria.
 * No toca el login, el nombre de usuario ni los ajustes de la app.
 */
object PinStore {

    private const val PREFS_NAME = "pin_prefs"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"

    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** True si hay una clave creada. */
    fun hasPin(context: Context): Boolean =
        prefs(context).getString(KEY_PIN_HASH, null)?.isNotBlank() == true

    /** Una clave valida tiene solo digitos y entre 4 y 6 caracteres. */
    fun isValidPin(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

    /** True si [pin] coincide con la clave guardada. */
    fun verifyPin(context: Context, pin: String): Boolean {
        val storedHash = prefs(context).getString(KEY_PIN_HASH, null) ?: return false
        val salt = prefs(context).getString(KEY_PIN_SALT, null) ?: return false
        return hashPin(pin, salt) == storedHash
    }

    /**
     * Crea o cambia la clave. Devuelve false si la clave no es valida
     * (debe tener de 4 a 6 digitos).
     */
    fun setPin(context: Context, pin: String): Boolean {
        if (!isValidPin(pin)) return false
        val salt = UUID.randomUUID().toString()
        prefs(context).edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hashPin(pin, salt))
            .apply()
        return true
    }

    /** Quita la clave: la app vuelve a abrir sin pedir nada. */
    fun clearPin(context: Context) {
        prefs(context).edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .apply()
    }

    private fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

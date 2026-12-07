package id.vern.antigravity.oauth

import android.content.Context

enum class AuthMode { ANTIGRAVITY, GEMINI_KEY }

object AuthModeStore {

    private const val MODE_PREFS_NAME = "auth_mode_prefs"
    private const val KEY_MODE = "auth_mode"
    private const val GEMINI_KEY_PREFS_NAME = "gemini_api_key_prefs"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"

    fun getMode(context: Context): AuthMode {
        // Google login removed: the app always uses the user's Gemini API key.
        return AuthMode.GEMINI_KEY
    }

    fun setMode(context: Context, mode: AuthMode) {
        val prefs = context.applicationContext.getSharedPreferences(MODE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun isGeminiKeyMode(context: Context): Boolean {
        return getMode(context) == AuthMode.GEMINI_KEY
    }

    fun getGeminiApiKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(GEMINI_KEY_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_GEMINI_API_KEY, null) ?: ""
    }

    fun saveGeminiApiKey(context: Context, key: String) {
        val prefs = context.applicationContext.getSharedPreferences(GEMINI_KEY_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_GEMINI_API_KEY, key).apply()
    }

    fun clearGeminiApiKey(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(GEMINI_KEY_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun hasGeminiApiKey(context: Context): Boolean {
        return getGeminiApiKey(context).isNotBlank()
    }

    fun isGeminiKeyReady(context: Context): Boolean {
        return isGeminiKeyMode(context) && hasGeminiApiKey(context)
    }

    // Nombre de usuario para el chat entre personas (máximo 30 caracteres).
    private const val USERNAME_PREFS_NAME = "username_prefs"
    private const val KEY_USERNAME = "username"
    const val DEFAULT_USERNAME = "AngelSaid"

    fun getUsername(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(USERNAME_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_USERNAME, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_USERNAME
    }

    fun hasUsername(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(USERNAME_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_USERNAME, null)?.isNotBlank() == true
    }

    fun saveUsername(context: Context, name: String) {
        val clean = name.trim().take(30)
        val prefs = context.applicationContext.getSharedPreferences(USERNAME_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_USERNAME, clean).apply()
    }
}

package id.vern.antigravity.oauth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Inicio de sesion con Google para la red social Astrogravity.
 *
 * Es OPCIONAL y vive junto al nombre de usuario (no lo reemplaza): el
 * chat sigue usando el nombre de usuario, y la palomita ✅ sigue siendo
 * solo para AngelSaid. Google solo verifica la identidad de la persona.
 *
 * IMPORTANTE: este login pide SOLO permisos de identidad
 * ("openid profile email"). NUNCA pide el scope "aicode" ni permisos de
 * agente: la vez pasada Google bloqueo el login justo por el scope
 * aicode, y esta app ya no es un agente de IA, es una red social.
 *
 * Usa el cliente OAuth de Angel (proyecto Rowards Games). El flujo es
 * PKCE (sin client secret) con el servidor local en 127.0.0.1:8085, cuya
 * redirect URI ya esta registrada en ese cliente. No toca el OAuth del
 * agente (OAuthManager.kt), que queda como estaba.
 *
 * El perfil (nombre, correo y foto) se guarda en preferencias propias
 * ("social_google_prefs"); no se escribe en los archivos de token del
 * agente ni se usa para el CLI.
 */
object SocialGoogleAuth {

    private const val TAG = "SocialGoogleAuth"

    /** Cliente OAuth de Angel (proyecto Rowards Games). */
    const val CLIENT_ID = "180603573320-02mmvr7iafpop549a33582dpqjkppm83.apps.googleusercontent.com"

    /** SOLO identidad: perfil y correo. Nunca aicode ni permisos de agente. */
    const val SCOPES = "openid profile email"

    private const val CALLBACK_PORT = 8085
    private const val REDIRECT_URI = "http://127.0.0.1:$CALLBACK_PORT/oauth/callback"

    private const val PREFS_NAME = "social_google_prefs"
    private const val KEY_NAME = "google_name"
    private const val KEY_EMAIL = "google_email"
    private const val KEY_PICTURE = "google_picture"
    private const val KEY_ACCESS_TOKEN = "google_access_token"
    private const val KEY_REFRESH_TOKEN = "google_refresh_token"
    private const val KEY_EXPIRY_MS = "google_expiry_ms"

    data class GoogleProfile(
        val name: String?,
        val email: String?,
        val picture: String?
    )

    @Volatile
    private var activeServerSocket: ServerSocket? = null

    fun isSignedIn(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_EMAIL, null).isNullOrBlank()
    }

    fun getProfile(context: Context): GoogleProfile? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val email = prefs.getString(KEY_EMAIL, null)
        if (email.isNullOrBlank()) return null
        return GoogleProfile(
            name = prefs.getString(KEY_NAME, null),
            email = email,
            picture = prefs.getString(KEY_PICTURE, null)
        )
    }

    fun getAccessToken(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
    }

    fun signOut(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }

    private fun saveProfile(
        context: Context,
        name: String?,
        email: String?,
        picture: String?,
        accessToken: String?,
        refreshToken: String?,
        expiresInSec: Long
    ) {
        val expiryMs = System.currentTimeMillis() + expiresInSec * 1_000L
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_NAME, name)
            .putString(KEY_EMAIL, email)
            .putString(KEY_PICTURE, picture)
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putLong(KEY_EXPIRY_MS, expiryMs)
            .apply()
    }

    private fun decodeIdToken(idToken: String?): GoogleProfile {
        if (idToken.isNullOrBlank()) return GoogleProfile(null, null, null)
        return try {
            val parts = idToken.split(".")
            if (parts.size < 2) return GoogleProfile(null, null, null)
            val payloadStr = String(
                Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                StandardCharsets.UTF_8
            )
            val jwt = JSONObject(payloadStr)
            GoogleProfile(
                name = jwt.optString("name").takeIf { it.isNotBlank() },
                email = jwt.optString("email").takeIf { it.isNotBlank() },
                picture = jwt.optString("picture").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            GoogleProfile(null, null, null)
        }
    }

    private fun extractCodeFromRequest(requestLine: String): String? {
        if (!requestLine.contains("code=")) return null
        return try {
            val query = requestLine.substringAfter("?").substringBefore(" ")
            val params = query.split("&").associate {
                val p = it.split("=")
                if (p.size == 2) p[0] to p[1] else "" to ""
            }
            val rawCode = params["code"] ?: return null
            java.net.URLDecoder.decode(rawCode, "UTF-8")
        } catch (_: Exception) {
            val after = requestLine.substringAfter("code=").substringBefore("&").substringBefore(" ")
            try {
                java.net.URLDecoder.decode(after, "UTF-8")
            } catch (_: Exception) {
                after
            }
        }
    }

    private fun buildSuccessHtml(): String {
        return """
<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>Listo - Astrogravity</title>
  <style>
    body { background: #090D14; color: #F8FAFC; font-family: sans-serif; display: flex; align-items: center; justify-content: center; min-height: 100vh; margin: 0; padding: 24px; text-align: center; }
    .card { background: #131924; border: 1px solid #1E293B; border-radius: 24px; max-width: 400px; width: 100%; padding: 36px 28px; }
    h2 { font-size: 22px; margin-bottom: 10px; }
    p { font-size: 14px; color: #94A3B8; line-height: 1.5; }
  </style>
</head>
<body>
  <div class="card">
    <h2>¡Listo! ✅</h2>
    <p>Iniciaste sesión con Google en Astrogravity. Ya puedes volver a la app.</p>
  </div>
</body>
</html>
""".trimIndent()
    }

    /**
     * Abre el navegador con el login de Google (solo perfil y correo) y
     * espera el codigo en el servidor local. Al terminar llama a
     * [onSuccess] con el perfil o a [onError] con el motivo, en el hilo
     * principal.
     */
    suspend fun signIn(
        context: Context,
        onSuccess: (GoogleProfile) -> Unit,
        onError: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        try {
            activeServerSocket?.close()
        } catch (_: Exception) {
        }

        // PKCE: un secreto temporal que solo esta app conoce.
        val verifierBytes = ByteArray(32)
        SecureRandom().nextBytes(verifierBytes)
        val verifier = Base64.encodeToString(
            verifierBytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        ).trim()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        val challenge = Base64.encodeToString(
            digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        ).trim()

        val authUrl = "https://accounts.google.com/o/oauth2/v2/auth" +
            "?client_id=${URLEncoder.encode(CLIENT_ID, "UTF-8")}" +
            "&redirect_uri=${URLEncoder.encode(REDIRECT_URI, "UTF-8")}" +
            "&response_type=code" +
            "&scope=${URLEncoder.encode(SCOPES, "UTF-8")}" +
            "&code_challenge=$challenge" +
            "&code_challenge_method=S256" +
            "&access_type=offline" +
            "&prompt=select_account"

        var serverSocket: ServerSocket? = null
        try {
            serverSocket = ServerSocket().apply {
                reuseAddress = true
                bind(java.net.InetSocketAddress("0.0.0.0", CALLBACK_PORT))
            }
            activeServerSocket = serverSocket

            withContext(Dispatchers.Main) {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    onError("No se pudo abrir el navegador: ${e.message}")
                }
            }

            serverSocket.soTimeout = 180_000
            var clientSocket: java.net.Socket? = null
            var code: String? = null
            while (code == null && !serverSocket.isClosed) {
                val sock = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), StandardCharsets.UTF_8))
                val reqLine = reader.readLine() ?: ""
                val extracted = extractCodeFromRequest(reqLine)
                if (extracted != null) {
                    code = extracted
                    clientSocket = sock
                } else {
                    try {
                        val out = OutputStreamWriter(sock.getOutputStream(), StandardCharsets.UTF_8)
                        out.write("HTTP/1.1 204 No Content\r\nConnection: close\r\n\r\n")
                        out.flush()
                        sock.close()
                    } catch (_: Exception) {
                    }
                }
            }

            if (code == null || clientSocket == null) {
                withContext(Dispatchers.Main) {
                    onError("No llegó la respuesta de Google.")
                }
                return@withContext
            }

            val html = buildSuccessHtml()
            val htmlBytes = html.toByteArray(StandardCharsets.UTF_8)
            try {
                val out = OutputStreamWriter(clientSocket.getOutputStream(), StandardCharsets.UTF_8)
                out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${htmlBytes.size}\r\nConnection: close\r\n\r\n")
                out.write(html)
                out.flush()
                clientSocket.close()
            } catch (_: Exception) {
            }

            // Intercambio del codigo por tokens (PKCE, sin client_secret).
            val profile = exchangeCode(context.applicationContext, code, verifier)
            if (profile == null) {
                withContext(Dispatchers.Main) {
                    onError("Google no devolvió el perfil. Intenta de nuevo.")
                }
                return@withContext
            }
            withContext(Dispatchers.Main) { onSuccess(profile) }
        } catch (e: Exception) {
            Log.e(TAG, "Error en login con Google: ${e.message}", e)
            withContext(Dispatchers.Main) {
                onError("No se pudo iniciar sesión: ${e.message}")
            }
        } finally {
            try {
                serverSocket?.close()
            } catch (_: Exception) {
            }
            activeServerSocket = null
        }
    }

    /** Intercambia el codigo por tokens y guarda el perfil. Null si falla. */
    private suspend fun exchangeCode(
        context: Context,
        code: String,
        verifier: String
    ): GoogleProfile? =
        withContext(Dispatchers.IO) {
            try {
                val url = URL("https://oauth2.googleapis.com/token")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")

                val body = StringBuilder()
                    .append("client_id=").append(URLEncoder.encode(CLIENT_ID, "UTF-8"))
                    .append("&code=").append(URLEncoder.encode(code, "UTF-8"))
                    .append("&code_verifier=").append(URLEncoder.encode(verifier, "UTF-8"))
                    .append("&grant_type=authorization_code")
                    .append("&redirect_uri=").append(URLEncoder.encode(REDIRECT_URI, "UTF-8"))
                    .toString()

                OutputStreamWriter(conn.outputStream).use { it.write(body); it.flush() }
                val responseCode = conn.responseCode
                if (responseCode !in 200..299) {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $responseCode"
                    Log.w(TAG, "Token exchange fallo ($responseCode): $err")
                    return@withContext null
                }
                val response = conn.inputStream.bufferedReader().use { it.readText() }
                val tokenObj = JSONObject(response)
                val accessToken = tokenObj.optString("access_token").takeIf { it.isNotBlank() }
                val refreshToken = tokenObj.optString("refresh_token").takeIf { it.isNotBlank() }
                val expiresIn = tokenObj.optLong("expires_in", 3_600L)
                val idToken = tokenObj.optString("id_token").takeIf { it.isNotBlank() }

                var profile = decodeIdToken(idToken)
                if (profile.email.isNullOrBlank() && !accessToken.isNullOrBlank()) {
                    // Respaldo: pedir el perfil con el access token.
                    profile = fetchUserInfo(accessToken) ?: profile
                }
                if (profile.email.isNullOrBlank()) return@withContext null

                saveProfile(
                    context = context,
                    name = profile.name,
                    email = profile.email,
                    picture = profile.picture,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    expiresInSec = expiresIn
                )
                profile
            } catch (e: Exception) {
                Log.e(TAG, "Error al intercambiar codigo: ${e.message}", e)
                null
            }
        }

    private fun fetchUserInfo(accessToken: String): GoogleProfile? {
        return try {
            val url = URL("https://www.googleapis.com/oauth2/v3/userinfo")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("Authorization", "Bearer $accessToken")
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(resp)
            GoogleProfile(
                name = json.optString("name").takeIf { it.isNotBlank() },
                email = json.optString("email").takeIf { it.isNotBlank() },
                picture = json.optString("picture").takeIf { it.isNotBlank() }
            )
        } catch (_: Exception) {
            null
        }
    }
}

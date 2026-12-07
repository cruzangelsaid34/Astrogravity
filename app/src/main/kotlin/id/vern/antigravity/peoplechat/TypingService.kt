package id.vern.antigravity.peoplechat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Indicador "escribiendo..." del chat entre personas, por Supabase Realtime
 * (canal broadcast por WebSocket).
 *
 * No se pudo usar una tabla para esto: la llave anon no puede crear tablas
 * y escribir marcas de "escribiendo" en la tabla compartida "mensajes"
 * contaminaria el chat de MichiHub. Realtime broadcast no escribe nada en
 * ninguna tabla: el evento solo llega a quienes tienen el chat abierto.
 *
 * Limitacion honesta: el indicador solo aparece mientras el otro usuario
 * tiene el chat abierto y conectado (si el WebSocket falla o la app esta
 * cerrada, no hay aviso). Si Realtime no esta habilitado para el proyecto,
 * el indicador simplemente no se muestra; el chat sigue funcionando igual.
 */
object TypingService {

    private const val SUPABASE_URL = "https://xeongtzcemodcpfdzqws.supabase.co"
    private const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Inhlb25ndHpjZW1vZGNwZmR6cXdzIiwicm9sZSI6ImFub24iLCJpYXQiOjE3ODk3ODQ4NzksImV4cCI6MjEwNTM2MDg3OX0.CiB3HW5KzRYPvpYS1SwfncSny_sXOvY48nustEsmnLQ"

    /** Canal broadcast de Realtime donde se avisa quien esta escribiendo. */
    private const val TOPIC = "astrogravity-typing"

    /** Tiempo que se muestra "escribiendo..." sin recibir otro evento. */
    const val TYPING_TTL_MS = 6_000L

    /** No avisar mas de una vez cada 3 segundos por usuario. */
    private const val SEND_THROTTLE_MS = 3_000L

    private const val HEARTBEAT_MS = 30_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val lock = Any()
    private var socket: WebSocket? = null
    private var refCounter = 0
    private var wantConnection = false
    private var reconnectAttempts = 0
    private var lastSendMs = 0L
    private var heartbeatJob: Job? = null
    private var pruneJob: Job? = null

    /** Usuarios (en minusculas) escribiendo -> momento del ultimo aviso (ms). */
    private val _typingUsers = MutableStateFlow<Map<String, Long>>(emptyMap())
    val typingUsers: StateFlow<Map<String, Long>> = _typingUsers.asStateFlow()

    private fun nextRef(): String {
        synchronized(lock) {
            refCounter += 1
            return refCounter.toString()
        }
    }

    private fun sendJson(json: String) {
        val ws = synchronized(lock) { socket } ?: return
        try {
            ws.send(json)
        } catch (_: Exception) {
        }
    }

    private fun sendJoin() {
        val join = JSONObject().apply {
            put("topic", TOPIC)
            put("event", "phx_join")
            put("payload", JSONObject().apply {
                put("config", JSONObject().apply {
                    put("broadcast", JSONObject().apply { put("self", false) })
                    put("presence", JSONObject().apply { put("key", "") })
                })
            })
            put("ref", nextRef())
        }
        sendJson(join.toString())
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (true) {
                delay(HEARTBEAT_MS)
                val beat = JSONObject().apply {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", JSONObject())
                    put("ref", nextRef())
                }
                sendJson(beat.toString())
            }
        }
    }

    private fun startPruning() {
        pruneJob?.cancel()
        pruneJob = scope.launch {
            while (true) {
                delay(2_000)
                val now = System.currentTimeMillis()
                val current = _typingUsers.value
                if (current.isEmpty()) continue
                val kept = current.filterValues { now - it < TYPING_TTL_MS }
                if (kept.size != current.size) _typingUsers.value = kept
            }
        }
    }

    private fun scheduleReconnect() {
        val attempt = synchronized(lock) {
            reconnectAttempts += 1
            reconnectAttempts
        }
        scope.launch {
            val waitMs = minOf(30_000L, 2_000L * attempt)
            delay(waitMs)
            synchronized(lock) {
                if (!wantConnection) return@launch
            }
            openSocket()
        }
    }

    private fun openSocket() {
        val url = "$SUPABASE_URL/realtime/v1/websocket?apikey=$SUPABASE_ANON_KEY&vsn=1.0.0"
        val request = Request.Builder()
            .url(url)
            .addHeader("apikey", SUPABASE_ANON_KEY)
            .build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                synchronized(lock) {
                    socket = webSocket
                    reconnectAttempts = 0
                }
                sendJoin()
                startHeartbeat()
                startPruning()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val obj = JSONObject(text)
                    if (obj.optString("topic") != TOPIC) return
                    if (obj.optString("event") != "broadcast") return
                    val payload = obj.optJSONObject("payload") ?: return
                    val event = payload.optString("event")
                    val inner = payload.optJSONObject("payload") ?: return
                    val usuario = inner.optString("usuario").trim()
                    if (usuario.isEmpty()) return
                    val key = usuario.lowercase()
                    val now = System.currentTimeMillis()
                    when (event) {
                        "typing" -> {
                            val current = _typingUsers.value.toMutableMap()
                            current[key] = now
                            _typingUsers.value = current
                        }
                        "stopped" -> {
                            val current = _typingUsers.value.toMutableMap()
                            if (current.remove(key) != null) _typingUsers.value = current
                        }
                    }
                } catch (_: Exception) {
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                synchronized(lock) { socket = null }
                heartbeatJob?.cancel()
                if (synchronized(lock) { wantConnection }) scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                synchronized(lock) { socket = null }
                heartbeatJob?.cancel()
                if (synchronized(lock) { wantConnection }) scheduleReconnect()
            }
        }
        client.newWebSocket(request, listener)
    }

    /** Conecta al canal de "escribiendo..." (llamar al abrir el chat). */
    fun connect() {
        synchronized(lock) {
            wantConnection = true
            if (socket != null) return
        }
        openSocket()
    }

    /** Cierra la conexion (llamar al salir del chat). */
    fun disconnect() {
        val ws = synchronized(lock) {
            wantConnection = false
            val current = socket
            socket = null
            current
        }
        heartbeatJob?.cancel()
        pruneJob?.cancel()
        try {
            ws?.close(1000, "bye")
        } catch (_: Exception) {
        }
        _typingUsers.value = emptyMap()
    }

    /** Avisa que [usuario] esta escribiendo (con limite de un aviso cada 3 s). */
    fun sendTyping(usuario: String) {
        if (usuario.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            if (now - lastSendMs < SEND_THROTTLE_MS) return
            lastSendMs = now
        }
        val msg = JSONObject().apply {
            put("topic", TOPIC)
            put("event", "broadcast")
            put("payload", JSONObject().apply {
                put("event", "typing")
                put("payload", JSONObject().apply { put("usuario", usuario) })
            })
            put("ref", nextRef())
        }
        sendJson(msg.toString())
    }

    /** Avisa que [usuario] dejo de escribir (al enviar el mensaje). */
    fun sendStopped(usuario: String) {
        if (usuario.isBlank()) return
        val msg = JSONObject().apply {
            put("topic", TOPIC)
            put("event", "broadcast")
            put("payload", JSONObject().apply {
                put("event", "stopped")
                put("payload", JSONObject().apply { put("usuario", usuario) })
            })
            put("ref", nextRef())
        }
        sendJson(msg.toString())
    }
}

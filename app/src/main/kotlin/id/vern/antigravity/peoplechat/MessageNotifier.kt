package id.vern.antigravity.peoplechat

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import id.vern.antigravity.oauth.AuthModeStore
import id.vern.antigravity.service.AgentCompletionNotification
import id.vern.antigravity.ui.MainActivity

/**
 * Notificaciones cuando llega un mensaje nuevo del chat entre
 * personas. No toca el chat: la app (WorkspaceScreen) llama a
 * [pollAndNotify] cada poco tiempo y esto avisa solo cuando la app
 * no esta en primer plano (con la pantalla encendida no se notifica,
 * porque el usuario ya esta viendo el chat).
 *
 * Limitacion: funciona mientras la app esta abierta o en segundo
 * plano (viva). Si el sistema la cierra por completo, no hay
 * notificaciones hasta volver a abrirla: no hay servidor de push
 * (FCM) en Astrogravity.
 */
object MessageNotifier {

    private const val PREFS_NAME = "message_notifier_prefs"
    private const val KEY_LAST_SEEN_ID = "last_seen_message_id"

    const val NOTIFICATION_ID = 1003
    const val CHANNEL_ID = "astrogravity_chat_messages"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getLastSeenId(context: Context): Long =
        prefs(context).getLong(KEY_LAST_SEEN_ID, 0L)

    private fun setLastSeenId(context: Context, id: Long) {
        prefs(context).edit().putLong(KEY_LAST_SEEN_ID, id).apply()
    }

    /**
     * Revisa si llegaron mensajes nuevos de otras personas y, si los
     * hay, muestra una notificacion (solo si corresponde segun
     * [AgentCompletionNotification.shouldNotify] y si el permiso de
     * notificaciones esta concedido). La primera vez solo guarda el
     * ultimo id, sin avisar de los mensajes viejos.
     */
    suspend fun pollAndNotify(context: Context) {
        val myUsername = AuthModeStore.getUsername(context)
        val fetched = try {
            PeopleChatService.fetchMessages()
        } catch (_: Exception) {
            return
        }
        if (fetched.isEmpty()) return
        val maxId = fetched.maxOf { it.id }
        val lastSeen = getLastSeenId(context)
        if (lastSeen == 0L) {
            setLastSeenId(context, maxId)
            return
        }
        val nuevos = fetched.filter { it.id > lastSeen && it.usuario != myUsername }
        setLastSeenId(context, maxId)
        if (nuevos.isEmpty()) return
        if (!AgentCompletionNotification.shouldNotify(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val ultimo = nuevos.last()
        val texto = ultimo.texto.ifBlank {
            when (ultimo.mediaTipo) {
                "foto" -> "📷 Foto"
                "video" -> "🎥 Video"
                "audio" -> "🎤 Nota de voz"
                else -> "Nuevo mensaje"
            }
        }
        notifyMessage(context, ultimo.usuario, texto, nuevos.size)
    }

    private fun notifyMessage(
        context: Context,
        usuario: String,
        texto: String,
        cantidad: Int
    ) {
        try {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Mensajes del chat",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Avisos cuando llega un mensaje nuevo al chat de Astrogravity."
                    enableLights(true)
                    enableVibration(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (cantidad > 1) {
                "$cantidad mensajes nuevos"
            } else {
                "Nuevo mensaje de $usuario"
            }
            val body = if (cantidad > 1) {
                "$usuario: $texto"
            } else {
                texto
            }
            val shortBody = if (body.length > 140) body.take(137).trimEnd() + "…" else body

            val iconRes = context.resources.getIdentifier("ic_notification", "drawable", context.packageName)
                .takeIf { it != 0 } ?: android.R.drawable.stat_notify_chat

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(iconRes)
                .setContentTitle(title)
                .setContentText(shortBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: Exception) {
        }
    }
}

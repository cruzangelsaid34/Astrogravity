package id.vern.antigravity.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import id.vern.antigravity.R
import id.vern.antigravity.ui.MainActivity
import id.vern.antigravity.ui.screens.MusicStreamPlayer

/**
 * Notificacion multimedia de la musica en vivo (Zeno FM).
 *
 * Cuando la musica esta sonando (o en pausa, o conectando) muestra una
 * notificacion con el logotipo de Astrogravity, el nombre del stream y
 * controles de play/pausa y detener, para controlar la musica sin abrir
 * la app. Es un servicio en primer plano, asi la musica sigue sonando
 * aunque se cambie de seccion o la app quede en segundo plano. Cuando
 * la musica se detiene, la notificacion se quita.
 *
 * No toca el chat ni las demas secciones: solo lee el estado de
 * [MusicStreamPlayer] y le manda play/pausa/detener.
 */
class MusicNotificationService : Service() {

    companion object {
        const val NOTIFICATION_ID = 1004
        const val CHANNEL_ID = "astrogravity_music"

        const val ACTION_SYNC = "id.vern.antigravity.music.SYNC"
        const val ACTION_TOGGLE = "id.vern.antigravity.music.TOGGLE"
        const val ACTION_STOP = "id.vern.antigravity.music.STOP"
        const val ACTION_DISMISS = "id.vern.antigravity.music.DISMISS"

        @Volatile
        private var isRunning = false

        /**
         * Llamar cada vez que cambia el estado del reproductor.
         * Si la musica esta sonando, en pausa o conectando, arranca o
         * actualiza el servicio; si se detuvo o fallo, quita la
         * notificacion.
         */
        fun sync(context: Context) {
            when (MusicStreamPlayer.state) {
                MusicStreamPlayer.State.LOADING,
                MusicStreamPlayer.State.PLAYING,
                MusicStreamPlayer.State.PAUSED -> {
                    val intent = Intent(context, MusicNotificationService::class.java).apply {
                        action = ACTION_SYNC
                    }
                    try {
                        ContextCompat.startForegroundService(context, intent)
                    } catch (_: Exception) {
                    }
                }
                MusicStreamPlayer.State.IDLE,
                MusicStreamPlayer.State.ERROR -> {
                    if (isRunning) {
                        val intent = Intent(context, MusicNotificationService::class.java).apply {
                            action = ACTION_DISMISS
                        }
                        try {
                            context.startService(intent)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        }
    }

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createChannel()
        mediaSession = MediaSession(this, "AstrogravityMusic").apply {
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    when (MusicStreamPlayer.state) {
                        MusicStreamPlayer.State.PAUSED -> MusicStreamPlayer.resume()
                        MusicStreamPlayer.State.IDLE,
                        MusicStreamPlayer.State.ERROR -> MusicStreamPlayer.toggle()
                        else -> { /* Ya esta sonando o conectando. */ }
                    }
                }

                override fun onPause() {
                    MusicStreamPlayer.pause()
                }

                override fun onStop() {
                    MusicStreamPlayer.stop()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> MusicStreamPlayer.toggle()
            ACTION_STOP -> MusicStreamPlayer.stop()
            ACTION_DISMISS -> {
                stopForeground()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> { /* ACTION_SYNC o arranque sin accion: actualizar. */ }
        }
        updateNotification()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Exception) {
        }
        mediaSession = null
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(Service.STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Exception) {
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.music_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.music_notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        val state = MusicStreamPlayer.state
        if (state == MusicStreamPlayer.State.IDLE || state == MusicStreamPlayer.State.ERROR) {
            stopForeground()
            stopSelf()
            return
        }

        val session = mediaSession ?: return
        val logo = try {
            BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher)
        } catch (_: Exception) {
            null
        }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, getString(R.string.music_notification_title))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, getString(R.string.app_name))
                .putString(MediaMetadata.METADATA_KEY_ALBUM, getString(R.string.app_name))
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, logo)
                .build()
        )
        val playbackState = when (state) {
            MusicStreamPlayer.State.PLAYING -> PlaybackState.STATE_PLAYING
            MusicStreamPlayer.State.PAUSED -> PlaybackState.STATE_PAUSED
            MusicStreamPlayer.State.LOADING -> PlaybackState.STATE_BUFFERING
            else -> PlaybackState.STATE_STOPPED
        }
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP
                )
                .setState(playbackState, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build()
        )

        val statusText = when (state) {
            MusicStreamPlayer.State.LOADING -> getString(R.string.music_notification_connecting)
            MusicStreamPlayer.State.PLAYING -> getString(R.string.music_notification_playing)
            MusicStreamPlayer.State.PAUSED -> getString(R.string.music_notification_paused)
            else -> getString(R.string.music_notification_live)
        }

        val contentIntent = PendingIntent.getActivity(
            this,
            200,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this,
            201,
            Intent(this, MusicNotificationService::class.java).apply { action = ACTION_TOGGLE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            202,
            Intent(this, MusicNotificationService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val isPlaying = state == MusicStreamPlayer.State.PLAYING
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.music_notification_title))
            .setContentText(getString(R.string.music_notification_live))
            .setSubText(statusText)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(logo)
            .setContentIntent(contentIntent)
            .setDeleteIntent(stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (state == MusicStreamPlayer.State.LOADING) {
            builder
                .addAction(
                    Notification.Action.Builder(
                        R.drawable.ic_action_stop,
                        getString(R.string.music_notification_action_stop),
                        stopIntent
                    ).build()
                )
                .setStyle(
                    Notification.MediaStyle()
                        .setMediaSession(session.sessionToken)
                        .setShowActionsInCompactView(0)
                )
        } else {
            builder
                .addAction(
                    Notification.Action.Builder(
                        if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                        if (isPlaying) {
                            getString(R.string.music_notification_action_pause)
                        } else {
                            getString(R.string.music_notification_action_play)
                        },
                        toggleIntent
                    ).build()
                )
                .addAction(
                    Notification.Action.Builder(
                        R.drawable.ic_action_stop,
                        getString(R.string.music_notification_action_stop),
                        stopIntent
                    ).build()
                )
                .setStyle(
                    Notification.MediaStyle()
                        .setMediaSession(session.sessionToken)
                        .setShowActionsInCompactView(0, 1)
                )
        }

        val notification = builder.build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}

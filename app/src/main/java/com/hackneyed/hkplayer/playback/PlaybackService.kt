package com.hackneyed.hkplayer.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Size
import androidx.core.content.ContextCompat
import com.hackneyed.hkplayer.MainActivity
import com.hackneyed.hkplayer.R
import java.util.concurrent.Executors

/**
 * Foreground media-playback service used by "background audio". It keeps a
 * media session (lock-screen / notification controls, metadata and artwork)
 * while the actual decoding stays in the player screen's controller.
 */
class PlaybackService : Service() {

    companion object {
        private const val ACTION_START = "com.hackneyed.hkplayer.playback.START"
        private const val ACTION_UPDATE = "com.hackneyed.hkplayer.playback.UPDATE"
        private const val ACTION_TOGGLE = "com.hackneyed.hkplayer.playback.TOGGLE"
        private const val ACTION_STOP = "com.hackneyed.hkplayer.playback.STOP"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_PLAYING = "playing"
        private const val EXTRA_POSITION = "position"
        private const val EXTRA_DURATION = "duration"
        private const val CHANNEL_ID = "hk_player_playback"
        private const val NOTIFICATION_ID = 7

        private fun intent(context: Context, action: String) =
            Intent(context, PlaybackService::class.java).setAction(action)

        /** Starts (or refreshes) the foreground session. */
        fun start(
            context: Context,
            title: String,
            uri: String,
            playing: Boolean,
            positionMs: Long,
            durationMs: Long
        ) {
            val intent = intent(context, ACTION_START).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URI, uri)
                putExtra(EXTRA_PLAYING, playing)
                putExtra(EXTRA_POSITION, positionMs)
                putExtra(EXTRA_DURATION, durationMs)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        /** Refreshes metadata / playback state of a running session. */
        fun update(
            context: Context,
            title: String,
            uri: String,
            playing: Boolean,
            positionMs: Long,
            durationMs: Long
        ) {
            val intent = intent(context, ACTION_UPDATE).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URI, uri)
                putExtra(EXTRA_PLAYING, playing)
                putExtra(EXTRA_POSITION, positionMs)
                putExtra(EXTRA_DURATION, durationMs)
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PlaybackService::class.java))
        }
    }

    private lateinit var session: MediaSession
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artworkExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "hk-artwork")
    }

    private var title = "HK Player"
    private var mediaUri: Uri? = null
    private var artwork: Bitmap? = null
    private var artworkUri: String? = null
    private var playing = true
    private var positionMs = 0L
    private var durationMs = 0L
    private var foregroundStarted = false

    override fun onCreate() {
        super.onCreate()
        AudioOnlyBridge.serviceActive = true
        createChannel()
        session = MediaSession(this, "hk_player").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    AudioOnlyBridge.onPlay?.invoke()
                }

                override fun onPause() {
                    AudioOnlyBridge.onPause?.invoke()
                }

                override fun onPlayFromMediaId(mediaId: String?, extras: android.os.Bundle?) {
                    AudioOnlyBridge.onPlay?.invoke()
                }

                override fun onSeekTo(pos: Long) {
                    AudioOnlyBridge.onSeekTo?.invoke(pos)
                }

                override fun onStop() {
                    AudioOnlyBridge.onStop?.invoke()
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                title = intent.getStringExtra(EXTRA_TITLE) ?: title
                mediaUri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse)
                playing = intent.getBooleanExtra(EXTRA_PLAYING, true)
                positionMs = intent.getLongExtra(EXTRA_POSITION, positionMs)
                durationMs = intent.getLongExtra(EXTRA_DURATION, durationMs)
                startInForeground()
                refresh()
                loadArtworkIfNeeded()
            }

            ACTION_UPDATE -> {
                title = intent.getStringExtra(EXTRA_TITLE) ?: title
                val uri = intent.getStringExtra(EXTRA_URI)?.let(Uri::parse)
                if (uri != mediaUri) {
                    mediaUri = uri
                    artwork = null
                    artworkUri = null
                }
                playing = intent.getBooleanExtra(EXTRA_PLAYING, playing)
                positionMs = intent.getLongExtra(EXTRA_POSITION, positionMs)
                durationMs = intent.getLongExtra(EXTRA_DURATION, durationMs)
                refresh()
                loadArtworkIfNeeded()
            }

            ACTION_TOGGLE -> {
                if (playing) AudioOnlyBridge.onPause?.invoke()
                else AudioOnlyBridge.onPlay?.invoke()
            }

            ACTION_STOP -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startInForeground() {
        if (foregroundStarted) return
        foregroundStarted = true
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refresh() {
        if (!foregroundStarted) return
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "HK Player")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                .apply { artwork?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                .build()
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SEEK_TO or
                        PlaybackState.ACTION_STOP
                )
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    positionMs,
                    if (playing) 1f else 0f
                )
                .build()
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            intent(this, ACTION_TOGGLE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(
                this,
                if (playing) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play
            ),
            if (playing) "Pause" else "Play",
            toggleIntent
        ).build()

        val builder = if (Build.VERSION.SDK_INT >= 33) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(R.drawable.ic_stat_player)
            .setContentTitle(title)
            .setContentText("HK Player")
            .setContentIntent(contentIntent)
            .setLargeIcon(artwork)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(toggleAction)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0)
            )
            .build()
    }

    private fun loadArtworkIfNeeded() {
        val uri = mediaUri ?: return
        if (uri.toString() == artworkUri) return
        artworkUri = uri.toString()
        if (uri.scheme != "content") return
        artworkExecutor.execute {
            val bitmap = runCatching {
                if (Build.VERSION.SDK_INT >= 29) {
                    contentResolver.loadThumbnail(uri, Size(512, 288), null)
                } else {
                    null
                }
            }.getOrNull() ?: return@execute
            mainHandler.post {
                if (artworkUri == uri.toString()) {
                    artwork = bitmap
                    refresh()
                }
            }
        }
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Playback",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Now playing controls"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onDestroy() {
        AudioOnlyBridge.serviceActive = false
        session.isActive = false
        session.release()
        artworkExecutor.shutdownNow()
        AudioOnlyBridge.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

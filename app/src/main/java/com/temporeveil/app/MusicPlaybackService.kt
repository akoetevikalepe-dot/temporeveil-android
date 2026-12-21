package com.temporeveil.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

class MusicPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "temporeveil_playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PLAY_ALARM = "com.temporeveil.app.SERVICE_PLAY_ALARM"
        const val ACTION_PREVIEW = "com.temporeveil.app.SERVICE_PREVIEW"
        const val ACTION_STOP = "com.temporeveil.app.SERVICE_STOP"
        const val EXTRA_TRACK_URI = "extra_track_uri"
        const val EXTRA_TRACK_TITLE = "extra_track_title"

        @Volatile
        var isPlayingNow: Boolean = false
            private set

        @Volatile
        var currentTitle: String = ""
            private set
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var queue: List<AudioTrackEntry> = emptyList()
    private var currentIndex: Int = 0
    private var currentMode: PlaybackMode = PlaybackMode.SEQUENTIAL
    private var loopUntilStop: Boolean = false
    private var activePlaylistName: String = "TempoRéveil"

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TempoReveil::PlaybackWakeLock")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
            ACTION_PREVIEW -> {
                val uriStr = intent.getStringExtra(EXTRA_TRACK_URI) ?: return START_NOT_STICKY
                val title = intent.getStringExtra(EXTRA_TRACK_TITLE) ?: "Préécoute"
                activePlaylistName = "Préécoute"
                queue = listOf(AudioTrackEntry(uriString = uriStr, title = title))
                currentIndex = 0
                currentMode = PlaybackMode.SEQUENTIAL
                loopUntilStop = false
                startForeground(NOTIFICATION_ID, buildNotification(title))
                playCurrentTrack()
            }
            ACTION_PLAY_ALARM -> {
                val id = intent.getStringExtra(AlarmScheduler.EXTRA_PLAYLIST_ID) ?: return START_NOT_STICKY
                val playlist = PlaylistStorage.findById(this, id) ?: return START_NOT_STICKY
                if (playlist.tracks.isEmpty()) return START_NOT_STICKY
                activePlaylistName = playlist.name
                currentMode = playlist.mode
                loopUntilStop = playlist.loopUntilStop || playlist.mode == PlaybackMode.LOOP
                queue = if (playlist.mode == PlaybackMode.SHUFFLE) playlist.tracks.shuffled() else playlist.tracks
                currentIndex = 0
                wakeLock?.acquire(4 * 60 * 60 * 1000L) // Sécurité 4h max
                startForeground(NOTIFICATION_ID, buildNotification(queue.first().title))
                playCurrentTrack()
            }
        }
        return START_STICKY
    }

    private fun playCurrentTrack() {
        releasePlayer()
        val entry = queue.getOrNull(currentIndex) ?: run {
            stopPlaybackAndSelf()
            return
        }
        currentTitle = entry.title
        isPlayingNow = true

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(entry.title))

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(this@MusicPlaybackService, Uri.parse(entry.uriString))
                setOnCompletionListener { advanceQueue() }
                setOnErrorListener { _, _, _ ->
                    advanceQueue()
                    true
                }
                prepare()
                start()
            }
            player = mp
        }.onFailure {
            advanceQueue()
        }
    }

    private fun advanceQueue() {
        if (queue.isEmpty()) {
            stopPlaybackAndSelf()
            return
        }
        val next = currentIndex + 1
        if (next < queue.size) {
            currentIndex = next
            playCurrentTrack()
        } else if (loopUntilStop || currentMode == PlaybackMode.LOOP) {
            if (currentMode == PlaybackMode.SHUFFLE) {
                queue = queue.shuffled()
            }
            currentIndex = 0
            playCurrentTrack()
        } else {
            stopPlaybackAndSelf()
        }
    }

    private fun stopPlaybackAndSelf() {
        isPlayingNow = false
        currentTitle = ""
        releasePlayer()
        wakeLock?.let { if (it.isHeld) it.release() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releasePlayer() {
        player?.runCatching {
            if (isPlaying) stop()
            reset()
            release()
        }
        player = null
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lecture d'alarme musicale",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Maintient la lecture audio programmée écran éteint"
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(trackTitle: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, MusicPlaybackService::class.java).apply { action = ACTION_STOP }
        val stopPi = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(activePlaylistName)
            .setContentText(trackTitle)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Arrêter", stopPi)
            .build()
    }

    override fun onDestroy() {
        releasePlayer()
        wakeLock?.let { if (it.isHeld) it.release() }
        isPlayingNow = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

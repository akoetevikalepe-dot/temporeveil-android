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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MusicPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "temporeveil_playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PLAY_ALARM = "com.temporeveil.app.SERVICE_PLAY_ALARM"
        const val ACTION_PREVIEW = "com.temporeveil.app.SERVICE_PREVIEW"
        const val ACTION_TOGGLE_PAUSE = "com.temporeveil.app.SERVICE_TOGGLE_PAUSE"
        const val ACTION_NEXT = "com.temporeveil.app.SERVICE_NEXT"
        const val ACTION_PREV = "com.temporeveil.app.SERVICE_PREV"
        const val ACTION_SEEK = "com.temporeveil.app.SERVICE_SEEK"
        const val ACTION_STOP = "com.temporeveil.app.SERVICE_STOP"

        const val EXTRA_TRACK_ID = "extra_track_id"
        const val EXTRA_TRACK_URI = "extra_track_uri"
        const val EXTRA_TRACK_TITLE = "extra_track_title"
        const val EXTRA_SEEK_MS = "extra_seek_ms"

        private val _playbackState = MutableStateFlow(PlaybackSnapshot())
        val playbackState: StateFlow<PlaybackSnapshot> = _playbackState.asStateFlow()
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var queue: List<AudioTrackEntry> = emptyList()
    private var currentIndex: Int = 0
    private var currentMode: PlaybackMode = PlaybackMode.SEQUENTIAL
    private var loopUntilStop: Boolean = false
    private var isAlarmPlayback: Boolean = false
    private var activePlaylistId: String? = null
    private var activePlaylistName: String = "TempoRéveil"
    private var stopEpochMillis: Long? = null

    private val progressHandler = Handler(Looper.getMainLooper())
    private val progressRunnable = object : Runnable {
        override fun run() {
            val stopAt = stopEpochMillis
            if (isAlarmPlayback && stopAt != null && System.currentTimeMillis() >= stopAt) {
                stopPlaybackAndSelf()
                return
            }
            player?.let { mp ->
                runCatching {
                    _playbackState.value = _playbackState.value.copy(
                        isPlaying = mp.isPlaying,
                        positionMs = mp.currentPosition.toLong(),
                        durationMs = mp.duration.toLong().coerceAtLeast(0L)
                    )
                }
            }
            progressHandler.postDelayed(this, 500L)
        }
    }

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
            ACTION_TOGGLE_PAUSE -> {
                player?.let { mp ->
                    runCatching {
                        if (mp.isPlaying) mp.pause() else mp.start()
                        emitSnapshot(isPlaying = mp.isPlaying)
                        updateNotification(queue.getOrNull(currentIndex)?.title ?: "")
                    }
                }
            }
            ACTION_NEXT -> {
                if (queue.size > 1) {
                    currentIndex = (currentIndex + 1) % queue.size
                    playCurrentTrack()
                }
            }
            ACTION_PREV -> {
                if (queue.size > 1) {
                    currentIndex = (currentIndex - 1 + queue.size) % queue.size
                    playCurrentTrack()
                }
            }
            ACTION_SEEK -> {
                val target = intent.getIntExtra(EXTRA_SEEK_MS, 0)
                player?.runCatching { seekTo(target) }
                emitSnapshot(isPlaying = player?.isPlaying == true)
            }
            ACTION_PREVIEW -> {
                val uriStr = intent.getStringExtra(EXTRA_TRACK_URI) ?: return START_NOT_STICKY
                val title = intent.getStringExtra(EXTRA_TRACK_TITLE) ?: "Préécoute"
                val trackId = intent.getStringExtra(EXTRA_TRACK_ID) ?: uriStr
                isAlarmPlayback = false
                activePlaylistId = null
                activePlaylistName = "Préécoute"
                stopEpochMillis = null
                queue = listOf(AudioTrackEntry(trackId = trackId, uriString = uriStr, title = title))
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
                isAlarmPlayback = true
                activePlaylistId = playlist.id
                activePlaylistName = playlist.name
                currentMode = playlist.mode
                loopUntilStop = playlist.loopUntilStop || playlist.mode == PlaybackMode.LOOP
                stopEpochMillis = playlist.stopEpochMillis?.takeIf { it > System.currentTimeMillis() }
                queue = if (playlist.mode == PlaybackMode.SHUFFLE) {
                    playlist.tracks.shuffled()
                } else {
                    playlist.tracks
                }
                currentIndex = 0
                wakeLock?.let {
                    if (!it.isHeld) it.acquire(4 * 60 * 60 * 1000L)
                }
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

        updateNotification(entry.title)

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
            emitSnapshot(isPlaying = true)
            progressHandler.removeCallbacks(progressRunnable)
            progressHandler.post(progressRunnable)
        }.onFailure {
            advanceQueue()
        }
    }

    private fun advanceQueue() {
        val stopAt = stopEpochMillis
        if (isAlarmPlayback && stopAt != null && System.currentTimeMillis() >= stopAt) {
            stopPlaybackAndSelf()
            return
        }
        if (queue.isEmpty()) {
            stopPlaybackAndSelf()
            return
        }
        if (!isAlarmPlayback) {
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

    private fun emitSnapshot(isPlaying: Boolean) {
        val entry = queue.getOrNull(currentIndex) ?: return
        val pos = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
        val dur = runCatching { player?.duration?.toLong()?.coerceAtLeast(0L) ?: entry.durationMs }.getOrDefault(entry.durationMs)
        _playbackState.value = PlaybackSnapshot(
            isActive = true,
            isPlaying = isPlaying,
            isAlarm = isAlarmPlayback,
            playlistId = activePlaylistId,
            playlistName = activePlaylistName,
            entryId = entry.entryId,
            trackId = entry.trackId,
            trackTitle = entry.title,
            queueSize = queue.size,
            queueIndex = currentIndex,
            positionMs = pos,
            durationMs = dur,
            stopEpochMillis = stopEpochMillis
        )
    }

    private fun stopPlaybackAndSelf() {
        progressHandler.removeCallbacks(progressRunnable)
        releasePlayer()
        _playbackState.value = PlaybackSnapshot()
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

    private fun updateNotification(trackTitle: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(trackTitle))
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
        val pauseIntent = Intent(this, MusicPlaybackService::class.java).apply { action = ACTION_TOGGLE_PAUSE }
        val pausePi = PendingIntent.getService(
            this, 2, pauseIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isPlayingNow = runCatching { player?.isPlaying == true }.getOrDefault(false)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(activePlaylistName)
            .setContentText(trackTitle)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(openPi)
            .setOngoing(true)
            .addAction(
                if (isPlayingNow) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlayingNow) "Pause" else "Lecture",
                pausePi
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Arrêter", stopPi)
            .build()
    }

    override fun onDestroy() {
        progressHandler.removeCallbacks(progressRunnable)
        releasePlayer()
        _playbackState.value = PlaybackSnapshot()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

package com.temporeveil.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object AlarmScheduler {
    const val ACTION_START = "com.temporeveil.app.ACTION_START_PLAYLIST"
    const val ACTION_STOP = "com.temporeveil.app.ACTION_STOP_PLAYLIST"
    const val EXTRA_PLAYLIST_ID = "extra_playlist_id"

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedulePlaylist(context: Context, playlist: ScheduledPlaylist) {
        cancelPlaylist(context, playlist.id)
        if (!playlist.enabled || playlist.tracks.isEmpty()) return

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val exactAllowed = canScheduleExact(context)

        if (playlist.startEpochMillis > now) {
            val startPi = buildPendingIntent(
                context,
                playlist.id,
                ACTION_START,
                playlist.id.hashCode() * 10 + 1
            )
            scheduleSafe(am, playlist.startEpochMillis, startPi, exactAllowed)
        }

        val stopAt = playlist.stopEpochMillis
        if (stopAt != null && stopAt > now && stopAt > playlist.startEpochMillis) {
            val stopPi = buildPendingIntent(
                context,
                playlist.id,
                ACTION_STOP,
                playlist.id.hashCode() * 10 + 2
            )
            scheduleSafe(am, stopAt, stopPi, exactAllowed)
        }
    }

    private fun scheduleSafe(
        am: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent,
        exactAllowed: Boolean
    ) {
        runCatching {
            if (exactAllowed) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        }
    }

    fun cancelPlaylist(context: Context, playlistId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(buildPendingIntent(context, playlistId, ACTION_START, playlistId.hashCode() * 10 + 1))
        am.cancel(buildPendingIntent(context, playlistId, ACTION_STOP, playlistId.hashCode() * 10 + 2))
    }

    fun rescheduleAll(context: Context) {
        PlaylistStorage.loadPlaylists(context).forEach { schedulePlaylist(context, it) }
    }

    private fun buildPendingIntent(
        context: Context,
        playlistId: String,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, MusicAlarmReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_PLAYLIST_ID, playlistId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

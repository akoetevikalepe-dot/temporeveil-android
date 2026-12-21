package com.temporeveil.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class MusicAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val playlistId = intent.getStringExtra(AlarmScheduler.EXTRA_PLAYLIST_ID) ?: return
        when (intent.action) {
            AlarmScheduler.ACTION_START -> {
                val svc = Intent(context, MusicPlaybackService::class.java).apply {
                    action = MusicPlaybackService.ACTION_PLAY_ALARM
                    putExtra(AlarmScheduler.EXTRA_PLAYLIST_ID, playlistId)
                }
                ContextCompat.startForegroundService(context, svc)
            }
            AlarmScheduler.ACTION_STOP -> {
                val svc = Intent(context, MusicPlaybackService::class.java).apply {
                    action = MusicPlaybackService.ACTION_STOP
                }
                context.startService(svc)
            }
        }
    }
}

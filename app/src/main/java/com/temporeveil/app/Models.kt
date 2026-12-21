package com.temporeveil.app

import java.util.UUID

enum class PlaybackMode(val label: String, val shortLabel: String) {
    SEQUENTIAL("Dans l'ordre", "Ordre"),
    SHUFFLE("Aléatoire", "Aléatoire"),
    LOOP("En boucle", "Boucle")
}

data class LibraryTrack(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val title: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val addedAt: Long = System.currentTimeMillis()
)

data class AudioTrackEntry(
    val entryId: String = UUID.randomUUID().toString(),
    val trackId: String = UUID.randomUUID().toString(),
    val uriString: String,
    val title: String,
    val durationMs: Long = 0L
)

data class ScheduledPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val tracks: List<AudioTrackEntry> = emptyList(),
    val mode: PlaybackMode = PlaybackMode.LOOP,
    val loopUntilStop: Boolean = true,
    val enabled: Boolean = true,
    val startEpochMillis: Long,
    val stopEpochMillis: Long? = null
)

data class PlaybackSnapshot(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val isAlarm: Boolean = false,
    val playlistId: String? = null,
    val playlistName: String = "",
    val entryId: String? = null,
    val trackId: String? = null,
    val trackTitle: String = "",
    val queueSize: Int = 0,
    val queueIndex: Int = 0,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val stopEpochMillis: Long? = null
)

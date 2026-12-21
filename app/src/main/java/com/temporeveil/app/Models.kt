package com.temporeveil.app

import java.util.UUID

enum class PlaybackMode(val label: String) {
    SEQUENTIAL("Dans l'ordre"),
    SHUFFLE("Aléatoire"),
    LOOP("En boucle")
}

data class AudioTrackEntry(
    val entryId: String = UUID.randomUUID().toString(),
    val uriString: String,
    val title: String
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

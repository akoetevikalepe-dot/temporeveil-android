package com.temporeveil.app

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

object PlaylistStorage {
    private const val PREFS_NAME = "temporeveil_prefs"
    private const val KEY_PLAYLISTS = "playlists_json_v2"
    private const val KEY_LIBRARY = "library_tracks_json_v2"
    private val gson = Gson()

    fun loadPlaylists(context: Context): List<ScheduledPlaylist> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ScheduledPlaylist>>() {}.type
            gson.fromJson<List<ScheduledPlaylist>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun savePlaylists(context: Context, playlists: List<ScheduledPlaylist>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PLAYLISTS, gson.toJson(playlists)).apply()
    }

    fun loadLibrary(context: Context): List<LibraryTrack> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LIBRARY, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<LibraryTrack>>() {}.type
            gson.fromJson<List<LibraryTrack>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun saveLibrary(context: Context, tracks: List<LibraryTrack>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LIBRARY, gson.toJson(tracks)).apply()
    }

    fun findById(context: Context, playlistId: String): ScheduledPlaylist? =
        loadPlaylists(context).firstOrNull { it.id == playlistId }
}

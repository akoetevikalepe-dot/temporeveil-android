package com.temporeveil.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFF59E0B),
                    onPrimary = Color(0xFF0F1115),
                    background = Color(0xFF0F1115),
                    surface = Color(0xFF171A21),
                    onBackground = Color(0xFFF3F4F6),
                    onSurface = Color(0xFFF3F4F6)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TempoReveilApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TempoReveilApp() {
    val context = LocalContext.current
    var playlists by remember {
        val loaded = PlaylistStorage.loadPlaylists(context)
        mutableStateOf(
            if (loaded.isEmpty()) listOf(
                ScheduledPlaylist(
                    name = "Réveil du matin",
                    startEpochMillis = System.currentTimeMillis() + 120_000L,
                    stopEpochMillis = System.currentTimeMillis() + 15 * 60_000L
                )
            ) else loaded
        )
    }
    var selectedId by remember { mutableStateOf(playlists.first().id) }
    var selectedTrackIndex by remember { mutableStateOf<Int?>(null) }

    val selected = playlists.firstOrNull { it.id == selectedId } ?: playlists.first()

    fun persist(updated: List<ScheduledPlaylist>) {
        playlists = updated
        PlaylistStorage.savePlaylists(context, updated)
        updated.forEach { AlarmScheduler.schedulePlaylist(context, it) }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed += Manifest.permission.READ_MEDIA_AUDIO
            needed += Manifest.permission.POST_NOTIFICATIONS
        } else {
            needed += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        permLauncher.launch(needed.toTypedArray())
    }

    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val added = uris.map { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            AudioTrackEntry(
                uriString = uri.toString(),
                title = queryFileName(context.contentResolver, uri)
            )
        }
        persist(playlists.map { pl ->
            if (pl.id == selected.id) pl.copy(tracks = pl.tracks + added) else pl
        })
    }

    val sdf = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F1115))
            .padding(16.dp)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("TempoRéveil", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                onClick = {
                    val stop = Intent(context, MusicPlaybackService::class.java).apply {
                        action = MusicPlaybackService.ACTION_STOP
                    }
                    context.startService(stop)
                }
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Arrêter")
            }
        }

        Spacer(Modifier.height(12.dp))

        // Boutons d'autorisations Android (Pixel 6a)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AlarmScheduler.canScheduleExact(context)) {
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                }) {
                    Text("Autoriser alarmes exactes", fontSize = 12.sp)
                }
            }
            val pm = context.getSystemService(PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                OutlinedButton(onClick = {
                    val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(i)
                }) {
                    Text("Exclure batterie", fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Carte de programmation exacte
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF171A21)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(selected.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("Début : ${sdf.format(Date(selected.startEpochMillis))}", color = Color(0xFFF59E0B))
                selected.stopEpochMillis?.let {
                    Text("Arrêt auto : ${sdf.format(Date(it))}", color = Color(0xFF9CA3AF))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaybackMode.values().forEach { mode ->
                        FilterChip(
                            selected = selected.mode == mode,
                            onClick = {
                                persist(playlists.map {
                                    if (it.id == selected.id) it.copy(mode = mode) else it
                                })
                            },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                        Icon(Icons.Default.LibraryMusic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ajouter des morceaux")
                    }
                    OutlinedButton(onClick = {
                        // Démo rapide : programmer dans 30 secondes
                        val start = System.currentTimeMillis() + 30_000L
                        val stop = start + 10 * 60_000L
                        persist(playlists.map {
                            if (it.id == selected.id) it.copy(startEpochMillis = start, stopEpochMillis = stop, enabled = true)
                            else it
                        })
                    }) {
                        Text("+30s")
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Text("Morceaux (${selected.tracks.size}) — doublons autorisés", fontSize = 13.sp, color = Color(0xFF9CA3AF))
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            itemsIndexed(selected.tracks, key = { _, item -> item.entryId }) { index, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171A21), RoundedCornerShape(12.dp))
                        .clickable { selectedTrackIndex = index }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${index + 1}.", color = Color(0xFFF59E0B), modifier = Modifier.width(28.dp))
                    Text(track.title, modifier = Modifier.weight(1f), maxLines = 1)
                    IconButton(onClick = {
                        if (index > 0) {
                            val m = selected.tracks.toMutableList()
                            Collections.swap(m, index, index - 1)
                            persist(playlists.map { if (it.id == selected.id) it.copy(tracks = m) else it })
                        }
                    }) { Icon(Icons.Default.ArrowUpward, contentDescription = "Monter") }
                    IconButton(onClick = {
                        if (index < selected.tracks.lastIndex) {
                            val m = selected.tracks.toMutableList()
                            Collections.swap(m, index, index + 1)
                            persist(playlists.map { if (it.id == selected.id) it.copy(tracks = m) else it })
                        }
                    }) { Icon(Icons.Default.ArrowDownward, contentDescription = "Descendre") }
                }
            }
        }
    }

    selectedTrackIndex?.let { idx ->
        val entry = selected.tracks.getOrNull(idx)
        if (entry != null) {
            AlertDialog(
                onDismissRequest = { selectedTrackIndex = null },
                title = { Text(entry.title) },
                text = { Text("Que souhaitez-vous faire avec ce morceau ?") },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val svc = Intent(context, MusicPlaybackService::class.java).apply {
                                action = MusicPlaybackService.ACTION_PREVIEW
                                putExtra(MusicPlaybackService.EXTRA_TRACK_URI, entry.uriString)
                                putExtra(MusicPlaybackService.EXTRA_TRACK_TITLE, entry.title)
                            }
                            ContextCompat.startForegroundService(context, svc)
                            selectedTrackIndex = null
                        }) { Text("Préécouter") }
                        TextButton(onClick = {
                            val copy = entry.copy(entryId = UUID.randomUUID().toString())
                            persist(playlists.map {
                                if (it.id == selected.id) it.copy(tracks = it.tracks + copy) else it
                            })
                            selectedTrackIndex = null
                        }) { Text("Dupliquer") }
                        TextButton(onClick = {
                            val m = selected.tracks.toMutableList().apply { removeAt(idx) }
                            persist(playlists.map { if (it.id == selected.id) it.copy(tracks = m) else it })
                            selectedTrackIndex = null
                        }) { Text("Retirer", color = Color(0xFFF43F5E)) }
                    }
                }
            )
        }
    }
}

private fun queryFileName(resolver: android.content.ContentResolver, uri: Uri): String {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) return c.getString(0) ?: "Audio"
    }
    return uri.lastPathSegment ?: "Audio"
}

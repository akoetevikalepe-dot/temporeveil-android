package com.temporeveil.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Collections
import java.util.UUID

enum class AppTab(val label: String) {
    ALARMS("Alarmes"),
    PLAYLISTS("Playlists"),
    AUDIO("Audio")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = TempoColors.Amber,
                    onPrimary = TempoColors.Background,
                    background = TempoColors.Background,
                    surface = TempoColors.Surface,
                    surfaceVariant = TempoColors.SurfaceElevated,
                    onBackground = TempoColors.TextPrimary,
                    onSurface = TempoColors.TextPrimary,
                    onSurfaceVariant = TempoColors.TextSecondary,
                    error = TempoColors.Rose
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = TempoColors.Background) {
                    TempoReveilApp()
                }
            }
        }
    }
}

@Composable
fun TempoReveilApp() {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf(AppTab.ALARMS) }

    var playlists by remember {
        val loaded = PlaylistStorage.loadPlaylists(context)
        mutableStateOf(
            if (loaded.isEmpty()) {
                val start = System.currentTimeMillis() + 10 * 60_000L
                listOf(
                    ScheduledPlaylist(
                        name = "Réveil du matin",
                        startEpochMillis = start,
                        stopEpochMillis = start + 15 * 60_000L,
                        mode = PlaybackMode.LOOP,
                        loopUntilStop = true,
                        enabled = true
                    )
                )
            } else loaded
        )
    }

    var libraryTracks by remember {
        mutableStateOf(PlaylistStorage.loadLibrary(context))
    }

    var selectedPlaylistId by remember { mutableStateOf(playlists.firstOrNull()?.id ?: "") }
    var targetAudioPlaylistId by remember { mutableStateOf(playlists.firstOrNull()?.id ?: "") }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<ScheduledPlaylist?>(null) }
    var selectedTrackEntryIndex by remember { mutableStateOf<Int?>(null) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var importIntoPlaylistId by remember { mutableStateOf<String?>(null) }

    // Horloge en direct (tick 250ms)
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(250L)
        }
    }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2800L)
            statusMessage = null
        }
    }

    val playback by MusicPlaybackService.playbackState.collectAsState()

    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId } ?: playlists.firstOrNull()

    LaunchedEffect(playlists) {
        if (playlists.isNotEmpty() && playlists.none { it.id == selectedPlaylistId }) {
            selectedPlaylistId = playlists.first().id
        }
        if (playlists.isNotEmpty() && playlists.none { it.id == targetAudioPlaylistId }) {
            targetAudioPlaylistId = playlists.first().id
        }
    }

    fun persistPlaylists(updated: List<ScheduledPlaylist>) {
        playlists = updated
        PlaylistStorage.savePlaylists(context, updated)
        updated.forEach { AlarmScheduler.schedulePlaylist(context, it) }
    }

    fun persistLibrary(updated: List<LibraryTrack>) {
        libraryTracks = updated
        PlaylistStorage.saveLibrary(context, updated)
    }

    fun stopServiceNow() {
        val stopIntent = Intent(context, MusicPlaybackService::class.java).apply {
            action = MusicPlaybackService.ACTION_STOP
        }
        context.startService(stopIntent)
        statusMessage = "Lecture arrêtée."
    }

    fun playPlaylistNow(playlist: ScheduledPlaylist) {
        if (playlist.tracks.isEmpty()) {
            statusMessage = "Ajoutez d'abord au moins un morceau audio."
            return
        }
        persistPlaylists(playlists)
        val svc = Intent(context, MusicPlaybackService::class.java).apply {
            action = MusicPlaybackService.ACTION_PLAY_ALARM
            putExtra(AlarmScheduler.EXTRA_PLAYLIST_ID, playlist.id)
        }
        ContextCompat.startForegroundService(context, svc)
    }

    fun previewTrack(trackId: String, uriString: String, title: String) {
        if (playback.isActive && !playback.isAlarm && playback.trackId == trackId) {
            val toggle = Intent(context, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_TOGGLE_PAUSE
            }
            context.startService(toggle)
            return
        }
        val svc = Intent(context, MusicPlaybackService::class.java).apply {
            action = MusicPlaybackService.ACTION_PREVIEW
            putExtra(MusicPlaybackService.EXTRA_TRACK_ID, trackId)
            putExtra(MusicPlaybackService.EXTRA_TRACK_URI, uriString)
            putExtra(MusicPlaybackService.EXTRA_TRACK_TITLE, title)
        }
        ContextCompat.startForegroundService(context, svc)
    }

    fun quickSchedulePlus30s(playlist: ScheduledPlaylist) {
        val start = System.currentTimeMillis() + 30_000L
        val stop = start + 10 * 60_000L
        persistPlaylists(
            playlists.map {
                if (it.id == playlist.id) {
                    it.copy(startEpochMillis = start, stopEpochMillis = stop, enabled = true)
                } else it
            }
        )
        statusMessage = "Alarme programmée dans 30 secondes."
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
        val imported = uris.map { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val meta = queryFileMeta(context.contentResolver, uri)
            LibraryTrack(
                uriString = uri.toString(),
                title = meta.first,
                sizeBytes = meta.second
            )
        }
        persistLibrary(imported + libraryTracks)
        val targetId = importIntoPlaylistId
        if (targetId != null) {
            val entries = imported.map {
                AudioTrackEntry(
                    trackId = it.id,
                    uriString = it.uriString,
                    title = it.title,
                    durationMs = it.durationMs
                )
            }
            persistPlaylists(
                playlists.map { pl ->
                    if (pl.id == targetId) pl.copy(tracks = pl.tracks + entries) else pl
                }
            )
        }
        importIntoPlaylistId = null
        statusMessage = "${imported.size} fichier(s) audio importé(s)."
    }

    val nextAlarm = remember(playlists, nowMillis) {
        playlists
            .filter { it.enabled && it.startEpochMillis > nowMillis }
            .minByOrNull { it.startEpochMillis }
    }

    val pm = remember { context.getSystemService(PowerManager::class.java) }
    val exactAlarmMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AlarmScheduler.canScheduleExact(context)
    val batteryRestricted = !pm.isIgnoringBatteryOptimizations(context.packageName)

    Scaffold(
        containerColor = TempoColors.Background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TempoColors.Background)
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "TempoRéveil",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = TempoColors.TextPrimary
                )
                if (playback.isActive) {
                    Button(
                        onClick = { stopServiceNow() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TempoColors.Rose,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Arrêter", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = {
                            editingPlaylist = null
                            showScheduleDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TempoColors.Amber,
                            contentColor = TempoColors.Background
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nouvelle alarme", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        bottomBar = {
            Column {
                if (playback.isActive) {
                    ActivePlaybackDock(
                        snapshot = playback,
                        onTogglePause = {
                            context.startService(
                                Intent(context, MusicPlaybackService::class.java).apply {
                                    action = MusicPlaybackService.ACTION_TOGGLE_PAUSE
                                }
                            )
                        },
                        onPrev = {
                            context.startService(
                                Intent(context, MusicPlaybackService::class.java).apply {
                                    action = MusicPlaybackService.ACTION_PREV
                                }
                            )
                        },
                        onNext = {
                            context.startService(
                                Intent(context, MusicPlaybackService::class.java).apply {
                                    action = MusicPlaybackService.ACTION_NEXT
                                }
                            )
                        },
                        onStop = { stopServiceNow() }
                    )
                }

                NavigationBar(
                    containerColor = TempoColors.Surface,
                    tonalElevation = 0.dp
                ) {
                    val icons = mapOf(
                        AppTab.ALARMS to Icons.Default.Alarm,
                        AppTab.PLAYLISTS to Icons.Default.QueueMusic,
                        AppTab.AUDIO to Icons.Default.LibraryMusic
                    )
                    AppTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = { Icon(icons[tab] ?: Icons.Default.Alarm, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = TempoColors.Amber,
                                selectedTextColor = TempoColors.Amber,
                                unselectedIconColor = TempoColors.TextSecondary,
                                unselectedTextColor = TempoColors.TextSecondary,
                                indicatorColor = TempoColors.AmberSoft
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (activeTab) {
                AppTab.ALARMS -> AlarmsTabScreen(
                    nowMillis = nowMillis,
                    nextAlarm = nextAlarm,
                    playlists = playlists,
                    playback = playback,
                    exactAlarmMissing = exactAlarmMissing,
                    batteryRestricted = batteryRestricted,
                    onRequestExactAlarm = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                        }
                    },
                    onRequestBatteryUnrestricted = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    },
                    onCreateNew = {
                        editingPlaylist = null
                        showScheduleDialog = true
                    },
                    onEditPlaylistSchedule = { pl ->
                        editingPlaylist = pl
                        showScheduleDialog = true
                    },
                    onTogglePlaylistEnabled = { pl ->
                        persistPlaylists(
                            playlists.map { if (it.id == pl.id) it.copy(enabled = !it.enabled) else it }
                        )
                    },
                    onQuickPlus30s = { pl -> quickSchedulePlus30s(pl) },
                    onOpenPlaylist = { pl ->
                        selectedPlaylistId = pl.id
                        activeTab = AppTab.PLAYLISTS
                    },
                    onStopPlayback = { stopServiceNow() }
                )

                AppTab.PLAYLISTS -> PlaylistsTabScreen(
                    playlists = playlists,
                    selectedPlaylist = selectedPlaylist,
                    libraryTracks = libraryTracks,
                    playback = playback,
                    showLibraryPicker = showLibraryPicker,
                    onSelectPlaylist = { selectedPlaylistId = it },
                    onCreateNew = {
                        editingPlaylist = null
                        showScheduleDialog = true
                    },
                    onEditSchedule = { pl ->
                        editingPlaylist = pl
                        showScheduleDialog = true
                    },
                    onDeletePlaylist = { pl ->
                        if (playback.playlistId == pl.id) stopServiceNow()
                        AlarmScheduler.cancelPlaylist(context, pl.id)
                        persistPlaylists(playlists.filterNot { it.id == pl.id })
                        statusMessage = "Playlist supprimée."
                    },
                    onToggleEnabled = { pl ->
                        persistPlaylists(
                            playlists.map { if (it.id == pl.id) it.copy(enabled = !it.enabled) else it }
                        )
                    },
                    onChangeMode = { pl, mode ->
                        persistPlaylists(
                            playlists.map {
                                if (it.id == pl.id) {
                                    it.copy(
                                        mode = mode,
                                        loopUntilStop = if (mode == PlaybackMode.LOOP) true else it.loopUntilStop
                                    )
                                } else it
                            }
                        )
                    },
                    onToggleLoopUntilStop = { pl ->
                        persistPlaylists(
                            playlists.map {
                                if (it.id == pl.id) it.copy(loopUntilStop = !it.loopUntilStop) else it
                            }
                        )
                    },
                    onQuickPlus30s = { pl -> quickSchedulePlus30s(pl) },
                    onPlayNow = { pl -> playPlaylistNow(pl) },
                    onStopNow = { stopServiceNow() },
                    onPickAudioFiles = { plId ->
                        importIntoPlaylistId = plId
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    onToggleLibraryPicker = { showLibraryPicker = !showLibraryPicker },
                    onAddFromLibrary = { pl, lib ->
                        val entry = AudioTrackEntry(
                            trackId = lib.id,
                            uriString = lib.uriString,
                            title = lib.title,
                            durationMs = lib.durationMs
                        )
                        persistPlaylists(
                            playlists.map { if (it.id == pl.id) it.copy(tracks = it.tracks + entry) else it }
                        )
                        statusMessage = "Morceau ajouté (doublon autorisé)."
                    },
                    onReorderTracks = { pl, newOrder ->
                        persistPlaylists(
                            playlists.map { if (it.id == pl.id) it.copy(tracks = newOrder) else it }
                        )
                    },
                    onSelectTrack = { index -> selectedTrackEntryIndex = index }
                )

                AppTab.AUDIO -> AudioLibraryTabScreen(
                    libraryTracks = libraryTracks,
                    playlists = playlists,
                    targetPlaylistId = targetAudioPlaylistId,
                    playback = playback,
                    onChangeTargetPlaylist = { targetAudioPlaylistId = it },
                    onImportFiles = {
                        importIntoPlaylistId = null
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    onPreviewTrack = { lib -> previewTrack(lib.id, lib.uriString, lib.title) },
                    onAddToPlaylist = { lib, plId ->
                        val entry = AudioTrackEntry(
                            trackId = lib.id,
                            uriString = lib.uriString,
                            title = lib.title,
                            durationMs = lib.durationMs
                        )
                        persistPlaylists(
                            playlists.map { if (it.id == plId) it.copy(tracks = it.tracks + entry) else it }
                        )
                        statusMessage = "Ajouté à la playlist."
                    },
                    onDeleteTrack = { lib ->
                        persistLibrary(libraryTracks.filterNot { it.id == lib.id })
                        persistPlaylists(
                            playlists.map { pl ->
                                pl.copy(tracks = pl.tracks.filterNot { it.trackId == lib.id })
                            }
                        )
                        statusMessage = "Morceau supprimé."
                    }
                )
            }

            statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TempoColors.SurfaceElevated)
                        .border(1.dp, TempoColors.Border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(msg, fontSize = 13.sp, color = TempoColors.TextPrimary)
                }
            }
        }
    }

    if (showScheduleDialog) {
        ScheduleEditorDialog(
            initial = editingPlaylist,
            onDismiss = { showScheduleDialog = false },
            onSave = { name, enabled, startMillis, stopMillis, mode, loopUntilStop ->
                val target = editingPlaylist
                if (target != null) {
                    persistPlaylists(
                        playlists.map {
                            if (it.id == target.id) {
                                it.copy(
                                    name = name,
                                    enabled = enabled,
                                    startEpochMillis = startMillis,
                                    stopEpochMillis = stopMillis,
                                    mode = mode,
                                    loopUntilStop = loopUntilStop
                                )
                            } else it
                        }
                    )
                    statusMessage = "Horaire mis à jour."
                } else {
                    val created = ScheduledPlaylist(
                        name = name,
                        enabled = enabled,
                        startEpochMillis = startMillis,
                        stopEpochMillis = stopMillis,
                        mode = mode,
                        loopUntilStop = loopUntilStop
                    )
                    persistPlaylists(listOf(created) + playlists)
                    selectedPlaylistId = created.id
                    activeTab = AppTab.PLAYLISTS
                    statusMessage = "Nouvelle playlist programmée."
                }
                showScheduleDialog = false
            }
        )
    }

    val trackIdx = selectedTrackEntryIndex
    if (trackIdx != null && selectedPlaylist != null) {
        val entry = selectedPlaylist.tracks.getOrNull(trackIdx)
        if (entry != null) {
            val dupCount = selectedPlaylist.tracks.count { it.trackId == entry.trackId }
            val isPrevPlaying = playback.isActive && !playback.isAlarm && playback.trackId == entry.trackId && playback.isPlaying
            TrackActionDialog(
                entry = entry,
                index = trackIdx,
                totalCount = selectedPlaylist.tracks.size,
                duplicateCount = dupCount,
                isPreviewPlaying = isPrevPlaying,
                onDismiss = { selectedTrackEntryIndex = null },
                onPreview = { previewTrack(entry.trackId, entry.uriString, entry.title) },
                onMoveTo = { newIdx ->
                    val list = selectedPlaylist.tracks.toMutableList()
                    val item = list.removeAt(trackIdx)
                    list.add(newIdx.coerceIn(0, list.size), item)
                    persistPlaylists(
                        playlists.map { if (it.id == selectedPlaylist.id) it.copy(tracks = list) else it }
                    )
                },
                onDuplicate = {
                    val copy = entry.copy(entryId = UUID.randomUUID().toString())
                    persistPlaylists(
                        playlists.map {
                            if (it.id == selectedPlaylist.id) it.copy(tracks = it.tracks + copy) else it
                        }
                    )
                    statusMessage = "Morceau dupliqué à la fin de la playlist."
                },
                onRemove = {
                    val list = selectedPlaylist.tracks.toMutableList().apply { removeAt(trackIdx) }
                    persistPlaylists(
                        playlists.map { if (it.id == selectedPlaylist.id) it.copy(tracks = list) else it }
                    )
                    statusMessage = "Morceau retiré."
                }
            )
        }
    }
}

@Composable
private fun AlarmsTabScreen(
    nowMillis: Long,
    nextAlarm: ScheduledPlaylist?,
    playlists: List<ScheduledPlaylist>,
    playback: PlaybackSnapshot,
    exactAlarmMissing: Boolean,
    batteryRestricted: Boolean,
    onRequestExactAlarm: () -> Unit,
    onRequestBatteryUnrestricted: () -> Unit,
    onCreateNew: () -> Unit,
    onEditPlaylistSchedule: (ScheduledPlaylist) -> Unit,
    onTogglePlaylistEnabled: (ScheduledPlaylist) -> Unit,
    onQuickPlus30s: (ScheduledPlaylist) -> Unit,
    onOpenPlaylist: (ScheduledPlaylist) -> Unit,
    onStopPlayback: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Grande horloge en direct
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(TempoColors.Surface)
                    .border(1.dp, TempoColors.Border, RoundedCornerShape(24.dp))
                    .padding(20.dp)
            ) {
                Text(
                    TimeFormatters.formatFullDate(nowMillis),
                    fontSize = 13.sp,
                    color = TempoColors.TextSecondary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    TimeFormatters.formatClock(nowMillis),
                    fontSize = 48.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = TempoColors.TextPrimary
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = TempoColors.Border
                )

                when {
                    playback.isActive && playback.isAlarm -> {
                        Text("Alarme musicale en cours", fontSize = 12.sp, color = TempoColors.Amber, fontWeight = FontWeight.Medium)
                        Text(playback.playlistName, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = TempoColors.TextPrimary)
                        Text(
                            buildString {
                                append(playback.trackTitle)
                                playback.stopEpochMillis?.let { stopAt ->
                                    append(" · Arrêt dans ${TimeFormatters.formatCountdown(stopAt - nowMillis)}")
                                }
                            },
                            fontSize = 13.sp,
                            color = TempoColors.TextSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onStopPlayback,
                            colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Rose, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Arrêter l'alarme", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    nextAlarm != null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Prochain déclenchement", fontSize = 12.sp, color = TempoColors.Amber)
                                Text(
                                    nextAlarm.name,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TempoColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    buildString {
                                        append("${TimeFormatters.formatDateLabel(nextAlarm.startEpochMillis)} à ${TimeFormatters.formatClock(nextAlarm.startEpochMillis)}")
                                        nextAlarm.stopEpochMillis?.let {
                                            append(" · Arrêt ${TimeFormatters.formatClock(it)}")
                                        }
                                    },
                                    fontSize = 12.sp,
                                    color = TempoColors.TextSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Dans", fontSize = 11.sp, color = TempoColors.TextSecondary)
                                Text(
                                    TimeFormatters.formatCountdown(nextAlarm.startEpochMillis - nowMillis),
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = TempoColors.Amber
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onEditPlaylistSchedule(nextAlarm) }) {
                                Text("Modifier l'horaire", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { onQuickPlus30s(nextAlarm) }) {
                                Text("+30s", fontSize = 12.sp)
                            }
                        }
                    }
                    else -> {
                        Text("Aucune alarme à venir", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = TempoColors.TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Programmez une date et une heure exacte à la seconde près pour lancer votre playlist.",
                            fontSize = 13.sp,
                            color = TempoColors.TextSecondary
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onCreateNew,
                            colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Amber, contentColor = TempoColors.Background),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Programmer une playlist", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Encart autorisations Pixel 6a (masqué dès que tout est accordé)
        if (exactAlarmMissing || batteryRestricted) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TempoColors.AmberSoft)
                        .border(1.dp, TempoColors.Amber.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Autorisations recommandées sur Pixel 6a",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TempoColors.Amber
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (exactAlarmMissing) {
                            OutlinedButton(onClick = onRequestExactAlarm) {
                                Text("Alarmes exactes", fontSize = 12.sp)
                            }
                        }
                        if (batteryRestricted) {
                            OutlinedButton(onClick = onRequestBatteryUnrestricted) {
                                Text("Batterie non restreinte", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // En-tête de la liste des alarmes / playlists
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Playlists programmées (${playlists.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TempoColors.TextPrimary
                )
                TextButton(onClick = onCreateNew) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ajouter", fontSize = 13.sp)
                }
            }
        }

        itemsIndexed(playlists, key = { _, p -> p.id }) { _, pl ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(TempoColors.Surface)
                    .border(1.dp, TempoColors.Border, RoundedCornerShape(18.dp))
                    .clickable { onOpenPlaylist(pl) }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            TimeFormatters.formatClock(pl.startEpochMillis),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (pl.enabled) TempoColors.TextPrimary else TempoColors.TextMuted
                        )
                        Text(
                            pl.name,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = TempoColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            buildString {
                                append(TimeFormatters.formatDateLabel(pl.startEpochMillis))
                                pl.stopEpochMillis?.let { append(" → ${TimeFormatters.formatClock(it)}") }
                                append(" · ${pl.tracks.size} morceau(x) · ${pl.mode.shortLabel}")
                            },
                            fontSize = 12.sp,
                            color = TempoColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = pl.enabled,
                        onCheckedChange = { onTogglePlaylistEnabled(pl) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TempoColors.Background,
                            checkedTrackColor = TempoColors.Amber
                        )
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { onEditPlaylistSchedule(pl) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Modifier l'horaire", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { onQuickPlus30s(pl) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("+30s", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTabScreen(
    playlists: List<ScheduledPlaylist>,
    selectedPlaylist: ScheduledPlaylist?,
    libraryTracks: List<LibraryTrack>,
    playback: PlaybackSnapshot,
    showLibraryPicker: Boolean,
    onSelectPlaylist: (String) -> Unit,
    onCreateNew: () -> Unit,
    onEditSchedule: (ScheduledPlaylist) -> Unit,
    onDeletePlaylist: (ScheduledPlaylist) -> Unit,
    onToggleEnabled: (ScheduledPlaylist) -> Unit,
    onChangeMode: (ScheduledPlaylist, PlaybackMode) -> Unit,
    onToggleLoopUntilStop: (ScheduledPlaylist) -> Unit,
    onQuickPlus30s: (ScheduledPlaylist) -> Unit,
    onPlayNow: (ScheduledPlaylist) -> Unit,
    onStopNow: () -> Unit,
    onPickAudioFiles: (String) -> Unit,
    onToggleLibraryPicker: () -> Unit,
    onAddFromLibrary: (ScheduledPlaylist, LibraryTrack) -> Unit,
    onReorderTracks: (ScheduledPlaylist, List<AudioTrackEntry>) -> Unit,
    onSelectTrack: (Int) -> Unit
) {
    if (selectedPlaylist == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Aucune playlist créée", fontSize = 16.sp, color = TempoColors.TextSecondary)
                Button(onClick = onCreateNew) {
                    Text("Créer une playlist")
                }
            }
        }
        return
    }

    val isThisPlaying = playback.isActive && playback.isAlarm && playback.playlistId == selectedPlaylist.id
    val duplicateCounts = remember(selectedPlaylist.tracks) {
        selectedPlaylist.tracks.groupingBy { it.trackId }.eachCount()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Sélecteur horizontal entre toutes les playlists
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                playlists.forEach { pl ->
                    val selected = pl.id == selectedPlaylist.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPlaylist(pl.id) },
                        label = { Text(pl.name, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TempoColors.Amber,
                            selectedLabelColor = TempoColors.Background
                        )
                    )
                }
                AssistChip(
                    onClick = onCreateNew,
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Nouvelle") }
                )
            }
        }

        // Carte de contrôle de la playlist
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(TempoColors.Surface)
                    .border(1.dp, TempoColors.Border, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(selectedPlaylist.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TempoColors.TextPrimary)
                        Text(
                            buildString {
                                append("${TimeFormatters.formatDateLabel(selectedPlaylist.startEpochMillis)} · ${TimeFormatters.formatClock(selectedPlaylist.startEpochMillis)}")
                                selectedPlaylist.stopEpochMillis?.let { append(" → ${TimeFormatters.formatClock(it)}") }
                                append(" · ${selectedPlaylist.tracks.size} morceau(x)")
                            },
                            fontSize = 12.sp,
                            color = TempoColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = selectedPlaylist.enabled,
                        onCheckedChange = { onToggleEnabled(selectedPlaylist) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TempoColors.Background,
                            checkedTrackColor = TempoColors.Amber
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isThisPlaying) {
                        Button(
                            onClick = onStopNow,
                            colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Rose, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Arrêter")
                        }
                    } else {
                        Button(
                            onClick = { onPlayNow(selectedPlaylist) },
                            enabled = selectedPlaylist.tracks.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Amber, contentColor = TempoColors.Background),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lancer")
                        }
                    }
                    FilledTonalButton(onClick = { onEditSchedule(selectedPlaylist) }) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Horaire", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { onQuickPlus30s(selectedPlaylist) }) {
                        Text("+30s", fontSize = 12.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { onDeletePlaylist(selectedPlaylist) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = TempoColors.TextSecondary)
                    }
                }

                HorizontalDivider(color = TempoColors.Border)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    PlaybackMode.entries.forEach { m ->
                        FilterChip(
                            selected = selectedPlaylist.mode == m,
                            onClick = { onChangeMode(selectedPlaylist, m) },
                            label = { Text(m.label, fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TempoColors.Amber,
                                selectedLabelColor = TempoColors.Background
                            )
                        )
                    }
                }

                if (selectedPlaylist.mode != PlaybackMode.LOOP && selectedPlaylist.stopEpochMillis != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onToggleLoopUntilStop(selectedPlaylist) }
                    ) {
                        Checkbox(
                            checked = selectedPlaylist.loopUntilStop,
                            onCheckedChange = { onToggleLoopUntilStop(selectedPlaylist) },
                            colors = CheckboxDefaults.colors(checkedColor = TempoColors.Amber)
                        )
                        Text("Répéter jusqu'à l'heure d'arrêt", fontSize = 12.sp, color = TempoColors.TextSecondary)
                    }
                }
            }
        }

        // Boutons d'ajout de morceaux
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onPickAudioFiles(selectedPlaylist.id) },
                    colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Amber, contentColor = TempoColors.Background),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ajouter des fichiers", fontSize = 13.sp, maxLines = 1)
                }
                if (libraryTracks.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = onToggleLibraryPicker,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Depuis Audio", fontSize = 12.sp)
                    }
                }
            }
        }

        // Sélecteur rapide depuis la bibliothèque (doublons autorisés)
        if (showLibraryPicker && libraryTracks.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(TempoColors.Surface)
                        .border(1.dp, TempoColors.Border, RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Appuyez pour ajouter (doublons autorisés)", fontSize = 12.sp, color = TempoColors.TextSecondary)
                        TextButton(onClick = onToggleLibraryPicker) { Text("Fermer", fontSize = 12.sp) }
                    }
                    libraryTracks.forEach { lib ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onAddFromLibrary(selectedPlaylist, lib) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(lib.title, fontSize = 13.sp, color = TempoColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("+ Ajouter", fontSize = 12.sp, color = TempoColors.Amber, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }

        // Liste des morceaux réorganisable
        item {
            Text(
                "Ordre de passage — appui long pour déplacer ou flèches ↑/↓",
                fontSize = 12.sp,
                color = TempoColors.TextSecondary
            )
        }

        if (selectedPlaylist.tracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TempoColors.Surface)
                        .border(1.dp, TempoColors.Border, RoundedCornerShape(18.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Aucun morceau dans cette playlist", fontWeight = FontWeight.SemiBold, color = TempoColors.TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Utilisez « Ajouter des fichiers » pour choisir vos morceaux audio locaux sur votre Pixel 6a.",
                        fontSize = 13.sp,
                        color = TempoColors.TextSecondary
                    )
                }
            }
        } else {
            itemsIndexed(selectedPlaylist.tracks, key = { _, e -> e.entryId }) { index, track ->
                val isCurrentPlaying = isThisPlaying && playback.entryId == track.entryId
                val dupCount = duplicateCounts[track.trackId] ?: 1

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isCurrentPlaying) TempoColors.AmberSoft else TempoColors.Surface)
                        .border(
                            1.dp,
                            if (isCurrentPlaying) TempoColors.Amber.copy(alpha = 0.45f) else TempoColors.Border,
                            RoundedCornerShape(14.dp)
                        )
                        .pointerInput(selectedPlaylist.tracks, index) {
                            var dragAccumulator = 0f
                            detectDragGesturesAfterLongPress(
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragAccumulator += dragAmount.y
                                    val threshold = 64f
                                    if (dragAccumulator > threshold && index < selectedPlaylist.tracks.lastIndex) {
                                        val m = selectedPlaylist.tracks.toMutableList()
                                        Collections.swap(m, index, index + 1)
                                        onReorderTracks(selectedPlaylist, m)
                                        dragAccumulator = 0f
                                    } else if (dragAccumulator < -threshold && index > 0) {
                                        val m = selectedPlaylist.tracks.toMutableList()
                                        Collections.swap(m, index, index - 1)
                                        onReorderTracks(selectedPlaylist, m)
                                        dragAccumulator = 0f
                                    }
                                }
                            )
                        }
                        .clickable { onSelectTrack(index) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.DragIndicator,
                        contentDescription = "Réorganiser",
                        tint = TempoColors.TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        (index + 1).toString().padStart(2, '0'),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = if (isCurrentPlaying) TempoColors.Amber else TempoColors.TextSecondary,
                        modifier = Modifier.width(26.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            track.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isCurrentPlaying) TempoColors.Amber else TempoColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (dupCount > 1) {
                            Text("Répété (${dupCount}×)", fontSize = 11.sp, color = TempoColors.TextSecondary)
                        }
                    }
                    IconButton(
                        onClick = {
                            if (index > 0) {
                                val m = selectedPlaylist.tracks.toMutableList()
                                Collections.swap(m, index, index - 1)
                                onReorderTracks(selectedPlaylist, m)
                            }
                        },
                        enabled = index > 0,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Monter", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            if (index < selectedPlaylist.tracks.lastIndex) {
                                val m = selectedPlaylist.tracks.toMutableList()
                                Collections.swap(m, index, index + 1)
                                onReorderTracks(selectedPlaylist, m)
                            }
                        },
                        enabled = index < selectedPlaylist.tracks.lastIndex,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.ArrowDownward, contentDescription = "Descendre", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioLibraryTabScreen(
    libraryTracks: List<LibraryTrack>,
    playlists: List<ScheduledPlaylist>,
    targetPlaylistId: String,
    playback: PlaybackSnapshot,
    onChangeTargetPlaylist: (String) -> Unit,
    onImportFiles: () -> Unit,
    onPreviewTrack: (LibraryTrack) -> Unit,
    onAddToPlaylist: (LibraryTrack, String) -> Unit,
    onDeleteTrack: (LibraryTrack) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(TempoColors.Surface)
                    .border(1.dp, TempoColors.Border, RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Bibliothèque audio locale", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TempoColors.TextPrimary)
                Text(
                    "Importez vos morceaux MP3, M4A, WAV, FLAC ou OGG depuis le téléphone. Un même fichier peut être ajouté plusieurs fois dans une playlist.",
                    fontSize = 13.sp,
                    color = TempoColors.TextSecondary
                )
                Button(
                    onClick = onImportFiles,
                    colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Amber, contentColor = TempoColors.Background),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Importer des fichiers audio", fontWeight = FontWeight.SemiBold)
                }

                if (playlists.isNotEmpty()) {
                    Text("Ajouter vers la playlist :", fontSize = 12.sp, color = TempoColors.TextSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        playlists.forEach { pl ->
                            FilterChip(
                                selected = pl.id == targetPlaylistId,
                                onClick = { onChangeTargetPlaylist(pl.id) },
                                label = { Text(pl.name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TempoColors.Amber,
                                    selectedLabelColor = TempoColors.Background
                                )
                            )
                        }
                    }
                }
            }
        }

        if (libraryTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(TempoColors.Surface)
                        .border(1.dp, TempoColors.Border, RoundedCornerShape(18.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Aucun fichier importé", fontWeight = FontWeight.SemiBold, color = TempoColors.TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Appuyez sur « Importer des fichiers audio » pour choisir vos musiques depuis votre Pixel 6a.",
                        fontSize = 13.sp,
                        color = TempoColors.TextSecondary
                    )
                }
            }
        } else {
            itemsIndexed(libraryTracks, key = { _, t -> t.id }) { _, lib ->
                val isPreviewing = playback.isActive && !playback.isAlarm && playback.trackId == lib.id && playback.isPlaying
                val usageCount = playlists.sumOf { pl -> pl.tracks.count { it.trackId == lib.id } }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TempoColors.Surface)
                        .border(1.dp, TempoColors.Border, RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onPreviewTrack(lib) },
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isPreviewing) TempoColors.Amber else TempoColors.SurfaceElevated)
                    ) {
                        Icon(
                            if (isPreviewing) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Préécouter",
                            tint = if (isPreviewing) TempoColors.Background else TempoColors.TextPrimary
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(lib.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TempoColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(TimeFormatters.formatFileSize(lib.sizeBytes))
                                if (usageCount > 0) append(" · ${usageCount}× dans playlists")
                            },
                            fontSize = 11.sp,
                            color = TempoColors.TextSecondary
                        )
                    }
                    if (targetPlaylistId.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { onAddToPlaylist(lib, targetPlaylistId) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Ajouter", fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = { onDeleteTrack(lib) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = TempoColors.TextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePlaybackDock(
    snapshot: PlaybackSnapshot,
    onTogglePause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit
) {
    val progress = if (snapshot.durationMs > 0L) {
        (snapshot.positionMs.toFloat() / snapshot.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TempoColors.SurfaceElevated)
            .border(1.dp, TempoColors.Amber.copy(alpha = 0.25f))
    ) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = TempoColors.Amber,
            trackColor = TempoColors.Border
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (snapshot.isAlarm) "Alarme · ${snapshot.playlistName}" else "Préécoute",
                    fontSize = 11.sp,
                    color = TempoColors.Amber,
                    maxLines = 1
                )
                Text(
                    snapshot.trackTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TempoColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (snapshot.queueSize > 1) {
                IconButton(onClick = onPrev, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Précédent", tint = TempoColors.TextPrimary)
                }
            }
            IconButton(
                onClick = onTogglePause,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TempoColors.Amber)
            ) {
                Icon(
                    if (snapshot.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (snapshot.isPlaying) "Pause" else "Lecture",
                    tint = TempoColors.Background
                )
            }
            if (snapshot.queueSize > 1) {
                IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Suivant", tint = TempoColors.TextPrimary)
                }
            }
            Spacer(Modifier.width(6.dp))
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = TempoColors.Rose, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun queryFileMeta(resolver: android.content.ContentResolver, uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment ?: "Audio"
    var size = 0L
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0 && !c.isNull(nIdx)) name = c.getString(nIdx)
                if (sIdx >= 0 && !c.isNull(sIdx)) size = c.getLong(sIdx)
            }
        }
    }
    return name.substringBeforeLast('.').replace('_', ' ').ifBlank { name } to size
}

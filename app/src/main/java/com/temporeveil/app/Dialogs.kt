package com.temporeveil.app

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ScheduleEditorDialog(
    initial: ScheduledPlaylist?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        enabled: Boolean,
        startMillis: Long,
        stopMillis: Long?,
        mode: PlaybackMode,
        loopUntilStop: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()

    val defaultStart = remember(initial) {
        val ms = initial?.startEpochMillis ?: (System.currentTimeMillis() + 120_000L)
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
    }
    val defaultStop = remember(initial) {
        val ms = initial?.stopEpochMillis ?: ((initial?.startEpochMillis ?: (System.currentTimeMillis() + 120_000L)) + 15 * 60_000L)
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()
    }

    var name by remember(initial) { mutableStateOf(initial?.name ?: "Réveil musical") }
    var enabled by remember(initial) { mutableStateOf(initial?.enabled ?: true) }
    var hasStopTime by remember(initial) { mutableStateOf(initial?.stopEpochMillis != null || initial == null) }
    var mode by remember(initial) { mutableStateOf(initial?.mode ?: PlaybackMode.LOOP) }
    var loopUntilStop by remember(initial) { mutableStateOf(initial?.loopUntilStop ?: true) }

    var startDate by remember(initial) { mutableStateOf(defaultStart.toLocalDate()) }
    var startHour by remember(initial) { mutableStateOf(defaultStart.hour.toString().padStart(2, '0')) }
    var startMinute by remember(initial) { mutableStateOf(defaultStart.minute.toString().padStart(2, '0')) }
    var startSecond by remember(initial) { mutableStateOf(defaultStart.second.toString().padStart(2, '0')) }

    var stopDate by remember(initial) { mutableStateOf(defaultStop.toLocalDate()) }
    var stopHour by remember(initial) { mutableStateOf(defaultStop.hour.toString().padStart(2, '0')) }
    var stopMinute by remember(initial) { mutableStateOf(defaultStop.minute.toString().padStart(2, '0')) }
    var stopSecond by remember(initial) { mutableStateOf(defaultStop.second.toString().padStart(2, '0')) }

    var errorText by remember { mutableStateOf<String?>(null) }

    fun applyQuickOffset(offsetSeconds: Long, durationMinutes: Long) {
        val startDt = LocalDateTime.now().plusSeconds(offsetSeconds)
        val stopDt = startDt.plusMinutes(durationMinutes)
        startDate = startDt.toLocalDate()
        startHour = startDt.hour.toString().padStart(2, '0')
        startMinute = startDt.minute.toString().padStart(2, '0')
        startSecond = startDt.second.toString().padStart(2, '0')
        stopDate = stopDt.toLocalDate()
        stopHour = stopDt.hour.toString().padStart(2, '0')
        stopMinute = stopDt.minute.toString().padStart(2, '0')
        stopSecond = stopDt.second.toString().padStart(2, '0')
        hasStopTime = true
        enabled = true
        errorText = null
    }

    fun pickDate(current: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, year, month, day ->
                onPicked(LocalDate.of(year, month + 1, day))
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth
        ).show()
    }

    val dateDisplayFmt = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(TempoColors.Surface)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (initial != null) "Modifier la programmation" else "Nouvelle alarme musicale",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TempoColors.TextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer", tint = TempoColors.TextSecondary)
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nom de la playlist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TempoColors.Amber,
                    unfocusedBorderColor = TempoColors.Border,
                    focusedTextColor = TempoColors.TextPrimary,
                    unfocusedTextColor = TempoColors.TextPrimary
                )
            )

            // Bloc Démarrage exact
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(TempoColors.Background)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Démarrage exact", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TempoColors.TextPrimary)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TempoColors.Background,
                            checkedTrackColor = TempoColors.Amber
                        )
                    )
                }

                OutlinedButton(
                    onClick = { pickDate(startDate) { startDate = it; if (stopDate.isBefore(it)) stopDate = it } },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Date : ${startDate.format(dateDisplayFmt)}")
                }

                ExactTimeRow(
                    hour = startHour,
                    minute = startMinute,
                    second = startSecond,
                    onHourChange = { startHour = it },
                    onMinuteChange = { startMinute = it },
                    onSecondChange = { startSecond = it }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "+15s" to 15L,
                        "+30s" to 30L,
                        "+1m" to 60L,
                        "+5m" to 300L
                    ).forEach { (label, secs) ->
                        AssistChip(
                            onClick = { applyQuickOffset(secs, 10L) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Bloc Arrêt automatique
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(TempoColors.Background)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Arrêt automatique précis", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TempoColors.TextPrimary)
                    Switch(
                        checked = hasStopTime,
                        onCheckedChange = { hasStopTime = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TempoColors.Background,
                            checkedTrackColor = TempoColors.Amber
                        )
                    )
                }

                if (hasStopTime) {
                    OutlinedButton(
                        onClick = { pickDate(stopDate) { stopDate = it } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Date de fin : ${stopDate.format(dateDisplayFmt)}")
                    }
                    ExactTimeRow(
                        hour = stopHour,
                        minute = stopMinute,
                        second = stopSecond,
                        onHourChange = { stopHour = it },
                        onMinuteChange = { stopMinute = it },
                        onSecondChange = { stopSecond = it }
                    )
                }
            }

            // Mode de lecture
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mode de lecture", fontSize = 13.sp, color = TempoColors.TextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PlaybackMode.entries.forEach { m ->
                        val selected = mode == m
                        FilterChip(
                            selected = selected,
                            onClick = { mode = m },
                            label = { Text(m.shortLabel, fontSize = 12.sp) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TempoColors.Amber,
                                selectedLabelColor = TempoColors.Background
                            )
                        )
                    }
                }
                if (mode != PlaybackMode.LOOP && hasStopTime) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { loopUntilStop = !loopUntilStop }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = loopUntilStop,
                            onCheckedChange = { loopUntilStop = it },
                            colors = CheckboxDefaults.colors(checkedColor = TempoColors.Amber)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Répéter jusqu'à l'heure d'arrêt",
                            fontSize = 13.sp,
                            color = TempoColors.TextPrimary
                        )
                    }
                }
            }

            errorText?.let {
                Text(it, color = TempoColors.Rose, fontSize = 13.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Annuler", color = TempoColors.TextSecondary)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TempoColors.Amber,
                        contentColor = TempoColors.Background
                    ),
                    onClick = {
                        val sH = startHour.toIntOrNull()?.coerceIn(0, 23) ?: 0
                        val sM = startMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0
                        val sS = startSecond.toIntOrNull()?.coerceIn(0, 59) ?: 0
                        val startMillis = LocalDateTime.of(startDate, LocalTime.of(sH, sM, sS))
                            .atZone(zone)
                            .toInstant()
                            .toEpochMilli()

                        val stopMillis = if (hasStopTime) {
                            val eH = stopHour.toIntOrNull()?.coerceIn(0, 23) ?: 0
                            val eM = stopMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0
                            val eS = stopSecond.toIntOrNull()?.coerceIn(0, 59) ?: 0
                            LocalDateTime.of(stopDate, LocalTime.of(eH, eM, eS))
                                .atZone(zone)
                                .toInstant()
                                .toEpochMilli()
                        } else null

                        if (stopMillis != null && stopMillis <= startMillis) {
                            errorText = "L'heure d'arrêt doit être postérieure au démarrage."
                            return@Button
                        }

                        onSave(
                            name.trim().ifEmpty { "Ma playlist" },
                            enabled,
                            startMillis,
                            stopMillis,
                            mode,
                            if (mode == PlaybackMode.LOOP) true else loopUntilStop
                        )
                    }
                ) {
                    Text(if (initial != null) "Enregistrer" else "Créer", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ExactTimeRow(
    hour: String,
    minute: String,
    second: String,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit,
    onSecondChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TimeField("H", hour, onHourChange, Modifier.weight(1f))
        Text(":", fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = TempoColors.TextSecondary)
        TimeField("Min", minute, onMinuteChange, Modifier.weight(1f))
        Text(":", fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = TempoColors.TextSecondary)
        TimeField("Sec", second, onSecondChange, Modifier.weight(1f))
    }
}

@Composable
private fun TimeField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val digits = raw.filter { it.isDigit() }.take(2)
            onValueChange(digits)
        },
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = TempoColors.Amber,
            unfocusedBorderColor = TempoColors.Border,
            focusedTextColor = TempoColors.TextPrimary,
            unfocusedTextColor = TempoColors.TextPrimary
        )
    )
}

@Composable
fun TrackActionDialog(
    entry: AudioTrackEntry,
    index: Int,
    totalCount: Int,
    duplicateCount: Int,
    isPreviewPlaying: Boolean,
    onDismiss: () -> Unit,
    onPreview: () -> Unit,
    onMoveTo: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit
) {
    var targetPos by remember(index) { mutableStateOf((index + 1).toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(TempoColors.Surface)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = TempoColors.TextPrimary
                    )
                    Text(
                        buildString {
                            append("Position ${index + 1} sur $totalCount")
                            if (duplicateCount > 1) append(" · Présent ${duplicateCount}×")
                        },
                        fontSize = 12.sp,
                        color = TempoColors.TextSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Fermer", tint = TempoColors.TextSecondary)
                }
            }

            Button(
                onClick = onPreview,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TempoColors.Amber,
                    contentColor = TempoColors.Background
                )
            ) {
                Icon(
                    if (isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(if (isPreviewPlaying) "Pause préécoute" else "Préécouter ce morceau", fontWeight = FontWeight.SemiBold)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(TempoColors.Background)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Déplacer dans la playlist", fontSize = 12.sp, color = TempoColors.TextSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onMoveTo(0); onDismiss() },
                        enabled = index > 0,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) { Text("Début", fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { onMoveTo(index - 1); onDismiss() },
                        enabled = index > 0,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) { Text("Monter", fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { onMoveTo(index + 1); onDismiss() },
                        enabled = index < totalCount - 1,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) { Text("Descendre", fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = { onMoveTo(totalCount - 1); onDismiss() },
                        enabled = index < totalCount - 1,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(4.dp)
                    ) { Text("Fin", fontSize = 11.sp) }
                }

                if (totalCount > 1) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Position :", fontSize = 12.sp, color = TempoColors.TextSecondary)
                        OutlinedTextField(
                            value = targetPos,
                            onValueChange = { targetPos = it.filter { c -> c.isDigit() }.take(3) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(68.dp),
                            textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center)
                        )
                        FilledTonalButton(onClick = {
                            val parsed = targetPos.toIntOrNull() ?: return@FilledTonalButton
                            onMoveTo((parsed - 1).coerceIn(0, totalCount - 1))
                            onDismiss()
                        }) {
                            Text("Appliquer", fontSize = 12.sp)
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { onDuplicate(); onDismiss() },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Dupliquer ce morceau")
            }

            Button(
                onClick = { onRemove(); onDismiss() },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = TempoColors.RoseSoft,
                    contentColor = TempoColors.Rose
                )
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Retirer de la playlist")
            }
        }
    }
}

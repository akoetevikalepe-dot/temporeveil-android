package com.temporeveil.app

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TempoColors {
    val Background = Color(0xFF0F1115)
    val Surface = Color(0xFF171A21)
    val SurfaceElevated = Color(0xFF1F242E)
    val Border = Color(0x14FFFFFF)
    val Amber = Color(0xFFF59E0B)
    val AmberSoft = Color(0x26F59E0B)
    val Rose = Color(0xFFF43F5E)
    val RoseSoft = Color(0x24F43F5E)
    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val TextMuted = Color(0xFF6B7280)
}

object TimeFormatters {
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.FRANCE)
    private val fullDateFmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE)
    private val shortDateFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRANCE)

    fun formatClock(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(timeFmt)

    fun formatFullDate(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(fullDateFmt)
            .replaceFirstChar { it.uppercaseChar() }

    fun formatDateLabel(epochMillis: Long): String {
        val zone = ZoneId.systemDefault()
        val target = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
        val today = Instant.now().atZone(zone).toLocalDate()
        return when (target) {
            today -> "Aujourd'hui"
            today.plusDays(1) -> "Demain"
            else -> target.format(shortDateFmt)
        }
    }

    fun formatCountdown(remainingMillis: Long): String {
        if (remainingMillis <= 0L) return "00:00:00"
        val totalSec = (remainingMillis + 999L) / 1000L
        val days = totalSec / 86400L
        val hours = (totalSec % 86400L) / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (days > 0L) {
            "%dj %02d:%02d:%02d".format(days, hours, mins, secs)
        } else {
            "%02d:%02d:%02d".format(hours, mins, secs)
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "0:00"
        val totalSec = ms / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return "%d:%02d".format(mins, secs)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "—"
        return when {
            bytes < 1024L -> "$bytes o"
            bytes < 1024L * 1024L -> "${bytes / 1024L} Ko"
            else -> String.format(Locale.FRANCE, "%.1f Mo", bytes / (1024.0 * 1024.0))
        }
    }
}

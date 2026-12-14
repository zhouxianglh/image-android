package com.zhouxianglh.gallery.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Date helpers built on java.time (thread safe, available from API 26).
 */
object DateUtil {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    private val dayKeyFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA)
    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
    private val monthDayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val yearMonthDayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

    private fun toLocalDateTime(millis: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    fun dayKey(millis: Long): String = toLocalDateTime(millis).format(dayKeyFormatter)

    fun formatDateTime(millis: Long): String = toLocalDateTime(millis).format(dateTimeFormatter)

    fun formatDayHeader(millis: Long): String {
        val date = toLocalDateTime(millis).toLocalDate()
        val today = LocalDate.now(zone)
        return when {
            date == today.minusDays(1) -> "昨天"
            date.year == today.year -> date.format(monthDayFormatter)
            else -> date.format(yearMonthDayFormatter)
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0) return "0:00"
        val totalSec = ms / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.CHINA, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.CHINA, "%d:%02d", m, s)
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.CHINA, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.CHINA, "%.1f MB", mb)
        return String.format(Locale.CHINA, "%.2f GB", mb / 1024.0)
    }
}

package com.timelog.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DaySection(val date: LocalDate, val items: List<LogItem>)

/** Groups logs (already sorted newest first) by the calendar day of their start time. */
fun List<LogItem>.groupByDay(zone: ZoneId = ZoneId.systemDefault()): List<DaySection> =
    sortedWith(compareByDescending<LogItem> { it.start }.thenByDescending { it.id })
        .groupBy { it.start.atZone(zone).toLocalDate() }
        .map { (date, items) -> DaySection(date, items) }

object Formatters {
    private fun dayFormat() = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())
    private fun shortDayFormat() = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    private fun time24() = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private fun time12() = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(dayFormat())
    }

    fun time(instant: Instant, use24h: Boolean, zone: ZoneId = ZoneId.systemDefault()): String =
        instant.atZone(zone).format(if (use24h) time24() else time12())

    fun date(date: LocalDate): String = date.format(dayFormat())

    /** Time, prefixed with a short date when it falls on a different day than [reference]. */
    fun timeRelativeTo(
        instant: Instant,
        reference: Instant,
        use24h: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val t = time(instant, use24h, zone)
        val d = instant.atZone(zone).toLocalDate()
        return if (d == reference.atZone(zone).toLocalDate()) t else "${d.format(shortDayFormat())}, $t"
    }

    /** "1h 10m", "45m", "2d 3h", "<1m". */
    fun duration(d: Duration): String {
        val totalMinutes = d.toMinutes()
        if (totalMinutes < 1) return "<1m"
        val days = totalMinutes / (60 * 24)
        val hours = (totalMinutes / 60) % 24
        val minutes = totalMinutes % 60
        return buildList {
            if (days > 0) add("${days}d")
            if (hours > 0) add("${hours}h")
            if (minutes > 0 && days == 0L) add("${minutes}m")
        }.joinToString(" ")
    }

    /** Live stopwatch style: "0:23:05", "12:00:41". */
    fun stopwatch(d: Duration): String {
        val s = d.seconds.coerceAtLeast(0)
        return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    }

    /** Human relative time for Thing recency: "just now", "12m ago", "3h ago", "4d ago". */
    fun timeAgo(instant: Instant, now: Instant = Instant.now()): String {
        val mins = Duration.between(instant, now).toMinutes().coerceAtLeast(0)
        return when {
            mins < 1 -> "just now"
            mins < 60 -> "${mins}m ago"
            mins < 60 * 24 -> "${mins / 60}h ago"
            else -> "${mins / (60 * 24)}d ago"
        }
    }
}

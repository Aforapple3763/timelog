package com.timelog.domain

import com.timelog.data.db.LogType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class TypeFilter { ALL, MOMENTS, THINGS }

sealed interface DateRangeFilter {
    data object AnyTime : DateRangeFilter
    data object Today : DateRangeFilter
    data object Last7Days : DateRangeFilter
    data object Last30Days : DateRangeFilter

    /** Inclusive calendar dates. */
    data class Custom(val from: LocalDate, val to: LocalDate) : DateRangeFilter

    /** Returns the half-open instant range [from, to), or null for [AnyTime]. */
    fun bounds(today: LocalDate, zone: ZoneId): Pair<Instant, Instant>? {
        val dayAfterToday = today.plusDays(1).atStartOfDay(zone).toInstant()
        return when (this) {
            AnyTime -> null
            Today -> today.atStartOfDay(zone).toInstant() to dayAfterToday
            Last7Days -> today.minusDays(6).atStartOfDay(zone).toInstant() to dayAfterToday
            Last30Days -> today.minusDays(29).atStartOfDay(zone).toInstant() to dayAfterToday
            is Custom -> {
                val (a, b) = if (from <= to) from to to else to to from
                a.atStartOfDay(zone).toInstant() to b.plusDays(1).atStartOfDay(zone).toInstant()
            }
        }
    }
}

data class LogFilter(
    val query: String = "",
    val type: TypeFilter = TypeFilter.ALL,
    val tagIds: Set<Long> = emptySet(),
    val range: DateRangeFilter = DateRangeFilter.AnyTime,
) {
    /** True when any filter other than the search text is set (drives the filter badge). */
    val hasFilters: Boolean
        get() = type != TypeFilter.ALL || tagIds.isNotEmpty() || range != DateRangeFilter.AnyTime

    val isActive: Boolean get() = hasFilters || query.isNotBlank()

    fun matches(item: LogItem, now: Instant, today: LocalDate, zone: ZoneId): Boolean {
        when (type) {
            TypeFilter.ALL -> Unit
            TypeFilter.MOMENTS -> if (item.type != LogType.MOMENT) return false
            TypeFilter.THINGS -> if (item.type != LogType.THING) return false
        }
        if (tagIds.isNotEmpty() && item.tags.none { it.id in tagIds }) return false

        range.bounds(today, zone)?.let { (from, to) ->
            // A thing is a point; a moment is a span [A, B] (B = now while running).
            // An entry matches when it overlaps the range.
            val start = item.start
            val end = if (item.isMoment) item.end ?: maxOf(now, start) else start
            if (end.isBefore(from) || !start.isBefore(to)) return false
        }

        val q = query.trim()
        if (q.isNotEmpty()) {
            val hit = item.title.contains(q, ignoreCase = true) ||
                (item.description?.contains(q, ignoreCase = true) == true) ||
                item.tags.any { it.name.contains(q, ignoreCase = true) }
            if (!hit) return false
        }
        return true
    }
}

fun List<LogItem>.applyFilter(
    filter: LogFilter,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): List<LogItem> = if (!filter.isActive) this else filter { filter.matches(it, now, today, zone) }

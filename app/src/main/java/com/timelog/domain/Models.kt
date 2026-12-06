package com.timelog.domain

import com.timelog.data.db.LogType
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class Tag(val id: Long, val name: String, val color: Int)

data class SavedPlace(
    val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 150f,
    val enterTitle: String,
    val exitTitle: String?,
    val tagId: Long? = null,
    val enabled: Boolean = true,
) {
    fun validate(): String? = when {
        name.isBlank() -> "Place name is required"
        name.length > MAX_NAME_LENGTH -> "Place name is too long"
        enterTitle.isBlank() -> "Arrival log title is required"
        enterTitle.length > LogDraft.MAX_TITLE_LENGTH -> "Arrival title is too long"
        (exitTitle?.length ?: 0) > LogDraft.MAX_TITLE_LENGTH -> "Departure title is too long"
        !latitude.isFinite() || latitude !in -90.0..90.0 -> "Latitude must be between -90 and 90"
        !longitude.isFinite() || longitude !in -180.0..180.0 -> "Longitude must be between -180 and 180"
        !radiusMeters.isFinite() || radiusMeters !in 50f..2000f -> "Radius must be between 50m and 2000m"
        else -> null
    }

    companion object {
        const val MAX_NAME_LENGTH = 80
    }
}

data class LogItem(
    val id: Long,
    val type: LogType,
    val title: String,
    val description: String?,
    val start: Instant,
    val end: Instant?,
    val tags: List<Tag>,
    val createdAt: Instant,
) {
    val isMoment: Boolean get() = type == LogType.MOMENT

    /** A moment that has started but has no end (time B) yet. */
    val isRunning: Boolean get() = isMoment && end == null

    /** Duration of a moment; for a running moment, measured up to [now]. Null for things. */
    fun duration(now: Instant = Instant.now()): Duration? =
        if (!isMoment) null else Duration.between(start, end ?: now).coerceAtLeast(Duration.ZERO)
}

private fun Duration.coerceAtLeast(min: Duration): Duration = if (this < min) min else this

/** What the user entered in the log popup, before it is saved. */
data class LogDraft(
    val id: Long = 0,
    val type: LogType,
    val title: String,
    val description: String?,
    val start: Instant,
    val end: Instant?,
    val tagIds: Set<Long>,
) {
    /** Returns an error message, or null when the draft can be saved. */
    fun validate(): String? = when {
        title.isBlank() -> "Title is required"
        title.length > MAX_TITLE_LENGTH -> "Title is too long (max $MAX_TITLE_LENGTH chars)"
        (description?.length ?: 0) > MAX_DESCRIPTION_LENGTH -> "Description is too long"
        type == LogType.MOMENT && end != null && end.isBefore(start) -> "End must be after start"
        else -> null
    }

    fun normalized(): LogDraft = copy(
        title = title.trim().take(MAX_TITLE_LENGTH),
        description = description?.trim()?.take(MAX_DESCRIPTION_LENGTH)?.ifEmpty { null },
        end = if (type == LogType.THING) null else end,
    )

    companion object {
        const val MAX_TITLE_LENGTH = 160
        const val MAX_DESCRIPTION_LENGTH = 2000
    }
}

/** Aggregated past title with frequency, recency, typical time of day, duration, day-type & transition signals. */
data class TitleSuggestion(
    val title: String,
    val count: Int,
    val lastUsed: Instant,
    val lastTagIds: Set<Long>,
    val typicalMinuteOfDay: Int = 720,
    val avgDurationMinutes: Long? = null,
    val weekdayCount: Int = 0,
    val weekendCount: Int = 0,
    val nextAfterCounts: Map<String, Int> = emptyMap(),
)

/** Ranked suggestion for the thumb-zone Keyboard Accessory Suggestion Strip. */
data class RankedSuggestion(
    val suggestion: TitleSuggestion,
    val isPredictedNext: Boolean = false,
    val isTimeMatch: Boolean = false,
)

/** Builds deduplicated title suggestions across full history, including on-device Markov transition pairs. */
fun List<LogItem>.buildTitleSuggestions(
    type: LogType,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TitleSuggestion> {
    // Compute pairwise transitions (prevTitle -> nextTitle) across all logs within a 90-minute window.
    val chronological = asSequence()
        .filter { it.title.isNotBlank() }
        .sortedBy { it.start }
        .toList()
    val transitionCounts = HashMap<String, HashMap<String, Int>>() // targetKey -> (prevKey -> count)
    for (i in 1 until chronological.size) {
        val prev = chronological[i - 1]
        val curr = chronological[i]
        if (curr.type != type) continue
        val prevEnd = prev.end ?: prev.start
        val gapMins = Duration.between(prevEnd, curr.start).toMinutes()
        if (gapMins in 0L..90L) {
            val prevKey = prev.title.trim().lowercase()
            val currKey = curr.title.trim().lowercase()
            if (prevKey != currKey) {
                val bucket = transitionCounts.getOrPut(currKey) { HashMap() }
                bucket[prevKey] = (bucket[prevKey] ?: 0) + 1
            }
        }
    }

    return asSequence()
        .filter { it.type == type && it.title.isNotBlank() }
        .groupBy { it.title.trim().lowercase() }
        .entries
        .map { (key, group) ->
            val latest = group.maxWith(compareBy<LogItem> { it.start }.thenBy { it.createdAt })
            val zonedStarts = group.map { it.start.atZone(zone) }
            val typicalMin = circularMeanMinute(zonedStarts.map { it.hour * 60 + it.minute })
            var weekday = 0
            var weekend = 0
            for (zdt in zonedStarts) {
                if (zdt.dayOfWeek == DayOfWeek.SATURDAY || zdt.dayOfWeek == DayOfWeek.SUNDAY) weekend++
                else weekday++
            }
            val completedMins = if (type == LogType.MOMENT) {
                group.mapNotNull { item ->
                    item.end?.let { end -> Duration.between(item.start, end).toMinutes() }?.takeIf { it >= 1L }
                }
            } else {
                emptyList()
            }
            val avgDur = if (completedMins.isNotEmpty()) {
                completedMins.average().roundToInt().toLong().coerceAtLeast(1L)
            } else {
                null
            }
            TitleSuggestion(
                title = latest.title.trim(),
                count = group.size,
                lastUsed = latest.start,
                lastTagIds = latest.tags.mapTo(HashSet()) { it.id },
                typicalMinuteOfDay = typicalMin,
                avgDurationMinutes = avgDur,
                weekdayCount = weekday,
                weekendCount = weekend,
                nextAfterCounts = transitionCounts[key]?.toMap().orEmpty(),
            )
        }
        .sortedWith(compareByDescending<TitleSuggestion> { it.count }.thenByDescending { it.lastUsed })
}

internal fun circularMeanMinute(minutes: List<Int>): Int {
    if (minutes.isEmpty()) return 720
    var sumSin = 0.0
    var sumCos = 0.0
    for (m in minutes) {
        val rad = 2.0 * PI * (m.toDouble() / 1440.0)
        sumSin += sin(rad)
        sumCos += cos(rad)
    }
    var angle = atan2(sumSin / minutes.size, sumCos / minutes.size)
    if (angle < 0) angle += 2.0 * PI
    return ((angle / (2.0 * PI)) * 1440.0).roundToInt() % 1440
}

internal fun circularMinuteDiff(a: Int, b: Int): Int {
    val diff = abs(a - b) % 1440
    return minOf(diff, 1440 - diff)
}

/**
 * Picks a single quiet inline suggestion for an empty Title field (logged 2+ times),
 * prioritizing recurring logs you usually do around [nowMinuteOfDay] (±2.5 hours).
 */
fun List<TitleSuggestion>.bestInlineSuggestion(nowMinuteOfDay: Int? = null): TitleSuggestion? {
    val recurring = filter { it.count >= 2 }
    if (recurring.isEmpty()) return null
    if (nowMinuteOfDay == null) return recurring.first()
    return recurring.maxWithOrNull(
        compareBy<TitleSuggestion> { s ->
            val dist = circularMinuteDiff(s.typicalMinuteOfDay, nowMinuteOfDay)
            val timeBoost = if (dist <= 150) (150 - dist) / 30.0 else 0.0 // up to +5.0 boost near usual hour
            s.count.coerceAtMost(8) + timeBoost
        }.thenBy { it.lastUsed },
    )
}

/**
 * Strictly while-typing autocomplete (never opens on empty click):
 * ranks prefix matches first, then time-of-day proximity, frequency, and recency.
 */
fun List<TitleSuggestion>.matchQuery(
    query: String,
    limit: Int = 4,
    nowMinuteOfDay: Int? = null,
): List<TitleSuggestion> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    return asSequence()
        .filter { s ->
            s.title.contains(q, ignoreCase = true) && !s.title.equals(q, ignoreCase = true)
        }
        .sortedWith(
            compareByDescending<TitleSuggestion> { it.title.startsWith(q, ignoreCase = true) }
                .thenByDescending { s ->
                    nowMinuteOfDay != null && circularMinuteDiff(s.typicalMinuteOfDay, nowMinuteOfDay) <= 150
                }
                .thenByDescending { it.count }
                .thenByDescending { it.lastUsed },
        )
        .take(limit)
        .toList()
}

/**
 * Context-aware ranking for the thumb-zone Keyboard Accessory Suggestion Strip:
 *  - Empty query: blends Markov "usually next" transition after [recentAnchorTitle], circular time-of-day
 *    proximity (±150m), weekday/weekend affinity, frequency, and recency (requires count >= 2 or strong transition).
 *  - Typing 1+ chars: live-filters across all history (prefix -> transition -> time-of-day -> frequency -> recency),
 *    hiding exact matches so the strip disappears cleanly once selected.
 */
fun List<TitleSuggestion>.accessorySuggestions(
    query: String,
    nowMinuteOfDay: Int,
    isWeekend: Boolean,
    recentAnchorTitle: String? = null,
    limit: Int = 4,
): List<RankedSuggestion> {
    val anchorKey = recentAnchorTitle?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    val q = query.trim()

    fun transitionCount(s: TitleSuggestion): Int =
        if (anchorKey == null) 0 else s.nextAfterCounts[anchorKey] ?: 0

    fun contextScore(s: TitleSuggestion): Double {
        val base = s.count.coerceAtMost(8).toDouble()
        val dist = circularMinuteDiff(s.typicalMinuteOfDay, nowMinuteOfDay)
        val timeBoost = if (dist <= 150) (150 - dist) / 30.0 else 0.0
        val totalDays = s.weekdayCount + s.weekendCount
        val dayBoost = if (totalDays >= 3) {
            val matching = if (isWeekend) s.weekendCount else s.weekdayCount
            val ratio = matching.toDouble() / totalDays.toDouble()
            when {
                ratio >= 0.75 -> 1.5
                ratio <= 0.20 -> -0.8
                else -> 0.0
            }
        } else {
            0.0
        }
        val tCount = transitionCount(s)
        val transitionBoost = when {
            tCount >= 2 -> 4.5 + tCount.coerceAtMost(4) * 1.25
            tCount == 1 -> 1.5
            else -> 0.0
        }
        return base + timeBoost + dayBoost + transitionBoost
    }

    if (q.isEmpty()) {
        return asSequence()
            .filter { s -> s.count >= 2 || transitionCount(s) >= 2 }
            .sortedWith(
                compareByDescending<TitleSuggestion> { contextScore(it) }
                    .thenByDescending { it.lastUsed },
            )
            .take(limit)
            .map { s ->
                RankedSuggestion(
                    suggestion = s,
                    isPredictedNext = transitionCount(s) >= 2,
                    isTimeMatch = circularMinuteDiff(s.typicalMinuteOfDay, nowMinuteOfDay) <= 120,
                )
            }
            .toList()
    }

    return asSequence()
        .filter { s ->
            s.title.contains(q, ignoreCase = true) && !s.title.equals(q, ignoreCase = true)
        }
        .sortedWith(
            compareByDescending<TitleSuggestion> { it.title.startsWith(q, ignoreCase = true) }
                .thenByDescending { contextScore(it) }
                .thenByDescending { it.lastUsed },
        )
        .take(limit)
        .map { s ->
            RankedSuggestion(
                suggestion = s,
                isPredictedNext = transitionCount(s) >= 2,
                isTimeMatch = circularMinuteDiff(s.typicalMinuteOfDay, nowMinuteOfDay) <= 120,
            )
        }
        .toList()
}

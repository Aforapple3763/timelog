package com.timelog.domain

import com.timelog.data.db.LogType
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

/** Aggregated past title with frequency, recency, typical time of day, and last-used tags. */
data class TitleSuggestion(
    val title: String,
    val count: Int,
    val lastUsed: Instant,
    val lastTagIds: Set<Long>,
    val typicalMinuteOfDay: Int = 720,
)

/** Builds deduplicated title suggestions across the full history for a given [LogType]. */
fun List<LogItem>.buildTitleSuggestions(
    type: LogType,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TitleSuggestion> =
    asSequence()
        .filter { it.type == type && it.title.isNotBlank() }
        .groupBy { it.title.trim().lowercase() }
        .values
        .map { group ->
            val latest = group.maxWith(compareBy<LogItem> { it.start }.thenBy { it.createdAt })
            val typicalMin = circularMeanMinute(group.map {
                val lt = it.start.atZone(zone).toLocalTime()
                lt.hour * 60 + lt.minute
            })
            TitleSuggestion(
                title = latest.title.trim(),
                count = group.size,
                lastUsed = latest.start,
                lastTagIds = latest.tags.mapTo(HashSet()) { it.id },
                typicalMinuteOfDay = typicalMin,
            )
        }
        .sortedWith(compareByDescending<TitleSuggestion> { it.count }.thenByDescending { it.lastUsed })

private fun circularMeanMinute(minutes: List<Int>): Int {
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

private fun circularMinuteDiff(a: Int, b: Int): Int {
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

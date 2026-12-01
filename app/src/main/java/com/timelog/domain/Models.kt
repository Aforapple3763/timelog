package com.timelog.domain

import com.timelog.data.db.LogType
import java.time.Duration
import java.time.Instant

data class Tag(val id: Long, val name: String, val color: Int)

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
        type == LogType.MOMENT && end != null && end.isBefore(start) -> "End (B) must be after start (A)"
        else -> null
    }

    fun normalized(): LogDraft = copy(
        title = title.trim(),
        description = description?.trim()?.ifEmpty { null },
        end = if (type == LogType.THING) null else end,
    )
}

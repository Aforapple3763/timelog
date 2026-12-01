package com.timelog.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class InsightsRange(val label: String, val days: Int?) {
    WEEK("7 days", 7),
    MONTH("30 days", 30),
    ALL("All time", null),
}

data class HeatmapCell(
    val date: LocalDate,
    val momentMinutes: Long,
    val momentCount: Int,
    val thingCount: Int,
    val level: Int, // 0..4
    val isFuture: Boolean = false,
) {
    val totalCount: Int get() = momentCount + thingCount
}

data class TagStat(
    val tag: Tag?, // null = Untagged
    val minutes: Long,
    val count: Int,
    val share: Float, // 0f..1f
)

/** Answers "How long does X actually take me?" for repeated Moments. */
data class MomentAverageStat(
    val title: String,
    val count: Int,
    val avgMinutes: Long,
    val minMinutes: Long,
    val maxMinutes: Long,
    val totalMinutes: Long,
)

/** Answers "When did I last do X, and what's my usual time?" for independent Things. */
data class RecurringThingStat(
    val title: String,
    val count: Int,
    val typicalMinuteOfDay: Int, // 0..1439
    val lastLogged: Instant,
)

/** Compact summary shown in the slim strip above the History list. */
data class TodayGlance(
    val momentMinutes: Long,
    val momentCount: Int,
    val thingCount: Int,
    val hasRunningMoment: Boolean,
    val currentStreak: Int,
    val last7Scores: List<Float>,
    val last7Labels: List<String>,
)

data class InsightsSnapshot(
    val range: InsightsRange,
    val totalMomentMinutes: Long,
    val previousPeriodMomentMinutes: Long?, // null for ALL range
    val momentCount: Int,
    val thingCount: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val activeDays: Int,
    val heatmapWeeks: List<List<HeatmapCell>>, // 4 recent weeks × 7 days (Mon..Sun)
    val tagStats: List<TagStat>,
    val momentAverages: List<MomentAverageStat>,
    val recurringThings: List<RecurringThingStat>,
)

object InsightsCalculator {
    private const val CONSISTENCY_WEEKS = 4

    fun todayGlance(
        logs: List<LogItem>,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zone),
    ): TodayGlance {
        val byDay = logs.groupBy { it.start.atZone(zone).toLocalDate() }
        val todayLogs = byDay[today].orEmpty()
        val momentMinutes = todayLogs.filter { it.isMoment }.sumOf { it.duration(now)?.toMinutes() ?: 0L }
        val momentCount = todayLogs.count { it.isMoment }
        val thingCount = todayLogs.count { !it.isMoment }
        val hasRunning = logs.any { it.isRunning }

        val (currentStreak, _) = computeStreaks(byDay.keys, today)

        val raw7 = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val items = byDay[d].orEmpty()
            val score = activityScore(items, now)
            val label = d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            score to label
        }
        val maxScore = raw7.maxOfOrNull { it.first }?.coerceAtLeast(1L) ?: 1L
        return TodayGlance(
            momentMinutes = momentMinutes,
            momentCount = momentCount,
            thingCount = thingCount,
            hasRunningMoment = hasRunning,
            currentStreak = currentStreak,
            last7Scores = raw7.map { (score, _) -> if (score == 0L) 0f else (score.toFloat() / maxScore).coerceIn(0.15f, 1f) },
            last7Labels = raw7.map { it.second },
        )
    }

    fun compute(
        logs: List<LogItem>,
        range: InsightsRange,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zone),
    ): InsightsSnapshot {
        val allByDay = logs.groupBy { it.start.atZone(zone).toLocalDate() }
        val (currentStreak, bestStreak) = computeStreaks(allByDay.keys, today)

        val minDate = range.days?.let { today.minusDays((it - 1).toLong()) }
        val scoped = if (minDate == null) logs else logs.filter { !it.start.atZone(zone).toLocalDate().isBefore(minDate) }

        val prevMinutes = range.days?.let { days ->
            val prevEnd = today.minusDays(days.toLong())
            val prevStart = prevEnd.minusDays((days - 1).toLong())
            logs.filter {
                val d = it.start.atZone(zone).toLocalDate()
                it.isMoment && !d.isBefore(prevStart) && !d.isAfter(prevEnd)
            }.sumOf { it.duration(now)?.toMinutes() ?: 0L }
        }

        val moments = scoped.filter { it.isMoment }
        val things = scoped.filter { !it.isMoment }
        val totalMomentMinutes = moments.sumOf { it.duration(now)?.toMinutes() ?: 0L }

        // Practical Answer 1: Where your time went (by tag)
        val tagBuckets = LinkedHashMap<Tag?, Pair<Long, Int>>()
        scoped.forEach { item ->
            val mins = if (item.isMoment) item.duration(now)?.toMinutes() ?: 0L else 0L
            val targets: List<Tag?> = if (item.tags.isEmpty()) listOf(null) else item.tags
            targets.forEach { tag ->
                val prev = tagBuckets[tag] ?: (0L to 0)
                tagBuckets[tag] = (prev.first + mins) to (prev.second + 1)
            }
        }
        val useMinutes = tagBuckets.values.any { it.first > 0L }
        val totalWeight = tagBuckets.values.sumOf { if (useMinutes) it.first else it.second.toLong() }.coerceAtLeast(1L)
        val tagStats = tagBuckets.entries
            .map { (tag, pair) ->
                val weight = if (useMinutes) pair.first else pair.second.toLong()
                TagStat(tag = tag, minutes = pair.first, count = pair.second, share = weight.toFloat() / totalWeight)
            }
            .sortedWith(compareByDescending<TagStat> { if (useMinutes) it.minutes else it.count.toLong() }.thenByDescending { it.count })

        // Practical Answer 2: How long activities actually take (avg / min / max per Moment title)
        val momentAverages = moments
            .groupBy { it.title.trim().lowercase() }
            .values
            .map { group ->
                val displayTitle = group.maxBy { it.createdAt }.title
                val durations = group.map { it.duration(now)?.toMinutes() ?: 0L }
                val total = durations.sum()
                MomentAverageStat(
                    title = displayTitle,
                    count = group.size,
                    avgMinutes = (total.toDouble() / group.size).roundToInt().toLong(),
                    minMinutes = durations.min(),
                    maxMinutes = durations.max(),
                    totalMinutes = total,
                )
            }
            .sortedWith(compareByDescending<MomentAverageStat> { it.totalMinutes }.thenByDescending { it.count })
            .take(5)

        // Practical Answer 3: When you last did each Thing & typical time of day
        val recurringThings = things
            .groupBy { it.title.trim().lowercase() }
            .values
            .map { group ->
                val latest = group.maxBy { it.start }
                val avgMin = group.map {
                    val t = it.start.atZone(zone).toLocalTime()
                    t.hour * 60 + t.minute
                }.average().roundToInt().coerceIn(0, 1439)
                RecurringThingStat(
                    title = latest.title,
                    count = group.size,
                    typicalMinuteOfDay = avgMin,
                    lastLogged = latest.start,
                )
            }
            .sortedWith(compareByDescending<RecurringThingStat> { it.lastLogged })
            .take(6)

        // Compact 4-week consistency grid (Mon..Sun rows, 4 recent weeks)
        val endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val startOfGrid = endOfWeek.minusWeeks((CONSISTENCY_WEEKS - 1).toLong()).with(DayOfWeek.MONDAY)
        val gridScores = mutableMapOf<LocalDate, Long>()
        var cursor = startOfGrid
        while (!cursor.isAfter(endOfWeek)) {
            if (!cursor.isAfter(today)) {
                gridScores[cursor] = activityScore(allByDay[cursor].orEmpty(), now)
            }
            cursor = cursor.plusDays(1)
        }
        val maxGridScore = gridScores.values.maxOrNull() ?: 0L
        val weeks = (0 until CONSISTENCY_WEEKS).map { w ->
            val weekStart = startOfGrid.plusWeeks(w.toLong())
            (0 until 7).map { d ->
                val date = weekStart.plusDays(d.toLong())
                val future = date.isAfter(today)
                val items = if (future) emptyList() else allByDay[date].orEmpty()
                val mCount = items.count { it.isMoment }
                val tCount = items.count { !it.isMoment }
                val mMins = items.filter { it.isMoment }.sumOf { it.duration(now)?.toMinutes() ?: 0L }
                val score = gridScores[date] ?: 0L
                val level = when {
                    future || score <= 0L || maxGridScore <= 0L -> 0
                    else -> ceil(score.toDouble() / maxGridScore.toDouble() * 4.0).toInt().coerceIn(1, 4)
                }
                HeatmapCell(
                    date = date,
                    momentMinutes = mMins,
                    momentCount = mCount,
                    thingCount = tCount,
                    level = level,
                    isFuture = future,
                )
            }
        }

        val activeDays = scoped.map { it.start.atZone(zone).toLocalDate() }.toSet().size

        return InsightsSnapshot(
            range = range,
            totalMomentMinutes = totalMomentMinutes,
            previousPeriodMomentMinutes = prevMinutes,
            momentCount = moments.size,
            thingCount = things.size,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            activeDays = activeDays,
            heatmapWeeks = weeks,
            tagStats = tagStats,
            momentAverages = momentAverages,
            recurringThings = recurringThings,
        )
    }

    private fun activityScore(items: List<LogItem>, now: Instant): Long {
        if (items.isEmpty()) return 0L
        val mins = items.filter { it.isMoment }.sumOf { (it.duration(now)?.toMinutes() ?: 0L).coerceAtLeast(1L) }
        val things = items.count { !it.isMoment } * 15L
        return mins + things
    }

    private fun computeStreaks(activeDates: Set<LocalDate>, today: LocalDate): Pair<Int, Int> {
        if (activeDates.isEmpty()) return 0 to 0

        var current = 0
        var d = if (today in activeDates) today else today.minusDays(1)
        while (d in activeDates) {
            current++
            d = d.minusDays(1)
        }

        val sorted = activeDates.sorted()
        var best = 1
        var run = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                run++
                if (run > best) best = run
            } else {
                run = 1
            }
        }
        return current to best
    }
}

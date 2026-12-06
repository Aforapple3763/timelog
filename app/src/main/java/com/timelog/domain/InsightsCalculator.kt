package com.timelog.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class InsightsRange(val label: String, val days: Int?) {
    DAY("Day", 1),
    WEEK("Week", 7),
    MONTH("Month", 30),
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

data class DayBar(
    val date: LocalDate,
    val label: String,
    val minutes: Long,
    val count: Int,
    val share: Float, // 0f..1f
)

data class TagStat(
    val tag: Tag?, // null = Untagged
    val minutes: Long,
    val count: Int,
    val share: Float, // 0f..1f
)

/** Answers "How long does X actually take me?" for repeated Sessions. */
data class MomentAverageStat(
    val title: String,
    val count: Int,
    val avgMinutes: Long,
    val minMinutes: Long,
    val maxMinutes: Long,
    val totalMinutes: Long,
)

/** Answers "When did I last do X, and what's my usual time?" for Moments. */
data class RecurringThingStat(
    val title: String,
    val count: Int,
    val typicalMinuteOfDay: Int, // 0..1439
    val lastLogged: Instant,
)

data class TodayGlance(
    val momentMinutes: Long,
    val momentCount: Int,
    val thingCount: Int,
    val hasRunningMoment: Boolean,
    val currentStreak: Int,
    val last7Scores: List<Float>,
    val last7Labels: List<String>,
)

/** One Session block clipped onto a specific calendar day's [0..1440] minute timeline. */
data class DaySpanBlock(
    val id: Long,
    val title: String,
    val startMin: Int, // 0..1440
    val endMin: Int, // 0..1440
    val durationMinutes: Long,
    val tag: Tag?,
    val isRunning: Boolean,
)

/** One Moment timestamp plotted on a specific calendar day's [0..1440] minute timeline. */
data class DayMomentPoint(
    val id: Long,
    val title: String,
    val minuteOfDay: Int, // 0..1439
    val tag: Tag?,
)

/** Chronological entry in the "Show My Day" story list, with optional preceding unlogged gap. */
data class DayFlowRow(
    val item: LogItem,
    val clippedStart: Instant,
    val clippedEnd: Instant?,
    val durationMinutes: Long?,
    val gapBeforeMinutes: Long?, // non-null when >= 20m gap since previous item ended
    val gapBeforeStart: Instant? = null, // exact gap start for 1-tap gap backfilling
)

data class DaySnapshot(
    val date: LocalDate,
    val totalMomentMinutes: Long,
    val sessionCount: Int,
    val momentCount: Int,
    val spans: List<DaySpanBlock>,
    val points: List<DayMomentPoint>,
    val tagStats: List<TagStat>,
    val flow: List<DayFlowRow>,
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
    val peakWindowStartHour: Int? = null, // 0..23 highest-density 3-hour session window
    val dailyBars: List<DayBar>, // last 7 days ending at today
    val heatmapWeeks: List<List<HeatmapCell>>, // 4 recent weeks × 7 days (Mon..Sun)
    val tagStats: List<TagStat>,
    val momentAverages: List<MomentAverageStat>,
    val recurringThings: List<RecurringThingStat>,
)

object InsightsCalculator {
    private const val CONSISTENCY_WEEKS = 4

    /** Builds the 24-hour visual breakdown and chronological story for a single [date]. */
    fun computeDay(
        logs: List<LogItem>,
        date: LocalDate,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): DaySnapshot {
        val dayStart = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        val effectiveEndCap = if (!now.isBefore(dayStart) && now.isBefore(dayEnd)) now else dayEnd

        val overlapping = logs.filter { item ->
            if (item.isMoment) {
                val end = item.end ?: maxOf(now, item.start)
                end.isAfter(dayStart) && item.start.isBefore(dayEnd)
            } else {
                !item.start.isBefore(dayStart) && item.start.isBefore(dayEnd)
            }
        }.sortedBy { it.start }

        val spans = mutableListOf<DaySpanBlock>()
        val points = mutableListOf<DayMomentPoint>()
        val tagBuckets = LinkedHashMap<Tag?, Pair<Long, Int>>()
        var totalMins = 0L
        var sessionCount = 0
        var momentCount = 0

        fun instantToDayMinute(inst: Instant): Int {
            if (!inst.isAfter(dayStart)) return 0
            if (!inst.isBefore(dayEnd)) return 1440
            return Duration.between(dayStart, inst).toMinutes().toInt().coerceIn(0, 1440)
        }

        val flow = mutableListOf<DayFlowRow>()
        var lastCursor: Instant? = null

        for (item in overlapping) {
            val itemClippedStart = maxOf(item.start, dayStart)
            val gapStart = lastCursor?.takeIf { prev ->
                Duration.between(prev, itemClippedStart).toMinutes() >= 20L
            }
            val gapMins = gapStart?.let { Duration.between(it, itemClippedStart).toMinutes() }

            if (item.isMoment) {
                sessionCount++
                val rawEnd = item.end ?: maxOf(effectiveEndCap, item.start)
                val clippedEnd = minOf(rawEnd, dayEnd)
                val durMins = Duration.between(itemClippedStart, clippedEnd).toMinutes().coerceAtLeast(0L)
                totalMins += durMins
                val sMin = instantToDayMinute(itemClippedStart)
                val eMin = instantToDayMinute(clippedEnd).coerceAtLeast((sMin + 6).coerceAtMost(1440))
                spans += DaySpanBlock(
                    id = item.id,
                    title = item.title,
                    startMin = sMin,
                    endMin = eMin,
                    durationMinutes = durMins,
                    tag = item.tags.firstOrNull(),
                    isRunning = item.isRunning,
                )
                val targets: List<Tag?> = if (item.tags.isEmpty()) listOf(null) else item.tags
                targets.forEach { tag ->
                    val prev = tagBuckets[tag] ?: (0L to 0)
                    tagBuckets[tag] = (prev.first + durMins) to (prev.second + 1)
                }
                flow += DayFlowRow(
                    item = item,
                    clippedStart = itemClippedStart,
                    clippedEnd = if (item.isRunning) null else clippedEnd,
                    durationMinutes = durMins,
                    gapBeforeMinutes = gapMins,
                    gapBeforeStart = gapStart,
                )
                if (lastCursor == null || clippedEnd.isAfter(lastCursor)) {
                    lastCursor = clippedEnd
                }
            } else {
                momentCount++
                val minOfDay = instantToDayMinute(item.start).coerceIn(0, 1439)
                points += DayMomentPoint(
                    id = item.id,
                    title = item.title,
                    minuteOfDay = minOfDay,
                    tag = item.tags.firstOrNull(),
                )
                val targets: List<Tag?> = if (item.tags.isEmpty()) listOf(null) else item.tags
                targets.forEach { tag ->
                    val prev = tagBuckets[tag] ?: (0L to 0)
                    tagBuckets[tag] = prev.first to (prev.second + 1)
                }
                flow += DayFlowRow(
                    item = item,
                    clippedStart = item.start,
                    clippedEnd = null,
                    durationMinutes = null,
                    gapBeforeMinutes = gapMins,
                    gapBeforeStart = gapStart,
                )
                if (lastCursor == null || item.start.isAfter(lastCursor)) {
                    lastCursor = item.start
                }
            }
        }

        val useMinutes = tagBuckets.values.any { it.first > 0L }
        val totalWeight = tagBuckets.values.sumOf { if (useMinutes) it.first else it.second.toLong() }.coerceAtLeast(1L)
        val tagStats = tagBuckets.entries
            .map { (tag, pair) ->
                val w = if (useMinutes) pair.first else pair.second.toLong()
                TagStat(tag = tag, minutes = pair.first, count = pair.second, share = w.toFloat() / totalWeight)
            }
            .sortedWith(compareByDescending<TagStat> { if (useMinutes) it.minutes else it.count.toLong() }.thenByDescending { it.count })

        return DaySnapshot(
            date = date,
            totalMomentMinutes = totalMins,
            sessionCount = sessionCount,
            momentCount = momentCount,
            spans = spans,
            points = points,
            tagStats = tagStats,
            flow = flow,
        )
    }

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

        val recurringThings = things
            .groupBy { it.title.trim().lowercase() }
            .values
            .map { group ->
                val latest = group.maxBy { it.start }
                val typicalMin = circularMeanMinute(group.map {
                    val t = it.start.atZone(zone).toLocalTime()
                    t.hour * 60 + t.minute
                })
                RecurringThingStat(
                    title = latest.title,
                    count = group.size,
                    typicalMinuteOfDay = typicalMin,
                    lastLogged = latest.start,
                )
            }
            .sortedWith(compareByDescending<RecurringThingStat> { it.lastLogged })
            .take(6)

        // Peak 3-hour focus window across scoped sessions (weighted by exact minutes per hour bucket)
        val hourBuckets = LongArray(24)
        for (session in moments) {
            val durMins = (session.duration(now)?.toMinutes() ?: 0L).coerceIn(0L, 1440L)
            if (durMins <= 0L) continue
            val startZdt = session.start.atZone(zone)
            var remaining = durMins
            var hour = startZdt.hour
            var firstHourAvail = (60 - startZdt.minute).toLong().coerceAtLeast(1L)
            val takeFirst = minOf(remaining, firstHourAvail)
            hourBuckets[hour] += takeFirst
            remaining -= takeFirst
            while (remaining > 0L) {
                hour = (hour + 1) % 24
                val chunk = minOf(remaining, 60L)
                hourBuckets[hour] += chunk
                remaining -= chunk
            }
        }
        var bestWindowHour: Int? = null
        var bestWindowMins = 0L
        for (h in 0 until 24) {
            val w = hourBuckets[h] + hourBuckets[(h + 1) % 24] + hourBuckets[(h + 2) % 24]
            if (w > bestWindowMins) {
                bestWindowMins = w
                bestWindowHour = h
            }
        }

        // 7-day daily bars (ending at today) for the Week view
        val rawDaily = (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val daySnap = computeDay(logs, d, now, zone)
            val label = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3)
            Triple(d, label, daySnap)
        }
        val maxDayVal = rawDaily.maxOfOrNull { (_, _, ds) ->
            if (ds.totalMomentMinutes > 0L) ds.totalMomentMinutes else (ds.sessionCount + ds.momentCount) * 15L
        }?.coerceAtLeast(1L) ?: 1L
        val dailyBars = rawDaily.map { (d, label, ds) ->
            val v = if (ds.totalMomentMinutes > 0L) ds.totalMomentMinutes else (ds.sessionCount + ds.momentCount) * 15L
            DayBar(
                date = d,
                label = label,
                minutes = ds.totalMomentMinutes,
                count = ds.sessionCount + ds.momentCount,
                share = if (v == 0L) 0f else (v.toFloat() / maxDayVal).coerceIn(0.12f, 1f),
            )
        }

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
            peakWindowStartHour = bestWindowHour,
            dailyBars = dailyBars,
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

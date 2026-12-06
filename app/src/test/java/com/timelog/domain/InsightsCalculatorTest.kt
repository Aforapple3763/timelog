package com.timelog.domain

import com.timelog.data.db.LogType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class InsightsCalculatorTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 1)
    private val now = at(2026, 12, 1, 20, 0)

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Instant =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    private val work = Tag(1, "Work", 0xFF64B5F6.toInt())
    private val travel = Tag(2, "Travel", 0xFFE57373.toInt())

    private fun thing(id: Long, title: String, t: Instant, tags: List<Tag> = emptyList()) =
        LogItem(id, LogType.THING, title, null, t, null, tags, t)

    private fun moment(id: Long, title: String, a: Instant, b: Instant?, tags: List<Tag> = emptyList()) =
        LogItem(id, LogType.MOMENT, title, null, a, b, tags, a)

    @Test fun `todayGlance computes streak, today totals and 7-day sparkbars`() {
        val logs = listOf(
            moment(1, "Study", at(2026, 12, 1, 18, 0), at(2026, 12, 1, 19, 30), listOf(work)),
            thing(2, "Reached home", at(2026, 12, 1, 19, 45), listOf(travel)),
            thing(3, "Reached home", at(2026, 11, 30, 19, 15), listOf(travel)),
            moment(4, "Gym", at(2026, 11, 29, 7, 0), at(2026, 11, 29, 8, 0)),
        )
        val g = InsightsCalculator.todayGlance(logs, now, zone, today)
        assertEquals(90L, g.momentMinutes)
        assertEquals(1, g.momentCount)
        assertEquals(1, g.thingCount)
        assertFalse(g.hasRunningMoment)
        assertEquals(3, g.currentStreak)
        assertEquals(7, g.last7Scores.size)
        assertEquals(1f, g.last7Scores.last())
    }

    @Test fun `compute builds practical moment averages, thing recency, previous-period comparison and 4-week grid`() {
        val logs = listOf(
            moment(1, "Commute", at(2026, 12, 1, 18, 0), at(2026, 12, 1, 18, 40), listOf(travel)), // 40m
            moment(2, "Commute", at(2026, 11, 30, 18, 0), at(2026, 11, 30, 19, 0), listOf(travel)), // 60m
            thing(3, "Reached home", at(2026, 12, 1, 19, 30), listOf(travel)),
            thing(4, "Reached home", at(2026, 11, 30, 19, 50), listOf(travel)),
            moment(5, "Old commute", at(2026, 11, 20, 10, 0), at(2026, 11, 20, 10, 30), listOf(travel)), // previous 7d = 30m
        )
        val week = InsightsCalculator.compute(logs, InsightsRange.WEEK, now, zone, today)
        assertEquals(100L, week.totalMomentMinutes)
        assertEquals(30L, week.previousPeriodMomentMinutes)
        assertEquals(2, week.momentCount)
        assertEquals(2, week.thingCount)
        assertEquals(4, week.heatmapWeeks.size)
        assertTrue(week.heatmapWeeks.all { it.size == 7 })

        // Moment averages: Commute avg 50m (min 40m, max 60m, total 100m across 2)
        val commute = week.momentAverages.single()
        assertEquals("Commute", commute.title)
        assertEquals(50L, commute.avgMinutes)
        assertEquals(40L, commute.minMinutes)
        assertEquals(60L, commute.maxMinutes)
        assertEquals(2, commute.count)

        // Thing recency & typical time
        val home = week.recurringThings.single()
        assertEquals("Reached home", home.title)
        assertEquals(2, home.count)
        assertEquals(at(2026, 12, 1, 19, 30), home.lastLogged)
        assertEquals(19 * 60 + 40, home.typicalMinuteOfDay)
        assertEquals("30m ago", Formatters.timeAgo(home.lastLogged, now))

        // ALL range has null previous period
        val all = InsightsCalculator.compute(logs, InsightsRange.ALL, now, zone, today)
        assertNull(all.previousPeriodMomentMinutes)
        assertEquals(130L, all.totalMomentMinutes)
    }

    @Test fun `computeDay clips overnight spans to 24h bar and marks unlogged gaps`() {
        val logs = listOf(
            moment(1, "Overnight sleep", at(2026, 11, 30, 23, 0), at(2026, 12, 1, 6, 30), listOf(work)), // 390m on Dec 1
            thing(2, "Morning coffee", at(2026, 12, 1, 7, 15)), // 45m gap after 06:30
            moment(3, "Deep work", at(2026, 12, 1, 9, 0), at(2026, 12, 1, 11, 0), listOf(work)), // 105m gap after 07:15
        )
        val day = InsightsCalculator.computeDay(logs, today, now, zone)
        assertEquals(510L, day.totalMomentMinutes)
        assertEquals(2, day.sessionCount)
        assertEquals(1, day.momentCount)
        assertEquals(0 to 390, day.spans[0].startMin to day.spans[0].endMin)
        assertEquals(540 to 660, day.spans[1].startMin to day.spans[1].endMin)
        assertEquals(listOf(null, 45L, 105L), day.flow.map { it.gapBeforeMinutes })
        assertEquals(at(2026, 12, 1, 6, 30), day.flow[1].gapBeforeStart)
        assertEquals(at(2026, 12, 1, 7, 15), day.flow[2].gapBeforeStart)

        val week = InsightsCalculator.compute(logs, InsightsRange.WEEK, now, zone, today)
        assertEquals(7, week.dailyBars.size)
        assertEquals(510L, week.dailyBars.last().minutes)
        assertEquals(0, week.peakWindowStartHour)
    }

    @Test fun `recurring thing typical time uses circular mean across midnight`() {
        val logs = listOf(
            thing(1, "Late meds", at(2026, 11, 30, 23, 50)),
            thing(2, "Late meds", at(2026, 12, 1, 0, 10)),
        )
        val snap = InsightsCalculator.compute(logs, InsightsRange.WEEK, now, zone, today)
        val meds = snap.recurringThings.single()
        // Circular mean of 23:50 and 00:10 is midnight (0), not noon (720)
        assertTrue("Expected near midnight, got ${meds.typicalMinuteOfDay}", meds.typicalMinuteOfDay <= 5 || meds.typicalMinuteOfDay >= 1435)
    }

    @Test fun `empty logs produce zeroed snapshot safely`() {
        val snap = InsightsCalculator.compute(emptyList(), InsightsRange.WEEK, now, zone, today)
        assertEquals(0L, snap.totalMomentMinutes)
        assertEquals(0, snap.currentStreak)
        assertEquals(4, snap.heatmapWeeks.size)
        assertTrue(snap.heatmapWeeks.flatten().all { it.level == 0 })
    }
}

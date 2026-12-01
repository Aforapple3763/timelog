package com.timelog.domain

import com.timelog.data.db.LogType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(1f, g.last7Scores.last()) // today had highest score (90 + 15 = 105)
    }

    @Test fun `compute builds 12-week heatmap, tag breakdown, peak hour and recurring things`() {
        val logs = listOf(
            moment(1, "Deep work", at(2026, 12, 1, 19, 0), at(2026, 12, 1, 20, 0), listOf(work)),
            thing(2, "Reached home", at(2026, 12, 1, 19, 30), listOf(travel)),
            thing(3, "Reached home", at(2026, 11, 30, 19, 50), listOf(travel)),
            moment(4, "Old sprint", at(2026, 10, 1, 10, 0), at(2026, 10, 1, 12, 0), listOf(work)),
        )
        val month = InsightsCalculator.compute(logs, InsightsRange.MONTH, now, zone, today)
        assertEquals(60L, month.totalMomentMinutes)
        assertEquals(1, month.momentCount)
        assertEquals(2, month.thingCount)
        assertEquals(2, month.currentStreak)
        assertEquals(2, month.bestStreak)
        assertEquals(19, month.peakHour)
        assertEquals(12, month.heatmapWeeks.size)
        assertTrue(month.heatmapWeeks.all { it.size == 7 })
        // Oct 1 (120m) is the max day inside the 12-week grid (level 4); today (60m + 1 thing = 75) is level 3.
        val todayCell = month.heatmapWeeks.flatten().first { it.date == today }
        val oct1Cell = month.heatmapWeeks.flatten().first { it.date == LocalDate.of(2026, 10, 1) }
        assertEquals(4, oct1Cell.level)
        assertEquals(3, todayCell.level)
        assertEquals(60L, todayCell.momentMinutes)
        // Recurring Things groups case-insensitively and computes typical time (19:40 -> 1180)
        assertEquals(1, month.recurringThings.size)
        assertEquals("Reached home", month.recurringThings.first().title)
        assertEquals(2, month.recurringThings.first().count)
        assertEquals(19 * 60 + 40, month.recurringThings.first().typicalMinuteOfDay)
        // All range includes the October sprint
        val all = InsightsCalculator.compute(logs, InsightsRange.ALL, now, zone, today)
        assertEquals(180L, all.totalMomentMinutes)
    }

    @Test fun `empty logs produce zeroed snapshot safely`() {
        val snap = InsightsCalculator.compute(emptyList(), InsightsRange.WEEK, now, zone, today)
        assertEquals(0L, snap.totalMomentMinutes)
        assertEquals(0, snap.currentStreak)
        assertEquals(null, snap.peakHour)
        assertEquals(12, snap.heatmapWeeks.size)
        assertTrue(snap.heatmapWeeks.flatten().all { it.level == 0 })
    }
}

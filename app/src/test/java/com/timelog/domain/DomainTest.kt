package com.timelog.domain

import com.timelog.data.db.LogType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DomainTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 1)
    private val now = at(2026, 12, 1, 13, 0)

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Instant =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    private val work = Tag(1, "Work", 0)
    private val travel = Tag(2, "Travel", 0)

    private fun thing(id: Long, title: String, t: Instant, tags: List<Tag> = emptyList(), desc: String? = null) =
        LogItem(id, LogType.THING, title, desc, t, null, tags, t)

    private fun moment(id: Long, title: String, a: Instant, b: Instant?, tags: List<Tag> = emptyList()) =
        LogItem(id, LogType.MOMENT, title, null, a, b, tags, a)

    private val reachedHome = thing(1, "Reached home", at(2026, 12, 1, 9, 0), listOf(travel))
    private val startedJourney = thing(2, "Started the journey", at(2026, 11, 30, 18, 0), listOf(travel), desc = "Bus")
    private val gym = moment(3, "Gym", at(2026, 11, 20, 7, 0), at(2026, 11, 20, 8, 10), listOf(work))
    private val study = moment(4, "Study", at(2026, 11, 28, 22, 0), null) // still running
    private val all = listOf(reachedHome, startedJourney, gym, study)

    private fun List<LogItem>.run(f: LogFilter) = applyFilter(f, now, zone, today).map { it.id }.toSet()

    @Test fun `no filter returns everything`() = assertEquals(setOf(1L, 2, 3, 4), all.run(LogFilter()))

    @Test fun `type filter separates moments and things`() {
        assertEquals(setOf(3L, 4), all.run(LogFilter(type = TypeFilter.MOMENTS)))
        assertEquals(setOf(1L, 2), all.run(LogFilter(type = TypeFilter.THINGS)))
    }

    @Test fun `tag filter matches any selected tag`() {
        assertEquals(setOf(3L), all.run(LogFilter(tagIds = setOf(1))))
        assertEquals(setOf(1L, 2, 3), all.run(LogFilter(tagIds = setOf(1, 2))))
    }

    @Test fun `search covers title description and tag name`() {
        assertEquals(setOf(1L), all.run(LogFilter(query = "home")))
        assertEquals(setOf(2L), all.run(LogFilter(query = "bus")))
        assertEquals(setOf(1L, 2), all.run(LogFilter(query = "TRAVEL")))
    }

    @Test fun `today includes running moment that started days ago`() {
        assertEquals(setOf(1L, 4), all.run(LogFilter(range = DateRangeFilter.Today)))
    }

    @Test fun `last 7 days and custom range`() {
        assertEquals(setOf(1L, 2, 4), all.run(LogFilter(range = DateRangeFilter.Last7Days)))
        val nov20 = LocalDate.of(2026, 11, 20)
        assertEquals(setOf(3L), all.run(LogFilter(range = DateRangeFilter.Custom(nov20, nov20))))
        // Reversed custom range is tolerated.
        assertEquals(setOf(3L), all.run(LogFilter(range = DateRangeFilter.Custom(nov20, nov20.minusDays(1)))))
    }

    @Test fun `hasFilters ignores search text`() {
        assertFalse(LogFilter(query = "x").hasFilters)
        assertTrue(LogFilter(query = "x").isActive)
        assertTrue(LogFilter(type = TypeFilter.THINGS).hasFilters)
    }

    @Test fun `things are never connected - each is its own entry`() {
        val sections = all.groupByDay(zone)
        assertEquals(listOf(today, today.minusDays(1), LocalDate.of(2026, 11, 28), LocalDate.of(2026, 11, 20)), sections.map { it.date })
        assertTrue(sections.all { s -> s.items.all { it.type == LogType.MOMENT || it.end == null } })
    }

    @Test fun `durations`() {
        assertEquals(Duration.ofMinutes(70), gym.duration(now))
        assertEquals(Duration.ofHours(63), study.duration(now))
        assertTrue(study.isRunning)
        assertNull(reachedHome.duration(now))
        assertEquals("1h 10m", Formatters.duration(Duration.ofMinutes(70)))
        assertEquals("45m", Formatters.duration(Duration.ofMinutes(45)))
        assertEquals("2d 15h", Formatters.duration(Duration.ofHours(63)))
        assertEquals("<1m", Formatters.duration(Duration.ofSeconds(20)))
        assertEquals("0:23:05", Formatters.stopwatch(Duration.ofSeconds(23 * 60 + 5)))
    }

    @Test fun `day labels`() {
        assertEquals("Today", Formatters.dayLabel(today, today))
        assertEquals("Yesterday", Formatters.dayLabel(today.minusDays(1), today))
    }

    @Test fun `draft validation`() {
        val a = at(2026, 12, 1, 10, 0)
        val b = at(2026, 12, 1, 9, 0)
        assertEquals("Title is required", LogDraft(type = LogType.THING, title = "  ", description = null, start = a, end = null, tagIds = emptySet()).validate())
        assertEquals("End must be after start", LogDraft(type = LogType.MOMENT, title = "x", description = null, start = a, end = b, tagIds = emptySet()).validate())
        assertNull(LogDraft(type = LogType.MOMENT, title = "x", description = null, start = a, end = null, tagIds = emptySet()).validate())
        // A thing never keeps an end time.
        val n = LogDraft(type = LogType.THING, title = " x ", description = " ", start = b, end = a, tagIds = emptySet()).normalized()
        assertNull(n.end); assertNull(n.description); assertEquals("x", n.title)
    }

    @Test fun `csv export escapes and orders by time`() {
        val csv = CsvExporter.toCsv(listOf(reachedHome, gym.copy(title = "Gym, \"leg day\"")), zone).lines()
        assertEquals(CsvExporter.header.joinToString(","), csv[0])
        assertTrue(csv[1].startsWith("session,\"Gym, \"\"leg day\"\"\",,2026-11-20T07:00:00+05:30,2026-11-20T08:10:00+05:30,70,Work"))
        assertTrue(csv[2].startsWith("moment,Reached home,,2026-12-01T09:00:00+05:30,,,Travel"))
    }

    @Test fun `csv export neutralizes formula injection`() {
        val malicious = thing(9, "=CMD|'/C calc'!A0", at(2026, 12, 1, 9, 0), desc = "+SUM(A1:A2)")
        val csv = CsvExporter.toCsv(listOf(malicious), zone).lines()
        assertTrue(csv[1].startsWith("moment,'=CMD|'/C calc'!A0,'+SUM(A1:A2),"))
    }

    @Test fun `csv import round-trips exported sessions, moments, tags, and formula prefixes`() {
        val items = listOf(
            reachedHome,
            gym.copy(title = "Gym, \"leg day\""),
            study,
            thing(9, "+10 pushups", at(2026, 12, 1, 10, 0), listOf(work, travel), desc = "-5kg goal"),
        )
        val csv = CsvExporter.toCsv(items, zone)
        val parsed = CsvImporter.parse(csv)
        assertEquals(0, parsed.skippedRows)
        assertEquals(4, parsed.entries.size)

        val gymRow = parsed.entries.first { it.title == "Gym, \"leg day\"" }
        assertEquals(LogType.MOMENT, gymRow.type)
        assertEquals(gym.start, gymRow.start)
        assertEquals(gym.end, gymRow.end)
        assertEquals(listOf("Work"), gymRow.tagNames)

        val studyRow = parsed.entries.first { it.title == "Study" }
        assertEquals(LogType.MOMENT, studyRow.type)
        assertNull(studyRow.end)

        val formulaRow = parsed.entries.first { it.title == "+10 pushups" }
        assertEquals("-5kg goal", formulaRow.description)
        assertEquals(listOf("Travel", "Work"), formulaRow.tagNames.sorted())
    }

    @Test fun `csv import skips malformed rows safely`() {
        val csv = """
            type,title,description,start,end,duration_minutes,tags
            moment,Valid,,2026-12-01T09:00:00Z,,,
            moment,,,2026-12-01T09:00:00Z,,,
            session,Reversed,,2026-12-01T10:00:00Z,2026-12-01T09:00:00Z,,
            unknown,BadType,,2026-12-01T09:00:00Z,,,
        """.trimIndent()
        val parsed = CsvImporter.parse(csv)
        assertEquals(1, parsed.entries.size)
        assertEquals("Valid", parsed.entries.single().title)
        assertEquals(3, parsed.skippedRows)
    }

    @Test fun `place validation rejects NaN and oversized inputs`() {
        val nan = SavedPlace(name = "Home", latitude = Double.NaN, longitude = 78.0, enterTitle = "Reached home", exitTitle = null)
        assertEquals("Latitude must be between -90 and 90", nan.validate())
        val longTitle = LogDraft(type = LogType.THING, title = "a".repeat(200), description = null, start = now, end = null, tagIds = emptySet())
        assertTrue(longTitle.validate()!!.contains("too long"))
    }

    @Test fun `title autocomplete hides on empty click, ranks time-of-day inline hint, and filters on typing`() {
        val logs = listOf(
            moment(1, "System study", at(2026, 11, 20, 9, 0), at(2026, 11, 20, 10, 0), listOf(work)),
            moment(2, "Study math", at(2026, 11, 25, 9, 0), at(2026, 11, 25, 10, 0), listOf(work)),
            moment(3, "Study math", at(2026, 11, 28, 9, 0), at(2026, 11, 28, 10, 0), listOf(travel)),
            moment(4, "Night reading", at(2026, 11, 27, 22, 0), at(2026, 11, 27, 22, 45)),
            moment(5, "Night reading", at(2026, 11, 29, 22, 15), at(2026, 11, 29, 23, 0)),
            moment(6, "Study physics", at(2026, 11, 29, 9, 0), at(2026, 11, 29, 10, 0)),
            thing(7, "Study note", at(2026, 12, 1, 9, 0)),
        )
        val suggestions = logs.buildTitleSuggestions(LogType.MOMENT, zone)
        // Empty query never pops a dropdown on click
        assertTrue(suggestions.matchQuery("").isEmpty())
        // Quiet inline suggestion adapts to the current hour of day (09:15 -> Study math; 22:10 -> Night reading)
        assertEquals("Study math", suggestions.bestInlineSuggestion(nowMinuteOfDay = 9 * 60 + 15)?.title)
        assertEquals("Night reading", suggestions.bestInlineSuggestion(nowMinuteOfDay = 22 * 60 + 10)?.title)
        // Typing "stu" prioritizes prefix matches ("Study math" x2 first, then "Study physics", then contains "System study")
        val matches = suggestions.matchQuery("stu", nowMinuteOfDay = 9 * 60 + 30)
        assertEquals(listOf("Study math", "Study physics", "System study"), matches.map { it.title })
        assertEquals(2, matches.first().count)
        assertEquals(setOf(travel.id), matches.first().lastTagIds)
        // Exact match hides itself so the dropdown closes cleanly once picked
        assertTrue(suggestions.matchQuery("study math").none { it.title == "Study math" })
    }

    @Test fun `accessory suggestions predict next activity, compute avg duration, and adapt to weekday vs weekend`() {
        val logs = listOf(
            // Mon & Tue: Gym -> Protein shake (within 20m)
            moment(1, "Gym", at(2026, 11, 23, 7, 0), at(2026, 11, 23, 8, 0), listOf(work)), // Mon
            thing(2, "Protein shake", at(2026, 11, 23, 8, 15), listOf(work)),
            moment(3, "Gym", at(2026, 11, 24, 7, 0), at(2026, 11, 24, 7, 40), listOf(work)), // Tue (avg 50m)
            thing(4, "Protein shake", at(2026, 11, 24, 7, 55), listOf(work)),
            // Weekday standup vs weekend hike (same 09:00 hour)
            moment(5, "Standup", at(2026, 11, 23, 9, 0), at(2026, 11, 23, 9, 20), listOf(work)), // Mon
            moment(6, "Standup", at(2026, 11, 24, 9, 0), at(2026, 11, 24, 9, 20), listOf(work)), // Tue
            moment(7, "Standup", at(2026, 11, 25, 9, 0), at(2026, 11, 25, 9, 20), listOf(work)), // Wed
            moment(8, "Long hike", at(2026, 11, 21, 9, 0), at(2026, 11, 21, 11, 0), listOf(travel)), // Sat
            moment(9, "Long hike", at(2026, 11, 22, 9, 0), at(2026, 11, 22, 11, 0), listOf(travel)), // Sun
            moment(10, "Long hike", at(2026, 11, 28, 9, 0), at(2026, 11, 28, 11, 0), listOf(travel)), // Sat
        )
        val sessionSugg = logs.buildTitleSuggestions(LogType.MOMENT, zone)
        val momentSugg = logs.buildTitleSuggestions(LogType.THING, zone)

        // Average duration calculated cleanly for completed sessions
        assertEquals(50L, sessionSugg.first { it.title == "Gym" }.avgDurationMinutes)

        // Markov transition boosts "Protein shake" right after finishing "Gym"
        val afterGym = momentSugg.accessorySuggestions(
            query = "",
            nowMinuteOfDay = 8 * 60 + 5,
            isWeekend = false,
            recentAnchorTitle = "Gym",
        )
        assertEquals("Protein shake", afterGym.first().suggestion.title)
        assertTrue(afterGym.first().isPredictedNext)

        // Same hour (09:00): weekday prioritizes Standup, weekend prioritizes Long hike
        val weekdayTop = sessionSugg.accessorySuggestions(query = "", nowMinuteOfDay = 9 * 60, isWeekend = false)
        val weekendTop = sessionSugg.accessorySuggestions(query = "", nowMinuteOfDay = 9 * 60, isWeekend = true)
        assertEquals("Standup", weekdayTop.first().suggestion.title)
        assertEquals("Long hike", weekendTop.first().suggestion.title)
    }
}

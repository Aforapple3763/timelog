package com.timelog.ui.main

import com.timelog.data.AppAccent
import com.timelog.data.AppSettings
import com.timelog.data.DocumentWriter
import com.timelog.data.ImportSummary
import com.timelog.data.LogRepository
import com.timelog.data.PlaceRepository
import com.timelog.data.SettingsRepository
import com.timelog.data.ThemeMode
import com.timelog.data.db.LogType
import com.timelog.domain.CsvExporter
import com.timelog.domain.DateRangeFilter
import com.timelog.domain.ImportedLog
import com.timelog.domain.LogDraft
import com.timelog.domain.LogFilter
import com.timelog.domain.LogItem
import com.timelog.domain.SavedPlace
import com.timelog.domain.Tag
import com.timelog.domain.TypeFilter
import com.timelog.system.GeofenceController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val now = Instant.parse("2026-12-01T08:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("UTC"))
    private lateinit var repo: FakeLogRepository
    private lateinit var places: FakePlaceRepository
    private lateinit var settings: FakeSettingsRepository
    private lateinit var geofences: FakeGeofenceController
    private lateinit var vm: MainViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repo = FakeLogRepository(clock)
        places = FakePlaceRepository()
        settings = FakeSettingsRepository()
        geofences = FakeGeofenceController()
        vm = MainViewModel(repo, places, settings, FakeWriter(), geofences, clock)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun draft(type: LogType, title: String, start: Instant = now.minusSeconds(3600), end: Instant? = null) =
        LogDraft(type = type, title = title, description = null, start = start, end = end, tagIds = emptySet())

    @Test fun `saved logs appear grouped and filterable`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.save(draft(LogType.THING, "Reached home"))
        vm.save(draft(LogType.MOMENT, "Journey", end = now))
        assertEquals(2, vm.state.value.totalCount)
        assertEquals(2, vm.state.value.sections.sumOf { it.items.size })

        vm.applyFilter(LogFilter(type = TypeFilter.THINGS))
        assertEquals(listOf("Reached home"), vm.state.value.sections.flatMap { it.items }.map { it.title })

        vm.clearFilters()
        vm.setQuery("journ")
        assertEquals(listOf("Journey"), vm.state.value.sections.flatMap { it.items }.map { it.title })
    }

    @Test fun `invalid draft is rejected with a message`() = runTest {
        vm.save(draft(LogType.THING, "   "))
        assertEquals(UiEvent.Message("Title is required"), vm.events.first())
        assertTrue(repo.items.value.isEmpty())
    }

    @Test fun `stop sets point B on a running moment and can be undone`() = runTest {
        vm.save(draft(LogType.MOMENT, "Study"))
        val running = repo.items.value.single()
        assertTrue(running.isRunning)
        vm.stopMoment(running)
        assertEquals(now, repo.items.value.single().end)
        val stopped = vm.events.first() as UiEvent.Stopped
        vm.resumeMoment(stopped.item.id)
        assertTrue(repo.items.value.single().isRunning)
    }

    @Test fun `overnight running sessions are pinned to runningLogs above day sections`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.save(draft(LogType.MOMENT, "Overnight work", start = now.minusSeconds(24 * 3600), end = null))
        vm.save(draft(LogType.THING, "Morning coffee", start = now))
        assertEquals(listOf("Overnight work"), vm.state.value.runningLogs.map { it.title })
        assertEquals(listOf("Morning coffee"), vm.state.value.sections.flatMap { it.items }.map { it.title })
    }

    @Test fun `repeat log creates a fresh entry at now and supports undo`() = runTest {
        val tag = vm.createTag("Focus", 0)!!
        vm.save(
            LogDraft(
                type = LogType.MOMENT,
                title = "Deep work",
                description = "Chapter 4",
                start = now.minusSeconds(7200),
                end = now.minusSeconds(3600),
                tagIds = setOf(tag.id),
            ),
        )
        val finished = repo.items.value.single()
        vm.repeatLog(finished)
        assertEquals(2, repo.items.value.size)
        val repeated = vm.events.first() as UiEvent.Repeated
        val newest = repo.items.value.first { it.id == repeated.id }
        assertEquals("Deep work", newest.title)
        assertEquals("Chapter 4", newest.description)
        assertEquals(now, newest.start)
        assertTrue(newest.isRunning)
        assertEquals(listOf(tag), newest.tags)

        // Repeating again while the same session is already running does not spawn a duplicate timer
        vm.repeatLog(finished)
        assertEquals(2, repo.items.value.size)
        assertEquals(UiEvent.Message("\"Deep work\" is already running"), vm.events.first())

        vm.undoRepeat(repeated.id)
        assertEquals(1, repo.items.value.size)
    }

    @Test fun `import csv restores logs, deduplicates re-imports, and updates default purple accent`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        assertEquals(AppAccent.PURPLE, vm.state.value.settings.accent)
        vm.setAccent(AppAccent.RED)
        assertEquals(AppAccent.RED, vm.state.value.settings.accent)

        val csv = CsvExporter.toCsv(
            listOf(
                LogItem(1, LogType.THING, "Reached home", null, now, null, listOf(Tag(1, "Travel", 0)), now),
            ),
            ZoneId.of("UTC"),
        )
        val writer = FakeWriter(nextReadText = csv)
        val importVm = MainViewModel(repo, places, settings, writer, geofences, clock)
        importVm.openSettings()
        importVm.importCsv("content://test/backup.csv")
        assertEquals(DialogState.None, importVm.dialog.value)
        assertEquals(UiEvent.Message("Imported 1 log"), importVm.events.first())
        assertEquals(1, repo.items.value.size)

        // Second import skips duplicate cleanly
        importVm.importCsv("content://test/backup.csv")
        assertEquals(UiEvent.Message("All 1 logs already exist"), importVm.events.first())
        assertEquals(1, repo.items.value.size)
    }

    @Test fun `delete can be undone`() = runTest {
        vm.save(draft(LogType.THING, "Started the journey"))
        val item = repo.items.value.single()
        vm.delete(item.id)
        assertTrue(repo.items.value.isEmpty())
        val event = vm.events.first() as UiEvent.Deleted
        vm.restore(event.item)
        assertEquals(item, repo.items.value.single())
    }

    @Test fun `deleted tag is dropped from the active filter`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        val tag = vm.createTag("Travel", 0)!!
        vm.applyFilter(LogFilter(tagIds = setOf(tag.id)))
        assertTrue(vm.state.value.filter.hasFilters)
        vm.deleteTag(tag)
        assertTrue(vm.state.value.filter.tagIds.isEmpty())
    }

    @Test fun `export writes csv, closes settings, and reports count`() = runTest {
        val writer = FakeWriter()
        val exportVm = MainViewModel(repo, places, settings, writer, geofences, clock)
        exportVm.save(draft(LogType.THING, "Reached home"))
        exportVm.openSettings()
        exportVm.exportCsv("content://test/export.csv")
        assertEquals(DialogState.None, exportVm.dialog.value)
        assertEquals(UiEvent.Message("Exported 1 log"), exportVm.events.first())
        assertTrue(writer.lastText!!.contains("Reached home"))
    }

    @Test fun `saving a place syncs geofences and filterToDay sets custom single-day range`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        vm.savePlace(SavedPlace(name = "Home", latitude = 17.4, longitude = 78.5, enterTitle = "Reached home", exitTitle = "Left home"))
        assertEquals(1, vm.state.value.places.size)
        assertEquals(1, geofences.lastSyncedCount)

        val day = LocalDate.of(2026, 12, 1)
        vm.filterToDay(day)
        assertEquals(DateRangeFilter.Custom(day, day), vm.state.value.filter.range)

        vm.setAccent(AppAccent.MONO)
        assertEquals(AppAccent.MONO, vm.state.value.settings.accent)

        vm.openOnboarding()
        assertEquals(DialogState.Onboarding, vm.dialog.value)
        vm.dismissOnboarding()
        assertEquals(DialogState.None, vm.dialog.value)
        assertTrue(vm.state.value.settings.onboardingSeen)

        // Insights accepts an initial date (tappable day headers) and NewLog accepts prefilled gap windows
        vm.openInsights(day)
        assertEquals(DialogState.Insights(day), vm.dialog.value)
        val gapStart = now.minusSeconds(3600)
        val gapEnd = now.minusSeconds(1800)
        vm.openNewLog(type = LogType.MOMENT, prefillStart = gapStart, prefillEnd = gapEnd)
        assertEquals(
            DialogState.NewLog(initialType = LogType.MOMENT, prefillStart = gapStart, prefillEnd = gapEnd),
            vm.dialog.value,
        )

        // Running-session notification "Edit" deep-link opens EditLog directly by ID
        vm.save(draft(LogType.MOMENT, "Deep focus"))
        val saved = repo.items.value.first { it.title == "Deep focus" }
        vm.openEditById(saved.id)
        assertEquals(DialogState.EditLog(saved), vm.dialog.value)
    }
}

private class FakeLogRepository(private val clock: Clock) : LogRepository {
    val items = MutableStateFlow<List<LogItem>>(emptyList())
    private val tagList = MutableStateFlow<List<Tag>>(emptyList())
    private var nextId = 1L

    override val logs: Flow<List<LogItem>> = items.map { l -> l.sortedByDescending { it.start } }
    override val tags: Flow<List<Tag>> = tagList
    override fun recentTitles(type: LogType, limit: Int) = items.map { l -> l.filter { it.type == type }.map { it.title } }

    override suspend fun save(draft: LogDraft): Long {
        val d = draft.normalized()
        val id = if (d.id == 0L) nextId++ else d.id
        val item = LogItem(id, d.type, d.title, d.description, d.start, d.end, tagList.value.filter { it.id in d.tagIds }, clock.instant())
        items.update { l -> l.filterNot { it.id == id } + item }
        return id
    }

    override suspend fun stopMoment(id: Long, end: Instant) =
        items.update { l -> l.map { if (it.id == id) it.copy(end = end) else it } }

    override suspend fun resumeMoment(id: Long) =
        items.update { l -> l.map { if (it.id == id) it.copy(end = null) else it } }

    override suspend fun delete(id: Long): LogItem? {
        val found = items.value.find { it.id == id } ?: return null
        items.update { l -> l - found }
        return found
    }

    override suspend fun restore(item: LogItem) = items.update { it + item }
    override suspend fun allLogs() = items.value

    override suspend fun importLogs(entries: List<ImportedLog>): ImportSummary {
        var imported = 0
        var duplicates = 0
        for (e in entries) {
            val dup = items.value.any { it.type == e.type && it.title == e.title && it.start == e.start && it.end == e.end }
            if (dup) {
                duplicates++
                continue
            }
            val tags = e.tagNames.map { name ->
                tagList.value.find { it.name.equals(name, ignoreCase = true) } ?: addTag(name, 0)
            }
            save(LogDraft(type = e.type, title = e.title, description = e.description, start = e.start, end = e.end, tagIds = tags.mapTo(HashSet()) { it.id }))
            imported++
        }
        return ImportSummary(imported, duplicates)
    }

    override suspend fun addTag(name: String, color: Int): Tag =
        Tag(nextId++, name, color).also { t -> tagList.update { it + t } }

    override suspend fun updateTag(tag: Tag) = tagList.update { l -> l.map { if (it.id == tag.id) tag else it } }
    override suspend fun deleteTag(tag: Tag) = tagList.update { it - tag }
}

private class FakePlaceRepository : PlaceRepository {
    private val list = MutableStateFlow<List<SavedPlace>>(emptyList())
    private var nextId = 1L
    override val places: Flow<List<SavedPlace>> = list
    override suspend fun getEnabled(): List<SavedPlace> = list.value.filter { it.enabled }
    override suspend fun getById(id: Long): SavedPlace? = list.value.find { it.id == id }
    override suspend fun save(place: SavedPlace): Long {
        val id = if (place.id == 0L) nextId++ else place.id
        val saved = place.copy(id = id)
        list.update { it.filterNot { p -> p.id == id } + saved }
        return id
    }
    override suspend fun setEnabled(id: Long, enabled: Boolean) =
        list.update { l -> l.map { if (it.id == id) it.copy(enabled = enabled) else it } }
    override suspend fun delete(id: Long) = list.update { l -> l.filterNot { it.id == id } }
}

private class FakeSettingsRepository : SettingsRepository {
    private val state = MutableStateFlow(AppSettings())
    override val settings: Flow<AppSettings> = state
    override suspend fun setThemeMode(mode: ThemeMode) = state.update { it.copy(themeMode = mode) }
    override suspend fun setAccent(accent: AppAccent) = state.update { it.copy(accent = accent) }
    override suspend fun setUse24h(value: Boolean) = state.update { it.copy(use24h = value) }
    override suspend fun setOnboardingSeen(seen: Boolean) = state.update { it.copy(onboardingSeen = seen) }
}

private class FakeWriter(var nextReadText: String = "") : DocumentWriter {
    var lastText: String? = null
    override suspend fun writeText(uri: String, text: String) {
        lastText = text
    }
    override suspend fun readText(uri: String): String = nextReadText
}

private class FakeGeofenceController : GeofenceController {
    var lastSyncedCount: Int = 0
    override fun hasLocationPermission(): Boolean = true
    override fun hasBackgroundLocationPermission(): Boolean = true
    override suspend fun syncGeofences(places: List<SavedPlace>): Result<Int> {
        lastSyncedCount = places.count { it.enabled }
        return Result.success(lastSyncedCount)
    }
    override suspend fun currentLocation(): Pair<Double, Double> = 17.4 to 78.5
    override fun sendTestNotification(place: SavedPlace): Boolean = true
}

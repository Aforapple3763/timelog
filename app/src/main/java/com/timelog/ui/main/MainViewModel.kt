package com.timelog.ui.main

import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.timelog.data.AppAccent
import com.timelog.data.AppSettings
import com.timelog.data.DocumentWriter
import com.timelog.data.LogRepository
import com.timelog.data.PlaceRepository
import com.timelog.data.SettingsRepository
import com.timelog.data.ThemeMode
import com.timelog.data.db.LogType
import com.timelog.domain.CsvExporter
import com.timelog.domain.CsvImporter
import com.timelog.domain.DateRangeFilter
import com.timelog.domain.DaySection
import com.timelog.domain.InsightsCalculator
import com.timelog.domain.LogDraft
import com.timelog.domain.LogFilter
import com.timelog.domain.LogItem
import com.timelog.domain.SavedPlace
import com.timelog.domain.Tag
import com.timelog.domain.TitleSuggestion
import com.timelog.domain.TodayGlance
import com.timelog.domain.applyFilter
import com.timelog.domain.buildTitleSuggestions
import com.timelog.domain.groupByDay
import com.timelog.system.GeofenceController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class MainUiState(
    val loading: Boolean = true,
    val allLogs: List<LogItem> = emptyList(),
    val runningLogs: List<LogItem> = emptyList(),
    val sections: List<DaySection> = emptyList(),
    val totalCount: Int = 0,
    val todayGlance: TodayGlance = TodayGlance(0, 0, 0, false, 0, List(7) { 0f }, List(7) { "" }),
    val tags: List<Tag> = emptyList(),
    val places: List<SavedPlace> = emptyList(),
    val sessionSuggestions: List<TitleSuggestion> = emptyList(),
    val momentSuggestions: List<TitleSuggestion> = emptyList(),
    val recentAnchorTitle: String? = null,
    val filter: LogFilter = LogFilter(),
    val settings: AppSettings = AppSettings(),
)

/** Which popup is on top of the single main screen. */
sealed interface DialogState {
    data object None : DialogState
    data class NewLog(
        val initialType: LogType = LogType.MOMENT,
        val prefillTitle: String? = null,
        val prefillTagId: Long? = null,
        val prefillStart: Instant? = null,
        val prefillEnd: Instant? = null,
    ) : DialogState
    data class EditLog(val item: LogItem) : DialogState
    data object Filter : DialogState
    data class Insights(val initialDate: LocalDate? = null) : DialogState
    data object Settings : DialogState
    data object Onboarding : DialogState
}

sealed interface UiEvent {
    data class Deleted(val item: LogItem) : UiEvent
    data class Stopped(val item: LogItem) : UiEvent
    data class Repeated(val id: Long, val title: String, val isSession: Boolean) : UiEvent
    data class Message(val text: String) : UiEvent
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: LogRepository,
    private val placeRepository: PlaceRepository,
    private val settingsRepository: SettingsRepository,
    private val documentWriter: DocumentWriter,
    private val geofences: GeofenceController,
    private val clock: Clock,
) : ViewModel() {

    private val filter = MutableStateFlow(LogFilter())

    private val _dialog = MutableStateFlow<DialogState>(DialogState.None)
    val dialog: StateFlow<DialogState> = _dialog.asStateFlow()

    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    val state: StateFlow<MainUiState> = combine(
        repository.logs,
        repository.tags,
        placeRepository.places,
        filter,
        settingsRepository.settings,
    ) { logs, tags, places, f, settings ->
        val existing = tags.mapTo(HashSet()) { it.id }
        val cleanFilter = if (f.tagIds.all { it in existing }) f else f.copy(tagIds = f.tagIds intersect existing)
        val zone = ZoneId.systemDefault()
        val nowInstant = clock.instant()
        val visible = logs.applyFilter(cleanFilter, now = nowInstant, zone = zone)
        val (running, finished) = visible.partition { it.isRunning }
        val recentAnchor = logs
            .asSequence()
            .filter { !it.isRunning && it.title.isNotBlank() }
            .map { it to (it.end ?: it.start) }
            .filter { (_, finishedAt) ->
                val minsAgo = java.time.Duration.between(finishedAt, nowInstant).toMinutes()
                minsAgo in 0L..90L
            }
            .maxByOrNull { (_, finishedAt) -> finishedAt }
            ?.first
            ?.title
        MainUiState(
            loading = false,
            allLogs = logs,
            runningLogs = running.sortedByDescending { it.start },
            sections = finished.groupByDay(zone),
            totalCount = logs.size,
            todayGlance = InsightsCalculator.todayGlance(logs, now = nowInstant, zone = zone),
            tags = tags,
            places = places,
            sessionSuggestions = logs.buildTitleSuggestions(LogType.MOMENT, zone),
            momentSuggestions = logs.buildTitleSuggestions(LogType.THING, zone),
            recentAnchorTitle = recentAnchor,
            filter = cleanFilter,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState())

    fun now(): Instant = clock.instant()

    // --- popups & deep links ----------------------------------------------------------------
    fun openNewLog(
        type: LogType = LogType.MOMENT,
        prefillTitle: String? = null,
        prefillTagId: Long? = null,
        prefillStart: Instant? = null,
        prefillEnd: Instant? = null,
    ) = _dialog.update { DialogState.NewLog(type, prefillTitle, prefillTagId, prefillStart, prefillEnd) }

    fun openEdit(item: LogItem) = _dialog.update { DialogState.EditLog(item) }
    fun openEditById(id: Long) {
        viewModelScope.launch {
            repository.allLogs().firstOrNull { it.id == id }?.let { openEdit(it) }
        }
    }
    fun openFilter() = _dialog.update { DialogState.Filter }
    fun openInsights(date: LocalDate? = null) = _dialog.update { DialogState.Insights(date) }
    fun openSettings() = _dialog.update { DialogState.Settings }
    fun openOnboarding() = _dialog.update { DialogState.Onboarding }
    fun closeDialog() = _dialog.update { DialogState.None }

    fun dismissOnboarding() {
        _dialog.update { if (it == DialogState.Onboarding) DialogState.None else it }
        viewModelScope.launch { settingsRepository.setOnboardingSeen(true) }
    }

    // --- search & filter --------------------------------------------------------------------
    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun applyFilter(newFilter: LogFilter) = filter.update { newFilter.copy(query = it.query) }
    fun filterToDay(date: LocalDate) = filter.update { LogFilter(range = DateRangeFilter.Custom(date, date)) }
    fun clearFilters() = filter.update { LogFilter(query = it.query) }

    // --- logs -------------------------------------------------------------------------------
    fun save(draft: LogDraft) {
        val error = draft.normalized().validate()
        if (error != null) {
            _events.trySend(UiEvent.Message(error))
            return
        }
        viewModelScope.launch {
            repository.save(draft)
            closeDialog()
        }
    }

    fun stopMoment(item: LogItem) {
        viewModelScope.launch {
            repository.stopMoment(item.id, maxOf(clock.instant(), item.start))
            _events.send(UiEvent.Stopped(item))
        }
    }

    fun resumeMoment(id: Long) {
        viewModelScope.launch { repository.resumeMoment(id) }
    }

    fun repeatLog(item: LogItem) {
        viewModelScope.launch {
            if (item.isMoment) {
                val alreadyRunning = repository.allLogs().any {
                    it.isRunning && it.title.equals(item.title, ignoreCase = true)
                }
                if (alreadyRunning) {
                    if (_dialog.value is DialogState.EditLog) closeDialog()
                    _events.send(UiEvent.Message("\"${item.title}\" is already running"))
                    return@launch
                }
            }
            val newId = repository.save(
                LogDraft(
                    type = item.type,
                    title = item.title,
                    description = item.description,
                    start = clock.instant(),
                    end = null,
                    tagIds = item.tags.mapTo(HashSet()) { it.id },
                ),
            )
            if (_dialog.value is DialogState.EditLog) closeDialog()
            _events.send(UiEvent.Repeated(newId, item.title, item.isMoment))
        }
    }

    fun undoRepeat(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.delete(id)?.let { _events.send(UiEvent.Deleted(it)) }
            if (_dialog.value is DialogState.EditLog) closeDialog()
        }
    }

    fun restore(item: LogItem) {
        viewModelScope.launch { repository.restore(item) }
    }

    // --- tags -------------------------------------------------------------------------------
    suspend fun createTag(name: String, color: Int): Tag? = runCatching { repository.addTag(name, color) }
        .onFailure { _events.send(UiEvent.Message(it.message ?: "Could not create tag")) }
        .getOrNull()

    fun addTag(name: String, color: Int) {
        viewModelScope.launch { createTag(name, color) }
    }

    fun updateTag(tag: Tag) {
        viewModelScope.launch {
            try {
                repository.updateTag(tag)
            } catch (e: SQLiteConstraintException) {
                _events.send(UiEvent.Message("A tag named \"${tag.name}\" already exists"))
            }
        }
    }

    fun deleteTag(tag: Tag) {
        viewModelScope.launch { repository.deleteTag(tag) }
    }

    // --- places & geofences -----------------------------------------------------------------
    fun hasLocationPermission(): Boolean = geofences.hasLocationPermission()
    fun hasBackgroundLocationPermission(): Boolean = geofences.hasBackgroundLocationPermission()

    suspend fun currentLocation(): Pair<Double, Double>? = geofences.currentLocation()

    fun savePlace(place: SavedPlace) {
        val err = place.validate()
        if (err != null) {
            _events.trySend(UiEvent.Message(err))
            return
        }
        viewModelScope.launch {
            placeRepository.save(place)
            syncAllGeofences(silentIfNoPermission = true)
        }
    }

    fun togglePlace(place: SavedPlace, enabled: Boolean) {
        viewModelScope.launch {
            placeRepository.setEnabled(place.id, enabled)
            syncAllGeofences(silentIfNoPermission = true)
        }
    }

    fun deletePlace(place: SavedPlace) {
        viewModelScope.launch {
            placeRepository.delete(place.id)
            syncAllGeofences(silentIfNoPermission = true)
        }
    }

    fun syncAllGeofences(silentIfNoPermission: Boolean = false) {
        viewModelScope.launch {
            val enabled = placeRepository.getEnabled()
            val result = geofences.syncGeofences(enabled)
            if (result.isFailure && !silentIfNoPermission) {
                _events.send(UiEvent.Message(result.exceptionOrNull()?.message ?: "Could not sync geofences"))
            }
        }
    }

    fun testPlaceNotification(place: SavedPlace) {
        viewModelScope.launch {
            val posted = geofences.sendTestNotification(place)
            closeDialog()
            _events.send(
                UiEvent.Message(
                    if (posted) "Sent arrival alert for \"${place.name}\""
                    else "Enable notification permission to test alerts",
                ),
            )
        }
    }

    // --- settings ---------------------------------------------------------------------------
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    fun setAccent(accent: AppAccent) = viewModelScope.launch { settingsRepository.setAccent(accent) }
    fun setUse24h(value: Boolean) = viewModelScope.launch { settingsRepository.setUse24h(value) }

    fun exportCsv(uri: String) {
        viewModelScope.launch {
            val result = runCatching {
                val logs = repository.allLogs()
                val csv = CsvExporter.toCsv(logs)
                documentWriter.writeText(uri, csv)
                logs.size
            }
            closeDialog()
            _events.send(
                UiEvent.Message(
                    result.fold({ if (it == 1) "Exported 1 log" else "Exported $it logs" }, { "Export failed: ${it.message}" }),
                ),
            )
        }
    }

    fun importCsv(uri: String) {
        viewModelScope.launch {
            val result = runCatching {
                val text = documentWriter.readText(uri)
                val parsed = CsvImporter.parse(text)
                val summary = repository.importLogs(parsed.entries)
                summary to parsed.skippedRows
            }
            closeDialog()
            _events.send(
                UiEvent.Message(
                    result.fold(
                        onSuccess = { (summary, skipped) ->
                            when {
                                summary.imported == 0 && summary.duplicates > 0 ->
                                    "All ${summary.duplicates} logs already exist"
                                summary.imported == 0 ->
                                    "No valid logs found in CSV"
                                else -> buildString {
                                    append(if (summary.imported == 1) "Imported 1 log" else "Imported ${summary.imported} logs")
                                    if (summary.duplicates > 0) append(" (${summary.duplicates} skipped as duplicates)")
                                    else if (skipped > 0) append(" ($skipped invalid skipped)")
                                }
                            }
                        },
                        onFailure = { "Import failed: ${it.message}" },
                    ),
                ),
            )
        }
    }
}

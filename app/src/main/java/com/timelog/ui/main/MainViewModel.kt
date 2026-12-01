package com.timelog.ui.main

import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.timelog.data.AppSettings
import com.timelog.data.DocumentWriter
import com.timelog.data.LogRepository
import com.timelog.data.SettingsRepository
import com.timelog.data.ThemeMode
import com.timelog.data.db.LogType
import com.timelog.domain.CsvExporter
import com.timelog.domain.DaySection
import com.timelog.domain.LogDraft
import com.timelog.domain.LogFilter
import com.timelog.domain.LogItem
import com.timelog.domain.Tag
import com.timelog.domain.applyFilter
import com.timelog.domain.groupByDay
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
import java.time.ZoneId
import javax.inject.Inject

data class MainUiState(
    val loading: Boolean = true,
    val sections: List<DaySection> = emptyList(),
    val totalCount: Int = 0,
    val tags: List<Tag> = emptyList(),
    val filter: LogFilter = LogFilter(),
    val settings: AppSettings = AppSettings(),
)

/** Which popup is on top of the single main screen. */
sealed interface DialogState {
    data object None : DialogState
    data object NewLog : DialogState
    data class EditLog(val item: LogItem) : DialogState
    data object Filter : DialogState
    data object Settings : DialogState
}

sealed interface UiEvent {
    data class Deleted(val item: LogItem) : UiEvent
    data class Message(val text: String) : UiEvent
}

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: LogRepository,
    private val settingsRepository: SettingsRepository,
    private val documentWriter: DocumentWriter,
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
        filter,
        settingsRepository.settings,
    ) { logs, tags, f, settings ->
        // Drop filter tags that no longer exist (e.g. deleted in Settings).
        val existing = tags.mapTo(HashSet()) { it.id }
        val cleanFilter = if (f.tagIds.all { it in existing }) f else f.copy(tagIds = f.tagIds intersect existing)
        val zone = ZoneId.systemDefault()
        val visible = logs.applyFilter(cleanFilter, now = clock.instant(), zone = zone)
        MainUiState(
            loading = false,
            sections = visible.groupByDay(zone),
            totalCount = logs.size,
            tags = tags,
            filter = cleanFilter,
            settings = settings,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState())

    val recentThingTitles: StateFlow<List<String>> = repository.recentTitles(LogType.THING)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recentMomentTitles: StateFlow<List<String>> = repository.recentTitles(LogType.MOMENT)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // First launch: give the account an automatically generated picture.
        viewModelScope.launch { settingsRepository.ensureAvatarSeed() }
    }

    fun now(): Instant = clock.instant()

    // --- popups -----------------------------------------------------------------------------
    fun openNewLog() = _dialog.update { DialogState.NewLog }
    fun openEdit(item: LogItem) = _dialog.update { DialogState.EditLog(item) }
    fun openFilter() = _dialog.update { DialogState.Filter }
    fun openSettings() = _dialog.update { DialogState.Settings }
    fun closeDialog() = _dialog.update { DialogState.None }

    // --- search & filter --------------------------------------------------------------------
    fun setQuery(query: String) = filter.update { it.copy(query = query) }
    fun applyFilter(newFilter: LogFilter) = filter.update { newFilter.copy(query = it.query) }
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
        viewModelScope.launch { repository.stopMoment(item.id, maxOf(clock.instant(), item.start)) }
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

    // --- settings ---------------------------------------------------------------------------
    fun regenerateAvatar() = viewModelScope.launch { settingsRepository.regenerateAvatar() }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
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
}

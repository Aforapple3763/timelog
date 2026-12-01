package com.timelog.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.timelog.R
import com.timelog.domain.DateRangeFilter
import com.timelog.domain.Formatters
import com.timelog.domain.LogFilter
import com.timelog.domain.LogItem
import com.timelog.domain.TodayGlance
import com.timelog.domain.TypeFilter
import com.timelog.ui.components.IdenticonAvatar
import com.timelog.ui.filter.FilterDialog
import com.timelog.ui.insights.InsightsDialog
import com.timelog.ui.logdialog.LogDialog
import com.timelog.ui.settings.SettingsDialog
import kotlinx.coroutines.flow.collectLatest
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val recentThings by viewModel.recentThingTitles.collectAsStateWithLifecycle()
    val recentMoments by viewModel.recentMomentTitles.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    // When a popup closes, don't let focus jump back into the search field.
    LaunchedEffect(dialog) {
        if (dialog == DialogState.None) focusManager.clearFocus()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is UiEvent.Message -> snackbar.showSnackbar(event.text)
                is UiEvent.Deleted -> {
                    val result = snackbar.showSnackbar(
                        message = "Deleted \"${event.item.title}\"",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.restore(event.item)
                }
            }
        }
    }

    MainContent(
        state = state,
        snackbar = snackbar,
        onQueryChange = viewModel::setQuery,
        onFilterClick = viewModel::openFilter,
        onInsightsClick = viewModel::openInsights,
        onSettingsClick = viewModel::openSettings,
        onClearFilters = viewModel::clearFilters,
        onAdd = { viewModel.openNewLog() },
        onOpen = viewModel::openEdit,
        onStop = viewModel::stopMoment,
        onDelete = { viewModel.delete(it.id) },
    )

    when (val d = dialog) {
        DialogState.None -> Unit
        is DialogState.NewLog -> LogDialog(
            editing = null,
            initialType = d.initialType,
            prefillTitle = d.prefillTitle,
            prefillTagId = d.prefillTagId,
            now = remember(d) { viewModel.now() },
            tags = state.tags,
            recentThingTitles = recentThings,
            recentMomentTitles = recentMoments,
            use24h = state.settings.use24h,
            onCreateTag = viewModel::createTag,
            onSave = viewModel::save,
            onDelete = { viewModel.delete(it) },
            onDismiss = viewModel::closeDialog,
        )
        is DialogState.EditLog -> LogDialog(
            editing = d.item,
            now = remember(d) { viewModel.now() },
            tags = state.tags,
            recentThingTitles = recentThings,
            recentMomentTitles = recentMoments,
            use24h = state.settings.use24h,
            onCreateTag = viewModel::createTag,
            onSave = viewModel::save,
            onDelete = { viewModel.delete(it) },
            onDismiss = viewModel::closeDialog,
        )
        DialogState.Filter -> FilterDialog(
            filter = state.filter,
            tags = state.tags,
            onApply = { viewModel.applyFilter(it); viewModel.closeDialog() },
            onDismiss = viewModel::closeDialog,
        )
        DialogState.Insights -> InsightsDialog(
            logs = state.allLogs,
            now = remember(d) { viewModel.now() },
            use24h = state.settings.use24h,
            onFilterDay = viewModel::filterToDay,
            onDismiss = viewModel::closeDialog,
        )
        DialogState.Settings -> SettingsDialog(
            settings = state.settings,
            tags = state.tags,
            places = state.places,
            logCount = state.totalCount,
            hasLocationPermission = viewModel.hasLocationPermission(),
            hasBackgroundLocation = viewModel.hasBackgroundLocationPermission(),
            onCurrentLocation = viewModel::currentLocation,
            onSavePlace = viewModel::savePlace,
            onTogglePlace = viewModel::togglePlace,
            onDeletePlace = viewModel::deletePlace,
            onTestPlace = viewModel::testPlaceNotification,
            onPermissionsUpdated = { viewModel.syncAllGeofences(silentIfNoPermission = true) },
            onRegenerateAvatar = { viewModel.regenerateAvatar() },
            onThemeMode = { viewModel.setThemeMode(it) },
            onUse24h = { viewModel.setUse24h(it) },
            onAddTag = viewModel::addTag,
            onUpdateTag = viewModel::updateTag,
            onDeleteTag = viewModel::deleteTag,
            onExport = { viewModel.exportCsv(it.toString()) },
            onDismiss = viewModel::closeDialog,
        )
    }
}

@Composable
fun MainContent(
    state: MainUiState,
    snackbar: SnackbarHostState,
    onQueryChange: (String) -> Unit,
    onFilterClick: () -> Unit,
    onInsightsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onClearFilters: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (LogItem) -> Unit,
    onStop: (LogItem) -> Unit,
    onDelete: (LogItem) -> Unit,
) {
    Scaffold(
        topBar = {
            TopBar(
                query = state.filter.query,
                onQueryChange = onQueryChange,
                hasFilters = state.filter.hasFilters,
                onFilterClick = onFilterClick,
                avatarSeed = state.settings.avatarSeed,
                onSettingsClick = onSettingsClick,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAdd,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(64.dp).testTag("add_log"),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New log", modifier = Modifier.size(28.dp))
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.filter.hasFilters) {
                ActiveFilterRow(state.filter, onFilterClick, onClearFilters)
            }
            when {
                state.loading -> Unit
                state.totalCount == 0 -> EmptyState(
                    illustration = R.drawable.ill_empty_history,
                    title = "No logs yet",
                    body = "Tap + to start a moment or log a thing,\nlike \"Reached home\".",
                )
                state.sections.isEmpty() -> EmptyState(
                    illustration = R.drawable.ill_empty_search,
                    title = "No matching logs",
                    body = "Try a different search or filter.",
                    action = if (state.filter.hasFilters) ({ TextButton(onClick = onClearFilters) { Text("Clear filters") } }) else null,
                )
                else -> LogList(state, onInsightsClick, onOpen, onStop, onDelete)
            }
        }
    }
}

@Composable
private fun TopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    hasFilters: Boolean,
    onFilterClick: () -> Unit,
    avatarSeed: Long?,
    onSettingsClick: () -> Unit,
) {
    // Search pill, filter circle, and avatar circle all share the exact same 48.dp height.
    val controlSize = 48.dp
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f).height(controlSize),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.fillMaxSize().padding(start = 16.dp, end = if (query.isNotEmpty()) 4.dp else 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "Search logs",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("search"),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Close, "Clear search", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Box(Modifier.size(controlSize)) {
            Surface(
                onClick = onFilterClick,
                shape = CircleShape,
                color = if (hasFilters) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxSize().testTag("filter"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.FilterList,
                        contentDescription = "Filter",
                        modifier = Modifier.size(22.dp),
                        tint = if (hasFilters) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (hasFilters) {
                Badge(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp))
            }
        }

        Box(
            Modifier
                .size(controlSize)
                .clip(CircleShape)
                .clickable(onClick = onSettingsClick)
                .semantics { contentDescription = "Settings" }
                .testTag("settings"),
            contentAlignment = Alignment.Center,
        ) {
            IdenticonAvatar(avatarSeed, size = controlSize)
        }
    }
}

/** Hero showcase card at the top of the list; taps through to Insights & Heatmap. */
@Composable
private fun TodayGlanceCard(
    glance: TodayGlance,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val barActive = MaterialTheme.colorScheme.primary
    val barMuted = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    val barEmpty = MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth().testTag("insights_card"),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "TODAY AT A GLANCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_insights_chart),
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "Insights",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    val timeText = when {
                        glance.momentMinutes > 0 -> Formatters.duration(Duration.ofMinutes(glance.momentMinutes))
                        glance.hasRunningMoment -> "Live"
                        else -> "0m"
                    }
                    Text(timeText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${glance.momentCount}M · ${glance.thingCount}T",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (glance.currentStreak > 0) {
                            Spacer(Modifier.width(10.dp))
                            Icon(
                                Icons.Outlined.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                "${glance.currentStreak}d",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // 7-day mini sparkbar
                Column(Modifier.width(126.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().height(34.dp)) {
                        val gap = 5.dp.toPx()
                        val barW = (size.width - gap * 6) / 7f
                        val radius = CornerRadius(barW / 2f, barW / 2f)
                        glance.last7Scores.forEachIndexed { idx, score ->
                            val x = idx * (barW + gap)
                            drawRoundRect(barEmpty, Offset(x, 0f), Size(barW, size.height), radius)
                            if (score > 0f) {
                                val h = (score * size.height).coerceAtLeast(6.dp.toPx())
                                val color = if (idx == glance.last7Scores.lastIndex) barActive else barMuted
                                drawRoundRect(color, Offset(x, size.height - h), Size(barW, h), radius)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        glance.last7Labels.forEachIndexed { idx, label ->
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (idx == glance.last7Labels.lastIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveFilterRow(filter: LogFilter, onEdit: () -> Unit, onClear: () -> Unit) {
    val parts = buildList {
        when (filter.type) {
            TypeFilter.ALL -> Unit
            TypeFilter.MOMENTS -> add("Moments")
            TypeFilter.THINGS -> add("Things")
        }
        if (filter.tagIds.isNotEmpty()) add(if (filter.tagIds.size == 1) "1 tag" else "${filter.tagIds.size} tags")
        when (val r = filter.range) {
            DateRangeFilter.AnyTime -> Unit
            DateRangeFilter.Today -> add("Today")
            DateRangeFilter.Last7Days -> add("Last 7 days")
            DateRangeFilter.Last30Days -> add("Last 30 days")
            is DateRangeFilter.Custom -> add("${Formatters.date(r.from)} – ${Formatters.date(r.to)}")
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
            Text(
                "Filtered: " + parts.joinToString(" · "),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        TextButton(onClick = onClear) { Text("Clear") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogList(
    state: MainUiState,
    onInsightsClick: () -> Unit,
    onOpen: (LogItem) -> Unit,
    onStop: (LogItem) -> Unit,
    onDelete: (LogItem) -> Unit,
) {
    val today = LocalDate.now()
    val now = Instant.now()
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("log_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!state.filter.isActive) {
            item(key = "today-glance", contentType = "glance") {
                TodayGlanceCard(glance = state.todayGlance, onClick = onInsightsClick)
            }
        }
        state.sections.forEach { section ->
            item(key = "day-${section.date}", contentType = "header") {
                val dayMins = section.items.filter { it.isMoment }.sumOf { it.duration(now)?.toMinutes() ?: 0L }
                val summary = buildString {
                    if (dayMins > 0) append(Formatters.duration(Duration.ofMinutes(dayMins))).append(" · ")
                    append(if (section.items.size == 1) "1 log" else "${section.items.size} logs")
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Formatters.dayLabel(section.date, today).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(section.items, key = { it.id }, contentType = { "log" }) { item ->
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        if (value == SwipeToDismissBoxValue.EndToStart) {
                            onDelete(item)
                            true
                        } else {
                            false
                        }
                    },
                )
                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = false,
                    modifier = Modifier.animateItem(),
                    backgroundContent = {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(24.dp))
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    },
                ) {
                    LogCard(
                        item = item,
                        use24h = state.settings.use24h,
                        onClick = { onOpen(item) },
                        onStop = { onStop(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    illustration: Int,
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(illustration),
            contentDescription = null,
            modifier = Modifier.width(180.dp).height(136.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let { Spacer(Modifier.height(8.dp)); it() }
        Spacer(Modifier.height(80.dp))
    }
}

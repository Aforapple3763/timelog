package com.timelog.ui.main

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.timelog.R
import com.timelog.data.db.LogType
import com.timelog.domain.DateRangeFilter
import com.timelog.domain.Formatters
import com.timelog.domain.LogFilter
import com.timelog.domain.LogItem
import com.timelog.domain.TypeFilter
import com.timelog.ui.filter.FilterDialog
import com.timelog.ui.insights.InsightsDialog
import com.timelog.ui.logdialog.LogDialog
import com.timelog.ui.onboarding.OnboardingSheet
import com.timelog.ui.settings.SettingsDialog
import com.timelog.ui.theme.MonoTimeStyle
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(dialog) {
        if (dialog == DialogState.None) focusManager.clearFocus()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            snackbar.currentSnackbarData?.dismiss()
            launch {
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
                    is UiEvent.Stopped -> {
                        val result = snackbar.showSnackbar(
                            message = "Stopped \"${event.item.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.resumeMoment(event.item.id)
                    }
                    is UiEvent.Repeated -> {
                        val verb = if (event.isSession) "Started" else "Logged"
                        val result = snackbar.showSnackbar(
                            message = "$verb \"${event.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.undoRepeat(event.id)
                    }
                }
            }
        }
    }

    val defaultLogType = remember(state.allLogs) {
        state.allLogs.firstOrNull()?.type ?: LogType.MOMENT
    }

    MainContent(
        state = state,
        defaultLogType = defaultLogType,
        snackbar = snackbar,
        onQueryChange = viewModel::setQuery,
        onFilterClick = viewModel::openFilter,
        onInsightsClick = viewModel::openInsights,
        onSettingsClick = viewModel::openSettings,
        onClearFilters = viewModel::clearFilters,
        onAddType = { viewModel.openNewLog(type = it) },
        onOpen = viewModel::openEdit,
        onStop = viewModel::stopMoment,
        onRepeat = viewModel::repeatLog,
        onDelete = { viewModel.delete(it.id) },
    )

    when (val d = dialog) {
        DialogState.None -> {
            if (!state.loading && !state.settings.onboardingSeen) {
                OnboardingSheet(onDismiss = viewModel::dismissOnboarding)
            }
        }
        DialogState.Onboarding -> OnboardingSheet(onDismiss = viewModel::dismissOnboarding)
        is DialogState.NewLog -> LogDialog(
            editing = null,
            initialType = d.initialType,
            prefillTitle = d.prefillTitle,
            prefillTagId = d.prefillTagId,
            now = remember(d) { viewModel.now() },
            tags = state.tags,
            sessionSuggestions = state.sessionSuggestions,
            momentSuggestions = state.momentSuggestions,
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
            sessionSuggestions = state.sessionSuggestions,
            momentSuggestions = state.momentSuggestions,
            use24h = state.settings.use24h,
            onCreateTag = viewModel::createTag,
            onSave = viewModel::save,
            onDelete = { viewModel.delete(it) },
            onRepeat = viewModel::repeatLog,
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
            checkLocationPermission = viewModel::hasLocationPermission,
            checkBackgroundLocation = viewModel::hasBackgroundLocationPermission,
            onCurrentLocation = viewModel::currentLocation,
            onSavePlace = viewModel::savePlace,
            onTogglePlace = viewModel::togglePlace,
            onDeletePlace = viewModel::deletePlace,
            onTestPlace = viewModel::testPlaceNotification,
            onPermissionsUpdated = { viewModel.syncAllGeofences(silentIfNoPermission = true) },
            onThemeMode = { viewModel.setThemeMode(it) },
            onAccent = { viewModel.setAccent(it) },
            onUse24h = { viewModel.setUse24h(it) },
            onAddTag = viewModel::addTag,
            onUpdateTag = viewModel::updateTag,
            onDeleteTag = viewModel::deleteTag,
            onExport = { viewModel.exportCsv(it.toString()) },
            onImport = { viewModel.importCsv(it.toString()) },
            onShowGuide = viewModel::openOnboarding,
            onDismiss = viewModel::closeDialog,
        )
    }
}

@Composable
fun MainContent(
    state: MainUiState,
    defaultLogType: LogType,
    snackbar: SnackbarHostState,
    onQueryChange: (String) -> Unit,
    onFilterClick: () -> Unit,
    onInsightsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onClearFilters: () -> Unit,
    onAddType: (LogType) -> Unit,
    onOpen: (LogItem) -> Unit,
    onStop: (LogItem) -> Unit,
    onRepeat: (LogItem) -> Unit,
    onDelete: (LogItem) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopBar(
                    query = state.filter.query,
                    onQueryChange = onQueryChange,
                    onSearchSubmit = { focusManager.clearFocus() },
                    hasFilters = state.filter.hasFilters,
                    onInsightsClick = onInsightsClick,
                    onFilterClick = onFilterClick,
                    onSettingsClick = onSettingsClick,
                )
            },
            snackbarHost = {
                SnackbarHost(snackbar, modifier = Modifier.padding(bottom = 96.dp)) { data ->
                    SwipeableSnackbar(data)
                }
            },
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
                        body = "Tap + to log right away, or slide + left for a Session and right for a Moment.",
                    )
                    state.runningLogs.isEmpty() && state.sections.isEmpty() -> EmptyState(
                        illustration = R.drawable.ill_empty_search,
                        title = "No matching logs",
                        body = "Try a different search or filter.",
                        action = if (state.filter.hasFilters) ({ TextButton(onClick = onClearFilters) { Text("Clear filters") } }) else null,
                    )
                    else -> LogList(state, listState, onOpen, onStop, onRepeat, onDelete)
                }
            }
        }

        ExpressiveSlideFab(
            defaultType = defaultLogType,
            onPickType = onAddType,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
        )
    }
}

/**
 * Swipe-to-dismiss Snackbar using Material 3 inverse surface tokens for reliable high contrast across all accents.
 */
@Composable
private fun SwipeableSnackbar(data: SnackbarData) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dismissThresholdPx = with(density) { 76.dp.toPx() }
    val fadeRangePx = with(density) { 200.dp.toPx() }
    val offsetX = remember(data) { Animatable(0f) }
    var dragPos by remember(data) { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }

    val dragState = rememberDraggableState { delta ->
        dragPos += delta
        scope.launch(start = CoroutineStart.UNDISPATCHED) { offsetX.snapTo(dragPos) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width.toFloat() }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStarted = { dragPos = offsetX.value },
                onDragStopped = { velocity ->
                    val shouldDismiss = abs(dragPos) >= dismissThresholdPx ||
                        (abs(velocity) > 650f && abs(dragPos) > dismissThresholdPx * 0.35f)
                    if (shouldDismiss) {
                        val dir = if (dragPos >= 0f) 1f else -1f
                        val target = dir * maxOf(widthPx, dismissThresholdPx * 3f)
                        scope.launch {
                            offsetX.animateTo(target, tween(130))
                            data.dismiss()
                        }
                    } else {
                        dragPos = 0f
                        scope.launch {
                            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    }
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .graphicsLayer {
                    alpha = (1f - abs(offsetX.value) / fadeRangePx).coerceIn(0.25f, 1f)
                },
        ) {
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                actionColor = MaterialTheme.colorScheme.inversePrimary,
            )
        }
    }
}

/**
 * Single primary '+' CTA:
 *  - Tap: opens New log directly (last-used type) with zero extra menu step.
 *  - Press & slide left/right (or hold briefly to peek): blooms Session (left) / Moment (right) pills
 *    and opens that exact type on release. Slide back to center to cancel.
 */
@Composable
private fun ExpressiveSlideFab(
    defaultType: LogType,
    onPickType: (LogType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestDefault by rememberUpdatedState(defaultType)
    val latestOnPick by rememberUpdatedState(onPickType)

    val revealThresholdPx = with(density) { 12.dp.toPx() }
    val armThresholdPx = with(density) { 40.dp.toPx() }
    val maxShiftPx = with(density) { 24.dp.toPx() }

    var showOptions by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf<LogType?>(null) }
    val thumbShift = remember { Animatable(0f) }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedVisibility(
                visible = showOptions,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f, animationSpec = tween(140)),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.85f, animationSpec = tween(110)),
            ) {
                SlideChoicePill(
                    label = "Session",
                    iconRes = R.drawable.ic_moment_span,
                    armed = armed == LogType.MOMENT,
                )
            }

            // Stationary hit target handles gestures so sliding the visual FAB never shifts pointer coordinates.
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "New log"
                        onClick {
                            latestOnPick(latestDefault)
                            true
                        }
                    }
                    .testTag("add_log")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            var heldReveal = false
                            var dragged = false
                            var currentArmed: LogType? = null
                            var cancelled = false

                            val holdJob = scope.launch {
                                delay(170)
                                heldReveal = true
                                showOptions = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (change == null || !change.pressed) break
                                    if (change.isConsumed) {
                                        cancelled = true
                                        break
                                    }
                                    val dx = change.position.x - down.position.x
                                    if (!dragged && abs(dx) >= revealThresholdPx) {
                                        dragged = true
                                        showOptions = true
                                    }
                                    if (dragged || heldReveal) {
                                        change.consume()
                                        val shift = (dx * 0.30f).coerceIn(-maxShiftPx, maxShiftPx)
                                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                            thumbShift.snapTo(shift)
                                        }
                                        val nextArmed = when {
                                            dx <= -armThresholdPx -> LogType.MOMENT
                                            dx >= armThresholdPx -> LogType.THING
                                            else -> null
                                        }
                                        if (nextArmed != currentArmed) {
                                            currentArmed = nextArmed
                                            armed = nextArmed
                                            if (nextArmed != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                }
                            } finally {
                                holdJob.cancel()
                                val finalArmed = currentArmed
                                showOptions = false
                                armed = null
                                scope.launch {
                                    thumbShift.animateTo(
                                        0f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium,
                                        ),
                                    )
                                }
                                if (!cancelled) {
                                    when {
                                        finalArmed != null -> latestOnPick(finalArmed)
                                        !heldReveal && !dragged -> latestOnPick(latestDefault)
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(64.dp)
                        .offset { IntOffset(thumbShift.value.roundToInt(), 0) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showOptions,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f, animationSpec = tween(140)),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.85f, animationSpec = tween(110)),
            ) {
                SlideChoicePill(
                    label = "Moment",
                    iconRes = R.drawable.ic_thing_point,
                    armed = armed == LogType.THING,
                )
            }
        }
    }
}

@Composable
private fun SlideChoicePill(
    label: String,
    iconRes: Int,
    armed: Boolean,
) {
    val bg by animateColorAsState(
        if (armed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "pill_bg",
    )
    val fg by animateColorAsState(
        if (armed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        label = "pill_fg",
    )
    val scale by animateFloatAsState(if (armed) 1.08f else 1f, label = "pill_scale")
    Surface(
        shape = CircleShape,
        color = bg,
        shadowElevation = if (armed) 6.dp else 2.dp,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(iconRes), contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
        }
    }
}

@Composable
private fun TopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    hasFilters: Boolean,
    onInsightsClick: () -> Unit,
    onFilterClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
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
                Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "Search logs",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("search"),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(38.dp)) {
                        Icon(
                            Icons.Outlined.Close,
                            "Clear search",
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Box(Modifier.size(40.dp)) {
                    Surface(
                        onClick = onFilterClick,
                        shape = CircleShape,
                        color = if (hasFilters) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent,
                        modifier = Modifier.fillMaxSize().testTag("filter"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.FilterList,
                                contentDescription = "Filter",
                                modifier = Modifier.size(20.dp),
                                tint = if (hasFilters) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (hasFilters) {
                        Badge(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp))
                    }
                }
            }
        }

        Surface(
            onClick = onInsightsClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(controlSize).testTag("insights_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_insights_chart),
                    contentDescription = "My Day",
                    modifier = Modifier.size(21.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Surface(
            onClick = onSettingsClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(controlSize).testTag("settings"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ActiveFilterRow(filter: LogFilter, onEdit: () -> Unit, onClear: () -> Unit) {
    val parts = buildList {
        when (filter.type) {
            TypeFilter.ALL -> Unit
            TypeFilter.MOMENTS -> add("Sessions")
            TypeFilter.THINGS -> add("Moments")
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
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = onEdit,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.weight(1f, fill = false),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Outlined.FilterList,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    parts.joinToString(" · "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Surface(
            onClick = onClear,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    "Clear",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LogList(
    state: MainUiState,
    listState: LazyListState,
    onOpen: (LogItem) -> Unit,
    onStop: (LogItem) -> Unit,
    onRepeat: (LogItem) -> Unit,
    onDelete: (LogItem) -> Unit,
) {
    val today = LocalDate.now()
    val now = Instant.now()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("log_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (state.runningLogs.isNotEmpty()) {
            item(key = "running-header", contentType = "header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp, start = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "RUNNING",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (state.runningLogs.size == 1) "1 live" else "${state.runningLogs.size} live",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            val runningCount = state.runningLogs.size
            state.runningLogs.forEachIndexed { idx, item ->
                item(key = item.id, contentType = "log") {
                    SwipeableLogRow(
                        item = item,
                        use24h = state.settings.use24h,
                        shape = groupedCardShape(idx, runningCount),
                        onOpen = { onOpen(item) },
                        onStop = { onStop(item) },
                        onRepeat = { onRepeat(item) },
                        onDelete = { onDelete(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        state.sections.forEachIndexed { sectionIdx, section ->
            item(key = "day-${section.date}", contentType = "header") {
                val dayMins = section.items.filter { it.isMoment }.sumOf { it.duration(now)?.toMinutes() ?: 0L }
                val summary = buildString {
                    if (dayMins > 0) append(Formatters.duration(Duration.ofMinutes(dayMins))).append(" · ")
                    append(if (section.items.size == 1) "1 log" else "${section.items.size} logs")
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            top = if (sectionIdx == 0 && state.runningLogs.isEmpty()) 4.dp else 18.dp,
                            bottom = 6.dp,
                            start = 6.dp,
                            end = 6.dp,
                        ),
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
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val count = section.items.size
            section.items.forEachIndexed { idx, item ->
                item(key = item.id, contentType = "log") {
                    SwipeableLogRow(
                        item = item,
                        use24h = state.settings.use24h,
                        shape = groupedCardShape(idx, count),
                        onOpen = { onOpen(item) },
                        onStop = { onStop(item) },
                        onRepeat = { onRepeat(item) },
                        onDelete = { onDelete(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeableLogRow(
    item: LogItem,
    use24h: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onRepeat: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allowRepeat = !item.isRunning
    val latestOnRepeat by rememberUpdatedState(onRepeat)
    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestAllowRepeat by rememberUpdatedState(allowRepeat)
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val repeatThresholdPx = with(density) { 88.dp.toPx() }
    val deleteThresholdPx = with(density) { 112.dp.toPx() }
    val maxRightPullPx = with(density) { 156.dp.toPx() }
    var cardWidthPx by remember { mutableFloatStateOf(0f) }

    val offsetX = remember(item.id) { Animatable(0f) }
    var dragPos by remember(item.id) { mutableFloatStateOf(0f) }
    var crossedThreshold by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        dragPos = 0f
        if (offsetX.value != 0f) offsetX.snapTo(0f)
        crossedThreshold = false
    }

    val dragState = rememberDraggableState { delta ->
        val next = when {
            !latestAllowRepeat && dragPos + delta > 0f -> 0f
            dragPos + delta > repeatThresholdPx -> (dragPos + delta * 0.35f).coerceAtMost(maxRightPullPx)
            else -> (dragPos + delta).coerceIn(-maxOf(cardWidthPx, deleteThresholdPx * 2f), maxRightPullPx)
        }
        dragPos = next
        scope.launch(start = CoroutineStart.UNDISPATCHED) { offsetX.snapTo(next) }
        val nowCrossed = (latestAllowRepeat && next >= repeatThresholdPx) || next <= -deleteThresholdPx
        if (nowCrossed && !crossedThreshold) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        crossedThreshold = nowCrossed
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { cardWidthPx = it.width.toFloat() }
            .clip(shape)
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStarted = { dragPos = offsetX.value },
                onDragStopped = { velocity ->
                    val x = dragPos
                    val triggerRepeat = latestAllowRepeat &&
                        (x >= repeatThresholdPx || (velocity > 750f && x > repeatThresholdPx * 0.45f))
                    val triggerDelete = x <= -deleteThresholdPx ||
                        (velocity < -950f && x < -deleteThresholdPx * 0.45f)
                    crossedThreshold = false
                    when {
                        triggerRepeat -> {
                            latestOnRepeat()
                            dragPos = 0f
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                        triggerDelete -> {
                            scope.launch {
                                val target = -maxOf(cardWidthPx, deleteThresholdPx * 2.5f)
                                dragPos = target
                                offsetX.animateTo(target, tween(150))
                                latestOnDelete()
                            }
                        }
                        else -> {
                            dragPos = 0f
                            scope.launch {
                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                },
            ),
    ) {
        val currentOffset = offsetX.value
        if (currentOffset > 1f && allowRepeat) {
            val armed = currentOffset >= repeatThresholdPx
            Row(
                Modifier
                    .matchParentSize()
                    .background(
                        if (armed) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primaryContainer,
                        shape,
                    )
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (armed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer
                Icon(
                    Icons.Outlined.Replay,
                    contentDescription = if (item.isMoment) "Start again" else "Log again",
                    tint = fg,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (item.isMoment) "Start again" else "Log again",
                    style = MaterialTheme.typography.labelLarge,
                    color = fg,
                )
            }
        } else if (currentOffset < -1f) {
            val armed = currentOffset <= -deleteThresholdPx
            Row(
                Modifier
                    .matchParentSize()
                    .background(
                        if (armed) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.errorContainer,
                        shape,
                    )
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (armed) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer
                Text("Delete", style = MaterialTheme.typography.labelLarge, color = fg)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Outlined.Delete, "Delete", tint = fg)
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) },
        ) {
            LogCard(
                item = item,
                use24h = use24h,
                shape = shape,
                onClick = onOpen,
                onStop = onStop,
            )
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
        Text(title, style = MaterialTheme.typography.headlineSmall)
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

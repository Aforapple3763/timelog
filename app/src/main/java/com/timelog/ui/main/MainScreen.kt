package com.timelog.ui.main

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Badge
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.platform.LocalContext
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
import com.timelog.domain.Tag
import com.timelog.domain.TypeFilter
import com.timelog.system.NotificationHelper
import com.timelog.ui.components.ColorDot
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
    val context = LocalContext.current
    var askedNotifPermission by rememberSaveable { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) NotificationHelper.syncRunningSessionsAsync(context)
    }

    // Sync ongoing themed status bar notifications & request POST_NOTIFICATIONS smoothly on Android 13+ on first active session
    LaunchedEffect(state.runningLogs, state.settings.use24h, state.settings.accent, state.settings.themeMode) {
        if (state.runningLogs.isNotEmpty()) {
            if (!NotificationHelper.hasNotificationPermission(context) &&
                !askedNotifPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                askedNotifPermission = true
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                NotificationHelper.syncRunningSessions(
                    context = context,
                    running = state.runningLogs,
                    use24h = state.settings.use24h,
                    accent = state.settings.accent,
                )
            }
        } else {
            NotificationHelper.syncRunningSessions(
                context = context,
                running = emptyList(),
                use24h = state.settings.use24h,
                accent = state.settings.accent,
            )
        }
    }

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
        onInsightsClick = { viewModel.openInsights() },
        onOpenDayInsights = { viewModel.openInsights(it) },
        onSettingsClick = viewModel::openSettings,
        onClearFilters = viewModel::clearFilters,
        onAddType = { viewModel.openNewLog(type = it) },
        onAddWithTitle = { type, title ->
            viewModel.setQuery("")
            viewModel.openNewLog(type = type, prefillTitle = title)
        },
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
            prefillStart = d.prefillStart,
            prefillEnd = d.prefillEnd,
            now = remember(d) { viewModel.now() },
            tags = state.tags,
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
        is DialogState.Insights -> InsightsDialog(
            logs = state.allLogs,
            now = remember(d) { viewModel.now() },
            use24h = state.settings.use24h,
            initialDate = d.initialDate,
            onFilterDay = viewModel::filterToDay,
            onEditLog = viewModel::openEdit,
            onLogGap = { gapStart, gapEnd ->
                viewModel.openNewLog(
                    type = LogType.MOMENT,
                    prefillStart = gapStart,
                    prefillEnd = gapEnd,
                )
            },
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
    onOpenDayInsights: (LocalDate) -> Unit,
    onSettingsClick: () -> Unit,
    onClearFilters: () -> Unit,
    onAddType: (LogType) -> Unit,
    onAddWithTitle: (LogType, String) -> Unit,
    onOpen: (LogItem) -> Unit,
    onStop: (LogItem) -> Unit,
    onRepeat: (LogItem) -> Unit,
    onDelete: (LogItem) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    val showStickyLive by remember(state.runningLogs) {
        derivedStateOf {
            state.runningLogs.isNotEmpty() && listState.firstVisibleItemIndex > state.runningLogs.size
        }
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
                SnackbarHost(snackbar, modifier = Modifier.padding(bottom = 110.dp)) { data ->
                    SwipeableSnackbar(data)
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                Column(Modifier.fillMaxSize()) {
                    if (state.filter.hasFilters) {
                        ActiveFilterRow(state.filter, state.tags, onFilterClick, onClearFilters)
                    }
                    when {
                        state.loading -> Unit
                        state.totalCount == 0 -> EmptyState(
                            illustration = R.drawable.ill_empty_history,
                            title = "No logs yet",
                            body = "Tap + to log right away, or press and slide + left for a Session or right for a Moment.",
                        )
                        state.runningLogs.isEmpty() && state.sections.isEmpty() -> {
                            val trimmedQuery = state.filter.query.trim()
                            EmptyState(
                                illustration = R.drawable.ill_empty_search,
                                title = "No matching logs",
                                body = if (trimmedQuery.isNotEmpty()) {
                                    "Nothing matched \"$trimmedQuery\"."
                                } else {
                                    "Try a different search or filter."
                                },
                                action = {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (trimmedQuery.isNotEmpty()) {
                                            FilledTonalButton(
                                                onClick = { onAddWithTitle(defaultLogType, trimmedQuery) },
                                                modifier = Modifier.testTag("empty_quick_create"),
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    "Log \"$trimmedQuery\"",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (state.filter.hasFilters) {
                                            TextButton(onClick = onClearFilters) { Text("Clear filters") }
                                        }
                                    }
                                },
                            )
                        }
                        else -> LogList(state, listState, onOpenDayInsights, onOpen, onStop, onRepeat, onDelete)
                    }
                }

                // Ambient sticky live pill — glides down only when running sessions have scrolled off-screen
                AnimatedVisibility(
                    visible = showStickyLive,
                    enter = slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(tween(150)),
                    exit = slideOutVertically(tween(140)) { -it } + fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    state.runningLogs.firstOrNull()?.let { active ->
                        StickyLivePill(
                            item = active,
                            extraCount = (state.runningLogs.size - 1).coerceAtLeast(0),
                            onJumpToTop = { scope.launch { listState.animateScrollToItem(0) } },
                            onStop = { onStop(active) },
                        )
                    }
                }
            }
        }

        ExpressiveSlideFab(
            defaultType = defaultLogType,
            onPickType = onAddType,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        )
    }
}

/** Floating live-session dock shown only while scrolled past active timers; tap to jump back up or 1-tap Stop. */
@Composable
private fun StickyLivePill(
    item: LogItem,
    extraCount: Int,
    onJumpToTop: () -> Unit,
    onStop: () -> Unit,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val pulseAlpha = if (animationsEnabled) {
        rememberInfiniteTransition(label = "live_dot").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "dot_alpha",
        ).value
    } else {
        1f
    }

    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(item.id) {
        while (true) {
            now = Instant.now()
            delay(1_000)
        }
    }
    val elapsed = Formatters.stopwatch(item.duration(now)!!)

    Surface(
        onClick = onJumpToTop,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 6.dp,
        modifier = Modifier.testTag("sticky_live_pill"),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = pulseAlpha)),
            )
            Text(
                text = if (extraCount > 0) "${item.title} +$extraCount" else item.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = elapsed,
                style = MonoTimeStyle,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Surface(
                onClick = onStop,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(32.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Stop, contentDescription = "Stop ${item.title}", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * Swipe-to-dismiss Snackbar using Material 3 inverse surface tokens for high contrast across all accents.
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
 * Material 3 Expressive Medium FAB (80dp container, 20dp resting corners -> circle morph on press, 28dp icon):
 *  - Quick tap: opens New log directly (last-used type) with zero extra step.
 *  - Press & slide left/right (or hold 140ms to peek): smoothly blooms a centered pill slider track
 *    behind the FAB with zero layout jump; the circular FAB knob glides 1:1 into Session (left) or
 *    Moment (right), morphs its icon + fires haptic feedback when armed, and opens that type on release.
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

    val revealThresholdPx = with(density) { 10.dp.toPx() }
    val armThresholdPx = with(density) { 46.dp.toPx() }
    val maxSlidePx = with(density) { 92.dp.toPx() }

    var isPressed by remember { mutableStateOf(false) }
    var trackVisible by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf<LogType?>(null) }
    val knobOffset = remember { Animatable(0f) }

    val cornerRadius by animateDpAsState(
        targetValue = if (isPressed || trackVisible) 40.dp else 20.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "fab_corner",
    )
    val pressScale by animateFloatAsState(
        targetValue = when {
            armed != null -> 0.90f
            isPressed -> 0.93f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "fab_scale",
    )

    // Fixed-height centered Box guarantees the FAB never jumps coordinates when the track blooms.
    Box(
        modifier = modifier.fillMaxWidth().height(84.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Centered pill slider track blooming behind the FAB while held or sliding
        AnimatedVisibility(
            visible = trackVisible,
            enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.72f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.76f, animationSpec = tween(100)),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 4.dp,
                modifier = Modifier.width(296.dp).height(64.dp),
            ) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val leftBg by animateColorAsState(
                        if (armed == LogType.MOMENT) MaterialTheme.colorScheme.secondaryContainer
                        else Color.Transparent,
                        label = "left_bg",
                    )
                    val leftColor by animateColorAsState(
                        if (armed == LogType.MOMENT) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "left_fg",
                    )
                    Surface(shape = CircleShape, color = leftBg) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_moment_span),
                                contentDescription = null,
                                tint = leftColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                "Session",
                                style = MaterialTheme.typography.labelLarge,
                                color = leftColor,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val rightBg by animateColorAsState(
                        if (armed == LogType.THING) MaterialTheme.colorScheme.secondaryContainer
                        else Color.Transparent,
                        label = "right_bg",
                    )
                    val rightColor by animateColorAsState(
                        if (armed == LogType.THING) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "right_fg",
                    )
                    Surface(shape = CircleShape, color = rightBg) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                "Moment",
                                style = MaterialTheme.typography.labelLarge,
                                color = rightColor,
                            )
                            Icon(
                                painterResource(R.drawable.ic_thing_point),
                                contentDescription = null,
                                tint = rightColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // Stationary 80dp M3E Medium FAB hit target (keeps pointer coordinates rock-solid during slide)
        Box(
            modifier = Modifier
                .size(80.dp)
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
                        isPressed = true
                        var heldReveal = false
                        var dragged = false
                        var currentArmed: LogType? = null
                        var cancelled = false

                        val holdJob = scope.launch {
                            delay(145)
                            heldReveal = true
                            trackVisible = true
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
                                    trackVisible = true
                                }
                                if (dragged || heldReveal) {
                                    change.consume()
                                    val slide = dx.coerceIn(-maxSlidePx, maxSlidePx)
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        knobOffset.snapTo(slide)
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
                            isPressed = false
                            trackVisible = false
                            armed = null
                            scope.launch {
                                knobOffset.animateTo(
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
                shape = RoundedCornerShape(cornerRadius),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = if (isPressed) 8.dp else 6.dp,
                modifier = Modifier
                    .size(80.dp)
                    .offset { IntOffset(knobOffset.value.roundToInt(), 0) }
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = armed,
                        transitionSpec = {
                            (fadeIn(tween(100)) + scaleIn(initialScale = 0.72f, animationSpec = spring(stiffness = Spring.StiffnessMedium))) togetherWith
                                (fadeOut(tween(80)) + scaleOut(targetScale = 0.72f))
                        },
                        label = "fab_icon_morph",
                    ) { stateArmed ->
                        when (stateArmed) {
                            LogType.MOMENT -> Icon(
                                painterResource(R.drawable.ic_moment_span),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                            LogType.THING -> Icon(
                                painterResource(R.drawable.ic_thing_point),
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                            null -> Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
            }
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
private fun ActiveFilterRow(
    filter: LogFilter,
    tags: List<Tag>,
    onEdit: () -> Unit,
    onClear: () -> Unit,
) {
    val selectedTags = remember(filter.tagIds, tags) { tags.filter { it.id in filter.tagIds } }
    val parts = buildList {
        when (filter.type) {
            TypeFilter.ALL -> Unit
            TypeFilter.MOMENTS -> add("Sessions")
            TypeFilter.THINGS -> add("Moments")
        }
        if (selectedTags.size == 1) {
            add(selectedTags.first().name)
        } else if (selectedTags.size > 1) {
            add("${selectedTags.first().name} +${selectedTags.size - 1}")
        }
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
                if (selectedTags.isNotEmpty()) {
                    ColorDot(Color(selectedTags.first().color), size = 8)
                } else {
                    Icon(
                        Icons.Outlined.FilterList,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp),
                    )
                }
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
    onOpenDayInsights: (LocalDate) -> Unit,
    onOpen: (LogItem) -> Unit,
    onStop: (LogItem) -> Unit,
    onRepeat: (LogItem) -> Unit,
    onDelete: (LogItem) -> Unit,
) {
    val today = LocalDate.now()
    val now = Instant.now()

    // Reactive maps read INSIDE LazyColumn item{} bodies so moving a stopped session into TODAY
    // always updates sibling card corner tiling and headers immediately, even at unchanged flat indices.
    val itemsById = remember(state.runningLogs, state.sections) {
        buildMap<Long, LogItem> {
            state.runningLogs.forEach { put(it.id, it) }
            state.sections.forEach { section -> section.items.forEach { put(it.id, it) } }
        }
    }
    val tilePositionsById = remember(state.runningLogs, state.sections) {
        buildMap<Long, CardTilePosition> {
            val rc = state.runningLogs.size
            state.runningLogs.forEachIndexed { idx, item -> put(item.id, cardTilePosition(idx, rc)) }
            state.sections.forEach { section ->
                val count = section.items.size
                section.items.forEachIndexed { idx, item -> put(item.id, cardTilePosition(idx, count)) }
            }
        }
    }
    val sectionSummaries = remember(state.sections, now) {
        state.sections.associate { section ->
            val dayMins = section.items.filter { it.isMoment }.sumOf { it.duration(now)?.toMinutes() ?: 0L }
            val summary = buildString {
                if (dayMins > 0) append(Formatters.duration(Duration.ofMinutes(dayMins))).append(" · ")
                append(if (section.items.size == 1) "1 log" else "${section.items.size} logs")
            }
            section.date to summary
        }
    }
    // Hold State<T> wrappers (without `by`) AND key LazyColumn `contentType` on CardTilePosition:
    //  1) Reading `.value` inside each item registers a snapshot read in that item's own RecomposeScope.
    //  2) Changing tile position (SINGLE/TOP/MIDDLE/BOTTOM) changes `contentType`, which forces
    //     LazyLayoutItemContentFactory to bypass lambdasCache (even at unchanged flat index) AND stops
    //     SubcomposeLayout from reusing a recycled TOP-rounded clip slot for a MIDDLE card.
    val latestItemsState = rememberUpdatedState(itemsById)
    val latestTilePositionsState = rememberUpdatedState(tilePositionsById)
    val latestSummariesState = rememberUpdatedState(sectionSummaries)
    val latestRunningCountState = rememberUpdatedState(state.runningLogs.size)
    val latestUse24hState = rememberUpdatedState(state.settings.use24h)
    val latestFirstSectionDateState = rememberUpdatedState(state.sections.firstOrNull()?.date)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("log_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 128.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (state.runningLogs.isNotEmpty()) {
            item(key = "running-header", contentType = "header-top") {
                val count = latestRunningCountState.value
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
                        if (count == 1) "1 live" else "$count live",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            val runningCount = state.runningLogs.size
            itemsIndexed(
                items = state.runningLogs,
                key = { _, item -> item.id },
                contentType = { _, _ -> "log_card" },
            ) { idx, initialItem ->
                val id = initialItem.id
                val currentItem = latestItemsState.value[id] ?: initialItem
                val currentPos = latestTilePositionsState.value[id] ?: cardTilePosition(idx, runningCount)
                SwipeableLogRow(
                    item = currentItem,
                    use24h = latestUse24hState.value,
                    tilePosition = currentPos,
                    onOpen = { onOpen(currentItem) },
                    onStop = { onStop(currentItem) },
                    onRepeat = { onRepeat(currentItem) },
                    onDelete = { onDelete(currentItem) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
        val firstSectionDate = state.sections.firstOrNull()?.date
        val noRunning = state.runningLogs.isEmpty()
        state.sections.forEach { section ->
            val date = section.date
            val headerContentType = if (date == firstSectionDate && noRunning) "header-top" else "header"
            item(key = "day-$date", contentType = headerContentType) {
                val isTopSection = date == latestFirstSectionDateState.value && latestRunningCountState.value == 0
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = if (isTopSection) 2.dp else 14.dp, bottom = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenDayInsights(date) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("day_header_$date"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        Formatters.dayLabel(date, today).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        latestSummariesState.value[date].orEmpty(),
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = "Inspect ${Formatters.dayLabel(date, today)}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            val count = section.items.size
            itemsIndexed(
                items = section.items,
                key = { _, item -> item.id },
                contentType = { _, _ -> "log_card" },
            ) { idx, initialItem ->
                val id = initialItem.id
                val currentItem = latestItemsState.value[id] ?: initialItem
                val currentPos = latestTilePositionsState.value[id] ?: cardTilePosition(idx, count)
                SwipeableLogRow(
                    item = currentItem,
                    use24h = latestUse24hState.value,
                    tilePosition = currentPos,
                    onOpen = { onOpen(currentItem) },
                    onStop = { onStop(currentItem) },
                    onRepeat = { onRepeat(currentItem) },
                    onDelete = { onDelete(currentItem) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

/**
 * Elastic horizontal swipe row (preview2 behavior):
 *  - Right pull (88dp): gentle rubber-band resistance, armed highlight + haptic tick, bouncy spring-back on Repeat.
 *  - Left pull (112dp): smooth slide-out to Delete with guaranteed clean Undo restoration.
 */
@Composable
private fun SwipeableLogRow(
    item: LogItem,
    use24h: Boolean,
    tilePosition: CardTilePosition,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onRepeat: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = tilePosition.toCardShape()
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
        // Key the clipped visual layer on tilePosition so transitioning from asymmetric Path outlines
        // (TOP/BOTTOM) to uniform RoundRect outlines (MIDDLE/SINGLE) always allocates a fresh RenderNode
        // without Compose's stale baked clipPath display-list artifact on Android API 29-35.
        key(tilePosition) {
            Box(Modifier.fillMaxWidth().clip(shape)) {
                val currentOffset = offsetX.value
                if (currentOffset > 1f && allowRepeat) {
                    val armed = currentOffset >= repeatThresholdPx
                    val iconScale by animateFloatAsState(
                        targetValue = if (armed) 1.16f else 0.88f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "repeat_icon_scale",
                    )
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
                            modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale },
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
                    val iconScale by animateFloatAsState(
                        targetValue = if (armed) 1.16f else 0.88f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "delete_icon_scale",
                    )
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
                        Icon(
                            Icons.Outlined.Delete,
                            "Delete",
                            tint = fg,
                            modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                        )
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

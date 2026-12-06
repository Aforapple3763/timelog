package com.timelog.ui.insights

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timelog.R
import com.timelog.domain.DayBar
import com.timelog.domain.DayMomentPoint
import com.timelog.domain.DaySnapshot
import com.timelog.domain.DaySpanBlock
import com.timelog.domain.Formatters
import com.timelog.domain.HeatmapCell
import com.timelog.domain.InsightsCalculator
import com.timelog.domain.InsightsRange
import com.timelog.domain.InsightsSnapshot
import com.timelog.domain.LogItem
import com.timelog.domain.TagStat
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.main.rememberAnimationsEnabled
import com.timelog.ui.theme.HeroMetricStyle
import com.timelog.ui.theme.MonoTimeStyle
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive "My Day" ModalBottomSheet:
 *  - Day: swipeable date stepper + touch-to-scrub 24-hour visual day ribbon (live callout + tap-to-edit)
 *    + interactive vertical timeline rail (tap entry to edit, tap unlogged gap to backfill in 1 tap).
 *  - Week: 7-day animated pace bars + peak focus window + tag split + session averages.
 *  - Month: 30-day totals + peak window + 4-week consistency heatmap + recurring moment recency.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsDialog(
    logs: List<LogItem>,
    now: Instant,
    use24h: Boolean,
    initialDate: LocalDate? = null,
    onFilterDay: (LocalDate) -> Unit,
    onEditLog: (LogItem) -> Unit,
    onLogGap: (start: Instant, end: Instant) -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    var range by remember { mutableStateOf(InsightsRange.DAY) }
    var selectedDate by remember(initialDate) {
        mutableStateOf(initialDate?.takeIf { !it.isAfter(today) } ?: today)
    }
    var selectedCell by remember { mutableStateOf<HeatmapCell?>(null) }

    // Keep My Day live-ticking whenever any session is currently running
    val hasRunning = remember(logs) { logs.any { it.isRunning } }
    var liveNow by remember(now) { mutableStateOf(now) }
    LaunchedEffect(hasRunning) {
        if (!hasRunning) return@LaunchedEffect
        while (true) {
            delay(5_000)
            liveNow = Instant.now()
        }
    }

    val logsById = remember(logs) { logs.associateBy { it.id } }
    val daySnap = remember(logs, selectedDate, liveNow) {
        InsightsCalculator.computeDay(logs, selectedDate, liveNow, zone)
    }
    val snapshot = remember(logs, range, liveNow) {
        InsightsCalculator.compute(logs, range, liveNow, zone, today)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("insights_dialog"),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("My Day", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
            }

            ExpressiveChoiceRow(
                options = listOf(
                    InsightsRange.DAY to "Day",
                    InsightsRange.WEEK to "Week",
                    InsightsRange.MONTH to "Month",
                ),
                selected = range,
                onSelect = { range = it },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                itemTag = { "range_${it.name.lowercase()}" },
            )

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedContent(
                    targetState = range,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                    label = "insights_tab",
                ) { activeRange ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (activeRange) {
                            InsightsRange.DAY -> {
                                DateStepperCard(
                                    selectedDate = selectedDate,
                                    today = today,
                                    onPrev = { selectedDate = selectedDate.minusDays(1) },
                                    onNext = { if (selectedDate.isBefore(today)) selectedDate = selectedDate.plusDays(1) },
                                    onToday = { selectedDate = today },
                                )
                                DayTimelineCard(
                                    daySnap = daySnap,
                                    isToday = selectedDate == today,
                                    use24h = use24h,
                                    now = liveNow,
                                    zone = zone,
                                    onInspectEdit = { logId ->
                                        logsById[logId]?.let(onEditLog)
                                    },
                                )
                                DayFlowCard(
                                    daySnap = daySnap,
                                    selectedDate = selectedDate,
                                    today = today,
                                    use24h = use24h,
                                    zone = zone,
                                    onEditLog = onEditLog,
                                    onLogGap = onLogGap,
                                    onFilterDay = {
                                        onFilterDay(selectedDate)
                                        onDismiss()
                                    },
                                )
                            }

                            InsightsRange.WEEK -> {
                                TimeBudgetCard(
                                    snapshot = snapshot,
                                    heading = "This week's time",
                                    periodDays = 7,
                                    use24h = use24h,
                                )
                                WeekBarsCard(
                                    bars = snapshot.dailyBars,
                                    today = today,
                                    onPickDay = { picked ->
                                        selectedDate = picked
                                        range = InsightsRange.DAY
                                    },
                                )
                                if (snapshot.momentAverages.isNotEmpty()) {
                                    MomentAveragesCard(snapshot)
                                }
                                if (snapshot.recurringThings.isNotEmpty()) {
                                    ThingRecencyCard(snapshot, liveNow, use24h)
                                }
                            }

                            InsightsRange.MONTH, InsightsRange.ALL -> {
                                TimeBudgetCard(
                                    snapshot = snapshot,
                                    heading = "Last 30 days",
                                    periodDays = 30,
                                    use24h = use24h,
                                )
                                ConsistencyCard(
                                    snapshot = snapshot,
                                    selected = selectedCell,
                                    onSelect = { selectedCell = if (selectedCell?.date == it.date) null else it },
                                    onOpenDay = { picked ->
                                        selectedDate = picked
                                        range = InsightsRange.DAY
                                    },
                                    onFilterDay = {
                                        onFilterDay(it)
                                        onDismiss()
                                    },
                                )
                                if (snapshot.momentAverages.isNotEmpty()) {
                                    MomentAveragesCard(snapshot)
                                }
                                if (snapshot.recurringThings.isNotEmpty()) {
                                    ThingRecencyCard(snapshot, liveNow, use24h)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun DateStepperCard(
    selectedDate: LocalDate,
    today: LocalDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val latestOnPrev by rememberUpdatedState(onPrev)
    val latestOnNext by rememberUpdatedState(onNext)
    val latestCanNext by rememberUpdatedState(selectedDate.isBefore(today))

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                var accum = 0f
                detectHorizontalDragGestures(
                    onDragStart = { accum = 0f },
                    onHorizontalDrag = { _, dragAmount -> accum += dragAmount },
                    onDragEnd = {
                        if (accum > 64f) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnPrev()
                        } else if (accum < -64f && latestCanNext) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnNext()
                        }
                        accum = 0f
                    },
                )
            },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrev) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous day")
            }
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val label = Formatters.dayLabel(selectedDate, today)
                Text(label, style = MaterialTheme.typography.titleMedium)
                if (selectedDate == today || selectedDate == today.minusDays(1)) {
                    Text(
                        Formatters.date(selectedDate),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (selectedDate != today) {
                Surface(
                    onClick = onToday,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(
                        "Today",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            IconButton(onClick = onNext, enabled = selectedDate.isBefore(today)) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next day")
            }
        }
    }
}

private sealed interface ScrubHit {
    data class Span(val block: DaySpanBlock) : ScrubHit
    data class Point(val point: DayMomentPoint) : ScrubHit
    data class Empty(val minuteOfDay: Int) : ScrubHit
}

@Composable
private fun DayTimelineCard(
    daySnap: DaySnapshot,
    isToday: Boolean,
    use24h: Boolean,
    now: Instant,
    zone: ZoneId,
    onInspectEdit: (Long) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val trackBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val futureShade = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    val tickColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val ringColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val nowMarkerColor = MaterialTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current
    val timeFormatter = remember(use24h) {
        DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a", Locale.getDefault())
    }

    val nowMin = remember(now, zone) {
        val lt = now.atZone(zone).toLocalTime()
        (lt.hour * 60 + lt.minute).coerceIn(0, 1440)
    }

    var scrubMinute by remember(daySnap.date) { mutableStateOf<Int?>(null) }
    var lastHitId by remember(daySnap.date) { mutableStateOf<Long?>(null) }
    var barWidthPx by remember { mutableFloatStateOf(0f) }

    val latestDaySnap by rememberUpdatedState(daySnap)

    fun hitForMinute(min: Int): ScrubHit {
        val snap = latestDaySnap
        val closestPoint = snap.points
            .map { it to abs(it.minuteOfDay - min) }
            .filter { it.second <= 20 }
            .minByOrNull { it.second }
            ?.first
        val matchingSpan = snap.spans.firstOrNull { min in (it.startMin - 8)..(it.endMin + 8) }
        return when {
            closestPoint != null && (matchingSpan == null || abs(closestPoint.minuteOfDay - min) <= 12) ->
                ScrubHit.Point(closestPoint)
            matchingSpan != null -> ScrubHit.Span(matchingSpan)
            closestPoint != null -> ScrubHit.Point(closestPoint)
            else -> ScrubHit.Empty(min)
        }
    }

    fun updateScrubFromX(x: Float) {
        if (barWidthPx <= 0f) return
        val minute = ((x / barWidthPx).coerceIn(0f, 1f) * 1439f).roundToInt().coerceIn(0, 1439)
        scrubMinute = minute
        val hitId = when (val h = hitForMinute(minute)) {
            is ScrubHit.Span -> h.block.id
            is ScrubHit.Point -> h.point.id
            is ScrubHit.Empty -> null
        }
        if (hitId != null && hitId != lastHitId) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastHitId = hitId
    }

    val activeHit = scrubMinute?.let { hitForMinute(it) }
    val activeEntryId = when (activeHit) {
        is ScrubHit.Span -> activeHit.block.id
        is ScrubHit.Point -> activeHit.point.id
        else -> null
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("day_timeline_card"),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "24-hour day bar",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (daySnap.totalMomentMinutes == 0L) "0m"
                        else Formatters.duration(Duration.ofMinutes(daySnap.totalMomentMinutes)),
                        style = HeroMetricStyle,
                    )
                }
                val sText = if (daySnap.sessionCount == 1) "1 session" else "${daySnap.sessionCount} sessions"
                val mText = if (daySnap.momentCount == 1) "1 moment" else "${daySnap.momentCount} moments"
                Text(
                    "$sText · $mText",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            // Live Scrub Inspect Callout Pill
            AnimatedVisibility(
                visible = activeHit != null,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(tween(110)),
                exit = shrinkVertically(tween(100)) + fadeOut(tween(80)),
            ) {
                activeHit?.let { hit ->
                    val formatMin = { m: Int ->
                        val clamped = m.coerceIn(0, 1439)
                        LocalTime.of(clamped / 60, clamped % 60).format(timeFormatter)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scrub_callout")
                            .then(
                                if (activeEntryId != null) Modifier.clickable { onInspectEdit(activeEntryId) }
                                else Modifier,
                            ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when (hit) {
                                is ScrubHit.Span -> {
                                    val dotColor = hit.block.tag?.let { Color(it.color) } ?: primary
                                    ColorDot(dotColor, size = 9)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            hit.block.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val endStr = if (hit.block.isRunning) "LIVE"
                                        else formatMin(hit.block.endMin.coerceAtMost(1439))
                                        Text(
                                            "${formatMin(hit.block.startMin)} → $endStr · ${Formatters.duration(Duration.ofMinutes(hit.block.durationMinutes))}",
                                            style = MonoTimeStyle.copy(fontSize = 12.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "Edit",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }

                                is ScrubHit.Point -> {
                                    val dotColor = hit.point.tag?.let { Color(it.color) } ?: secondary
                                    ColorDot(dotColor, size = 9)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            hit.point.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "Moment · ${formatMin(hit.point.minuteOfDay)}",
                                            style = MonoTimeStyle.copy(fontSize = 12.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "Edit",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }

                                is ScrubHit.Empty -> {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${formatMin(hit.minuteOfDay)} · Unlogged",
                                            style = MonoTimeStyle.copy(fontSize = 12.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { scrubMinute = null; lastHitId = null },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Dismiss inspection",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Interactive 24h visual strip with touch-to-scrub reticle, top 'now' notch & future-hour shading
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isToday) {
                    Canvas(Modifier.fillMaxWidth().height(7.dp)) {
                        val nx = ((nowMin / 1440f) * size.width).coerceIn(4.dp.toPx(), size.width - 4.dp.toPx())
                        val half = 3.5.dp.toPx()
                        val tri = Path().apply {
                            moveTo(nx, size.height)
                            lineTo(nx - half, 0f)
                            lineTo(nx + half, 0f)
                            close()
                        }
                        drawPath(tri, color = nowMarkerColor)
                    }
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(trackBg)
                        .onSizeChanged { barWidthPx = it.width.toFloat() }
                        .pointerInput(daySnap.date) {
                            detectTapGestures { offset -> updateScrubFromX(offset.x) }
                        }
                        .pointerInput(daySnap.date) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset -> updateScrubFromX(offset.x) },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    updateScrubFromX(change.position.x)
                                },
                            )
                        }
                        .testTag("day_bar_canvas"),
                ) {
                    val w = size.width
                    val h = size.height

                    if (isToday && nowMin < 1440) {
                        val nx = (nowMin / 1440f) * w
                        drawRect(
                            color = futureShade,
                            topLeft = Offset(nx, 0f),
                            size = Size(w - nx, h),
                        )
                    }

                    // Quarter-day guide lines (06:00, 12:00, 18:00)
                    listOf(0.25f, 0.50f, 0.75f).forEach { frac ->
                        val x = w * frac
                        drawLine(
                            color = tickColor,
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    // Session blocks
                    val padY = 5.dp.toPx()
                    val blockH = (h - padY * 2f).coerceAtLeast(8f)
                    val minBlockW = 5.dp.toPx()
                    val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    for (span in daySnap.spans) {
                        val xStart = (span.startMin / 1440f) * w
                        val rawEnd = (span.endMin / 1440f) * w
                        val blockW = (rawEnd - xStart).coerceAtLeast(minBlockW).coerceAtMost(w - xStart)
                        val isFocused = activeEntryId == span.id
                        val baseFill = span.tag?.let { Color(it.color) } ?: primary
                        val fill = if (activeEntryId != null && !isFocused) baseFill.copy(alpha = 0.35f) else baseFill
                        drawRoundRect(
                            color = fill,
                            topLeft = Offset(xStart, padY),
                            size = Size(blockW, blockH),
                            cornerRadius = corner,
                        )
                        if (isFocused) {
                            drawRoundRect(
                                color = onSurface,
                                topLeft = Offset(xStart, padY),
                                size = Size(blockW, blockH),
                                cornerRadius = corner,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }

                    // Moment dots
                    val outerR = 6.dp.toPx()
                    val innerR = 4.dp.toPx()
                    val cy = h / 2f
                    for (pt in daySnap.points) {
                        val cx = ((pt.minuteOfDay / 1440f) * w).coerceIn(outerR, w - outerR)
                        val isFocused = activeEntryId == pt.id
                        val baseDot = pt.tag?.let { Color(it.color) } ?: secondary
                        val dotColor = if (activeEntryId != null && !isFocused) baseDot.copy(alpha = 0.35f) else baseDot
                        drawCircle(
                            color = if (isFocused) onSurface else ringColor,
                            radius = if (isFocused) outerR + 1.5.dp.toPx() else outerR,
                            center = Offset(cx, cy),
                        )
                        drawCircle(color = dotColor, radius = innerR, center = Offset(cx, cy))
                    }

                    // Active vertical scrub hairline reticle
                    scrubMinute?.let { m ->
                        val sx = ((m / 1439f) * w).coerceIn(1.dp.toPx(), w - 1.dp.toPx())
                        drawLine(
                            color = onSurface.copy(alpha = 0.8f),
                            start = Offset(sx, 0f),
                            end = Offset(sx, h),
                            strokeWidth = 1.8.dp.toPx(),
                        )
                    }
                }

                val rulerLabels = if (use24h) {
                    listOf("00", "06", "12", "18", "24")
                } else {
                    listOf("12a", "6a", "12p", "6p", "12a")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    rulerLabels.forEach { hr ->
                        Text(hr, style = MonoTimeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (daySnap.flow.isNotEmpty() && scrubMinute == null) {
                    Text(
                        "Touch or drag across bar to inspect",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    )
                }
            }

            if (daySnap.tagStats.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                TagBreakdownRows(daySnap.tagStats.take(4))
            }
        }
    }
}

@Composable
private fun DayFlowCard(
    daySnap: DaySnapshot,
    selectedDate: LocalDate,
    today: LocalDate,
    use24h: Boolean,
    zone: ZoneId,
    onEditLog: (LogItem) -> Unit,
    onLogGap: (start: Instant, end: Instant) -> Unit,
    onFilterDay: () -> Unit,
) {
    val timeColWidth = if (use24h) 52.dp else 74.dp
    val spineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Day flow",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (daySnap.flow.isNotEmpty()) {
                    TextButton(
                        onClick = onFilterDay,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Icon(Icons.Outlined.FilterAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Filter list", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (daySnap.flow.isEmpty()) {
                val emptyMessage = when (selectedDate) {
                    today -> "Nothing logged today yet."
                    today.minusDays(1) -> "Nothing logged yesterday."
                    else -> "Nothing logged on ${Formatters.date(selectedDate)}."
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        emptyMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Spacer(Modifier.height(2.dp))
                daySnap.flow.forEachIndexed { idx, row ->
                    if (idx > 0) {
                        val gapStart = row.gapBeforeStart
                        val gapMins = row.gapBeforeMinutes
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.width(timeColWidth))
                            Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier
                                        .width(2.dp)
                                        .height(if (gapMins != null) 24.dp else 10.dp)
                                        .clip(CircleShape)
                                        .background(spineColor),
                                )
                            }
                            if (gapMins != null && gapStart != null) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    onClick = { onLogGap(gapStart, row.clippedStart) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.testTag("fill_gap_pill"),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            "${Formatters.duration(Duration.ofMinutes(gapMins))} unlogged",
                                            style = MonoTimeStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Icon(
                                            Icons.Outlined.Add,
                                            contentDescription = "Log in this gap",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onEditLog(row.item) }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            Formatters.time(row.clippedStart, use24h, zone),
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.width(timeColWidth),
                        )
                        val firstTag = row.item.tags.firstOrNull()
                        val nodeColor = firstTag?.let { Color(it.color) }
                            ?: if (row.item.isMoment) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.secondary
                        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(
                                    if (row.item.isMoment) R.drawable.ic_moment_span else R.drawable.ic_thing_point,
                                ),
                                contentDescription = null,
                                tint = nodeColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            row.item.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (row.item.isRunning) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        when {
                            row.item.isRunning -> Text(
                                "LIVE",
                                style = MonoTimeStyle.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            row.durationMinutes != null -> Text(
                                Formatters.duration(Duration.ofMinutes(row.durationMinutes)),
                                style = MonoTimeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekBarsCard(
    bars: List<DayBar>,
    today: LocalDate,
    onPickDay: (LocalDate) -> Unit,
) {
    val animate = rememberAnimationsEnabled()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("week_bars_card"),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "7-day pace",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Tap a day to inspect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                Modifier.fillMaxWidth().height(124.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                bars.forEach { bar ->
                    val isToday = bar.date == today
                    val barColor = when {
                        bar.count == 0 -> MaterialTheme.colorScheme.surfaceContainerLowest
                        isToday -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    }
                    val targetFraction = if (bar.count == 0) 0.08f else bar.share.coerceIn(0.14f, 1f)
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = if (animate) spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessLow,
                        ) else tween(0),
                        label = "week_bar_${bar.date}",
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPickDay(bar.date) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        val topText = when {
                            bar.minutes >= 60 -> "${bar.minutes / 60}h"
                            bar.minutes > 0 -> "${bar.minutes}m"
                            bar.count > 0 -> "${bar.count}×"
                            else -> ""
                        }
                        Text(
                            topText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .fillMaxWidth(0.72f)
                                .weight(1f),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(animatedFraction)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(barColor),
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            bar.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isToday) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

private fun formatPeakWindow(startHour: Int, use24h: Boolean): String {
    val endHour = (startHour + 3) % 24
    fun fmt(h: Int): String = if (use24h) {
        String.format(Locale.US, "%02d:00", h)
    } else {
        when (h) {
            0 -> "12a"
            12 -> "12p"
            in 1..11 -> "${h}a"
            else -> "${h - 12}p"
        }
    }
    return "${fmt(startHour)}–${fmt(endHour)}"
}

@Composable
private fun TimeBudgetCard(
    snapshot: InsightsSnapshot,
    heading: String,
    periodDays: Int,
    use24h: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(heading, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (snapshot.totalMomentMinutes == 0L) "0m" else Formatters.duration(Duration.ofMinutes(snapshot.totalMomentMinutes)),
                        style = HeroMetricStyle,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    val sLabel = if (snapshot.momentCount == 1) "1 session" else "${snapshot.momentCount} sessions"
                    val mLabel = if (snapshot.thingCount == 1) "1 moment" else "${snapshot.thingCount} moments"
                    Text("$sLabel · $mLabel", style = MonoTimeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    snapshot.previousPeriodMomentMinutes?.let { prev ->
                        val delta = snapshot.totalMomentMinutes - prev
                        val deltaText = when {
                            delta > 0 -> "+${Formatters.duration(Duration.ofMinutes(delta))} vs prev"
                            delta < 0 -> "-${Formatters.duration(Duration.ofMinutes(abs(delta)))} vs prev"
                            else -> "Same as prev"
                        }
                        Text(deltaText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Practical rhythm telemetry pills (Peak 3h window + Active days)
            if (snapshot.activeDays > 0 || snapshot.peakWindowStartHour != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text(
                            "${snapshot.activeDays}/$periodDays active days",
                            style = MonoTimeStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    snapshot.peakWindowStartHour?.let { peakHour ->
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                            Text(
                                "Peak ${formatPeakWindow(peakHour, use24h)}",
                                style = MonoTimeStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            if (snapshot.tagStats.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                TagBreakdownRows(snapshot.tagStats.take(5))
            }
        }
    }
}

@Composable
private fun TagBreakdownRows(stats: List<TagStat>) {
    val animate = rememberAnimationsEnabled()
    stats.forEach { stat ->
        val color = stat.tag?.let { Color(it.color) } ?: MaterialTheme.colorScheme.outline
        val name = stat.tag?.name ?: "Untagged"
        val right = buildString {
            if (stat.minutes > 0) append(Formatters.duration(Duration.ofMinutes(stat.minutes))).append(" · ")
            append("${stat.count}")
        }
        val fillFraction by animateFloatAsState(
            targetValue = stat.share.coerceIn(0.05f, 1f),
            animationSpec = if (animate) spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessLow,
            ) else tween(0),
            label = "tag_bar_$name",
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ColorDot(color, size = 10)
                Spacer(Modifier.width(8.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(right, style = MonoTimeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                Box(
                    Modifier.fillMaxWidth(fillFraction).height(8.dp).clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}

@Composable
private fun MomentAveragesCard(snapshot: InsightsSnapshot) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("How long activities take", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            snapshot.momentAverages.forEach { stat ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_moment_span),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stat.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val rangeStr = if (stat.count > 1) {
                            "${Formatters.duration(Duration.ofMinutes(stat.minMinutes))}–${Formatters.duration(Duration.ofMinutes(stat.maxMinutes))} · ${stat.count}×"
                        } else {
                            "1 session"
                        }
                        Text(rangeStr, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "avg ${Formatters.duration(Duration.ofMinutes(stat.avgMinutes))}",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThingRecencyCard(snapshot: InsightsSnapshot, now: Instant, use24h: Boolean) {
    val formatter = remember(use24h) {
        DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a", Locale.getDefault())
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("When you last did it", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            snapshot.recurringThings.forEach { stat ->
                val typicalTime = LocalTime.of(stat.typicalMinuteOfDay / 60, stat.typicalMinuteOfDay % 60).format(formatter)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_thing_point),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stat.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${stat.count}× · usually ~$typicalTime",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        Formatters.timeAgo(stat.lastLogged, now),
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsistencyCard(
    snapshot: InsightsSnapshot,
    selected: HeatmapCell?,
    onSelect: (HeatmapCell) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onFilterDay: (LocalDate) -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val emptyColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val levelColors = listOf(
        emptyColor,
        primary.copy(alpha = 0.28f),
        primary.copy(alpha = 0.52f),
        primary.copy(alpha = 0.76f),
        primary,
    )
    val dayHeaders = listOf("M", "T", "W", "T", "F", "S", "S")

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("heatmap_card"),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "4-week consistency",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Streak ${snapshot.currentStreak}d · best ${snapshot.bestStreak}d",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                dayHeaders.forEach { d ->
                    Text(
                        d,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                snapshot.heatmapWeeks.forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        week.forEach { cell ->
                            val isSelected = selected?.date == cell.date
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1.45f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (cell.isFuture) Color.Transparent else levelColors[cell.level])
                                    .then(
                                        if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp))
                                        else Modifier,
                                    )
                                    .clickable(enabled = !cell.isFuture) { onSelect(cell) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!cell.isFuture) {
                                    Text(
                                        cell.date.dayOfMonth.toString(),
                                        style = MonoTimeStyle,
                                        color = if (cell.level >= 3) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            selected?.let { cell ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(Formatters.date(cell.date), style = MaterialTheme.typography.labelLarge)
                        val detail = if (cell.totalCount == 0) {
                            "No logs recorded"
                        } else {
                            buildList {
                                if (cell.momentCount > 0) {
                                    val dur = if (cell.momentMinutes > 0) " (${Formatters.duration(Duration.ofMinutes(cell.momentMinutes))})" else ""
                                    add("${cell.momentCount} session${if (cell.momentCount == 1) "" else "s"}$dur")
                                }
                                if (cell.thingCount > 0) {
                                    add("${cell.thingCount} moment${if (cell.thingCount == 1) "" else "s"}")
                                }
                            }.joinToString(" · ")
                        }
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onOpenDay(cell.date) }) {
                        Text("Day view")
                    }
                    if (cell.totalCount > 0) {
                        TextButton(onClick = { onFilterDay(cell.date) }) {
                            Icon(Icons.Outlined.FilterAlt, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Filter")
                        }
                    }
                }
            }
        }
    }
}

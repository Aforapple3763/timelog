package com.timelog.ui.insights

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timelog.R
import com.timelog.domain.Formatters
import com.timelog.domain.HeatmapCell
import com.timelog.domain.InsightsCalculator
import com.timelog.domain.InsightsRange
import com.timelog.domain.InsightsSnapshot
import com.timelog.domain.LogItem
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.theme.MonoMetricStyle
import com.timelog.ui.theme.MonoTimeStyle
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * Practical Summary ModalBottomSheet focused on everyday answers:
 *  1. Where your time went (+ comparison vs previous period)
 *  2. How long activities actually take (avg / shortest / longest per Moment)
 *  3. When you last did each Thing (+ usual time of day)
 *  4. Compact 4-week consistency grid (tap any day to jump to its logs)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsDialog(
    logs: List<LogItem>,
    now: Instant,
    use24h: Boolean,
    onFilterDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var range by remember { mutableStateOf(InsightsRange.WEEK) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val snapshot = remember(logs, range, now) { InsightsCalculator.compute(logs, range, now, zone, today) }
    var selectedCell by remember { mutableStateOf<HeatmapCell?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("insights_dialog"),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Summary", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Time spent, averages & last check-ins",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
            }

            if (logs.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ill_empty_insights),
                        contentDescription = null,
                        modifier = Modifier.size(160.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Nothing to summarize yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Log a few Sessions and Moments to see how long activities take and when you last checked in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ExpressiveChoiceRow(
                        options = InsightsRange.entries.map { it to it.label },
                        selected = range,
                        onSelect = { range = it },
                    )

                    // 1. Where your time went + period delta
                    TimeBudgetCard(snapshot)

                    // 2. How long activities take (Moment averages)
                    if (snapshot.momentAverages.isNotEmpty()) {
                        MomentAveragesCard(snapshot)
                    }

                    // 3. When you last did it (Thing recency & typical time)
                    if (snapshot.recurringThings.isNotEmpty()) {
                        ThingRecencyCard(snapshot, now, use24h)
                    }

                    // 4. Compact 4-week calendar
                    ConsistencyCard(
                        snapshot = snapshot,
                        selected = selectedCell,
                        onSelect = { selectedCell = if (selectedCell?.date == it.date) null else it },
                        onFilterDay = {
                            onFilterDay(it)
                            onDismiss()
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun TimeBudgetCard(snapshot: InsightsSnapshot) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Where your time went", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (snapshot.totalMomentMinutes == 0L) "0m" else Formatters.duration(Duration.ofMinutes(snapshot.totalMomentMinutes)),
                        style = MonoMetricStyle.copy(fontSize = 28.dp.value.let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }),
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

            if (snapshot.tagStats.isNotEmpty()) {
                HorizontalDivider()
                snapshot.tagStats.take(5).forEach { stat ->
                    val color = stat.tag?.let { Color(it.color) } ?: MaterialTheme.colorScheme.outline
                    val name = stat.tag?.name ?: "Untagged"
                    val right = buildString {
                        if (stat.minutes > 0) append(Formatters.duration(Duration.ofMinutes(stat.minutes))).append(" · ")
                        append("${stat.count}")
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(color, size = 10)
                            Spacer(Modifier.width(8.dp))
                            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(right, style = MonoTimeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(
                            Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        ) {
                            Box(
                                Modifier.fillMaxWidth(stat.share.coerceIn(0.05f, 1f)).height(8.dp).clip(CircleShape)
                                    .background(color),
                            )
                        }
                    }
                }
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
                Text("Last 4 weeks", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Text(
                    "Streak ${snapshot.currentStreak}d · best ${snapshot.bestStreak}d",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Day header row (M T W T F S S)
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

            // 4 rows (oldest week -> current week) × 7 days (Mon..Sun)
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
                HorizontalDivider()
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
                    if (cell.totalCount > 0) {
                        TextButton(onClick = { onFilterDay(cell.date) }) {
                            Icon(Icons.Outlined.FilterAlt, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("View")
                        }
                    }
                }
            }
        }
    }
}

package com.timelog.ui.insights

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.timelog.R
import com.timelog.domain.Formatters
import com.timelog.domain.HeatmapCell
import com.timelog.domain.InsightsCalculator
import com.timelog.domain.InsightsRange
import com.timelog.domain.InsightsSnapshot
import com.timelog.domain.LogItem
import com.timelog.ui.components.ColorDot
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun InsightsDialog(
    logs: List<LogItem>,
    now: Instant,
    use24h: Boolean,
    onFilterDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var range by remember { mutableStateOf(InsightsRange.MONTH) }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val snapshot = remember(logs, range, now) { InsightsCalculator.compute(logs, range, now, zone, today) }
    var selectedCell by remember { mutableStateOf<HeatmapCell?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
                .testTag("insights_dialog"),
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_insights_chart),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Insights", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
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
                        Text("No stats yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Log a few Moments and Things to light up your activity heatmap and daily rhythm.",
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
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Range switcher: 7D | 30D | All
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            InsightsRange.entries.forEachIndexed { idx, r ->
                                SegmentedButton(
                                    selected = range == r,
                                    onClick = { range = r },
                                    shape = SegmentedButtonDefaults.itemShape(idx, InsightsRange.entries.size),
                                ) { Text(r.label) }
                            }
                        }

                        // Summary metrics grid
                        SummaryMetrics(snapshot, use24h)

                        // 12-week interactive heatmap
                        HeatmapCard(
                            snapshot = snapshot,
                            selected = selectedCell,
                            onSelect = { selectedCell = if (selectedCell?.date == it.date) null else it },
                            onFilterDay = {
                                onFilterDay(it)
                                onDismiss()
                            },
                        )

                        // Time by Tag
                        if (snapshot.tagStats.isNotEmpty()) {
                            TagBreakdownCard(snapshot)
                        }

                        // 24h Rhythm
                        HourlyRhythmCard(snapshot, use24h)

                        // Top Recurring Things
                        if (snapshot.recurringThings.isNotEmpty()) {
                            RecurringThingsCard(snapshot, use24h)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetrics(snapshot: InsightsSnapshot, use24h: Boolean) {
    val peakLabel = snapshot.peakHour?.let { formatHour(it, use24h) } ?: "—"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricTile(
            label = "Moment time",
            value = if (snapshot.totalMomentMinutes == 0L) "0m" else Formatters.duration(Duration.ofMinutes(snapshot.totalMomentMinutes)),
            sub = if (snapshot.momentCount == 1) "1 moment" else "${snapshot.momentCount} moments",
            modifier = Modifier.weight(1f),
        )
        MetricTile(
            label = "Things",
            value = snapshot.thingCount.toString(),
            sub = "${snapshot.activeDays} active d",
            modifier = Modifier.weight(1f),
        )
        MetricTile(
            label = "Peak hour",
            value = peakLabel,
            sub = "${snapshot.currentStreak}d streak",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
    }
}

@Composable
private fun HeatmapCard(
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
    val dayLetters = listOf("M", "", "W", "", "F", "", "S")

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().testTag("heatmap_card"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Activity heatmap", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "${snapshot.currentStreak}d · best ${snapshot.bestStreak}d",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 7 horizontal rows (Mon..Sun) × 12 week columns so day labels align to each row's exact center.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (dayIdx in 0 until 7) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            dayLetters[dayIdx],
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(14.dp),
                        )
                        snapshot.heatmapWeeks.forEach { week ->
                            val cell = week[dayIdx]
                            val isSelected = selected?.date == cell.date
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (cell.isFuture) Color.Transparent else levelColors[cell.level])
                                    .then(
                                        if (isSelected) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(4.dp))
                                        else Modifier,
                                    )
                                    .clickable(enabled = !cell.isFuture) { onSelect(cell) },
                            )
                        }
                    }
                }
            }

            // Legend
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("12 weeks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("Less", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                levelColors.forEach { c ->
                    Box(Modifier.padding(horizontal = 2.dp).size(10.dp).clip(RoundedCornerShape(2.dp)).background(c))
                }
                Spacer(Modifier.width(6.dp))
                Text("More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Selected day detail + filter jump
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
                                    add("${cell.momentCount} moment${if (cell.momentCount == 1) "" else "s"}$dur")
                                }
                                if (cell.thingCount > 0) {
                                    add("${cell.thingCount} thing${if (cell.thingCount == 1) "" else "s"}")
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

@Composable
private fun TagBreakdownCard(snapshot: InsightsSnapshot) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("By tag", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            snapshot.tagStats.take(6).forEach { stat ->
                val color = stat.tag?.let { Color(it.color) } ?: MaterialTheme.colorScheme.outline
                val name = stat.tag?.name ?: "Untagged"
                val rightLabel = buildString {
                    if (stat.minutes > 0) append(Formatters.duration(Duration.ofMinutes(stat.minutes))).append(" · ")
                    append("${stat.count}")
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(color, size = 10)
                        Spacer(Modifier.width(8.dp))
                        Text(name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(stat.share.coerceIn(0.04f, 1f))
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(color),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyRhythmCard(snapshot: InsightsSnapshot, use24h: Boolean) {
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val max = snapshot.hourlyCounts.maxOrNull()?.coerceAtLeast(1) ?: 1

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Daily rhythm (24h)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(56.dp)) {
                val gap = 3.dp.toPx()
                val barW = (size.width - gap * 23) / 24f
                val radius = CornerRadius(barW / 2f, barW / 2f)
                snapshot.hourlyCounts.forEachIndexed { h, count ->
                    val x = h * (barW + gap)
                    drawRoundRect(trackColor, Offset(x, 0f), Size(barW, size.height), radius)
                    if (count > 0) {
                        val barH = (count.toFloat() / max * size.height).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(barColor, Offset(x, size.height - barH), Size(barW, barH), radius)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(0, 6, 12, 18, 23).forEach { h ->
                    Text(formatHour(h, use24h), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun RecurringThingsCard(snapshot: InsightsSnapshot, use24h: Boolean) {
    val formatter = remember(use24h) {
        DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a", Locale.getDefault())
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Top Things", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            snapshot.recurringThings.forEach { stat ->
                val typicalTime = LocalTime.of(stat.typicalMinuteOfDay / 60, stat.typicalMinuteOfDay % 60).format(formatter)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_thing_point),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stat.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${stat.count}× · ~$typicalTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatHour(hour: Int, use24h: Boolean): String = when {
    use24h -> "%02dh".format(hour)
    hour == 0 -> "12a"
    hour < 12 -> "${hour}a"
    hour == 12 -> "12p"
    else -> "${hour - 12}p"
}

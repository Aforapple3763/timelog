package com.timelog.ui.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.timelog.domain.DateRangeFilter
import com.timelog.domain.Formatters
import com.timelog.domain.LogFilter
import com.timelog.domain.Tag
import com.timelog.domain.TypeFilter
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.components.PillToggleChip
import com.timelog.ui.components.TagChip
import java.time.Instant
import java.time.ZoneOffset

/** Compact Material 3 Expressive ModalBottomSheet for filtering by type, tags, and date range with tonal section separation. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FilterDialog(
    filter: LogFilter,
    tags: List<Tag>,
    onApply: (LogFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    var type by remember { mutableStateOf(filter.type) }
    var tagIds by remember { mutableStateOf(filter.tagIds) }
    var range by remember { mutableStateOf(filter.range) }
    var pickCustom by remember { mutableStateOf(false) }
    val hasSelection = type != TypeFilter.ALL || tagIds.isNotEmpty() || range != DateRangeFilter.AnyTime
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("filter_dialog"),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Filter logs", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
            }

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterCard("Type") {
                    ExpressiveChoiceRow(
                        options = listOf(TypeFilter.ALL to "All", TypeFilter.MOMENTS to "Sessions", TypeFilter.THINGS to "Moments"),
                        selected = type,
                        onSelect = { type = it },
                    )
                }

                FilterCard("Tags") {
                    if (tags.isEmpty()) {
                        Text(
                            "No tags yet. Add them in Settings or while logging.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tags.forEach { tag ->
                                TagChip(tag, tag.id in tagIds) {
                                    tagIds = if (tag.id in tagIds) tagIds - tag.id else tagIds + tag.id
                                }
                            }
                        }
                    }
                }

                FilterCard("Date range") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(
                            DateRangeFilter.AnyTime to "Any time",
                            DateRangeFilter.Today to "Today",
                            DateRangeFilter.Last7Days to "Last 7 days",
                            DateRangeFilter.Last30Days to "Last 30 days",
                        ).forEach { (value, label) ->
                            PillToggleChip(label = label, selected = range == value, onClick = { range = value })
                        }
                        val custom = range as? DateRangeFilter.Custom
                        PillToggleChip(
                            label = custom?.let { "${Formatters.date(it.from)} – ${Formatters.date(it.to)}" } ?: "Custom…",
                            selected = custom != null,
                            onClick = { pickCustom = true },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasSelection) {
                    TextButton(onClick = {
                        type = TypeFilter.ALL
                        tagIds = emptySet()
                        range = DateRangeFilter.AnyTime
                    }) { Text("Reset") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(6.dp))
                Button(onClick = { onApply(LogFilter(type = type, tagIds = tagIds, range = range)) }) { Text("Apply") }
            }
        }
    }

    if (pickCustom) {
        val initial = range as? DateRangeFilter.Custom
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = initial?.from?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialSelectedEndDateMillis = initial?.to?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickCustom = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val from = state.selectedStartDateMillis!!.toUtcDate()
                        val to = (state.selectedEndDateMillis ?: state.selectedStartDateMillis!!).toUtcDate()
                        range = DateRangeFilter.Custom(from, to)
                        pickCustom = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickCustom = false }) { Text("Cancel") } },
        ) {
            DateRangePicker(state = state, modifier = Modifier.padding(top = 16.dp).height(500.dp))
        }
    }
}

private fun Long.toUtcDate() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun FilterCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

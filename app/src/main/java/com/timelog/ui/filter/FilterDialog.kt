package com.timelog.ui.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.timelog.domain.DateRangeFilter
import com.timelog.domain.Formatters
import com.timelog.domain.LogFilter
import com.timelog.domain.Tag
import com.timelog.domain.TypeFilter
import com.timelog.ui.components.TagChip
import java.time.Instant
import java.time.ZoneOffset

/** "History, timeline, tags or filter": type, tags and date range. */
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

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("filter_dialog"),
        title = { Text("Filter") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Label("Type")
                val types = listOf(TypeFilter.ALL to "All", TypeFilter.MOMENTS to "Moments", TypeFilter.THINGS to "Things")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    types.forEachIndexed { i, (value, label) ->
                        SegmentedButton(
                            selected = type == value,
                            onClick = { type = value },
                            shape = SegmentedButtonDefaults.itemShape(i, types.size),
                        ) { Text(label) }
                    }
                }

                Spacer8()
                Label("Tags")
                if (tags.isEmpty()) {
                    Text(
                        "No tags yet. Add them in Settings or while logging.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tags.forEach { tag ->
                            TagChip(tag, tag.id in tagIds) {
                                tagIds = if (tag.id in tagIds) tagIds - tag.id else tagIds + tag.id
                            }
                        }
                    }
                }

                Spacer8()
                Label("Date")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        DateRangeFilter.AnyTime to "Any time",
                        DateRangeFilter.Today to "Today",
                        DateRangeFilter.Last7Days to "Last 7 days",
                        DateRangeFilter.Last30Days to "Last 30 days",
                    ).forEach { (value, label) ->
                        FilterChip(selected = range == value, onClick = { range = value }, label = { Text(label) })
                    }
                    val custom = range as? DateRangeFilter.Custom
                    FilterChip(
                        selected = custom != null,
                        onClick = { pickCustom = true },
                        label = {
                            Text(custom?.let { "${Formatters.date(it.from)} – ${Formatters.date(it.to)}" } ?: "Custom…")
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(LogFilter(type = type, tagIds = tagIds, range = range)) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = {
                type = TypeFilter.ALL
                tagIds = emptySet()
                range = DateRangeFilter.AnyTime
            }) { Text("Reset") }
        },
    )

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
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Spacer8() = androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))

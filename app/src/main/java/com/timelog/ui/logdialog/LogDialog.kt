package com.timelog.ui.logdialog

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import com.timelog.domain.LogDraft
import com.timelog.domain.LogItem
import com.timelog.domain.Tag
import com.timelog.ui.components.DateTimeField
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.components.TagChip
import com.timelog.ui.theme.MonoTimeStyle
import com.timelog.ui.theme.TagPalette
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Material 3 Expressive ModalBottomSheet for creating & editing Moments and Things.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LogDialog(
    editing: LogItem?,
    initialType: LogType = LogType.MOMENT,
    prefillTitle: String? = null,
    prefillTagId: Long? = null,
    now: Instant,
    tags: List<Tag>,
    recentThingTitles: List<String>,
    recentMomentTitles: List<String>,
    use24h: Boolean,
    onCreateTag: suspend (name: String, color: Int) -> Tag?,
    onSave: (LogDraft) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var type by rememberSaveable { mutableStateOf(editing?.type ?: initialType) }
    var title by rememberSaveable { mutableStateOf(editing?.title ?: prefillTitle.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(editing?.description.orEmpty()) }
    var start by rememberSaveable { mutableStateOf(editing?.start ?: now) }
    var end by rememberSaveable { mutableStateOf(editing?.end) }
    var selectedTags by rememberSaveable {
        mutableStateOf(
            editing?.tags?.map { it.id }?.toSet()
                ?: prefillTagId?.let(::setOf)
                ?: emptySet(),
        )
    }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val draft = LogDraft(
        id = editing?.id ?: 0,
        type = type,
        title = title,
        description = description,
        start = start,
        end = if (type == LogType.MOMENT) end else null,
        tagIds = selectedTags,
    )
    val error = draft.normalized().validate()
    val keyboard = LocalSoftwareKeyboardController.current
    val close = { keyboard?.hide(); onDismiss() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = sheetState,
        modifier = Modifier.testTag("log_dialog"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (editing == null) "New log" else "Edit log",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close") }
            }

            // Material 3 Expressive Connected Toggle Group: Sessions | Moments
            ExpressiveChoiceRow(
                options = listOf(LogType.MOMENT to "Sessions", LogType.THING to "Moments"),
                selected = type,
                onSelect = { type = it },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                itemTag = { if (it == LogType.MOMENT) "tab_sessions" else "tab_moments" },
            )

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text(if (type == LogType.THING) "e.g. Reached home" else "e.g. Study session") },
                    singleLine = true,
                    isError = showErrors && title.isBlank(),
                    supportingText = if (showErrors && title.isBlank()) ({ Text("Title is required") }) else null,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("title"),
                )
                val suggestions = (if (type == LogType.THING) recentThingTitles else recentMomentTitles)
                    .filter { it != title && (title.isBlank() || it.contains(title.trim(), ignoreCase = true)) }
                if (suggestions.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(suggestions) { s -> SuggestionChip(onClick = { title = s }, label = { Text(s) }) }
                    }
                }

                // Time / moment
                if (type == LogType.THING) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Time", Modifier.weight(1f))
                        TextButton(onClick = { start = Instant.now() }) { Text("Now") }
                    }
                    DateTimeField(start, { start = it }, use24h)
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Start · point A", Modifier.weight(1f))
                        TextButton(onClick = { start = Instant.now() }) { Text("Now") }
                    }
                    DateTimeField(start, { start = it }, use24h)
                    SectionLabel("End · point B")
                    val b = end
                    if (b == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Timer, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (editing?.isRunning == true) "Still running" else "Leave empty to keep running",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { end = maxOf(Instant.now(), start) }) { Text("Set end") }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            DateTimeField(b, { end = it }, use24h, modifier = Modifier.weight(1f))
                            IconButton(onClick = { end = null }) { Icon(Icons.Outlined.Close, "Clear end") }
                        }
                        val d = Duration.between(start, b)
                        Text(
                            if (d.isNegative) "End is before start" else "Duration: ${Formatters.duration(d)}",
                            style = MonoTimeStyle,
                            color = if (d.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("description"),
                )

                SectionLabel("Tags")
                TagPicker(
                    tags = tags,
                    selected = selectedTags,
                    onToggle = { id -> selectedTags = if (id in selectedTags) selectedTags - id else selectedTags + id },
                    onCreateTag = onCreateTag,
                    onCreated = { selectedTags = selectedTags + it.id },
                )
            }

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editing != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = close) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (error == null) {
                            keyboard?.hide()
                            onSave(draft)
                        } else {
                            showErrors = true
                        }
                    },
                    modifier = Modifier.testTag("save"),
                ) {
                    Text(
                        when {
                            editing != null -> "Save"
                            type == LogType.MOMENT && end == null -> "Start session"
                            type == LogType.MOMENT -> "Log session"
                            else -> "Log moment"
                        },
                    )
                }
            }
        }
    }

    if (confirmDelete && editing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this log?") },
            text = { Text("\"${editing.title}\" will be removed.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(editing.id) }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagPicker(
    tags: List<Tag>,
    selected: Set<Long>,
    onToggle: (Long) -> Unit,
    onCreateTag: suspend (String, Int) -> Tag?,
    onCreated: (Tag) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    fun submit() {
        val name = newName.trim()
        if (name.isEmpty()) return
        scope.launch {
            val color = TagPalette[(tags.size) % TagPalette.size].toArgb()
            onCreateTag(name, color)?.let(onCreated)
            newName = ""
            adding = false
        }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag -> TagChip(tag, tag.id in selected) { onToggle(tag.id) } }
        if (!adding) {
            InputChip(
                selected = false,
                onClick = { adding = true },
                label = { Text("New tag") },
                leadingIcon = { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)) },
            )
        }
    }
    if (adding) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = newName,
            onValueChange = { newName = it },
            label = { Text("Tag name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = {
                Row {
                    IconButton(onClick = { submit() }, enabled = newName.isNotBlank()) { Icon(Icons.Outlined.Add, "Add tag") }
                    IconButton(onClick = { adding = false; newName = "" }) { Icon(Icons.Outlined.Close, "Cancel") }
                }
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
}

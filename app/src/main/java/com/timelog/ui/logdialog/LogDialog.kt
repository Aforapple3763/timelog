package com.timelog.ui.logdialog

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Replay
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
 * Compact Material 3 Expressive ModalBottomSheet for creating & editing Sessions and Moments.
 * Uses subtle tonal surface cards to cleanly separate Entry, Time, and Tags without excess whitespace,
 * and replaces the always-open description box with an on-demand "+ Add note" control.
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
    onRepeat: ((LogItem) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var type by rememberSaveable { mutableStateOf(editing?.type ?: initialType) }
    var title by rememberSaveable { mutableStateOf(editing?.title ?: prefillTitle.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(editing?.description.orEmpty()) }
    var noteOpen by rememberSaveable { mutableStateOf(!editing?.description.isNullOrBlank()) }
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
        description = if (noteOpen) note else null,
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
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (editing == null) "New log" else "Edit log",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close") }
            }

            ExpressiveChoiceRow(
                options = listOf(LogType.MOMENT to "Sessions", LogType.THING to "Moments"),
                selected = type,
                onSelect = { type = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                itemTag = { if (it == LogType.MOMENT) "tab_sessions" else "tab_moments" },
            )

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Card 1: Title, suggestions, and collapsible "+ Add note"
                SheetSectionCard {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        placeholder = { Text(if (type == LogType.THING) "e.g. Reached home" else "e.g. Study session") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        isError = showErrors && title.isBlank(),
                        supportingText = if (showErrors && title.isBlank()) ({ Text("Title is required") }) else null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().testTag("title"),
                    )

                    val suggestions = (if (type == LogType.THING) recentThingTitles else recentMomentTitles)
                        .filter { it != title && (title.isBlank() || it.contains(title.trim(), ignoreCase = true)) }
                    if (suggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(suggestions) { s -> SuggestionChip(onClick = { title = s }, label = { Text(s) }) }
                        }
                    }

                    if (!noteOpen) {
                        TextButton(
                            onClick = { noteOpen = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("add_note_btn"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.StickyNote2,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add note")
                        }
                    } else {
                        val noteFocus = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            if (editing == null && note.isEmpty()) noteFocus.requestFocus()
                        }
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Note") },
                            placeholder = { Text("Optional context (e.g. Chapter 4)") },
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        note = ""
                                        noteOpen = false
                                    },
                                ) {
                                    Icon(Icons.Outlined.Close, "Remove note", modifier = Modifier.size(18.dp))
                                }
                            },
                            modifier = Modifier.fillMaxWidth().focusRequester(noteFocus).testTag("description"),
                        )
                    }
                }

                // Card 2: Time (with quick -5m / -15m / -30m offset chips + clean A/B divider)
                SheetSectionCard {
                    TimeHeaderRow(
                        label = if (type == LogType.THING) "Time" else "Start · point A",
                        onPickOffsetMinutes = { mins -> start = Instant.now().minusSeconds(mins * 60L) },
                    )
                    DateTimeField(start, { start = it }, use24h)

                    if (type == LogType.MOMENT) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                        SectionLabel("End · point B")
                        val b = end
                        if (b == null) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (editing?.isRunning == true) "Still running" else "Runs live until stopped",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { end = maxOf(Instant.now(), start) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) { Text("Set end") }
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
                                color = if (d.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Card 3: Tags
                SheetSectionCard {
                    SectionLabel("Tags")
                    TagPicker(
                        tags = tags,
                        selected = selectedTags,
                        onToggle = { id -> selectedTags = if (id in selectedTags) selectedTags - id else selectedTags + id },
                        onCreateTag = onCreateTag,
                        onCreated = { selectedTags = selectedTags + it.id },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (editing != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                    if (!editing.isRunning && onRepeat != null) {
                        TextButton(
                            onClick = {
                                keyboard?.hide()
                                onRepeat(editing)
                            },
                        ) {
                            Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (editing.isMoment) "Start again" else "Log again")
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = close) { Text("Cancel") }
                Spacer(Modifier.width(6.dp))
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
private fun SheetSectionCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun TimeHeaderRow(label: String, onPickOffsetMinutes: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SectionLabel(label, Modifier.weight(1f))
        listOf(0 to "Now", 5 to "-5m", 15 to "-15m", 30 to "-30m").forEach { (mins, text) ->
            Surface(
                onClick = { onPickOffsetMinutes(mins) },
                shape = CircleShape,
                color = if (mins == 0) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(
                    text,
                    style = MonoTimeStyle,
                    color = if (mins == 0) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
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
            shape = RoundedCornerShape(14.dp),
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

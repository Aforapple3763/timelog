package com.timelog.ui.logdialog

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import com.timelog.domain.LogDraft
import com.timelog.domain.LogItem
import com.timelog.domain.Tag
import com.timelog.domain.TitleSuggestion
import com.timelog.domain.bestInlineSuggestion
import com.timelog.domain.matchQuery
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.DateTimeField
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.components.TagChip
import com.timelog.ui.theme.MonoTimeStyle
import com.timelog.ui.theme.TagPalette
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Compact Material 3 Expressive ModalBottomSheet for creating & editing Sessions and Moments.
 * Uses tonal surface cards to cleanly separate Entry, Time, and Tags, provides quiet time-of-day
 * inline Fill + 1+ char typing autocomplete with auto-tag fill, and keeps tags on one scrollable row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogDialog(
    editing: LogItem?,
    initialType: LogType = LogType.MOMENT,
    prefillTitle: String? = null,
    prefillTagId: Long? = null,
    now: Instant,
    tags: List<Tag>,
    sessionSuggestions: List<TitleSuggestion>,
    momentSuggestions: List<TitleSuggestion>,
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
    var userModifiedTags by rememberSaveable { mutableStateOf(editing != null || prefillTagId != null) }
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
    val zone = ZoneId.systemDefault()
    val showQuickTimeOffsets = editing == null || start.atZone(zone).toLocalDate() == LocalDate.now(zone)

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
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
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
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                itemTag = { if (it == LogType.MOMENT) "tab_sessions" else "tab_moments" },
            )

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Card 1: Title + optional Note
                SheetSectionCard {
                    val tagsById = remember(tags) { tags.associateBy { it.id } }
                    val nowMinuteOfDay = remember(now) {
                        val lt = now.atZone(zone).toLocalTime()
                        lt.hour * 60 + lt.minute
                    }
                    var titleFocused by remember { mutableStateOf(false) }
                    var dismissedQuery by remember { mutableStateOf<String?>(null) }
                    val pool = if (type == LogType.THING) momentSuggestions else sessionSuggestions
                    val inlineHint = remember(pool, editing, title, nowMinuteOfDay) {
                        if (editing == null && title.isEmpty()) pool.bestInlineSuggestion(nowMinuteOfDay) else null
                    }
                    val matches = remember(pool, title, nowMinuteOfDay) {
                        pool.matchQuery(title, limit = 4, nowMinuteOfDay = nowMinuteOfDay)
                    }
                    val showAutocomplete = titleFocused && title.isNotBlank() && matches.isNotEmpty() && dismissedQuery != title

                    ExposedDropdownMenuBox(
                        expanded = showAutocomplete,
                        onExpandedChange = {},
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = {
                                title = it
                                dismissedQuery = null
                            },
                            label = { Text("Title") },
                            placeholder = {
                                val text = inlineHint?.let { "e.g. ${it.title}" }
                                    ?: if (type == LogType.THING) "e.g. Reached home" else "e.g. Study session"
                                Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            trailingIcon = if (inlineHint != null) ({
                                val hintTags = inlineHint.lastTagIds.mapNotNull { tagsById[it] }
                                Surface(
                                    onClick = {
                                        title = inlineHint.title
                                        dismissedQuery = inlineHint.title
                                        if (!userModifiedTags) {
                                            selectedTags = hintTags.mapTo(HashSet()) { it.id }
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("fill_inline_suggestion"),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        hintTags.firstOrNull()?.let { ColorDot(Color(it.color), size = 7) }
                                        Text(
                                            "Fill",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }) else null,
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            isError = showErrors && title.isBlank(),
                            supportingText = if (showErrors && title.isBlank()) ({ Text("Title is required") }) else null,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled = true)
                                .onFocusChanged { titleFocused = it.isFocused }
                                .testTag("title"),
                        )
                        ExposedDropdownMenu(
                            expanded = showAutocomplete,
                            onDismissRequest = { dismissedQuery = title },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        ) {
                            matches.forEach { suggestion ->
                                val matchedTags = suggestion.lastTagIds.mapNotNull { tagsById[it] }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            suggestion.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    trailingIcon = if (matchedTags.isNotEmpty() || suggestion.count > 1) ({
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            matchedTags.take(2).forEach { tag ->
                                                ColorDot(Color(tag.color), size = 8)
                                            }
                                            if (suggestion.count > 1) {
                                                Text(
                                                    "×${suggestion.count}",
                                                    style = MonoTimeStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }) else null,
                                    onClick = {
                                        title = suggestion.title
                                        dismissedQuery = suggestion.title
                                        if (!userModifiedTags) {
                                            selectedTags = matchedTags.mapTo(HashSet()) { it.id }
                                        }
                                    },
                                )
                            }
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

                // Card 2: Time
                SheetSectionCard {
                    TimeHeaderRow(
                        label = if (type == LogType.THING) "Time" else "Start",
                        showQuickOffsets = showQuickTimeOffsets,
                        onPickOffsetMinutes = { mins -> start = Instant.now().minusSeconds(mins * 60L) },
                    )
                    DateTimeField(start, { start = it }, use24h)

                    if (type == LogType.MOMENT) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                        SectionLabel("End")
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
                        onToggle = { id ->
                            userModifiedTags = true
                            selectedTags = if (id in selectedTags) selectedTags - id else selectedTags + id
                        },
                        onCreateTag = onCreateTag,
                        onCreated = {
                            userModifiedTags = true
                            selectedTags = selectedTags + it.id
                        },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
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
private fun TimeHeaderRow(
    label: String,
    showQuickOffsets: Boolean,
    onPickOffsetMinutes: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SectionLabel(label)
        if (showQuickOffsets) {
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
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

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(tags, key = { it.id }) { tag ->
            TagChip(tag, tag.id in selected) { onToggle(tag.id) }
        }
        if (!adding) {
            item(key = "add-tag") {
                if (tags.isEmpty()) {
                    Surface(
                        onClick = { adding = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("add_tag_compact"),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text("New tag", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Surface(
                        onClick = { adding = true },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("add_tag_compact"),
                    ) {
                        Box(
                            Modifier.size(36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = "New tag",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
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

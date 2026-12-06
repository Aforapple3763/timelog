package com.timelog.ui.logdialog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import com.timelog.domain.LogDraft
import com.timelog.domain.LogItem
import com.timelog.domain.RankedSuggestion
import com.timelog.domain.Tag
import com.timelog.domain.TitleSuggestion
import com.timelog.domain.accessorySuggestions
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.DateTimeField
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.components.TagChip
import com.timelog.ui.theme.MonoTimeStyle
import com.timelog.ui.theme.TagPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Material 3 Expressive ModalBottomSheet for creating & editing Sessions and Moments:
 *  - Card-integrated borderless Title + Note surface (zero box-inside-a-box, subtle focus border on the card).
 *  - Thumb-zone Keyboard Accessory Suggestion Strip pinned above the action bar (time-of-day, day-of-week,
 *    and on-device Markov "usually next" ranking; never clutters Title or covers Start/Tags).
 *  - Borderless tonal Date/Time pills, quick Start offsets, quick End duration presets, and zero-box tag creator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogDialog(
    editing: LogItem?,
    initialType: LogType = LogType.MOMENT,
    prefillTitle: String? = null,
    prefillTagId: Long? = null,
    prefillStart: Instant? = null,
    prefillEnd: Instant? = null,
    recentAnchorTitle: String? = null,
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
    var start by rememberSaveable { mutableStateOf(editing?.start ?: prefillStart ?: now) }
    var end by rememberSaveable { mutableStateOf(editing?.end ?: prefillEnd) }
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
    var titleFocused by remember { mutableStateOf(false) }
    var noteFocused by remember { mutableStateOf(false) }
    var dismissedQuery by remember { mutableStateOf<String?>(null) }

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
    val haptics = LocalHapticFeedback.current
    val close = { keyboard?.hide(); onDismiss() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = ZoneId.systemDefault()
    val showQuickTimeOffsets = editing == null && prefillStart == null ||
        start.atZone(zone).toLocalDate() == LocalDate.now(zone)

    val tagsById = remember(tags) { tags.associateBy { it.id } }
    val zonedNow = remember(now, zone) { now.atZone(zone) }
    val nowMinuteOfDay = remember(zonedNow) { zonedNow.hour * 60 + zonedNow.minute }
    val isWeekend = remember(zonedNow) {
        zonedNow.dayOfWeek == DayOfWeek.SATURDAY || zonedNow.dayOfWeek == DayOfWeek.SUNDAY
    }
    val pool = if (type == LogType.THING) momentSuggestions else sessionSuggestions
    val accessoryMatches = remember(pool, title, nowMinuteOfDay, isWeekend, recentAnchorTitle) {
        pool.accessorySuggestions(
            query = title,
            nowMinuteOfDay = nowMinuteOfDay,
            isWeekend = isWeekend,
            recentAnchorTitle = recentAnchorTitle,
            limit = 4,
        )
    }
    val showAccessoryStrip = editing == null &&
        titleFocused &&
        accessoryMatches.isNotEmpty() &&
        dismissedQuery != title

    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (editing == null && prefillTitle.isNullOrBlank()) {
            delay(140)
            runCatching { titleFocus.requestFocus() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = sheetState,
        modifier = Modifier.testTag("log_dialog"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        editing != null -> "Edit log"
                        prefillStart != null && prefillEnd != null -> "Fill gap"
                        else -> "New log"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close") }
            }

            ExpressiveChoiceRow(
                options = listOf(LogType.MOMENT to "Sessions", LogType.THING to "Moments"),
                selected = type,
                onSelect = {
                    type = it
                    dismissedQuery = null
                },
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
                // Card 1: Seamless Card-Integrated Title + Optional Note (zero nested rectangle)
                val titleError = showErrors && title.isBlank()
                val cardBorderColor by animateColorAsState(
                    targetValue = when {
                        titleError -> MaterialTheme.colorScheme.error
                        titleFocused || noteFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(160),
                    label = "title_card_border",
                )
                SheetSectionCard(
                    border = if (cardBorderColor.alpha > 0.01f) BorderStroke(1.5.dp, cardBorderColor) else null,
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.weight(1f).padding(vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (title.isEmpty()) {
                                Text(
                                    text = if (type == LogType.THING) "What happened?" else "What are you working on?",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = title,
                                onValueChange = {
                                    title = it
                                    dismissedQuery = null
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (error == null) {
                                            keyboard?.hide()
                                            onSave(draft)
                                        } else {
                                            showErrors = true
                                        }
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(titleFocus)
                                    .onFocusChanged { titleFocused = it.isFocused }
                                    .testTag("title"),
                            )
                        }
                        if (title.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    title = ""
                                    dismissedQuery = null
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Clear title",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    if (titleError) {
                        Text(
                            "Title is required",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )

                    AnimatedContent(
                        targetState = noteOpen,
                        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(110)) },
                        label = "note_toggle",
                    ) { open ->
                        if (!open) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { noteOpen = true }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                    .testTag("add_note_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.StickyNote2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    "Add note",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            val noteFocus = remember { FocusRequester() }
                            LaunchedEffect(Unit) {
                                if (editing == null && note.isEmpty()) noteFocus.requestFocus()
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.StickyNote2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 3.dp).size(17.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f)) {
                                    if (note.isEmpty()) {
                                        Text(
                                            "Optional context (e.g. Chapter 4)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        )
                                    }
                                    BasicTextField(
                                        value = note,
                                        onValueChange = { note = it },
                                        maxLines = 4,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(noteFocus)
                                            .onFocusChanged { noteFocused = it.isFocused }
                                            .testTag("description"),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        note = ""
                                        noteOpen = false
                                    },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Remove note",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Card 2: Time + Quick Offsets + Smart Duration Presets
                SheetSectionCard {
                    val activeOffsetMinutes = remember(start, now) {
                        val diff = Duration.between(start, Instant.now()).toMinutes()
                        listOf(0, 5, 15, 30).firstOrNull { kotlin.math.abs(diff - it) <= 1L }
                    }
                    TimeHeaderRow(
                        label = if (type == LogType.THING) "Time" else "Start",
                        showQuickOffsets = showQuickTimeOffsets,
                        activeOffsetMinutes = activeOffsetMinutes,
                        onPickOffsetMinutes = { mins -> start = Instant.now().minusSeconds(mins * 60L) },
                    )
                    DateTimeField(start, { start = it }, use24h)

                    AnimatedVisibility(
                        visible = type == LogType.MOMENT,
                        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(130)),
                        exit = shrinkVertically(tween(130)) + fadeOut(tween(100)),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                            val b = end
                            if (b == null) {
                                SectionLabel("End")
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
                                val d = Duration.between(start, b)
                                val currentMins = if (!d.isNegative) d.toMinutes() else -1L
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SectionLabel("End")
                                    Spacer(Modifier.weight(1f))
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 120 to "2h").forEach { (mins, label) ->
                                            val active = currentMins == mins.toLong()
                                            Surface(
                                                onClick = { end = start.plusSeconds(mins * 60L) },
                                                shape = CircleShape,
                                                color = if (active) MaterialTheme.colorScheme.secondaryContainer
                                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                            ) {
                                                Text(
                                                    label,
                                                    style = MonoTimeStyle,
                                                    color = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    DateTimeField(b, { end = it }, use24h, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { end = null }) { Icon(Icons.Outlined.Close, "Clear end") }
                                }
                                Text(
                                    if (d.isNegative) "End is before start" else "Duration: ${Formatters.duration(d)}",
                                    style = MonoTimeStyle,
                                    color = if (d.isNegative) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                // Card 3: Tags + Borderless Inline Color-Picking Creator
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

            // Thumb-Zone Keyboard Accessory Suggestion Strip (rides right above the bottom bar & keyboard)
            AnimatedVisibility(
                visible = showAccessoryStrip,
                enter = expandVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120)),
                exit = shrinkVertically(tween(110)) + fadeOut(tween(90)),
            ) {
                KeyboardAccessorySuggestionStrip(
                    query = title,
                    suggestions = accessoryMatches,
                    tagsById = tagsById,
                    onPick = { picked ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        title = picked.title
                        dismissedQuery = picked.title
                        if (!userModifiedTags) {
                            selectedTags = picked.lastTagIds.filter { it in tagsById }.toSet()
                        }
                    },
                )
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

/**
 * Research-backed thumb-zone Keyboard Accessory Suggestion Strip (Gboard / Todoist / Apple Reminders pattern):
 * stays completely out of the Title input and never covers Start/End/Tags.
 */
@Composable
private fun KeyboardAccessorySuggestionStrip(
    query: String,
    suggestions: List<RankedSuggestion>,
    tagsById: Map<Long, Tag>,
    onPick: (TitleSuggestion) -> Unit,
) {
    val trimmedQuery = query.trim()
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("suggestion_strip"),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(suggestions, key = { it.suggestion.title.lowercase() }) { ranked ->
                val s = ranked.suggestion
                val firstTag = s.lastTagIds.firstNotNullOfOrNull { tagsById[it] }
                val highlightNext = ranked.isPredictedNext && trimmedQuery.isEmpty()
                val bg = if (highlightNext) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest
                val fg = if (highlightNext) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.onSurface
                val metaColor = if (highlightNext) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                else MaterialTheme.colorScheme.onSurfaceVariant

                Surface(
                    onClick = { onPick(s) },
                    shape = CircleShape,
                    color = bg,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("suggestion_pill"),
                ) {
                    Row(
                        Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        firstTag?.let { ColorDot(Color(it.color), size = 8) }
                        Text(
                            text = highlightMatch(s.title, trimmedQuery),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = when {
                            highlightNext -> "next"
                            s.avgDurationMinutes != null && s.count >= 2 ->
                                "~${Formatters.duration(Duration.ofMinutes(s.avgDurationMinutes))}"
                            else -> null
                        }
                        if (meta != null) {
                            Text(
                                text = meta,
                                style = MonoTimeStyle.copy(fontSize = 11.sp),
                                color = metaColor,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun highlightMatch(title: String, query: String) = buildAnnotatedString {
    if (query.isEmpty()) {
        append(title)
        return@buildAnnotatedString
    }
    val idx = title.indexOf(query, ignoreCase = true)
    if (idx < 0) {
        append(title)
        return@buildAnnotatedString
    }
    append(title.substring(0, idx))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
        append(title.substring(idx, idx + query.length))
    }
    append(title.substring(idx + query.length))
}

@Composable
private fun SheetSectionCard(
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = border,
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
    activeOffsetMinutes: Int?,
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
                    val active = activeOffsetMinutes == mins
                    Surface(
                        onClick = { onPickOffsetMinutes(mins) },
                        shape = CircleShape,
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(
                            text,
                            style = MonoTimeStyle,
                            color = if (active) MaterialTheme.colorScheme.onSecondaryContainer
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
    var pickedColorIdx by remember(tags.size) { mutableIntStateOf(tags.size % TagPalette.size) }

    fun submit() {
        val name = newName.trim()
        if (name.isEmpty()) return
        scope.launch {
            val color = TagPalette[pickedColorIdx % TagPalette.size].toArgb()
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

    // Zero-box inline new tag creator with instant color swatch selector
    AnimatedVisibility(
        visible = adding,
        enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(130)),
        exit = shrinkVertically(tween(110)) + fadeOut(tween(90)),
    ) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Column(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ColorDot(TagPalette[pickedColorIdx % TagPalette.size], size = 10)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (newName.isEmpty()) {
                            Text(
                                "New tag name",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                        BasicTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }
                    IconButton(
                        onClick = { submit() },
                        enabled = newName.isNotBlank(),
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Check,
                            contentDescription = "Add tag",
                            tint = if (newName.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { adding = false; newName = "" },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Cancel",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TagPalette.forEachIndexed { idx, color ->
                    val isSel = idx == pickedColorIdx % TagPalette.size
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.RadioButton) { pickedColorIdx = idx }
                            .then(
                                if (isSel) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier,
                            )
                            .padding(if (isSel) 3.dp else 0.dp)
                            .clip(CircleShape)
                            .background(color)
                            .semantics {
                                contentDescription = "Tag color ${idx + 1}"
                                this.selected = isSel
                            },
                    )
                }
            }
        }
    }
}

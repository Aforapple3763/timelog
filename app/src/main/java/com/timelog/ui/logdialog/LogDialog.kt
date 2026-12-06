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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timelog.R
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import com.timelog.domain.LogDraft
import com.timelog.domain.LogItem
import com.timelog.domain.Tag
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.DateTimeField
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.components.TagChip
import com.timelog.ui.theme.MonoTimeStyle
import com.timelog.ui.theme.TagPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Material 3 Expressive ModalBottomSheet for creating & editing Sessions and Moments:
 *  - Card 1: Card-integrated borderless Title + aligned inline Note surface (zero nested rectangles).
 *  - Card 2: Tags directly below Title for immediate 1-tap access even while the keyboard is open.
 *  - Card 3: Live-ticking Time ("Now" advances continuously with the clock until manually adjusted) + End presets.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LogDialog(
    editing: LogItem?,
    initialType: LogType = LogType.MOMENT,
    prefillTitle: String? = null,
    prefillTagId: Long? = null,
    prefillStart: Instant? = null,
    prefillEnd: Instant? = null,
    now: Instant,
    tags: List<Tag>,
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
    var followLiveNow by rememberSaveable { mutableStateOf(editing == null && prefillStart == null) }
    var start by rememberSaveable { mutableStateOf(editing?.start ?: prefillStart ?: now) }
    var end by rememberSaveable { mutableStateOf(editing?.end ?: prefillEnd) }
    var liveClock by remember { mutableStateOf(now) }
    var selectedTags by rememberSaveable {
        mutableStateOf(
            editing?.tags?.map { it.id }?.toSet()
                ?: prefillTagId?.let(::setOf)
                ?: emptySet(),
        )
    }
    var showErrors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var noteFocused by remember { mutableStateOf(false) }

    // Keep liveClock ticking; when followLiveNow is active, start stays synced with the real clock across minute rollovers
    LaunchedEffect(followLiveNow) {
        while (true) {
            val current = Instant.now()
            liveClock = current
            if (followLiveNow) {
                start = current
            }
            val millisIntoSecond = System.currentTimeMillis() % 1_000L
            delay((1_000L - millisIntoSecond).coerceAtLeast(150L))
        }
    }

    fun buildDraftForSave(): LogDraft {
        val effectiveStart = if (followLiveNow) Instant.now() else start
        val effectiveEnd = if (type == LogType.MOMENT) end else null
        return LogDraft(
            id = editing?.id ?: 0,
            type = type,
            title = title,
            description = if (noteOpen) note else null,
            start = effectiveStart,
            end = effectiveEnd,
            tagIds = selectedTags,
        )
    }

    val keyboard = LocalSoftwareKeyboardController.current
    val close = { keyboard?.hide(); onDismiss() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = ZoneId.systemDefault()
    val showQuickTimeOffsets = (editing == null && prefillStart == null) ||
        start.atZone(zone).toLocalDate() == LocalDate.now(zone)

    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (editing == null && prefillTitle.isNullOrBlank()) {
            delay(140)
            runCatching { titleFocus.requestFocus() }
        }
    }

    fun submitSave() {
        val saveDraft = buildDraftForSave()
        if (saveDraft.normalized().validate() == null) {
            keyboard?.hide()
            onSave(saveDraft)
        } else {
            showErrors = true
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (editing != null) {
                    val isSession = type == LogType.MOMENT
                    Surface(
                        shape = if (isSession) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Clover4Leaf.toShape(),
                        color = if (isSession) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            painter = painterResource(if (isSession) R.drawable.ic_moment_span else R.drawable.ic_thing_point),
                            contentDescription = null,
                            tint = if (isSession) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                Text(
                    when {
                        editing != null && type == LogType.MOMENT -> "Edit session"
                        editing != null -> "Edit moment"
                        prefillStart != null && prefillEnd != null -> "Fill gap"
                        else -> "New log"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                if (editing != null) {
                    Box {
                        IconButton(onClick = { overflowOpen = true }) {
                            Icon(Icons.Outlined.MoreVert, "More options")
                        }
                        DropdownMenu(
                            expanded = overflowOpen,
                            onDismissRequest = { overflowOpen = false },
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            val toSession = type != LogType.MOMENT
                            DropdownMenuItem(
                                text = { Text(if (toSession) "Convert to session" else "Convert to moment") },
                                leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                                onClick = {
                                    overflowOpen = false
                                    type = if (toSession) LogType.MOMENT else LogType.THING
                                    if (!toSession) end = null
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close") }
            }

            // Show Sessions | Moments switcher only when creating a new log; Edit mode stays focused on its own type
            if (editing == null) {
                ExpressiveChoiceRow(
                    options = listOf(LogType.MOMENT to "Sessions", LogType.THING to "Moments"),
                    selected = type,
                    onSelect = { type = it },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    itemTag = { if (it == LogType.MOMENT) "tab_sessions" else "tab_moments" },
                )
            }

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Card 1: Seamless Card-Integrated Title + Aligned Inline Note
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
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it },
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
                            keyboardActions = KeyboardActions(onDone = { submitSave() }),
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp)
                                .focusRequester(titleFocus)
                                .onFocusChanged { titleFocused = it.isFocused }
                                .testTag("title"),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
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
                                    innerTextField()
                                }
                            },
                        )
                        if (title.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    title = ""
                                    runCatching { titleFocus.requestFocus() }
                                    keyboard?.show()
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
                                    .padding(horizontal = 2.dp, vertical = 6.dp)
                                    .testTag("add_note_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.StickyNote2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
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
                                Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 32.dp)
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                // Icon center at 6 + 9 = 15dp, matching first-line text center (5 + 10 = 15dp) & 30dp close icon center (15dp)
                                Icon(
                                    Icons.AutoMirrored.Outlined.StickyNote2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp).size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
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
                                        .weight(1f)
                                        .padding(top = 5.dp, bottom = 5.dp)
                                        .focusRequester(noteFocus)
                                        .onFocusChanged { noteFocused = it.isFocused }
                                        .testTag("description"),
                                    decorationBox = { innerTextField ->
                                        Box(contentAlignment = Alignment.TopStart) {
                                            if (note.isEmpty()) {
                                                Text(
                                                    "Optional context (e.g. Chapter 4)",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                )
                                            }
                                            innerTextField()
                                        }
                                    },
                                )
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

                // Card 2: Tags (placed directly above Time so tags stay 1-tap accessible with keyboard open)
                SheetSectionCard {
                    SectionLabel("Tags")
                    TagPicker(
                        tags = tags,
                        selected = selectedTags,
                        onToggle = { id ->
                            selectedTags = if (id in selectedTags) selectedTags - id else selectedTags + id
                        },
                        onCreateTag = onCreateTag,
                        onCreated = { selectedTags = selectedTags + it.id },
                    )
                }

                // Card 3: Live-Ticking Time + Quick Offsets + Smart Duration Presets
                SheetSectionCard {
                    val activeOffsetMinutes = remember(followLiveNow, start, liveClock) {
                        if (followLiveNow) {
                            0
                        } else {
                            val diff = Duration.between(start, liveClock).toMinutes()
                            listOf(5, 15, 30).firstOrNull { abs(diff - it) <= 1L }
                        }
                    }
                    TimeHeaderRow(
                        label = if (type == LogType.THING) "Time" else "Start",
                        showQuickOffsets = showQuickTimeOffsets,
                        activeOffsetMinutes = activeOffsetMinutes,
                        onPickOffsetMinutes = { mins ->
                            if (mins == 0) {
                                followLiveNow = true
                                start = Instant.now()
                            } else {
                                followLiveNow = false
                                start = Instant.now().minusSeconds(mins * 60L)
                            }
                        },
                    )
                    DateTimeField(
                        value = start,
                        onValueChange = { picked ->
                            followLiveNow = false
                            start = picked
                        },
                        use24h = use24h,
                    )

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
                                        onClick = {
                                            followLiveNow = false
                                            end = maxOf(Instant.now(), start)
                                        },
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
                                                onClick = {
                                                    followLiveNow = false
                                                    end = start.plusSeconds(mins * 60L)
                                                },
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
                                    if (editing == null) {
                                        IconButton(onClick = { end = null }) { Icon(Icons.Outlined.Close, "Clear end") }
                                    }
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
                    onClick = { submitSave() },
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
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (newName.isEmpty()) {
                                    Text(
                                        "New tag name",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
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

package com.timelog.ui.settings

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.timelog.R
import com.timelog.data.AppAccent
import com.timelog.data.AppSettings
import com.timelog.data.ThemeMode
import com.timelog.domain.SavedPlace
import com.timelog.domain.Tag
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.components.PillToggleChip
import com.timelog.ui.components.TagChip
import com.timelog.ui.theme.MonoTimeStyle
import com.timelog.ui.theme.TagPalette
import com.timelog.ui.theme.swatchColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private const val PRIVACY_POLICY_URL = "https://aforapple3763.github.io/timelog/privacy.html"

private val TagColorNames = listOf(
    "Red", "Orange", "Amber", "Green", "Teal", "Blue", "Purple", "Pink", "Slate",
)

/** Material 3 Expressive ModalBottomSheet for Settings: tags, places, theme, CSV export & privacy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    settings: AppSettings,
    tags: List<Tag>,
    places: List<SavedPlace>,
    logCount: Int,
    checkLocationPermission: () -> Boolean,
    checkBackgroundLocation: () -> Boolean,
    onCurrentLocation: suspend () -> Pair<Double, Double>?,
    onSavePlace: (SavedPlace) -> Unit,
    onTogglePlace: (SavedPlace, Boolean) -> Unit,
    onDeletePlace: (SavedPlace) -> Unit,
    onTestPlace: (SavedPlace) -> Unit,
    onPermissionsUpdated: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onAccent: (AppAccent) -> Unit,
    onUse24h: (Boolean) -> Unit,
    onAddTag: (String, Int) -> Unit,
    onUpdateTag: (Tag) -> Unit,
    onDeleteTag: (Tag) -> Unit,
    onExport: (Uri) -> Unit,
    onImport: (Uri) -> Unit,
    onShowGuide: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    var editingTag by remember { mutableStateOf<Tag?>(null) }
    var editingPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var showBgDisclosure by remember { mutableStateOf(false) }
    var locGranted by remember { mutableStateOf(checkLocationPermission()) }
    var bgGranted by remember { mutableStateOf(checkBackgroundLocation()) }
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "1.0.0"
    }
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh GPS / Background location state if user returns after granting permissions in System Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowLoc = checkLocationPermission()
                val nowBg = checkBackgroundLocation()
                if (nowLoc != locGranted || nowBg != bgGranted) {
                    locGranted = nowLoc
                    bgGranted = nowBg
                    onPermissionsUpdated()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(onExport)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImport)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true) locGranted = true
        onPermissionsUpdated()
    }
    val bgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) bgGranted = true
        onPermissionsUpdated()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("settings_dialog"),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
            }

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Tags card
                SettingsCard(title = "Tags") {
                    tags.forEach { tag ->
                        Row(
                            Modifier.fillMaxWidth().clickable { editingTag = tag }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ColorDot(Color(tag.color), size = 14)
                            Spacer(Modifier.width(14.dp))
                            Text(tag.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Icon(Icons.Outlined.Edit, "Edit ${tag.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(
                        onClick = { editingTag = Tag(0, "", TagPalette[tags.size % TagPalette.size].toArgb()) },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(Icons.Outlined.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Add tag")
                    }
                }

                // Places & Geofences card
                val tagsById = remember(tags) { tags.associateBy { it.id } }
                val placeStatusBadge: Pair<String, Boolean>? = if (places.any { it.enabled }) {
                    when {
                        !locGranted -> "GPS off" to false
                        !bgGranted -> "Needs Always allow" to false
                        else -> "Active" to true
                    }
                } else {
                    null
                }
                SettingsCard(title = "Places & Geofences", badge = placeStatusBadge) {
                    if (places.isEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ill_geofence_place),
                                contentDescription = null,
                                modifier = Modifier.width(68.dp).height(48.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Get a quiet 1-tap prompt like \"Reached home\" when arriving at saved places.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        places.forEach { place ->
                            val linkedTag = place.tagId?.let { tagsById[it] }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { editingPlace = place }
                                    .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_place_pin),
                                    contentDescription = null,
                                    tint = if (place.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(place.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        linkedTag?.let { ColorDot(Color(it.color), size = 8) }
                                    }
                                    Text(
                                        "${place.enterTitle} · ${place.radiusMeters.toInt()}m",
                                        style = MonoTimeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { onTestPlace(place) }) {
                                    Icon(Icons.Outlined.NotificationsActive, "Test alert for ${place.name}", modifier = Modifier.size(20.dp))
                                }
                                Switch(checked = place.enabled, onCheckedChange = { onTogglePlace(place, it) })
                            }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                editingPlace = SavedPlace(
                                    name = "",
                                    latitude = 0.0,
                                    longitude = 0.0,
                                    radiusMeters = 150f,
                                    enterTitle = "Reached home",
                                    exitTitle = "Left home",
                                )
                            },
                        ) {
                            Icon(Icons.Outlined.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add place")
                        }
                        Spacer(Modifier.weight(1f))
                        if (!locGranted) {
                            TextButton(
                                onClick = {
                                    val perms = buildList {
                                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }.toTypedArray()
                                    permLauncher.launch(perms)
                                },
                            ) { Text("Enable GPS") }
                        } else if (!bgGranted) {
                            TextButton(onClick = { showBgDisclosure = true }) {
                                Text("Always allow")
                            }
                        }
                    }
                }

                // Appearance card
                SettingsCard(title = "Appearance") {
                    ExpressiveChoiceRow(
                        options = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"),
                        selected = settings.themeMode,
                        onSelect = onThemeMode,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    Text(
                        "Accent",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AppAccent.entries.forEach { accent ->
                            val selected = settings.accent == accent
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.RadioButton) { onAccent(accent) }
                                    .padding(vertical = 6.dp)
                                    .testTag("accent_${accent.name.lowercase()}"),
                            ) {
                                AccentSwatchDot(accent = accent, selected = selected)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    accent.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { onUse24h(!settings.use24h) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("24-hour time", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = settings.use24h, onCheckedChange = onUse24h)
                    }
                }

                // Data & Privacy card
                SettingsCard(title = "Data & Privacy") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { exportLauncher.launch("timelog-${LocalDate.now()}.csv") },
                            enabled = logCount > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("export_csv"),
                        ) {
                            Icon(Icons.Outlined.FileDownload, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("import_csv"),
                        ) {
                            Icon(Icons.Outlined.FileUpload, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import CSV", maxLines = 1)
                        }
                    }
                    val summaryLine = buildList {
                        add(if (logCount == 1) "1 log" else "$logCount logs")
                        if (tags.isNotEmpty()) add(if (tags.size == 1) "1 tag" else "${tags.size} tags")
                        if (places.isNotEmpty()) add(if (places.size == 1) "1 place" else "${places.size} places")
                    }.joinToString(" · ")
                    Text(
                        summaryLine,
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onShowGuide() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.HelpOutline,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Quick guide", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.PrivacyTip, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Privacy Policy", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Open privacy policy", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }

                Text(
                    "Timelog $appVersion",
                    style = MonoTimeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (showBgDisclosure) {
        AlertDialog(
            onDismissRequest = { showBgDisclosure = false },
            title = { Text("Background location") },
            text = {
                Text(
                    "Timelog uses background location only to send arrival and departure reminders for your saved Places, even when the app is closed.\n\n" +
                        "Your location stays on this device. Timelog has no internet permission and never sends your data anywhere.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBgDisclosure = false
                        bgLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    },
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showBgDisclosure = false }) { Text("Not now") }
            },
        )
    }

    editingTag?.let { tag ->
        TagEditDialog(
            tag = tag,
            existingTags = tags,
            onSave = { name, color ->
                if (tag.id == 0L) onAddTag(name, color) else onUpdateTag(tag.copy(name = name, color = color))
                editingTag = null
            },
            onDelete = if (tag.id == 0L) null else ({ onDeleteTag(tag); editingTag = null }),
            onDismiss = { editingTag = null },
        )
    }

    editingPlace?.let { place ->
        PlaceEditSheet(
            place = place,
            tags = tags,
            onCurrentLocation = onCurrentLocation,
            onSave = { updated -> onSavePlace(updated); editingPlace = null },
            onDelete = if (place.id == 0L) null else ({ onDeletePlace(place); editingPlace = null }),
            onDismiss = { editingPlace = null },
        )
    }
}

/** Accent swatch circle; renders Mono as a split charcoal/off-white circle so it stays legible in dark and light modes. */
@Composable
private fun AccentSwatchDot(accent: AppAccent, selected: Boolean) {
    val ringColor = MaterialTheme.colorScheme.onSurface
    val subtleRing = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .size(34.dp)
            .then(
                if (selected) Modifier.border(2.dp, ringColor, CircleShape)
                else if (accent == AppAccent.MONO) Modifier.border(1.dp, subtleRing, CircleShape)
                else Modifier,
            )
            .padding(if (selected) 3.dp else 0.dp)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (accent == AppAccent.MONO) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0xFF1C1C1E))
                val rightHalf = Path().apply {
                    moveTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(rightHalf, color = Color(0xFFEAEAEF))
            }
            if (selected) {
                Box(
                    Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1C1C1E)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = "Mono selected",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        } else {
            Box(
                Modifier.fillMaxSize().background(accent.swatchColor()),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = "${accent.label} selected",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String? = null,
    badge: Pair<String, Boolean>? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(bottom = 6.dp)) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    badge?.let { (label, active) ->
                        Surface(
                            shape = CircleShape,
                            color = if (active) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagEditDialog(
    tag: Tag,
    existingTags: List<Tag>,
    onSave: (String, Int) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(tag.name) }
    var color by remember { mutableStateOf(tag.color) }
    var confirmDelete by remember { mutableStateOf(false) }
    val trimmed = name.trim()
    val duplicate = trimmed.isNotEmpty() && existingTags.any { it.id != tag.id && it.name.equals(trimmed, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (tag.id == 0L) "New tag" else "Edit tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    isError = duplicate,
                    supportingText = if (duplicate) ({ Text("Tag already exists") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TagPalette.forEachIndexed { idx, c ->
                        val argb = c.toArgb()
                        val isSelected = argb == color
                        val colorLabel = TagColorNames.getOrElse(idx) { "Color ${idx + 1}" }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable(role = Role.RadioButton) { color = argb }
                                .semantics {
                                    contentDescription = colorLabel
                                    this.selected = isSelected
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = c,
                                border = if (isSelected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                                modifier = Modifier.size(34.dp),
                            ) {
                                if (isSelected) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF141416),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (confirmDelete) {
                    Text(
                        "Delete \"${tag.name}\"? It will be removed from all logs.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            if (confirmDelete) {
                TextButton(onClick = { onDelete?.invoke() }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            } else {
                TextButton(enabled = trimmed.isNotEmpty() && !duplicate, onClick = { onSave(trimmed, color) }) { Text("Save") }
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null && !confirmDelete) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = { if (confirmDelete) confirmDelete = false else onDismiss() }) { Text("Cancel") }
            }
        },
    )
}

/**
 * Full-width Material 3 Expressive bottom sheet for creating & editing geofence Places.
 * Preserves user-edited arrival/departure titles, uses high-contrast selected radius chips,
 * and requires confirmation before deleting a saved place.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PlaceEditSheet(
    place: SavedPlace,
    tags: List<Tag>,
    onCurrentLocation: suspend () -> Pair<Double, Double>?,
    onSave: (SavedPlace) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(place.name) }
    var enterTitle by remember { mutableStateOf(place.enterTitle) }
    var exitTitle by remember { mutableStateOf(place.exitTitle.orEmpty()) }
    var selectedTagId by remember { mutableStateOf(place.tagId) }
    var enterCustomized by remember { mutableStateOf(place.id != 0L) }
    var exitCustomized by remember { mutableStateOf(place.id != 0L) }
    var latText by remember { mutableStateOf(if (place.id == 0L && place.latitude == 0.0) "" else String.format(Locale.US, "%.5f", place.latitude)) }
    var lngText by remember { mutableStateOf(if (place.id == 0L && place.longitude == 0.0) "" else String.format(Locale.US, "%.5f", place.longitude)) }
    var radius by remember { mutableStateOf(place.radiusMeters) }
    var locStatus by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val lat = latText.toDoubleOrNull()
    val lng = lngText.toDoubleOrNull()
    val valid = name.isNotBlank() && enterTitle.isNotBlank() && lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("place_edit_sheet"),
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
                    if (place.id == 0L) "New place" else "Edit place",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
            }

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (place.id == 0L && it.isNotBlank()) {
                            val clean = it.trim().lowercase()
                            if (!enterCustomized) enterTitle = "Reached $clean"
                            if (!exitCustomized) exitTitle = "Left $clean"
                        }
                    },
                    label = { Text("Place name") },
                    placeholder = { Text("e.g. Home, Office, Gym") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = enterTitle,
                    onValueChange = {
                        enterTitle = it
                        enterCustomized = true
                    },
                    label = { Text("On arrival (Moment title)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = exitTitle,
                    onValueChange = {
                        exitTitle = it
                        exitCustomized = true
                    },
                    label = { Text("On departure (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        textStyle = MonoTimeStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        textStyle = MonoTimeStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            locStatus = "Fetching high-accuracy GPS…"
                            val coords = onCurrentLocation()
                            if (coords != null) {
                                latText = String.format(Locale.US, "%.5f", coords.first)
                                lngText = String.format(Locale.US, "%.5f", coords.second)
                                locStatus = "Location filled"
                            } else {
                                locStatus = "Grant GPS permission or enter coordinates"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.MyLocation, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use current location")
                }
                locStatus?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Radius", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(50f, 100f, 150f, 300f, 500f).forEach { r ->
                            PillToggleChip(
                                label = "${r.toInt()}m",
                                selected = radius == r,
                                onClick = { radius = r },
                            )
                        }
                    }
                }

                if (tags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Auto-tag (optional)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(tags, key = { it.id }) { tag ->
                                TagChip(
                                    tag = tag,
                                    selected = selectedTagId == tag.id,
                                    onClick = { selectedTagId = if (selectedTagId == tag.id) null else tag.id },
                                )
                            }
                        }
                    }
                }

                if (!valid && locStatus == null) {
                    Text(
                        "Enter a place name and tap \"Use current location\" (or enter coordinates) to save.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (confirmDelete) {
                    Text(
                        "Remove \"${place.name}\"? Arrival and departure reminders for this place will stop.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onDelete != null) {
                    if (confirmDelete) {
                        TextButton(onClick = onDelete) {
                            Text("Confirm delete", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Outlined.Delete, "Delete place", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { if (confirmDelete) confirmDelete = false else onDismiss() }) {
                    Text("Cancel")
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    enabled = valid && !confirmDelete,
                    onClick = {
                        onSave(
                            place.copy(
                                name = name.trim(),
                                enterTitle = enterTitle.trim(),
                                exitTitle = exitTitle.trim().ifEmpty { null },
                                latitude = lat!!,
                                longitude = lng!!,
                                radiusMeters = radius,
                                tagId = selectedTagId,
                            ),
                        )
                    },
                ) { Text("Save") }
            }
        }
    }
}

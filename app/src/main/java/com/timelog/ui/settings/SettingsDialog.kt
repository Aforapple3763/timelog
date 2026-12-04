package com.timelog.ui.settings

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timelog.R
import com.timelog.data.AppAccent
import com.timelog.data.AppSettings
import com.timelog.data.ThemeMode
import com.timelog.domain.SavedPlace
import com.timelog.domain.Tag
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.ExpressiveChoiceRow
import com.timelog.ui.theme.MonoTimeStyle
import com.timelog.ui.theme.TagPalette
import com.timelog.ui.theme.swatchColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

private const val PRIVACY_POLICY_URL = "https://aforapple3763.github.io/timelog/privacy.html"

/** Material 3 Expressive ModalBottomSheet for Settings: tags, places, theme, CSV export & privacy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    settings: AppSettings,
    tags: List<Tag>,
    places: List<SavedPlace>,
    logCount: Int,
    hasLocationPermission: Boolean,
    hasBackgroundLocation: Boolean,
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
    var locGranted by remember(hasLocationPermission) { mutableStateOf(hasLocationPermission) }
    var bgGranted by remember(hasBackgroundLocation) { mutableStateOf(hasBackgroundLocation) }
    val uriHandler = LocalUriHandler.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 8.dp),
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
                SettingsCard(title = "Places & Geofences") {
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
                                    Text(place.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            val swatch = accent.swatchColor()
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.RadioButton) { onAccent(accent) }
                                    .padding(vertical = 6.dp)
                                    .testTag("accent_${accent.name.lowercase()}"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .then(
                                            if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            else Modifier,
                                        )
                                        .padding(if (selected) 3.dp else 0.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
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
                    Text(
                        if (logCount == 1) "1 log saved" else "$logCount logs saved",
                        style = MaterialTheme.typography.bodySmall,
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
                        Icon(Icons.Outlined.HelpOutline, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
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
                    "Timelog 1.2.2",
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
        PlaceEditDialog(
            place = place,
            onCurrentLocation = onCurrentLocation,
            onSave = { updated -> onSavePlace(updated); editingPlace = null },
            onDelete = if (place.id == 0L) null else ({ onDeletePlace(place); editingPlace = null }),
            onDismiss = { editingPlace = null },
        )
    }
}

@Composable
private fun SettingsCard(title: String? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(bottom = 6.dp)) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                )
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
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    isError = duplicate,
                    supportingText = if (duplicate) ({ Text("Tag already exists") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TagPalette.forEach { c ->
                        val argb = c.toArgb()
                        Surface(
                            onClick = { color = argb },
                            shape = CircleShape,
                            color = c,
                            border = if (argb == color) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                            modifier = Modifier.size(34.dp),
                        ) {}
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceEditDialog(
    place: SavedPlace,
    onCurrentLocation: suspend () -> Pair<Double, Double>?,
    onSave: (SavedPlace) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(place.name) }
    var enterTitle by remember { mutableStateOf(place.enterTitle) }
    var exitTitle by remember { mutableStateOf(place.exitTitle.orEmpty()) }
    var latText by remember { mutableStateOf(if (place.id == 0L && place.latitude == 0.0) "" else String.format(Locale.US, "%.5f", place.latitude)) }
    var lngText by remember { mutableStateOf(if (place.id == 0L && place.longitude == 0.0) "" else String.format(Locale.US, "%.5f", place.longitude)) }
    var radius by remember { mutableStateOf(place.radiusMeters) }
    var locStatus by remember { mutableStateOf<String?>(null) }

    val lat = latText.toDoubleOrNull()
    val lng = lngText.toDoubleOrNull()
    val valid = name.isNotBlank() && enterTitle.isNotBlank() && lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (place.id == 0L) "New place" else "Edit place") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (place.id == 0L && it.isNotBlank()) {
                            enterTitle = "Reached ${it.trim().lowercase()}"
                            exitTitle = "Left ${it.trim().lowercase()}"
                        }
                    },
                    label = { Text("Place name") },
                    placeholder = { Text("e.g. Home, Office, Gym") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = enterTitle,
                    onValueChange = { enterTitle = it },
                    label = { Text("On arrival (Moment title)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = exitTitle,
                    onValueChange = { exitTitle = it },
                    label = { Text("On departure (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        textStyle = MonoTimeStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        textStyle = MonoTimeStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            locStatus = "Fetching GPS…"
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
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Radius", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(50f, 100f, 150f, 300f, 500f).forEach { r ->
                        FilterChip(selected = radius == r, onClick = { radius = r }, label = { Text("${r.toInt()}m") })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        place.copy(
                            name = name.trim(),
                            enterTitle = enterTitle.trim(),
                            exitTitle = exitTitle.trim().ifEmpty { null },
                            latitude = lat!!,
                            longitude = lng!!,
                            radiusMeters = radius,
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

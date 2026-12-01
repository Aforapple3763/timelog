package com.timelog.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.timelog.data.AppSettings
import com.timelog.data.ThemeMode
import com.timelog.domain.Tag
import com.timelog.ui.components.ColorDot
import com.timelog.ui.components.IdenticonAvatar
import com.timelog.ui.theme.TagPalette
import java.time.LocalDate

/** "Setting includes tags / others": avatar, tags, appearance and export. */
@Composable
fun SettingsDialog(
    settings: AppSettings,
    tags: List<Tag>,
    logCount: Int,
    onRegenerateAvatar: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onUse24h: (Boolean) -> Unit,
    onAddTag: (String, Int) -> Unit,
    onUpdateTag: (Tag) -> Unit,
    onDeleteTag: (Tag) -> Unit,
    onExport: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    // null = closed, Tag(id = 0) = new tag
    var editingTag by remember { mutableStateOf<Tag?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(onExport)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.92f).heightIn(max = 680.dp).testTag("settings_dialog"),
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, "Close") }
                }
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                ) {
                    // Account
                    Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IdenticonAvatar(settings.avatarSeed, size = 64.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Your avatar", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Generated automatically. Your logs stay on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onRegenerateAvatar) { Icon(Icons.Outlined.Refresh, "New avatar") }
                    }

                    SectionDivider("Tags")
                    tags.forEach { tag ->
                        Row(
                            Modifier.fillMaxWidth().clickable { editingTag = tag }.padding(horizontal = 24.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ColorDot(Color(tag.color), size = 14)
                            Spacer(Modifier.width(16.dp))
                            Text(tag.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Icon(Icons.Outlined.Edit, "Edit ${tag.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(onClick = { editingTag = Tag(0, "", TagPalette[tags.size % TagPalette.size].toArgb()) }, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Icon(Icons.Outlined.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add tag")
                    }

                    SectionDivider("Appearance")
                    val modes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                        modes.forEachIndexed { i, (mode, label) ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                            ) { Text(label) }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clickable { onUse24h(!settings.use24h) }.padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("24-hour time", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = settings.use24h, onCheckedChange = onUse24h)
                    }

                    SectionDivider("Data")
                    OutlinedButton(
                        onClick = { exportLauncher.launch("timelog-${LocalDate.now()}.csv") },
                        enabled = logCount > 0,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Outlined.FileDownload, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (logCount == 1) "Export 1 log as CSV" else "Export $logCount logs as CSV")
                    }
                    Text(
                        "TimeLog 1.0.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
            }
        }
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
}

@Composable
private fun SectionDivider(title: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp),
    )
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

package com.timelog.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timelog.domain.Formatters
import com.timelog.domain.LogItem
import com.timelog.ui.components.ColorDot
import kotlinx.coroutines.delay
import java.time.Instant

/** One rounded card in the main list: a Thing (single point) or a Moment (A → B). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogCard(
    item: LogItem,
    use24h: Boolean,
    onClick: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = item.isRunning
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 80.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (running) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 80.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeBadge(item)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TimeLine(item, use24h)
                item.description?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (item.tags.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item.tags.forEach { tag ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorDot(Color(tag.color), size = 8)
                                Spacer(Modifier.width(4.dp))
                                Text(tag.name, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            if (running) {
                Spacer(Modifier.width(8.dp))
                Button(onClick = onStop, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Outlined.Stop, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            }
        }
    }
}

@Composable
private fun TypeBadge(item: LogItem) {
    val (icon, label) = if (item.isMoment) Icons.Outlined.Timelapse to "Moment" else Icons.Outlined.RadioButtonChecked to "Thing"
    Surface(
        shape = CircleShape,
        color = if (item.isMoment) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(44.dp).semantics { contentDescription = label },
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.padding(10.dp),
            tint = if (item.isMoment) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun TimeLine(item: LogItem, use24h: Boolean) {
    val style = MaterialTheme.typography.bodyMedium
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        !item.isMoment -> Text(Formatters.time(item.start, use24h), style = style, color = muted)

        item.end != null -> Text(
            "${Formatters.time(item.start, use24h)} → ${Formatters.timeRelativeTo(item.end, item.start, use24h)}" +
                "  ·  ${Formatters.duration(item.duration(item.end)!!)}",
            style = style,
            color = muted,
        )

        else -> {
            // Running moment: tick every second.
            var now by remember { mutableStateOf(Instant.now()) }
            LaunchedEffect(item.id) {
                while (true) {
                    now = Instant.now()
                    delay(1_000)
                }
            }
            Text(
                "${Formatters.time(item.start, use24h)} → now  ·  ${Formatters.stopwatch(item.duration(now)!!)}",
                style = style,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

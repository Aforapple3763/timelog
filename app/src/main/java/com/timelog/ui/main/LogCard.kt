package com.timelog.ui.main

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timelog.R
import com.timelog.domain.Formatters
import com.timelog.domain.LogItem
import com.timelog.domain.Tag
import com.timelog.ui.components.ColorDot
import com.timelog.ui.theme.MonoTimeStyle
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin

/** Position inside a Material 3 Expressive segmented day group (24dp outer corners, 6dp inner corners). */
fun groupedCardShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(24.dp)
    index == 0 -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == count - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

/** One Material 3 Expressive card in a day's segmented list: Thing (milestone) or Moment (elapsed time). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LogCard(
    item: LogItem,
    use24h: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val running = item.isRunning
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 76.dp),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (running) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 76.dp).padding(horizontal = 16.dp, vertical = 14.dp),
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
                    Spacer(Modifier.height(2.dp))
                    TimeLine(item, use24h)
                    item.description?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (running) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
                if (running) {
                    Spacer(Modifier.width(10.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (item.tags.isNotEmpty()) {
                            TagEndBadge(tags = item.tags, onPrimarySurface = true)
                        }
                        Button(onClick = onStop, contentPadding = PaddingValues(horizontal = 14.dp)) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    }
                } else if (item.tags.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    TagEndBadge(tags = item.tags, onPrimarySurface = false)
                }
            }
            if (running) {
                FlowingWaveBar(
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
    }
}

/** Calm, unbroken continuous sine wave for active running Sessions (replaces choppy segmented indeterminate wave). */
@Composable
private fun FlowingWaveBar(
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "session_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wave_phase",
    )
    Canvas(modifier = modifier.height(10.dp)) {
        val w = size.width
        val midY = size.height / 2f
        val strokePx = 2.6.dp.toPx()
        val ampPx = 2.6.dp.toPx()
        val wavelengthPx = 28.dp.toPx()
        val taperPx = 14.dp.toPx()

        drawLine(
            color = trackColor,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
        )

        val path = Path()
        val step = 3f
        var x = 0f
        var first = true
        while (x <= w) {
            val env = minOf(x / taperPx, (w - x) / taperPx).coerceIn(0f, 1f)
            val angle = (x / wavelengthPx) * (2.0 * PI).toFloat() - phase
            val y = midY + sin(angle) * ampPx * env
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += step
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Compact right-aligned tag pill keeping the main event title and timestamp uncluttered. */
@Composable
private fun TagEndBadge(tags: List<Tag>, onPrimarySurface: Boolean) {
    val first = tags.first()
    val extra = tags.size - 1
    Surface(
        shape = CircleShape,
        color = if (onPrimarySurface) MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.widthIn(max = 104.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ColorDot(Color(first.color), size = 7)
            Text(
                text = first.name,
                style = MaterialTheme.typography.labelSmall,
                color = if (onPrimarySurface) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (extra > 0) {
                Text(
                    text = "+$extra",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Distinct Material 3 Expressive MaterialShapes container + bespoke SVG icon per log type. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypeBadge(item: LogItem) {
    val isMoment = item.isMoment
    val badgeShape = if (isMoment) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Clover4Leaf.toShape()
    val resId = if (isMoment) R.drawable.ic_moment_span else R.drawable.ic_thing_point
    val label = if (isMoment) "Session" else "Moment"
    Surface(
        shape = badgeShape,
        color = if (isMoment) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.size(46.dp).semantics { contentDescription = label },
    ) {
        Icon(
            painterResource(resId),
            contentDescription = null,
            modifier = Modifier.padding(11.dp),
            tint = if (isMoment) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun TimeLine(item: LogItem, use24h: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        !item.isMoment -> Text(Formatters.time(item.start, use24h), style = MonoTimeStyle, color = muted)

        item.end != null -> Text(
            "${Formatters.time(item.start, use24h)} → ${Formatters.timeRelativeTo(item.end, item.start, use24h)}" +
                " · ${Formatters.duration(item.duration(item.end)!!)}",
            style = MonoTimeStyle,
            color = muted,
        )

        else -> {
            var now by remember { mutableStateOf(Instant.now()) }
            LaunchedEffect(item.id) {
                while (true) {
                    now = Instant.now()
                    delay(1_000)
                }
            }
            val zone = ZoneId.systemDefault()
            val startDate = item.start.atZone(zone).toLocalDate()
            val today = now.atZone(zone).toLocalDate()
            val startPrefix = if (startDate == today) {
                Formatters.time(item.start, use24h, zone)
            } else {
                "${Formatters.dayLabel(startDate, today)} ${Formatters.time(item.start, use24h, zone)}"
            }
            Text(
                "$startPrefix → now · ${Formatters.stopwatch(item.duration(now)!!)}",
                style = MonoTimeStyle.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

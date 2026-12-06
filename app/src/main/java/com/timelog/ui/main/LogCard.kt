package com.timelog.ui.main

import android.provider.Settings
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** Tile position inside a Material 3 Expressive segmented group (24dp outer corners, 6dp inner corners). */
enum class CardTilePosition { SINGLE, TOP, MIDDLE, BOTTOM }

private val SingleCardShape = RoundedCornerShape(24.dp)
private val TopCardShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
private val MiddleCardShape = RoundedCornerShape(6.dp)
private val BottomCardShape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)

fun cardTilePosition(index: Int, count: Int): CardTilePosition = when {
    count <= 1 -> CardTilePosition.SINGLE
    index == 0 -> CardTilePosition.TOP
    index == count - 1 -> CardTilePosition.BOTTOM
    else -> CardTilePosition.MIDDLE
}

fun CardTilePosition.toCardShape(): Shape = when (this) {
    CardTilePosition.SINGLE -> SingleCardShape
    CardTilePosition.TOP -> TopCardShape
    CardTilePosition.MIDDLE -> MiddleCardShape
    CardTilePosition.BOTTOM -> BottomCardShape
}

/** Position inside a Material 3 Expressive segmented day group (24dp outer corners, 6dp inner corners). */
fun groupedCardShape(index: Int, count: Int): Shape = cardTilePosition(index, count).toCardShape()

/** One Material 3 Expressive card in a day's segmented list: Moment (milestone) or Session (elapsed time). */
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
                    Button(onClick = onStop, contentPadding = PaddingValues(horizontal = 14.dp)) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop")
                    }
                } else if (item.tags.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    TagEndBadge(tags = item.tags)
                }
            }
            if (running) {
                FlowingWaveBar(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
    }
}

/** Returns false when Android's reduced-motion animator scale is set to 0. */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }
}

/** Smooth, lively continuous flowing wave for active running Sessions; zero per-frame Path allocations. */
@Composable
private fun FlowingWaveBar(
    color: Color,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val path = remember { Path() }

    val phase: Float
    val shimmer: Float
    if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "session_wave")
        phase = transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_phase",
        ).value
        shimmer = transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_shimmer",
        ).value
    } else {
        phase = 0f
        shimmer = 0.5f
    }

    Canvas(modifier = modifier.height(12.dp)) {
        val w = size.width
        if (w <= 0f) return@Canvas
        val midY = size.height / 2f
        val strokePx = 2.8.dp.toPx()
        val ampPx = 3.4.dp.toPx()
        val wavelengthPx = 36.dp.toPx()
        val taperPx = 14.dp.toPx()

        path.rewind()
        val step = 2f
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

        if (animationsEnabled) {
            val cx = w * shimmer
            val band = w * 0.28f
            val waveBrush = Brush.linearGradient(
                colors = listOf(
                    color.copy(alpha = 0.52f),
                    color,
                    color.copy(alpha = 0.52f),
                ),
                start = Offset(cx - band, 0f),
                end = Offset(cx + band, 0f),
            )
            drawPath(
                path = path,
                brush = waveBrush,
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        } else {
            drawPath(
                path = path,
                color = color.copy(alpha = 0.85f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** Compact right-aligned tag pill keeping the main event title and timestamp uncluttered. */
@Composable
private fun TagEndBadge(tags: List<Tag>) {
    val first = tags.first()
    val extra = tags.size - 1
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    // Running cards harmonize badge surface directly with the card so no accent clashes across themes.
    val bgColor = when {
        item.isRunning -> MaterialTheme.colorScheme.surface.copy(alpha = 0.48f)
        isMoment -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val fgColor = when {
        item.isRunning -> MaterialTheme.colorScheme.onPrimaryContainer
        isMoment -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
    Surface(
        shape = badgeShape,
        color = bgColor,
        modifier = Modifier.size(46.dp).semantics { contentDescription = label },
    ) {
        Icon(
            painterResource(resId),
            contentDescription = null,
            modifier = Modifier.padding(11.dp),
            tint = fgColor,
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
            val shortDateFmt = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }
            val startPrefix = when (startDate) {
                today -> Formatters.time(item.start, use24h, zone)
                today.minusDays(1) -> "Yest ${Formatters.time(item.start, use24h, zone)}"
                else -> "${startDate.format(shortDateFmt)} ${Formatters.time(item.start, use24h, zone)}"
            }
            val elapsed = Formatters.stopwatch(item.duration(now)!!)
            Text(
                text = "$startPrefix · $elapsed",
                style = MonoTimeStyle,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

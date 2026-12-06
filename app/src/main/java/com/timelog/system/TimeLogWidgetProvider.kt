package com.timelog.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.timelog.MainActivity
import com.timelog.R
import com.timelog.data.AppAccent
import com.timelog.data.db.LogEntity
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Minimal, accent-aware resizable home-screen widget supporting three responsive sizes:
 * - Small (2x1 / 2x2 / 4x1): compact active timer + Stop, or 1-tap + Session / + Moment pills
 * - Medium (4x2): live Session timer (or latest log) card + full-width + Session / + Moment pills
 * - Large (4x3 / 4x4): live Session banner (when active) + recent logs list + + Session / + Moment pills
 */
class TimeLogWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, intArrayOf(appWidgetId))
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
        val dao = ep.logDao()
        val settings = ep.settingsRepository().settings.first()
        val now = ep.clock().instant()
        val zone = ZoneId.systemDefault()

        val running = dao.getLatestRunningMoment()
        val recent = dao.getRecentLogs(limit = 6)
        val latest = recent.firstOrNull()
        val recentNonRunning = recent.filter { it.id != running?.id }

        val style = widgetAccentStyle(context, settings.accent)
        val openAppPi = openAppIntent(context)
        val addSessionPi = openNewLogIntent(context, LogType.MOMENT, 102)
        val addMomentPi = openNewLogIntent(context, LogType.THING, 103)
        val stopPi = running?.let { stopRunningIntent(context, it.id) }
        val chronoBase = running?.let {
            val elapsedMs = (now.toEpochMilli() - it.startTime).coerceAtLeast(0L)
            SystemClock.elapsedRealtime() - elapsedMs
        }

        val smallViews = buildSmallViews(
            context = context,
            style = style,
            running = running,
            chronoBase = chronoBase,
            openAppPi = openAppPi,
            addSessionPi = addSessionPi,
            addMomentPi = addMomentPi,
            stopPi = stopPi,
        )
        val mediumViews = buildMediumViews(
            context = context,
            style = style,
            running = running,
            latest = latest,
            chronoBase = chronoBase,
            use24h = settings.use24h,
            zone = zone,
            openAppPi = openAppPi,
            addSessionPi = addSessionPi,
            addMomentPi = addMomentPi,
            stopPi = stopPi,
        )
        val largeViews = buildLargeViews(
            context = context,
            style = style,
            running = running,
            recent = recentNonRunning,
            chronoBase = chronoBase,
            use24h = settings.use24h,
            zone = zone,
            openAppPi = openAppPi,
            addSessionPi = addSessionPi,
            addMomentPi = addMomentPi,
            stopPi = stopPi,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val responsive = RemoteViews(
                mapOf(
                    SizeF(110f, 56f) to smallViews,
                    SizeF(220f, 56f) to smallViews,
                    SizeF(220f, 100f) to mediumViews,
                    SizeF(220f, 186f) to largeViews,
                ),
            )
            ids.forEach { manager.updateAppWidget(it, responsive) }
        } else {
            ids.forEach { id ->
                val opts = manager.getAppWidgetOptions(id)
                val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
                val chosen = when {
                    w < 220 || h < 100 -> smallViews
                    h >= 186 -> largeViews
                    else -> mediumViews
                }
                manager.updateAppWidget(id, chosen)
            }
        }
    }

    private fun buildSmallViews(
        context: Context,
        style: WidgetAccentStyle,
        running: LogEntity?,
        chronoBase: Long?,
        openAppPi: PendingIntent,
        addSessionPi: PendingIntent,
        addMomentPi: PendingIntent,
        stopPi: PendingIntent?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_timelog_small)
        styleActionButtons(views, style)
        views.setOnClickPendingIntent(R.id.widget_btn_moment, addSessionPi)
        views.setOnClickPendingIntent(R.id.widget_btn_thing, addMomentPi)

        if (running != null && chronoBase != null && stopPi != null) {
            views.setViewVisibility(R.id.widget_small_running, View.VISIBLE)
            views.setViewVisibility(R.id.widget_small_idle, View.GONE)
            views.setTextViewText(R.id.widget_status_title, running.title)
            views.setTextColor(R.id.widget_chronometer, style.primaryColor)
            views.setChronometer(R.id.widget_chronometer, chronoBase, null, true)
            stylePrimaryPill(views, R.id.widget_btn_stop, style)
            views.setOnClickPendingIntent(R.id.widget_status_box, openAppPi)
            views.setOnClickPendingIntent(R.id.widget_btn_stop, stopPi)
        } else {
            views.setViewVisibility(R.id.widget_small_running, View.GONE)
            views.setViewVisibility(R.id.widget_small_idle, View.VISIBLE)
        }
        return views
    }

    private fun buildMediumViews(
        context: Context,
        style: WidgetAccentStyle,
        running: LogEntity?,
        latest: LogEntity?,
        chronoBase: Long?,
        use24h: Boolean,
        zone: ZoneId,
        openAppPi: PendingIntent,
        addSessionPi: PendingIntent,
        addMomentPi: PendingIntent,
        stopPi: PendingIntent?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_timelog_medium)
        styleActionButtons(views, style)
        views.setOnClickPendingIntent(R.id.widget_status_box, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_btn_moment, addSessionPi)
        views.setOnClickPendingIntent(R.id.widget_btn_thing, addMomentPi)

        if (running != null && chronoBase != null && stopPi != null) {
            views.setTextViewText(R.id.widget_status_title, running.title)
            views.setViewVisibility(R.id.widget_chronometer, View.VISIBLE)
            views.setViewVisibility(R.id.widget_status_sub, View.GONE)
            views.setTextColor(R.id.widget_chronometer, style.primaryColor)
            views.setChronometer(R.id.widget_chronometer, chronoBase, null, true)
            views.setViewVisibility(R.id.widget_btn_stop, View.VISIBLE)
            stylePrimaryPill(views, R.id.widget_btn_stop, style)
            views.setOnClickPendingIntent(R.id.widget_btn_stop, stopPi)
        } else {
            views.setViewVisibility(R.id.widget_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_status_sub, View.VISIBLE)
            views.setViewVisibility(R.id.widget_btn_stop, View.GONE)
            if (latest != null) {
                views.setTextViewText(R.id.widget_status_title, latest.title)
                views.setTextViewText(R.id.widget_status_sub, formatRowMeta(latest, use24h, zone))
            } else {
                views.setTextViewText(R.id.widget_status_title, "Ready to log")
                views.setTextViewText(R.id.widget_status_sub, "Start a Session or log a Moment")
            }
        }
        return views
    }

    private fun buildLargeViews(
        context: Context,
        style: WidgetAccentStyle,
        running: LogEntity?,
        recent: List<LogEntity>,
        chronoBase: Long?,
        use24h: Boolean,
        zone: ZoneId,
        openAppPi: PendingIntent,
        addSessionPi: PendingIntent,
        addMomentPi: PendingIntent,
        stopPi: PendingIntent?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_timelog_large)
        styleActionButtons(views, style)
        views.setTextColor(R.id.widget_recent_label, style.primaryColor)
        views.setOnClickPendingIntent(R.id.widget_recent_box, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_btn_moment, addSessionPi)
        views.setOnClickPendingIntent(R.id.widget_btn_thing, addMomentPi)

        if (running != null && chronoBase != null && stopPi != null) {
            views.setViewVisibility(R.id.widget_status_box, View.VISIBLE)
            views.setTextViewText(R.id.widget_status_title, running.title)
            views.setTextColor(R.id.widget_chronometer, style.primaryColor)
            views.setChronometer(R.id.widget_chronometer, chronoBase, null, true)
            stylePrimaryPill(views, R.id.widget_btn_stop, style)
            views.setOnClickPendingIntent(R.id.widget_status_box, openAppPi)
            views.setOnClickPendingIntent(R.id.widget_btn_stop, stopPi)
        } else {
            views.setViewVisibility(R.id.widget_status_box, View.GONE)
        }

        val maxRows = if (running != null) 3 else 4
        val shown = recent.take(maxRows)
        val slots = listOf(
            Triple(R.id.widget_recent_row_1, R.id.widget_recent_title_1, R.id.widget_recent_meta_1),
            Triple(R.id.widget_recent_row_2, R.id.widget_recent_title_2, R.id.widget_recent_meta_2),
            Triple(R.id.widget_recent_row_3, R.id.widget_recent_title_3, R.id.widget_recent_meta_3),
            Triple(R.id.widget_recent_row_4, R.id.widget_recent_title_4, R.id.widget_recent_meta_4),
        )
        if (shown.isEmpty()) {
            views.setViewVisibility(R.id.widget_recent_empty, View.VISIBLE)
            slots.forEach { (rowId, _, _) -> views.setViewVisibility(rowId, View.GONE) }
        } else {
            views.setViewVisibility(R.id.widget_recent_empty, View.GONE)
            slots.forEachIndexed { idx, (rowId, titleId, metaId) ->
                val item = shown.getOrNull(idx)
                if (item != null) {
                    views.setViewVisibility(rowId, View.VISIBLE)
                    views.setTextViewText(titleId, item.title)
                    views.setTextViewText(metaId, formatRowMeta(item, use24h, zone))
                } else {
                    views.setViewVisibility(rowId, View.GONE)
                }
            }
        }
        return views
    }

    private fun formatRowMeta(item: LogEntity, use24h: Boolean, zone: ZoneId): String {
        val start = Instant.ofEpochMilli(item.startTime)
        val time = Formatters.time(start, use24h, zone)
        return if (item.type == LogType.MOMENT && item.endTime != null) {
            val dur = Duration.between(start, Instant.ofEpochMilli(item.endTime)).coerceAtLeast(Duration.ZERO)
            "$time · ${Formatters.duration(dur)}"
        } else {
            time
        }
    }

    private fun Duration.coerceAtLeast(min: Duration): Duration = if (this < min) min else this

    private fun styleActionButtons(views: RemoteViews, style: WidgetAccentStyle) {
        stylePrimaryPill(views, R.id.widget_btn_moment, style)
        views.setInt(R.id.widget_btn_thing, "setBackgroundResource", style.tonalBgRes)
        views.setTextColor(R.id.widget_btn_thing, style.onTonalColor)
    }

    private fun stylePrimaryPill(views: RemoteViews, viewId: Int, style: WidgetAccentStyle) {
        views.setInt(viewId, "setBackgroundResource", style.primaryBgRes)
        views.setTextColor(viewId, style.onPrimaryColor)
    }

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        100,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openNewLogIntent(context: Context, type: LogType, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(DeepLinkExtras.OPEN_LOG_TYPE, type.name)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun stopRunningIntent(context: Context, logId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        101,
        Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_STOP_RUNNING
            putExtra(WidgetActionReceiver.EXTRA_LOG_ID, logId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private data class WidgetAccentStyle(
        val primaryBgRes: Int,
        val tonalBgRes: Int,
        val primaryColor: Int,
        val onPrimaryColor: Int,
        val onTonalColor: Int,
    )

    private fun widgetAccentStyle(context: Context, accent: AppAccent): WidgetAccentStyle = when (accent) {
        AppAccent.PURPLE -> WidgetAccentStyle(
            R.drawable.widget_btn_primary_purple,
            R.drawable.widget_btn_tonal_purple,
            ContextCompat.getColor(context, R.color.widget_primary_purple),
            ContextCompat.getColor(context, R.color.widget_on_primary_purple),
            ContextCompat.getColor(context, R.color.widget_on_tonal_purple),
        )
        AppAccent.BLUE -> WidgetAccentStyle(
            R.drawable.widget_btn_primary_blue,
            R.drawable.widget_btn_tonal_blue,
            ContextCompat.getColor(context, R.color.widget_primary_blue),
            ContextCompat.getColor(context, R.color.widget_on_primary_blue),
            ContextCompat.getColor(context, R.color.widget_on_tonal_blue),
        )
        AppAccent.GREEN -> WidgetAccentStyle(
            R.drawable.widget_btn_primary_green,
            R.drawable.widget_btn_tonal_green,
            ContextCompat.getColor(context, R.color.widget_primary_green),
            ContextCompat.getColor(context, R.color.widget_on_primary_green),
            ContextCompat.getColor(context, R.color.widget_on_tonal_green),
        )
        AppAccent.RED -> WidgetAccentStyle(
            R.drawable.widget_btn_primary_red,
            R.drawable.widget_btn_tonal_red,
            ContextCompat.getColor(context, R.color.widget_primary_red),
            ContextCompat.getColor(context, R.color.widget_on_primary_red),
            ContextCompat.getColor(context, R.color.widget_on_tonal_red),
        )
        AppAccent.AMBER -> WidgetAccentStyle(
            R.drawable.widget_btn_primary_amber,
            R.drawable.widget_btn_tonal_amber,
            ContextCompat.getColor(context, R.color.widget_primary_amber),
            ContextCompat.getColor(context, R.color.widget_on_primary_amber),
            ContextCompat.getColor(context, R.color.widget_on_tonal_amber),
        )
        AppAccent.MONO -> WidgetAccentStyle(
            R.drawable.widget_btn_primary_mono,
            R.drawable.widget_btn_tonal_mono,
            ContextCompat.getColor(context, R.color.widget_primary_mono),
            ContextCompat.getColor(context, R.color.widget_on_primary_mono),
            ContextCompat.getColor(context, R.color.widget_on_tonal_mono),
        )
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refreshAll(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, TimeLogWidgetProvider::class.java))
            if (ids.isEmpty()) return
            appCtx.sendBroadcast(
                Intent(appCtx, TimeLogWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                },
            )
        }
    }
}

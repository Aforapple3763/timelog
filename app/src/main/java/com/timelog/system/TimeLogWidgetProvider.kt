package com.timelog.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.timelog.MainActivity
import com.timelog.R
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Resizable home-screen widget showing today's summary, active Session (with 1-tap Stop),
 * and quick-log buttons (+ Session, + Moment, and 1-tap repeat Moment).
 * Interactive broadcast actions are routed to the non-exported [WidgetActionReceiver].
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

    private suspend fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
        val dao = ep.logDao()
        val now = ep.clock().instant()
        val zone = ZoneId.systemDefault()
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()

        val todayLogs = dao.getSince(startOfDay)
        val running = dao.getLatestRunningMoment()
        val latest = dao.getLatestLog()
        val quickTitle = dao.getMostRecentThingTitle()?.takeIf { it.isNotBlank() } ?: "Quick check-in"

        val todayMinutes = todayLogs.filter { it.type == LogType.MOMENT }.sumOf { row ->
            val end = row.endTime?.let(Instant::ofEpochMilli) ?: now
            Duration.between(Instant.ofEpochMilli(row.startTime), end).toMinutes().coerceAtLeast(0L)
        }
        val summary = buildString {
            if (todayMinutes > 0) append(Formatters.duration(Duration.ofMinutes(todayMinutes))).append(" · ")
            append(if (todayLogs.size == 1) "1 log today" else "${todayLogs.size} logs today")
        }

        val views = RemoteViews(context.packageName, R.layout.widget_timelog)
        views.setTextViewText(R.id.widget_summary, summary)
        views.setTextViewText(R.id.widget_btn_quick, "⚡ $quickTitle")

        if (running != null) {
            val startStr = Formatters.time(Instant.ofEpochMilli(running.startTime), true, zone)
            views.setTextViewText(R.id.widget_status_title, "● ${running.title}")
            views.setTextViewText(R.id.widget_status_sub, "Running since $startStr")
            views.setViewVisibility(R.id.widget_btn_stop, View.VISIBLE)
            val stopIntent = Intent(context, WidgetActionReceiver::class.java).apply {
                action = WidgetActionReceiver.ACTION_STOP_RUNNING
                putExtra(WidgetActionReceiver.EXTRA_LOG_ID, running.id)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_stop,
                PendingIntent.getBroadcast(context, 101, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
        } else {
            views.setViewVisibility(R.id.widget_btn_stop, View.GONE)
            if (latest != null) {
                val t = Formatters.time(Instant.ofEpochMilli(latest.startTime), true, zone)
                val kind = if (latest.type == LogType.MOMENT) "Session" else "Moment"
                views.setTextViewText(R.id.widget_status_title, latest.title)
                views.setTextViewText(R.id.widget_status_sub, "$kind · $t")
            } else {
                views.setTextViewText(R.id.widget_status_title, "Ready to log")
                views.setTextViewText(R.id.widget_status_sub, "Start a Session or tap a Moment")
            }
        }

        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_header, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_status_box, openAppPi)

        views.setOnClickPendingIntent(
            R.id.widget_btn_moment,
            PendingIntent.getActivity(
                context,
                102,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(DeepLinkExtras.OPEN_LOG_TYPE, LogType.MOMENT.name)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        views.setOnClickPendingIntent(
            R.id.widget_btn_thing,
            PendingIntent.getActivity(
                context,
                103,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(DeepLinkExtras.OPEN_LOG_TYPE, LogType.THING.name)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        views.setOnClickPendingIntent(
            R.id.widget_btn_quick,
            PendingIntent.getBroadcast(
                context,
                104,
                Intent(context, WidgetActionReceiver::class.java).apply { action = WidgetActionReceiver.ACTION_QUICK_MOMENT },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        ids.forEach { manager.updateAppWidget(it, views) }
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

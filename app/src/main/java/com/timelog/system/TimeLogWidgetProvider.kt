package com.timelog.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.timelog.MainActivity
import com.timelog.R
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import com.timelog.domain.LogDraft
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Resizable home-screen widget showing today's summary, live running Moment (with 1-tap Stop),
 * and quick-log buttons (+ Moment, + Thing, and 1-tap repeat Thing).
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

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_STOP_RUNNING -> {
                val id = intent.getLongExtra(EXTRA_LOG_ID, 0L)
                if (id == 0L) return
                val pending = goAsync()
                scope.launch {
                    try {
                        val ep = entryPoint(context)
                        val running = ep.logDao().getById(id)
                        if (running != null && running.log.endTime == null) {
                            val end = maxOf(ep.clock().instant(), Instant.ofEpochMilli(running.log.startTime))
                            ep.logRepository().stopMoment(id, end)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Stopped \"${running.log.title}\"", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_QUICK_THING -> {
                val pending = goAsync()
                scope.launch {
                    try {
                        val ep = entryPoint(context)
                        val title = ep.logDao().getMostRecentThingTitle()?.takeIf { it.isNotBlank() } ?: "Quick check-in"
                        ep.logRepository().save(
                            LogDraft(
                                type = LogType.THING,
                                title = title,
                                description = null,
                                start = ep.clock().instant(),
                                end = null,
                                tagIds = emptySet(),
                            ),
                        )
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, "Logged \"$title\"", Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    private suspend fun updateWidgets(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val ep = entryPoint(context)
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
            val stopIntent = Intent(context, TimeLogWidgetProvider::class.java).apply {
                action = ACTION_STOP_RUNNING
                putExtra(EXTRA_LOG_ID, running.id)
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

        // Open app on header/status tap
        val openAppPi = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_header, openAppPi)
        views.setOnClickPendingIntent(R.id.widget_status_box, openAppPi)

        // + Moment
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

        // + Thing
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

        // 1-tap quick Thing log
        views.setOnClickPendingIntent(
            R.id.widget_btn_quick,
            PendingIntent.getBroadcast(
                context,
                104,
                Intent(context, TimeLogWidgetProvider::class.java).apply { action = ACTION_QUICK_THING },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

        ids.forEach { manager.updateAppWidget(it, views) }
    }

    companion object {
        private const val ACTION_STOP_RUNNING = "com.timelog.widget.STOP_RUNNING"
        private const val ACTION_QUICK_THING = "com.timelog.widget.QUICK_THING"
        private const val EXTRA_LOG_ID = "log_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun entryPoint(context: Context): SystemEntryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)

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

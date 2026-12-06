package com.timelog.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.timelog.MainActivity
import com.timelog.R
import com.timelog.data.AppAccent
import com.timelog.data.db.LogType
import com.timelog.domain.Formatters
import com.timelog.domain.LogItem
import com.timelog.domain.SavedPlace
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object NotificationHelper {
    const val CHANNEL_PLACES = "place_suggestions"
    const val CHANNEL_RUNNING = "active_sessions"
    private const val LEGACY_CHANNEL_RUNNING = "running_sessions"

    private const val GROUP_RUNNING = "com.timelog.RUNNING_SESSIONS"
    private const val RUNNING_SUMMARY_ID = 9000
    private const val RUNNING_ID_BASE = 10_000
    private const val MAX_INDIVIDUAL_RUNNING_NOTIFS = 5
    private const val PREFS_RUNNING_NOTIFS = "running_notif_state"
    private const val KEY_ACTIVE_IDS = "active_ids"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class NotifAccentStyle(
        val primaryBtnBg: Int,
        val primaryColor: Int,
        val onPrimaryColor: Int,
        val tonalBtnBg: Int,
        val onTonalColor: Int,
    )

    private fun styleFor(context: Context, accent: AppAccent): NotifAccentStyle = when (accent) {
        AppAccent.PURPLE -> NotifAccentStyle(
            primaryBtnBg = R.drawable.widget_btn_primary_purple,
            primaryColor = ContextCompat.getColor(context, R.color.widget_primary_purple),
            onPrimaryColor = ContextCompat.getColor(context, R.color.widget_on_primary_purple),
            tonalBtnBg = R.drawable.widget_btn_tonal_purple,
            onTonalColor = ContextCompat.getColor(context, R.color.widget_on_tonal_purple),
        )
        AppAccent.BLUE -> NotifAccentStyle(
            primaryBtnBg = R.drawable.widget_btn_primary_blue,
            primaryColor = ContextCompat.getColor(context, R.color.widget_primary_blue),
            onPrimaryColor = ContextCompat.getColor(context, R.color.widget_on_primary_blue),
            tonalBtnBg = R.drawable.widget_btn_tonal_blue,
            onTonalColor = ContextCompat.getColor(context, R.color.widget_on_tonal_blue),
        )
        AppAccent.GREEN -> NotifAccentStyle(
            primaryBtnBg = R.drawable.widget_btn_primary_green,
            primaryColor = ContextCompat.getColor(context, R.color.widget_primary_green),
            onPrimaryColor = ContextCompat.getColor(context, R.color.widget_on_primary_green),
            tonalBtnBg = R.drawable.widget_btn_tonal_green,
            onTonalColor = ContextCompat.getColor(context, R.color.widget_on_tonal_green),
        )
        AppAccent.RED -> NotifAccentStyle(
            primaryBtnBg = R.drawable.widget_btn_primary_red,
            primaryColor = ContextCompat.getColor(context, R.color.widget_primary_red),
            onPrimaryColor = ContextCompat.getColor(context, R.color.widget_on_primary_red),
            tonalBtnBg = R.drawable.widget_btn_tonal_red,
            onTonalColor = ContextCompat.getColor(context, R.color.widget_on_tonal_red),
        )
        AppAccent.AMBER -> NotifAccentStyle(
            primaryBtnBg = R.drawable.widget_btn_primary_amber,
            primaryColor = ContextCompat.getColor(context, R.color.widget_primary_amber),
            onPrimaryColor = ContextCompat.getColor(context, R.color.widget_on_primary_amber),
            tonalBtnBg = R.drawable.widget_btn_tonal_amber,
            onTonalColor = ContextCompat.getColor(context, R.color.widget_on_tonal_amber),
        )
        AppAccent.MONO -> NotifAccentStyle(
            primaryBtnBg = R.drawable.widget_btn_primary_mono,
            primaryColor = ContextCompat.getColor(context, R.color.widget_primary_mono),
            onPrimaryColor = ContextCompat.getColor(context, R.color.widget_on_primary_mono),
            tonalBtnBg = R.drawable.widget_btn_tonal_mono,
            onTonalColor = ContextCompat.getColor(context, R.color.widget_on_tonal_mono),
        )
    }

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val placesChannel = NotificationChannel(
            CHANNEL_PLACES,
            "Place suggestions",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Quiet prompts to log a Moment when arriving at or leaving a saved place"
        }
        manager.deleteNotificationChannel(LEGACY_CHANNEL_RUNNING)
        val runningChannel = NotificationChannel(
            CHANNEL_RUNNING,
            "Active sessions",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Silent live timer with 1-tap Stop and Edit actions while a Session is running"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        manager.createNotificationChannel(placesChannel)
        manager.createNotificationChannel(runningChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Re-reads current running Sessions & theme accent from Room/DataStore and updates the status bar. */
    fun syncRunningSessionsAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val ep = EntryPointAccessors.fromApplication(appContext, SystemEntryPoint::class.java)
                val running = ep.logRepository().allLogs()
                    .filter { it.isRunning }
                    .sortedByDescending { it.start }
                val settings = ep.settingsRepository().settings.first()
                syncRunningSessions(appContext, running, settings.use24h, settings.accent)
            }
        }
    }

    private fun compactStartLabel(start: Instant, use24h: Boolean, zone: ZoneId): String {
        val startDate = start.atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        val time = Formatters.time(start, use24h, zone)
        return when (startDate) {
            today -> time
            today.minusDays(1) -> "Yest $time"
            else -> "${startDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))} $time"
        }
    }

    /**
     * Publishes themed, universally compatible (`DecoratedCustomViewStyle` + `RemoteViews`) ongoing
     * notifications matching Timelog's card design and active AppAccent:
     *  - Collapsed: `[Title]` / `[Start time · Live Chronometer]` on the left + accent pill `[Stop]` on the right.
     *  - Expanded: adds tag badge (when tagged) + tonal `[Edit]` pill alongside the accent `[Stop]` pill.
     *  - 2+ active: groups each live Session cleanly under a themed summary card with a 1-tap `[Stop all]` pill.
     */
    fun syncRunningSessions(
        context: Context,
        running: List<LogItem>,
        use24h: Boolean,
        accent: AppAccent = AppAccent.PURPLE,
    ) {
        ensureChannels(context)
        val manager = NotificationManagerCompat.from(context)
        val prefs = context.getSharedPreferences(PREFS_RUNNING_NOTIFS, Context.MODE_PRIVATE)
        val previousIds = prefs.getStringSet(KEY_ACTIVE_IDS, emptySet()).orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()

        if (running.isEmpty() || !hasNotificationPermission(context)) {
            previousIds.forEach { runCatching { manager.cancel(it) } }
            runCatching { manager.cancel(RUNNING_SUMMARY_ID) }
            prefs.edit().remove(KEY_ACTIVE_IDS).apply()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val zone = ZoneId.systemDefault()
        val style = styleFor(context, accent)
        val shown = running.take(MAX_INDIVIDUAL_RUNNING_NOTIFS)
        val useGroup = running.size > 1
        val nextIds = HashSet<Int>()
        val nowMillis = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()

        for (session in shown) {
            val notifId = RUNNING_ID_BASE + (session.id % 50_000L).toInt()
            nextIds += notifId

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                notifId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val editIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(DeepLinkExtras.EDIT_LOG_ID, session.id)
            }
            val editPi = PendingIntent.getActivity(
                context,
                notifId + 100_000,
                editIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val stopIntent = Intent(context, RunningSessionActionReceiver::class.java).apply {
                action = RunningSessionActionReceiver.ACTION_STOP_ONE
                putExtra(RunningSessionActionReceiver.EXTRA_LOG_ID, session.id)
            }
            val stopPi = PendingIntent.getBroadcast(
                context,
                notifId + 200_000,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val startStr = compactStartLabel(session.start, use24h, zone)
            val elapsedMillis = (nowMillis - session.start.toEpochMilli()).coerceAtLeast(0L)
            val chronoBase = elapsedNow - elapsedMillis

            // Collapsed custom RemoteViews: Title + "14:04 · 00:42:18" + accent pill [Stop]
            val compactViews = RemoteViews(context.packageName, R.layout.notif_running_session).apply {
                setTextViewText(R.id.notif_title, session.title)
                setTextViewText(R.id.notif_started, "$startStr · ")
                setChronometer(R.id.notif_chronometer, chronoBase, "%s", true)
                setTextColor(R.id.notif_chronometer, style.primaryColor)
                setTextViewText(R.id.notif_stop_btn, "Stop")
                setInt(R.id.notif_stop_btn, "setBackgroundResource", style.primaryBtnBg)
                setTextColor(R.id.notif_stop_btn, style.onPrimaryColor)
                setOnClickPendingIntent(R.id.notif_stop_btn, stopPi)
            }

            // Expanded custom RemoteViews: Title + tag badge + "Started 14:04 · 00:42:18" + [Edit] + [Stop]
            val expandedViews = RemoteViews(context.packageName, R.layout.notif_running_session_expanded).apply {
                setTextViewText(R.id.notif_title, session.title)
                setTextViewText(R.id.notif_started, "Started $startStr · ")
                setChronometer(R.id.notif_chronometer, chronoBase, "%s", true)
                setTextColor(R.id.notif_chronometer, style.primaryColor)
                val firstTag = session.tags.firstOrNull()
                if (firstTag != null) {
                    setViewVisibility(R.id.notif_tag, View.VISIBLE)
                    setTextViewText(R.id.notif_tag, firstTag.name)
                    setInt(R.id.notif_tag, "setBackgroundResource", style.tonalBtnBg)
                    setTextColor(R.id.notif_tag, style.onTonalColor)
                } else {
                    setViewVisibility(R.id.notif_tag, View.GONE)
                }
                setInt(R.id.notif_edit_btn, "setBackgroundResource", style.tonalBtnBg)
                setTextColor(R.id.notif_edit_btn, style.onTonalColor)
                setOnClickPendingIntent(R.id.notif_edit_btn, editPi)

                setTextViewText(R.id.notif_stop_btn, "Stop")
                setInt(R.id.notif_stop_btn, "setBackgroundResource", style.primaryBtnBg)
                setTextColor(R.id.notif_stop_btn, style.onPrimaryColor)
                setOnClickPendingIntent(R.id.notif_stop_btn, stopPi)
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_RUNNING)
                .setSmallIcon(R.drawable.ic_qs_timelog)
                .setColor(style.primaryColor)
                // Standard fallback fields for Wear OS, Android Auto, AOD, and compact OEM lockscreens
                .setContentTitle(session.title)
                .setContentText("Started $startStr")
                .setWhen(session.start.toEpochMilli())
                .setShowWhen(false)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(compactViews)
                .setCustomBigContentView(expandedViews)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openAppPi)

            if (useGroup) {
                builder.setGroup(GROUP_RUNNING)
            }

            runCatching { manager.notify(notifId, builder.build()) }
        }

        if (useGroup) {
            val latest = running.first()
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                RUNNING_SUMMARY_ID,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stopAllIntent = Intent(context, RunningSessionActionReceiver::class.java).apply {
                action = RunningSessionActionReceiver.ACTION_STOP_ALL
            }
            val stopAllPi = PendingIntent.getBroadcast(
                context,
                RUNNING_SUMMARY_ID + 1,
                stopAllIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val elapsedMillis = (nowMillis - latest.start.toEpochMilli()).coerceAtLeast(0L)
            val chronoBase = elapsedNow - elapsedMillis
            val summaryViews = RemoteViews(context.packageName, R.layout.notif_running_session).apply {
                setTextViewText(R.id.notif_title, "${running.size} active sessions")
                setTextViewText(R.id.notif_started, "${latest.title} · ")
                setChronometer(R.id.notif_chronometer, chronoBase, "%s", true)
                setTextColor(R.id.notif_chronometer, style.primaryColor)
                setTextViewText(R.id.notif_stop_btn, "Stop all")
                setInt(R.id.notif_stop_btn, "setBackgroundResource", style.primaryBtnBg)
                setTextColor(R.id.notif_stop_btn, style.onPrimaryColor)
                setOnClickPendingIntent(R.id.notif_stop_btn, stopAllPi)
            }

            val summary = NotificationCompat.Builder(context, CHANNEL_RUNNING)
                .setSmallIcon(R.drawable.ic_qs_timelog)
                .setColor(style.primaryColor)
                .setContentTitle("${running.size} active sessions")
                .setContentText("${latest.title} and ${running.size - 1} more")
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(summaryViews)
                .setCustomBigContentView(summaryViews)
                .setShowWhen(false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setGroup(GROUP_RUNNING)
                .setGroupSummary(true)
                .setContentIntent(openAppPi)
                .build()

            runCatching { manager.notify(RUNNING_SUMMARY_ID, summary) }
        } else {
            runCatching { manager.cancel(RUNNING_SUMMARY_ID) }
        }

        // Cancel any previously active notifications that are no longer running
        (previousIds - nextIds).forEach { staleId ->
            runCatching { manager.cancel(staleId) }
        }
        prefs.edit().putStringSet(KEY_ACTIVE_IDS, nextIds.mapTo(HashSet()) { it.toString() }).apply()
    }

    /** Posts an arrival/departure suggestion notification with 1-tap "Log now" and "Edit" actions. */
    fun showPlaceSuggestion(context: Context, place: SavedPlace, isEnter: Boolean): Boolean {
        val titleToLog = (if (isEnter) place.enterTitle else place.exitTitle)?.takeIf { it.isNotBlank() }
            ?: return false
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return false

        val notifId = (place.id.toInt() * 10) + if (isEnter) 1 else 2

        val logNowIntent = Intent(context, GeofenceActionReceiver::class.java).apply {
            action = GeofenceActionReceiver.ACTION_LOG_THING
            putExtra(GeofenceActionReceiver.EXTRA_TITLE, titleToLog)
            putExtra(GeofenceActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
            place.tagId?.let { putExtra(GeofenceActionReceiver.EXTRA_TAG_ID, it) }
        }
        val logNowPi = PendingIntent.getBroadcast(
            context,
            notifId * 2,
            logNowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openEditIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(DeepLinkExtras.OPEN_LOG_TYPE, LogType.THING.name)
            putExtra(DeepLinkExtras.PREFILL_TITLE, titleToLog)
            place.tagId?.let { putExtra(DeepLinkExtras.PREFILL_TAG_ID, it) }
        }
        val openEditPi = PendingIntent.getActivity(
            context,
            notifId * 2 + 1,
            openEditIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val header = if (isEnter) "Arrived at ${place.name}" else "Left ${place.name}"
        val notification = NotificationCompat.Builder(context, CHANNEL_PLACES)
            .setSmallIcon(R.drawable.ic_qs_timelog)
            .setContentTitle(header)
            .setContentText("Log \"$titleToLog\" as a Moment?")
            .setAutoCancel(true)
            .setContentIntent(openEditPi)
            .addAction(0, "Log now", logNowPi)
            .addAction(0, "Edit", openEditPi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        return try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

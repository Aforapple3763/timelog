package com.timelog.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.timelog.MainActivity
import com.timelog.R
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
import java.time.ZoneId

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

    /** Re-reads current running Sessions from Room and updates/clears the status bar notifications. */
    fun syncRunningSessionsAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val ep = EntryPointAccessors.fromApplication(appContext, SystemEntryPoint::class.java)
                val running = ep.logRepository().allLogs()
                    .filter { it.isRunning }
                    .sortedByDescending { it.start }
                val use24h = ep.settingsRepository().settings.first().use24h
                syncRunningSessions(appContext, running, use24h)
            }
        }
    }

    /**
     * Publishes ongoing, silent Android stopwatch notifications (`setUsesChronometer(true)`) for live Sessions:
     *  - 0 active: cancels all running notifications.
     *  - 1 active: single clean notification with native ticking stopwatch, "Stop", and "Edit" actions.
     *  - 2+ active: Android grouped notifications — each active Session gets its own live chronometer + "Stop"/"Edit",
     *    rolled up into a tidy summary with "Stop all" and an InboxStyle breakdown.
     */
    fun syncRunningSessions(context: Context, running: List<LogItem>, use24h: Boolean) {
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
        val shown = running.take(MAX_INDIVIDUAL_RUNNING_NOTIFS)
        val useGroup = running.size > 1
        val nextIds = HashSet<Int>()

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

            val startedText = "Started ${Formatters.time(session.start, use24h, zone)}"
            val tagSuffix = session.tags.firstOrNull()?.let { " · ${it.name}" }.orEmpty()

            val builder = NotificationCompat.Builder(context, CHANNEL_RUNNING)
                .setSmallIcon(R.drawable.ic_qs_timelog)
                .setContentTitle(session.title)
                .setContentText(startedText + tagSuffix)
                .setWhen(session.start.toEpochMilli())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openAppPi)
                .addAction(0, "Stop", stopPi)
                .addAction(0, "Edit", editPi)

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
            val inbox = NotificationCompat.InboxStyle()
                .setBigContentTitle("${running.size} active sessions")
            running.take(5).forEach { s ->
                inbox.addLine("${s.title} · started ${Formatters.time(s.start, use24h, zone)}")
            }
            if (running.size > 5) {
                inbox.setSummaryText("+${running.size - 5} more")
            }

            val summary = NotificationCompat.Builder(context, CHANNEL_RUNNING)
                .setSmallIcon(R.drawable.ic_qs_timelog)
                .setContentTitle("${running.size} active sessions")
                .setContentText("${latest.title} and ${running.size - 1} more")
                .setStyle(inbox)
                .setWhen(latest.start.toEpochMilli())
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setGroup(GROUP_RUNNING)
                .setGroupSummary(true)
                .setContentIntent(openAppPi)
                .addAction(0, "Stop all", stopAllPi)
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

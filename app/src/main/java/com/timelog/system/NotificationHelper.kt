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
import com.timelog.domain.SavedPlace

object NotificationHelper {
    const val CHANNEL_PLACES = "place_suggestions"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_PLACES,
            "Place suggestions",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Quiet prompts to log a Moment when arriving at or leaving a saved place"
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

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

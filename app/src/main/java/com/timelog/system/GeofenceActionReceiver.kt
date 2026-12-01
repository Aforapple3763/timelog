package com.timelog.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.timelog.data.db.LogType
import com.timelog.domain.LogDraft
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Handles the 1-tap "Log now" action button on place-suggestion notifications. */
class GeofenceActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_LOG_THING) return
        val title = intent.getStringExtra(EXTRA_TITLE)
            ?.replace(Regex("[\\p{Cntrl}]"), "")
            ?.trim()
            ?.take(LogDraft.MAX_TITLE_LENGTH)
            ?.takeIf { it.isNotBlank() } ?: return
        val tagId = intent.getLongExtra(EXTRA_TAG_ID, -1L).takeIf { it > 0L }
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        if (notifId != -1) {
            NotificationManagerCompat.from(context).cancel(notifId)
        }

        val pending = goAsync()
        scope.launch {
            try {
                val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
                ep.logRepository().save(
                    LogDraft(
                        type = LogType.THING,
                        title = title,
                        description = null,
                        start = ep.clock().instant(),
                        end = null,
                        tagIds = tagId?.let(::setOf) ?: emptySet(),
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

    companion object {
        const val ACTION_LOG_THING = "com.timelog.geofence.LOG_THING"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TAG_ID = "tag_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

package com.timelog.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.timelog.data.db.LogType
import com.timelog.domain.LogDraft
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Non-exported BroadcastReceiver for interactive Home Screen Widget actions (Stop / Quick Moment).
 * Keeping these actions off the exported AppWidgetProvider prevents third-party apps from
 * injecting logs or stopping active Sessions via forged broadcasts.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_STOP_RUNNING -> {
                val id = intent.getLongExtra(EXTRA_LOG_ID, 0L)
                if (id <= 0L) return
                val pending = goAsync()
                scope.launch {
                    try {
                        val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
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
            ACTION_QUICK_MOMENT -> {
                val pending = goAsync()
                scope.launch {
                    try {
                        val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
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

    companion object {
        const val ACTION_STOP_RUNNING = "com.timelog.widget.STOP_RUNNING"
        const val ACTION_QUICK_MOMENT = "com.timelog.widget.QUICK_MOMENT"
        const val EXTRA_LOG_ID = "log_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

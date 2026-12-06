package com.timelog.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Non-exported BroadcastReceiver for interactive ongoing-session notification actions
 * ("Stop", "Delete" on an individual running Session, or "Stop all" on the grouped summary).
 */
class RunningSessionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_STOP_ONE && action != ACTION_DELETE_ONE && action != ACTION_STOP_ALL) return
        val pending = goAsync()
        scope.launch {
            try {
                val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
                val now = ep.clock().instant()
                when (action) {
                    ACTION_STOP_ONE -> {
                        val id = intent.getLongExtra(EXTRA_LOG_ID, 0L)
                        if (id <= 0L) return@launch
                        val running = ep.logDao().getById(id)
                        if (running != null && running.log.endTime == null) {
                            val end = maxOf(now, Instant.ofEpochMilli(running.log.startTime))
                            ep.logRepository().stopMoment(id, end)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Stopped \"${running.log.title}\"", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            NotificationHelper.syncRunningSessionsAsync(context)
                        }
                    }

                    ACTION_DELETE_ONE -> {
                        val id = intent.getLongExtra(EXTRA_LOG_ID, 0L)
                        if (id <= 0L) return@launch
                        val deleted = ep.logRepository().delete(id)
                        if (deleted != null) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, "Deleted \"${deleted.title}\"", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            NotificationHelper.syncRunningSessionsAsync(context)
                        }
                    }

                    ACTION_STOP_ALL -> {
                        val active = ep.logRepository().allLogs().filter { it.isRunning }
                        active.forEach { item ->
                            ep.logRepository().stopMoment(item.id, maxOf(now, item.start))
                        }
                        if (active.isNotEmpty()) {
                            val msg = if (active.size == 1) "Stopped \"${active.first().title}\""
                            else "Stopped ${active.size} sessions"
                            withContext(Dispatchers.Main) {
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            NotificationHelper.syncRunningSessionsAsync(context)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_STOP_ONE = "com.timelog.running.STOP_ONE"
        const val ACTION_DELETE_ONE = "com.timelog.running.DELETE_ONE"
        const val ACTION_STOP_ALL = "com.timelog.running.STOP_ALL"
        const val EXTRA_LOG_ID = "log_id"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

package com.timelog.system

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.timelog.R
import com.timelog.data.db.LogType
import com.timelog.domain.LogDraft
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * Android Quick Settings Tile:
 *  - Idle: tap to immediately start a running Moment.
 *  - Running: active tile showing the Moment's title; tap to stop and record point B.
 */
class TimeLogTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { renderTile() }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val ep = EntryPointAccessors.fromApplication(applicationContext, SystemEntryPoint::class.java)
            val running = ep.logDao().getLatestRunningMoment()
            if (running != null) {
                val end = maxOf(ep.clock().instant(), Instant.ofEpochMilli(running.startTime))
                ep.logRepository().stopMoment(running.id, end)
            } else {
                ep.logRepository().save(
                    LogDraft(
                        type = LogType.MOMENT,
                        title = "Quick session",
                        description = null,
                        start = ep.clock().instant(),
                        end = null,
                        tagIds = emptySet(),
                    ),
                )
            }
            renderTile()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun renderTile() {
        val ep = EntryPointAccessors.fromApplication(applicationContext, SystemEntryPoint::class.java)
        val running = ep.logDao().getLatestRunningMoment()
        withContext(Dispatchers.Main) {
            val tile = qsTile ?: return@withContext
            tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_qs_timelog)
            if (running != null) {
                tile.state = Tile.STATE_ACTIVE
                tile.label = running.title
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Tap to stop"
                }
            } else {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "TimeLog"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Start session"
                }
            }
            tile.updateTile()
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(context.applicationContext, ComponentName(context, TimeLogTileService::class.java))
            }
        }
    }
}

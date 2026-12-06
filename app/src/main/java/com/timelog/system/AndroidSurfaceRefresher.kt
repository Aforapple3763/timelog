package com.timelog.system

import android.content.Context
import com.timelog.data.SystemSurfaceRefresher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidSurfaceRefresher @Inject constructor(
    @ApplicationContext private val context: Context,
) : SystemSurfaceRefresher {
    override fun refresh() {
        TimeLogWidgetProvider.refreshAll(context)
        TimeLogTileService.requestUpdate(context)
        NotificationHelper.syncRunningSessionsAsync(context)
    }
}

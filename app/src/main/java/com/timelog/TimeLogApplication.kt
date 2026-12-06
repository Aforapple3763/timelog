package com.timelog

import android.app.Application
import com.timelog.system.NotificationHelper
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TimeLogApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        NotificationHelper.syncRunningSessionsAsync(this)
    }
}

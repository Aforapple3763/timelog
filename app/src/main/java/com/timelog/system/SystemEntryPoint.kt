package com.timelog.system

import com.timelog.data.LogRepository
import com.timelog.data.PlaceRepository
import com.timelog.data.SettingsRepository
import com.timelog.data.db.LogDao
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SystemEntryPoint {
    fun logDao(): LogDao
    fun logRepository(): LogRepository
    fun placeRepository(): PlaceRepository
    fun settingsRepository(): SettingsRepository
    fun geofenceManager(): GeofenceManager
    fun geofenceStateStore(): GeofenceStateStore
    fun clock(): Clock
}

object DeepLinkExtras {
    const val OPEN_LOG_TYPE = "open_log_type" // "MOMENT" or "THING"
    const val PREFILL_TITLE = "prefill_title"
    const val PREFILL_TAG_ID = "prefill_tag_id"
    const val EDIT_LOG_ID = "edit_log_id"
}

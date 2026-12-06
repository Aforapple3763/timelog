package com.timelog.system

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks per-place inside/outside state and notification cooldowns on-device.
 * Prevents false "Reached home" prompts when saving a place while already there,
 * or when indoor Wi-Fi/GPS jitter crosses a tight 50m–150m boundary.
 */
@Singleton
class GeofenceStateStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("geofence_state", Context.MODE_PRIVATE)

    fun isInside(placeId: Long): Boolean? {
        val key = insideKey(placeId)
        return if (prefs.contains(key)) prefs.getBoolean(key, false) else null
    }

    fun setInside(placeId: Long, inside: Boolean) {
        prefs.edit().putBoolean(insideKey(placeId), inside).apply()
    }

    fun shouldSuppressCooldown(
        placeId: Long,
        isEnter: Boolean,
        nowMillis: Long,
        cooldownMillis: Long = 15 * 60_000L,
    ): Boolean {
        val last = prefs.getLong(notifKey(placeId, isEnter), 0L)
        return last > 0L && (nowMillis - last) in 0 until cooldownMillis
    }

    fun recordNotified(placeId: Long, isEnter: Boolean, nowMillis: Long) {
        prefs.edit().putLong(notifKey(placeId, isEnter), nowMillis).apply()
    }

    fun retainOnly(activeIds: Set<Long>) {
        val editor = prefs.edit()
        var changed = false
        for (key in prefs.all.keys.toList()) {
            val id = key.substringAfterLast(':').toLongOrNull()
            if (id != null && id !in activeIds) {
                editor.remove(key)
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    private fun insideKey(id: Long) = "inside:$id"
    private fun notifKey(id: Long, isEnter: Boolean) = if (isEnter) "enter_ts:$id" else "exit_ts:$id"
}

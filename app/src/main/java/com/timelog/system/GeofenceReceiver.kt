package com.timelog.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fires when Android detects arriving at, dwelling inside, or leaving a saved place's geofence.
 * Filters out coarse cell-tower jumps, tracks real inside/outside state so saving "Home" while
 * already home never prompts a false arrival, and applies hysteresis + 15-minute cooldowns.
 */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val transition = event.geofenceTransition
        if (transition != Geofence.GEOFENCE_TRANSITION_ENTER &&
            transition != Geofence.GEOFENCE_TRANSITION_DWELL &&
            transition != Geofence.GEOFENCE_TRANSITION_EXIT
        ) {
            return
        }
        val triggeredIds = event.triggeringGeofences?.mapNotNull { GeofenceManager.parsePlaceId(it.requestId) }.orEmpty()
        if (triggeredIds.isEmpty()) return
        val triggerLoc = event.triggeringLocation

        val pending = goAsync()
        scope.launch {
            try {
                val appCtx = context.applicationContext
                val ep = EntryPointAccessors.fromApplication(appCtx, SystemEntryPoint::class.java)
                val stateStore = ep.geofenceStateStore()
                val nowMillis = ep.clock().millis()

                for (placeId in triggeredIds) {
                    val place = ep.placeRepository().getById(placeId) ?: continue
                    if (!place.enabled) continue

                    // Ignore coarse cell-tower fixes with worse accuracy than the geofence itself.
                    val maxAllowedAccuracy = maxOf(place.radiusMeters * 1.6f, 90f)
                    if (triggerLoc != null && triggerLoc.hasAccuracy() && triggerLoc.accuracy > maxAllowedAccuracy) {
                        continue
                    }

                    val dist = triggerLoc?.let {
                        GeofenceManager.distanceMeters(it.latitude, it.longitude, place.latitude, place.longitude)
                    }

                    if (transition == Geofence.GEOFENCE_TRANSITION_EXIT) {
                        // Require 25m hysteresis outside the boundary so indoor drift doesn't fake an exit.
                        if (dist != null && dist <= place.radiusMeters + 25f) continue
                        val wasInside = stateStore.isInside(placeId)
                        stateStore.setInside(placeId, false)
                        if (wasInside != false &&
                            !place.exitTitle.isNullOrBlank() &&
                            !stateStore.shouldSuppressCooldown(placeId, isEnter = false, nowMillis = nowMillis)
                        ) {
                            if (NotificationHelper.showPlaceSuggestion(appCtx, place, isEnter = false)) {
                                stateStore.recordNotified(placeId, isEnter = false, nowMillis = nowMillis)
                            }
                        }
                    } else {
                        // ENTER or DWELL
                        val wasInside = stateStore.isInside(placeId)
                        if (wasInside == true) continue // Already inside -> suppress false arrival
                        if (dist != null && dist > place.radiusMeters + 15f) continue

                        // On raw ENTER with moderate Wi-Fi accuracy (>35m), wait for 60s DWELL confirmation.
                        val highConfidenceEnter = triggerLoc != null && triggerLoc.hasAccuracy() && triggerLoc.accuracy <= 35f
                        if (transition == Geofence.GEOFENCE_TRANSITION_ENTER && !highConfidenceEnter) {
                            continue
                        }

                        stateStore.setInside(placeId, true)
                        if (!stateStore.shouldSuppressCooldown(placeId, isEnter = true, nowMillis = nowMillis)) {
                            if (NotificationHelper.showPlaceSuggestion(appCtx, place, isEnter = true)) {
                                stateStore.recordNotified(placeId, isEnter = true, nowMillis = nowMillis)
                            }
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}

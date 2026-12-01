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

/** Fires when Android detects arriving at or leaving a saved place's geofence. */
class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) return
        val isEnter = when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER -> true
            Geofence.GEOFENCE_TRANSITION_EXIT -> false
            else -> return
        }
        val triggeredIds = event.triggeringGeofences?.mapNotNull { GeofenceManager.parsePlaceId(it.requestId) }.orEmpty()
        if (triggeredIds.isEmpty()) return

        val pending = goAsync()
        scope.launch {
            try {
                val ep = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
                triggeredIds.forEach { placeId ->
                    val place = ep.placeRepository().getById(placeId)
                    if (place != null && place.enabled) {
                        NotificationHelper.showPlaceSuggestion(context.applicationContext, place, isEnter)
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

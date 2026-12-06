package com.timelog.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.timelog.domain.SavedPlace
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Abstraction over Android Geofencing & FusedLocation so ViewModels remain pure JVM-testable. */
interface GeofenceController {
    fun hasLocationPermission(): Boolean
    fun hasBackgroundLocationPermission(): Boolean
    suspend fun syncGeofences(places: List<SavedPlace>): Result<Int>
    suspend fun currentLocation(): Pair<Double, Double>?
    fun sendTestNotification(place: SavedPlace): Boolean
}

/** Manages on-device Android geofences for saved places. Coordinates never leave the device. */
@Singleton
class GeofenceManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val stateStore: GeofenceStateStore,
) : GeofenceController {
    private val geofencingClient by lazy { LocationServices.getGeofencingClient(context) }
    private val fusedLocation by lazy { LocationServices.getFusedLocationProviderClient(context) }

    override fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun hasBackgroundLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun geofencePendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, 4001, intent, flags)
    }

    /** Re-registers all enabled places with Android's GeofencingClient and seeds initial inside/outside state. */
    @SuppressLint("MissingPermission")
    override suspend fun syncGeofences(places: List<SavedPlace>): Result<Int> {
        val pi = geofencePendingIntent()
        runCatching { awaitTask(geofencingClient.removeGeofences(pi)) }

        val active = places.filter { it.enabled }
        stateStore.retainOnly(active.mapTo(HashSet()) { it.id })
        if (active.isEmpty()) return Result.success(0)
        if (!hasLocationPermission()) return Result.failure(SecurityException("Location permission not granted"))

        // Seed initial inside/outside state for newly saved/enabled places so adding "Home" while
        // already at home marks you inside and waits for a real departure before prompting arrival.
        val currentFix = quickLocationForSync()
        if (currentFix != null) {
            for (place in active) {
                if (stateStore.isInside(place.id) == null || (currentFix.hasAccuracy() && currentFix.accuracy <= 50f)) {
                    val dist = distanceMeters(currentFix.latitude, currentFix.longitude, place.latitude, place.longitude)
                    stateStore.setInside(place.id, dist <= place.radiusMeters + 30f)
                }
            }
        }

        val geofences = active.map { place ->
            // Always include EXIT even when exitTitle is empty so GeofenceReceiver knows when the user
            // actually leaves a place before allowing the next arrival prompt.
            val transitions = Geofence.GEOFENCE_TRANSITION_ENTER or
                Geofence.GEOFENCE_TRANSITION_DWELL or
                Geofence.GEOFENCE_TRANSITION_EXIT
            Geofence.Builder()
                .setRequestId(requestId(place.id))
                .setCircularRegion(place.latitude, place.longitude, place.radiusMeters)
                .setTransitionTypes(transitions)
                .setLoiteringDelay(DWELL_DELAY_MS)
                .setNotificationResponsiveness(RESPONSIVENESS_MS)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .build()
        }

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(0)
            .addGeofences(geofences)
            .build()

        return runCatching {
            awaitTask(geofencingClient.addGeofences(request, pi))
            active.size
        }
    }

    /** Fetches a fresh high-accuracy GPS fix for "Use current location" (essential for 50m geofences). */
    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null
        val highCts = CancellationTokenSource()
        val freshHigh = withTimeoutOrNull(4_500L) {
            runCatching {
                awaitTask(fusedLocation.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, highCts.token))
            }.getOrNull()
        }
        if (freshHigh == null) highCts.cancel()
        if (freshHigh != null) return freshHigh.latitude to freshHigh.longitude

        val balCts = CancellationTokenSource()
        val freshBal = withTimeoutOrNull(2_500L) {
            runCatching {
                awaitTask(fusedLocation.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, balCts.token))
            }.getOrNull()
        }
        if (freshBal == null) balCts.cancel()
        if (freshBal != null) return freshBal.latitude to freshBal.longitude

        val last = runCatching { awaitTask(fusedLocation.lastLocation) }.getOrNull()
        return last?.let { it.latitude to it.longitude }
    }

    @SuppressLint("MissingPermission")
    private suspend fun quickLocationForSync(): Location? {
        if (!hasLocationPermission()) return null
        val last = runCatching { awaitTask(fusedLocation.lastLocation) }.getOrNull()
        if (last != null && last.accuracy <= 65f) return last
        val cts = CancellationTokenSource()
        val fresh = withTimeoutOrNull(2_500L) {
            runCatching {
                awaitTask(fusedLocation.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token))
            }.getOrNull()
        }
        if (fresh == null) cts.cancel()
        return fresh ?: last
    }

    override fun sendTestNotification(place: SavedPlace): Boolean =
        NotificationHelper.showPlaceSuggestion(context, place, isEnter = true)

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T? =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { if (cont.isActive) cont.resume(it) }
            task.addOnFailureListener { if (cont.isActive) cont.resumeWith(Result.failure(it)) }
            task.addOnCanceledListener { if (cont.isActive) cont.resume(null) }
        }

    companion object {
        private const val PREFIX = "place:"
        private const val DWELL_DELAY_MS = 60_000
        private const val RESPONSIVENESS_MS = 15_000

        fun requestId(placeId: Long): String = "$PREFIX$placeId"
        fun parsePlaceId(requestId: String): Long? = requestId.removePrefix(PREFIX).toLongOrNull()

        fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
            val out = FloatArray(1)
            Location.distanceBetween(lat1, lng1, lat2, lng2, out)
            return out[0]
        }
    }
}

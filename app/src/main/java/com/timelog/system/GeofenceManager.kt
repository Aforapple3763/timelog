package com.timelog.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
) : GeofenceController {
    private val geofencingClient by lazy { LocationServices.getGeofencingClient(context) }
    private val fusedLocation by lazy { LocationServices.getFusedLocationProviderClient(context) }

    override fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun hasBackgroundLocationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun geofencePendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, 4001, intent, flags)
    }

    /** Re-registers all enabled places with Android's GeofencingClient. */
    @SuppressLint("MissingPermission")
    override suspend fun syncGeofences(places: List<SavedPlace>): Result<Int> {
        val pi = geofencePendingIntent()
        // Clear previous registrations first so disabled/deleted places stop triggering.
        runCatching { awaitTask(geofencingClient.removeGeofences(pi)) }

        val active = places.filter { it.enabled }
        if (active.isEmpty()) return Result.success(0)
        if (!hasLocationPermission()) return Result.failure(SecurityException("Location permission not granted"))

        val geofences = active.map { place ->
            val transitions = Geofence.GEOFENCE_TRANSITION_ENTER or
                if (!place.exitTitle.isNullOrBlank()) Geofence.GEOFENCE_TRANSITION_EXIT else 0
            Geofence.Builder()
                .setRequestId(requestId(place.id))
                .setCircularRegion(place.latitude, place.longitude, place.radiusMeters)
                .setTransitionTypes(transitions)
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

    /** Fetches current/last device coordinates for the "Use current location" button. */
    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null
        val last = runCatching { awaitTask(fusedLocation.lastLocation) }.getOrNull()
        if (last != null) return last.latitude to last.longitude
        val cts = CancellationTokenSource()
        val fresh = runCatching {
            awaitTask(fusedLocation.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token))
        }.getOrNull()
        return fresh?.let { it.latitude to it.longitude }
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
        fun requestId(placeId: Long): String = "$PREFIX$placeId"
        fun parsePlaceId(requestId: String): Long? = requestId.removePrefix(PREFIX).toLongOrNull()
    }
}

package com.dmcdev.yama.utils

import android.content.Context
import android.location.Location
import android.os.Looper
import androidx.annotation.RequiresPermission
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Task

internal fun interface AppLocationSubscription {
    fun stop()
}

internal interface AppLocationClient {
    @RequiresPermission(anyOf = [android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION])
    fun getLastKnownLocation(
        onSuccess: (Location?) -> Unit,
        onFailure: (Exception) -> Unit,
    )

    @RequiresPermission(anyOf = [android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION])
    fun requestLocationUpdates(
        request: LocationRequest,
        looper: Looper?,
        onLocationResult: (LocationResult) -> Unit,
        onLocationAvailabilityChanged: (LocationAvailability) -> Unit = {},
        onFailure: (Exception) -> Unit,
    ): AppLocationSubscription
}

internal class PlayServicesAppLocationClient(
    context: Context,
) : AppLocationClient {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    @RequiresPermission(anyOf = [android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION])
    override fun getLastKnownLocation(
        onSuccess: (Location?) -> Unit,
        onFailure: (Exception) -> Unit,
    ) {
        resolveLastKnownLocation(
            fusedLocationClient = fusedLocationClient,
            onSuccess = onSuccess,
            onFailure = onFailure,
        )
    }

    @RequiresPermission(anyOf = [android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION])
    override fun requestLocationUpdates(
        request: LocationRequest,
        looper: Looper?,
        onLocationResult: (LocationResult) -> Unit,
        onLocationAvailabilityChanged: (LocationAvailability) -> Unit,
        onFailure: (Exception) -> Unit,
    ): AppLocationSubscription {
        val callback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                onLocationResult(locationResult)
            }

            override fun onLocationAvailability(locationAvailability: LocationAvailability) {
                onLocationAvailabilityChanged(locationAvailability)
            }
        }

        fusedLocationClient.requestLocationUpdates(
            request,
            callback,
            looper ?: Looper.getMainLooper(),
        ).addOnFailureListener(onFailure)

        return AppLocationSubscription {
            fusedLocationClient.removeLocationUpdates(callback)
        }
    }
}

internal fun buildSharedHighAccuracyLocationRequest(
    intervalMillis: Long = SHARED_LOCATION_UPDATE_INTERVAL_MILLIS,
    minUpdateDistanceMeters: Float = SHARED_LOCATION_MIN_UPDATE_DISTANCE_METERS,
): LocationRequest =
    LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
        .setMinUpdateIntervalMillis(intervalMillis)
        .setMinUpdateDistanceMeters(minUpdateDistanceMeters)
        .build()

internal const val SHARED_LOCATION_UPDATE_INTERVAL_MILLIS = 1_000L
internal const val SHARED_LOCATION_MIN_UPDATE_DISTANCE_METERS = 0f

@RequiresPermission(anyOf = [android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION])
@Throws(SecurityException::class)
internal fun resolveLastKnownLocation(
    fusedLocationClient: FusedLocationProviderClient,
    onSuccess: (Location?) -> Unit,
    onFailure: (Exception) -> Unit,
) {
    bindLastKnownLocationTask(
        task = fusedLocationClient.lastLocation,
        onSuccess = onSuccess,
        onFailure = onFailure,
    )
}

internal fun bindLastKnownLocationTask(
    task: Task<Location>,
    onSuccess: (Location?) -> Unit,
    onFailure: (Exception) -> Unit,
) {
    task.addOnSuccessListener { location: Location? ->
        onSuccess(location)
    }
    task.addOnFailureListener { exception: Exception ->
        onFailure(exception)
    }
}

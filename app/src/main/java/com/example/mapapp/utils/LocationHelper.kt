package com.example.mapapp.utils

import android.Manifest.permission
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import android.util.Log
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresPermission
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.LocationSettingsResponse
import com.google.android.gms.location.SettingsClient
import com.google.android.gms.tasks.Task
import org.maplibre.android.location.engine.LocationEngine
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineRequest
import org.maplibre.android.location.engine.LocationEngineResult
import java.util.concurrent.ConcurrentHashMap

class MapLibreFusedLocationProviderImplCustom(val context: Context) : LocationEngine {

    init {
        Log.d("LOCATION", "MapLibreFusedLocationProviderImplCustom initialized")
    }

    private val locationClient: AppLocationClient = PlayServicesAppLocationClient(context)
    private val callbackRegistry =
        ConcurrentHashMap<LocationEngineCallback<LocationEngineResult?>, AppLocationSubscription>()

    @RequiresPermission(anyOf = [permission.ACCESS_COARSE_LOCATION, permission.ACCESS_FINE_LOCATION])
    @Throws(SecurityException::class)
    override fun getLastLocation(callback: LocationEngineCallback<LocationEngineResult?>) {
        locationClient.getLastKnownLocation(
            onSuccess = { location: Location? ->
                val engResult = LocationEngineResult.create(location)
                callback.onSuccess(engResult)
            },
            onFailure = { exception: Exception ->
                callback.onFailure(exception)
            },
        )
    }

    @RequiresPermission(anyOf = [permission.ACCESS_COARSE_LOCATION, permission.ACCESS_FINE_LOCATION])
    @Throws(SecurityException::class)
    fun resolveLastKnownLocation(
        onSuccess: (Location?) -> Unit,
        onFailure: (Exception) -> Unit,
    ) {
        locationClient.getLastKnownLocation(
            onSuccess = onSuccess,
            onFailure = onFailure,
        )
    }

    @RequiresPermission(anyOf = [permission.ACCESS_COARSE_LOCATION, permission.ACCESS_FINE_LOCATION])
    @Throws(SecurityException::class)
    override fun requestLocationUpdates(
        request: LocationEngineRequest,
        callback: LocationEngineCallback<LocationEngineResult?>,
        looper: Looper?
    ) {
        val locationRequest = buildLocationRequest(request)
        val builder = LocationSettingsRequest.Builder().addLocationRequest(locationRequest)
        val client: SettingsClient = LocationServices.getSettingsClient(context)
        val task: Task<LocationSettingsResponse> = client.checkLocationSettings(builder.build())
        task.addOnSuccessListener { _ ->
            callbackRegistry[callback] = locationClient.requestLocationUpdates(
                request = locationRequest,
                looper = looper ?: Looper.getMainLooper(),
                onLocationResult = { locationResult ->
                    val engResult = LocationEngineResult.create(locationResult.lastLocation)
                    callback.onSuccess(engResult)
                },
                onFailure = { exception ->
                    callback.onFailure(exception)
                },
            )
        }

        task.addOnFailureListener { exception ->
//            if (exception is ResolvableApiException) {
//                // Location settings are not satisfied, but this can be fixed
//                // by showing the user a dialog.
//            }
            callback.onFailure(exception)
        }
    }

    @RequiresPermission(anyOf = [permission.ACCESS_COARSE_LOCATION, permission.ACCESS_FINE_LOCATION])
    @Throws(SecurityException::class)
    override fun requestLocationUpdates(
        request: LocationEngineRequest, pendingIntent: PendingIntent?
    ) {
        Log.d("LOCATION", "UNIMPLEMENTED API!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!")
        Log.d("LOCATION", "UNIMPLEMENTED API!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!")
        Log.d("LOCATION", "UNIMPLEMENTED API!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!")
        Log.d("LOCATION", "UNIMPLEMENTED API!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!")
        Log.d("LOCATION", "UNIMPLEMENTED API!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!")
        Log.d("LOCATION", "UNIMPLEMENTED API!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!")
    }

    override fun removeLocationUpdates(callback: LocationEngineCallback<LocationEngineResult?>) {
        callbackRegistry.remove(callback)?.stop()
    }

    override fun removeLocationUpdates(pendingIntent: PendingIntent?) {}
}

private fun buildLocationRequest(request: LocationEngineRequest): LocationRequest =
    LocationRequest.Builder(
        com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
        request.interval
    )
        .setMinUpdateIntervalMillis(request.maxWaitTime)
        .setMinUpdateDistanceMeters(request.displacement)
        .build()

val locationPermissions =
    arrayOf(permission.ACCESS_FINE_LOCATION, permission.ACCESS_COARSE_LOCATION)

fun checkLocationPermissions(context: Context): Boolean {
    when {
        ContextCompat.checkSelfPermission(
            context, permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED -> {
            Log.d("LOCATION", "Fine location permission checked and allowed")
            return true
        }

        ContextCompat.checkSelfPermission(
            context, permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED -> {
            Log.d("LOCATION", "Coarse location permission checked and allowed")
            return true
        }
//    ActivityCompat.shouldShowRequestPermissionRationale(
//      this, Manifest.permission.REQUESTED_PERMISSION) -> {
//      // In an educational UI, explain to the user why your app requires this
//      // permission for a specific feature to behave as expected, and what
//      // features are disabled if it's declined. In this UI, include a
//      // "cancel" or "no thanks" button that lets the user continue
//      // using your app without granting the permission.
//      showInContextUI(...)
//    }
        else -> {
            return false
        }
    }
}

@Composable
fun rememberLocationPermissionLauncher(
    onAccess: () -> Unit, onFailed: () -> Unit
): ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>> {
    return rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        when {
            permissions.getOrDefault(permission.ACCESS_FINE_LOCATION, false) -> {
                Log.d("LOCATION", "Fine location permission granted")
                onAccess()
            }

            permissions.getOrDefault(permission.ACCESS_COARSE_LOCATION, false) -> {
                onAccess()
            }

            else -> {
                onFailed()
            }
        }
    }
}

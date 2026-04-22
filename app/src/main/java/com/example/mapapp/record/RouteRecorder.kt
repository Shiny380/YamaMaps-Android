package com.example.mapapp.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

interface RouteRecorder {
    fun start()
    fun resume()
    fun pause()
    fun stop()
    fun syncWithSession()
}

class AndroidRouteRecorder(
    context: Context,
    private val session: RouteRecordingSessionState,
    private val elapsedRealtimeMillis: () -> Long = { SystemClock.elapsedRealtime() },
) : RouteRecorder {
    private val appContext = context.applicationContext
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)
    private val lock = Any()
    private var locationCallback: LocationCallback? = null
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() }

    override fun start() {
        activateRecording { now -> session.start(now) }
    }

    override fun resume() {
        activateRecording { now -> session.resume(now) }
    }

    override fun pause() {
        synchronized(lock) {
            session.pause(elapsedRealtimeMillis())
            stopLocationUpdatesLocked()
        }
    }

    override fun stop() {
        synchronized(lock) {
            session.pause(elapsedRealtimeMillis())
            stopLocationUpdatesLocked()
        }
    }

    override fun syncWithSession() {
        synchronized(lock) {
            if (session.currentState().status == RouteRecordingStatus.RECORDING) {
                ensureLocationUpdatesLocked()
            } else {
                stopLocationUpdatesLocked()
            }
        }
    }

    private fun activateRecording(onRecordingActivated: (Long) -> Unit) {
        synchronized(lock) {
            if (!hasLocationPermission()) {
                pauseForInterruptionLocked(
                    RouteRecordingInterruptionReason.PERMISSION_LOST,
                    "Location permission is required to continue recording.",
                )
                return
            }

            onRecordingActivated(elapsedRealtimeMillis())
            ensureLocationUpdatesLocked()
        }
    }

    private fun ensureLocationUpdatesLocked() {
        if (locationCallback != null) {
            return
        }

        val callback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                try {
                    locationResult.locations.forEach(::handleLocation)
                } catch (_: RuntimeException) {
                    synchronized(lock) {
                        pauseForInterruptionLocked(
                            RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
                            "Location callback failed. Recording paused.",
                        )
                    }
                }
            }

            override fun onLocationAvailability(locationAvailability: LocationAvailability) {
                if (!locationAvailability.isLocationAvailable) {
                    synchronized(lock) {
                        pauseForInterruptionLocked(
                            RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
                            "Location became unavailable. Recording paused.",
                        )
                    }
                }
            }
        }
        locationCallback = callback

        try {
            fusedLocationClient.requestLocationUpdates(
                buildLocationRequest(),
                callback,
                Looper.getMainLooper(),
            ).addOnFailureListener {
                synchronized(lock) {
                    pauseForInterruptionLocked(
                        RouteRecordingInterruptionReason.LOCATION_REQUEST_FAILED,
                        "Failed to start location updates. Recording paused.",
                    )
                }
            }
        } catch (_: SecurityException) {
            pauseForInterruptionLocked(
                RouteRecordingInterruptionReason.PERMISSION_LOST,
                "Location permission was revoked. Recording paused.",
            )
        } catch (_: RuntimeException) {
            pauseForInterruptionLocked(
                RouteRecordingInterruptionReason.PROVIDER_INTERRUPTED,
                "Location provider failed. Recording paused.",
            )
        }
    }

    private fun handleLocation(location: Location) {
        val candidatePoint = location.toRecordedTrackPoint()
        val previousPoint = session.currentState().points.lastOrNull()
        if (
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previousPoint,
                candidatePoint = candidatePoint,
                nowEpochMillis = nowEpochMillis(),
            )
        ) {
            session.appendPoint(candidatePoint)
        }
    }

    private fun pauseForInterruptionLocked(
        interruptionReason: RouteRecordingInterruptionReason,
        interruptionMessage: String,
    ) {
        if (session.currentState().status != RouteRecordingStatus.IDLE) {
            session.pause(
                nowElapsedRealtimeMillis = elapsedRealtimeMillis(),
                interruptionReason = interruptionReason,
                interruptionMessage = interruptionMessage,
            )
        }
        stopLocationUpdatesLocked()
    }

    private fun stopLocationUpdatesLocked() {
        locationCallback?.let { callback ->
            fusedLocationClient.removeLocationUpdates(callback)
        }
        locationCallback = null
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED

    private fun buildLocationRequest(): LocationRequest =
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, LOCATION_UPDATE_INTERVAL_MILLIS)
            .setMinUpdateIntervalMillis(LOCATION_UPDATE_INTERVAL_MILLIS)
            .setMinUpdateDistanceMeters(MIN_UPDATE_DISTANCE_METERS)
            .build()

    companion object {
        private const val LOCATION_UPDATE_INTERVAL_MILLIS = 750L
        private const val MIN_UPDATE_DISTANCE_METERS = 2f
    }
}

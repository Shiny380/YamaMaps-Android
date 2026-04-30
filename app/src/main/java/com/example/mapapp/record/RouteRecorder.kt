package com.example.mapapp.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.example.mapapp.R
import com.example.mapapp.utils.AppLocationClient
import com.example.mapapp.utils.AppLocationSubscription
import com.example.mapapp.utils.PlayServicesAppLocationClient
import com.example.mapapp.utils.SHARED_LOCATION_MIN_UPDATE_DISTANCE_METERS
import com.example.mapapp.utils.SHARED_LOCATION_UPDATE_INTERVAL_MILLIS
import com.example.mapapp.utils.buildSharedHighAccuracyLocationRequest
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationResult

interface RouteRecorder {
    fun start()
    fun resume()
    fun pause()
    fun stop()
    fun syncWithSession()
}

class AndroidRouteRecorder internal constructor(
    private val session: RouteRecordingSessionState,
    private val elapsedRealtimeMillis: () -> Long = { SystemClock.elapsedRealtime() },
    private val locationClient: AppLocationClient,
    private val hasLocationPermission: () -> Boolean,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
) : RouteRecorder {
    private val lock = Any()
    private var locationSubscription: AppLocationSubscription? = null
    private var activationToken = 0L

    constructor(
        context: Context,
        session: RouteRecordingSessionState,
        elapsedRealtimeMillis: () -> Long = { SystemClock.elapsedRealtime() },
    ) : this(
        session = session,
        elapsedRealtimeMillis = elapsedRealtimeMillis,
        locationClient = PlayServicesAppLocationClient(context.applicationContext),
        hasLocationPermission = { hasLocationPermission(context.applicationContext) },
    )

    override fun start() {
        activateRecording { now -> session.start(now) }
    }

    override fun resume() {
        activateRecording { now -> session.resume(now) }
    }

    override fun pause() {
        synchronized(lock) {
            activationToken += 1
            session.pause(elapsedRealtimeMillis())
            stopLocationUpdatesLocked()
        }
    }

    override fun stop() {
        synchronized(lock) {
            activationToken += 1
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
        val currentActivationToken = synchronized(lock) {
            activationToken += 1
            if (!hasLocationPermission()) {
                pauseForInterruptionLocked(
                    RouteRecordingInterruptionReason.PERMISSION_LOST,
                    R.string.route_recording_interruption_location_permission_required_to_continue,
                )
                return
            }
            activationToken
        }

        try {
            locationClient.getLastKnownLocation(
                onSuccess = { location ->
                    synchronized(lock) {
                        if (activationToken != currentActivationToken) {
                            return@synchronized
                        }
                        if (!hasLocationPermission()) {
                            pauseForInterruptionLocked(
                                RouteRecordingInterruptionReason.PERMISSION_LOST,
                                R.string.route_recording_interruption_location_permission_revoked,
                            )
                            return@synchronized
                        }
                        if (location == null) {
                            pauseForInterruptionLocked(
                                RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
                                R.string.route_recording_interruption_location_unavailable,
                            )
                            return@synchronized
                        }

                        onRecordingActivated(elapsedRealtimeMillis())
                        ensureLocationUpdatesLocked()
                    }
                },
                onFailure = {
                    synchronized(lock) {
                        if (activationToken != currentActivationToken) {
                            return@synchronized
                        }
                        pauseForInterruptionLocked(
                            RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
                            R.string.route_recording_interruption_location_unavailable,
                        )
                    }
                },
            )
        } catch (_: SecurityException) {
            synchronized(lock) {
                if (activationToken != currentActivationToken) {
                    return
                }
                pauseForInterruptionLocked(
                    RouteRecordingInterruptionReason.PERMISSION_LOST,
                    R.string.route_recording_interruption_location_permission_revoked,
                )
            }
        } catch (_: RuntimeException) {
            synchronized(lock) {
                if (activationToken != currentActivationToken) {
                    return
                }
                pauseForInterruptionLocked(
                    RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
                    R.string.route_recording_interruption_location_unavailable,
                )
            }
        }
    }

    private fun ensureLocationUpdatesLocked() {
        if (locationSubscription != null) {
            return
        }

        try {
            locationSubscription = locationClient.requestLocationUpdates(
                request = buildLocationRequest(),
                looper = null,
                onLocationResult = ::handleLiveLocationResult,
                onLocationAvailabilityChanged = ::handleLocationAvailability,
                onFailure = {
                    synchronized(lock) {
                        pauseForInterruptionLocked(
                            RouteRecordingInterruptionReason.LOCATION_REQUEST_FAILED,
                            R.string.route_recording_interruption_location_request_failed,
                        )
                    }
                },
            )
        } catch (_: SecurityException) {
            pauseForInterruptionLocked(
                RouteRecordingInterruptionReason.PERMISSION_LOST,
                R.string.route_recording_interruption_location_permission_revoked,
            )
        } catch (_: RuntimeException) {
            pauseForInterruptionLocked(
                RouteRecordingInterruptionReason.PROVIDER_INTERRUPTED,
                R.string.route_recording_interruption_provider_interrupted,
            )
        }
    }

    private fun handleLiveLocationResult(locationResult: LocationResult) {
        try {
            session.clearRecordingWarning()
            locationResult.locations.forEach(::handleLocation)
        } catch (_: RuntimeException) {
            synchronized(lock) {
                pauseForInterruptionLocked(
                    RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
                    R.string.route_recording_interruption_provider_callback_failed,
                )
            }
        }
    }

    private fun handleLocationAvailability(locationAvailability: LocationAvailability) {
        if (locationAvailability.isLocationAvailable) {
            session.clearRecordingWarning()
        } else {
            session.setRecordingWarning(
                R.string.route_recording_warning_location_temporarily_unavailable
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
        @StringRes interruptionMessageRes: Int,
    ) {
        if (session.currentState().status != RouteRecordingStatus.IDLE) {
            session.pause(
                nowElapsedRealtimeMillis = elapsedRealtimeMillis(),
                interruptionReason = interruptionReason,
                interruptionMessageRes = interruptionMessageRes,
            )
        }
        stopLocationUpdatesLocked()
    }

    private fun stopLocationUpdatesLocked() {
        locationSubscription?.stop()
        locationSubscription = null
    }

    private fun buildLocationRequest() = buildSharedHighAccuracyLocationRequest(
        intervalMillis = SHARED_LOCATION_UPDATE_INTERVAL_MILLIS,
        minUpdateDistanceMeters = SHARED_LOCATION_MIN_UPDATE_DISTANCE_METERS,
    )
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

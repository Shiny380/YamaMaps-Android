package com.dmcdev.yama.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.dmcdev.yama.R
import com.dmcdev.yama.utils.AppLocationClient
import com.dmcdev.yama.utils.AppLocationSubscription
import com.dmcdev.yama.utils.PlayServicesAppLocationClient
import com.dmcdev.yama.utils.SHARED_LOCATION_MIN_UPDATE_DISTANCE_METERS
import com.dmcdev.yama.utils.SHARED_LOCATION_UPDATE_INTERVAL_MILLIS
import com.dmcdev.yama.utils.buildSharedHighAccuracyLocationRequest
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationResult

interface RouteRecorder {
    fun start()
    fun resume()
    fun pause()
    fun stop()
    fun syncWithSession()
    fun checkLocationHealth()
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
    private var locationSubscriptionGeneration = 0L
    private var lastLocationCallbackElapsedRealtimeMillis: Long? = null
    private var consecutiveSilentStallRestartCount = 0
    private var nextLocationRestartAllowedElapsedRealtimeMillis = 0L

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

    override fun checkLocationHealth() {
        synchronized(lock) {
            if (session.currentState().status != RouteRecordingStatus.RECORDING ||
                locationSubscription == null
            ) {
                return
            }

            val now = elapsedRealtimeMillis()
            val lastCallback = lastLocationCallbackElapsedRealtimeMillis ?: return
            if (now - lastCallback < LOCATION_CALLBACK_STALL_THRESHOLD_MILLIS ||
                now < nextLocationRestartAllowedElapsedRealtimeMillis
            ) {
                return
            }

            stopLocationUpdatesLocked()
            consecutiveSilentStallRestartCount += 1
            nextLocationRestartAllowedElapsedRealtimeMillis = now + restartBackoffMillis(
                consecutiveSilentStallRestartCount
            )
            ensureLocationUpdatesLocked()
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

        val generation = locationSubscriptionGeneration + 1
        try {
            locationSubscription = locationClient.requestLocationUpdates(
                request = buildLocationRequest(),
                looper = null,
                onLocationResult = { locationResult ->
                    handleLiveLocationResult(generation, locationResult)
                },
                onLocationAvailabilityChanged = { locationAvailability ->
                    handleLocationAvailability(generation, locationAvailability)
                },
                onFailure = {
                    synchronized(lock) {
                        if (generation != locationSubscriptionGeneration) {
                            return@synchronized
                        }
                        pauseForInterruptionLocked(
                            RouteRecordingInterruptionReason.LOCATION_REQUEST_FAILED,
                            R.string.route_recording_interruption_location_request_failed,
                        )
                    }
                },
            )
            locationSubscriptionGeneration = generation
            lastLocationCallbackElapsedRealtimeMillis = elapsedRealtimeMillis()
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

    private fun handleLiveLocationResult(generation: Long, locationResult: LocationResult) {
        try {
            handleRecordedLocationResult(
                generation = generation,
                candidatePoints = locationResult.locations.map(Location::toRecordedTrackPoint),
            )
        } catch (_: RuntimeException) {
            synchronized(lock) {
                pauseForInterruptionLocked(
                    RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
                    R.string.route_recording_interruption_provider_callback_failed,
                )
            }
        }
    }

    internal fun handleRecordedLocationResult(candidatePoints: List<RecordedTrackPoint>) {
        handleRecordedLocationResult(generation = null, candidatePoints = candidatePoints)
    }

    private fun handleRecordedLocationResult(
        generation: Long?,
        candidatePoints: List<RecordedTrackPoint>,
    ) = synchronized(lock) {
        if (generation != null && generation != locationSubscriptionGeneration) {
            return@synchronized
        }
        lastLocationCallbackElapsedRealtimeMillis = elapsedRealtimeMillis()
        consecutiveSilentStallRestartCount = 0
        nextLocationRestartAllowedElapsedRealtimeMillis = 0L
        var acceptedPoint = false
        candidatePoints.forEach { candidatePoint ->
            if (handleLocation(candidatePoint)) {
                acceptedPoint = true
            }
        }
        when {
            acceptedPoint -> session.clearRecordingWarning()
            candidatePoints.lastOrNull()?.hasUnusableHorizontalAccuracy() == true -> {
                session.setRecordingWarning(R.string.route_recording_warning_poor_gps_accuracy)
            }

            else -> session.clearRecordingWarning()
        }
    }

    private fun handleLocationAvailability(
        generation: Long,
        locationAvailability: LocationAvailability,
    ) = synchronized(lock) {
        if (generation != locationSubscriptionGeneration) {
            return@synchronized
        }
        if (locationAvailability.isLocationAvailable) {
            session.clearRecordingWarning()
        } else {
            session.setRecordingWarning(
                R.string.route_recording_warning_location_temporarily_unavailable
            )
        }
    }

    private fun handleLocation(candidatePoint: RecordedTrackPoint): Boolean {
        val previousPoint = session.currentState().points.lastOrNull()
        if (
            RouteRecordingCapturePolicy.shouldRecordPoint(
                previousPoint = previousPoint,
                candidatePoint = candidatePoint,
                nowEpochMillis = nowEpochMillis(),
            )
        ) {
            session.appendPoint(candidatePoint)
            return true
        }
        return false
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
        locationSubscriptionGeneration += 1
        locationSubscription?.stop()
        locationSubscription = null
    }

    private fun buildLocationRequest() = buildSharedHighAccuracyLocationRequest(
        intervalMillis = SHARED_LOCATION_UPDATE_INTERVAL_MILLIS,
        minUpdateDistanceMeters = SHARED_LOCATION_MIN_UPDATE_DISTANCE_METERS,
    )

    private fun restartBackoffMillis(restartCount: Int): Long = when (restartCount) {
        1 -> INITIAL_LOCATION_RESTART_BACKOFF_MILLIS
        2 -> SECOND_LOCATION_RESTART_BACKOFF_MILLIS
        else -> MAX_LOCATION_RESTART_BACKOFF_MILLIS
    }

    private fun RecordedTrackPoint.hasUnusableHorizontalAccuracy(): Boolean =
        horizontalAccuracyMeters?.let {
            !it.isFinite() || it > RouteRecordingCapturePolicy.MAX_HORIZONTAL_ACCURACY_METERS
        } ?: true

    private companion object {
        const val LOCATION_CALLBACK_STALL_THRESHOLD_MILLIS = 30_000L
        const val INITIAL_LOCATION_RESTART_BACKOFF_MILLIS = 30_000L
        const val SECOND_LOCATION_RESTART_BACKOFF_MILLIS = 60_000L
        const val MAX_LOCATION_RESTART_BACKOFF_MILLIS = 120_000L
    }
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

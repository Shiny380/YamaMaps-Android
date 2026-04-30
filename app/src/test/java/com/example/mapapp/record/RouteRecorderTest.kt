package com.example.mapapp.record

import com.example.mapapp.R
import com.example.mapapp.utils.AppLocationClient
import com.example.mapapp.utils.AppLocationSubscription
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRecorderTest {
    @Test
    fun startPausesDraftWhenLastKnownLocationUnavailable() {
        val session = RouteRecordingSessionState().apply { ensureDraft(null) }
        val locationClient = FakeAppLocationClient(
            lastKnownLocationResult = LastKnownLocationResult.Success(null),
        )
        val recorder = AndroidRouteRecorder(
            session = session,
            elapsedRealtimeMillis = { 1_000L },
            locationClient = locationClient,
            hasLocationPermission = { true },
        )

        recorder.start()

        val snapshot = session.currentState()
        assertEquals(RouteRecordingStatus.PAUSED, snapshot.status)
        assertEquals(
            RouteRecordingInterruptionReason.LOCATION_UNAVAILABLE,
            snapshot.interruptionReason,
        )
        assertEquals(
            R.string.route_recording_interruption_location_unavailable,
            snapshot.interruptionMessageRes,
        )
    }

    @Test
    fun syncWithRecordingSessionRequestsSharedLiveUpdates() {
        val session = RouteRecordingSessionState().apply {
            ensureDraft(null)
            resume(nowElapsedRealtimeMillis = 100L)
        }
        val locationClient = FakeAppLocationClient(
            lastKnownLocationResult = LastKnownLocationResult.Success(null),
        )
        val recorder = AndroidRouteRecorder(
            session = session,
            elapsedRealtimeMillis = { 1_000L },
            locationClient = locationClient,
            hasLocationPermission = { true },
        )

        recorder.syncWithSession()

        assertEquals(1, locationClient.requestLocationUpdatesCallCount)
        assertTrue(locationClient.subscriptionActive)
    }

    @Test
    fun pauseStopsActiveSharedLocationSubscription() {
        val session = RouteRecordingSessionState().apply {
            ensureDraft(null)
            resume(nowElapsedRealtimeMillis = 100L)
        }
        val locationClient = FakeAppLocationClient(
            lastKnownLocationResult = LastKnownLocationResult.Success(null),
        )
        val recorder = AndroidRouteRecorder(
            session = session,
            elapsedRealtimeMillis = { 1_000L },
            locationClient = locationClient,
            hasLocationPermission = { true },
        )

        recorder.syncWithSession()
        recorder.pause()

        assertEquals(1, locationClient.stopCallCount)
        assertEquals(RouteRecordingStatus.PAUSED, session.currentState().status)
    }
}

private class FakeAppLocationClient(
    private val lastKnownLocationResult: LastKnownLocationResult,
) : AppLocationClient {
    var requestLocationUpdatesCallCount = 0
    var stopCallCount = 0
    var subscriptionActive = false

    override fun getLastKnownLocation(
        onSuccess: (android.location.Location?) -> Unit,
        onFailure: (Exception) -> Unit,
    ) {
        when (lastKnownLocationResult) {
            is LastKnownLocationResult.Success -> onSuccess(lastKnownLocationResult.location)
            is LastKnownLocationResult.Failure -> onFailure(lastKnownLocationResult.exception)
        }
    }

    override fun requestLocationUpdates(
        request: LocationRequest,
        looper: android.os.Looper?,
        onLocationResult: (LocationResult) -> Unit,
        onLocationAvailabilityChanged: (LocationAvailability) -> Unit,
        onFailure: (Exception) -> Unit,
    ): AppLocationSubscription {
        requestLocationUpdatesCallCount += 1
        subscriptionActive = true
        return AppLocationSubscription {
            stopCallCount += 1
            subscriptionActive = false
        }
    }
}

private sealed class LastKnownLocationResult {
    data class Success(val location: android.location.Location?) : LastKnownLocationResult()
    data class Failure(val exception: Exception) : LastKnownLocationResult()
}

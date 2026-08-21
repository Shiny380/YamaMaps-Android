package com.dmcdev.yama.record

import com.dmcdev.yama.R
import com.dmcdev.yama.utils.AppLocationClient
import com.dmcdev.yama.utils.AppLocationSubscription
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRecorderTest {
    @Test
    fun startWaitsForFirstAcceptedLocationUpdate() {
        val session = RouteRecordingSessionState().apply { ensureDraft(null) }
        val client = FakeAppLocationClient()
        val recorder = recorder(session, client) { 1_000L }

        recorder.start()

        assertEquals(RouteRecordingStatus.RECORDING, session.currentState().status)
        assertEquals(
            R.string.route_recording_warning_waiting_for_location_update,
            session.currentState().recordingWarningMessageRes,
        )
        assertEquals(1, client.requestLocationUpdatesCallCount)
        assertTrue(client.subscriptionActive)

        recorder.handleRecordedLocationResult(listOf(point(75.0, 2_000L)))

        assertEquals(1, session.currentState().points.size)
        assertNull(session.currentState().recordingWarningMessageRes)
    }

    @Test
    fun acceptedLocation_usesFilteredGpsElevationAndRetainsRawTelemetry() {
        val session = recordingSession()
        val recorder = recorder(session, FakeAppLocationClient()) { 1_000L }

        recorder.handleRecordedLocationResult(
            listOf(
                point(5.0, 2_000L).copy(
                    rawGpsElevationMeters = 120.0,
                    verticalAccuracyMeters = 5.0
                )
            )
        )

        val recordedPoint = session.currentState().points.single()
        assertEquals(120.0, recordedPoint.rawGpsElevationMeters ?: 0.0, 0.0)
        assertEquals(120.0, recordedPoint.elevationMeters ?: 0.0, 0.0)
        assertEquals(RecordedElevationSource.GPS_FALLBACK, recordedPoint.elevationSource)
        assertEquals(
            RecordingElevationStatus.GPS_FALLBACK_SENSOR_UNAVAILABLE,
            session.currentState().elevationStatus,
        )
    }

    @Test
    fun syncWithRecordingSessionRequestsSharedLiveUpdates() {
        val client = FakeAppLocationClient()
        val recorder = recorder(recordingSession(), client) { 1_000L }

        recorder.syncWithSession()

        assertEquals(1, client.requestLocationUpdatesCallCount)
        assertTrue(client.subscriptionActive)
    }

    @Test
    fun pauseStopsSubscriptionAndPreventsWatchdogRecovery() {
        val client = FakeAppLocationClient()
        var now = 1_000L
        val session = recordingSession()
        val recorder = recorder(session, client) { now }
        recorder.syncWithSession()
        recorder.pause()
        now += 60_000L
        recorder.checkLocationHealth()

        assertEquals(1, client.stopCallCount)
        assertEquals(1, client.requestLocationUpdatesCallCount)
        assertEquals(RouteRecordingStatus.PAUSED, session.currentState().status)
    }

    @Test
    fun poorAccuracyWarnsWithoutPausingAndAcceptedPointClearsWarning() {
        val session = recordingSession()
        val recorder = recorder(session, FakeAppLocationClient()) { 1_000L }

        recorder.handleRecordedLocationResult(listOf(point(101.0, 1_000L)))

        assertEquals(RouteRecordingStatus.RECORDING, session.currentState().status)
        assertEquals(
            R.string.route_recording_warning_waiting_for_location_update,
            session.currentState().recordingWarningMessageRes
        )

        recorder.handleRecordedLocationResult(listOf(point(75.0, 2_000L)))

        assertEquals(1, session.currentState().points.size)
        assertNull(session.currentState().recordingWarningMessageRes)
    }

    @Test
    fun watchdogDoesNotRestartBeforeCallbackSilenceThreshold() {
        val client = FakeAppLocationClient()
        var now = 1_000L
        val recorder = recorder(recordingSession(), client) { now }
        recorder.syncWithSession()
        now += 29_999L

        recorder.checkLocationHealth()

        assertEquals(1, client.requestLocationUpdatesCallCount)
        assertEquals(0, client.stopCallCount)
    }

    @Test
    fun callbackHealthPreventsWatchdogRestartWhenPointsRejected() {
        val client = FakeAppLocationClient()
        var now = 1_000L
        val recorder = recorder(recordingSession(), client) { now }
        recorder.syncWithSession()
        now = 31_000L
        recorder.handleRecordedLocationResult(listOf(point(101.0, 1_000L)))
        now = 60_000L
        recorder.checkLocationHealth()

        assertEquals(1, client.requestLocationUpdatesCallCount)
    }

    @Test
    fun callbackBatchRecordsEveryAcceptedPoint() {
        val session = recordingSession()
        val recorder = recorder(session, FakeAppLocationClient()) { 1_000L }

        recorder.handleRecordedLocationResult(
            listOf(
                point(75.0, 1_000L),
                point(75.0, 3_000L).copy(longitude = 148.0002),
            )
        )

        assertEquals(2, session.currentState().points.size)
    }

    @Test
    fun staleRequestFailureDoesNotPauseReplacementSubscription() {
        val client = FakeAppLocationClient()
        var now = 1_000L
        val session = recordingSession()
        val recorder = recorder(session, client) { now }
        recorder.syncWithSession()
        now = 31_000L
        recorder.checkLocationHealth()

        client.emitFailure(subscriptionIndex = 0)

        assertEquals(RouteRecordingStatus.RECORDING, session.currentState().status)
        assertTrue(client.subscriptionActive)
    }

    @Test
    fun stalledSubscriptionRestartsOnceAndCallbackResetsBackoff() {
        val client = FakeAppLocationClient()
        var now = 1_000L
        val recorder = recorder(recordingSession(), client) { now }
        recorder.syncWithSession()

        now = 31_000L
        recorder.checkLocationHealth()
        recorder.checkLocationHealth()
        now = 60_000L
        recorder.checkLocationHealth()

        assertEquals(2, client.requestLocationUpdatesCallCount)
        assertEquals(1, client.stopCallCount)

        recorder.handleRecordedLocationResult(listOf(point(75.0, 2_000L)))
        now = 90_001L
        recorder.checkLocationHealth()

        assertEquals(3, client.requestLocationUpdatesCallCount)
        assertEquals(2, client.stopCallCount)
    }

    private fun recordingSession() = RouteRecordingSessionState().apply {
        ensureDraft(null)
        resume(nowElapsedRealtimeMillis = 100L)
    }

    private fun recorder(
        session: RouteRecordingSessionState,
        client: FakeAppLocationClient,
        elapsedRealtimeMillis: () -> Long,
    ) = AndroidRouteRecorder(
        session = session,
        elapsedRealtimeMillis = elapsedRealtimeMillis,
        locationClient = client,
        hasLocationPermission = { true },
        nowEpochMillis = { 2_000L },
    )

    private fun point(accuracy: Double, time: Long) = RecordedTrackPoint(
        latitude = -36.0,
        longitude = 148.0,
        timeEpochMillis = time,
        horizontalAccuracyMeters = accuracy,
    )
}

private class FakeAppLocationClient : AppLocationClient {
    var requestLocationUpdatesCallCount = 0
    var stopCallCount = 0
    var subscriptionActive = false
    private val failures = mutableListOf<(Exception) -> Unit>()

    override fun getLastKnownLocation(
        onSuccess: (android.location.Location?) -> Unit,
        onFailure: (Exception) -> Unit,
    ) = onSuccess(null)

    override fun requestLocationUpdates(
        request: LocationRequest,
        looper: android.os.Looper?,
        onLocationResult: (com.google.android.gms.location.LocationResult) -> Unit,
        onLocationAvailabilityChanged: (LocationAvailability) -> Unit,
        onFailure: (Exception) -> Unit,
    ): AppLocationSubscription {
        requestLocationUpdatesCallCount += 1
        subscriptionActive = true
        failures += onFailure
        return AppLocationSubscription {
            stopCallCount += 1
            subscriptionActive = false
        }
    }

    fun emitFailure(subscriptionIndex: Int) {
        failures[subscriptionIndex].invoke(IllegalStateException("test failure"))
    }
}

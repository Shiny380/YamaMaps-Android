package com.dmcdev.yama.record

import com.dmcdev.yama.R
import com.dmcdev.yama.map.featureTypel.MapActivityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRecordingPolicyTest {
    @Test
    fun confirmSaveRequiresPausedStateAndPoints() {
        val pausedWithPoint = RouteRecordingSessionSnapshot(
            status = RouteRecordingStatus.PAUSED,
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                )
            ),
        )
        val recordingWithPoint = pausedWithPoint.copy(status = RouteRecordingStatus.RECORDING)

        assertTrue(canConfirmSaveRecordedRoute(pausedWithPoint, "route.gpx"))
        assertFalse(canConfirmSaveRecordedRoute(pausedWithPoint, " "))
        assertFalse(canConfirmSaveRecordedRoute(recordingWithPoint, "route.gpx"))
    }

    @Test
    fun serviceRestartSyncsOnlyForRecordingSessions() {
        val recording = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.RECORDING),
        )
        val paused = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.PAUSED),
        )

        assertTrue(recording.shouldEnterForeground)
        assertTrue(recording.shouldSyncWithSession)
        assertFalse(recording.shouldStopSelf)
        assertTrue(paused.shouldEnterForeground)
        assertFalse(paused.shouldSyncWithSession)
        assertFalse(paused.shouldStopSelf)
    }

    @Test
    fun serviceRestartStopsWhenDraftAbsent() {
        val noDraft = resolveServiceRestart(
            snapshot = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.IDLE),
        )

        assertTrue(noDraft.shouldStopSelf)
        assertFalse(noDraft.shouldEnterForeground)
    }

    @Test
    fun callbackFailureInterruptionReasonCanBeStored() {
        val session = RouteRecordingSessionState()
        session.ensureDraft(null)
        session.start(nowElapsedRealtimeMillis = 100L)
        session.pause(
            nowElapsedRealtimeMillis = 200L,
            interruptionReason = RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
            interruptionMessageRes = R.string.route_recording_interruption_provider_interrupted,
        )

        assertEquals(
            RouteRecordingInterruptionReason.PROVIDER_CALLBACK_FAILED,
            session.currentState().interruptionReason,
        )
        assertEquals(
            R.string.route_recording_interruption_provider_interrupted,
            session.currentState().interruptionMessageRes,
        )
    }

    @Test
    fun primaryActionPolicyDifferentiatesStartResumeAndPause() {
        val emptyPaused = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.PAUSED)
        val pausedWithPoints = emptyPaused.copy(
            points = listOf(
                RecordedTrackPoint(
                    latitude = 0.0,
                    longitude = 0.0,
                    timeEpochMillis = 1L,
                )
            )
        )
        val recording = pausedWithPoints.copy(status = RouteRecordingStatus.RECORDING)

        assertEquals(
            RouteRecordingPrimaryAction.START,
            resolveRouteRecordingPrimaryAction(emptyPaused)
        )
        assertEquals(
            RouteRecordingPrimaryAction.RESUME,
            resolveRouteRecordingPrimaryAction(pausedWithPoints)
        )
        assertEquals(
            RouteRecordingPrimaryAction.PAUSE,
            resolveRouteRecordingPrimaryAction(recording)
        )
    }

    @Test
    fun notificationUpdateKeyIgnoresPointChanges() {
        val recording = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.RECORDING)
        val recordingWithPoint = recording.copy(
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                )
            ),
        )

        assertEquals(
            routeRecordingNotificationUpdateKey(recording),
            routeRecordingNotificationUpdateKey(recordingWithPoint),
        )
    }

    @Test
    fun notificationStatPolicyUpdatesAtConfiguredThresholds() {
        val displayed = RecordedRouteStats(
            totalDistanceMeters = 100.0,
            totalAscentMeters = 50.0,
            totalDescentMeters = 25.0,
            averagePaceMillisPerKm = 300_000L,
        )

        assertFalse(
            shouldUpdateRouteRecordingNotificationStats(
                displayed,
                displayed.copy(
                    totalDistanceMeters = 124.9,
                    totalAscentMeters = 74.9,
                    totalDescentMeters = 49.9,
                    averagePaceMillisPerKm = 324_999L,
                ),
            )
        )
        assertTrue(
            shouldUpdateRouteRecordingNotificationStats(
                displayed,
                displayed.copy(totalDistanceMeters = 125.0),
            )
        )
        assertTrue(
            shouldUpdateRouteRecordingNotificationStats(
                displayed,
                displayed.copy(totalAscentMeters = 75.0),
            )
        )
        assertTrue(
            shouldUpdateRouteRecordingNotificationStats(
                displayed,
                displayed.copy(totalDescentMeters = 50.0),
            )
        )
        assertTrue(
            shouldUpdateRouteRecordingNotificationStats(
                displayed,
                displayed.copy(averagePaceMillisPerKm = 325_000L),
            )
        )
    }

    @Test
    fun notificationStatPolicyUpdatesWhenStatsFirstAppearOrPaceAppears() {
        val statsWithoutPace = RecordedRouteStats(
            totalDistanceMeters = 100.0,
            totalAscentMeters = 50.0,
            totalDescentMeters = 25.0,
            averagePaceMillisPerKm = null,
        )

        assertTrue(shouldUpdateRouteRecordingNotificationStats(null, statsWithoutPace))
        assertTrue(
            shouldUpdateRouteRecordingNotificationStats(
                statsWithoutPace,
                statsWithoutPace.copy(averagePaceMillisPerKm = 300_000L),
            )
        )
    }

    @Test
    fun notificationUpdateKeyChangesForVisibleContentAndActionChanges() {
        val recording = RouteRecordingSessionSnapshot(status = RouteRecordingStatus.RECORDING)
        val recordingWithWarning = recording.copy(
            recordingWarningMessageRes = R.string.route_recording_warning_waiting_for_location_update,
        )
        val pausedWithoutPoints = recording.copy(status = RouteRecordingStatus.PAUSED)
        val pausedWithPoints = pausedWithoutPoints.copy(
            points = listOf(
                RecordedTrackPoint(
                    latitude = -36.0,
                    longitude = 148.0,
                    timeEpochMillis = 1_000L,
                )
            ),
        )
        val pausedWithInterruption = pausedWithPoints.copy(
            interruptionMessageRes = R.string.route_recording_interruption_provider_interrupted,
        )

        assertNotEquals(
            routeRecordingNotificationUpdateKey(recording),
            routeRecordingNotificationUpdateKey(recordingWithWarning),
        )
        assertNotEquals(
            routeRecordingNotificationUpdateKey(recording),
            routeRecordingNotificationUpdateKey(pausedWithoutPoints),
        )
        assertNotEquals(
            routeRecordingNotificationUpdateKey(pausedWithoutPoints),
            routeRecordingNotificationUpdateKey(pausedWithPoints),
        )
        assertNotEquals(
            routeRecordingNotificationUpdateKey(pausedWithPoints),
            routeRecordingNotificationUpdateKey(pausedWithInterruption),
        )
    }

    @Test
    fun exitPoliciesPreserveDraftOnCloseButClearAfterSaveOrDiscard() {
        val close = resolveRouteRecordingExit(RouteRecordingExitTrigger.CLOSE)
        val saveSuccess = resolveRouteRecordingExit(RouteRecordingExitTrigger.SAVE_SUCCESS)
        val discard = resolveRouteRecordingExit(RouteRecordingExitTrigger.DISCARD)

        assertEquals(MapActivityState.DEFAULT, close.nextActivityState)
        assertFalse(close.shouldStopBackgroundCapture)
        assertFalse(close.shouldClearDraft)

        assertEquals(MapActivityState.DEFAULT, saveSuccess.nextActivityState)
        assertTrue(saveSuccess.shouldStopBackgroundCapture)
        assertTrue(saveSuccess.shouldClearDraft)

        assertEquals(MapActivityState.DEFAULT, discard.nextActivityState)
        assertTrue(discard.shouldStopBackgroundCapture)
        assertTrue(discard.shouldClearDraft)
    }
}
